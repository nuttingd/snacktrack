package dev.nutting.snacktrack.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import dev.nutting.snacktrack.data.local.entity.FoodEntryEntity
import kotlinx.coroutines.flow.Flow

data class DailyTotals(
    val totalCalories: Int,
    val totalProtein: Double,
    val totalCarbs: Double,
    val totalFat: Double,
)

@Dao
interface FoodEntryDao {

    @Query(
        """
        SELECT * FROM food_entries
        WHERE date = :date
        ORDER BY createdAt ASC
        """
    )
    fun getEntriesByDate(date: String): Flow<List<FoodEntryEntity>>

    @Query(
        """
        SELECT
            COALESCE(SUM(calories * servings), 0) AS totalCalories,
            COALESCE(SUM(proteinGrams * servings), 0.0) AS totalProtein,
            COALESCE(SUM(carbsGrams * servings), 0.0) AS totalCarbs,
            COALESCE(SUM(fatGrams * servings), 0.0) AS totalFat
        FROM food_entries
        WHERE date = :date
        """
    )
    fun getDailyTotals(date: String): Flow<DailyTotals>

    @Insert
    suspend fun insertEntry(entry: FoodEntryEntity): Long

    @Update
    suspend fun updateEntry(entry: FoodEntryEntity)

    @Query("DELETE FROM food_entries WHERE id = :id")
    suspend fun deleteEntry(id: Long)

    @Query("SELECT * FROM food_entries WHERE id = :id")
    suspend fun getEntryById(id: Long): FoodEntryEntity?

    @Query("SELECT * FROM food_entries WHERE id = :id")
    fun getEntryByIdFlow(id: Long): Flow<FoodEntryEntity?>

    @Query("SELECT * FROM food_entries WHERE extractionState = 'QUEUED' ORDER BY createdAt ASC")
    fun getQueuedEntries(): Flow<List<FoodEntryEntity>>

    @Query("SELECT COUNT(*) FROM food_entries WHERE extractionState = 'EXTRACTING'")
    suspend fun getExtractingCount(): Int

    @Query("UPDATE food_entries SET extractionState = 'QUEUED' WHERE extractionState = 'EXTRACTING'")
    suspend fun resetStuckExtractions()

    @Query(
        """
        UPDATE food_entries SET
            extractionState = 'ENRICHED',
            productName = :productName,
            servingSize = :servingSize,
            calories = :calories,
            proteinGrams = :proteinGrams,
            carbsGrams = :carbsGrams,
            fatGrams = :fatGrams,
            extractionError = NULL,
            updatedAt = :updatedAt
        WHERE id = :id
        """
    )
    suspend fun enrichEntry(
        id: Long,
        productName: String,
        servingSize: String?,
        calories: Int,
        proteinGrams: Double,
        carbsGrams: Double,
        fatGrams: Double,
        updatedAt: Long,
    )

    @Query(
        """
        UPDATE food_entries SET
            extractionState = 'FAILED',
            extractionError = :error,
            updatedAt = :updatedAt
        WHERE id = :id
        """
    )
    suspend fun failEntry(id: Long, error: String, updatedAt: Long)

    @Query(
        """
        UPDATE food_entries SET
            extractionState = 'EXTRACTING',
            extractionAttempts = extractionAttempts + 1,
            extractionProvider = :provider,
            extractionModel = :model,
            updatedAt = :updatedAt
        WHERE id = :id
        """
    )
    suspend fun markExtracting(id: Long, provider: String, model: String?, updatedAt: Long)

    @Query(
        """
        UPDATE food_entries SET
            extractionState = 'QUEUED',
            extractionError = NULL,
            extractionProvider = :provider,
            extractionModel = :model,
            updatedAt = :updatedAt
        WHERE id = :id
        """
    )
    suspend fun requeueEntry(id: Long, provider: String, model: String?, updatedAt: Long)
}
