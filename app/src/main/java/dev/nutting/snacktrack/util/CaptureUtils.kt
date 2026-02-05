package dev.nutting.snacktrack.util

import android.content.Context
import dev.nutting.snacktrack.data.local.entity.Meal
import java.io.File
import java.time.LocalTime

fun nearestMeal(): Meal {
    val now = LocalTime.now()
    return when {
        now.isBefore(LocalTime.of(11, 0)) -> Meal.BREAKFAST
        now.isBefore(LocalTime.of(14, 0)) -> Meal.LUNCH
        now.isBefore(LocalTime.of(17, 0)) -> Meal.SNACK
        else -> Meal.DINNER
    }
}

fun capturesDir(context: Context): File =
    File(context.getExternalFilesDir(null), "captures").also { it.mkdirs() }
