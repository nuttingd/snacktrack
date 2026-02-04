package dev.nutting.snacktrack

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ComponentCallbacks2
import android.content.res.Configuration
import android.util.Log
import androidx.room.Room
import dev.nutting.snacktrack.data.local.SnackTrackDatabase
import dev.nutting.snacktrack.data.local.dao.FoodItemDao
import dev.nutting.snacktrack.data.local.dao.ProductDao
import dev.nutting.snacktrack.data.local.model.LocalModelStore
import dev.nutting.snacktrack.data.preferences.ApiKeyStore
import dev.nutting.snacktrack.data.preferences.EncryptedDataStore
import dev.nutting.snacktrack.data.preferences.ProviderType
import dev.nutting.snacktrack.data.preferences.ServerConfigDataStore
import dev.nutting.snacktrack.data.remote.LlmApiClient
import dev.nutting.snacktrack.domain.ExtractionProcessor
import dev.nutting.snacktrack.domain.LocalInferenceProvider
import dev.nutting.snacktrack.domain.NutritionExtractor
import dev.nutting.snacktrack.domain.OcrPreprocessor
import dev.nutting.snacktrack.domain.RemoteInferenceProvider
import dev.nutting.snacktrack.llm.LlmEngine
import dev.nutting.snacktrack.util.capturesDir
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import java.io.File

class SnackTrackApp : Application() {

    lateinit var container: AppContainer
        private set

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.extractionProcessor.start(applicationScope)
        createNotificationChannels()

        registerComponentCallbacks(object : ComponentCallbacks2 {
            override fun onTrimMemory(level: Int) {
                @Suppress("DEPRECATION")
                if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
                    Log.w("SnackTrackApp", "Memory pressure (level=$level), unloading LLM")
                    container.localInferenceProvider.unload()
                }
            }

            override fun onConfigurationChanged(newConfig: Configuration) {}

            @Deprecated("Deprecated in Java")
            override fun onLowMemory() {
                Log.w("SnackTrackApp", "Low memory, unloading LLM")
                container.localInferenceProvider.unload()
            }
        })
    }

    private fun createNotificationChannels() {
        val channel = NotificationChannel(
            CHANNEL_MODEL_DOWNLOAD,
            "Model Downloads",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Shows progress when downloading LLM models"
        }
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(channel)
    }

    companion object {
        const val CHANNEL_MODEL_DOWNLOAD = "model_download"
    }
}

class AppContainer(context: Application) {
    val database: SnackTrackDatabase = Room.databaseBuilder(
        context,
        SnackTrackDatabase::class.java,
        "snacktrack-db",
    ).addMigrations(SnackTrackDatabase.MIGRATION_1_2, SnackTrackDatabase.MIGRATION_2_3, SnackTrackDatabase.MIGRATION_3_4, SnackTrackDatabase.MIGRATION_4_5, SnackTrackDatabase.MIGRATION_5_6, SnackTrackDatabase.MIGRATION_6_7, SnackTrackDatabase.MIGRATION_7_8).build()

    val productDao: ProductDao = database.productDao()
    val foodItemDao: FoodItemDao = database.foodItemDao()
    val serverConfigDataStore: ServerConfigDataStore = ServerConfigDataStore(context)
    val encryptedDataStore: ApiKeyStore = EncryptedDataStore(context)
    val localModelStore: LocalModelStore = LocalModelStore(context)
    val llmApiClient: LlmApiClient = LlmApiClient()

    val apkPath: String = context.applicationInfo.sourceDir
    val modelsDir: File = File(context.getExternalFilesDir(null), "models").also { it.mkdirs() }
    val capturesDir: File = capturesDir(context)

    val llmEngine: LlmEngine = LlmEngine()

    val remoteInferenceProvider: RemoteInferenceProvider = RemoteInferenceProvider(
        llmApiClient = llmApiClient,
        serverConfigDataStore = serverConfigDataStore,
        apiKeyStore = encryptedDataStore,
    )

    val localInferenceProvider: LocalInferenceProvider = LocalInferenceProvider(
        llmEngine = llmEngine,
        modelsDir = modelsDir,
    )

    val ocrPreprocessor: OcrPreprocessor = OcrPreprocessor()

    fun nutritionExtractorForProvider(providerType: ProviderType): NutritionExtractor {
        val provider = when (providerType) {
            ProviderType.REMOTE -> remoteInferenceProvider
            ProviderType.LOCAL -> localInferenceProvider
        }
        return NutritionExtractor(provider)
    }

    val extractionProcessor: ExtractionProcessor = ExtractionProcessor(
        productDao = productDao,
        nutritionExtractorFactory = ::nutritionExtractorForProvider,
        capturesDir = capturesDir,
        defaultProvider = { serverConfigDataStore.config.first().providerType },
        localInferenceProvider = localInferenceProvider,
        ocrPreprocessor = ocrPreprocessor,
        localModelStore = localModelStore,
        serverConfigDataStore = serverConfigDataStore,
        apkPath = apkPath,
    )
}
