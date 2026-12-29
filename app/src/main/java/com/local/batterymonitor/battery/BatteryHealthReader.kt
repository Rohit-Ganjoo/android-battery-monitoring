package com.local.batterymonitor.battery

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import com.local.batterymonitor.data.AppPreferences
import com.local.batterymonitor.data.BatteryReadingRaw

data class ChargingSummary(
    val isLive: Boolean,
    val startMs: Long,
    val endMs: Long,
    val startPercent: Int,
    val endPercent: Int,
    val avgPowerWatts: Float?,
    val peakPowerWatts: Float?,
    val estimatedMahAdded: Float?,
    val maxTemperatureC: Float?,
    val timeToFullMs: Long?,
    val timeToFullFromSystem: Boolean
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
    val percentGained: Int get() = (endPercent - startPercent).coerceAtLeast(0)
    val speedPercentPerHour: Float?
        get() = if (durationMs >= 60_000L && percentGained > 0) {
            percentGained / (durationMs / 3_600_000f)
        } else {
            null
        }
}

data class BatteryDetails(
    val remainingMah: Float?,
    val designCapacityMah: Float?,
    val measuredFullCapacityMah: Float?,
    val measuredFullCapacityGainPercent: Int,
    val measuredFullCapacityAtMs: Long,
    /** Estimated health % capped at 100%, computed ONLY from charging sessions gaining >= 40%. */
    val healthPercent: Float?,
    val healthStatus: String,
    /** Total number of charging sessions (>= 1 min), irrespective of percentage. */
    val cycleCount: Int?,
    /** Number of charging sessions that reached strictly above 90%. */
    val fullChargeCount: Int,
    val powerWatts: Float?,
    val chargingSummary: ChargingSummary?
)

