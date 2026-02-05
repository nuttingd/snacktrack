package dev.nutting.snacktrack.domain

import dev.nutting.snacktrack.data.remote.model.NutritionExtraction

interface InferenceProvider {
    suspend fun extractNutrition(imageBytes: ByteArray, prompt: String): NutritionExtraction

    suspend fun extractNutritionFromText(text: String, prompt: String): NutritionExtraction {
        throw UnsupportedOperationException("Text-only extraction not supported by this provider")
    }
}
