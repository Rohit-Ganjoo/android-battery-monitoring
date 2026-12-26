package com.local.batterymonitor.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface BatteryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRawBatch(readings: List<BatteryReadingRaw>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMinuteBatch(readings: List<BatteryReadingMinute>)

    @Query("SELECT * FROM battery_readings_raw ORDER BY timestampMs DESC LIMIT 1")
    fun observeLatestRaw(): Flow<BatteryReadingRaw?>

    @Query("SELECT COUNT(*) FROM battery_readings_raw")
    fun observeRawCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM battery_readings_minute")
    fun observeMinuteCount(): Flow<Int>

    @Query("SELECT MIN(timestampMs) FROM battery_readings_raw")
    suspend fun getOldestRawTimestamp(): Long?

    @Query("SELECT MIN(minuteTimestampMs) FROM battery_readings_minute")
    suspend fun getOldestMinuteTimestamp(): Long?

    @Query("SELECT * FROM battery_readings_raw WHERE timestampMs >= :fromMs AND timestampMs <= :toMs ORDER BY timestampMs ASC")
    suspend fun getRawInRange(fromMs: Long, toMs: Long): List<BatteryReadingRaw>

    @Query("SELECT * FROM battery_readings_minute WHERE minuteTimestampMs >= :fromMs AND minuteTimestampMs <= :toMs ORDER BY minuteTimestampMs ASC")
    suspend fun getMinuteInRange(fromMs: Long, toMs: Long): List<BatteryReadingMinute>

    @Query("SELECT * FROM battery_readings_raw WHERE timestampMs < :cutoffMs ORDER BY timestampMs ASC LIMIT :limit")
    suspend fun getRawOlderThan(cutoffMs: Long, limit: Int): List<BatteryReadingRaw>

    @Query("DELETE FROM battery_readings_raw WHERE timestampMs <= :maxTimestampMs")
    suspend fun deleteRawUpTo(maxTimestampMs: Long): Int
}
