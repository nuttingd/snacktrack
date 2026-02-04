package dev.nutting.snacktrack.domain

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PointF
import android.util.Log
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

object DocumentPreprocessor {

    private const val TAG = "DocumentPreprocessor"
    private const val PROCESSING_SIZE = 500
    private const val EDGE_THRESHOLD = 40
    private const val MIN_AREA_RATIO = 0.10f
    private const val MAX_AREA_RATIO = 0.90f
    private const val MIN_ANGLE_DEG = 60.0
    private const val MAX_ANGLE_DEG = 120.0
    private const val MIN_CONFIDENCE = 0.5f

    data class DetectedQuad(
        val topLeft: PointF,
        val topRight: PointF,
        val bottomRight: PointF,
        val bottomLeft: PointF,
        val confidence: Float,
    )

    fun preprocess(source: Bitmap): Bitmap {
        return try {
            Log.d(TAG, "Attempting document pre-processing for ${source.width}x${source.height}")
            val quad = detectQuad(source)
            if (quad != null) {
                Log.d(TAG, "Detected quad with confidence ${quad.confidence}")
                val corrected = correctPerspective(source, quad)
                Log.d(TAG, "Perspective correction applied")
                corrected
            } else {
                Log.d(TAG, "Document edges not detected, saving raw image")
                source
            }
        } catch (e: Exception) {
            Log.e(TAG, "Document pre-processing failed: ${e.message}", e)
            source
        }
    }

    internal fun detectQuad(source: Bitmap): DetectedQuad? {
        // Step 1: Grayscale
        val grayscale = toGrayscale(source)

        // Step 2: Downscale for processing
        val scale: Float
        val small: Bitmap
        val longestEdge = max(grayscale.width, grayscale.height)
        if (longestEdge > PROCESSING_SIZE) {
            scale = PROCESSING_SIZE.toFloat() / longestEdge
            val newW = (grayscale.width * scale).toInt()
            val newH = (grayscale.height * scale).toInt()
            small = Bitmap.createScaledBitmap(grayscale, newW, newH, true)
        } else {
            scale = 1f
            small = grayscale
        }

        val w = small.width
        val h = small.height

        // Step 3: Sobel-like edge detection
        val edgeMap = computeEdgeMap(small, w, h)

        // Step 4: Find contour points
        val edgePoints = mutableListOf<PointF>()
        for (y in 0 until h) {
            for (x in 0 until w) {
                if (edgeMap[y * w + x]) {
                    edgePoints.add(PointF(x.toFloat(), y.toFloat()))
                }
            }
        }

        if (edgePoints.size < 4) return null

        // Find the convex hull of edge points, then try to find a quad
        val hull = convexHull(edgePoints)
        if (hull.size < 4) return null

        // Simplify hull to 4 corners
        val quad = simplifyToQuad(hull, w, h) ?: return null

        // Scale corners back to original resolution
        val invScale = 1f / scale
        val scaledQuad = DetectedQuad(
            topLeft = PointF(quad.topLeft.x * invScale, quad.topLeft.y * invScale),
            topRight = PointF(quad.topRight.x * invScale, quad.topRight.y * invScale),
            bottomRight = PointF(quad.bottomRight.x * invScale, quad.bottomRight.y * invScale),
            bottomLeft = PointF(quad.bottomLeft.x * invScale, quad.bottomLeft.y * invScale),
            confidence = quad.confidence,
        )

        if (small !== grayscale) small.recycle()
        grayscale.recycle()

        return if (scaledQuad.confidence >= MIN_CONFIDENCE) scaledQuad else null
    }

