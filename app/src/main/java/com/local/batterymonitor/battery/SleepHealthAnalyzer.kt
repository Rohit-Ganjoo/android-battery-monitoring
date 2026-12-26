package com.local.batterymonitor.battery

import android.content.Context
import android.os.Build
import com.local.batterymonitor.data.AppPreferences
import com.local.batterymonitor.data.BatteryDatabase
import java.util.Calendar

data class SleepGap(
    val startMs: Long,
    val endMs: Long,
    val durationMs: Long,
    val likelyReason: String
)

data class SleepChargePeriod(
    val startMs: Long,
    val endMs: Long,
    val startPercent: Int,
    val endPercent: Int,
    val chargerType: String
)

data class LastNightReport(
    val windowStartMs: Long,
    val windowEndMs: Long,
    val hasData: Boolean,
    val startPercent: Int?,
    val endPercent: Int?,
    val drainPerHour: Float?,
    val maxTempC: Float?,
    val recordedPercent: Float,
    val chargingPeriods: List<SleepChargePeriod>,
    val gaps: List<SleepGap>
)

object SleepHealthAnalyzer {
    fun lastNightBounds(sleepStartHour: Int, sleepEndHour: Int, nowMs: Long = System.currentTimeMillis()): Pair<Long, Long> {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val endCal = (cal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, sleepEndHour)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        // If current time is still before today's sleep end hour, show the previous night
        if (endCal.timeInMillis > nowMs) {
            endCal.add(Calendar.DAY_OF_YEAR, -1)
        }
        val startCal = (endCal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, sleepStartHour)
            if (sleepStartHour >= sleepEndHour) {
                add(Calendar.DAY_OF_YEAR, -1)
            }
        }
        return startCal.timeInMillis to endCal.timeInMillis
    }

    suspend fun analyzeLastNight(context: Context): LastNightReport {
        val prefs = AppPreferences(context)
        val dao = BatteryDatabase.getInstance(context).batteryDao()
        val (winStart, winEnd) = lastNightBounds(prefs.sleepStartHour, prefs.sleepEndHour)
        val rows = dao.getRawInRange(winStart, winEnd)

        if (rows.size < 2) {
            return LastNightReport(
                windowStartMs = winStart,
                windowEndMs = winEnd,
                hasData = false,
                startPercent = null,
                endPercent = null,
                drainPerHour = null,
                maxTempC = null,
                recordedPercent = 0f,
                chargingPeriods = emptyList(),
                gaps = emptyList()
            )
        }

        val onNormalMaxMs = (prefs.screenOnIntervalSec.coerceIn(1, 60) * 1000L * 3.5f).toLong().coerceAtLeast(15_000L)
        val offNormalMaxMs = (prefs.screenOffIntervalSec.coerceIn(1, 60) * 1000L * 3.5f).toLong().coerceAtLeast(180_000L)

        var recordedMs = 0L
        var dischargingMs = 0L
        var dischargingDrop = 0f
        val gaps = mutableListOf<SleepGap>()
        val chargingPeriods = mutableListOf<SleepChargePeriod>()

        var chgStartMs: Long? = null
        var chgStartPct = 0
        var chgType = "Unknown"
        var chgEndMs = 0L
        var chgEndPct = 0

        for (i in 1 until rows.size) {
            val prev = rows[i - 1]
            val curr = rows[i]
            val dt = curr.timestampMs - prev.timestampMs
            if (dt <= 0L) continue

            val normalMax = if (prev.isScreenOn) onNormalMaxMs else offNormalMaxMs
            if (dt > normalMax) {
                // Only assign a likely reason when there is real evidence; otherwise "Unknown"
                val reason = if (!prev.isScreenOn && !curr.isScreenOn && dt <= 30L * 60_000L) {
                    "Deep Sleep / Doze"
                } else {
                    "Unknown"
                }
                gaps.add(SleepGap(prev.timestampMs, curr.timestampMs, dt, reason))
            } else {
                recordedMs += dt
            }

            if (curr.isCharging) {
                if (chgStartMs == null) {
                    chgStartMs = curr.timestampMs
                    chgStartPct = curr.batteryPercent
                    chgType = curr.chargerType ?: "Unknown"
                } else if (curr.chargerType != null) {
                    chgType = curr.chargerType
                }
                chgEndMs = curr.timestampMs
                chgEndPct = curr.batteryPercent
            } else {
                if (chgStartMs != null) {
                    if (chgEndMs - chgStartMs >= 60_000L) {
                        chargingPeriods.add(SleepChargePeriod(chgStartMs, chgEndMs, chgStartPct, chgEndPct, chgType))
                    }
                    chgStartMs = null
                }
                dischargingMs += dt
                dischargingDrop += (prev.batteryPercent - curr.batteryPercent).coerceAtLeast(0)
            }
        }
        if (chgStartMs != null && chgEndMs - chgStartMs >= 60_000L) {
            chargingPeriods.add(SleepChargePeriod(chgStartMs, chgEndMs, chgStartPct, chgEndPct, chgType))
        }

        val spanMs = (winEnd - winStart).coerceAtLeast(1L)
        val recordedPct = ((recordedMs.toFloat() / spanMs.toFloat()) * 100f).coerceIn(0f, 100f)
        val drainPerHr = if (dischargingMs >= 15L * 60_000L) {
            dischargingDrop / (dischargingMs / 3_600_000f)
        } else null

        return LastNightReport(
            windowStartMs = winStart,
            windowEndMs = winEnd,
            hasData = true,
            startPercent = rows.first().batteryPercent,
            endPercent = rows.last().batteryPercent,
            drainPerHour = drainPerHr,
            maxTempC = rows.maxOf { it.temperatureC },
            recordedPercent = recordedPct,
            chargingPeriods = chargingPeriods,
            gaps = gaps
        )
    }

    fun brandSpecificTips(): Pair<String, List<String>> {
        val m = Build.MANUFACTURER.lowercase()
        return when {
            m.contains("samsung") -> "Samsung (One UI)" to listOf(
                "Settings → Apps → Battery Monitor → Battery → set to Unrestricted.",
                "Settings → Device care → Battery → Background usage limits → add Battery Monitor to Never sleeping apps."
            )
            m.contains("xiaomi") || m.contains("redmi") || m.contains("poco") -> "Xiaomi / POCO (HyperOS)" to listOf(
                "Settings → Apps → Battery Monitor → Battery saver → select No restrictions.",
                "Enable Autostart for Battery Monitor in App info.",
                "Lock the app in Recents so it is not cleared."
            )
            m.contains("oneplus") || m.contains("oppo") || m.contains("realme") -> "OnePlus / OPPO / Realme" to listOf(
                "App info → Battery usage → enable Allow background activity and Allow foreground activity.",
                "Disable Pause app activity if unused."
            )
            m.contains("motorola") || m.contains("moto") -> "Motorola" to listOf(
                "Settings → Apps → Battery Monitor → App battery usage → select Unrestricted.",
                "Check Battery → Adaptive Battery and ensure Battery Monitor isn't restricted."
            )
            m.contains("nothing") -> "Nothing OS" to listOf(
                "Settings → Apps → Battery Monitor → Battery → set to Unrestricted.",
                "Disable background restriction if shown in Battery settings."
            )
            else -> "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} (${Build.MODEL})" to listOf(
                "Set Battery usage to Unrestricted in App info.",
                "Disable battery saver restrictions and keep Notifications enabled."
            )
        }
    }
}
