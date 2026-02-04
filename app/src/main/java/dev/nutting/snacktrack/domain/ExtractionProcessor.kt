package dev.nutting.snacktrack.domain

import android.util.Log
import dev.nutting.snacktrack.data.local.dao.ProductDao
import dev.nutting.snacktrack.data.local.entity.ProductEntity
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
    private val productDao: ProductDao,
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

    private val _currentProductId = MutableStateFlow<Long?>(null)
    val currentProductId: StateFlow<Long?> = _currentProductId.asStateFlow()

    private var processingJob: Job? = null
    private var currentProductJob: Job? = null

    fun start(scope: CoroutineScope) {
        processingJob = scope.launch {
            // Reset any products stuck in EXTRACTING from a previous app kill
            val resetCount = productDao.getExtractingCount()
            if (resetCount > 0) {
                Log.w(TAG, "Resetting $resetCount stuck EXTRACTING products to QUEUED")
                productDao.resetStuckExtractions()
            }

            productDao.getQueuedProducts().collectLatest { queuedProducts ->
                for (product in queuedProducts) {
                    // Verify the product still exists before processing
                    val current = productDao.getProductById(product.id) ?: continue
                    if (current.extractionState != "QUEUED") continue

                    currentProductJob = launch {
                        processProduct(product)
                    }
                    currentProductJob?.join()
                }
            }
        }
    }

    /**
     * Cancel processing of a specific product. If that product is currently being
     * processed, cancels the extraction job. Also cancels the LLM engine if
     * a local provider is in use.
     */
    fun cancelProduct(productId: Long) {
        if (_currentProductId.value == productId) {
            currentProductJob?.cancel()
            localInferenceProvider.cancel()
            _currentProductId.value = null
            Log.i(TAG, "Cancelled processing of product $productId")
        }
    }

    private suspend fun processProduct(product: ProductEntity) {
        val useOcr = product.ocrPreprocessed != 0

        val provider = if (product.extractionProvider != null) {
            try {
                ProviderType.valueOf(product.extractionProvider)
            } catch (_: IllegalArgumentException) {
                defaultProvider()
            }
        } else {
            defaultProvider()
        }

        val now = System.currentTimeMillis()
        val modelName = product.extractionModel
        productDao.markExtracting(product.id, provider.name, modelName, now)
        _currentProductId.value = product.id
        Log.d(TAG, "Processing product ${product.id} with provider $provider, model=$modelName, ocr=$useOcr")

        try {
            // Ensure model is loaded for local provider
            if (provider == ProviderType.LOCAL) {
                val config = serverConfigDataStore.config.first()

                // Try to resolve model from product, fall back to global config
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
                        productDao.failProduct(product.id, "No local model selected. Go to Settings → Manage Models.", now)
                        Log.e(TAG, "Product ${product.id}: no active local model")
                        return
                    }
                    localModelStore.getById(modelId)
                }

                if (resolvedModel == null) {
                    productDao.failProduct(product.id, "Selected model not found.", now)
                    Log.e(TAG, "Product ${product.id}: model not found")
                    return
                }
                localInferenceProvider.ensureModelLoaded(resolvedModel, apkPath, config.gpuOffloadPercent)
            }

            val nutritionImagePath = product.nutritionImagePath
            if (nutritionImagePath == null) {
                productDao.failProduct(product.id, "Captured image not found", now)
                Log.e(TAG, "Product ${product.id} has no nutritionImagePath")
                return
            }

            val imageFile = File(capturesDir, nutritionImagePath)
            if (!imageFile.exists()) {
                productDao.failProduct(product.id, "Captured image not found", now)
                Log.e(TAG, "Image file not found: ${imageFile.absolutePath}")
                return
            }

            val rawBytes = imageFile.readBytes()
            val captureRes = product.captureResolution ?: 1024
            val imageBytes = ImageCompressor.downscaleBytes(rawBytes, captureRes)
            val extractor = nutritionExtractorFactory(provider)

            // Dual-image: extract product name from product image, nutrition from nutrition image
            val productNameFromImage = if (product.productImagePath != null) {
                val productFile = File(capturesDir, product.productImagePath)
                if (productFile.exists()) {
                    val productRaw = productFile.readBytes()
                    val productBytes = ImageCompressor.downscaleBytes(productRaw, captureRes)
                    val nameResult = extractor.extractProductName(productBytes)
                    nameResult.getOrNull()?.productName
                } else {
                    Log.w(TAG, "Product image file not found: ${productFile.absolutePath}")
                    null
                }
            } else {
                null
            }

            val result = if (useOcr) {
                val ocrText = ocrPreprocessor.extractText(imageBytes)
                extractor.extractFromText(ocrText)
            } else {
                extractor.extract(imageBytes)
            }

            // Merge product name from product image if available
            val mergedResult = if (productNameFromImage != null) {
                result.map { extraction ->
                    extraction.copy(productName = productNameFromImage)
                }
            } else {
                result
            }

            // Verify product still exists before writing results (may have been deleted)
            if (productDao.getProductById(product.id) == null) {
                Log.w(TAG, "Product ${product.id} was deleted during extraction, skipping result")
                return
            }

            val completedAt = System.currentTimeMillis()
            mergedResult.fold(
                onSuccess = { extraction ->
                    productDao.enrichProduct(
                        id = product.id,
                        productName = extraction.productName ?: "",
                        servingSize = extraction.servingSize,
                        calories = extraction.calories ?: 0,
                        proteinGrams = extraction.proteinGrams ?: 0.0,
                        carbsGrams = extraction.carbsGrams ?: 0.0,
                        fatGrams = extraction.fatGrams ?: 0.0,
                        updatedAt = completedAt,
                    )
                    Log.i(TAG, "Product ${product.id} enriched: ${extraction.productName}")
                },
                onFailure = { error ->
                    productDao.failProduct(
                        product.id,
                        error.message ?: "Extraction failed",
                        completedAt,
                    )
                    Log.e(TAG, "Product ${product.id} failed: ${error.message}", error)
                },
            )
        } catch (e: CancellationException) {
            withContext(NonCancellable) {
                productDao.failProduct(product.id, "Cancelled", System.currentTimeMillis())
                Log.i(TAG, "Product ${product.id} cancelled")
            }
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error processing product ${product.id}", e)
            // Product may have been deleted — check before writing failure
            if (productDao.getProductById(product.id) != null) {
                productDao.failProduct(
                    product.id,
                    "Extraction failed unexpectedly",
                    System.currentTimeMillis(),
                )
            }
        } finally {
            _currentProductId.value = null
        }
    }
}
