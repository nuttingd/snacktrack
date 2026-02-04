package dev.nutting.snacktrack.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import dev.nutting.snacktrack.data.local.entity.ProductEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ProductDao {

    @Insert
    suspend fun insertProduct(product: ProductEntity): Long

    @Update
    suspend fun updateProduct(product: ProductEntity)

    @Query("DELETE FROM products WHERE id = :id")
    suspend fun deleteProduct(id: Long)

    @Query("SELECT * FROM products WHERE id = :id")
    suspend fun getProductById(id: Long): ProductEntity?

    @Query("SELECT * FROM products WHERE id = :id")
    fun getProductByIdFlow(id: Long): Flow<ProductEntity?>

    @Query("SELECT * FROM products WHERE upc = :upc LIMIT 1")
    suspend fun getProductByUpc(upc: String): ProductEntity?

    @Query("SELECT * FROM products WHERE productName LIKE '%' || :query || '%' ORDER BY updatedAt DESC")
    fun searchProducts(query: String): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products ORDER BY updatedAt DESC")
    fun getAllProducts(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products WHERE extractionState = 'QUEUED' ORDER BY createdAt ASC")
    fun getQueuedProducts(): Flow<List<ProductEntity>>

    @Query("SELECT COUNT(*) FROM products WHERE extractionState = 'EXTRACTING'")
    suspend fun getExtractingCount(): Int

    @Query("UPDATE products SET extractionState = 'QUEUED' WHERE extractionState = 'EXTRACTING'")
    suspend fun resetStuckExtractions()

    @Query(
        """
        UPDATE products SET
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
        UPDATE products SET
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
    suspend fun enrichProduct(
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
        UPDATE products SET
            extractionState = 'FAILED',
            extractionError = :error,
            updatedAt = :updatedAt
        WHERE id = :id
        """
    )
    suspend fun failProduct(id: Long, error: String, updatedAt: Long)

    @Query(
        """
        UPDATE products SET
            extractionState = 'QUEUED',
            extractionError = NULL,
            extractionProvider = :provider,
            extractionModel = :model,
            updatedAt = :updatedAt
        WHERE id = :id
        """
    )
    suspend fun requeueProduct(id: Long, provider: String, model: String?, updatedAt: Long)
}
