package com.local.batterymonitor.battery

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.local.batterymonitor.MainActivity
import com.local.batterymonitor.R
import com.local.batterymonitor.data.AppPreferences
import com.local.batterymonitor.data.BatteryReadingRaw
import java.util.Locale

/**
 * Evaluates local-only battery alert rules inside the existing monitoring service loop.
 * Uses hysteresis and cooldowns so alerts fire cleanly once per event with zero extra wakeups.
 */
class BatteryAlertManager(
    private val context: Context,
    private val prefs: AppPreferences
) {
    private var chargeAlertFired = false
    private var lowBatteryAlertFired = false
    private var highTempAlertFired = false
    private var lastTempAlertMs = 0L

    init {
        ensureAlertChannel(context)
    }

    fun evaluate(reading: BatteryReadingRaw) {
        val isCharging = reading.chargingState.equals("Charging", ignoreCase = true) ||
            reading.chargingState.equals("Full", ignoreCase = true)
        val pct = reading.batteryPercent
        val tempC = reading.temperatureC
        val now = reading.timestampMs

        // 1. Charge target reminder
        val targetPct = prefs.alertChargeTargetPercent
        if (prefs.alertChargeTargetEnabled) {
            if (isCharging && pct >= targetPct) {
                if (!chargeAlertFired) {
                    chargeAlertFired = true
                    postAlert(
                        id = NOTIF_ID_CHARGE_TARGET,
                        title = "Charge target reached ($pct%)",
                        body = "Unplug to help preserve long-term battery health (target: $targetPct%)."
                    )
                }
            } else if (!isCharging || pct <= targetPct - 3) {
                chargeAlertFired = false
            }
        } else {
            chargeAlertFired = false
        }

        // 2. High temperature warning
        val maxTempC = prefs.alertHighTempC
        if (prefs.alertHighTempEnabled) {
            if (tempC >= maxTempC) {
                val cooldownPassed = now - lastTempAlertMs >= TEMP_COOLDOWN_MS
                if (!highTempAlertFired && cooldownPassed) {
                    highTempAlertFired = true
                    lastTempAlertMs = now
                    val formatted = String.format(Locale.US, "%.1f°C", tempC)
                    val threshold = String.format(Locale.US, "%.0f°C", maxTempC)
                    postAlert(
                        id = NOTIF_ID_HIGH_TEMP,
                        title = "High battery temperature ($formatted)",
                        body = "Above your $threshold alert limit. Pause heavy use or charging to cool down."
                    )
                }
            } else if (tempC <= maxTempC - 2.0f) {
                highTempAlertFired = false
            }
        } else {
            highTempAlertFired = false
        }

        // 3. Low battery warning
        val lowPct = prefs.alertLowBatteryPercent
        if (prefs.alertLowBatteryEnabled) {
            if (!isCharging && pct <= lowPct) {
                if (!lowBatteryAlertFired) {
                    lowBatteryAlertFired = true
                    postAlert(
                        id = NOTIF_ID_LOW_BATTERY,
                        title = "Low battery ($pct%)",
                        body = "Reached your $lowPct% alert threshold. Consider charging soon."
                    )
                }
            } else if (isCharging || pct >= lowPct + 3) {
                lowBatteryAlertFired = false
            }
        } else {
            lowBatteryAlertFired = false
        }
    }

    private fun postAlert(id: Int, title: String, body: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        ensureAlertChannel(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            id,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_battery_monitor)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(id, notification)
    }

    companion object {
        const val ALERT_CHANNEL_ID = "battery_local_alerts"
        private const val NOTIF_ID_CHARGE_TARGET = 2001
        private const val NOTIF_ID_HIGH_TEMP = 2002
        private const val NOTIF_ID_LOW_BATTERY = 2003
        private const val TEMP_COOLDOWN_MS = 15L * 60L * 1_000L

        fun ensureAlertChannel(context: Context) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (manager.getNotificationChannel(ALERT_CHANNEL_ID) != null) return
            val channel = NotificationChannel(
                ALERT_CHANNEL_ID,
                "Battery Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Local alerts for charge target, high temperature, and low battery."
                enableVibration(true)
            }
            manager.createNotificationChannel(channel)
        }
    }
}
