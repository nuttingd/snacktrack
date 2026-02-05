# Research: Async Capture Queue

**Feature**: 003-async-capture-queue
**Date**: 2026-02-03

## R-001: Extending FoodEntryEntity vs. Separate Queue Table

**Decision**: Extend the existing `FoodEntryEntity` with new nullable columns for image path and extraction state.

**Rationale**: The spec is explicit — the food log entry IS the item from the moment of capture. There is no separate queue entity. The entry is created durably at photo capture time with image, day, and meal. Extraction enriches it. A separate table would require join queries, sync logic, and a "promote to entry" step that contradicts the spec's unified model.

**Alternatives considered**:
- **Separate `CaptureQueueEntity` table**: Rejected. Would require a promotion step when extraction completes (insert into food_entries, delete from queue). This contradicts the spec: "the food log entry IS the item from the moment of capture." Also doubles the query surface and creates sync issues.
- **Linked tables (entry + extraction metadata)**: Rejected. Over-engineering for what is essentially 4-5 new nullable columns on an existing entity. No relational benefit since it's always 1:1.

## R-002: Room Migration Strategy (Version 1 → 2)

**Decision**: Use a Room migration that ALTERs the existing `food_entries` table with `ADD COLUMN` statements for new nullable fields. Destructive migration as fallback only for development.

**Rationale**: The app is already shipping with version 1. Users have food log data. A destructive migration would lose their entries. ALTER TABLE ADD COLUMN is the simplest safe path for adding nullable columns with defaults.

**Alternatives considered**:
- **Destructive fallback**: Rejected for release builds. Acceptable during development only.
- **Create new table + copy**: Overkill. ALTER TABLE handles nullable column additions cleanly.

## R-003: Background Extraction Processing

**Decision**: Use a CoroutineScope tied to `AppContainer` (application-level) rather than WorkManager or a foreground service.

**Rationale**: Extraction takes 5-60 seconds per item. The user wants to see live progress (tok/s, phase indicators). WorkManager is designed for deferrable, guaranteed work — it doesn't provide real-time UI callbacks. A foreground service adds notification complexity. An application-scoped coroutine processor that reads from Room (the queue is just "entries with extractionState == QUEUED") is the simplest approach. It survives configuration changes and is tied to the app process lifetime. On app kill, entries revert to QUEUED on next launch (per FR-014).

**Alternatives considered**:
- **WorkManager**: Rejected. Designed for deferrable background work. Can't easily stream live tok/s progress to UI. Would need a parallel Flow for progress anyway. Adds complexity without benefit since we want processing only while the app is running.
- **Foreground service**: Rejected. Requires persistent notification, adds Android lifecycle complexity. Overkill for processing that should only happen while the app is foregrounded or recently backgrounded.
- **ViewModel-scoped coroutines**: Rejected. Dies when user navigates away from the screen. The processor must survive navigation between capture and daily summary.

## R-004: Image Storage for Captured Photos

**Decision**: Store captured images as compressed JPEG files in `getExternalFilesDir("captures")`. Store the relative filename (not full path) in the `imagePath` column.

**Rationale**: `getExternalFilesDir()` is app-private, survives app restarts, is not cleared by cache cleanup, and is already used for GGUF model files in feature 002. Storing a relative filename rather than an absolute path avoids breakage if the app's data directory changes. Images are saved at full camera resolution (JPEG-compressed, rotation-corrected) to preserve detail. A configurable `captureResolution` (512/768/1024px) controls downscaling at extraction time before sending to the LLM, keeping inference input sizes manageable without discarding the original capture.

**Alternatives considered**:
- **Cache directory (`cacheDir`)**: Rejected. System may evict files under storage pressure. Not durable enough for photos that must survive indefinitely.
- **MediaStore / shared storage**: Rejected. These are nutrition label photos, not user gallery images. No reason to expose them to other apps or the gallery.
- **Room BLOB column**: Rejected. Bloats the database, makes queries slower, and makes backup/export harder.

## R-005: Day/Meal Selector on Capture Screen

**Decision**: Add a compact overlay bar at the top of the camera preview with a date chip and meal chip. Default to today and nearest meal (computed from device time). Tapping a chip opens a dropdown/dialog to change.

**Rationale**: The selector must be visible but not obstruct the camera viewfinder. A compact bar at the top (similar to camera mode selectors in stock camera apps) is the standard pattern. "Nearest meal" heuristic: before 11 AM → BREAKFAST, 11 AM–2 PM → LUNCH, 2 PM–5 PM → SNACK, after 5 PM → DINNER.

**Alternatives considered**:
- **Bottom sheet for day/meal**: Rejected. Competes with the shutter button area and requires an extra tap to show.
- **Set once before entering camera**: Rejected. User explicitly wants to change between snaps.
- **Full calendar picker**: Rejected for initial implementation. A simple "today / yesterday / 2 days ago" chip is sufficient. Can add full picker later if needed.

## R-006: Extraction State Machine on FoodEntryEntity

**Decision**: Add an `extractionState` String column with values: `QUEUED`, `EXTRACTING`, `ENRICHED`, `FAILED`. Null means the entry was created without capture (manual entry) and has no extraction pipeline.

**Rationale**: Using null for manual entries avoids showing extraction UI on entries that were never captured. The state machine is simple: QUEUED → EXTRACTING → ENRICHED/FAILED, with FAILED → QUEUED on retry and ENRICHED → EXTRACTING on reprocess.

**Alternatives considered**:
- **Boolean flags (isExtracting, isFailed)**: Rejected. Multiple booleans create invalid state combinations. A single enum column is cleaner.
- **Separate status table**: Rejected. 1:1 relationship doesn't justify a second table.

## R-007: DailyTotals Query Impact

**Decision**: The existing `getDailyTotals` query sums all entries for a date. Entries with null macros (QUEUED/EXTRACTING/FAILED) will contribute 0 to totals since their calorie/macro fields default to 0.

**Rationale**: When a photo is captured, the entry is created with calories=0, proteinGrams=0.0, etc. The SUM query naturally handles this. As extraction enriches the entry, the totals update reactively via Flow. No query changes needed.

**Alternatives considered**:
- **Exclude non-enriched entries from totals**: Possible but unnecessary. Zero values don't affect sums. And when enrichment completes, the Flow automatically re-emits correct totals.
