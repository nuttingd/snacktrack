package dev.nutting.snacktrack.ui.capture

import android.content.Context
import androidx.room.Room
import dev.nutting.snacktrack.data.local.SnackTrackDatabase
import dev.nutting.snacktrack.data.local.dao.ProductDao
import dev.nutting.snacktrack.data.local.entity.ProductEntity
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class BarcodeLookupTest {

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

    @Test
    fun `given enriched product with UPC exists when getProductByUpc called then product is returned`() = runTest {
        dao.insertProduct(makeProduct(upc = "012345678905", extractionState = "ENRICHED", productName = "Test Cereal"))

        val result = dao.getProductByUpc("012345678905")

        assertNotNull(result)
        assertEquals("Test Cereal", result!!.productName)
        assertEquals("012345678905", result.upc)
    }

    @Test
    fun `given no product with UPC when queried then null is returned`() = runTest {
        dao.insertProduct(makeProduct(upc = "999999999999", extractionState = "ENRICHED", productName = "Other Product"))

        val result = dao.getProductByUpc("012345678905")

        assertNull(result)
    }

    @Test
    fun `given FAILED product with UPC when queried then product returned but not enriched`() = runTest {
        dao.insertProduct(makeProduct(upc = "012345678905", extractionState = "FAILED", productName = "Failed Product"))

        val result = dao.getProductByUpc("012345678905")

        assertNotNull(result)
        assertEquals("FAILED", result!!.extractionState)
    }

    private fun makeProduct(
        upc: String? = null,
        extractionState: String? = null,
        productName: String = "Test Food",
    ) = ProductEntity(
        productName = productName,
        servingSize = "100g",
        calories = 200,
        proteinGrams = 10.0,
        carbsGrams = 20.0,
        fatGrams = 5.0,
        upc = upc,
        productImagePath = null,
        nutritionImagePath = null,
        source = "LABEL_SCAN",
        extractionState = extractionState,
        createdAt = System.currentTimeMillis(),
        updatedAt = System.currentTimeMillis(),
    )
}
