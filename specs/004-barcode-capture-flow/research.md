# Research: Barcode-First Multi-Step Capture Flow

**Feature Branch**: `004-barcode-capture-flow`
**Date**: 2026-02-04

## R1: Barcode Scanning Library

### Decision: ML Kit Barcode Scanning (bundled)

**Artifact:** `com.google.mlkit:barcode-scanning:17.3.0`

### Rationale

- ML Kit text recognition (`com.google.mlkit:text-recognition:16.0.1`) is already a dependency. Both share common ML Kit infrastructure, so the marginal APK size increase is lower than adding a new library.
- CameraX is already in use. ML Kit provides first-class CameraX integration via `ImageAnalysis.Analyzer` with `InputImage.fromMediaImage()`.
- Restricting to UPC-A, UPC-E, EAN-8, EAN-13 via `BarcodeScannerOptions` optimizes scan speed by skipping irrelevant format checks.
- Bundled variant chosen over unbundled (`play-services-mlkit-barcode-scanning`) to guarantee instant offline availability without Play Services download dependency.
- On-device only, no network required.

### Alternatives Considered

| Option | Pros | Cons | Rejected Because |
|--------|------|------|-----------------|
| `com.google.zxing:core:3.5.4` | Tiny (~600 KB), no native code, Apache 2.0 | No CameraX integration — requires manual `ImageProxy` → `BinaryBitmap` conversion. In maintenance mode. | Adds boilerplate that ML Kit handles automatically. Project already depends on ML Kit. |
| `com.google.android.gms:play-services-mlkit-barcode-scanning:18.3.1` (unbundled) | Smaller APK (~200 KB vs ~2-3 MB) | Requires Google Play Services download before first use; not instantly available offline. | Offline-first is important for this feature. Users may scan barcodes without network. |

### Integration Pattern

```kotlin
// BarcodeAnalyzer.kt — ImageAnalysis.Analyzer for CameraX
class BarcodeAnalyzer(
    private val onBarcodeDetected: (String, Int) -> Unit // rawValue, format
) : ImageAnalysis.Analyzer {

    private val scanner = BarcodeScanning.getClient(
        BarcodeScannerOptions.Builder()
            .setBarcodeFormats(
                Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E,
                Barcode.FORMAT_EAN_8, Barcode.FORMAT_EAN_13
            )
            .build()
    )

    @ExperimentalGetImage
    override fun analyze(imageProxy: ImageProxy) {
        val mediaImage = imageProxy.image ?: run { imageProxy.close(); return }
        val input = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
        scanner.process(input)
            .addOnSuccessListener { barcodes ->
                barcodes.firstOrNull()?.rawValue?.let { value ->
                    onBarcodeDetected(value, barcodes.first().format)
                }
            }
            .addOnCompleteListener { imageProxy.close() }
    }
}
```

Bind to CameraX alongside Preview use case. Use `STRATEGY_KEEP_ONLY_LATEST` backpressure so frames are dropped while ML Kit is busy.

---

## R2: Document Scanner / Perspective Correction

### Decision: Custom `Matrix.setPolyToPoly()` with graceful fallback

### Rationale

- Zero additional dependencies. `Matrix.setPolyToPoly()` is built into Android since API 1.
- No APK size impact.
- ML Kit Document Scanner API provides its own full-screen camera activity — cannot be embedded into the existing CameraX flow or applied to an arbitrary bitmap.
- OpenCV Android SDK adds ~30+ MB of native libraries. Overkill for label perspective correction.
- Nutrition labels have high-contrast edges (black text on white background) that work well with simple threshold-based detection.
- Graceful fallback: if edge detection fails, the raw image goes to OCR/LLM unchanged. The LLM extraction pipeline already handles moderate angles.

### Alternatives Considered

| Option | Pros | Cons | Rejected Because |
|--------|------|------|-----------------|
| ML Kit Document Scanner API | Production-grade edge detection, used by Google Drive | Launches separate Activity; cannot integrate with existing CameraX flow; designed for full documents, not label sub-regions; requires Play Services | Cannot be used programmatically on a captured bitmap |
| OpenCV Android SDK | Full computer vision toolkit, robust edge detection | ~30+ MB APK impact, requires NDK, complex configuration | Enormous size for a single feature |
| Zynkware Document Scanning SDK | CameraX-based, Kotlin, smaller than OpenCV | Unmaintained, still adds native dependencies | Maintenance risk, unnecessary dependency |

