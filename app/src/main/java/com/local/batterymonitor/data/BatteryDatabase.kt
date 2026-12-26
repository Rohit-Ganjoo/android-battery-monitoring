package com.local.batterymonitor.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        BatteryReadingRaw::class,
        BatteryReadingMinute::class,
        AppCategoryEntity::class,
        AppCategoryOverrideEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class BatteryDatabase : RoomDatabase() {
    abstract fun batteryDao(): BatteryDao
    abstract fun appCategoryDao(): AppCategoryDao

    companion object {
        @Volatile
        private var instance: BatteryDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE battery_readings_raw ADD COLUMN chargerType TEXT")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS app_categories (
                        id TEXT NOT NULL PRIMARY KEY,
                        name TEXT NOT NULL,
                        isBuiltIn INTEGER NOT NULL,
                        sortOrder INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS app_category_overrides (
                        packageName TEXT NOT NULL PRIMARY KEY,
                        categoryId TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                BuiltInCategories.ALL.forEach { cat ->
                    db.execSQL(
                        "INSERT OR IGNORE INTO app_categories (id, name, isBuiltIn, sortOrder) VALUES (?, ?, ?, ?)",
                        arrayOf(cat.id, cat.name, if (cat.isBuiltIn) 1 else 0, cat.sortOrder)
                    )
                }
            }
        }

        fun getInstance(context: Context): BatteryDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    BatteryDatabase::class.java,
                    "battery_monitor.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
