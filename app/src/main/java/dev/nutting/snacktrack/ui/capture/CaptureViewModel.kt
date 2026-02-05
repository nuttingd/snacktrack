package dev.nutting.snacktrack.ui.capture

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.nutting.snacktrack.data.local.dao.FoodEntryDao
import dev.nutting.snacktrack.data.local.entity.EntrySource
import dev.nutting.snacktrack.data.local.entity.FoodEntryEntity
import dev.nutting.snacktrack.data.local.entity.Meal
import dev.nutting.snacktrack.data.local.model.DownloadStatus
import dev.nutting.snacktrack.data.local.model.LocalModelStore
import dev.nutting.snacktrack.data.preferences.ProviderType
import dev.nutting.snacktrack.data.preferences.ServerConfigDataStore
import dev.nutting.snacktrack.util.ImageCompressor
import dev.nutting.snacktrack.util.nearestMeal
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter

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
)

class CaptureViewModel(
    private val foodEntryDao: FoodEntryDao,
    private val capturesDir: File,
    private val serverConfigDataStore: ServerConfigDataStore,
    private val localModelStore: LocalModelStore,
) : ViewModel() {

    companion object {
        private const val TAG = "CaptureViewModel"
    }

    private val _uiState = MutableStateFlow(CaptureUiState())
    val uiState: StateFlow<CaptureUiState> = _uiState.asStateFlow()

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

    fun onImageCaptured(uri: Uri, appContext: android.content.Context) {
        viewModelScope.launch {
            try {
                val now = System.currentTimeMillis()
                val filename = "capture_$now.jpg"
                val destFile = File(capturesDir, filename)

                // Save at full resolution; downscaling happens at extraction time
                val state = _uiState.value
                val imageBytes = ImageCompressor.compressToBytes(appContext, uri)
                if (imageBytes == null) {
                    _uiState.update { it.copy(errorMessage = "Failed to process image.") }
                    return@launch
                }
                destFile.writeBytes(imageBytes)

                val entry = FoodEntryEntity(
                    date = state.selectedDate.format(DateTimeFormatter.ISO_LOCAL_DATE),
                    meal = state.selectedMeal.name,
                    productName = "",
                    servingSize = null,
                    servings = 1.0,
                    calories = 0,
                    proteinGrams = 0.0,
                    carbsGrams = 0.0,
                    fatGrams = 0.0,
                    source = EntrySource.LABEL_SCAN.name,
                    imagePath = filename,
                    extractionState = "QUEUED",
                    extractionProvider = state.selectedProvider?.name,
                    extractionModel = state.selectedModel.ifEmpty { null },
                    ocrPreprocessed = if (state.ocrEnabled) 1 else 0,
                    gpuOffloadPercent = if (state.selectedProvider == ProviderType.LOCAL) state.gpuOffloadPercent else null,
                    captureResolution = state.captureResolution,
                    createdAt = now,
                    updatedAt = now,
                )
                foodEntryDao.insertEntry(entry)
                Log.i(TAG, "Entry created with image $filename for ${state.selectedDate} / ${state.selectedMeal}")

                _uiState.update {
                    it.copy(
                        captureCount = it.captureCount + 1,
                        lastCaptureTimestamp = now,
                        errorMessage = null,
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to create entry from capture", e)
                _uiState.update { it.copy(errorMessage = "Failed to save capture.") }
            }
        }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }
}
