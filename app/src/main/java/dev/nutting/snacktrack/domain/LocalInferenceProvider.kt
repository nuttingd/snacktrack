package dev.nutting.snacktrack.domain

import android.util.Log
import dev.nutting.snacktrack.data.local.model.LocalModel
import dev.nutting.snacktrack.data.remote.model.NutritionExtraction
import dev.nutting.snacktrack.llm.LlmEngine
import kotlinx.serialization.json.Json
import java.io.File

class LocalInferenceProvider(
    private val llmEngine: LlmEngine,
    private val modelsDir: File,
) : InferenceProvider {

    val inferenceProgress get() = llmEngine.progress
    val deviceInfo get() = llmEngine.deviceInfo

    companion object {
        private const val TAG = "LocalInferenceProvider"
    }

    private val json = Json { ignoreUnknownKeys = true }

    private var loadedGpuPercent: Int? = null

    suspend fun ensureModelLoaded(model: LocalModel, apkPath: String, gpuOffloadPercent: Int = 100) {
        if (llmEngine.isReady() && gpuOffloadPercent == loadedGpuPercent) return

        // Force reload if GPU percentage changed
        if (llmEngine.isReady() && gpuOffloadPercent != loadedGpuPercent) {
            Log.i(TAG, "GPU offload changed from $loadedGpuPercent% to $gpuOffloadPercent% — reloading model")
            llmEngine.unload()
        }

        llmEngine.init(apkPath)

        val modelPath = File(modelsDir, model.modelFileName).absolutePath
        val projectorPath = File(modelsDir, model.projectorFileName).absolutePath

        Log.i(TAG, "Loading model: ${model.name} (GPU offload: $gpuOffloadPercent%)")
        llmEngine.loadModel(modelPath, projectorPath, gpuOffloadPercent = gpuOffloadPercent)

        val state = llmEngine.state.value
        if (state is LlmEngine.State.Error) {
            throw ExtractionException.ParseFailure(RuntimeException(state.message))
        }
        loadedGpuPercent = gpuOffloadPercent
    }

    override suspend fun extractNutrition(imageBytes: ByteArray, prompt: String): NutritionExtraction {
        if (!llmEngine.isReady()) {
            throw ExtractionException.ServerUnreachable()
        }

        val rawOutput = llmEngine.infer(imageBytes, prompt)
        Log.d(TAG, "Raw LLM output: $rawOutput")

        val jsonStr = extractJsonFromResponse(rawOutput)
        return try {
            json.decodeFromString<NutritionExtraction>(jsonStr)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse LLM JSON output", e)
            throw ExtractionException.ParseFailure(e)
        }
    }

    override suspend fun extractNutritionFromText(text: String, prompt: String): NutritionExtraction {
        if (!llmEngine.isReady()) {
            throw ExtractionException.ServerUnreachable()
        }

        val textPrompt = buildString {
            append(prompt)
            append("\n\nHere is the text from the nutrition label:\n\n")
            append(text)
        }

        val rawOutput = llmEngine.inferText(textPrompt)
        Log.d(TAG, "Raw LLM output: $rawOutput")

        val jsonStr = extractJsonFromResponse(rawOutput)
        return try {
            json.decodeFromString<NutritionExtraction>(jsonStr)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse LLM JSON output", e)
            throw ExtractionException.ParseFailure(e)
        }
    }

    fun cancel() {
        llmEngine.cancel()
    }

    fun unload() {
        llmEngine.unload()
    }

    private fun extractJsonFromResponse(raw: String): String {
        val trimmed = raw.trim()

        // Try to find JSON object in the response
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        if (start >= 0 && end > start) {
            return trimmed.substring(start, end + 1)
        }

        return trimmed
    }
}
