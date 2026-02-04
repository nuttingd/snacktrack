# Data Model: Barcode-First Multi-Step Capture Flow

## Entity Changes

### FoodEntryEntity (MODIFIED)

Two new columns added to the existing `food_entries` table:

| Column | Type | Default | Nullable | Description |
|--------|------|---------|----------|-------------|
| `upc` | TEXT | NULL | Yes | UPC/EAN barcode value. Null if barcode was skipped. |
| `productImagePath` | TEXT | NULL | Yes | Filename of the product front image in `captures/`. Null for barcode-only short-circuit entries or entries without a product image. |

**Existing columns used by this feature:**
- `imagePath` — continues to store the nutrition facts label image filename
- `extractionState` — QUEUED/EXTRACTING/ENRICHED/FAILED (unchanged)
- `productName` — populated from product image extraction (was previously from nutrition label extraction)

### Updated Entity Definition

```kotlin
@Entity(
    tableName = "food_entries",
    indices = [
        Index(value = ["date"]),
        Index(value = ["date", "meal"]),
        Index(value = ["extractionState"]),
        Index(value = ["upc"]),  // NEW: for barcode lookup
    ],
)
data class FoodEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: String,
    val meal: String,
    val productName: String,
    val servingSize: String?,
    val servings: Double = 1.0,
    val calories: Int,
    val proteinGrams: Double,
    val carbsGrams: Double,
    val fatGrams: Double,
    val source: String,
    val createdAt: Long,
    val updatedAt: Long,
    @ColumnInfo(defaultValue = "NULL") val imagePath: String? = null,
    @ColumnInfo(defaultValue = "NULL") val extractionState: String? = null,
    @ColumnInfo(defaultValue = "NULL") val extractionError: String? = null,
    @ColumnInfo(defaultValue = "NULL") val extractionProvider: String? = null,
    @ColumnInfo(defaultValue = "0") val extractionAttempts: Int = 0,
    @ColumnInfo(defaultValue = "0") val ocrPreprocessed: Int = 0,
    @ColumnInfo(defaultValue = "NULL") val extractionModel: String? = null,
    @ColumnInfo(defaultValue = "NULL") val gpuOffloadPercent: Int? = null,
    @ColumnInfo(defaultValue = "NULL") val captureResolution: Int? = null,
    // NEW columns for 004-barcode-capture-flow
    @ColumnInfo(defaultValue = "NULL") val upc: String? = null,
    @ColumnInfo(defaultValue = "NULL") val productImagePath: String? = null,
)
```

## Migration

### Migration 6 → 7

```kotlin
val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE food_entries ADD COLUMN upc TEXT DEFAULT NULL")
        db.execSQL("ALTER TABLE food_entries ADD COLUMN productImagePath TEXT DEFAULT NULL")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_food_entries_upc ON food_entries(upc)")
    }
}
```

Database version bumps from 6 to 7.

## New DAO Queries

### getLatestEnrichedByUpc

Used for barcode short-circuit lookup. Returns the most recently updated enriched entry with the given UPC.

```kotlin
@Query(
    """
    SELECT * FROM food_entries
    WHERE upc = :upc AND extractionState = 'ENRICHED'
    ORDER BY updatedAt DESC
    LIMIT 1
    """
)
suspend fun getLatestEnrichedByUpc(upc: String): FoodEntryEntity?
```

**Used by:** `CaptureViewModel.onBarcodeDetected()` — checks if a scanned barcode matches a known product.

### countEnrichedByUpc

Optional query for checking if any enriched entry exists with a UPC (lighter than loading full entity).

```kotlin
@Query("SELECT COUNT(*) FROM food_entries WHERE upc = :upc AND extractionState = 'ENRICHED'")
suspend fun countEnrichedByUpc(upc: String): Int
```

## Entry Creation Patterns

### Pattern 1: Known Product Short-Circuit

When barcode matches an existing enriched entry:

```kotlin
val now = System.currentTimeMillis()
val source = dao.getLatestEnrichedByUpc(upc)!!
val newEntry = FoodEntryEntity(
    date = selectedDate,
    meal = selectedMeal,
    productName = source.productName,
    servingSize = source.servingSize,
    servings = 1.0,
    calories = source.calories,
    proteinGrams = source.proteinGrams,
    carbsGrams = source.carbsGrams,
    fatGrams = source.fatGrams,
    source = EntrySource.LABEL_SCAN.name,
    upc = upc,
    imagePath = null,           // no photo taken
    productImagePath = null,     // no photo taken
    extractionState = "ENRICHED", // immediately enriched
    createdAt = now,
    updatedAt = now,
)
dao.insertEntry(newEntry)
```

### Pattern 2: New Product (Full Capture Flow)

When barcode does not match any enriched entry:

```kotlin
val now = System.currentTimeMillis()
val entry = FoodEntryEntity(
    date = selectedDate,
    meal = selectedMeal,
    productName = "",
    servingSize = null,
    servings = 1.0,
    calories = 0,
    proteinGrams = 0.0,
    carbsGrams = 0.0,
    fatGrams = 0.0,
    source = EntrySource.LABEL_SCAN.name,
    upc = upc,                              // scanned UPC (or null if skipped)
    imagePath = nutritionImageFilename,       // nutrition label image
    productImagePath = productImageFilename,  // product front image
    extractionState = "QUEUED",
    extractionProvider = selectedProvider,
    extractionModel = selectedModel,
    ocrPreprocessed = if (ocrEnabled) 1 else 0,
    gpuOffloadPercent = gpuPercent,
    captureResolution = resolution,
    createdAt = now,
    updatedAt = now,
)
dao.insertEntry(entry)
```

### Pattern 3: Skip Barcode

Same as Pattern 2, but `upc = null`.

## Extraction Processor Changes

The `ExtractionProcessor` must be modified to handle dual-image entries:

1. If `productImagePath` is non-null, send that image to the LLM with a prompt requesting the **product name** only.
2. If `imagePath` is non-null, send that image to the LLM with the existing prompt requesting **nutrition data** (calories, protein, carbs, fat, serving size).
3. Merge results: product name from step 1, nutrition values from step 2.
4. If only `imagePath` exists (legacy entries or barcode-skipped entries without a product image), use the existing single-image extraction behavior.

This is a modification to the existing `processEntry()` method, not a new class.

## Image Storage

Images continue to be stored in `getExternalFilesDir("captures")`:

- Product front images: `product_{timestamp}.jpg`
- Nutrition label images: `capture_{timestamp}.jpg` (existing naming convention)

Both are JPEG files, full camera resolution, rotation-corrected via EXIF. Downscaled on-the-fly at extraction time.

## Deletion Behavior

When a `FoodEntryEntity` is deleted:
- Delete `imagePath` file from captures dir (existing behavior)
- Delete `productImagePath` file from captures dir (new — must be added to delete logic in `DailySummaryViewModel`)
