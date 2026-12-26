package com.local.batterymonitor.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "battery_readings_raw")
data class BatteryReadingRaw(
    @PrimaryKey val timestampMs: Long,
    val batteryPercent: Int,
    /** Normalized current in mA (+ charging, - discharging), or null if unsupported/unavailable. */
    val currentMa: Float?,
    val voltageMv: Int,
    val temperatureC: Float,
    val isCharging: Boolean,
    val chargingState: String,
    val isScreenOn: Boolean,
    val foregroundApp: String?,
    /** "Wired", "Wireless", or null when discharging or unknown (legacy rows). */
    val chargerType: String? = null
)
