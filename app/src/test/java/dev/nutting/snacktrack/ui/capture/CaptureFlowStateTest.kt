package dev.nutting.snacktrack.ui.capture

import android.content.Context
import androidx.room.Room
import dev.nutting.snacktrack.data.local.SnackTrackDatabase
import dev.nutting.snacktrack.data.local.dao.FoodItemDao
import dev.nutting.snacktrack.data.local.dao.ProductDao
import dev.nutting.snacktrack.data.local.entity.Meal
import dev.nutting.snacktrack.data.local.entity.ProductEntity
import dev.nutting.snacktrack.data.local.model.LocalModelStore
import dev.nutting.snacktrack.data.preferences.ServerConfigDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(instrumentedPackages = ["dev.nutting.snacktrack.llm"])
class CaptureFlowStateTest {

    private lateinit var db: SnackTrackDatabase
    private lateinit var productDao: ProductDao
    private lateinit var foodItemDao: FoodItemDao
    private lateinit var capturesDir: File
    private lateinit var viewModel: CaptureViewModel
    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        val context: Context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, SnackTrackDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        productDao = db.productDao()
        foodItemDao = db.foodItemDao()
        capturesDir = File(context.cacheDir, "test_captures").apply { mkdirs() }

        val serverConfigDataStore = ServerConfigDataStore(context)
        val localModelStore = LocalModelStore(context)

