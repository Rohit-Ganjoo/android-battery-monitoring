package com.local.batterymonitor.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.local.batterymonitor.data.AppPreferences

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            val prefs = AppPreferences(context)
            if (prefs.isMonitoringEnabled) {
                BatteryMonitorService.start(context)
            }
        }
    }
}
