package dev.nutting.snacktrack.ui.product

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.nutting.snacktrack.data.local.dao.ProductDao
import dev.nutting.snacktrack.data.local.entity.EntrySource
import dev.nutting.snacktrack.data.local.entity.ProductEntity
import dev.nutting.snacktrack.data.local.model.LocalModelStore
import dev.nutting.snacktrack.data.preferences.ProviderType
import dev.nutting.snacktrack.data.preferences.ServerConfigDataStore
import dev.nutting.snacktrack.domain.DocumentPreprocessor
import dev.nutting.snacktrack.domain.ExtractionProcessor
import dev.nutting.snacktrack.domain.LocalInferenceProvider
import dev.nutting.snacktrack.util.ImageCompressor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class ProductUiState(
    val productName: String = "",
    val servingSize: String = "",
    val calories: String = "",
    val protein: String = "",
    val carbs: String = "",
    val fat: String = "",
    val isValid: Boolean = false,
    val validationErrors: Map<String, String> = emptyMap(),
    val isSaved: Boolean = false,
    val isDeleted: Boolean = false,
    val isCreateMode: Boolean = false,
    val productId: Long? = null,
    val upc: String? = null,
    val productImagePath: String? = null,
    val nutritionImagePath: String? = null,
    val source: String = EntrySource.LABEL_SCAN.name,
    val extractionState: String? = null,
    val extractionError: String? = null,
    val extractionProvider: String? = null,
    val extractionModel: String? = null,
    val ocrPreprocessed: Boolean = false,
    val gpuOffloadPercent: Int? = null,
    val captureResolution: Int? = null,
    val elapsedSeconds: Int = 0,
    val inferencePhase: String? = null,
    val inferenceTokens: Int = 0,
    val inferenceTextBuffer: String = "",
    val deviceInfo: String = "",
    val perfInfo: String = "",
)

