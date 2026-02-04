package dev.nutting.snacktrack.data.local.dao

import android.content.Context
import androidx.room.Room
import dev.nutting.snacktrack.data.local.SnackTrackDatabase
import dev.nutting.snacktrack.data.local.entity.ProductEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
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

@RunWith(RobolectricTestRunner::class)
class ProductDaoTest {

    private lateinit var db: SnackTrackDatabase
    private lateinit var dao: ProductDao

    @Before
    fun setup() {
        val context: Context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, SnackTrackDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.productDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun makeProduct(
        productName: String = "Test Product",
        upc: String? = null,
        calories: Int = 200,
        protein: Double = 10.0,
        carbs: Double = 20.0,
        fat: Double = 5.0,
        extractionState: String? = "ENRICHED",
    ) = ProductEntity(
        productName = productName,
        servingSize = "1 serving",
        calories = calories,
        proteinGrams = protein,
        carbsGrams = carbs,
        fatGrams = fat,
        upc = upc,
        productImagePath = null,
        nutritionImagePath = null,
        source = "LABEL_SCAN",
        extractionState = extractionState,
        createdAt = System.currentTimeMillis(),
        updatedAt = System.currentTimeMillis(),
    )

    @Test
    fun `given product when inserted then can be retrieved by id`() = runTest {
        val id = dao.insertProduct(makeProduct(productName = "Apple"))
        val product = dao.getProductById(id)
        assertNotNull(product)
        assertEquals("Apple", product!!.productName)
    }

    @Test
    fun `given product with UPC when queried by UPC then returns product`() = runTest {
        dao.insertProduct(makeProduct(productName = "Cereal", upc = "012345678905"))
        val product = dao.getProductByUpc("012345678905")
        assertNotNull(product)
        assertEquals("Cereal", product!!.productName)
    }

    @Test
    fun `given two products with same UPC when inserted then second fails with constraint`() = runTest {
        dao.insertProduct(makeProduct(productName = "First", upc = "999999999999"))
        try {
            dao.insertProduct(makeProduct(productName = "Second", upc = "999999999999"))
            assertTrue("Should have thrown on duplicate UPC", false)
        } catch (_: Exception) {
            // Expected — unique constraint violation
        }
    }

    @Test
    fun `given products when searchProducts called then matches partial name`() = runTest {
        dao.insertProduct(makeProduct(productName = "Chocolate Milk"))
        dao.insertProduct(makeProduct(productName = "Almond Milk"))
        dao.insertProduct(makeProduct(productName = "Orange Juice"))

        val results = dao.searchProducts("Milk").first()
        assertEquals(2, results.size)
    }

    @Test
    fun `given queued products when getQueuedProducts called then returns only queued`() = runTest {
        dao.insertProduct(makeProduct(productName = "Queued 1", extractionState = "QUEUED"))
        dao.insertProduct(makeProduct(productName = "Queued 2", extractionState = "QUEUED"))
        dao.insertProduct(makeProduct(productName = "Enriched", extractionState = "ENRICHED"))

        val queued = dao.getQueuedProducts().first()
        assertEquals(2, queued.size)
    }

    @Test
    fun `given product when enriched then state and nutrition updated`() = runTest {
        val id = dao.insertProduct(makeProduct(productName = "Pending", calories = 0, extractionState = "EXTRACTING"))
        val now = System.currentTimeMillis()
        dao.enrichProduct(id, "Enriched Name", "2 cups", 350, 15.0, 40.0, 12.0, now)

        val product = dao.getProductById(id)!!
        assertEquals("ENRICHED", product.extractionState)
        assertEquals("Enriched Name", product.productName)
        assertEquals(350, product.calories)
        assertEquals(15.0, product.proteinGrams, 0.01)
        assertNull(product.extractionError)
    }

    @Test
    fun `given product when failed then state and error updated`() = runTest {
        val id = dao.insertProduct(makeProduct(extractionState = "EXTRACTING"))
        val now = System.currentTimeMillis()
        dao.failProduct(id, "Model crashed", now)

        val product = dao.getProductById(id)!!
        assertEquals("FAILED", product.extractionState)
        assertEquals("Model crashed", product.extractionError)
    }

    @Test
    fun `given failed product when requeued then state reset to QUEUED`() = runTest {
        val id = dao.insertProduct(makeProduct(extractionState = "FAILED"))
        val now = System.currentTimeMillis()
        dao.requeueProduct(id, "LOCAL", "gemma-3-4b", now)

        val product = dao.getProductById(id)!!
        assertEquals("QUEUED", product.extractionState)
        assertNull(product.extractionError)
        assertEquals("LOCAL", product.extractionProvider)
        assertEquals("gemma-3-4b", product.extractionModel)
    }
}
