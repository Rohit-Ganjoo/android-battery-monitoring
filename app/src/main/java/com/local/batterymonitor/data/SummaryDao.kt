package com.local.batterymonitor.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface SummaryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHourlyBatch(rows: List<HourlySummaryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDailyBatch(rows: List<DailySummaryEntity>)

    @Query("SELECT * FROM hourly_summary WHERE hourStartMs >= :fromMs AND hourStartMs <= :toMs ORDER BY hourStartMs ASC")
    suspend fun getHourlyInRange(fromMs: Long, toMs: Long): List<HourlySummaryEntity>

    @Query("SELECT * FROM daily_summary WHERE dayStartMs >= :fromMs AND dayStartMs <= :toMs ORDER BY dayStartMs ASC")
    suspend fun getDailyInRange(fromMs: Long, toMs: Long): List<DailySummaryEntity>
}
