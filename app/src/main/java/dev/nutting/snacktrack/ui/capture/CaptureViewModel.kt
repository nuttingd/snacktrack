package dev.nutting.snacktrack.ui.capture

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.nutting.snacktrack.data.local.dao.FoodItemDao
import dev.nutting.snacktrack.data.local.dao.ProductDao
import dev.nutting.snacktrack.data.local.entity.EntrySource
import dev.nutting.snacktrack.data.local.entity.FoodItemEntity
import dev.nutting.snacktrack.data.local.entity.Meal
import dev.nutting.snacktrack.data.local.entity.ProductEntity
import dev.nutting.snacktrack.data.local.model.DownloadStatus
import dev.nutting.snacktrack.data.local.model.LocalModelStore
import dev.nutting.snacktrack.data.preferences.ProviderType
import dev.nutting.snacktrack.data.preferences.ServerConfigDataStore
import dev.nutting.snacktrack.domain.DocumentPreprocessor
import dev.nutting.snacktrack.util.ImageCompressor
import dev.nutting.snacktrack.util.nearestMeal
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter

enum class CaptureStep {
    BARCODE_SCAN,
    PRODUCT_IMAGE,
    NUTRITION_IMAGE,
}

data class CaptureSession(
    val step: CaptureStep = CaptureStep.BARCODE_SCAN,
    val scannedUpc: String? = null,
    val productImageFilename: String? = null,
    val nutritionImageFilename: String? = null,
    val isProcessing: Boolean = false,
)

data class ProviderModelOption(
    val provider: ProviderType,
    val modelName: String,
    val modelId: String?,
    val enabled: Boolean = true,
)

data class CaptureUiState(
    val selectedDate: LocalDate = LocalDate.now(),
    val selectedMeal: Meal = nearestMeal(),
    val selectedProvider: ProviderType? = null,
    val selectedModel: String = "",
    val selectedModelId: String? = null,
    val ocrEnabled: Boolean = false,
    val gpuOffloadPercent: Int = 80,
    val captureResolution: Int = 1024,
    val captureCount: Int = 0,
    val lastCaptureTimestamp: Long? = null,
    val errorMessage: String? = null,
    val providerModelOptions: List<ProviderModelOption> = emptyList(),
    val captureSession: CaptureSession = CaptureSession(),
    val matchedProduct: ProductEntity? = null,
)

