package dev.nutting.snacktrack.ui.dailysummary

import android.content.Context
import androidx.room.Room
import dev.nutting.snacktrack.data.local.SnackTrackDatabase
import dev.nutting.snacktrack.data.local.entity.FoodItemEntity
import dev.nutting.snacktrack.data.local.entity.Meal
import dev.nutting.snacktrack.data.local.entity.ProductEntity
import dev.nutting.snacktrack.data.local.model.LocalModelStore
import dev.nutting.snacktrack.data.preferences.ProviderType
import dev.nutting.snacktrack.data.preferences.ServerConfigDataStore
import dev.nutting.snacktrack.domain.ExtractionProcessor
import dev.nutting.snacktrack.domain.LocalInferenceProvider
import dev.nutting.snacktrack.domain.NutritionExtractor
import dev.nutting.snacktrack.domain.OcrPreprocessor
import dev.nutting.snacktrack.llm.LlmEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.util.concurrent.Executors

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(instrumentedPackages = ["dev.nutting.snacktrack.llm"])
class DailySummaryViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var db: SnackTrackDatabase
    private val today = LocalDate.now().toString()
    private val executor = Executors.newSingleThreadExecutor()

    private lateinit var extractionProcessor: ExtractionProcessor
    private lateinit var capturesDir: File
    private lateinit var serverConfigDataStore: ServerConfigDataStore
    private lateinit var localModelStore: LocalModelStore

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        val context: Context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, SnackTrackDatabase::class.java)
            .setTransactionExecutor(executor)
            .setQueryExecutor(executor)
            .allowMainThreadQueries()
            .build()

        capturesDir = File(context.cacheDir, "test-captures").also { it.mkdirs() }
        serverConfigDataStore = ServerConfigDataStore(context)
        localModelStore = LocalModelStore(context)

        val llmEngine = LlmEngine()
        val modelsDir = File(context.cacheDir, "test-models").also { it.mkdirs() }
        val localInferenceProvider = LocalInferenceProvider(llmEngine, modelsDir)
        val ocrPreprocessor = OcrPreprocessor()

        extractionProcessor = ExtractionProcessor(
            productDao = db.productDao(),
            nutritionExtractorFactory = { NutritionExtractor(localInferenceProvider) },
            capturesDir = capturesDir,
            defaultProvider = { ProviderType.LOCAL },
            localInferenceProvider = localInferenceProvider,
            ocrPreprocessor = ocrPreprocessor,
            localModelStore = localModelStore,
            serverConfigDataStore = serverConfigDataStore,
            apkPath = context.applicationInfo.sourceDir ?: "",
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        db.close()
        executor.shutdown()
    }

    private suspend fun insertProductAndItem(
        productName: String = "Test Food",
        calories: Int = 100,
        protein: Double = 5.0,
        carbs: Double = 10.0,
        fat: Double = 3.0,
        meal: Meal = Meal.BREAKFAST,
        servings: Double = 1.0,
    ) {
        val now = System.currentTimeMillis()
        val productId = db.productDao().insertProduct(
            ProductEntity(
                productName = productName,
                servingSize = null,
                calories = calories,
                proteinGrams = protein,
                carbsGrams = carbs,
                fatGrams = fat,
                upc = null,
                productImagePath = null,
                nutritionImagePath = null,
                source = "MANUAL",
                extractionState = "ENRICHED",
                createdAt = now,
                updatedAt = now,
            )
        )
        db.foodItemDao().insertItem(
            FoodItemEntity(
                productId = productId,
                date = today,
                meal = meal.name,
                servings = servings,
                createdAt = now,
                updatedAt = now,
            )
        )
    }

    @Test
    fun `given three entries today when summary loads then totals are correct`() = runTest {
        insertProductAndItem(calories = 200, protein = 10.0, carbs = 30.0, fat = 5.0, meal = Meal.BREAKFAST)
        insertProductAndItem(calories = 400, protein = 25.0, carbs = 40.0, fat = 15.0, meal = Meal.LUNCH)
        insertProductAndItem(calories = 100, protein = 5.0, carbs = 20.0, fat = 2.0, meal = Meal.SNACK)

        val viewModel = DailySummaryViewModel(
            db.foodItemDao(), db.productDao(), extractionProcessor, capturesDir, serverConfigDataStore, localModelStore,
        )
        Thread.sleep(200)

        val state = viewModel.uiState.value
        assertEquals(700, state.dailyTotals.totalCalories)
        assertEquals(40.0, state.dailyTotals.totalProtein, 0.1)
        assertEquals(90.0, state.dailyTotals.totalCarbs, 0.1)
        assertEquals(22.0, state.dailyTotals.totalFat, 0.1)
    }

    @Test
    fun `given entries across two meals when summary loads then entries grouped by meal`() = runTest {
        insertProductAndItem(productName = "Eggs", meal = Meal.BREAKFAST)
        insertProductAndItem(productName = "Sandwich", meal = Meal.LUNCH)
        insertProductAndItem(productName = "Toast", meal = Meal.BREAKFAST)

        val viewModel = DailySummaryViewModel(
            db.foodItemDao(), db.productDao(), extractionProcessor, capturesDir, serverConfigDataStore, localModelStore,
        )
        Thread.sleep(200)

        val state = viewModel.uiState.value
        assertEquals(2, state.entriesByMeal.size)
        assertEquals(2, state.entriesByMeal[Meal.BREAKFAST]?.size)
        assertEquals(1, state.entriesByMeal[Meal.LUNCH]?.size)
    }

    @Test
    fun `given no entries today when summary loads then zeroed totals and empty state shown`() = runTest {
        val viewModel = DailySummaryViewModel(
            db.foodItemDao(), db.productDao(), extractionProcessor, capturesDir, serverConfigDataStore, localModelStore,
        )
        Thread.sleep(200)

        val state = viewModel.uiState.value
        assertTrue(state.isEmpty)
        assertEquals(0, state.dailyTotals.totalCalories)
        assertEquals(0.0, state.dailyTotals.totalProtein, 0.01)
    }
}
