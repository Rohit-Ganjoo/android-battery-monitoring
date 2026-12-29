package com.local.batterymonitor.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query

@Entity(tableName = "forecast_history")
data class ForecastHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val predictedAtMs: Long,
    val targetTimeMs: Long,
    val predictedPercent: Int,
    val rangeLow: Int,
    val rangeHigh: Int,
    val actualPercent: Int? = null
)

@Dao
interface ForecastHistoryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: ForecastHistoryEntity): Long

    @Query("SELECT * FROM forecast_history WHERE actualPercent IS NULL AND targetTimeMs <= :nowMs ORDER BY targetTimeMs ASC LIMIT 50")
    suspend fun getPendingToResolve(nowMs: Long): List<ForecastHistoryEntity>

    @Query("UPDATE forecast_history SET actualPercent = :actualPct WHERE id = :id")
    suspend fun resolvePrediction(id: Long, actualPct: Int)

    @Query("SELECT * FROM forecast_history WHERE actualPercent IS NOT NULL ORDER BY targetTimeMs DESC LIMIT 30")
    suspend fun getResolvedRecent(): List<ForecastHistoryEntity>

    @Query("SELECT * FROM forecast_history WHERE targetTimeMs > :afterMs ORDER BY predictedAtMs DESC LIMIT 1")
    suspend fun getLatestActivePrediction(afterMs: Long): ForecastHistoryEntity?
}
