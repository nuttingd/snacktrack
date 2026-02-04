package dev.nutting.snacktrack.data.local.entity

import androidx.room.Embedded
import androidx.room.Relation

data class FoodItemWithProduct(
    @Embedded val item: FoodItemEntity,
    @Relation(parentColumn = "productId", entityColumn = "id")
    val product: ProductEntity,
)
