package dev.nutting.snacktrack.data.local

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class Migration7To8Test {

    private fun createV7Database(): android.database.sqlite.SQLiteDatabase {
        val context = RuntimeEnvironment.getApplication()
        val dbFile = context.getDatabasePath("migration-7-8-test-db")
        dbFile.parentFile?.mkdirs()
        val sqliteDb = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        sqliteDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS food_entries (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                date TEXT NOT NULL,
                meal TEXT NOT NULL,
                productName TEXT NOT NULL,
                servingSize TEXT,
                servings REAL NOT NULL DEFAULT 1.0,
                calories INTEGER NOT NULL,
                proteinGrams REAL NOT NULL,
                carbsGrams REAL NOT NULL,
                fatGrams REAL NOT NULL,
                source TEXT NOT NULL,
                createdAt INTEGER NOT NULL,
                updatedAt INTEGER NOT NULL,
                imagePath TEXT DEFAULT NULL,
                extractionState TEXT DEFAULT NULL,
                extractionError TEXT DEFAULT NULL,
                extractionProvider TEXT DEFAULT NULL,
                extractionAttempts INTEGER NOT NULL DEFAULT 0,
                ocrPreprocessed INTEGER NOT NULL DEFAULT 0,
                extractionModel TEXT DEFAULT NULL,
                gpuOffloadPercent INTEGER DEFAULT NULL,
                captureResolution INTEGER DEFAULT NULL,
                upc TEXT DEFAULT NULL,
                productImagePath TEXT DEFAULT NULL
            )
            """.trimIndent()
        )
        return sqliteDb
    }

    private fun runMigration(db: android.database.sqlite.SQLiteDatabase) {
        val migration = SnackTrackDatabase.MIGRATION_7_8
        val supportDb = object : androidx.sqlite.db.SupportSQLiteDatabase {
            override fun execSQL(sql: String) = db.execSQL(sql)
            override fun execSQL(sql: String, bindArgs: Array<out Any?>) = db.execSQL(sql, bindArgs)
            // Minimal delegation for migration — only execSQL is used
            override fun compileStatement(sql: String) = throw UnsupportedOperationException()
            override fun beginTransaction() = db.beginTransaction()
            override fun beginTransactionNonExclusive() = db.beginTransactionNonExclusive()
            override fun beginTransactionWithListener(transactionListener: android.database.sqlite.SQLiteTransactionListener) = db.beginTransactionWithListener(transactionListener)
            override fun beginTransactionWithListenerNonExclusive(transactionListener: android.database.sqlite.SQLiteTransactionListener) = db.beginTransactionWithListenerNonExclusive(transactionListener)
            override fun endTransaction() = db.endTransaction()
            override fun setTransactionSuccessful() = db.setTransactionSuccessful()
            override fun inTransaction() = db.inTransaction()
            override val isDbLockedByCurrentThread get() = db.isDbLockedByCurrentThread
            override fun yieldIfContendedSafely() = db.yieldIfContendedSafely()
            override fun yieldIfContendedSafely(sleepAfterYieldDelay: Long) = db.yieldIfContendedSafely(sleepAfterYieldDelay)
            override val isReadOnly get() = db.isReadOnly
            @Suppress("DEPRECATION")
            override var version: Int
                get() = db.version
                set(value) { db.version = value }
            @Suppress("DEPRECATION")
            override val maximumSize get() = db.maximumSize
            override fun setMaximumSize(numBytes: Long) = db.setMaximumSize(numBytes)
            @Suppress("DEPRECATION")
            override var pageSize: Long
                get() = db.pageSize
                set(value) { db.pageSize = value }
            override fun query(query: String) = db.rawQuery(query, null)
            override fun query(query: String, bindArgs: Array<out Any?>) = db.rawQuery(query, bindArgs.map { it?.toString() }.toTypedArray())
            override fun query(query: androidx.sqlite.db.SupportSQLiteQuery) = throw UnsupportedOperationException()
            override fun query(query: androidx.sqlite.db.SupportSQLiteQuery, cancellationSignal: android.os.CancellationSignal?) = throw UnsupportedOperationException()
            override fun insert(table: String, conflictAlgorithm: Int, values: ContentValues) = db.insertWithOnConflict(table, null, values, conflictAlgorithm)
            override fun delete(table: String, whereClause: String?, whereArgs: Array<out Any?>?) = db.delete(table, whereClause, whereArgs?.map { it?.toString() }?.toTypedArray())
            override fun update(table: String, conflictAlgorithm: Int, values: ContentValues, whereClause: String?, whereArgs: Array<out Any?>?) = db.updateWithOnConflict(table, values, whereClause, whereArgs?.map { it?.toString() }?.toTypedArray(), conflictAlgorithm)
            override fun needUpgrade(newVersion: Int) = throw UnsupportedOperationException()
            override val path get() = db.path
            override fun setLocale(locale: java.util.Locale) = db.setLocale(locale)
            override fun setMaxSqlCacheSize(cacheSize: Int) = db.setMaxSqlCacheSize(cacheSize)
            override fun setForeignKeyConstraintsEnabled(enabled: Boolean) = db.setForeignKeyConstraintsEnabled(enabled)
            override fun enableWriteAheadLogging() = db.enableWriteAheadLogging()
            override fun disableWriteAheadLogging() = throw UnsupportedOperationException()
            override val isWriteAheadLoggingEnabled get() = db.isWriteAheadLoggingEnabled
            override val attachedDbs get() = db.attachedDbs
            override val isDatabaseIntegrityOk get() = db.isDatabaseIntegrityOk
            override fun close() = db.close()
            override val isOpen get() = db.isOpen
        }
        migration.migrate(supportDb)
    }

    private fun insertV7Entry(
        db: android.database.sqlite.SQLiteDatabase,
        productName: String,
        date: String = "2026-01-15",
        meal: String = "LUNCH",
        upc: String? = null,
        extractionState: String? = "ENRICHED",
        calories: Int = 200,
        protein: Double = 10.0,
        carbs: Double = 20.0,
        fat: Double = 5.0,
        servings: Double = 1.0,
        imagePath: String? = null,
        productImagePath: String? = null,
        extractionProvider: String? = "REMOTE",
        extractionModel: String? = "gpt-4o",
        ocrPreprocessed: Int = 0,
        createdAt: Long = System.currentTimeMillis(),
        updatedAt: Long = System.currentTimeMillis(),
    ): Long {
        val values = ContentValues().apply {
            put("date", date)
            put("meal", meal)
            put("productName", productName)
            put("servingSize", "1 serving")
            put("servings", servings)
            put("calories", calories)
            put("proteinGrams", protein)
            put("carbsGrams", carbs)
            put("fatGrams", fat)
            put("source", "LABEL_SCAN")
            put("createdAt", createdAt)
            put("updatedAt", updatedAt)
            put("imagePath", imagePath)
            put("extractionState", extractionState)
            put("extractionProvider", extractionProvider)
            put("extractionModel", extractionModel)
            put("ocrPreprocessed", ocrPreprocessed)
            put("upc", upc)
            put("productImagePath", productImagePath)
        }
        return db.insertOrThrow("food_entries", null, values)
    }

    @Test
    fun `given shared UPC with ENRICHED and FAILED entries when migrated then ENRICHED product is picked`() {
        val db = createV7Database()
        val now = System.currentTimeMillis()

        // Insert FAILED entry first, then ENRICHED — dedup should pick ENRICHED
        insertV7Entry(db, "Bad Product", upc = "111111111111", extractionState = "FAILED", calories = 100, createdAt = now, updatedAt = now)
        insertV7Entry(db, "Good Product", upc = "111111111111", extractionState = "ENRICHED", calories = 250, createdAt = now + 1, updatedAt = now + 1)

        runMigration(db)

        // Should have exactly 1 product for this UPC
        val cursor = db.rawQuery("SELECT productName, calories, extractionState FROM products WHERE upc = '111111111111'", null)
        assertTrue(cursor.moveToFirst())
        assertEquals("Good Product", cursor.getString(0))
        assertEquals(250, cursor.getInt(1))
        assertEquals("ENRICHED", cursor.getString(2))
        assertEquals(1, cursor.count)
        cursor.close()

        // Both entries should have food_items pointing to same product
        val itemCursor = db.rawQuery("SELECT COUNT(*) FROM food_items", null)
        assertTrue(itemCursor.moveToFirst())
        assertEquals(2, itemCursor.getInt(0))
        itemCursor.close()

        db.close()
    }

    @Test
    fun `given non-UPC entries when migrated then each gets own product`() {
        val db = createV7Database()
        val now = System.currentTimeMillis()

        insertV7Entry(db, "Apple", upc = null, calories = 95, createdAt = now, updatedAt = now)
        insertV7Entry(db, "Banana", upc = null, calories = 105, createdAt = now + 1, updatedAt = now + 1)

        runMigration(db)

        val cursor = db.rawQuery("SELECT COUNT(*) FROM products WHERE upc IS NULL", null)
        assertTrue(cursor.moveToFirst())
        assertEquals(2, cursor.getInt(0))
        cursor.close()

        // Each should have a corresponding food_item
        val itemCursor = db.rawQuery("SELECT COUNT(*) FROM food_items", null)
        assertTrue(itemCursor.moveToFirst())
        assertEquals(2, itemCursor.getInt(0))
        itemCursor.close()

        db.close()
    }

    @Test
    fun `given entry with extraction metadata when migrated then product preserves metadata`() {
        val db = createV7Database()
        val now = System.currentTimeMillis()

        insertV7Entry(
            db, "Tracked Product",
            upc = "222222222222",
            extractionState = "ENRICHED",
            extractionProvider = "LOCAL",
            extractionModel = "gemma-3-4b",
            ocrPreprocessed = 1,
            createdAt = now,
            updatedAt = now,
        )

        runMigration(db)

        val cursor = db.rawQuery(
            "SELECT extractionState, extractionProvider, extractionModel, ocrPreprocessed FROM products WHERE upc = '222222222222'",
            null,
        )
        assertTrue(cursor.moveToFirst())
        assertEquals("ENRICHED", cursor.getString(0))
        assertEquals("LOCAL", cursor.getString(1))
        assertEquals("gemma-3-4b", cursor.getString(2))
        assertEquals(1, cursor.getInt(3))
        cursor.close()

        db.close()
    }

    @Test
    fun `given entry with image paths when migrated then product preserves paths`() {
        val db = createV7Database()
        val now = System.currentTimeMillis()

        insertV7Entry(
            db, "Imaged Product",
            upc = "333333333333",
            imagePath = "nutrition_123.jpg",
            productImagePath = "product_123.jpg",
            createdAt = now,
            updatedAt = now,
        )

        runMigration(db)

        val cursor = db.rawQuery(
            "SELECT nutritionImagePath, productImagePath FROM products WHERE upc = '333333333333'",
            null,
        )
        assertTrue(cursor.moveToFirst())
        assertEquals("nutrition_123.jpg", cursor.getString(0))
        assertEquals("product_123.jpg", cursor.getString(1))
        cursor.close()

        db.close()
    }

    @Test
    fun `given migration completed then indices are created`() {
        val db = createV7Database()
        runMigration(db)

        val indexNames = mutableListOf<String>()
        val cursor = db.rawQuery("SELECT name FROM sqlite_master WHERE type='index'", null)
        while (cursor.moveToNext()) {
            indexNames.add(cursor.getString(0))
        }
        cursor.close()

        assertTrue("products UPC index should exist", indexNames.contains("index_products_upc"))
        assertTrue("products extractionState index should exist", indexNames.contains("index_products_extractionState"))
        assertTrue("food_items date index should exist", indexNames.contains("index_food_items_date"))
        assertTrue("food_items date+meal index should exist", indexNames.contains("index_food_items_date_meal"))
        assertTrue("food_items productId index should exist", indexNames.contains("index_food_items_productId"))

        db.close()
    }

    @Test
    fun `given migration completed then food_entries table is dropped`() {
        val db = createV7Database()
        insertV7Entry(db, "Some Entry", createdAt = System.currentTimeMillis(), updatedAt = System.currentTimeMillis())
        runMigration(db)

        val cursor = db.rawQuery(
            "SELECT name FROM sqlite_master WHERE type='table' AND name='food_entries'",
            null,
        )
        assertEquals("food_entries table should be dropped", 0, cursor.count)
        cursor.close()

        db.close()
    }
}