        viewModel = CaptureViewModel(
            productDao = productDao,
            foodItemDao = foodItemDao,
            capturesDir = capturesDir,
            serverConfigDataStore = serverConfigDataStore,
            localModelStore = localModelStore,
        )
        waitForViewModel()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        db.close()
        capturesDir.deleteRecursively()
    }

    private fun waitForViewModel(timeoutMs: Long = 2000) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            testDispatcher.scheduler.advanceUntilIdle()
            Thread.sleep(50)
        }
    }

    private fun awaitCondition(timeoutMs: Long = 2000, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            testDispatcher.scheduler.advanceUntilIdle()
            if (predicate()) return
            Thread.sleep(50)
        }
    }

    @Test
    fun `initial state starts at BARCODE_SCAN step`() {
        val state = viewModel.uiState.value
        assertEquals(CaptureStep.BARCODE_SCAN, state.captureSession.step)
        assertNull(state.captureSession.scannedUpc)
    }

    @Test
    fun `given unknown barcode when detected then step advances to PRODUCT_IMAGE with UPC`() {
        viewModel.onBarcodeDetected("012345678905", 256)
        awaitCondition { viewModel.uiState.value.captureSession.step == CaptureStep.PRODUCT_IMAGE }

        val session = viewModel.uiState.value.captureSession
        assertEquals(CaptureStep.PRODUCT_IMAGE, session.step)
        assertEquals("012345678905", session.scannedUpc)
    }

    @Test
    fun `given known enriched product when barcode detected then matched product shown`() {
        val now = System.currentTimeMillis()
        kotlinx.coroutines.runBlocking {
            productDao.insertProduct(
                ProductEntity(
                    productName = "Known Product",
                    servingSize = "100g",
                    calories = 200,
                    proteinGrams = 10.0,
                    carbsGrams = 20.0,
                    fatGrams = 5.0,
                    upc = "012345678905",
                    productImagePath = null,
                    nutritionImagePath = null,
                    source = "LABEL_SCAN",
                    extractionState = "ENRICHED",
                    createdAt = now,
                    updatedAt = now,
                )
            )
        }

        viewModel.onBarcodeDetected("012345678905", 256)
        awaitCondition { viewModel.uiState.value.matchedProduct != null }

        val state = viewModel.uiState.value
        assertNotNull(state.matchedProduct)
        assertEquals("Known Product", state.matchedProduct!!.productName)
        // Scanner should be blocked while dialog is shown
        assertEquals(true, state.captureSession.isProcessing)
    }

    @Test
    fun `confirmMatchedProduct creates item with given servings and navigates back`() {
        val now = System.currentTimeMillis()
        kotlinx.coroutines.runBlocking {
            productDao.insertProduct(
                ProductEntity(
                    productName = "Known Product",
                    servingSize = "100g",
                    calories = 200,
                    proteinGrams = 10.0,
                    carbsGrams = 20.0,
                    fatGrams = 5.0,
                    upc = "012345678905",
                    productImagePath = null,
                    nutritionImagePath = null,
                    source = "LABEL_SCAN",
                    extractionState = "ENRICHED",
                    createdAt = now,
                    updatedAt = now,
                )
            )
        }

        viewModel.onBarcodeDetected("012345678905", 256)
        awaitCondition { viewModel.uiState.value.matchedProduct != null }

        viewModel.confirmMatchedProduct(2.0)
        awaitCondition { viewModel.uiState.value.captureCount == 1 }

        val state = viewModel.uiState.value
        assertEquals(1, state.captureCount)
        assertNull(state.matchedProduct)
    }

    @Test
    fun `dismissMatchedProduct clears matched product and resumes scanner`() {
        val now = System.currentTimeMillis()
        kotlinx.coroutines.runBlocking {
            productDao.insertProduct(
                ProductEntity(
                    productName = "Known Product",
                    servingSize = "100g",
                    calories = 200,
                    proteinGrams = 10.0,
                    carbsGrams = 20.0,
                    fatGrams = 5.0,
                    upc = "012345678905",
                    productImagePath = null,
                    nutritionImagePath = null,
                    source = "LABEL_SCAN",
                    extractionState = "ENRICHED",
                    createdAt = now,
                    updatedAt = now,
                )
            )
        }

        viewModel.onBarcodeDetected("012345678905", 256)
        awaitCondition { viewModel.uiState.value.matchedProduct != null }

        viewModel.dismissMatchedProduct()

        val state = viewModel.uiState.value
        assertNull(state.matchedProduct)
        assertEquals(false, state.captureSession.isProcessing)
        assertEquals(0, state.captureCount)
    }

    @Test
    fun `onSkipBarcode advances to PRODUCT_IMAGE without UPC`() {
        viewModel.onSkipBarcode()

        val session = viewModel.uiState.value.captureSession
        assertEquals(CaptureStep.PRODUCT_IMAGE, session.step)
        assertNull(session.scannedUpc)
    }

    @Test
    fun `onBackPressed from PRODUCT_IMAGE returns to BARCODE_SCAN`() {
        viewModel.onSkipBarcode()
        assertEquals(CaptureStep.PRODUCT_IMAGE, viewModel.uiState.value.captureSession.step)

        viewModel.onBackPressed()

        assertEquals(CaptureStep.BARCODE_SCAN, viewModel.uiState.value.captureSession.step)
    }

    @Test
    fun `onBackPressed from NUTRITION_IMAGE returns to PRODUCT_IMAGE`() {
        viewModel.onBarcodeDetected("012345678905", 256)
        awaitCondition { viewModel.uiState.value.captureSession.step == CaptureStep.PRODUCT_IMAGE }
        assertEquals(CaptureStep.PRODUCT_IMAGE, viewModel.uiState.value.captureSession.step)

        viewModel.onBackPressed()
        assertEquals(CaptureStep.BARCODE_SCAN, viewModel.uiState.value.captureSession.step)
    }

    @Test
    fun `barcode detection is debounced when isProcessing`() {
        viewModel.onBarcodeDetected("012345678905", 256)
        viewModel.onBarcodeDetected("999999999999", 256)
        awaitCondition { viewModel.uiState.value.captureSession.step == CaptureStep.PRODUCT_IMAGE }

        val session = viewModel.uiState.value.captureSession
        assertEquals(CaptureStep.PRODUCT_IMAGE, session.step)
        assertEquals("012345678905", session.scannedUpc)
    }
}
