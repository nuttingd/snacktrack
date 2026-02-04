# Contract: Barcode Scanning Integration

## Overview

Real-time barcode scanning using ML Kit Barcode Scanning (bundled) integrated with the existing CameraX setup during the `BARCODE_SCAN` step.

## Dependency

```kotlin
// app/build.gradle.kts
implementation("com.google.mlkit:barcode-scanning:17.3.0")
```

## BarcodeAnalyzer

**File:** `app/src/main/java/dev/nutting/snacktrack/ui/capture/BarcodeAnalyzer.kt`

```kotlin
class BarcodeAnalyzer(
    private val onBarcodeDetected: (rawValue: String, format: Int) -> Unit,
) : ImageAnalysis.Analyzer
```

### Behavior

1. Creates an ML Kit `BarcodeScanner` configured for UPC-A, UPC-E, EAN-8, EAN-13 only.
2. On each frame, converts `ImageProxy` to `InputImage` via `InputImage.fromMediaImage()`.
3. Passes to `scanner.process()`.
4. On success with results, calls `onBarcodeDetected` with the first barcode's `rawValue` and `format`.
5. Always closes `imageProxy` in `addOnCompleteListener` to ensure frames keep flowing.
6. Scanner instance is reused across frames (created once in constructor).

### Threading

- `analyze()` is called on the CameraX analysis executor (background thread).
- `onBarcodeDetected` callback is invoked on the ML Kit callback thread.
- ViewModel must switch to `viewModelScope` before updating state.

### Error Handling

- If `imageProxy.image` is null, close proxy and return silently.
- ML Kit `addOnFailureListener` logs at WARN level and closes proxy.
- No user-facing error for individual frame scan failures (transient).

## CameraX Binding

During `BARCODE_SCAN` step:

```kotlin
val imageAnalysis = ImageAnalysis.Builder()
    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
    .build()
    .also { analysis ->
        analysis.setAnalyzer(cameraExecutor, BarcodeAnalyzer { rawValue, format ->
            // Debounce: ignore if already processing a barcode
            viewModel.onBarcodeDetected(rawValue, format)
        })
    }

cameraProvider.bindToLifecycle(
    lifecycleOwner,
    CameraSelector.DEFAULT_BACK_CAMERA,
    preview,
    imageAnalysis,
)
```

## Barcode Lookup Flow

```
BarcodeAnalyzer.onBarcodeDetected(rawValue, format)
    → CaptureViewModel.onBarcodeDetected(rawValue, format)
        → Set isProcessing = true (prevents duplicate scans)
        → foodEntryDao.getLatestEnrichedByUpc(rawValue)
        → If found: create short-circuit entry (ENRICHED), navigate back
        → If not found: advance to PRODUCT_IMAGE step
        → Set isProcessing = false
```

## Debouncing

Once a barcode is detected and `onBarcodeDetected` is called:
1. Set `captureSession.isProcessing = true` immediately.
2. While `isProcessing` is true, the ViewModel ignores subsequent `onBarcodeDetected` calls.
3. This prevents duplicate lookups and duplicate entry creation from rapid consecutive frame detections.

## Viewfinder Overlay

The barcode scanning step shows a semi-transparent overlay with a clear rectangular viewfinder area in the center. This is a visual guide only — ML Kit scans the entire frame regardless.

```kotlin
// Composable overlay during BARCODE_SCAN step
Box(modifier = Modifier.fillMaxSize()) {
    // Semi-transparent background
    // Clear rectangular window in center
    // Corner markers on the window edges
    // "Point camera at barcode" text below window
}
```

## Supported Barcode Formats

| Format | ML Kit Constant | Example |
|--------|----------------|---------|
| UPC-A | `Barcode.FORMAT_UPC_A` | 012345678905 (12 digits) |
| UPC-E | `Barcode.FORMAT_UPC_E` | 01234565 (8 digits) |
| EAN-8 | `Barcode.FORMAT_EAN_8` | 12345670 (8 digits) |
| EAN-13 | `Barcode.FORMAT_EAN_13` | 5901234123457 (13 digits) |
