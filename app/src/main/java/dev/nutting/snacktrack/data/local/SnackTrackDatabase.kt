package dev.nutting.snacktrack.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import dev.nutting.snacktrack.data.local.dao.FoodItemDao
import dev.nutting.snacktrack.data.local.dao.ProductDao
import dev.nutting.snacktrack.data.local.entity.FoodItemEntity
import dev.nutting.snacktrack.data.local.entity.ProductEntity

@Database(
    entities = [ProductEntity::class, FoodItemEntity::class],
    version = 8,
    exportSchema = false,
)
abstract class SnackTrackDatabase : RoomDatabase() {
    abstract fun productDao(): ProductDao
    abstract fun foodItemDao(): FoodItemDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE food_entries ADD COLUMN imagePath TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE food_entries ADD COLUMN extractionState TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE food_entries ADD COLUMN extractionError TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE food_entries ADD COLUMN extractionProvider TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE food_entries ADD COLUMN extractionAttempts INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_food_entries_extractionState ON food_entries(extractionState)")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE food_entries ADD COLUMN ocrPreprocessed INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE food_entries ADD COLUMN extractionModel TEXT DEFAULT NULL")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE food_entries ADD COLUMN gpuOffloadPercent INTEGER DEFAULT NULL")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE food_entries ADD COLUMN captureResolution INTEGER DEFAULT NULL")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE food_entries ADD COLUMN upc TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE food_entries ADD COLUMN productImagePath TEXT DEFAULT NULL")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_food_entries_upc ON food_entries(upc)")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Step 1: Create products table
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS products (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        productName TEXT NOT NULL,
                        servingSize TEXT,
                        calories INTEGER NOT NULL,
                        proteinGrams REAL NOT NULL,
                        carbsGrams REAL NOT NULL,
                        fatGrams REAL NOT NULL,
                        upc TEXT,
                        productImagePath TEXT,
                        nutritionImagePath TEXT,
                        source TEXT NOT NULL,
                        extractionState TEXT DEFAULT NULL,
                        extractionError TEXT DEFAULT NULL,
                        extractionProvider TEXT DEFAULT NULL,
                        extractionModel TEXT DEFAULT NULL,
                        extractionAttempts INTEGER NOT NULL DEFAULT 0,
                        ocrPreprocessed INTEGER NOT NULL DEFAULT 0,
                        gpuOffloadPercent INTEGER DEFAULT NULL,
                        captureResolution INTEGER DEFAULT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                // Step 2a: Populate products from entries WITH UPC (deduplicated)
                // For each UPC, pick the best entry: prefer ENRICHED, then most recently updated
                db.execSQL(
                    """
                    INSERT INTO products (productName, servingSize, calories, proteinGrams, carbsGrams, fatGrams,
                        upc, productImagePath, nutritionImagePath, source, extractionState, extractionError,
                        extractionProvider, extractionModel, extractionAttempts, ocrPreprocessed,
                        gpuOffloadPercent, captureResolution, createdAt, updatedAt)
                    SELECT productName, servingSize, calories, proteinGrams, carbsGrams, fatGrams,
                        upc, productImagePath, imagePath, source, extractionState, extractionError,
                        extractionProvider, extractionModel, extractionAttempts, ocrPreprocessed,
                        gpuOffloadPercent, captureResolution, createdAt, updatedAt
                    FROM food_entries
                    WHERE upc IS NOT NULL
                    AND id IN (
                        SELECT id FROM food_entries e2
                        WHERE e2.upc = food_entries.upc
                        ORDER BY CASE WHEN e2.extractionState = 'ENRICHED' THEN 0 ELSE 1 END, e2.updatedAt DESC
                        LIMIT 1
                    )
                    GROUP BY upc
                    """.trimIndent()
                )

                // Step 2b: Populate products from entries WITHOUT UPC (each becomes its own product)
                db.execSQL(
                    """
                    INSERT INTO products (productName, servingSize, calories, proteinGrams, carbsGrams, fatGrams,
                        upc, productImagePath, nutritionImagePath, source, extractionState, extractionError,
                        extractionProvider, extractionModel, extractionAttempts, ocrPreprocessed,
                        gpuOffloadPercent, captureResolution, createdAt, updatedAt)
                    SELECT productName, servingSize, calories, proteinGrams, carbsGrams, fatGrams,
                        NULL, productImagePath, imagePath, source, extractionState, extractionError,
                        extractionProvider, extractionModel, extractionAttempts, ocrPreprocessed,
                        gpuOffloadPercent, captureResolution, createdAt, updatedAt
                    FROM food_entries
                    WHERE upc IS NULL
                    """.trimIndent()
                )

                // Step 3: Create food_items table
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS food_items (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        productId INTEGER NOT NULL,
                        date TEXT NOT NULL,
                        meal TEXT NOT NULL,
                        servings REAL NOT NULL DEFAULT 1.0,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        FOREIGN KEY (productId) REFERENCES products(id) ON DELETE CASCADE
                    )
                    """.trimIndent()
                )

                // Step 4a: Populate food_items for entries WITH UPC (map to deduped product by UPC)
                db.execSQL(
                    """
                    INSERT INTO food_items (productId, date, meal, servings, createdAt, updatedAt)
                    SELECT p.id, fe.date, fe.meal, fe.servings, fe.createdAt, fe.updatedAt
                    FROM food_entries fe
                    INNER JOIN products p ON p.upc = fe.upc
                    WHERE fe.upc IS NOT NULL
                    """.trimIndent()
                )

                // Step 4b: Populate food_items for entries WITHOUT UPC (1:1 mapping by matching all product fields)
                // Since each non-UPC entry became its own product, match by createdAt + productName + source
                db.execSQL(
                    """
                    INSERT INTO food_items (productId, date, meal, servings, createdAt, updatedAt)
                    SELECT p.id, fe.date, fe.meal, fe.servings, fe.createdAt, fe.updatedAt
                    FROM food_entries fe
                    INNER JOIN products p ON p.upc IS NULL
                        AND p.createdAt = fe.createdAt
                        AND p.productName = fe.productName
                        AND p.calories = fe.calories
                    WHERE fe.upc IS NULL
                    """.trimIndent()
                )

                // Step 5: Drop old table
                db.execSQL("DROP TABLE IF EXISTS food_entries")

                // Step 6: Create indices
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_products_upc ON products(upc)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_products_extractionState ON products(extractionState)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_food_items_date ON food_items(date)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_food_items_date_meal ON food_items(date, meal)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_food_items_productId ON food_items(productId)")
            }
        }
    }
}
