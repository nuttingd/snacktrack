package dev.nutting.snacktrack.domain

import android.util.Log
import dev.nutting.snacktrack.data.remote.model.NutritionExtraction
import kotlin.coroutines.cancellation.CancellationException

class NutritionExtractor(
    private val provider: InferenceProvider,
) {

    companion object {
        private const val TAG = "NutritionExtractor"

        const val SYSTEM_PROMPT =
            "You are a nutrition label reader. Extract nutrition facts from the image. " +
            "Return ONLY a JSON object with these fields: productName (string), " +
            "servingSize (string or null), calories (integer), proteinGrams (number, one decimal), " +
            "carbsGrams (number, one decimal), fatGrams (number, one decimal). " +
            "If a field cannot be determined, use null. Do not include any text outside the JSON object."

        const val PRODUCT_NAME_PROMPT =
            "You are a product identifier. Look at the product packaging image and identify the product name. " +
            "Return ONLY a JSON object with one field: productName (string). " +
            "Do not include any text outside the JSON object."
    }

    suspend fun extract(imageBytes: ByteArray): Result<NutritionExtraction> {
        return try {
            val extraction = provider.extractNutrition(imageBytes, SYSTEM_PROMPT)
            if (extraction.allNull()) {
                Result.failure(ExtractionException.NoDataFound())
            } else {
                Result.success(extraction)
            }
        } catch (e: ExtractionException) {
            Log.e(TAG, "Extraction error", e)
            Result.failure(e)
        } catch (e: kotlinx.serialization.SerializationException) {
            Log.e(TAG, "Failed to parse LLM response", e)
            Result.failure(ExtractionException.ParseFailure(e))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error during extraction", e)
            Result.failure(e)
        }
    }

    suspend fun extractProductName(imageBytes: ByteArray): Result<NutritionExtraction> {
        return try {
            val extraction = provider.extractNutrition(imageBytes, PRODUCT_NAME_PROMPT)
            Result.success(extraction)
        } catch (e: ExtractionException) {
            Log.e(TAG, "Product name extraction error", e)
            Result.failure(e)
        } catch (e: kotlinx.serialization.SerializationException) {
            Log.e(TAG, "Failed to parse LLM response for product name", e)
            Result.failure(ExtractionException.ParseFailure(e))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error during product name extraction", e)
            Result.failure(e)
        }
    }

    suspend fun extractFromText(text: String): Result<NutritionExtraction> {
        return try {
            val extraction = provider.extractNutritionFromText(text, SYSTEM_PROMPT)
            if (extraction.allNull()) {
                Result.failure(ExtractionException.NoDataFound())
            } else {
                Result.success(extraction)
            }
        } catch (e: ExtractionException) {
            Log.e(TAG, "Text extraction error", e)
            Result.failure(e)
        } catch (e: kotlinx.serialization.SerializationException) {
            Log.e(TAG, "Failed to parse LLM response", e)
            Result.failure(ExtractionException.ParseFailure(e))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error during text extraction", e)
            Result.failure(e)
        }
    }

    private fun NutritionExtraction.allNull(): Boolean =
        productName == null && servingSize == null && calories == null &&
            proteinGrams == null && carbsGrams == null && fatGrams == null
}
