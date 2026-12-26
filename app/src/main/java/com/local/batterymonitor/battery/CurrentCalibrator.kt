package com.local.batterymonitor.battery

import com.local.batterymonitor.data.AppPreferences
import kotlin.math.abs

/**
 * Normalizes raw [android.os.BatteryManager.BATTERY_PROPERTY_CURRENT_NOW] readings across devices:
 * - Detects microamps (µA) vs milliamps (mA).
 * - Detects sign polarity and enforces: **positive (+mA) = charging**, **negative (-mA) = discharging**.
 * - Returns null if the device reports unsupported / sentinel / persistently zero values.
 */
class CurrentCalibrator(private val prefs: AppPreferences) {
    private var consecutiveZeroOrInvalid = 0
    private var validSampleCount = 0

    data class CalibrationStatus(
        val unitLabel: String,
        val signInverted: Boolean,
        val isSupported: Boolean
    )

    fun status(): CalibrationStatus {
        val supported = validSampleCount > 0 || consecutiveZeroOrInvalid < UNSUPPORTED_THRESHOLD
        val unit = when (prefs.currentDivisor) {
            1000 -> "µA → mA"
            1 -> "mA"
            else -> "Detecting…"
        }
        return CalibrationStatus(
            unitLabel = unit,
            signInverted = prefs.currentSignMultiplier < 0,
            isSupported = supported
        )
    }

    /**
     * Converts raw battery current into normalized mA, or null when unsupported/unavailable.
     */
    fun normalize(rawValue: Int, isCharging: Boolean, isFull: Boolean): Float? {
        if (rawValue == Int.MIN_VALUE || rawValue == Int.MAX_VALUE) {
            consecutiveZeroOrInvalid++
            return null
        }

        if (rawValue == 0) {
            consecutiveZeroOrInvalid++
            // If battery is full, 0 mA is physically valid once we have seen valid readings.
            return if (isFull && validSampleCount > 0) 0f
            else if (consecutiveZeroOrInvalid >= UNSUPPORTED_THRESHOLD && validSampleCount == 0) null
            else 0f
        }

        consecutiveZeroOrInvalid = 0
        validSampleCount++

        val absRaw = abs(rawValue)

        // 1. Unit detection (µA vs mA)
        // Phone battery currents are typically 50–12,000 mA or 50,000–12,000,000 µA.
        // Values > 15,000 are unambiguously microamps.
        var divisor = prefs.currentDivisor
        if (absRaw > MICROAMP_THRESHOLD) {
            divisor = 1000
            if (prefs.currentDivisor != 1000) {
                prefs.currentDivisor = 1000
                prefs.currentUnitConfidence = 1
            } else if (prefs.currentUnitConfidence < 10) {
                prefs.currentUnitConfidence += 1
            }
        } else if (divisor == 0 && absRaw in 10..MICROAMP_THRESHOLD) {
            // Tentatively treat as mA until a larger µA value proves otherwise
            divisor = 1
            prefs.currentDivisor = 1
            prefs.currentUnitConfidence = 1
        } else if (divisor == 1000 && absRaw < 500) {
            // A very small reading while already known to be µA (e.g. idle trickling) is still µA.
        } else if (divisor == 0) {
            divisor = 1
        }

        // 2. Sign polarity detection (+ charging, - discharging)
        // Skip polarity learning when battery is full because trickle/zero crossing can fluctuate.
        if (!isFull) {
            val expectedRawPositive = if (isCharging) 1 else -1
            val observedRawPositive = if (rawValue > 0) 1 else -1
            val impliesFlip = observedRawPositive != expectedRawPositive
            val desiredMult = if (impliesFlip) -1 else 1

            if (prefs.currentSignConfidence == 0) {
                prefs.currentSignMultiplier = desiredMult
                prefs.currentSignConfidence = 1
            } else if (prefs.currentSignMultiplier == desiredMult) {
                if (prefs.currentSignConfidence < 20) {
                    prefs.currentSignConfidence += 1
                }
            } else {
                // Opposite evidence: decay confidence and flip if it keeps contradicting
                val nextConf = prefs.currentSignConfidence - 1
                if (nextConf <= 0) {
                    prefs.currentSignMultiplier = desiredMult
                    prefs.currentSignConfidence = 1
                } else {
                    prefs.currentSignConfidence = nextConf
                }
            }
        }

        val ma = (rawValue.toFloat() / divisor.toFloat()) * prefs.currentSignMultiplier.toFloat()
        return ma
    }

    companion object {
        private const val MICROAMP_THRESHOLD = 15_000
        private const val UNSUPPORTED_THRESHOLD = 10
    }
}
