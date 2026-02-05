package dev.nutting.snacktrack.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.Base64

private val Context.encryptedDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "encrypted_prefs",
)

interface ApiKeyStore {
    suspend fun saveApiKey(apiKey: String)
    fun getApiKey(): Flow<String?>
    suspend fun deleteApiKey()
}

class EncryptedDataStore(context: Context) : ApiKeyStore {

    private val dataStore = context.encryptedDataStore
    private val aead: Aead

    init {
        AeadConfig.register()
        val keysetHandle: KeysetHandle = AndroidKeysetManager.Builder()
            .withSharedPref(context, "macros_keyset", "macros_keyset_prefs")
            .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
            .withMasterKeyUri("android-keystore://macros_master_key")
            .build()
            .keysetHandle
        aead = keysetHandle.getPrimitive(Aead::class.java)
    }

    private companion object {
        val API_KEY = stringPreferencesKey("api_key")
    }

    override suspend fun saveApiKey(apiKey: String) {
        val encrypted = aead.encrypt(apiKey.toByteArray(Charsets.UTF_8), "api_key".toByteArray())
        val encoded = Base64.getEncoder().encodeToString(encrypted)
        dataStore.edit { prefs -> prefs[API_KEY] = encoded }
    }

    override fun getApiKey(): Flow<String?> {
        return dataStore.data.map { prefs ->
            prefs[API_KEY]?.let { encoded ->
                val encrypted = Base64.getDecoder().decode(encoded)
                String(aead.decrypt(encrypted, "api_key".toByteArray()), Charsets.UTF_8)
            }
        }
    }

    override suspend fun deleteApiKey() {
        dataStore.edit { prefs -> prefs.remove(API_KEY) }
    }
}