    internal fun correctPerspective(source: Bitmap, quad: DetectedQuad): Bitmap {
        val dstWidth = max(
            distance(quad.topLeft, quad.topRight),
            distance(quad.bottomLeft, quad.bottomRight),
        ).toInt().coerceAtLeast(1)
        val dstHeight = max(
            distance(quad.topLeft, quad.bottomLeft),
            distance(quad.topRight, quad.bottomRight),
        ).toInt().coerceAtLeast(1)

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

    private fun toGrayscale(source: Bitmap): Bitmap {
        val grayscale = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(grayscale)
        val paint = Paint()
        paint.colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
        canvas.drawBitmap(source, 0f, 0f, paint)
        return grayscale
    }

    private fun computeEdgeMap(bitmap: Bitmap, w: Int, h: Int): BooleanArray {
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        // Extract luminance
        val lum = IntArray(w * h)
        for (i in pixels.indices) {
            val r = (pixels[i] shr 16) and 0xFF
            val g = (pixels[i] shr 8) and 0xFF
            val b = pixels[i] and 0xFF
            lum[i] = (0.299 * r + 0.587 * g + 0.114 * b).toInt()
        }

        // Sobel edge detection
        val edgeMap = BooleanArray(w * h)
        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                val gx = -lum[(y - 1) * w + (x - 1)] + lum[(y - 1) * w + (x + 1)] +
                    -2 * lum[y * w + (x - 1)] + 2 * lum[y * w + (x + 1)] +
                    -lum[(y + 1) * w + (x - 1)] + lum[(y + 1) * w + (x + 1)]
                val gy = -lum[(y - 1) * w + (x - 1)] - 2 * lum[(y - 1) * w + x] - lum[(y - 1) * w + (x + 1)] +
                    lum[(y + 1) * w + (x - 1)] + 2 * lum[(y + 1) * w + x] + lum[(y + 1) * w + (x + 1)]
                val magnitude = sqrt((gx * gx + gy * gy).toFloat())
                edgeMap[y * w + x] = magnitude > EDGE_THRESHOLD
            }
        }
        return edgeMap
    }

    private fun convexHull(points: List<PointF>): List<PointF> {
        if (points.size < 3) return points
        val sorted = points.sortedWith(compareBy({ it.x }, { it.y }))
        val lower = mutableListOf<PointF>()
        for (p in sorted) {
            while (lower.size >= 2 && cross(lower[lower.size - 2], lower.last(), p) <= 0) {
                lower.removeAt(lower.size - 1)
            }
            lower.add(p)
        }
        val upper = mutableListOf<PointF>()
        for (p in sorted.reversed()) {
            while (upper.size >= 2 && cross(upper[upper.size - 2], upper.last(), p) <= 0) {
                upper.removeAt(upper.size - 1)
            }
            upper.add(p)
        }
        lower.removeAt(lower.size - 1)
        upper.removeAt(upper.size - 1)
        return lower + upper
    }

    private fun cross(o: PointF, a: PointF, b: PointF): Float {
        return (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x)
    }

    private fun simplifyToQuad(hull: List<PointF>, imgWidth: Int, imgHeight: Int): DetectedQuad? {
        if (hull.size < 4) return null

        // Find the 4 points that maximize the enclosed area using Douglas-Peucker-like approach
        // or pick the 4 points farthest from centroid in each quadrant
        val cx = hull.map { it.x }.average().toFloat()
        val cy = hull.map { it.y }.average().toFloat()

        // Split hull points into quadrants relative to centroid
        var topLeft: PointF? = null
        var topRight: PointF? = null
        var bottomLeft: PointF? = null
        var bottomRight: PointF? = null
        var maxDistTL = -1f
        var maxDistTR = -1f
        var maxDistBL = -1f
        var maxDistBR = -1f

        for (p in hull) {
            val dist = distance(p, PointF(cx, cy))
            if (p.x <= cx && p.y <= cy && dist > maxDistTL) { topLeft = p; maxDistTL = dist }
            if (p.x > cx && p.y <= cy && dist > maxDistTR) { topRight = p; maxDistTR = dist }
            if (p.x <= cx && p.y > cy && dist > maxDistBL) { bottomLeft = p; maxDistBL = dist }
            if (p.x > cx && p.y > cy && dist > maxDistBR) { bottomRight = p; maxDistBR = dist }
        }

        if (topLeft == null || topRight == null || bottomLeft == null || bottomRight == null) return null

        // Validate the quad
        val corners = listOf(topLeft, topRight, bottomRight, bottomLeft)
        val quadArea = polygonArea(corners)
        val imageArea = (imgWidth * imgHeight).toFloat()
        val areaRatio = quadArea / imageArea

        if (areaRatio < MIN_AREA_RATIO || areaRatio > MAX_AREA_RATIO) return null

        // Check angles
        if (!isConvex(corners)) return null
        val angles = computeAngles(corners)
        if (angles.any { it < MIN_ANGLE_DEG || it > MAX_ANGLE_DEG }) return null

        // Confidence: based on how rectangular the quad is
        val avgAngle = angles.average()
        val angleDev = angles.map { abs(it - 90.0) }.average()
        val confidence = (1.0 - angleDev / 30.0).coerceIn(0.0, 1.0).toFloat()

        return DetectedQuad(topLeft, topRight, bottomRight, bottomLeft, confidence)
    }

    private fun isConvex(corners: List<PointF>): Boolean {
        val n = corners.size
        var sign = 0
        for (i in 0 until n) {
            val o = corners[i]
            val a = corners[(i + 1) % n]
            val b = corners[(i + 2) % n]
            val c = cross(o, a, b)
            if (c > 0) {
                if (sign < 0) return false
                sign = 1
            } else if (c < 0) {
                if (sign > 0) return false
                sign = -1
            }
        }
        return true
    }

    private fun computeAngles(corners: List<PointF>): List<Double> {
        val n = corners.size
        return (0 until n).map { i ->
            val prev = corners[(i + n - 1) % n]
            val curr = corners[i]
            val next = corners[(i + 1) % n]
            val v1x = (prev.x - curr.x).toDouble()
            val v1y = (prev.y - curr.y).toDouble()
            val v2x = (next.x - curr.x).toDouble()
            val v2y = (next.y - curr.y).toDouble()
            val dot = v1x * v2x + v1y * v2y
            val mag1 = sqrt(v1x * v1x + v1y * v1y)
            val mag2 = sqrt(v2x * v2x + v2y * v2y)
            val cosAngle = (dot / (mag1 * mag2)).coerceIn(-1.0, 1.0)
            Math.toDegrees(kotlin.math.acos(cosAngle))
        }
    }

    private fun polygonArea(corners: List<PointF>): Float {
        var area = 0f
        val n = corners.size
        for (i in 0 until n) {
            val j = (i + 1) % n
            area += corners[i].x * corners[j].y
            area -= corners[j].x * corners[i].y
        }
        return abs(area) / 2f
    }

    private fun distance(a: PointF, b: PointF): Float {
        val dx = a.x - b.x
        val dy = a.y - b.y
        return sqrt(dx * dx + dy * dy)
    }
}
