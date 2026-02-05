package dev.nutting.snacktrack.ui.dailysummary

import android.content.Context
import androidx.room.Room
import dev.nutting.snacktrack.data.local.SnackTrackDatabase
import dev.nutting.snacktrack.data.local.entity.EntrySource
import dev.nutting.snacktrack.data.local.entity.FoodEntryEntity
import dev.nutting.snacktrack.data.local.entity.Meal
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
import java.time.LocalDate
import java.util.concurrent.Executors

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class DailySummaryViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var db: SnackTrackDatabase
    private val today = LocalDate.now().toString()
    private val executor = Executors.newSingleThreadExecutor()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        val context: Context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, SnackTrackDatabase::class.java)
            .setTransactionExecutor(executor)
            .setQueryExecutor(executor)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        db.close()
        executor.shutdown()
    }

    @Test
    fun `given three entries today when summary loads then totals are correct`() = runTest {
        val dao = db.foodEntryDao()
        dao.insertEntry(makeEntry(calories = 200, protein = 10.0, carbs = 30.0, fat = 5.0, meal = Meal.BREAKFAST))
        dao.insertEntry(makeEntry(calories = 400, protein = 25.0, carbs = 40.0, fat = 15.0, meal = Meal.LUNCH))
        dao.insertEntry(makeEntry(calories = 100, protein = 5.0, carbs = 20.0, fat = 2.0, meal = Meal.SNACK))

        val viewModel = DailySummaryViewModel(dao)
        // Allow Room's invalidation tracker and query executor to process
        Thread.sleep(200)

        val state = viewModel.uiState.value
        assertEquals(700, state.dailyTotals.totalCalories)
        assertEquals(40.0, state.dailyTotals.totalProtein, 0.1)
        assertEquals(90.0, state.dailyTotals.totalCarbs, 0.1)
        assertEquals(22.0, state.dailyTotals.totalFat, 0.1)
    }

    @Test
    fun `given entries across two meals when summary loads then entries grouped by meal`() = runTest {
        val dao = db.foodEntryDao()
        dao.insertEntry(makeEntry(productName = "Eggs", meal = Meal.BREAKFAST))
        dao.insertEntry(makeEntry(productName = "Sandwich", meal = Meal.LUNCH))
        dao.insertEntry(makeEntry(productName = "Toast", meal = Meal.BREAKFAST))

        val viewModel = DailySummaryViewModel(dao)
        Thread.sleep(200)

        val state = viewModel.uiState.value
        assertEquals(2, state.entriesByMeal.size)
        assertEquals(2, state.entriesByMeal[Meal.BREAKFAST]?.size)
        assertEquals(1, state.entriesByMeal[Meal.LUNCH]?.size)
    }

    @Test
    fun `given no entries today when summary loads then zeroed totals and empty state shown`() = runTest {
        val dao = db.foodEntryDao()
        val viewModel = DailySummaryViewModel(dao)
        Thread.sleep(200)

        val state = viewModel.uiState.value
        assertTrue(state.isEmpty)
        assertEquals(0, state.dailyTotals.totalCalories)
        assertEquals(0.0, state.dailyTotals.totalProtein, 0.01)
    }

    private fun makeEntry(
        productName: String = "Test Food",
        calories: Int = 100,
        protein: Double = 5.0,
        carbs: Double = 10.0,
        fat: Double = 3.0,
        meal: Meal = Meal.BREAKFAST,
        servings: Double = 1.0,
    ) = FoodEntryEntity(
        date = today,
        meal = meal.name,
        productName = productName,
        servingSize = null,
        servings = servings,
        calories = calories,
        proteinGrams = protein,
        carbsGrams = carbs,
        fatGrams = fat,
        source = EntrySource.MANUAL.name,
        createdAt = System.currentTimeMillis(),
        updatedAt = System.currentTimeMillis(),
    )
}
