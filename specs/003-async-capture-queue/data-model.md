# Data Model: Async Capture Queue

**Feature**: 003-async-capture-queue
**Date**: 2026-02-03

## Entity Changes

### FoodEntryEntity (extended)

The existing `food_entries` table is extended with new nullable columns. No separate queue entity — the food log entry IS the queue item from the moment of capture.

#### New Columns

| Field | Type | Default | Nullable | Notes |
|-------|------|---------|----------|-------|
| imagePath | String? | null | Yes | Relative filename in captures dir (e.g., `capture_1706990400000.jpg`). Null for manual entries. |
| extractionState | String? | null | Yes | `QUEUED`, `EXTRACTING`, `ENRICHED`, `FAILED`. Null for manual entries (no extraction pipeline). |
| extractionError | String? | null | Yes | Error message when extractionState is FAILED. Cleared on retry. |
| extractionProvider | String? | null | Yes | ProviderType name used for last extraction attempt (`REMOTE`, `LOCAL`). |
| extractionAttempts | Int | 0 | No | Number of extraction attempts. Incremented on each try. |
| ocrPreprocessed | Int | 0 | No | Whether OCR pre-processing was enabled at capture time (0 = disabled, 1 = enabled). |
| extractionModel | String? | null | Yes | Model name used for extraction (e.g., `gemini-2.0-flash` or `Gemma 3 4B`). Set at capture time from the combined provider+model selector. Used by `ExtractionProcessor` to resolve the correct model. |
| gpuOffloadPercent | Int? | null | Yes | GPU offload percentage used for local inference. Null for remote provider entries. |
| captureResolution | Int? | null | Yes | Max dimension (px) used to downscale the image before sending to the LLM (512, 768, or 1024). Set at capture time. Applied on-the-fly at extraction time; the on-disk image is stored at full camera resolution. |

#### Existing Columns (unchanged)

| Field | Type | Notes |
|-------|------|-------|
| id | Long | Primary key, autoGenerate |
| date | String | ISO_LOCAL_DATE |
| meal | String | Meal enum name |
| productName | String | Empty string for un-enriched entries |
| servingSize | String? | Null until enriched |
| servings | Double | Default 1.0 |
| calories | Int | 0 until enriched |
| proteinGrams | Double | 0.0 until enriched |
| carbsGrams | Double | 0.0 until enriched |
| fatGrams | Double | 0.0 until enriched |
| source | String | `LABEL_SCAN` for captured entries, `MANUAL` for manual |
| createdAt | Long | Timestamp |
| updatedAt | Long | Timestamp |

#### New Index

| Index | Columns | Purpose |
|-------|---------|---------|
| index_extraction_state | extractionState | Fast lookup of entries pending extraction |

### ExtractionState

Not a separate entity — just the valid values for `FoodEntryEntity.extractionState`:

| Value | Description |
|-------|-------------|
| null | Manual entry — no extraction pipeline (no image, no extraction UI) |
| QUEUED | Image captured, awaiting extraction |
| EXTRACTING | Extraction in progress |
| ENRICHED | Extraction succeeded, macros populated |
| FAILED | Extraction failed, error message available |

### State Transitions

```
(capture photo) → QUEUED
QUEUED → EXTRACTING (processor picks up entry)
EXTRACTING → ENRICHED (extraction succeeds, macros written to entry)
EXTRACTING → FAILED (extraction fails, error written to entry)
FAILED → QUEUED (user taps retry)
ENRICHED → EXTRACTING (user taps reprocess)
EXTRACTING → QUEUED (app killed — reverts on next launch)
```

## Room Migrations

### Version 1 → 2

```sql
ALTER TABLE food_entries ADD COLUMN imagePath TEXT DEFAULT NULL;
ALTER TABLE food_entries ADD COLUMN extractionState TEXT DEFAULT NULL;
ALTER TABLE food_entries ADD COLUMN extractionError TEXT DEFAULT NULL;
ALTER TABLE food_entries ADD COLUMN extractionProvider TEXT DEFAULT NULL;
ALTER TABLE food_entries ADD COLUMN extractionAttempts INTEGER NOT NULL DEFAULT 0;
CREATE INDEX IF NOT EXISTS index_food_entries_extractionState ON food_entries(extractionState);
```

### Version 2 → 3

```sql
ALTER TABLE food_entries ADD COLUMN ocrPreprocessed INTEGER NOT NULL DEFAULT 0;
```

### Version 3 → 4

