package com.local.batterymonitor.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.os.BatteryManager
import android.os.PowerManager
import android.view.View
import android.widget.RemoteViews
import com.local.batterymonitor.MainActivity
import com.local.batterymonitor.R
import com.local.batterymonitor.data.AppPreferences

class BatteryWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        updateAll(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_REFRESH,
            Intent.ACTION_POWER_CONNECTED,
            Intent.ACTION_POWER_DISCONNECTED,
            PowerManager.ACTION_POWER_SAVE_MODE_CHANGED -> updateAll(context)
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.local.batterymonitor.widget.REFRESH"

        private val FRAME_IDS = intArrayOf(
            R.id.wave_frame_0,
            R.id.wave_frame_1,
            R.id.wave_frame_2,
            R.id.wave_frame_3,
            R.id.wave_frame_4,
            R.id.wave_frame_5
        )

        fun updateAll(
            context: Context,
            etaOverride: String? = null
        ) {
            val appCtx = context.applicationContext
            val manager = AppWidgetManager.getInstance(appCtx)
            val ids = manager.getAppWidgetIds(ComponentName(appCtx, BatteryWidgetProvider::class.java))
            if (ids.isEmpty()) return

            val prefs = AppPreferences(appCtx)
            val pm = appCtx.getSystemService(Context.POWER_SERVICE) as PowerManager
            val bm = appCtx.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
            val bIntent = appCtx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))

            val level = bIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = bIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            val percent = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else 0

            val status = bIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
                ?: BatteryManager.BATTERY_STATUS_UNKNOWN
            val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
            val plugged = bIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
            val isWireless = isCharging && plugged == BatteryManager.BATTERY_PLUGGED_WIRELESS

            val waveColor = when {
                isWireless -> Color.parseColor("#34D399") // Green
                isCharging -> Color.parseColor("#4F9CF9") // Blue
                else -> Color.parseColor("#F58231")       // Orange
            }
            val stateLabel = when {
                status == BatteryManager.BATTERY_STATUS_FULL -> "Full"
                isWireless -> "Wireless"
                isCharging -> "Wired"
                else -> "Discharging"
            }

            val etaText = etaOverride ?: if (isCharging && percent < 100) {
                val remMs = runCatching { bm.computeChargeTimeRemaining() }.getOrDefault(-1L)
                if (remMs > 0L) formatShortEta(remMs) + " to full" else "Charging…"
            } else if (percent >= 100 && isCharging) {
                "Fully charged"
            } else {
                "Tap to open"
            }

            // Pause animation when screen is off, power saver is active, or user disabled it.
            val animate = prefs.widgetAnimationEnabled && pm.isInteractive && !pm.isPowerSaveMode

            val views = RemoteViews(appCtx.packageName, R.layout.widget_battery)
            views.setTextViewText(R.id.widget_percent, "$percent%")
            views.setTextViewText(R.id.widget_state, stateLabel)
            views.setTextColor(R.id.widget_state, waveColor)
            views.setTextViewText(R.id.widget_eta, etaText)

            val launchIntent = Intent(appCtx, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                appCtx,
                0,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)

            if (animate) {
                views.setViewVisibility(R.id.widget_wave_flipper, View.VISIBLE)
                views.setViewVisibility(R.id.widget_wave_static, View.GONE)
                for (i in 0 until WidgetWaveRenderer.FRAME_COUNT) {
                    val bmp = WidgetWaveRenderer.renderFrame(percent, waveColor, i)
                    views.setImageViewBitmap(FRAME_IDS[i], bmp)
                }
            } else {
                views.setViewVisibility(R.id.widget_wave_flipper, View.GONE)
                views.setViewVisibility(R.id.widget_wave_static, View.VISIBLE)
                views.setImageViewBitmap(
                    R.id.widget_wave_static,
                    WidgetWaveRenderer.renderFrame(percent, waveColor, 0)
                )
            }

            manager.updateAppWidget(ids, views)
        }

        private fun formatShortEta(ms: Long): String {
            val mins = (ms / 60_000L).coerceAtLeast(1L)
            val h = mins / 60L
            return if (h > 0L) "${h}h ${mins % 60L}m" else "${mins}m"
        }
    }
}