class CaptureViewModel(
    private val productDao: ProductDao,
    private val foodItemDao: FoodItemDao,
    private val capturesDir: File,
    private val serverConfigDataStore: ServerConfigDataStore,
    private val localModelStore: LocalModelStore,
) : ViewModel() {

    companion object {
        private const val TAG = "CaptureViewModel"
    }

    private val _uiState = MutableStateFlow(CaptureUiState())
    val uiState: StateFlow<CaptureUiState> = _uiState.asStateFlow()

    private val _navigateBack = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val navigateBack: SharedFlow<Unit> = _navigateBack.asSharedFlow()

    init {
        viewModelScope.launch {
            val config = serverConfigDataStore.config.first()
            val localModels = localModelStore.models.first()

            val options = mutableListOf<ProviderModelOption>()

            // Remote options
            if (config.baseUrl.isNotEmpty() && config.remoteModelList.isNotEmpty()) {
                config.remoteModelList.forEach { modelId ->
                    options.add(ProviderModelOption(ProviderType.REMOTE, modelId, null, enabled = true))
                }
            } else {
                options.add(ProviderModelOption(ProviderType.REMOTE, "Remote (not configured)", null, enabled = false))
            }

            // Local options
            val downloadedModels = localModels.filter { it.downloadStatus == DownloadStatus.COMPLETE }
            if (downloadedModels.isNotEmpty()) {
                downloadedModels.forEach { model ->
                    options.add(ProviderModelOption(ProviderType.LOCAL, model.name, model.id, enabled = true))
                }
            } else {
                options.add(ProviderModelOption(ProviderType.LOCAL, "On-Device (no models)", null, enabled = false))
            }

            // Pre-select from sticky config
            val preSelected = when (config.providerType) {
                ProviderType.REMOTE -> options.find { it.provider == ProviderType.REMOTE && it.modelName == config.model && it.enabled }
                ProviderType.LOCAL -> options.find { it.provider == ProviderType.LOCAL && it.modelId == config.activeLocalModelId && it.enabled }
            } ?: options.firstOrNull { it.enabled }

            _uiState.update {
                it.copy(
                    selectedProvider = preSelected?.provider,
                    selectedModel = preSelected?.modelName ?: "",
                    selectedModelId = preSelected?.modelId,
                    ocrEnabled = config.ocrEnabled,
                    gpuOffloadPercent = config.gpuOffloadPercent,
                    captureResolution = config.captureResolution,
                    providerModelOptions = options,
                )
            }
        }
    }

    fun setProviderModel(option: ProviderModelOption) {
        _uiState.update {
            it.copy(
                selectedProvider = option.provider,
                selectedModel = option.modelName,
                selectedModelId = option.modelId,
            )
        }
        viewModelScope.launch {
            serverConfigDataStore.saveProviderType(option.provider)
            when (option.provider) {
                ProviderType.REMOTE -> serverConfigDataStore.saveModel(option.modelName)
                ProviderType.LOCAL -> serverConfigDataStore.saveActiveLocalModelId(option.modelId)
            }
        }
    }

    fun setGpuOffloadPercent(percent: Int) {
        _uiState.update { it.copy(gpuOffloadPercent = percent) }
        viewModelScope.launch {
            serverConfigDataStore.saveGpuOffloadPercent(percent)
        }
    }

    fun setCaptureResolution(resolution: Int) {
        _uiState.update { it.copy(captureResolution = resolution) }
        viewModelScope.launch {
            serverConfigDataStore.saveCaptureResolution(resolution)
        }
    }

    fun setOcrEnabled(enabled: Boolean) {
        _uiState.update { it.copy(ocrEnabled = enabled) }
        viewModelScope.launch {
            serverConfigDataStore.saveOcrEnabled(enabled)
        }
    }

    fun setDate(date: LocalDate) {
        _uiState.update { it.copy(selectedDate = date) }
    }

    fun setMeal(meal: Meal) {
        _uiState.update { it.copy(selectedMeal = meal) }
    }

    fun onBarcodeDetected(rawValue: String, format: Int) {
        val session = _uiState.value.captureSession
        if (session.isProcessing) return

        _uiState.update {
            it.copy(captureSession = it.captureSession.copy(isProcessing = true))
        }

        viewModelScope.launch {
            try {
                Log.d(TAG, "Barcode detected: $rawValue (format=$format)")
                val existingProduct = productDao.getProductByUpc(rawValue)

                if (existingProduct != null && existingProduct.extractionState == "ENRICHED") {
                    // Known enriched product: show serving prompt instead of inserting immediately
                    Log.i(TAG, "Known product matched: ${existingProduct.id} (UPC $rawValue), showing serving prompt")
                    _uiState.update {
                        it.copy(matchedProduct = existingProduct)
                        // isProcessing stays true to block scanner while dialog is shown
                    }
                } else {
                    // New or non-enriched product: advance to PRODUCT_IMAGE step
                    Log.d(TAG, "New/non-enriched product UPC $rawValue, advancing to PRODUCT_IMAGE")
                    _uiState.update {
                        it.copy(
                            captureSession = it.captureSession.copy(
                                step = CaptureStep.PRODUCT_IMAGE,
                                scannedUpc = rawValue,
                                isProcessing = false,
                            )
                        )
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to process barcode $rawValue", e)
                _uiState.update {
                    it.copy(
                        errorMessage = "Failed to process barcode.",
                        captureSession = it.captureSession.copy(isProcessing = false),
                    )
                }
            }
        }
    }

    fun onProductImageCaptured(uri: Uri, appContext: android.content.Context) {
        viewModelScope.launch {
            try {
                val now = System.currentTimeMillis()
                val filename = "product_$now.jpg"
                val destFile = File(capturesDir, filename)

                val bitmap = ImageCompressor.loadBitmap(appContext, uri)
                if (bitmap == null) {
                    _uiState.update { it.copy(errorMessage = "Failed to process image.") }
                    return@launch
                }
                val processed = DocumentPreprocessor.preprocess(bitmap)
                val imageBytes = ImageCompressor.compressBitmap(processed)
                if (processed !== bitmap) processed.recycle()
                bitmap.recycle()
                destFile.writeBytes(imageBytes)

                Log.d(TAG, "Product image saved: $filename")
                _uiState.update {
                    it.copy(
                        captureSession = it.captureSession.copy(
                            productImageFilename = filename,
                            step = CaptureStep.NUTRITION_IMAGE,
                        ),
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to save product image", e)
                _uiState.update { it.copy(errorMessage = "Failed to save product image.") }
            }
        }
    }

    fun onNutritionImageCaptured(uri: Uri, appContext: android.content.Context) {
        viewModelScope.launch {
            try {
                val now = System.currentTimeMillis()
                val filename = "nutrition_$now.jpg"
                val destFile = File(capturesDir, filename)

                val bitmap = ImageCompressor.loadBitmap(appContext, uri)
                if (bitmap == null) {
                    _uiState.update { it.copy(errorMessage = "Failed to process image.") }
                    return@launch
                }
                val processed = DocumentPreprocessor.preprocess(bitmap)
                val imageBytes = ImageCompressor.compressBitmap(processed)
                if (processed !== bitmap) processed.recycle()
                bitmap.recycle()
                destFile.writeBytes(imageBytes)

                val state = _uiState.value
                val session = state.captureSession
                Log.d(TAG, "Nutrition image saved: $filename, creating product + item")

                val product = ProductEntity(
                    productName = "",
                    servingSize = null,
                    calories = 0,
                    proteinGrams = 0.0,
                    carbsGrams = 0.0,
                    fatGrams = 0.0,
                    upc = session.scannedUpc,
                    productImagePath = session.productImageFilename,
                    nutritionImagePath = filename,
                    source = EntrySource.LABEL_SCAN.name,
                    extractionState = "QUEUED",
                    extractionProvider = state.selectedProvider?.name,
                    extractionModel = state.selectedModel.ifEmpty { null },
                    ocrPreprocessed = if (state.ocrEnabled) 1 else 0,
                    gpuOffloadPercent = if (state.selectedProvider == ProviderType.LOCAL) state.gpuOffloadPercent else null,
                    captureResolution = state.captureResolution,
                    createdAt = now,
                    updatedAt = now,
                )
                val productId = productDao.insertProduct(product)

                val item = FoodItemEntity(
                    productId = productId,
                    date = state.selectedDate.format(DateTimeFormatter.ISO_LOCAL_DATE),
                    meal = state.selectedMeal.name,
                    servings = 1.0,
                    createdAt = now,
                    updatedAt = now,
                )
                foodItemDao.insertItem(item)
                Log.i(TAG, "Product $productId + item created, nutrition=$filename, upc=${session.scannedUpc}")

                _uiState.update {
                    it.copy(
                        captureCount = it.captureCount + 1,
                        lastCaptureTimestamp = now,
                        captureSession = CaptureSession(),
                        errorMessage = null,
                    )
                }
                _navigateBack.tryEmit(Unit)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to save nutrition image", e)
                _uiState.update { it.copy(errorMessage = "Failed to save capture.") }
            }
        }
    }

    fun onSkipBarcode() {
        _uiState.update {
            it.copy(
                captureSession = it.captureSession.copy(
                    step = CaptureStep.PRODUCT_IMAGE,
                    scannedUpc = null,
                ),
            )
        }
    }

    fun onBackPressed() {
        val session = _uiState.value.captureSession
        val previousStep = when (session.step) {
            CaptureStep.NUTRITION_IMAGE -> CaptureStep.PRODUCT_IMAGE
            CaptureStep.PRODUCT_IMAGE -> CaptureStep.BARCODE_SCAN
            CaptureStep.BARCODE_SCAN -> return // Should not happen; outer nav handles this
        }
        _uiState.update {
            it.copy(captureSession = it.captureSession.copy(step = previousStep))
        }
    }

    fun confirmMatchedProduct(servings: Double) {
        val product = _uiState.value.matchedProduct ?: return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val state = _uiState.value
            val item = FoodItemEntity(
                productId = product.id,
                date = state.selectedDate.format(DateTimeFormatter.ISO_LOCAL_DATE),
                meal = state.selectedMeal.name,
                servings = servings,
                createdAt = now,
                updatedAt = now,
            )
            foodItemDao.insertItem(item)
            Log.i(TAG, "Confirmed matched product ${product.id} with servings=$servings")
            _uiState.update {
                it.copy(
                    matchedProduct = null,
                    captureCount = it.captureCount + 1,
                    lastCaptureTimestamp = now,
                )
            }
            _navigateBack.tryEmit(Unit)
        }
    }

    fun dismissMatchedProduct() {
        _uiState.update {
            it.copy(
                matchedProduct = null,
                captureSession = it.captureSession.copy(isProcessing = false),
            )
        }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }
}
