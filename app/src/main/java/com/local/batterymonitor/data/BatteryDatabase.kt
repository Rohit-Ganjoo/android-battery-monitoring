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
        AppCategoryOverrideEntity::class,
        HourlySummaryEntity::class,
        DailySummaryEntity::class,
        ForecastHistoryEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class BatteryDatabase : RoomDatabase() {
    abstract fun batteryDao(): BatteryDao
    abstract fun appCategoryDao(): AppCategoryDao
    abstract fun summaryDao(): SummaryDao
    abstract fun forecastHistoryDao(): ForecastHistoryDao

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
                        arrayOf<Any>(cat.id, cat.name, if (cat.isBuiltIn) 1 else 0, cat.sortOrder)
                    )
                }
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS hourly_summary (
                        hourStartMs INTEGER NOT NULL PRIMARY KEY,
                        sampleCount INTEGER NOT NULL,
                        coveredMs INTEGER NOT NULL,
                        startPercent INTEGER NOT NULL,
                        endPercent INTEGER NOT NULL,
                        minPercent INTEGER NOT NULL,
                        maxPercent INTEGER NOT NULL,
                        avgPercent REAL NOT NULL,
                        avgChargeCurrentMa REAL,
                        maxChargeCurrentMa REAL,
                        avgDischargeCurrentMa REAL,
                        maxDischargeCurrentMa REAL,
                        avgVoltageMv REAL NOT NULL,
                        avgTempC REAL NOT NULL,
                        maxTempC REAL NOT NULL,
                        timeAbove40CMs INTEGER NOT NULL,
                        screenOnMs INTEGER NOT NULL,
                        screenOffMs INTEGER NOT NULL,
                        wiredChargeMs INTEGER NOT NULL,
                        wirelessChargeMs INTEGER NOT NULL,
                        estimatedDrainMah REAL NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS daily_summary (
                        dayStartMs INTEGER NOT NULL PRIMARY KEY,
                        sampleCount INTEGER NOT NULL,
                        coveredMs INTEGER NOT NULL,
                        startPercent INTEGER NOT NULL,
                        endPercent INTEGER NOT NULL,
                        minPercent INTEGER NOT NULL,
                        maxPercent INTEGER NOT NULL,
                        avgPercent REAL NOT NULL,
                        avgChargeCurrentMa REAL,
                        maxChargeCurrentMa REAL,
                        avgDischargeCurrentMa REAL,
                        maxDischargeCurrentMa REAL,
                        avgVoltageMv REAL NOT NULL,
                        avgTempC REAL NOT NULL,
                        maxTempC REAL NOT NULL,
                        timeAbove40CMs INTEGER NOT NULL,
                        screenOnMs INTEGER NOT NULL,
                        screenOffMs INTEGER NOT NULL,
                        wiredChargeMs INTEGER NOT NULL,
                        wirelessChargeMs INTEGER NOT NULL,
                        chargesAbove95Count INTEGER NOT NULL,
                        overchargedCount INTEGER NOT NULL,
                        below15Count INTEGER NOT NULL,
                        longestBetweenChargesMs INTEGER NOT NULL,
                        estimatedDrainMah REAL NOT NULL,
                        appUsageJson TEXT NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS forecast_history (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        predictedAtMs INTEGER NOT NULL,
                        targetTimeMs INTEGER NOT NULL,
                        predictedPercent INTEGER NOT NULL,
                        rangeLow INTEGER NOT NULL,
                        rangeHigh INTEGER NOT NULL,
                        actualPercent INTEGER
                    )
                    """.trimIndent()
                )
            }
        }

        fun closeAndReset() {
            synchronized(this) {
                runCatching { instance?.close() }
                instance = null
            }
        }

        fun getInstance(context: Context): BatteryDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    BatteryDatabase::class.java,
                    "battery_monitor.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
