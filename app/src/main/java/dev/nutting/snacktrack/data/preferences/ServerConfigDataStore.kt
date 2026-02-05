package dev.nutting.snacktrack.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.serverConfigDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "server_config",
)

enum class ProviderType {
    REMOTE,
    LOCAL,
}

data class ServerConfig(
    val baseUrl: String = "",
    val model: String = "",
    val timeoutSeconds: Int = 120,
    val hasApiKey: Boolean = false,
    val providerType: ProviderType = ProviderType.REMOTE,
    val activeLocalModelId: String? = null,
    val ocrEnabled: Boolean = false,
    val gpuOffloadPercent: Int = 80,
    val captureResolution: Int = 1024,
    val remoteModelList: List<String> = emptyList(),
)

class ServerConfigDataStore(context: Context) {

    private val dataStore = context.serverConfigDataStore

    private object Keys {
        val BASE_URL = stringPreferencesKey("server_base_url")
        val MODEL = stringPreferencesKey("server_model")
        val TIMEOUT_SECONDS = intPreferencesKey("server_timeout_seconds")
        val HAS_API_KEY = booleanPreferencesKey("server_has_api_key")
        val PROVIDER_TYPE = stringPreferencesKey("provider_type")
        val ACTIVE_LOCAL_MODEL_ID = stringPreferencesKey("active_local_model_id")
        val OCR_ENABLED = booleanPreferencesKey("ocr_enabled")
        val GPU_OFFLOAD_PERCENT = intPreferencesKey("gpu_offload_percent")
        val CAPTURE_RESOLUTION = intPreferencesKey("capture_resolution")
        val REMOTE_MODEL_LIST = stringPreferencesKey("remote_model_list")
    }

    val config: Flow<ServerConfig> = dataStore.data.map { prefs ->
        ServerConfig(
            baseUrl = prefs[Keys.BASE_URL] ?: "",
            model = prefs[Keys.MODEL] ?: "",
            timeoutSeconds = prefs[Keys.TIMEOUT_SECONDS] ?: 120,
            hasApiKey = prefs[Keys.HAS_API_KEY] ?: false,
            providerType = prefs[Keys.PROVIDER_TYPE]?.let {
                try { ProviderType.valueOf(it) } catch (_: IllegalArgumentException) { ProviderType.REMOTE }
            } ?: ProviderType.REMOTE,
            activeLocalModelId = prefs[Keys.ACTIVE_LOCAL_MODEL_ID],
            ocrEnabled = prefs[Keys.OCR_ENABLED] ?: false,
            gpuOffloadPercent = prefs[Keys.GPU_OFFLOAD_PERCENT] ?: 80,
            captureResolution = prefs[Keys.CAPTURE_RESOLUTION] ?: 1024,
            remoteModelList = prefs[Keys.REMOTE_MODEL_LIST]?.split(",")?.filter { it.isNotEmpty() } ?: emptyList(),
        )
    }

    suspend fun saveBaseUrl(url: String) {
        dataStore.edit { prefs -> prefs[Keys.BASE_URL] = url }
    }

    suspend fun saveModel(model: String) {
        dataStore.edit { prefs -> prefs[Keys.MODEL] = model }
    }

    suspend fun saveTimeoutSeconds(timeout: Int) {
        dataStore.edit { prefs -> prefs[Keys.TIMEOUT_SECONDS] = timeout }
    }

    suspend fun saveHasApiKey(hasKey: Boolean) {
        dataStore.edit { prefs -> prefs[Keys.HAS_API_KEY] = hasKey }
    }

    suspend fun saveProviderType(type: ProviderType) {
        dataStore.edit { prefs -> prefs[Keys.PROVIDER_TYPE] = type.name }
    }

    suspend fun saveOcrEnabled(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[Keys.OCR_ENABLED] = enabled }
    }

    suspend fun saveRemoteModelList(models: List<String>) {
        dataStore.edit { prefs -> prefs[Keys.REMOTE_MODEL_LIST] = models.joinToString(",") }
    }

    suspend fun saveGpuOffloadPercent(percent: Int) {
        dataStore.edit { prefs -> prefs[Keys.GPU_OFFLOAD_PERCENT] = percent }
    }

    suspend fun saveCaptureResolution(resolution: Int) {
        dataStore.edit { prefs -> prefs[Keys.CAPTURE_RESOLUTION] = resolution }
    }

    suspend fun saveActiveLocalModelId(modelId: String?) {
        dataStore.edit { prefs ->
            if (modelId != null) {
                prefs[Keys.ACTIVE_LOCAL_MODEL_ID] = modelId
            } else {
                prefs.remove(Keys.ACTIVE_LOCAL_MODEL_ID)
            }
        }
    }
}
