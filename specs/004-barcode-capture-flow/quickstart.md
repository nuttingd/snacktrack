# Quickstart: Barcode-First Multi-Step Capture Flow

## Prerequisites

- JDK 21
- Android SDK 36 (`compileSdk 36`, `minSdk 28`)
- Physical Android device or emulator with camera support (barcode scanning requires a camera)

## Build

```sh
./gradlew assembleDebug
```

The build should succeed with zero errors after adding the ML Kit barcode scanning dependency and Room migration.

## New Dependency

Added to `app/build.gradle.kts`:

```kotlin
implementation("com.google.mlkit:barcode-scanning:17.3.0")
```

No new Gradle plugins or version catalog changes required.

## Database Migration

Room database version bumps from 6 to 7. Migration adds:
- `upc TEXT DEFAULT NULL` column
- `productImagePath TEXT DEFAULT NULL` column
- Index on `upc` column

Existing data is preserved. Both new columns are nullable with NULL defaults.

## Test

```sh
./gradlew test           # Unit tests (migration, state machine, barcode lookup, document preprocessor)
./gradlew lintDebug      # Lint checks
```

### Manual Verification

1. **Known product short-circuit:**
   - Capture a product with barcode using the full flow first (creates an enriched entry with UPC).
   - Scan the same barcode again.
   - Verify: new entry is created immediately with the same nutrition data, no image capture steps.

2. **New product full flow:**
   - Tap camera button → barcode scan step appears.
   - Scan a barcode not previously logged.
   - Verify: advances to product image capture.
   - Take photo of product front → advances to nutrition facts step.
   - Take photo of nutrition label → entry created, returns to daily summary.
   - Verify: entry shows in daily summary with QUEUED state.

3. **Skip barcode:**
   - Tap camera button → tap Skip on barcode step.
   - Verify: advances directly to product image capture (no UPC stored).
   - Complete the two-image flow.
   - Verify: entry created without UPC.

4. **Cancel mid-flow:**
   - Start a capture flow, advance to product image step.
   - Press back.
   - Verify: no orphaned entry in the database, no orphaned image files.

5. **Document pre-processing:**
   - Capture a nutrition label at an angle.
   - Verify (via logcat): "Detected quad with confidence..." or "Document edges not detected..."
   - If detected: saved image should appear corrected.
   - If not detected: saved image is the raw capture (no error shown).

6. **Accessibility:**
   - Enable TalkBack.
   - Navigate through all three capture steps.
   - Verify: step indicator, skip button, shutter button, and instruction text are all announced.

## Key Files Changed

| File | Change |
|------|--------|
| `app/build.gradle.kts` | +ML Kit barcode scanning dependency |
| `FoodEntryEntity.kt` | +`upc`, `productImagePath` columns |
| `FoodEntryDao.kt` | +`getLatestEnrichedByUpc` query |
| `SnackTrackDatabase.kt` | Version 6→7, +migration |
| `SnackTrackApp.kt` | Register migration 6→7 |
| `CaptureViewModel.kt` | Multi-step state machine, barcode lookup, dual-image capture |
| `CaptureScreen.kt` | Step-based UI (barcode → product → nutrition) |
| `BarcodeAnalyzer.kt` | NEW: ML Kit ImageAnalysis.Analyzer |
| `DocumentPreprocessor.kt` | NEW: Edge detection + perspective correction |
| `ExtractionProcessor.kt` | Dual-image extraction (product name + nutrition data separately) |
