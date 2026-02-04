package dev.nutting.snacktrack.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "food_items",
    foreignKeys = [ForeignKey(
        entity = ProductEntity::class,
        parentColumns = ["id"],
        childColumns = ["productId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [
        Index(value = ["date"]),
        Index(value = ["date", "meal"]),
        Index(value = ["productId"]),
    ],
)
data class FoodItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val productId: Long,
    val date: String,
    val meal: String,
    val servings: Double = 1.0,
    val createdAt: Long,
    val updatedAt: Long,
)
