package com.local.batterymonitor.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.local.batterymonitor.MainActivity
import com.local.batterymonitor.R
import com.local.batterymonitor.data.BatteryReadingRaw
import java.util.Locale

object NotificationHelper {
    const val CHANNEL_ID = "battery_monitor_persistent"
    const val NOTIFICATION_ID = 1001

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing != null) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.notification_channel_desc)
            setShowBadge(false)
            enableLights(false)
            enableVibration(false)
            setSound(null, null)
        }
        manager.createNotificationChannel(channel)
    }

    fun buildNotification(context: Context, reading: BatteryReadingRaw?): Notification {
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (reading != null) {
            "${reading.batteryPercent}% · ${reading.chargingState}"
        } else {
            "Battery Monitor Active"
        }

        val body = if (reading != null) {
            val currentText = reading.currentMa?.let {
                val sign = if (it > 0f) "+" else ""
                String.format(Locale.US, "%s%.0f mA", sign, it)
            } ?: "Current: Not available"
            val tempText = String.format(Locale.US, "%.1f°C", reading.temperatureC)
            val modeText = if (reading.isScreenOn) "1s" else "off"
            "$currentText · $tempText · ${reading.voltageMv} mV ($modeText)"
        } else {
            "Recording locally on device"
        }

        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_battery_monitor)
            .setContentTitle(title)
            .setContentText(body)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(pendingIntent)
            .build()
    }

    fun updateNotification(context: Context, reading: BatteryReadingRaw) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, buildNotification(context, reading))
    }
}
