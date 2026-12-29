package com.local.batterymonitor.battery

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager
import com.local.batterymonitor.data.BatteryReadingRaw
import com.local.batterymonitor.ui.PermissionsHelper

class BatteryReader(
    private val context: Context,
    private val calibrator: CurrentCalibrator
) {
    private val appContext = context.applicationContext
    private val batteryManager = appContext.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
    private val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val usageStatsManager = appContext.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager

    private var lastForegroundApp: String? = null
    private var lastForegroundCheckMs: Long = 0L

    fun readSnapshot(nowMs: Long = System.currentTimeMillis()): BatteryReadingRaw {
        val intent = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))

        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPercent = if (level >= 0 && scale > 0) {
            ((level * 100f) / scale.toFloat()).toInt().coerceIn(0, 100)
        } else {
            batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
        }

        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
            ?: BatteryManager.BATTERY_STATUS_UNKNOWN
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val isFull = status == BatteryManager.BATTERY_STATUS_FULL
        val chargingState = when (status) {
            BatteryManager.BATTERY_STATUS_CHARGING -> "Charging"
            BatteryManager.BATTERY_STATUS_DISCHARGING -> "Discharging"
            BatteryManager.BATTERY_STATUS_FULL -> "Full"
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "Not Charging"
            else -> "Unknown"
        }

        val plugged = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val chargerType = if (isCharging) {
            when (plugged) {
                BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
                BatteryManager.BATTERY_PLUGGED_AC,
                BatteryManager.BATTERY_PLUGGED_USB,
                BatteryManager.BATTERY_PLUGGED_DOCK -> "Wired"
                else -> null
            }
        } else {
            null
        }

        val voltageMv = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val temperatureC = tempTenths / 10f

        val rawCurrent = try {
            batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        } catch (_: Throwable) {
            Int.MIN_VALUE
        }
        val currentMa = calibrator.normalize(rawCurrent, isCharging = isCharging, isFull = isFull)

        val isScreenOn = powerManager.isInteractive
        val foregroundApp = if (isScreenOn) {
            getForegroundAppThrottled(nowMs)
        } else {
            null
        }

        return BatteryReadingRaw(
            timestampMs = nowMs,
            batteryPercent = batteryPercent,
            currentMa = currentMa,
            voltageMv = voltageMv,
            temperatureC = temperatureC,
            isCharging = isCharging,
            chargingState = chargingState,
            isScreenOn = isScreenOn,
            foregroundApp = foregroundApp,
            chargerType = chargerType
        )
    }

    /**
     * Queries UsageEvents lightly to keep battery overhead minimal.
     */
    private fun getForegroundAppThrottled(nowMs: Long): String? {
        if (!PermissionsHelper.hasUsageAccess(appContext)) {
            lastForegroundApp = null
            return null
        }

        // Query at most once every 2 seconds to cut CPU/IPC overhead in half during 1s sampling.
        if (nowMs - lastForegroundCheckMs < 2_000L) {
            return lastForegroundApp
        }

        val queryStart = if (lastForegroundCheckMs == 0L) nowMs - 60 * 60 * 1000L else lastForegroundCheckMs - 1_000L
        lastForegroundCheckMs = nowMs

        return try {
            val events = usageStatsManager.queryEvents(queryStart, nowMs)
            val event = UsageEvents.Event()
            var latestPkg: String? = lastForegroundApp
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                    latestPkg = event.packageName
                }
            }
            lastForegroundApp = latestPkg
            latestPkg
        } catch (_: Throwable) {
            lastForegroundApp
        }
    }
}
