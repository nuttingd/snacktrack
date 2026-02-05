package dev.nutting.snacktrack.ui.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.nutting.snacktrack.data.local.dao.FoodEntryDao
import dev.nutting.snacktrack.data.local.entity.EntrySource
import dev.nutting.snacktrack.data.local.entity.FoodEntryEntity
import dev.nutting.snacktrack.data.local.entity.Meal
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
    val editEntryId: Long? = null,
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
    private val foodEntryDao: FoodEntryDao,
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

    fun loadEntry(entryId: Long) {
        viewModelScope.launch {
            foodEntryDao.getEntryByIdFlow(entryId).filterNotNull().collect { entry ->
                val state = entry.extractionState

                // Update extraction-related state on every emission
                _uiState.update {
                    it.copy(
                        isEditMode = true,
                        editEntryId = entry.id,
                        extractionState = state,
                        extractionError = entry.extractionError,
                        extractionProvider = entry.extractionProvider,
                        extractionModel = entry.extractionModel,
                        ocrPreprocessed = entry.ocrPreprocessed != 0,
                        gpuOffloadPercent = entry.gpuOffloadPercent,
                        captureResolution = entry.captureResolution,
                        imagePath = entry.imagePath,
                        entryDate = entry.date,
                        entryCreatedAt = entry.createdAt,
                        entryUpdatedAt = entry.updatedAt,
                        meal = try { Meal.valueOf(entry.meal) } catch (_: Exception) { Meal.SNACK },
                        source = try { EntrySource.valueOf(entry.source) } catch (_: Exception) { EntrySource.MANUAL },
                    )
                }

                when (state) {
                    "QUEUED" -> {
                        stopProgressTracking()
                    }
                    "EXTRACTING" -> {
                        startProgressTracking(entry.extractionProvider)
                    }
                    "ENRICHED" -> {
                        stopProgressTracking()
                        if (!formPrefilled) {
                            prefillFormFromEntry(entry)
                            formPrefilled = true
                        }
                    }
                    "FAILED" -> {
                        stopProgressTracking()
                        if (!formPrefilled) {
                            prefillFormFromEntry(entry)
                            formPrefilled = true
                        }
                    }
                    else -> {
                        // null (manual entry) or unknown
                        stopProgressTracking()
                        if (!formPrefilled) {
                            prefillFormFromEntry(entry)
                            formPrefilled = true
                        }
                    }
                }
            }
        }
    }

    private fun prefillFormFromEntry(entry: FoodEntryEntity) {
        _uiState.update {
            it.copy(
                productName = entry.productName,
                servingSize = entry.servingSize ?: "",
                servings = entry.servings,
                calories = entry.calories.toString(),
                protein = "%.1f".format(entry.proteinGrams),
                carbs = "%.1f".format(entry.carbsGrams),
                fat = "%.1f".format(entry.fatGrams),
            )
        }
        validate()
    }

    private fun startProgressTracking(provider: String?) {
        if (timerJob != null) return // already tracking

        // Timer — compute from entry updatedAt (set when extraction was queued/requeued)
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

        // Device info
        _uiState.update { it.copy(deviceInfo = devInfo) }

        // Progress collection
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
        val entryId = _uiState.value.editEntryId ?: return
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
            foodEntryDao.requeueEntry(entryId, provider.name, modelName, System.currentTimeMillis())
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
        val entryId = _uiState.value.editEntryId ?: return
        extractionProcessor?.cancelEntry(entryId)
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
            if (state.isEditMode && state.editEntryId != null) {
                val existing = foodEntryDao.getEntryById(state.editEntryId)
                val entry = FoodEntryEntity(
                    id = state.editEntryId,
                    date = state.entryDate ?: existing?.date ?: java.time.LocalDate.now().toString(),
                    meal = state.meal.name,
                    productName = state.productName.trim(),
                    servingSize = state.servingSize.ifBlank { null },
                    servings = state.servings,
                    calories = state.calories.toIntOrNull() ?: 0,
                    proteinGrams = state.protein.toDoubleOrNull() ?: 0.0,
                    carbsGrams = state.carbs.toDoubleOrNull() ?: 0.0,
                    fatGrams = state.fat.toDoubleOrNull() ?: 0.0,
                    source = state.source.name,
                    imagePath = state.imagePath ?: existing?.imagePath,
                    extractionState = if (state.extractionState == "FAILED") "ENRICHED" else (state.extractionState ?: existing?.extractionState),
                    extractionError = null,
                    extractionProvider = state.extractionProvider ?: existing?.extractionProvider,
                    extractionModel = state.extractionModel ?: existing?.extractionModel,
                    extractionAttempts = existing?.extractionAttempts ?: 0,
                    ocrPreprocessed = existing?.ocrPreprocessed ?: 0,
                    gpuOffloadPercent = existing?.gpuOffloadPercent,
                    captureResolution = existing?.captureResolution,
                    createdAt = state.entryCreatedAt ?: existing?.createdAt ?: now,
                    updatedAt = now,
                )
                foodEntryDao.updateEntry(entry)
            } else {
                val entry = FoodEntryEntity(
                    date = java.time.LocalDate.now().toString(),
                    meal = state.meal.name,
                    productName = state.productName.trim(),
                    servingSize = state.servingSize.ifBlank { null },
                    servings = state.servings,
                    calories = state.calories.toIntOrNull() ?: 0,
                    proteinGrams = state.protein.toDoubleOrNull() ?: 0.0,
                    carbsGrams = state.carbs.toDoubleOrNull() ?: 0.0,
                    fatGrams = state.fat.toDoubleOrNull() ?: 0.0,
                    source = state.source.name,
                    createdAt = now,
                    updatedAt = now,
                )
                foodEntryDao.insertEntry(entry)
            }
            _uiState.update { it.copy(isSaved = true) }
        }
    }

    fun deleteEntry() {
        val entryId = _uiState.value.editEntryId ?: return
        viewModelScope.launch {
            extractionProcessor?.cancelEntry(entryId)
            val entry = foodEntryDao.getEntryById(entryId)
            if (entry?.imagePath != null && capturesDir != null) {
                val imageFile = File(capturesDir, entry.imagePath)
                if (imageFile.exists()) imageFile.delete()
            }
            foodEntryDao.deleteEntry(entryId)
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
