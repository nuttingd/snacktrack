package dev.nutting.snacktrack.domain

import android.util.Base64
import dev.nutting.snacktrack.data.preferences.ApiKeyStore
import dev.nutting.snacktrack.data.preferences.ServerConfigDataStore
import dev.nutting.snacktrack.data.remote.ApiException
import dev.nutting.snacktrack.data.remote.LlmApiClient
import dev.nutting.snacktrack.data.remote.model.NutritionExtraction
import kotlinx.coroutines.flow.first

class RemoteInferenceProvider(
    private val llmApiClient: LlmApiClient,
    private val serverConfigDataStore: ServerConfigDataStore,
    private val apiKeyStore: ApiKeyStore,
) : InferenceProvider {

    override suspend fun extractNutrition(imageBytes: ByteArray, prompt: String): NutritionExtraction {
        val config = serverConfigDataStore.config.first()
        val apiKey = if (config.hasApiKey) apiKeyStore.getApiKey().first() else null

        val base64 = Base64.encodeToString(imageBytes, Base64.NO_WRAP)
        val dataUrl = "data:image/jpeg;base64,$base64"

        try {
            return llmApiClient.extractNutrition(
                baseUrl = config.baseUrl,
                apiKey = apiKey,
                model = config.model,
                imageDataUrl = dataUrl,
                timeoutSeconds = config.timeoutSeconds.toLong(),
            )
        } catch (e: ApiException) {
            throw mapToExtractionException(e)
        }
    }

    override suspend fun extractNutritionFromText(text: String, prompt: String): NutritionExtraction {
        val config = serverConfigDataStore.config.first()
        val apiKey = if (config.hasApiKey) apiKeyStore.getApiKey().first() else null

        try {
            return llmApiClient.extractNutritionFromText(
                baseUrl = config.baseUrl,
                apiKey = apiKey,
                model = config.model,
                ocrText = text,
                timeoutSeconds = config.timeoutSeconds.toLong(),
            )
        } catch (e: ApiException) {
            throw mapToExtractionException(e)
        }
    }

    private fun mapToExtractionException(e: ApiException): ExtractionException = when (e) {
        is ApiException.Unauthorized -> ExtractionException.InvalidApiKey()
        is ApiException.RateLimited -> ExtractionException.ServerBusy()
        is ApiException.ConnectionRefused -> ExtractionException.ServerUnreachable()
        is ApiException.RequestTimeout -> ExtractionException.Timeout()
        is ApiException.NetworkUnavailable -> ExtractionException.NoNetwork()
        is ApiException.EmptyResponse -> ExtractionException.NoDataFound()
        is ApiException.ServerError -> ExtractionException.ServerBusy()
    }
}
