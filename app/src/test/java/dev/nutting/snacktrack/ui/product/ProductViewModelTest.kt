package dev.nutting.snacktrack.ui.product

import android.content.Context
import androidx.room.Room
import dev.nutting.snacktrack.data.local.SnackTrackDatabase
import dev.nutting.snacktrack.data.local.dao.ProductDao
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ProductViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var db: SnackTrackDatabase
    private lateinit var productDao: ProductDao

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        val context: Context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, SnackTrackDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        productDao = db.productDao()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        db.close()
    }

    private suspend fun insertProduct(
        productName: String = "Test Product",
        calories: Int = 200,
        protein: Double = 10.0,
        carbs: Double = 20.0,
        fat: Double = 5.0,
    ): Long {
        val now = System.currentTimeMillis()
        return productDao.insertProduct(
            ProductEntity(
                productName = productName,
                servingSize = "1 serving",
                calories = calories,
                proteinGrams = protein,
                carbsGrams = carbs,
                fatGrams = fat,
                upc = null,
                productImagePath = null,
                nutritionImagePath = null,
                source = "LABEL_SCAN",
                extractionState = "ENRICHED",
                createdAt = now,
                updatedAt = now,
            )
        )
    }

    @Test
    fun `given product loaded when calories updated and saved then product updated`() = runTest {
        val productId = insertProduct(productName = "Cheerios", calories = 100)
        val viewModel = ProductViewModel(productDao = productDao)
        viewModel.loadProduct(productId)
        testDispatcher.scheduler.advanceUntilIdle()
        Thread.sleep(100)

        viewModel.updateCalories("250")
        viewModel.save()
        testDispatcher.scheduler.advanceUntilIdle()
        Thread.sleep(100)

        val updated = productDao.getProductById(productId)
        assertNotNull(updated)
        assertEquals(250, updated!!.calories)
    }

    @Test
    fun `given create mode when fields filled and saved then new product inserted`() = runTest {
        val viewModel = ProductViewModel(productDao = productDao)
        viewModel.setupCreateMode()

        viewModel.updateProductName("New Product")
        viewModel.updateCalories("300")
        viewModel.updateProtein("15.0")
        viewModel.updateCarbs("30.0")
        viewModel.updateFat("10.0")
        viewModel.save()
        testDispatcher.scheduler.advanceUntilIdle()
        Thread.sleep(100)

        val state = viewModel.uiState.value
        assertTrue(state.isSaved)
        assertNotNull(state.productId)

        val product = productDao.getProductById(state.productId!!)
        assertNotNull(product)
        assertEquals("New Product", product!!.productName)
        assertEquals(300, product.calories)
        assertEquals("ENRICHED", product.extractionState)
    }

    @Test
    fun `given product loaded when deleted then product removed from database`() = runTest {
        val productId = insertProduct(productName = "To Delete")
        val viewModel = ProductViewModel(productDao = productDao)
        viewModel.loadProduct(productId)
        testDispatcher.scheduler.advanceUntilIdle()
        Thread.sleep(100)

        viewModel.deleteProduct()
        testDispatcher.scheduler.advanceUntilIdle()
        Thread.sleep(100)

        val state = viewModel.uiState.value
        assertTrue(state.isDeleted)

        val product = productDao.getProductById(productId)
        assertEquals(null, product)
    }
}
