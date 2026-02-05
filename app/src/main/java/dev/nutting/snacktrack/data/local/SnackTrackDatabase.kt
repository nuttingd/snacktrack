package dev.nutting.snacktrack.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import dev.nutting.snacktrack.data.local.dao.FoodEntryDao
import dev.nutting.snacktrack.data.local.entity.FoodEntryEntity

@Database(
    entities = [FoodEntryEntity::class],
    version = 6,
    exportSchema = false,
)
abstract class SnackTrackDatabase : RoomDatabase() {
    abstract fun foodEntryDao(): FoodEntryDao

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
    }
}
