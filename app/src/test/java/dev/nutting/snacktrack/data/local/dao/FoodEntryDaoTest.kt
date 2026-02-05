package dev.nutting.snacktrack.data.local.dao

import android.content.Context
import androidx.room.Room
import dev.nutting.snacktrack.data.local.SnackTrackDatabase
import dev.nutting.snacktrack.data.local.entity.EntrySource
import dev.nutting.snacktrack.data.local.entity.FoodEntryEntity
import dev.nutting.snacktrack.data.local.entity.Meal
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class FoodEntryDaoTest {

    private lateinit var db: SnackTrackDatabase
    private lateinit var dao: FoodEntryDao

    @Before
    fun setup() {
        val context: Context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, SnackTrackDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.foodEntryDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `given entries for date when queried then returns correct entries`() = runTest {
        dao.insertEntry(makeEntry(date = "2026-01-15", productName = "Apple"))
        dao.insertEntry(makeEntry(date = "2026-01-15", productName = "Banana"))
        dao.insertEntry(makeEntry(date = "2026-01-16", productName = "Carrot"))

        val entries = dao.getEntriesByDate("2026-01-15").first()

        assertEquals(2, entries.size)
        assertEquals("Apple", entries[0].productName)
        assertEquals("Banana", entries[1].productName)
    }

    @Test
    fun `given entries when daily totals queried then sums are correct including serving multiplier`() = runTest {
        dao.insertEntry(makeEntry(
            date = "2026-01-15",
            calories = 200,
            protein = 10.0,
            carbs = 30.0,
            fat = 5.0,
            servings = 2.0,
        ))
        dao.insertEntry(makeEntry(
            date = "2026-01-15",
            calories = 100,
            protein = 5.0,
            carbs = 15.0,
            fat = 3.0,
            servings = 1.0,
        ))

        val totals = dao.getDailyTotals("2026-01-15").first()

        // First entry: 200*2 + 100*1 = 500
        assertEquals(500, totals.totalCalories)
        // First entry: 10*2 + 5*1 = 25
        assertEquals(25.0, totals.totalProtein, 0.01)
        // First entry: 30*2 + 15*1 = 75
        assertEquals(75.0, totals.totalCarbs, 0.01)
        // First entry: 5*2 + 3*1 = 13
        assertEquals(13.0, totals.totalFat, 0.01)
    }

    private fun makeEntry(
        date: String = "2026-01-15",
        productName: String = "Test Food",
        calories: Int = 100,
        protein: Double = 5.0,
        carbs: Double = 10.0,
        fat: Double = 3.0,
        servings: Double = 1.0,
        meal: Meal = Meal.BREAKFAST,
    ) = FoodEntryEntity(
        date = date,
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
