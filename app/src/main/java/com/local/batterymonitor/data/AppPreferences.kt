package com.local.batterymonitor.data

import android.content.Context

class AppPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var isMonitoringEnabled: Boolean
        get() = prefs.getBoolean(KEY_MONITORING_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_MONITORING_ENABLED, value).apply()

    /** Screen-on sampling interval in seconds (allowed: 1, 10, 30, 60). Default: 1s. */
    var screenOnIntervalSec: Int
        get() = prefs.getInt(KEY_SCREEN_ON_INTERVAL_SEC, 1).let { if (it in ALLOWED_INTERVALS) it else 1 }
        set(value) = prefs.edit().putInt(KEY_SCREEN_ON_INTERVAL_SEC, value.takeIf { it in ALLOWED_INTERVALS } ?: 1).apply()

    /** Screen-off sampling interval in seconds (allowed: 1, 10, 30, 60). Default: 60s. */
    var screenOffIntervalSec: Int
        get() = prefs.getInt(KEY_SCREEN_OFF_INTERVAL_SEC, 60).let { if (it in ALLOWED_INTERVALS) it else 60 }
        set(value) = prefs.edit().putInt(KEY_SCREEN_OFF_INTERVAL_SEC, value.takeIf { it in ALLOWED_INTERVALS } ?: 60).apply()

    /** Detected divisor to convert raw BATTERY_PROPERTY_CURRENT_NOW to mA (1 or 1000). 0 = undetermined. */
    var currentDivisor: Int
        get() = prefs.getInt(KEY_CURRENT_DIVISOR, 0)
        set(value) = prefs.edit().putInt(KEY_CURRENT_DIVISOR, value).apply()

    /** Sign multiplier so that +mA = charging, -mA = discharging (1 or -1). */
    var currentSignMultiplier: Int
        get() = prefs.getInt(KEY_CURRENT_SIGN_MULT, 1)
        set(value) = prefs.edit().putInt(KEY_CURRENT_SIGN_MULT, if (value < 0) -1 else 1).apply()

    var currentSignConfidence: Int
        get() = prefs.getInt(KEY_CURRENT_SIGN_CONF, 0)
        set(value) = prefs.edit().putInt(KEY_CURRENT_SIGN_CONF, value).apply()

    var currentUnitConfidence: Int
        get() = prefs.getInt(KEY_CURRENT_UNIT_CONF, 0)
        set(value) = prefs.edit().putInt(KEY_CURRENT_UNIT_CONF, value).apply()

    var lastRetentionRunMs: Long
        get() = prefs.getLong(KEY_LAST_RETENTION_MS, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_RETENTION_MS, value).apply()

    // Theme & per-theme graph color overrides
    var selectedThemeName: String
        get() = "NOTHING"
        set(value) = prefs.edit().putString(KEY_SELECTED_THEME, "NOTHING").apply()

    var matchAppIconToTheme: Boolean
        get() = prefs.getBoolean(KEY_MATCH_APP_ICON, false)
        set(value) = prefs.edit().putBoolean(KEY_MATCH_APP_ICON, value).apply()

    var widgetAnimationEnabled: Boolean
        get() = prefs.getBoolean(KEY_WIDGET_ANIMATION, true)
        set(value) = prefs.edit().putBoolean(KEY_WIDGET_ANIMATION, value).apply()

    var sleepStartHour: Int
        get() = prefs.getInt(KEY_SLEEP_START_HOUR, 23).coerceIn(0, 23)
        set(value) = prefs.edit().putInt(KEY_SLEEP_START_HOUR, value.coerceIn(0, 23)).apply()

    var sleepEndHour: Int
        get() = prefs.getInt(KEY_SLEEP_END_HOUR, 7).coerceIn(0, 23)
        set(value) = prefs.edit().putInt(KEY_SLEEP_END_HOUR, value.coerceIn(0, 23)).apply()

    var morningNotificationEnabled: Boolean
        get() = prefs.getBoolean(KEY_MORNING_NOTIF_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_MORNING_NOTIF_ENABLED, value).apply()

    var lastMorningNotifDayKey: Int
        get() = prefs.getInt(KEY_LAST_MORNING_NOTIF_DAY, -1)
        set(value) = prefs.edit().putInt(KEY_LAST_MORNING_NOTIF_DAY, value).apply()

    /** Preferred refresh rate in Hz (0 = Auto / Max supported, or 30, 60, 120, 144). */
    var refreshRateHz: Int
        get() = prefs.getInt(KEY_REFRESH_RATE_HZ, 0).let { if (it in ALLOWED_REFRESH_RATES) it else 0 }
        set(value) = prefs.edit().putInt(KEY_REFRESH_RATE_HZ, value.takeIf { it in ALLOWED_REFRESH_RATES } ?: 0).apply()

    fun getCustomGraphColor(themeName: String, colorKey: String): Int? {
        val k = "graph_color_${themeName}_$colorKey"
        return if (prefs.contains(k)) prefs.getInt(k, 0) else null
    }

    fun setCustomGraphColor(themeName: String, colorKey: String, argb: Int) {
        prefs.edit().putInt("graph_color_${themeName}_$colorKey", argb).apply()
    }

    fun resetCustomGraphColors(themeName: String) {
        val prefix = "graph_color_${themeName}_"
        val editor = prefs.edit()
        prefs.all.keys.filter { it.startsWith(prefix) }.forEach { editor.remove(it) }
        editor.apply()
    }

    // Active / last charging session tracking
    var isCurrentlyChargingSession: Boolean
        get() = prefs.getBoolean(KEY_CHARGING_ACTIVE, false)
        set(value) = prefs.edit().putBoolean(KEY_CHARGING_ACTIVE, value).apply()

    var currentChargeStartMs: Long
        get() = prefs.getLong(KEY_CURR_CHARGE_START_MS, 0L)
        set(value) = prefs.edit().putLong(KEY_CURR_CHARGE_START_MS, value).apply()

    var currentChargeStartPercent: Int
        get() = prefs.getInt(KEY_CURR_CHARGE_START_PCT, -1)
        set(value) = prefs.edit().putInt(KEY_CURR_CHARGE_START_PCT, value).apply()

    var currentChargeStartMah: Float
        get() = prefs.getFloat(KEY_CURR_CHARGE_START_MAH, 0f)
        set(value) = prefs.edit().putFloat(KEY_CURR_CHARGE_START_MAH, value).apply()

    var currentChargePowerSumW: Double
        get() = java.lang.Double.longBitsToDouble(prefs.getLong(KEY_CURR_CHARGE_PWR_SUM, 0L))
        set(value) = prefs.edit().putLong(KEY_CURR_CHARGE_PWR_SUM, java.lang.Double.doubleToRawLongBits(value)).apply()

    var currentChargePowerCount: Int
        get() = prefs.getInt(KEY_CURR_CHARGE_PWR_CNT, 0)
        set(value) = prefs.edit().putInt(KEY_CURR_CHARGE_PWR_CNT, value).apply()

    var currentChargePeakPowerW: Float
        get() = prefs.getFloat(KEY_CURR_CHARGE_PEAK_W, 0f)
        set(value) = prefs.edit().putFloat(KEY_CURR_CHARGE_PEAK_W, value).apply()

    var currentChargeMaxTempC: Float
        get() = prefs.getFloat(KEY_CURR_CHARGE_MAX_TEMP, 0f)
        set(value) = prefs.edit().putFloat(KEY_CURR_CHARGE_MAX_TEMP, value).apply()

    var currentChargeMaxPercent: Int
        get() = prefs.getInt(KEY_CURR_CHARGE_MAX_PCT, -1)
        set(value) = prefs.edit().putInt(KEY_CURR_CHARGE_MAX_PCT, value).apply()

    // App-tracked charging counts (independent of hardware EXTRA_CYCLE_COUNT)
    var totalChargeCycles: Int
        get() = prefs.getInt(KEY_TOTAL_CHARGE_CYCLES, 0).coerceAtLeast(0)
        set(value) = prefs.edit().putInt(KEY_TOTAL_CHARGE_CYCLES, value.coerceAtLeast(0)).apply()

    var fullChargeCount: Int
        get() = prefs.getInt(KEY_FULL_CHARGE_COUNT, 0).coerceAtLeast(0)
        set(value) = prefs.edit().putInt(KEY_FULL_CHARGE_COUNT, value.coerceAtLeast(0)).apply()

    // Optional outdoor weather cache (Open-Meteo, user opt-in only; no GPS coordinates stored)
    var weatherEnabled: Boolean
        get() = prefs.getBoolean(KEY_WEATHER_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_WEATHER_ENABLED, value).apply()

    var weatherTempC: Float?
        get() = if (prefs.contains(KEY_WEATHER_TEMP_C)) prefs.getFloat(KEY_WEATHER_TEMP_C, 0f) else null
        set(value) {
            if (value == null) prefs.edit().remove(KEY_WEATHER_TEMP_C).apply()
            else prefs.edit().putFloat(KEY_WEATHER_TEMP_C, value).apply()
        }

    var weatherCode: Int
        get() = prefs.getInt(KEY_WEATHER_CODE, -1)
        set(value) = prefs.edit().putInt(KEY_WEATHER_CODE, value).apply()

    var weatherUpdatedMs: Long
        get() = prefs.getLong(KEY_WEATHER_UPDATED_MS, 0L)
        set(value) = prefs.edit().putLong(KEY_WEATHER_UPDATED_MS, value).apply()

    fun clearSavedWeather() {
        prefs.edit()
            .remove(KEY_WEATHER_TEMP_C)
            .remove(KEY_WEATHER_CODE)
            .remove(KEY_WEATHER_UPDATED_MS)
            .apply()
    }

    var cycleCountsSeeded: Boolean
        get() = prefs.getBoolean(KEY_CYCLE_COUNTS_SEEDED, false)
        set(value) = prefs.edit().putBoolean(KEY_CYCLE_COUNTS_SEEDED, value).apply()

    var lastChargeStartMs: Long
        get() = prefs.getLong(KEY_LAST_CHARGE_START_MS, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_CHARGE_START_MS, value).apply()

    var lastChargeEndMs: Long
        get() = prefs.getLong(KEY_LAST_CHARGE_END_MS, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_CHARGE_END_MS, value).apply()

    var lastChargeStartPercent: Int
        get() = prefs.getInt(KEY_LAST_CHARGE_START_PCT, -1)
        set(value) = prefs.edit().putInt(KEY_LAST_CHARGE_START_PCT, value).apply()

    var lastChargeEndPercent: Int
        get() = prefs.getInt(KEY_LAST_CHARGE_END_PCT, -1)
        set(value) = prefs.edit().putInt(KEY_LAST_CHARGE_END_PCT, value).apply()

    var lastChargeAvgPowerW: Float
        get() = prefs.getFloat(KEY_LAST_CHARGE_AVG_W, 0f)
        set(value) = prefs.edit().putFloat(KEY_LAST_CHARGE_AVG_W, value).apply()

    var lastChargePeakPowerW: Float
        get() = prefs.getFloat(KEY_LAST_CHARGE_PEAK_W, 0f)
        set(value) = prefs.edit().putFloat(KEY_LAST_CHARGE_PEAK_W, value).apply()

    var lastChargeMahAdded: Float
        get() = prefs.getFloat(KEY_LAST_CHARGE_MAH_ADDED, 0f)
        set(value) = prefs.edit().putFloat(KEY_LAST_CHARGE_MAH_ADDED, value).apply()

    var lastChargeMaxTempC: Float
        get() = prefs.getFloat(KEY_LAST_CHARGE_MAX_TEMP, 0f)
        set(value) = prefs.edit().putFloat(KEY_LAST_CHARGE_MAX_TEMP, value).apply()

    // Full-charge capacity estimate captured ONLY from charging sessions gaining >= 40%
    var measuredFullCapacityMah: Float
        get() = prefs.getFloat(KEY_MEASURED_FCC_MAH, 0f)
        set(value) = prefs.edit().putFloat(KEY_MEASURED_FCC_MAH, value).apply()

    var measuredFullCapacityGainPercent: Int
        get() = prefs.getInt(KEY_MEASURED_FCC_GAIN_PCT, 0)
        set(value) = prefs.edit().putInt(KEY_MEASURED_FCC_GAIN_PCT, value).apply()

    var measuredFullCapacityAtMs: Long
        get() = prefs.getLong(KEY_MEASURED_FCC_MS, 0L)
        set(value) = prefs.edit().putLong(KEY_MEASURED_FCC_MS, value).apply()

    // Local battery alerts
    var alertChargeTargetEnabled: Boolean
        get() = prefs.getBoolean(KEY_ALERT_CHARGE_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_ALERT_CHARGE_ENABLED, value).apply()

    var alertChargeTargetPercent: Int
        get() = prefs.getInt(KEY_ALERT_CHARGE_PCT, 80).coerceIn(50, 100)
        set(value) = prefs.edit().putInt(KEY_ALERT_CHARGE_PCT, value.coerceIn(50, 100)).apply()

    var alertHighTempEnabled: Boolean
        get() = prefs.getBoolean(KEY_ALERT_TEMP_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_ALERT_TEMP_ENABLED, value).apply()

    var alertHighTempC: Float
        get() = prefs.getFloat(KEY_ALERT_TEMP_C, 40f).coerceIn(30f, 55f)
        set(value) = prefs.edit().putFloat(KEY_ALERT_TEMP_C, value.coerceIn(30f, 55f)).apply()

    var alertLowBatteryEnabled: Boolean
        get() = prefs.getBoolean(KEY_ALERT_LOW_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_ALERT_LOW_ENABLED, value).apply()

    var alertLowBatteryPercent: Int
        get() = prefs.getInt(KEY_ALERT_LOW_PCT, 20).coerceIn(5, 50)
        set(value) = prefs.edit().putInt(KEY_ALERT_LOW_PCT, value.coerceIn(5, 50)).apply()

    companion object {
        val ALLOWED_INTERVALS = listOf(1, 10, 30, 60)
        val ALLOWED_REFRESH_RATES = listOf(0, 30, 60, 120, 144)
        val ALLOWED_CHARGE_TARGETS = listOf(75, 80, 85, 90, 95)
        val ALLOWED_HIGH_TEMPS = listOf(38f, 40f, 42f, 45f)
        val ALLOWED_LOW_BATTERY = listOf(10, 15, 20, 25)

        private const val PREFS_NAME = "battery_monitor_prefs"
        private const val KEY_MONITORING_ENABLED = "monitoring_enabled"
        private const val KEY_SCREEN_ON_INTERVAL_SEC = "screen_on_interval_sec"
        private const val KEY_SCREEN_OFF_INTERVAL_SEC = "screen_off_interval_sec"
        private const val KEY_CURRENT_DIVISOR = "current_divisor"
        private const val KEY_CURRENT_SIGN_MULT = "current_sign_mult"
        private const val KEY_CURRENT_SIGN_CONF = "current_sign_conf"
        private const val KEY_CURRENT_UNIT_CONF = "current_unit_conf"
        private const val KEY_LAST_RETENTION_MS = "last_retention_ms"
        private const val KEY_SELECTED_THEME = "selected_theme"
        private const val KEY_MATCH_APP_ICON = "match_app_icon_to_theme"
        private const val KEY_WIDGET_ANIMATION = "widget_animation_enabled"
        private const val KEY_SLEEP_START_HOUR = "sleep_start_hour"
        private const val KEY_SLEEP_END_HOUR = "sleep_end_hour"
        private const val KEY_MORNING_NOTIF_ENABLED = "morning_notif_enabled"
        private const val KEY_LAST_MORNING_NOTIF_DAY = "last_morning_notif_day"
        private const val KEY_REFRESH_RATE_HZ = "refresh_rate_hz"
        private const val KEY_ALERT_CHARGE_ENABLED = "alert_charge_enabled"
        private const val KEY_ALERT_CHARGE_PCT = "alert_charge_pct"
        private const val KEY_ALERT_TEMP_ENABLED = "alert_temp_enabled"
        private const val KEY_ALERT_TEMP_C = "alert_temp_c"
        private const val KEY_ALERT_LOW_ENABLED = "alert_low_enabled"
        private const val KEY_ALERT_LOW_PCT = "alert_low_pct"

        private const val KEY_CHARGING_ACTIVE = "charging_active"
        private const val KEY_CURR_CHARGE_START_MS = "curr_charge_start_ms"
        private const val KEY_CURR_CHARGE_START_PCT = "curr_charge_start_pct"
        private const val KEY_CURR_CHARGE_START_MAH = "curr_charge_start_mah"
        private const val KEY_CURR_CHARGE_PWR_SUM = "curr_charge_pwr_sum"
        private const val KEY_CURR_CHARGE_PWR_CNT = "curr_charge_pwr_cnt"
        private const val KEY_CURR_CHARGE_PEAK_W = "curr_charge_peak_w"
        private const val KEY_CURR_CHARGE_MAX_TEMP = "curr_charge_max_temp"
        private const val KEY_CURR_CHARGE_MAX_PCT = "curr_charge_max_pct"
        private const val KEY_TOTAL_CHARGE_CYCLES = "total_charge_cycles"
        private const val KEY_FULL_CHARGE_COUNT = "full_charge_count"
        private const val KEY_CYCLE_COUNTS_SEEDED = "cycle_counts_seeded"
        private const val KEY_WEATHER_ENABLED = "weather_enabled"
        private const val KEY_WEATHER_TEMP_C = "weather_temp_c"
        private const val KEY_WEATHER_CODE = "weather_code"
        private const val KEY_WEATHER_UPDATED_MS = "weather_updated_ms"

        private const val KEY_LAST_CHARGE_START_MS = "last_charge_start_ms"
        private const val KEY_LAST_CHARGE_END_MS = "last_charge_end_ms"
        private const val KEY_LAST_CHARGE_START_PCT = "last_charge_start_pct"
        private const val KEY_LAST_CHARGE_END_PCT = "last_charge_end_pct"
        private const val KEY_LAST_CHARGE_AVG_W = "last_charge_avg_w"
        private const val KEY_LAST_CHARGE_PEAK_W = "last_charge_peak_w"
        private const val KEY_LAST_CHARGE_MAH_ADDED = "last_charge_mah_added"
        private const val KEY_LAST_CHARGE_MAX_TEMP = "last_charge_max_temp"

        private const val KEY_MEASURED_FCC_MAH = "measured_fcc_mah"
        private const val KEY_MEASURED_FCC_GAIN_PCT = "measured_fcc_gain_pct"
        private const val KEY_MEASURED_FCC_MS = "measured_fcc_ms"
    }
}
