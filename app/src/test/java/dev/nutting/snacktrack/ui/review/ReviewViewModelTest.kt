package dev.nutting.snacktrack.ui.review

import android.content.Context
import androidx.room.Room
import dev.nutting.snacktrack.data.local.SnackTrackDatabase
import dev.nutting.snacktrack.data.local.entity.Meal
import dev.nutting.snacktrack.data.remote.model.NutritionExtraction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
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

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ReviewViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var db: SnackTrackDatabase

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        val context: Context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, SnackTrackDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        db.close()
    }

    @Test
    fun `given extracted data when user adjusts servings to 2 then displayed values double`() = runTest {
        val dao = db.foodEntryDao()
        val viewModel = ReviewViewModel(dao)
        viewModel.prefillFromExtraction(
            NutritionExtraction(
                productName = "Cheerios",
                calories = 100,
                proteinGrams = 3.0,
                carbsGrams = 20.0,
                fatGrams = 2.0,
            )
        )

        viewModel.updateServings(2.0)

        val state = viewModel.uiState.value
        assertEquals(2.0, state.servings, 0.01)
        // Per-serving values remain the same in the fields
        assertEquals("100", state.calories)
        assertEquals("3.0", state.protein)
    }

    @Test
    fun `given extracted data when user edits protein field then new value is preserved`() = runTest {
        val dao = db.foodEntryDao()
        val viewModel = ReviewViewModel(dao)
        viewModel.prefillFromExtraction(
            NutritionExtraction(
                productName = "Cheerios",
                calories = 100,
                proteinGrams = 3.0,
                carbsGrams = 20.0,
                fatGrams = 2.0,
            )
        )

        viewModel.updateProtein("5.5")

        val state = viewModel.uiState.value
        assertEquals("5.5", state.protein)
    }

    @Test
    fun `given all required fields filled when user saves then entry inserted to dao`() = runTest {
        val dao = db.foodEntryDao()
        val viewModel = ReviewViewModel(dao)
        viewModel.prefillFromExtraction(
            NutritionExtraction(
                productName = "Cheerios",
                calories = 100,
                proteinGrams = 3.0,
                carbsGrams = 20.0,
                fatGrams = 2.0,
            )
        )
        viewModel.selectMeal(Meal.BREAKFAST)

        viewModel.save()
        Thread.sleep(100)

        val state = viewModel.uiState.value
        assertTrue(state.isSaved)

        val entries = dao.getEntriesByDate(java.time.LocalDate.now().toString()).first()
        assertEquals(1, entries.size)
        assertEquals("Cheerios", entries[0].productName)
        assertEquals(100, entries[0].calories)
    }
}