```sql
ALTER TABLE food_entries ADD COLUMN extractionModel TEXT DEFAULT NULL;
```

### Version 4 → 5

```sql
ALTER TABLE food_entries ADD COLUMN gpuOffloadPercent INTEGER DEFAULT NULL;
```

### Version 5 → 6

```sql
ALTER TABLE food_entries ADD COLUMN captureResolution INTEGER DEFAULT NULL;
```

All new columns are nullable (except extractionAttempts and ocrPreprocessed which default to 0), so existing rows remain valid. No data transformation needed.

## New DAO Queries

```kotlin
// Get entries pending extraction (for the processor)
@Query("SELECT * FROM food_entries WHERE extractionState = 'QUEUED' ORDER BY createdAt ASC")
fun getQueuedEntries(): Flow<List<FoodEntryEntity>>

// Get count of entries currently extracting (to avoid concurrent local extractions)
@Query("SELECT COUNT(*) FROM food_entries WHERE extractionState = 'EXTRACTING'")
suspend fun getExtractingCount(): Int

// Reset stuck extractions on app launch
@Query("UPDATE food_entries SET extractionState = 'QUEUED' WHERE extractionState = 'EXTRACTING'")
suspend fun resetStuckExtractions()

// Update extraction result on success
@Query("""
    UPDATE food_entries SET
        extractionState = 'ENRICHED',
        productName = :productName,
        servingSize = :servingSize,
        calories = :calories,
        proteinGrams = :proteinGrams,
        carbsGrams = :carbsGrams,
        fatGrams = :fatGrams,
        extractionError = NULL,
        updatedAt = :updatedAt
    WHERE id = :id
""")
suspend fun enrichEntry(
    id: Long,
    productName: String,
    servingSize: String?,
    calories: Int,
    proteinGrams: Double,
    carbsGrams: Double,
    fatGrams: Double,
    updatedAt: Long
)

// Update extraction failure
@Query("""
    UPDATE food_entries SET
        extractionState = 'FAILED',
        extractionError = :error,
        updatedAt = :updatedAt
    WHERE id = :id
""")
suspend fun failEntry(id: Long, error: String, updatedAt: Long)

// Mark entry as extracting (model resolved from entry or global config)
@Query("""
    UPDATE food_entries SET
        extractionState = 'EXTRACTING',
        extractionAttempts = extractionAttempts + 1,
        extractionProvider = :provider,
        extractionModel = :model,
        updatedAt = :updatedAt
    WHERE id = :id
""")
suspend fun markExtracting(id: Long, provider: String, model: String?, updatedAt: Long)

// Requeue for retry/reprocess (model resolved from current config)
@Query("""
    UPDATE food_entries SET
        extractionState = 'QUEUED',
        extractionError = NULL,
        extractionProvider = :provider,
        extractionModel = :model,
        updatedAt = :updatedAt
    WHERE id = :id
""")
suspend fun requeueEntry(id: Long, provider: String, model: String?, updatedAt: Long)
```

## Impact on Existing Queries

### getDailyTotals

**No change needed.** Entries with `calories = 0` and `proteinGrams = 0.0` (un-enriched) contribute zero to the SUM. As extraction enriches them, the Flow re-emits updated totals automatically.

### getEntriesByDate

**No change needed.** Returns all entries for a date, including un-enriched ones. The UI layer distinguishes them by `extractionState`.

## Impact on Existing Entities

### FoodEntryEntity

Extended with 7 new fields. Existing constructor call sites that create manual entries will use defaults (imagePath=null, extractionState=null, etc.). New captured entries set imagePath, extractionState=QUEUED, extractionProvider, extractionModel, ocrPreprocessed, source=LABEL_SCAN.

### EntrySource Enum

No change. `LABEL_SCAN` is already the correct source for captured entries. `MANUAL` continues to work for manual entries.

## Relationships

```
FoodEntryEntity
    ├── imagePath → file in getExternalFilesDir("captures")/
    ├── extractionState → drives UI indicators and processor queue
    ├── extractionProvider → ProviderType enum name (REMOTE, LOCAL)
    ├── extractionModel → model name used for extraction (set at capture, updated on reprocess)
    ├── ocrPreprocessed → whether OCR was enabled at capture time
    ├── gpuOffloadPercent → GPU offload % for local inference (null for remote)
    ├── captureResolution → max dimension for LLM input downscaling (applied at extraction time)
    └── date + meal → placement in daily summary (assigned at capture)
```
