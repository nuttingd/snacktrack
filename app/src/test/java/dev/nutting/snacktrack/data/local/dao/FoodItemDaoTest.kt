package dev.nutting.snacktrack.data.local.dao

import android.content.Context
import androidx.room.Room
import dev.nutting.snacktrack.data.local.SnackTrackDatabase
import dev.nutting.snacktrack.data.local.entity.FoodItemEntity
import dev.nutting.snacktrack.data.local.entity.ProductEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class FoodItemDaoTest {

    private lateinit var db: SnackTrackDatabase
    private lateinit var productDao: ProductDao
    private lateinit var itemDao: FoodItemDao

    @Before
    fun setup() {
        val context: Context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, SnackTrackDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        productDao = db.productDao()
        itemDao = db.foodItemDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun makeProduct(
        productName: String = "Test Product",
        calories: Int = 200,
        protein: Double = 10.0,
        carbs: Double = 20.0,
        fat: Double = 5.0,
    ) = ProductEntity(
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
        createdAt = System.currentTimeMillis(),
        updatedAt = System.currentTimeMillis(),
    )

    private fun makeItem(
        productId: Long,
        date: String = "2026-01-15",
        meal: String = "LUNCH",
        servings: Double = 1.0,
    ) = FoodItemEntity(
        productId = productId,
        date = date,
        meal = meal,
        servings = servings,
        createdAt = System.currentTimeMillis(),
        updatedAt = System.currentTimeMillis(),
    )

    @Test
    fun `given item when inserted then can be retrieved by id`() = runTest {
        val productId = productDao.insertProduct(makeProduct())
        val itemId = itemDao.insertItem(makeItem(productId))

        val item = itemDao.getItemById(itemId)
        assertEquals(productId, item!!.productId)
    }

    @Test
    fun `given items for date when queried then returns FoodItemWithProduct`() = runTest {
        val productId = productDao.insertProduct(makeProduct(productName = "Apple"))
        itemDao.insertItem(makeItem(productId, date = "2026-01-15"))
        itemDao.insertItem(makeItem(productId, date = "2026-01-15"))
        itemDao.insertItem(makeItem(productId, date = "2026-01-16"))

        val items = itemDao.getItemsWithProductByDate("2026-01-15").first()
        assertEquals(2, items.size)
        assertEquals("Apple", items[0].product.productName)
    }

    @Test
    fun `given items with servings when daily totals queried then sums are correct`() = runTest {
        val productId = productDao.insertProduct(makeProduct(calories = 200, protein = 10.0, carbs = 30.0, fat = 5.0))
        itemDao.insertItem(makeItem(productId, date = "2026-01-15", servings = 2.0))

        val product2Id = productDao.insertProduct(makeProduct(productName = "Second", calories = 100, protein = 5.0, carbs = 15.0, fat = 3.0))
        itemDao.insertItem(makeItem(product2Id, date = "2026-01-15", servings = 1.0))

        val totals = itemDao.getDailyTotals("2026-01-15").first()

        // 200*2 + 100*1 = 500
        assertEquals(500, totals.totalCalories)
        // 10*2 + 5*1 = 25
        assertEquals(25.0, totals.totalProtein, 0.01)
        // 30*2 + 15*1 = 75
        assertEquals(75.0, totals.totalCarbs, 0.01)
        // 5*2 + 3*1 = 13
        assertEquals(13.0, totals.totalFat, 0.01)
    }

    @Test
    fun `given product with items when product deleted then items cascade deleted`() = runTest {
        val productId = productDao.insertProduct(makeProduct())
        itemDao.insertItem(makeItem(productId, date = "2026-01-15"))
        itemDao.insertItem(makeItem(productId, date = "2026-01-16"))

        productDao.deleteProduct(productId)

        val items15 = itemDao.getItemsWithProductByDate("2026-01-15").first()
        val items16 = itemDao.getItemsWithProductByDate("2026-01-16").first()
        assertTrue(items15.isEmpty())
        assertTrue(items16.isEmpty())
    }

    @Test
    fun `given items when deleteItemsByProductId called then only that products items removed`() = runTest {
        val product1Id = productDao.insertProduct(makeProduct(productName = "Product 1"))
        val product2Id = productDao.insertProduct(makeProduct(productName = "Product 2"))
        itemDao.insertItem(makeItem(product1Id, date = "2026-01-15"))
        itemDao.insertItem(makeItem(product2Id, date = "2026-01-15"))

        itemDao.deleteItemsByProductId(product1Id)

        val items = itemDao.getItemsWithProductByDate("2026-01-15").first()
        assertEquals(1, items.size)
        assertEquals("Product 2", items[0].product.productName)
    }
}
