package dev.nutting.snacktrack.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class Meal {
    BREAKFAST, LUNCH, DINNER, SNACK
}

enum class EntrySource {
    LABEL_SCAN, MANUAL
}

@Entity(
    tableName = "food_entries",
    indices = [
        Index(value = ["date"]),
        Index(value = ["date", "meal"]),
        Index(value = ["extractionState"]),
    ],
)
data class FoodEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: String,
    val meal: String,
    val productName: String,
    val servingSize: String?,
    val servings: Double = 1.0,
    val calories: Int,
    val proteinGrams: Double,
    val carbsGrams: Double,
    val fatGrams: Double,
    val source: String,
    val createdAt: Long,
    val updatedAt: Long,
    @ColumnInfo(defaultValue = "NULL") val imagePath: String? = null,
    @ColumnInfo(defaultValue = "NULL") val extractionState: String? = null,
    @ColumnInfo(defaultValue = "NULL") val extractionError: String? = null,
    @ColumnInfo(defaultValue = "NULL") val extractionProvider: String? = null,
    @ColumnInfo(defaultValue = "0") val extractionAttempts: Int = 0,
    @ColumnInfo(defaultValue = "0") val ocrPreprocessed: Int = 0,
    @ColumnInfo(defaultValue = "NULL") val extractionModel: String? = null,
    @ColumnInfo(defaultValue = "NULL") val gpuOffloadPercent: Int? = null,
    @ColumnInfo(defaultValue = "NULL") val captureResolution: Int? = null,
)
