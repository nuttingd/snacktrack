package dev.nutting.snacktrack.ui.itemdetail

import android.content.Context
import androidx.room.Room
import dev.nutting.snacktrack.data.local.SnackTrackDatabase
import dev.nutting.snacktrack.data.local.dao.FoodItemDao
import dev.nutting.snacktrack.data.local.dao.ProductDao
import dev.nutting.snacktrack.data.local.entity.FoodItemEntity
import dev.nutting.snacktrack.data.local.entity.Meal
import dev.nutting.snacktrack.data.local.entity.ProductEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ItemDetailViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var db: SnackTrackDatabase
    private lateinit var productDao: ProductDao
    private lateinit var foodItemDao: FoodItemDao

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        val context: Context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, SnackTrackDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        productDao = db.productDao()
        foodItemDao = db.foodItemDao()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        db.close()
    }

    private suspend fun insertProductAndItem(servings: Double = 1.0, meal: Meal = Meal.BREAKFAST): Long {
        val now = System.currentTimeMillis()
        val productId = productDao.insertProduct(
            ProductEntity(
                productName = "Test Product",
                servingSize = "1 cup",
                calories = 200,
                proteinGrams = 10.0,
                carbsGrams = 20.0,
                fatGrams = 5.0,
                upc = null,
                productImagePath = null,
                nutritionImagePath = null,
                source = "LABEL_SCAN",
                extractionState = "ENRICHED",
                createdAt = now,
                updatedAt = now,
            )
        )
        return foodItemDao.insertItem(
            FoodItemEntity(
                productId = productId,
                date = "2026-02-04",
                meal = meal.name,
                servings = servings,
                createdAt = now,
                updatedAt = now,
            )
        )
    }

    @Test
    fun `given item loaded when servings changed and saved then item updated`() = runTest {
        val itemId = insertProductAndItem(servings = 1.0)
        val viewModel = ItemDetailViewModel(foodItemDao = foodItemDao, productDao = productDao)
        viewModel.loadItem(itemId)
        testDispatcher.scheduler.advanceUntilIdle()
        Thread.sleep(100)

        viewModel.updateServings(2.5)
        viewModel.save()
        testDispatcher.scheduler.advanceUntilIdle()
        Thread.sleep(100)

        val state = viewModel.uiState.value
        assertTrue(state.isSaved)

        val item = foodItemDao.getItemById(itemId)
        assertNotNull(item)
        assertEquals(2.5, item!!.servings, 0.01)
    }

    @Test
    fun `given item loaded when meal changed and saved then item updated`() = runTest {
        val itemId = insertProductAndItem(meal = Meal.BREAKFAST)
        val viewModel = ItemDetailViewModel(foodItemDao = foodItemDao, productDao = productDao)
        viewModel.loadItem(itemId)
        testDispatcher.scheduler.advanceUntilIdle()
        Thread.sleep(100)

        viewModel.updateMeal(Meal.DINNER)
        viewModel.save()
        testDispatcher.scheduler.advanceUntilIdle()
        Thread.sleep(100)

        val item = foodItemDao.getItemById(itemId)
        assertNotNull(item)
        assertEquals("DINNER", item!!.meal)
    }

    @Test
    fun `given item loaded when deleted then item removed but product remains`() = runTest {
        val itemId = insertProductAndItem()
        val item = foodItemDao.getItemById(itemId)
        val productId = item!!.productId

        val viewModel = ItemDetailViewModel(foodItemDao = foodItemDao, productDao = productDao)
        viewModel.loadItem(itemId)
        testDispatcher.scheduler.advanceUntilIdle()
        Thread.sleep(100)

        viewModel.deleteItem()
        testDispatcher.scheduler.advanceUntilIdle()
        Thread.sleep(100)

        val state = viewModel.uiState.value
        assertTrue(state.isDeleted)

        assertNull(foodItemDao.getItemById(itemId))
        assertNotNull(productDao.getProductById(productId))
    }

    @Test
    fun `given item loaded then product data is displayed read-only`() = runTest {
        val itemId = insertProductAndItem()
        val viewModel = ItemDetailViewModel(foodItemDao = foodItemDao, productDao = productDao)
        viewModel.loadItem(itemId)
        testDispatcher.scheduler.advanceUntilIdle()
        Thread.sleep(100)

        val state = viewModel.uiState.value
        assertEquals("Test Product", state.productName)
        assertEquals(200, state.calories)
        assertEquals(10.0, state.proteinGrams, 0.01)
    }
}
