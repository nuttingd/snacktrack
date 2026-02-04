package dev.nutting.snacktrack.ui.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.nutting.snacktrack.data.local.dao.FoodItemDao
import dev.nutting.snacktrack.data.local.dao.ProductDao
import dev.nutting.snacktrack.data.local.entity.EntrySource
import dev.nutting.snacktrack.data.local.entity.FoodItemEntity
import dev.nutting.snacktrack.data.local.entity.Meal
import dev.nutting.snacktrack.data.local.entity.ProductEntity
import dev.nutting.snacktrack.data.local.model.LocalModelStore
import dev.nutting.snacktrack.data.preferences.ProviderType
import dev.nutting.snacktrack.data.preferences.ServerConfigDataStore
import dev.nutting.snacktrack.domain.ExtractionProcessor
import dev.nutting.snacktrack.domain.LocalInferenceProvider
import dev.nutting.snacktrack.data.remote.model.NutritionExtraction
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class ReviewUiState(
    val productName: String = "",
    val servingSize: String = "",
    val servings: Double = 1.0,
    val calories: String = "",
    val protein: String = "",
    val carbs: String = "",
    val fat: String = "",
    val meal: Meal = Meal.BREAKFAST,
    val source: EntrySource = EntrySource.LABEL_SCAN,
    val isValid: Boolean = false,
    val validationErrors: Map<String, String> = emptyMap(),
    val isSaved: Boolean = false,
    val isEditMode: Boolean = false,
    val editItemId: Long? = null,
    val editProductId: Long? = null,
    val isDeleted: Boolean = false,
    // Extraction state fields
    val extractionState: String? = null,
    val extractionError: String? = null,
    val extractionProvider: String? = null,
    val imagePath: String? = null,
    val entryDate: String? = null,
    val entryCreatedAt: Long? = null,
    val entryUpdatedAt: Long? = null,
    val extractionModel: String? = null,
    val ocrPreprocessed: Boolean = false,
    val gpuOffloadPercent: Int? = null,
    val captureResolution: Int? = null,
    // Progress fields (for local inference)
    val elapsedSeconds: Int = 0,
    val inferencePhase: String? = null,
    val inferenceTokens: Int = 0,
    val inferenceTextBuffer: String = "",
    val deviceInfo: String = "",
    val perfInfo: String = "",
)

