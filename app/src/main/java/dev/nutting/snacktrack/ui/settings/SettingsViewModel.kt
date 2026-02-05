package dev.nutting.snacktrack.ui.settings

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.nutting.snacktrack.data.preferences.ApiKeyStore
import dev.nutting.snacktrack.data.preferences.ServerConfigDataStore
import dev.nutting.snacktrack.data.remote.ApiException
import dev.nutting.snacktrack.data.remote.LlmApiClient
import dev.nutting.snacktrack.data.remote.model.ModelInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val baseUrl: String = "",
    val apiKey: String = "",
    val modelList: List<ModelInfo> = emptyList(),
    val selectedModel: String = "",
    val isConnecting: Boolean = false,
    val connectionSuccess: Boolean = false,
    val errorMessage: String? = null,
    val timeoutSeconds: Int = 120,
    val hasLocalModel: Boolean = false,
)

class SettingsViewModel(
    private val serverConfigDataStore: ServerConfigDataStore,
    private val encryptedDataStore: ApiKeyStore,
    private val llmApiClient: LlmApiClient,
) : ViewModel() {

    companion object {
        private const val TAG = "SettingsViewModel"
    }

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        loadSavedConfig()
    }

    private fun loadSavedConfig() {
        viewModelScope.launch {
            val config = serverConfigDataStore.config.first()
            val apiKey = if (config.hasApiKey) {
                encryptedDataStore.getApiKey().first() ?: ""
            } else ""

            _uiState.update {
                it.copy(
                    baseUrl = config.baseUrl,
                    selectedModel = config.model,
                    timeoutSeconds = config.timeoutSeconds,
                    apiKey = apiKey,
                    hasLocalModel = config.activeLocalModelId != null,
                )
            }
        }
    }

    fun updateBaseUrl(url: String) {
        _uiState.update { it.copy(baseUrl = url, errorMessage = null) }
    }

    fun updateApiKey(key: String) {
        _uiState.update { it.copy(apiKey = key, errorMessage = null) }
    }

    fun updateTimeoutSeconds(timeout: Int) {
        _uiState.update { it.copy(timeoutSeconds = timeout) }
        viewModelScope.launch {
            serverConfigDataStore.saveTimeoutSeconds(timeout)
        }
    }

    fun connect() {
        val state = _uiState.value
        if (state.baseUrl.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Server URL is required.") }
            return
        }

        _uiState.update { it.copy(isConnecting = true, errorMessage = null, connectionSuccess = false) }

        viewModelScope.launch {
            try {
                val apiKey = state.apiKey.ifBlank { null }
                val models = llmApiClient.fetchModels(
                    baseUrl = state.baseUrl,
                    apiKey = apiKey,
                    timeoutSeconds = state.timeoutSeconds.toLong(),
                )

                _uiState.update {
                    it.copy(
                        modelList = models,
                        isConnecting = false,
                        connectionSuccess = true,
                    )
                }

                serverConfigDataStore.saveBaseUrl(state.baseUrl)
                serverConfigDataStore.saveRemoteModelList(models.map { it.id })
                if (apiKey != null) {
                    encryptedDataStore.saveApiKey(apiKey)
                    serverConfigDataStore.saveHasApiKey(true)
                } else {
                    encryptedDataStore.deleteApiKey()
                    serverConfigDataStore.saveHasApiKey(false)
                }
            } catch (e: ApiException) {
                Log.e(TAG, "Connection failed", e)
                _uiState.update {
                    it.copy(
                        isConnecting = false,
                        connectionSuccess = false,
                        errorMessage = e.message,
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "Unexpected error during connect", e)
                _uiState.update {
                    it.copy(
                        isConnecting = false,
                        connectionSuccess = false,
                        errorMessage = "Connection failed: ${e.message}",
                    )
                }
            }
        }
    }

    fun selectModel(modelId: String) {
        _uiState.update { it.copy(selectedModel = modelId) }
        viewModelScope.launch {
            serverConfigDataStore.saveModel(modelId)
        }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }
}
