package dev.nutting.snacktrack.data.local

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class MigrationTest {

    @Test
    fun `given v6 schema when migration 6 to 7 runs then upc and productImagePath columns exist with null defaults`() {
        val context = RuntimeEnvironment.getApplication()

        // Create a v6-like database manually using SQLite
        val dbFile = context.getDatabasePath("migration-test-db")
        dbFile.parentFile?.mkdirs()
        val sqliteDb = SQLiteDatabase.openOrCreateDatabase(dbFile, null)

        // Create the v6 table schema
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
                captureResolution INTEGER DEFAULT NULL
            )
            """.trimIndent()
        )

        // Insert a pre-migration row
        val values = ContentValues().apply {
            put("date", "2026-02-04")
            put("meal", "LUNCH")
            put("productName", "Test Product")
            put("servingSize", "100g")
            put("servings", 1.0)
            put("calories", 200)
            put("proteinGrams", 10.0)
            put("carbsGrams", 20.0)
            put("fatGrams", 5.0)
            put("source", "LABEL_SCAN")
            put("createdAt", System.currentTimeMillis())
            put("updatedAt", System.currentTimeMillis())
            put("extractionState", "ENRICHED")
        }
        sqliteDb.insertOrThrow("food_entries", null, values)

        // Run migration SQL (same as MIGRATION_6_7)
        sqliteDb.execSQL("ALTER TABLE food_entries ADD COLUMN upc TEXT DEFAULT NULL")
        sqliteDb.execSQL("ALTER TABLE food_entries ADD COLUMN productImagePath TEXT DEFAULT NULL")
        sqliteDb.execSQL("CREATE INDEX IF NOT EXISTS index_food_entries_upc ON food_entries(upc)")

        // Verify columns exist and are null for existing rows
        val cursor = sqliteDb.rawQuery("SELECT upc, productImagePath FROM food_entries", null)
        assertTrue("Expected at least one row after migration", cursor.moveToFirst())
        assertNull("upc should be null for migrated rows", cursor.getString(0))
        assertNull("productImagePath should be null for migrated rows", cursor.getString(1))
        cursor.close()

        // Verify the UPC index exists
        val indexCursor = sqliteDb.rawQuery(
            "SELECT name FROM sqlite_master WHERE type='index' AND name='index_food_entries_upc'",
            null,
        )
        assertTrue("UPC index should exist after migration", indexCursor.moveToFirst())
        indexCursor.close()

        sqliteDb.close()
        dbFile.delete()
    }

    @Test
    fun `given v8 schema when inserting product with upc then upc is queryable`() {
        val context = RuntimeEnvironment.getApplication()

        // Use Room in-memory database (now at v8 with products + food_items)
        val db = Room.inMemoryDatabaseBuilder(context, SnackTrackDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        val sqliteDb = db.openHelper.writableDatabase

        val values = ContentValues().apply {
            put("productName", "UPC Product")
            put("servingSize", "1 serving")
            put("calories", 300)
            put("proteinGrams", 15.0)
            put("carbsGrams", 30.0)
            put("fatGrams", 8.0)
            put("source", "LABEL_SCAN")
            put("createdAt", System.currentTimeMillis())
            put("updatedAt", System.currentTimeMillis())
            put("upc", "012345678905")
            put("productImagePath", "product_123.jpg")
            put("extractionState", "ENRICHED")
        }
        val id = sqliteDb.insert("products", SQLiteDatabase.CONFLICT_REPLACE, values)
        assertTrue("Insert should succeed", id > 0)

        val cursor = sqliteDb.query(
            "SELECT upc, productImagePath FROM products WHERE id = ?",
            arrayOf(id.toString()),
        )
        assertTrue(cursor.moveToFirst())
        assertEquals("012345678905", cursor.getString(0))
        assertEquals("product_123.jpg", cursor.getString(1))
        cursor.close()

        db.close()
    }
}