### Implementation Tiers

**Tier 1 (MVP — implement in this feature):** Capture images at full resolution. No perspective correction. The LLM handles moderate angles. The spec requires fallback to raw image anyway (FR-006).

**Tier 2 (Enhancement — implement in this feature):** After capture, apply simple edge detection using grayscale thresholding on the `Bitmap`. If a quadrilateral is detected with high confidence, apply `Matrix.setPolyToPoly()` to de-warp. If not, save the raw image. This is automatic — no user interaction required.

**Edge Detection Algorithm (Tier 2):**
1. Convert bitmap to grayscale
2. Apply Gaussian blur to reduce noise
3. Apply adaptive threshold to get binary image
4. Find the largest quadrilateral contour
5. If found and confidence > threshold, compute perspective transform
6. Apply `Matrix.setPolyToPoly()` to map quad corners to rectangle
7. If not found, fall back to raw image

---

## R3: Multi-Step Capture Flow Architecture

### Decision: In-memory `CaptureSession` state machine in ViewModel

### Rationale

The spec explicitly states the Capture Session is "transient" and "not persisted to the database — exists only in-memory during the capture flow." This maps directly to a sealed class state machine in the CaptureViewModel:

```
BARCODE_SCAN → PRODUCT_IMAGE → NUTRITION_IMAGE → COMPLETE
                ↑ (Skip)                         ↓
                └────────────────────────────────→ (save entry)
```

The existing `CaptureScreen` + `CaptureViewModel` are modified to support this multi-step flow. The current single-capture behavior is replaced entirely (FR-013).

### Key Design Decisions

1. **No new navigation routes.** The capture flow is a single composable with internal step management, not three separate screens. This avoids navigation stack complexity and preserves camera lifecycle.

2. **Barcode scanning uses `ImageAnalysis` use case.** Runs concurrently with `Preview`. When a barcode is detected, the analyzer is removed and the flow advances.

3. **Product and nutrition image captures reuse the existing `ImageCapture` use case.** The shutter button triggers `takePicture()` as it does today, but the image is saved to a step-specific path.

4. **Known product short-circuit.** After barcode detection, query `FoodEntryDao` for the most recently updated ENRICHED entry with the same UPC. If found, copy its nutrition data to a new entry and return to daily summary immediately.

---

## R4: UPC Storage and Lookup

### Decision: Add `upc` column to `FoodEntryEntity` + `productImagePath` column

### Rationale

- The spec defines UPC as a property of the food entry, not a separate Product table. Local-only lookup against previously enriched entries with the same UPC.
- A separate Product/UPC table would be premature abstraction (Constitution II). The query `SELECT * FROM food_entries WHERE upc = :upc AND extractionState = 'ENRICHED' ORDER BY updatedAt DESC LIMIT 1` is sufficient.
- Two image paths needed: `imagePath` (existing, used for nutrition label) and `productImagePath` (new, for product front image).

### Alternatives Considered

| Option | Pros | Cons | Rejected Because |
|--------|------|------|-----------------|
| Separate `Product` table with UPC as primary key | Normalized, clean lookup | Premature abstraction — Constitution II forbids abstractions for single-consumer use cases. Would require a migration to create a new table + foreign key. | YAGNI. Flat columns on FoodEntryEntity serve the same purpose with simpler queries. |
| Store UPC only in a DataStore cache | Fast lookup | Loses data on app data clear; not queryable with SQL joins | Must be durable and queryable alongside entry data |

---

## R5: CameraX Multi-Use-Case Binding

### Decision: Bind Preview + ImageAnalysis (barcode step) or Preview + ImageCapture (image steps)

### Rationale

CameraX supports binding multiple use cases simultaneously, but the combination of `Preview + ImageAnalysis + ImageCapture` may exceed the guaranteed supported configuration on some devices. The safe approach:

- **Barcode step:** Bind `Preview + ImageAnalysis`. No shutter button. Barcode scanning is real-time.
- **Product image / Nutrition image steps:** Unbind `ImageAnalysis`, bind `Preview + ImageCapture`. Show shutter button.

This avoids the three-use-case limitation while keeping camera lifecycle simple. Rebinding is fast (< 100ms) and happens once per step transition.
