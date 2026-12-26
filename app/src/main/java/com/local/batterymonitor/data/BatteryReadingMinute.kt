package com.local.batterymonitor.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "battery_readings_minute")
data class BatteryReadingMinute(
    @PrimaryKey val minuteTimestampMs: Long,
    val avgPercent: Float,
    val avgCurrentMa: Float?,
    val avgVoltageMv: Float,
    val avgTemperatureC: Float,
    val isCharging: Boolean,
    val dominantChargingState: String,
    val screenOnRatio: Float,
    val topForegroundApp: String?,
    val sampleCount: Int
)