class BatteryDetailsReader(
    context: Context,
    private val prefs: AppPreferences
) {
    private val appContext = context.applicationContext
    private val batteryManager = appContext.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
    private val cachedDesignCapacityMah: Float? by lazy { readDesignCapacityMah() }

    fun readDetails(reading: BatteryReadingRaw): BatteryDetails {
        val intent = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))

        // Remaining charge in mAh (CHARGE_COUNTER is reported in µAh)
        val remainingMah = try {
            val rawUah = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
            if (rawUah > 0 && rawUah != Int.MIN_VALUE) {
                rawUah / 1000f
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        }

        // Instant power transferred in Watts
        val powerWatts = reading.currentMa?.let { ma ->
            (ma * reading.voltageMv) / 1_000_000f
        }

        // Update charging session tracking & health estimate (only >= 40% gain sessions!)
        updateChargingSession(reading, remainingMah, powerWatts)

        // Health: only valid when derived from a charging session gaining >= 40%, capped at 100%.
        val measuredFcc = if (prefs.measuredFullCapacityGainPercent >= MIN_HEALTH_GAIN_PERCENT &&
            prefs.measuredFullCapacityMah > 0f
        ) {
            prefs.measuredFullCapacityMah
        } else {
            null
        }
        val designMah = cachedDesignCapacityMah
        val healthPercent = if (measuredFcc != null && designMah != null && designMah > 0f) {
            ((measuredFcc / designMah) * 100f).coerceIn(1f, 100f)
        } else {
            null
        }

        // Battery health status from system broadcast
        val healthInt = intent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)
            ?: BatteryManager.BATTERY_HEALTH_UNKNOWN
        val healthStatus = when (healthInt) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over voltage"
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
            BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> "Failure"
            else -> "Unknown"
        }

        // App-tracked cycle count (every session >= 1 min, irrespective of %)
        // and full charging count (every session reaching > 90%).
        val isLiveSession = reading.isCharging && prefs.currentChargeStartMs > 0L
        val liveDurationMs = if (isLiveSession) (reading.timestampMs - prefs.currentChargeStartMs).coerceAtLeast(0L) else 0L
        val liveCountsAsCycle = isLiveSession && liveDurationMs >= MIN_SESSION_DURATION_MS
        val liveMaxPct = maxOf(prefs.currentChargeMaxPercent, reading.batteryPercent)
        val liveCountsAsFull = liveCountsAsCycle && liveMaxPct > FULL_CHARGE_THRESHOLD_PERCENT

        val cycleCount = prefs.totalChargeCycles + if (liveCountsAsCycle) 1 else 0
        val fullChargeCount = prefs.fullChargeCount + if (liveCountsAsFull) 1 else 0

        // Time to full charge (only while charging and < 100%)
        var timeToFullMs: Long? = null
        var timeToFullFromSystem = false
        if (reading.isCharging && reading.batteryPercent < 100) {
            val systemEta = try {
                batteryManager.computeChargeTimeRemaining()
            } catch (_: Throwable) {
                -1L
            }
            if (systemEta > 0L) {
                timeToFullMs = systemEta
                timeToFullFromSystem = true
            } else {
                val targetFullMah = measuredFcc ?: designMah
                val chargeMa = reading.currentMa
                if (targetFullMah != null && remainingMah != null && chargeMa != null && chargeMa > 50f) {
                    val missingMah = (targetFullMah - remainingMah).coerceAtLeast(0f)
                    timeToFullMs = ((missingMah / chargeMa) * 3_600_000f).toLong()
                    timeToFullFromSystem = false
                }
            }
        }

        // Build ChargingSummary: live while charging, last valid completed charge while discharging
        val summary: ChargingSummary? = if (reading.isCharging && prefs.currentChargeStartMs > 0L) {
            val avgW = if (prefs.currentChargePowerCount > 0) {
                (prefs.currentChargePowerSumW / prefs.currentChargePowerCount).toFloat()
            } else {
                powerWatts?.takeIf { it > 0f }
            }
            val peakW = prefs.currentChargePeakPowerW.takeIf { it > 0f }
            val mahAdded = if (remainingMah != null && prefs.currentChargeStartMah > 0f) {
                (remainingMah - prefs.currentChargeStartMah).coerceAtLeast(0f)
            } else {
                null
            }
            ChargingSummary(
                isLive = true,
                startMs = prefs.currentChargeStartMs,
                endMs = reading.timestampMs,
                startPercent = prefs.currentChargeStartPercent.coerceAtLeast(0),
                endPercent = reading.batteryPercent,
                avgPowerWatts = avgW,
                peakPowerWatts = peakW,
                estimatedMahAdded = mahAdded,
                maxTemperatureC = prefs.currentChargeMaxTempC.takeIf { it > 0f },
                timeToFullMs = timeToFullMs,
                timeToFullFromSystem = timeToFullFromSystem
            )
        } else {
            val lastStart = prefs.lastChargeStartMs
            val lastEnd = prefs.lastChargeEndMs
            val lastStartPct = prefs.lastChargeStartPercent
            val lastEndPct = prefs.lastChargeEndPercent
            val validLast = lastStart > 0L &&
                lastEnd > lastStart &&
                (lastEnd - lastStart) >= MIN_SESSION_DURATION_MS &&
                (lastEndPct - lastStartPct) >= MIN_SESSION_GAIN_PERCENT
            if (validLast) {
                ChargingSummary(
                    isLive = false,
                    startMs = lastStart,
                    endMs = lastEnd,
                    startPercent = lastStartPct,
                    endPercent = lastEndPct,
                    avgPowerWatts = prefs.lastChargeAvgPowerW.takeIf { it > 0f },
                    peakPowerWatts = prefs.lastChargePeakPowerW.takeIf { it > 0f },
                    estimatedMahAdded = prefs.lastChargeMahAdded.takeIf { it > 0f },
                    maxTemperatureC = prefs.lastChargeMaxTempC.takeIf { it > 0f },
                    timeToFullMs = null,
                    timeToFullFromSystem = false
                )
            } else {
                null
            }
        }

        return BatteryDetails(
            remainingMah = remainingMah,
            designCapacityMah = designMah,
            measuredFullCapacityMah = measuredFcc,
            measuredFullCapacityGainPercent = prefs.measuredFullCapacityGainPercent,
            measuredFullCapacityAtMs = prefs.measuredFullCapacityAtMs,
            healthPercent = healthPercent,
            healthStatus = healthStatus,
            cycleCount = cycleCount,
            fullChargeCount = fullChargeCount,
            powerWatts = powerWatts,
            chargingSummary = summary
        )
    }

    private fun updateChargingSession(
        reading: BatteryReadingRaw,
        remainingMah: Float?,
        powerWatts: Float?
    ) {
        val wasCharging = prefs.isCurrentlyChargingSession
        if (reading.isCharging && !wasCharging) {
            prefs.isCurrentlyChargingSession = true
            prefs.currentChargeStartMs = reading.timestampMs
            prefs.currentChargeStartPercent = reading.batteryPercent
            prefs.currentChargeStartMah = remainingMah ?: 0f
            val positiveW = powerWatts?.takeIf { it > 0f } ?: 0f
            prefs.currentChargePowerSumW = positiveW.toDouble()
            prefs.currentChargePowerCount = if (positiveW > 0f) 1 else 0
            prefs.currentChargePeakPowerW = positiveW
            prefs.currentChargeMaxTempC = reading.temperatureC
            prefs.currentChargeMaxPercent = reading.batteryPercent
        } else if (reading.isCharging && wasCharging) {
            val positiveW = powerWatts?.takeIf { it > 0f }
            if (positiveW != null) {
                prefs.currentChargePowerSumW += positiveW.toDouble()
                prefs.currentChargePowerCount += 1
                if (positiveW > prefs.currentChargePeakPowerW) {
                    prefs.currentChargePeakPowerW = positiveW
                }
            }
            if (reading.temperatureC > prefs.currentChargeMaxTempC) {
                prefs.currentChargeMaxTempC = reading.temperatureC
            }
            if (reading.batteryPercent > prefs.currentChargeMaxPercent) {
                prefs.currentChargeMaxPercent = reading.batteryPercent
            }
            if (prefs.currentChargeStartMah <= 0f && remainingMah != null) {
                prefs.currentChargeStartMah = remainingMah
            }
        } else if (!reading.isCharging && wasCharging) {
            val startMs = prefs.currentChargeStartMs
            val endMs = reading.timestampMs
            val durationMs = (endMs - startMs).coerceAtLeast(0L)
            val startPct = prefs.currentChargeStartPercent
            val endPct = reading.batteryPercent
            val maxPct = maxOf(prefs.currentChargeMaxPercent, endPct)
            val gainPct = endPct - startPct
            val startMah = prefs.currentChargeStartMah
            val mahAdded = if (remainingMah != null && startMah > 0f) {
                (remainingMah - startMah).coerceAtLeast(0f)
            } else {
                0f
            }

            // Count every charging session >= 1 minute irrespective of % gain
            if (startMs > 0L && durationMs >= MIN_SESSION_DURATION_MS) {
                prefs.totalChargeCycles = prefs.totalChargeCycles + 1
                if (maxPct > FULL_CHARGE_THRESHOLD_PERCENT) {
                    prefs.fullChargeCount = prefs.fullChargeCount + 1
                }
            }

            // Ignore Charging Summary sessions shorter than 1 minute or with no % gain
            if (startMs > 0L && durationMs >= MIN_SESSION_DURATION_MS && gainPct >= MIN_SESSION_GAIN_PERCENT) {
                val avgW = if (prefs.currentChargePowerCount > 0) {
                    (prefs.currentChargePowerSumW / prefs.currentChargePowerCount).toFloat()
                } else {
                    0f
                }
                prefs.lastChargeStartMs = startMs
                prefs.lastChargeEndMs = endMs
                prefs.lastChargeStartPercent = startPct
                prefs.lastChargeEndPercent = endPct
                prefs.lastChargeAvgPowerW = avgW
                prefs.lastChargePeakPowerW = prefs.currentChargePeakPowerW
                prefs.lastChargeMahAdded = mahAdded
                prefs.lastChargeMaxTempC = prefs.currentChargeMaxTempC

                // Update health FCC ONLY if this session gained at least 40%
                if (gainPct >= MIN_HEALTH_GAIN_PERCENT && mahAdded > 0f) {
                    val computedFcc = (mahAdded / (gainPct / 100f)).coerceIn(500f, 20_000f)
                    prefs.measuredFullCapacityMah = computedFcc
                    prefs.measuredFullCapacityGainPercent = gainPct
                    prefs.measuredFullCapacityAtMs = endMs
                }
            }

            // Reset active session state
            prefs.isCurrentlyChargingSession = false
            prefs.currentChargeStartMs = 0L
            prefs.currentChargeStartPercent = -1
            prefs.currentChargeStartMah = 0f
            prefs.currentChargePowerSumW = 0.0
            prefs.currentChargePowerCount = 0
            prefs.currentChargePeakPowerW = 0f
            prefs.currentChargeMaxTempC = 0f
            prefs.currentChargeMaxPercent = -1
        }
    }

    private fun readDesignCapacityMah(): Float? {
        return try {
            val powerProfileClass = Class.forName("com.android.internal.os.PowerProfile")
            val constructor = powerProfileClass.getConstructor(Context::class.java)
            val powerProfile = constructor.newInstance(appContext)
            val capacity = powerProfileClass
                .getMethod("getBatteryCapacity")
                .invoke(powerProfile) as? Double
            if (capacity != null && capacity > 500.0) capacity.toFloat() else null
        } catch (_: Throwable) {
            null
        }
    }

    companion object {
        const val MIN_SESSION_DURATION_MS = 60_000L
        const val MIN_SESSION_GAIN_PERCENT = 1
        const val MIN_HEALTH_GAIN_PERCENT = 40
        const val FULL_CHARGE_THRESHOLD_PERCENT = 90
    }
}
