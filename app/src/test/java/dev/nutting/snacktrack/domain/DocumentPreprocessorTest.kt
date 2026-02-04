package dev.nutting.snacktrack.domain

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DocumentPreprocessorTest {

    @Test
    fun `given bitmap with clear rectangular region when detectQuad called then quadrilateral returned with confidence above 0_5`() {
        // Create a white rectangle on a dark background
        val bitmap = createRectangleBitmap(
            width = 500,
            height = 500,
            rectLeft = 75,
            rectTop = 75,
            rectRight = 425,
            rectBottom = 425,
            bgColor = Color.BLACK,
            rectColor = Color.WHITE,
        )

        val quad = DocumentPreprocessor.detectQuad(bitmap)

        assertNotNull("Expected a detected quad for clear rectangle", quad)
        assertTrue("Confidence should be > 0.5, was ${quad!!.confidence}", quad.confidence > 0.5f)
    }

    @Test
    fun `given bitmap with no clear edges when detectQuad called then null returned`() {
        // Create a uniform gray bitmap with no edges
        val bitmap = Bitmap.createBitmap(500, 500, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.GRAY)

        val quad = DocumentPreprocessor.detectQuad(bitmap)

        assertNull("Expected null for uniform image with no edges", quad)
    }

    @Test
    fun `given detected quad when correctPerspective called then output dimensions match expected`() {
        val source = Bitmap.createBitmap(500, 500, Bitmap.Config.ARGB_8888)
        Canvas(source).drawColor(Color.WHITE)

        // Define a quad that represents a 200x300 rectangle
        val quad = DocumentPreprocessor.DetectedQuad(
            topLeft = android.graphics.PointF(50f, 50f),
            topRight = android.graphics.PointF(250f, 50f),
            bottomRight = android.graphics.PointF(250f, 350f),
            bottomLeft = android.graphics.PointF(50f, 350f),
            confidence = 0.9f,
        )

        val result = DocumentPreprocessor.correctPerspective(source, quad)

        assertEquals("Output width should be ~200", 200, result.width)
        assertEquals("Output height should be ~300", 300, result.height)
    }

    @Test
    fun `preprocess returns original bitmap when detection fails`() {
        // Uniform image with no edges
        val bitmap = Bitmap.createBitmap(500, 500, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawColor(Color.GRAY)

        val result = DocumentPreprocessor.preprocess(bitmap)

        assertTrue("Preprocess should return original bitmap when no edges detected", result === bitmap)
    }

    private fun createRectangleBitmap(
        width: Int,
        height: Int,
        rectLeft: Int,
        rectTop: Int,
        rectRight: Int,
        rectBottom: Int,
        bgColor: Int,
        rectColor: Int,
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(bgColor)
        val paint = Paint().apply { color = rectColor; style = Paint.Style.FILL }
        canvas.drawRect(
            rectLeft.toFloat(),
            rectTop.toFloat(),
            rectRight.toFloat(),
            rectBottom.toFloat(),
            paint,
        )
        return bitmap
    }
}
