# Contract: Capture Flow State Machine

## Overview

The multi-step capture flow is a transient in-memory state machine managed by `CaptureViewModel`. It replaces the existing single-capture flow entirely (FR-013).

## State Diagram

```
┌─────────────────┐
│  BARCODE_SCAN    │ ← Initial state when capture screen opens
│  (ImageAnalysis) │
└───────┬─────┬───┘
        │     │
   Barcode    Skip
   detected   tapped
        │     │
        ▼     │
  ┌──────────┐│
  │ Lookup   ││
  │ UPC in   ││
  │ database ││
  └──┬───┬───┘│
     │   │    │
  Found  Not  │
  (known) found│
     │   │    │
     │   ▼    ▼
     │  ┌──────────────┐
     │  │ PRODUCT_IMAGE │ ← Camera switches to ImageCapture use case
     │  │ (ImageCapture)│
     │  └──────┬───────┘
     │         │
     │    Photo captured
     │         │
     │         ▼
     │  ┌──────────────────┐
     │  │ NUTRITION_IMAGE   │ ← Camera stays on ImageCapture use case
     │  │ (ImageCapture)    │
     │  └──────┬───────────┘
     │         │
     │    Photo captured
     │         │
     ▼         ▼
  ┌──────────────┐
  │  COMPLETE     │ ← Entry saved to database, navigate back
  └──────────────┘
```

## CaptureStep Enum

```kotlin
enum class CaptureStep {
    BARCODE_SCAN,     // Real-time barcode scanning via ImageAnalysis
    PRODUCT_IMAGE,    // Capture product front image via ImageCapture
    NUTRITION_IMAGE,  // Capture nutrition facts label via ImageCapture
}
```

## CaptureSession State

```kotlin
data class CaptureSession(
    val step: CaptureStep = CaptureStep.BARCODE_SCAN,
    val scannedUpc: String? = null,           // Set after barcode detected
    val productImageFilename: String? = null,  // Set after product image captured
    val nutritionImageFilename: String? = null, // Set after nutrition image captured
    val isProcessing: Boolean = false,         // True while saving images/looking up UPC
)
```

This is added to `CaptureUiState`:

```kotlin
data class CaptureUiState(
    // ... existing fields ...
    val captureSession: CaptureSession = CaptureSession(),
)
```

## Transitions

### BARCODE_SCAN → PRODUCT_IMAGE (new product)

**Trigger:** Barcode detected by `BarcodeAnalyzer`, UPC lookup returns no enriched entries.

**Actions:**
1. Store `scannedUpc` in session.
2. Unbind `ImageAnalysis` from CameraX.
3. Bind `ImageCapture` to CameraX.
4. Update `step = PRODUCT_IMAGE`.

### BARCODE_SCAN → COMPLETE (known product short-circuit)

**Trigger:** Barcode detected, UPC lookup finds an enriched entry.

**Actions:**
1. Copy nutrition data from the matched entry to a new entry (Pattern 1).
2. Insert new entry with `extractionState = "ENRICHED"`.
3. Increment capture count.
4. Navigate back to daily summary.

### BARCODE_SCAN → PRODUCT_IMAGE (skip)

**Trigger:** User taps "Skip" button.

**Actions:**
1. Set `scannedUpc = null`.
2. Switch camera to ImageCapture mode.
3. Update `step = PRODUCT_IMAGE`.

### PRODUCT_IMAGE → NUTRITION_IMAGE

**Trigger:** User captures product front photo.

**Actions:**
1. Save image to `captures/product_{timestamp}.jpg`.
2. Apply document pre-processing (if edges detected).
3. Store `productImageFilename` in session.
4. Update `step = NUTRITION_IMAGE`.

### NUTRITION_IMAGE → COMPLETE

**Trigger:** User captures nutrition facts photo.

**Actions:**
1. Save image to `captures/capture_{timestamp}.jpg`.
2. Apply document pre-processing (if edges detected).
3. Create `FoodEntryEntity` with both image paths, UPC, and extraction settings.
4. Insert entry with `extractionState = "QUEUED"`.
5. Increment capture count.
6. Reset session to `BARCODE_SCAN` for next capture (or navigate back).

### Back Navigation

**Any step → Previous step:**
- `NUTRITION_IMAGE` → `PRODUCT_IMAGE`: Discard nutrition image filename from session. Re-bind ImageCapture.
- `PRODUCT_IMAGE` → `BARCODE_SCAN`: Discard product image filename and delete the file. Re-bind ImageAnalysis.
- `BARCODE_SCAN` → Exit: Navigate back to daily summary. Discard any partial session data.

### Cancel Mid-Flow

**Trigger:** User presses device back button or toolbar back arrow from any step.

**Actions (FR-010):**
1. Delete any captured image files for the current session.
2. No entry is inserted (nothing to discard from database — entry is only created at COMPLETE).
3. Navigate back to daily summary.

## CameraX Use Case Binding

| Step | Use Cases Bound | Notes |
|------|----------------|-------|
| BARCODE_SCAN | Preview + ImageAnalysis | BarcodeAnalyzer set on ImageAnalysis. No shutter button. |
| PRODUCT_IMAGE | Preview + ImageCapture | Shutter FAB visible. No ImageAnalysis. |
| NUTRITION_IMAGE | Preview + ImageCapture | Same as PRODUCT_IMAGE. |

Rebinding happens via `ProcessCameraProvider.unbindAll()` + `bindToLifecycle(...)` on step transition.

## UI Elements per Step

| Step | Top Bar | Center | Bottom | Instruction Text |
|------|---------|--------|--------|-----------------|
| BARCODE_SCAN | Back + Step indicator (1/3) | Camera preview + viewfinder overlay | Skip button | "Point camera at barcode" |
| PRODUCT_IMAGE | Back + Step indicator (2/3) | Camera preview | Shutter FAB | "Take photo of product front" |
| NUTRITION_IMAGE | Back + Step indicator (3/3) | Camera preview | Shutter FAB | "Take photo of nutrition facts" |