class ProductViewModel(
    private val productDao: ProductDao,
    private val localInferenceProvider: LocalInferenceProvider? = null,
    private val extractionProcessor: ExtractionProcessor? = null,
    private val capturesDir: File? = null,
    private val serverConfigDataStore: ServerConfigDataStore? = null,
    private val localModelStore: LocalModelStore? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProductUiState())
    val uiState: StateFlow<ProductUiState> = _uiState.asStateFlow()

    private var timerJob: Job? = null
    private var progressJob: Job? = null
    private var formPrefilled = false

    fun loadProduct(productId: Long) {
        viewModelScope.launch {
            productDao.getProductByIdFlow(productId).filterNotNull().collect { product ->
                _uiState.update {
                    it.copy(
                        productId = product.id,
                        upc = product.upc,
                        productImagePath = product.productImagePath,
                        nutritionImagePath = product.nutritionImagePath,
                        source = product.source,
                        extractionState = product.extractionState,
                        extractionError = product.extractionError,
                        extractionProvider = product.extractionProvider,
                        extractionModel = product.extractionModel,
                        ocrPreprocessed = product.ocrPreprocessed != 0,
                        gpuOffloadPercent = product.gpuOffloadPercent,
                        captureResolution = product.captureResolution,
                    )
                }

                when (product.extractionState) {
                    "QUEUED" -> stopProgressTracking()
                    "EXTRACTING" -> startProgressTracking(product.extractionProvider)
                    else -> {
                        stopProgressTracking()
                        if (!formPrefilled) {
                            prefillForm(product)
                            formPrefilled = true
                        }
                    }
                }
            }
        }
    }

    fun setupCreateMode() {
        _uiState.update {
            it.copy(
                isCreateMode = true,
                source = EntrySource.MANUAL.name,
            )
        }
    }

    private fun prefillForm(product: ProductEntity) {
        _uiState.update {
            it.copy(
                productName = product.productName,
                servingSize = product.servingSize ?: "",
                calories = product.calories.toString(),
                protein = "%.1f".format(product.proteinGrams),
                carbs = "%.1f".format(product.carbsGrams),
                fat = "%.1f".format(product.fatGrams),
            )
        }
        validate()
    }

    private fun startProgressTracking(provider: String?) {
        if (timerJob != null) return

        timerJob = viewModelScope.launch {
            val start = System.currentTimeMillis()
            while (true) {
                val elapsed = ((System.currentTimeMillis() - start) / 1000).toInt().coerceAtLeast(0)
                _uiState.update { it.copy(elapsedSeconds = elapsed) }
                delay(1000)
            }
        }

        val isLocal = provider == ProviderType.LOCAL.name
        if (!isLocal) return

        val progressFlow = localInferenceProvider?.inferenceProgress ?: return
        val devInfo = localInferenceProvider.deviceInfo

        _uiState.update { it.copy(deviceInfo = devInfo) }

        progressJob = viewModelScope.launch {
            progressFlow.collect { progress ->
                _uiState.update {
                    if (progress.phase == "complete") {
                        it.copy(perfInfo = progress.tokenText)
                    } else {
                        it.copy(
                            inferencePhase = progress.phase,
                            inferenceTokens = progress.tokensGenerated,
                            inferenceTextBuffer = if (progress.tokenText.isNotEmpty()) {
                                (it.inferenceTextBuffer + progress.tokenText).takeLast(200)
                            } else it.inferenceTextBuffer,
                        )
                    }
                }
            }
        }
    }

    private fun stopProgressTracking() {
        timerJob?.cancel()
        timerJob = null
        progressJob?.cancel()
        progressJob = null
    }

    fun reprocessProduct(provider: ProviderType) {
        val productId = _uiState.value.productId ?: return
        formPrefilled = false
        _uiState.update {
            it.copy(
                elapsedSeconds = 0,
                inferencePhase = null,
                inferenceTokens = 0,
                inferenceTextBuffer = "",
                deviceInfo = "",
                perfInfo = "",
            )
        }
        viewModelScope.launch {
            val modelName = resolveCurrentModelName(provider)
            productDao.requeueProduct(productId, provider.name, modelName, System.currentTimeMillis())
        }
    }

    private suspend fun resolveCurrentModelName(provider: ProviderType): String? {
        val config = serverConfigDataStore?.config?.first() ?: return null
        return when (provider) {
            ProviderType.REMOTE -> config.model.ifEmpty { null }
            ProviderType.LOCAL -> config.activeLocalModelId?.let { id ->
                localModelStore?.getById(id)?.name
            }
        }
    }

    fun cancelExtraction() {
        val productId = _uiState.value.productId ?: return
        extractionProcessor?.cancelProduct(productId)
    }

    fun updateProductName(name: String) {
        _uiState.update { it.copy(productName = name) }
        validate()
    }

    fun updateServingSize(size: String) {
        _uiState.update { it.copy(servingSize = size) }
    }

    fun updateCalories(cal: String) {
        _uiState.update { it.copy(calories = cal) }
        validate()
    }

    fun updateProtein(protein: String) {
        _uiState.update { it.copy(protein = protein) }
        validate()
    }

    fun updateCarbs(carbs: String) {
        _uiState.update { it.copy(carbs = carbs) }
        validate()
    }

    fun updateFat(fat: String) {
        _uiState.update { it.copy(fat = fat) }
        validate()
    }

    fun updateUpc(upc: String) {
        _uiState.update { it.copy(upc = upc) }
    }

    fun updateProductImage(uri: Uri, context: Context) {
        viewModelScope.launch {
            val filename = processAndSaveImage(uri, context, "product") ?: return@launch
            val oldPath = _uiState.value.productImagePath
            _uiState.update { it.copy(productImagePath = filename) }
            deleteImageFile(oldPath)
        }
    }

    fun updateNutritionImage(uri: Uri, context: Context) {
        viewModelScope.launch {
            val filename = processAndSaveImage(uri, context, "nutrition") ?: return@launch
            val oldPath = _uiState.value.nutritionImagePath
            _uiState.update { it.copy(nutritionImagePath = filename) }
            deleteImageFile(oldPath)
        }
    }

    fun removeProductImage() {
        val oldPath = _uiState.value.productImagePath
        _uiState.update { it.copy(productImagePath = null) }
        viewModelScope.launch { deleteImageFile(oldPath) }
    }

    fun removeNutritionImage() {
        val oldPath = _uiState.value.nutritionImagePath
        _uiState.update { it.copy(nutritionImagePath = null) }
        viewModelScope.launch { deleteImageFile(oldPath) }
    }

    private suspend fun processAndSaveImage(uri: Uri, context: Context, prefix: String): String? {
        return withContext(Dispatchers.IO) {
            val dir = capturesDir ?: return@withContext null
            val bitmap = ImageCompressor.loadBitmap(context, uri) ?: return@withContext null
            val processed = DocumentPreprocessor.preprocess(bitmap)
            val bytes = ImageCompressor.compressBitmap(processed)
            if (processed !== bitmap) processed.recycle()
            bitmap.recycle()
            val filename = "${prefix}_${System.currentTimeMillis()}.jpg"
            val file = File(dir, filename)
            FileOutputStream(file).use { it.write(bytes) }
            filename
        }
    }

    private fun deleteImageFile(relativePath: String?) {
        if (relativePath == null || capturesDir == null) return
        val file = File(capturesDir, relativePath)
        if (file.exists()) file.delete()
    }

    fun save() {
        validate()
        val state = _uiState.value
        if (!state.isValid) return

        viewModelScope.launch {
            val now = System.currentTimeMillis()
            if (state.isCreateMode) {
                val product = ProductEntity(
                    productName = state.productName.trim(),
                    servingSize = state.servingSize.ifBlank { null },
                    calories = state.calories.toIntOrNull() ?: 0,
                    proteinGrams = state.protein.toDoubleOrNull() ?: 0.0,
                    carbsGrams = state.carbs.toDoubleOrNull() ?: 0.0,
                    fatGrams = state.fat.toDoubleOrNull() ?: 0.0,
                    upc = state.upc?.ifBlank { null },
                    productImagePath = state.productImagePath,
                    nutritionImagePath = state.nutritionImagePath,
                    source = EntrySource.MANUAL.name,
                    extractionState = "ENRICHED",
                    createdAt = now,
                    updatedAt = now,
                )
                val newId = productDao.insertProduct(product)
                _uiState.update { it.copy(isSaved = true, productId = newId) }
            } else if (state.productId != null) {
                val existing = productDao.getProductById(state.productId) ?: return@launch
                productDao.updateProduct(
                    existing.copy(
                        productName = state.productName.trim(),
                        servingSize = state.servingSize.ifBlank { null },
                        calories = state.calories.toIntOrNull() ?: 0,
                        proteinGrams = state.protein.toDoubleOrNull() ?: 0.0,
                        carbsGrams = state.carbs.toDoubleOrNull() ?: 0.0,
                        fatGrams = state.fat.toDoubleOrNull() ?: 0.0,
                        upc = state.upc?.ifBlank { null },
                        productImagePath = state.productImagePath,
                        nutritionImagePath = state.nutritionImagePath,
                        extractionState = if (state.extractionState == "FAILED") "ENRICHED" else state.extractionState,
                        extractionError = null,
                        updatedAt = now,
                    )
                )
                _uiState.update { it.copy(isSaved = true) }
            }
        }
    }

    fun deleteProduct() {
        val productId = _uiState.value.productId ?: return
        viewModelScope.launch {
            extractionProcessor?.cancelProduct(productId)
            val product = productDao.getProductById(productId)
            if (product?.nutritionImagePath != null && capturesDir != null) {
                val imageFile = File(capturesDir, product.nutritionImagePath)
                if (imageFile.exists()) imageFile.delete()
            }
            if (product?.productImagePath != null && capturesDir != null) {
                val productFile = File(capturesDir, product.productImagePath)
                if (productFile.exists()) productFile.delete()
            }
            productDao.deleteProduct(productId)
            _uiState.update { it.copy(isDeleted = true) }
        }
    }

    private fun validate() {
        val state = _uiState.value
        val errors = mutableMapOf<String, String>()

        if (state.productName.isBlank()) {
            errors["productName"] = "Product name is required"
        }
        if (state.calories.isBlank() || state.calories.toIntOrNull() == null) {
            errors["calories"] = "Valid calorie count is required"
        } else if ((state.calories.toIntOrNull() ?: 0) < 0) {
            errors["calories"] = "Calories must be 0 or more"
        }

        state.protein.toDoubleOrNull()?.let { if (it < 0) errors["protein"] = "Must be 0 or more" }
        state.carbs.toDoubleOrNull()?.let { if (it < 0) errors["carbs"] = "Must be 0 or more" }
        state.fat.toDoubleOrNull()?.let { if (it < 0) errors["fat"] = "Must be 0 or more" }

        _uiState.update {
            it.copy(
                isValid = errors.isEmpty() && state.productName.isNotBlank() && state.calories.isNotBlank(),
                validationErrors = errors,
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopProgressTracking()
    }
}
