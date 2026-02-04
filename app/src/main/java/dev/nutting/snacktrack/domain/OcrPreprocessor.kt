package dev.nutting.snacktrack.domain

import android.graphics.BitmapFactory
import android.util.Log
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await

class OcrPreprocessor {

    companion object {
        private const val TAG = "OcrPreprocessor"
    }

    private val textRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun extractText(imageBytes: ByteArray): String {
        val bitmap = BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
            ?: throw ExtractionException.ParseFailure(RuntimeException("Failed to decode image"))

        val inputImage = InputImage.fromBitmap(bitmap, 0)
        val visionText = try {
            textRecognizer.process(inputImage).await()
        } catch (e: Exception) {
            Log.e(TAG, "ML Kit OCR failed", e)
            throw ExtractionException.ParseFailure(e)
        }

        val ocrText = visionText.text.trim()
        Log.d(TAG, "OCR result (${ocrText.length} chars): ${ocrText.take(200)}")

        if (ocrText.isEmpty()) {
            throw ExtractionException.NoDataFound(
                "Could not read label text. Try without OCR or enter manually."
            )
        }

        return ocrText
    }
}