class ReviewViewModel(
    private val productDao: ProductDao,
    private val foodItemDao: FoodItemDao? = null,
    private val localInferenceProvider: LocalInferenceProvider? = null,
    private val extractionProcessor: ExtractionProcessor? = null,
    private val capturesDir: File? = null,
    private val serverConfigDataStore: ServerConfigDataStore? = null,
    private val localModelStore: LocalModelStore? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReviewUiState())
    val uiState: StateFlow<ReviewUiState> = _uiState.asStateFlow()

    private var timerJob: Job? = null
    private var progressJob: Job? = null
    private var formPrefilled = false

    fun prefillFromExtraction(extraction: NutritionExtraction, servings: Double = 1.0) {
        _uiState.update {
            it.copy(
                productName = extraction.productName ?: "",
                servingSize = extraction.servingSize ?: "",
                servings = servings,
                calories = extraction.calories?.toString() ?: "",
                protein = extraction.proteinGrams?.let { p -> "%.1f".format(p) } ?: "",
                carbs = extraction.carbsGrams?.let { c -> "%.1f".format(c) } ?: "",
                fat = extraction.fatGrams?.let { f -> "%.1f".format(f) } ?: "",
                source = EntrySource.LABEL_SCAN,
            )
        }
        validate()
    }

    fun setupManualEntry() {
        _uiState.update {
            it.copy(source = EntrySource.MANUAL)
        }
    }

    fun prefillFromProductId(productId: Long) {
        viewModelScope.launch {
            val product = productDao.getProductById(productId) ?: return@launch
            _uiState.update {
                it.copy(
                    editProductId = product.id,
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
    }

    fun loadEntry(itemId: Long) {
        viewModelScope.launch {
            val item = foodItemDao?.getItemById(itemId) ?: return@launch
            productDao.getProductByIdFlow(item.productId).filterNotNull().collect { product ->
                val state = product.extractionState

                _uiState.update {
                    it.copy(
                        isEditMode = true,
                        editItemId = item.id,
                        editProductId = product.id,
                        extractionState = state,
                        extractionError = product.extractionError,
                        extractionProvider = product.extractionProvider,
                        extractionModel = product.extractionModel,
                        ocrPreprocessed = product.ocrPreprocessed != 0,
                        gpuOffloadPercent = product.gpuOffloadPercent,
                        captureResolution = product.captureResolution,
                        imagePath = product.nutritionImagePath,
                        entryDate = item.date,
                        entryCreatedAt = item.createdAt,
                        entryUpdatedAt = product.updatedAt,
                        meal = try { Meal.valueOf(item.meal) } catch (_: Exception) { Meal.SNACK },
                        source = try { EntrySource.valueOf(product.source) } catch (_: Exception) { EntrySource.MANUAL },
                        servings = item.servings,
                    )
                }

                when (state) {
                    "QUEUED" -> {
                        stopProgressTracking()
                    }
                    "EXTRACTING" -> {
                        startProgressTracking(product.extractionProvider)
                    }
                    "ENRICHED" -> {
                        stopProgressTracking()
                        if (!formPrefilled) {
                            prefillFormFromProduct(product)
                            formPrefilled = true
                        }
                    }
                    "FAILED" -> {
                        stopProgressTracking()
                        if (!formPrefilled) {
                            prefillFormFromProduct(product)
                            formPrefilled = true
                        }
                    }
                    else -> {
                        stopProgressTracking()
                        if (!formPrefilled) {
                            prefillFormFromProduct(product)
                            formPrefilled = true
                        }
                    }
                }
            }
        }
    }

    private fun prefillFormFromProduct(product: ProductEntity) {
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
            val extractionStartMs = _uiState.value.entryUpdatedAt ?: System.currentTimeMillis()
            while (true) {
                val elapsed = ((System.currentTimeMillis() - extractionStartMs) / 1000).toInt().coerceAtLeast(0)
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

    fun reprocessEntry(provider: ProviderType) {
        val productId = _uiState.value.editProductId ?: return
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
        val productId = _uiState.value.editProductId ?: return
        extractionProcessor?.cancelProduct(productId)
    }

    fun updateProductName(name: String) {
        _uiState.update { it.copy(productName = name) }
        validate()
    }

    fun updateServingSize(size: String) {
        _uiState.update { it.copy(servingSize = size) }
    }

    fun updateServings(servings: Double) {
        _uiState.update { it.copy(servings = servings) }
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

    fun selectMeal(meal: Meal) {
        _uiState.update { it.copy(meal = meal) }
    }

    fun save() {
        validate()
        val state = _uiState.value
        if (!state.isValid) return

        viewModelScope.launch {
            val now = System.currentTimeMillis()
            if (state.isEditMode && state.editProductId != null) {
                // Update product nutrition
                val existing = productDao.getProductById(state.editProductId)
                if (existing != null) {
                    productDao.updateProduct(
                        existing.copy(
                            productName = state.productName.trim(),
                            servingSize = state.servingSize.ifBlank { null },
                            calories = state.calories.toIntOrNull() ?: 0,
                            proteinGrams = state.protein.toDoubleOrNull() ?: 0.0,
                            carbsGrams = state.carbs.toDoubleOrNull() ?: 0.0,
                            fatGrams = state.fat.toDoubleOrNull() ?: 0.0,
                            extractionState = if (state.extractionState == "FAILED") "ENRICHED" else state.extractionState,
                            extractionError = null,
                            updatedAt = now,
                        )
                    )
                }
                // Update item meal/servings if needed
                if (state.editItemId != null) {
                    val item = foodItemDao?.getItemById(state.editItemId)
                    if (item != null) {
                        foodItemDao?.updateItem(
                            item.copy(
                                meal = state.meal.name,
                                servings = state.servings,
                                updatedAt = now,
                            )
                        )
                    }
                }
            } else if (!state.isEditMode && state.editProductId != null) {
                // Manual item for existing product — just create FoodItemEntity
                foodItemDao?.insertItem(
                    FoodItemEntity(
                        productId = state.editProductId,
                        date = java.time.LocalDate.now().toString(),
                        meal = state.meal.name,
                        servings = state.servings,
                        createdAt = now,
                        updatedAt = now,
                    )
                )
            } else {
                // New manual product + item
                val product = ProductEntity(
                    productName = state.productName.trim(),
                    servingSize = state.servingSize.ifBlank { null },
                    calories = state.calories.toIntOrNull() ?: 0,
                    proteinGrams = state.protein.toDoubleOrNull() ?: 0.0,
                    carbsGrams = state.carbs.toDoubleOrNull() ?: 0.0,
                    fatGrams = state.fat.toDoubleOrNull() ?: 0.0,
                    upc = null,
                    productImagePath = null,
                    nutritionImagePath = null,
                    source = EntrySource.MANUAL.name,
                    extractionState = "ENRICHED",
                    createdAt = now,
                    updatedAt = now,
                )
                val productId = productDao.insertProduct(product)
                foodItemDao?.insertItem(
                    FoodItemEntity(
                        productId = productId,
                        date = java.time.LocalDate.now().toString(),
                        meal = state.meal.name,
                        servings = state.servings,
                        createdAt = now,
                        updatedAt = now,
                    )
                )
            }
            _uiState.update { it.copy(isSaved = true) }
        }
    }

    fun deleteEntry() {
        val productId = _uiState.value.editProductId ?: return
        val itemId = _uiState.value.editItemId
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
            // Delete the item (or product if no item)
            if (itemId != null) {
                foodItemDao?.deleteItem(itemId)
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
