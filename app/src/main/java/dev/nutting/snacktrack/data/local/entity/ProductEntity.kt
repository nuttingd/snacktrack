package dev.nutting.snacktrack.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "products",
    indices = [
        Index(value = ["upc"], unique = true),
        Index(value = ["extractionState"]),
    ],
)
data class ProductEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val productName: String,
    val servingSize: String?,
    val calories: Int,
    val proteinGrams: Double,
    val carbsGrams: Double,
    val fatGrams: Double,
    val upc: String?,
    val productImagePath: String?,
    val nutritionImagePath: String?,
    val source: String,
    @ColumnInfo(defaultValue = "NULL") val extractionState: String? = null,
    @ColumnInfo(defaultValue = "NULL") val extractionError: String? = null,
    @ColumnInfo(defaultValue = "NULL") val extractionProvider: String? = null,
    @ColumnInfo(defaultValue = "NULL") val extractionModel: String? = null,
    @ColumnInfo(defaultValue = "0") val extractionAttempts: Int = 0,
    @ColumnInfo(defaultValue = "0") val ocrPreprocessed: Int = 0,
    @ColumnInfo(defaultValue = "NULL") val gpuOffloadPercent: Int? = null,
    @ColumnInfo(defaultValue = "NULL") val captureResolution: Int? = null,
    val createdAt: Long,
    val updatedAt: Long,
)
