package dev.nutting.snacktrack.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import dev.nutting.snacktrack.data.local.entity.FoodItemEntity
import dev.nutting.snacktrack.data.local.entity.FoodItemWithProduct
import kotlinx.coroutines.flow.Flow

data class DailyTotals(
    val totalCalories: Int,
    val totalProtein: Double,
    val totalCarbs: Double,
    val totalFat: Double,
)

@Dao
interface FoodItemDao {

    @Insert
    suspend fun insertItem(item: FoodItemEntity): Long

    @Update
    suspend fun updateItem(item: FoodItemEntity)

    @Query("DELETE FROM food_items WHERE id = :id")
    suspend fun deleteItem(id: Long)

    @Query("SELECT * FROM food_items WHERE id = :id")
    suspend fun getItemById(id: Long): FoodItemEntity?

    @Transaction
    @Query(
        """
        SELECT * FROM food_items
        WHERE date = :date
        ORDER BY createdAt ASC
        """
    )
    fun getItemsWithProductByDate(date: String): Flow<List<FoodItemWithProduct>>

    @Query(
        """
        SELECT
            COALESCE(SUM(p.calories * i.servings), 0) AS totalCalories,
            COALESCE(SUM(p.proteinGrams * i.servings), 0.0) AS totalProtein,
            COALESCE(SUM(p.carbsGrams * i.servings), 0.0) AS totalCarbs,
            COALESCE(SUM(p.fatGrams * i.servings), 0.0) AS totalFat
        FROM food_items i
        INNER JOIN products p ON p.id = i.productId
        WHERE i.date = :date
        """
    )
    fun getDailyTotals(date: String): Flow<DailyTotals>

    @Query("DELETE FROM food_items WHERE productId = :productId")
    suspend fun deleteItemsByProductId(productId: Long)
}
