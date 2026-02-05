package dev.nutting.snacktrack.domain

import android.util.Log
import dev.nutting.snacktrack.data.local.dao.FoodEntryDao
import dev.nutting.snacktrack.data.local.entity.FoodEntryEntity
import dev.nutting.snacktrack.data.local.model.LocalModelStore
import dev.nutting.snacktrack.data.preferences.ProviderType
import dev.nutting.snacktrack.data.preferences.ServerConfigDataStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import dev.nutting.snacktrack.util.ImageCompressor
import java.io.File

class ExtractionProcessor(
    private val foodEntryDao: FoodEntryDao,
    private val nutritionExtractorFactory: (ProviderType) -> NutritionExtractor,
    private val capturesDir: File,
    private val defaultProvider: suspend () -> ProviderType,
    private val localInferenceProvider: LocalInferenceProvider,
    private val ocrPreprocessor: OcrPreprocessor,
    private val localModelStore: LocalModelStore,
    private val serverConfigDataStore: ServerConfigDataStore,
    private val apkPath: String,
) {
    companion object {
        private const val TAG = "ExtractionProcessor"
    }

    private val _currentEntryId = MutableStateFlow<Long?>(null)
    val currentEntryId: StateFlow<Long?> = _currentEntryId.asStateFlow()

    private var processingJob: Job? = null
    private var currentEntryJob: Job? = null

    fun start(scope: CoroutineScope) {
        processingJob = scope.launch {
            // Reset any entries stuck in EXTRACTING from a previous app kill
            val resetCount = foodEntryDao.getExtractingCount()
            if (resetCount > 0) {
                Log.w(TAG, "Resetting $resetCount stuck EXTRACTING entries to QUEUED")
                foodEntryDao.resetStuckExtractions()
            }

            foodEntryDao.getQueuedEntries().collectLatest { queuedEntries ->
                for (entry in queuedEntries) {
                    // Verify the entry still exists before processing
                    val current = foodEntryDao.getEntryById(entry.id) ?: continue
                    if (current.extractionState != "QUEUED") continue

                    currentEntryJob = launch {
                        processEntry(entry)
                    }
                    currentEntryJob?.join()
                }
            }
        }
    }

    /**
     * Cancel processing of a specific entry. If that entry is currently being
     * processed, cancels the extraction job. Also cancels the LLM engine if
     * a local provider is in use.
     */
    fun cancelEntry(entryId: Long) {
        if (_currentEntryId.value == entryId) {
            currentEntryJob?.cancel()
            localInferenceProvider.cancel()
            _currentEntryId.value = null
            Log.i(TAG, "Cancelled processing of entry $entryId")
        }
    }

    private suspend fun processEntry(entry: FoodEntryEntity) {
        val useOcr = entry.ocrPreprocessed != 0

        val provider = if (entry.extractionProvider != null) {
            try {
                ProviderType.valueOf(entry.extractionProvider)
            } catch (_: IllegalArgumentException) {
                defaultProvider()
            }
        } else {
            defaultProvider()
        }

        val now = System.currentTimeMillis()
        val modelName = entry.extractionModel
        foodEntryDao.markExtracting(entry.id, provider.name, modelName, now)
        _currentEntryId.value = entry.id
        Log.d(TAG, "Processing entry ${entry.id} with provider $provider, model=$modelName, ocr=$useOcr")

        try {
            // Ensure model is loaded for local provider
            if (provider == ProviderType.LOCAL) {
                val config = serverConfigDataStore.config.first()

                // Try to resolve model from entry, fall back to global config
                val model = if (modelName != null) {
                    val models = localModelStore.models.first()
                    models.find { it.name == modelName }
                } else {
                    null
                }

                val resolvedModel = if (model != null) {
                    model
                } else {
                    // Backward compat: fall back to global active model
                    val modelId = config.activeLocalModelId
                    if (modelId == null) {
                        foodEntryDao.failEntry(entry.id, "No local model selected. Go to Settings → Manage Models.", now)
                        Log.e(TAG, "Entry ${entry.id}: no active local model")
                        return
                    }
                    localModelStore.getById(modelId)
                }

                if (resolvedModel == null) {
                    foodEntryDao.failEntry(entry.id, "Selected model not found.", now)
                    Log.e(TAG, "Entry ${entry.id}: model not found")
                    return
                }
                localInferenceProvider.ensureModelLoaded(resolvedModel, apkPath, config.gpuOffloadPercent)
            }

            val imagePath = entry.imagePath
            if (imagePath == null) {
                foodEntryDao.failEntry(entry.id, "Captured image not found", now)
                Log.e(TAG, "Entry ${entry.id} has no imagePath")
                return
            }

            val imageFile = File(capturesDir, imagePath)
            if (!imageFile.exists()) {
                foodEntryDao.failEntry(entry.id, "Captured image not found", now)
                Log.e(TAG, "Image file not found: ${imageFile.absolutePath}")
                return
            }

            val rawBytes = imageFile.readBytes()
            val captureRes = entry.captureResolution ?: 1024
            val imageBytes = ImageCompressor.downscaleBytes(rawBytes, captureRes)
            val extractor = nutritionExtractorFactory(provider)

            val result = if (useOcr) {
                val ocrText = ocrPreprocessor.extractText(imageBytes)
                extractor.extractFromText(ocrText)
            } else {
                extractor.extract(imageBytes)
            }

            // Verify entry still exists before writing results (may have been deleted)
            if (foodEntryDao.getEntryById(entry.id) == null) {
                Log.w(TAG, "Entry ${entry.id} was deleted during extraction, skipping result")
                return
            }

            val completedAt = System.currentTimeMillis()
            result.fold(
                onSuccess = { extraction ->
                    foodEntryDao.enrichEntry(
                        id = entry.id,
                        productName = extraction.productName ?: "",
                        servingSize = extraction.servingSize,
                        calories = extraction.calories ?: 0,
                        proteinGrams = extraction.proteinGrams ?: 0.0,
                        carbsGrams = extraction.carbsGrams ?: 0.0,
                        fatGrams = extraction.fatGrams ?: 0.0,
                        updatedAt = completedAt,
                    )
                    Log.i(TAG, "Entry ${entry.id} enriched: ${extraction.productName}")
                },
                onFailure = { error ->
                    foodEntryDao.failEntry(
                        entry.id,
                        error.message ?: "Extraction failed",
                        completedAt,
                    )
                    Log.e(TAG, "Entry ${entry.id} failed: ${error.message}", error)
                },
            )
        } catch (e: CancellationException) {
            withContext(NonCancellable) {
                foodEntryDao.failEntry(entry.id, "Cancelled", System.currentTimeMillis())
                Log.i(TAG, "Entry ${entry.id} cancelled")
            }
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error processing entry ${entry.id}", e)
            // Entry may have been deleted — check before writing failure
            if (foodEntryDao.getEntryById(entry.id) != null) {
                foodEntryDao.failEntry(
                    entry.id,
                    "Extraction failed unexpectedly",
                    System.currentTimeMillis(),
                )
            }
        } finally {
            _currentEntryId.value = null
        }
    }
}
