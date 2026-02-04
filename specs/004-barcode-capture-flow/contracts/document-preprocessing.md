# Contract: Document Pre-Processing

## Overview

Automatic perspective correction and edge cropping for captured product and nutrition label images. Uses Android's built-in `Matrix.setPolyToPoly()` with a simple edge detection algorithm. Falls back to saving the raw image when edges cannot be reliably detected (FR-005, FR-006).

## DocumentPreprocessor

**File:** `app/src/main/java/dev/nutting/snacktrack/domain/DocumentPreprocessor.kt`

```kotlin
object DocumentPreprocessor {

    data class DetectedQuad(
        val topLeft: PointF,
        val topRight: PointF,
        val bottomRight: PointF,
        val bottomLeft: PointF,
        val confidence: Float,  // 0.0 to 1.0
    )

    /**
     * Attempt to detect a document/label quadrilateral in the image and
     * apply perspective correction. Returns the corrected bitmap if a
     * quadrilateral is detected with sufficient confidence, or the
     * original bitmap if detection fails.
     */
    fun preprocess(source: Bitmap): Bitmap

    /**
     * Detect the largest quadrilateral in the image.
     * Returns null if no reliable quadrilateral is found.
     */
    internal fun detectQuad(source: Bitmap): DetectedQuad?

    /**
     * Apply perspective correction given detected corners.
     */
    internal fun correctPerspective(
        source: Bitmap,
        quad: DetectedQuad,
    ): Bitmap
}
```

## Edge Detection Algorithm

### Step 1: Grayscale Conversion

Convert the source bitmap to grayscale using `ColorMatrix`:

```kotlin
val grayscale = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
val canvas = Canvas(grayscale)
val paint = Paint()
paint.colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
canvas.drawBitmap(source, 0f, 0f, paint)
```

### Step 2: Downscale for Processing

Downscale to ~500px on the longest edge for faster processing. Edge coordinates are scaled back to original resolution.

### Step 3: Simple Edge Detection

1. Apply a 3x3 Sobel-like kernel by reading pixel luminance values.
2. Threshold strong edges (luminance gradient > threshold).
3. Find connected edge segments.
4. Find the largest convex quadrilateral that encloses a significant portion of the image.

### Step 4: Confidence Scoring

A detected quadrilateral is considered reliable when:
- It covers at least 10% and at most 90% of the image area.
- All four angles are between 60° and 120° (roughly rectangular).
- The quadrilateral is convex.

If confidence < 0.5, return `null` (fallback to raw image).

### Step 5: Perspective Correction

```kotlin
fun correctPerspective(source: Bitmap, quad: DetectedQuad): Bitmap {
    // Compute destination dimensions from quad
    val dstWidth = max(
        distance(quad.topLeft, quad.topRight),
        distance(quad.bottomLeft, quad.bottomRight),
    ).toInt()
    val dstHeight = max(
        distance(quad.topLeft, quad.bottomLeft),
        distance(quad.topRight, quad.bottomRight),
    ).toInt()

    val srcPoints = floatArrayOf(
        quad.topLeft.x, quad.topLeft.y,
        quad.topRight.x, quad.topRight.y,
        quad.bottomRight.x, quad.bottomRight.y,
        quad.bottomLeft.x, quad.bottomLeft.y,
    )
    val dstPoints = floatArrayOf(
        0f, 0f,
        dstWidth.toFloat(), 0f,
        dstWidth.toFloat(), dstHeight.toFloat(),
        0f, dstHeight.toFloat(),
    )

    val matrix = Matrix()
    matrix.setPolyToPoly(srcPoints, 0, dstPoints, 0, 4)

    val result = Bitmap.createBitmap(dstWidth, dstHeight, Bitmap.Config.ARGB_8888)
    Canvas(result).drawBitmap(source, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
    return result
}
```

## Integration with Capture Flow

### When Called

Document pre-processing runs immediately after each image capture (product image and nutrition image), before saving to disk:

```kotlin
// In CaptureViewModel, after photo is taken:
val rawBitmap = ImageCompressor.loadBitmap(context, uri)
val processedBitmap = DocumentPreprocessor.preprocess(rawBitmap)
// Save processedBitmap to captures dir
```

### Performance

- Edge detection runs on the downscaled image (~500px). Should complete in < 200ms.
- Perspective correction on the full-resolution image. Should complete in < 500ms.
- Total pre-processing: < 700ms per image.
- Runs on `Dispatchers.Default` via `viewModelScope.launch`.

### Fallback Behavior (FR-006)

If `detectQuad()` returns null (edges not found):
- The raw image is saved as-is.
- No error is shown to the user.
- The entry proceeds normally through the extraction pipeline.
- Log at DEBUG level: "Document edges not detected, saving raw image"

### Logging

| Level | When |
|-------|------|
| DEBUG | "Attempting document pre-processing for {filename}" |
| DEBUG | "Detected quad with confidence {conf} for {filename}" |
| DEBUG | "Document edges not detected, saving raw image for {filename}" |
| DEBUG | "Perspective correction applied for {filename}" |
| ERROR | "Document pre-processing failed: {exception}" (falls back to raw) |

## Testing

### DocumentPreprocessorTest

Tests use pre-prepared test bitmaps (programmatically generated):

1. **given a bitmap with a clear rectangular region, when detectQuad is called, then a quadrilateral is returned with confidence > 0.5**
2. **given a bitmap with no clear edges, when detectQuad is called, then null is returned**
3. **given a detected quadrilateral, when correctPerspective is called, then the output dimensions match the expected rectangle**
4. **given a bitmap where pre-processing fails with an exception, when preprocess is called, then the original bitmap is returned**
