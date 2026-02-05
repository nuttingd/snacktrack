package dev.nutting.snacktrack.data.remote

import android.util.Log
import dev.nutting.snacktrack.data.remote.model.ChatCompletionRequest
import dev.nutting.snacktrack.data.remote.model.ChatCompletionResponse
import dev.nutting.snacktrack.data.remote.model.ChatContent
import dev.nutting.snacktrack.data.remote.model.ChatMessage
import dev.nutting.snacktrack.data.remote.model.ContentPart
import dev.nutting.snacktrack.data.remote.model.ImageUrl
import dev.nutting.snacktrack.data.remote.model.ModelInfo
import dev.nutting.snacktrack.data.remote.model.ModelsResponse
import dev.nutting.snacktrack.data.remote.model.NutritionExtraction
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.headers
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import java.net.ConnectException
import java.net.UnknownHostException

open class LlmApiClient {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    companion object {
        private const val TAG = "LlmApiClient"
        private const val MAX_RETRIES = 3
        private const val INITIAL_BACKOFF_MS = 1000L

        private const val SYSTEM_PROMPT =
            "You are a nutrition label reader. Extract nutrition facts from the image. " +
            "Return ONLY a JSON object with these fields: productName (string), " +
            "servingSize (string or null), calories (integer), proteinGrams (number, one decimal), " +
            "carbsGrams (number, one decimal), fatGrams (number, one decimal). " +
            "If a field cannot be determined, use null. Do not include any text outside the JSON object."
    }

    private fun createClient(timeoutSeconds: Long): HttpClient = HttpClient(OkHttp) {
        install(ContentNegotiation) {
            json(this@LlmApiClient.json)
        }
        install(HttpTimeout) {
            val millis = timeoutSeconds * 1000
            requestTimeoutMillis = millis
            connectTimeoutMillis = millis
            socketTimeoutMillis = millis
        }
    }

    open suspend fun fetchModels(
        baseUrl: String,
        apiKey: String?,
        timeoutSeconds: Long = 60,
    ): List<ModelInfo> {
        val client = createClient(timeoutSeconds)
        return try {
            retryWithBackoff {
                val response = client.get("${baseUrl.trimEnd('/')}/v1/models") {
                    apiKey?.let { headers { append("Authorization", "Bearer $it") } }
                }
                when (response.status.value) {
                    in 200..299 -> response.body<ModelsResponse>().data
                    401 -> throw ApiException.Unauthorized()
                    429 -> {
                        val retryAfter = response.headers["Retry-After"]?.toLongOrNull()
                        throw ApiException.RateLimited(retryAfter)
                    }
                    in 500..599 -> throw ApiException.ServerError(response.status.value, response.bodyAsText().take(200))
                    else -> throw ApiException.ServerError(response.status.value, response.bodyAsText().take(200))
                }
            }
        } catch (e: ApiException) {
            throw e
        } catch (e: Exception) {
            throw mapException(e)
        } finally {
            client.close()
        }
    }

    open suspend fun extractNutrition(
        baseUrl: String,
        apiKey: String?,
        model: String,
        imageDataUrl: String,
        timeoutSeconds: Long = 120,
    ): NutritionExtraction {
        Log.d(TAG, "Starting nutrition extraction with model=$model")
        val client = createClient(timeoutSeconds)
        return try {
            val request = ChatCompletionRequest(
                model = model,
                messages = listOf(
                    ChatMessage(
                        role = "system",
                        content = ChatContent.Text(SYSTEM_PROMPT),
                    ),
                    ChatMessage(
                        role = "user",
                        content = ChatContent.Parts(
                            listOf(
                                ContentPart.ImagePart(ImageUrl(url = imageDataUrl)),
                                ContentPart.TextPart("Extract the nutrition facts from this label."),
                            )
                        ),
                    ),
                ),
                temperature = 0.0f,
                maxTokens = 256,
            )

            val response: ChatCompletionResponse = retryWithBackoff {
                val httpResponse = client.post("${baseUrl.trimEnd('/')}/v1/chat/completions") {
                    contentType(ContentType.Application.Json)
                    apiKey?.let { headers { append("Authorization", "Bearer $it") } }
                    setBody(request)
                }
                when (httpResponse.status.value) {
                    in 200..299 -> {
                        val result = httpResponse.body<ChatCompletionResponse>()
                        if (result.choices.isEmpty() || result.choices.first().message.content.isNullOrBlank()) {
                            throw ApiException.EmptyResponse()
                        }
                        result
                    }
                    401 -> throw ApiException.Unauthorized()
                    429 -> {
                        val retryAfter = httpResponse.headers["Retry-After"]?.toLongOrNull()
                        throw ApiException.RateLimited(retryAfter)
                    }
                    in 500..599 -> throw ApiException.ServerError(httpResponse.status.value, httpResponse.bodyAsText().take(200))
                    else -> throw ApiException.ServerError(httpResponse.status.value, httpResponse.bodyAsText().take(200))
                }
            }

            val content = response.choices.first().message.content!!
            Log.d(TAG, "Extraction complete, parsing response")
            parseExtraction(content)
        } catch (e: ApiException) {
            throw e
        } catch (e: Exception) {
            throw mapException(e)
        } finally {
            client.close()
        }
    }

    open suspend fun extractNutritionFromText(
        baseUrl: String,
        apiKey: String?,
        model: String,
        ocrText: String,
        timeoutSeconds: Long = 120,
    ): NutritionExtraction {
        Log.d(TAG, "Starting text-only nutrition extraction with model=$model")
        val client = createClient(timeoutSeconds)
        return try {
            val request = ChatCompletionRequest(
                model = model,
                messages = listOf(
                    ChatMessage(
                        role = "system",
                        content = ChatContent.Text(SYSTEM_PROMPT),
                    ),
                    ChatMessage(
                        role = "user",
                        content = ChatContent.Text(
                            "Extract the nutrition facts from this label text:\n\n$ocrText"
                        ),
                    ),
                ),
                temperature = 0.0f,
                maxTokens = 256,
            )

            val response: ChatCompletionResponse = retryWithBackoff {
                val httpResponse = client.post("${baseUrl.trimEnd('/')}/v1/chat/completions") {
                    contentType(ContentType.Application.Json)
                    apiKey?.let { headers { append("Authorization", "Bearer $it") } }
                    setBody(request)
                }
                when (httpResponse.status.value) {
                    in 200..299 -> {
                        val result = httpResponse.body<ChatCompletionResponse>()
                        if (result.choices.isEmpty() || result.choices.first().message.content.isNullOrBlank()) {
                            throw ApiException.EmptyResponse()
                        }
                        result
                    }
                    401 -> throw ApiException.Unauthorized()
                    429 -> {
                        val retryAfter = httpResponse.headers["Retry-After"]?.toLongOrNull()
                        throw ApiException.RateLimited(retryAfter)
                    }
                    in 500..599 -> throw ApiException.ServerError(httpResponse.status.value, httpResponse.bodyAsText().take(200))
                    else -> throw ApiException.ServerError(httpResponse.status.value, httpResponse.bodyAsText().take(200))
                }
            }

            val content = response.choices.first().message.content!!
            Log.d(TAG, "Text extraction complete, parsing response")
            parseExtraction(content)
        } catch (e: ApiException) {
            throw e
        } catch (e: Exception) {
            throw mapException(e)
        } finally {
            client.close()
        }
    }

    internal fun parseExtraction(content: String): NutritionExtraction {
        val cleaned = content
            .replace(Regex("```json\\s*"), "")
            .replace(Regex("```\\s*$"), "")
            .replace(Regex("^```\\s*"), "")
            .trim()
        return json.decodeFromString<NutritionExtraction>(cleaned)
    }

    private fun mapException(e: Throwable): ApiException {
        Log.e(TAG, "Mapping exception: ${e::class.simpleName}: ${e.message}", e)
        return when (e) {
            is ApiException -> e
            is HttpRequestTimeoutException -> ApiException.RequestTimeout(e)
            is UnknownHostException -> ApiException.NetworkUnavailable(e)
            is ConnectException -> ApiException.ConnectionRefused(e.message ?: "unknown host", e)
            is java.net.SocketTimeoutException -> ApiException.RequestTimeout(e)
            else -> {
                val msg = e.message ?: ""
                when {
                    msg.contains("Unable to resolve host", ignoreCase = true) -> ApiException.NetworkUnavailable(e)
                    msg.contains("Connection refused", ignoreCase = true) -> ApiException.ConnectionRefused("server", e)
                    msg.contains("timeout", ignoreCase = true) -> ApiException.RequestTimeout(e)
                    else -> throw e
                }
            }
        }
    }
}

internal suspend fun <T> retryWithBackoff(
    maxRetries: Int = 3,
    initialBackoffMs: Long = 1000L,
    block: suspend () -> T,
): T {
    var lastException: Exception? = null
    for (attempt in 0 until maxRetries) {
        try {
            return block()
        } catch (e: ApiException.RateLimited) {
            lastException = e
            val waitMs = (e.retryAfterSeconds?.times(1000))
                ?: (initialBackoffMs * (1L shl attempt))
            delay(waitMs.coerceAtMost(30_000))
        } catch (e: ApiException.ServerError) {
            if (e.statusCode in listOf(502, 503, 504) && attempt < maxRetries - 1) {
                lastException = e
                delay(initialBackoffMs * (1L shl attempt))
            } else {
                throw e
            }
        }
    }
    throw lastException!!
}
