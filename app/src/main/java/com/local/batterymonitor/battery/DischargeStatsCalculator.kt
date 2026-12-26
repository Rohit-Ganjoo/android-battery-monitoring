package com.local.batterymonitor.battery

import com.local.batterymonitor.data.BatteryDao
import com.local.batterymonitor.data.BatteryReadingRaw

data class DischargeStats(
    val isLastPeriod: Boolean,
    val estimatedTimeRemainingMs: Long?,
    val screenOnMs: Long,
    val screenOffMs: Long,
    val percentUsed: Int,
    val screenOnDrainPerHour: Float?,
    val screenOffDrainPerHour: Float?,
    val hasEnoughData: Boolean
)

object DischargeStatsCalculator {
    private const val ONE_HOUR_MS = 3_600_000f
    private const val RECENT_WINDOW_MS = 60L * 60L * 1000L
    private const val MIN_SCREEN_OFF_RATE_MS = 10L * 60L * 1000L
    private const val MIN_SCREEN_ON_RATE_MS = 5L * 60L * 1000L
    private const val MIN_ETA_RECORDED_MS = 10L * 60L * 1000L
    private const val MAX_REASONABLE_ETA_MS = 14L * 24L * 60L * 60L * 1000L
    /** Android deep Doze pauses coroutine delay() for 10-60+ min during screen-off. */
    private const val MAX_SCREEN_OFF_SLEEP_GAP_MS = 24L * 60L * 60L * 1000L

    /**
     * Computes discharge stats for the current discharge period while discharging,
     * or the **last discharge period** while charging.
     * Respects both [screenOnIntervalSec] and [screenOffIntervalSec] so gaps are
     * only counted when samples are genuinely missed.
     */
    suspend fun compute(
        dao: BatteryDao,
        currentReading: BatteryReadingRaw?,
        lastChargeEndMs: Long,
        currentChargeStartMs: Long,
        screenOnIntervalSec: Int,
        screenOffIntervalSec: Int
    ): DischargeStats? {
        if (currentReading == null) return null

        val isCharging = currentReading.isCharging
        val nowMs = currentReading.timestampMs
        val windowEndMs = if (isCharging && currentChargeStartMs > 0L) currentChargeStartMs else nowMs
        val queryStartMs = if (!isCharging && lastChargeEndMs > 0L) {
            lastChargeEndMs
        } else {
            windowEndMs - 7L * 24L * 60L * 60L * 1000L
        }

        val rawRows = dao.getRawInRange(queryStartMs, windowEndMs)
        if (rawRows.size < 2) {
            return DischargeStats(
                isLastPeriod = isCharging,
                estimatedTimeRemainingMs = null,
                screenOnMs = 0L,
                screenOffMs = 0L,
                percentUsed = 0,
                screenOnDrainPerHour = null,
                screenOffDrainPerHour = null,
                hasEnoughData = false
            )
        }

        // Trim to the discharging run immediately ending at windowEndMs
        val endIdx = if (isCharging) {
            rawRows.indexOfLast { !it.isCharging }.takeIf { it >= 0 } ?: rawRows.lastIndex
        } else {
            rawRows.lastIndex
        }
        val startIdx = if (!isCharging && lastChargeEndMs > 0L) {
            0
        } else {
            val prevChargeIdx = (endIdx downTo 0).firstOrNull { rawRows[it].isCharging }
            if (prevChargeIdx != null && prevChargeIdx < endIdx) prevChargeIdx + 1 else 0
        }

        val rows = rawRows.subList(startIdx, endIdx + 1)
        if (rows.size < 2) {
            return DischargeStats(
                isLastPeriod = isCharging,
                estimatedTimeRemainingMs = null,
                screenOnMs = 0L,
                screenOffMs = 0L,
                percentUsed = 0,
                screenOnDrainPerHour = null,
                screenOffDrainPerHour = null,
                hasEnoughData = false
            )
        }

        val maxScreenOnGapMs = (screenOnIntervalSec.coerceIn(1, 60) * 1000L * 2.5f)
            .toLong()
            .coerceAtLeast(10_000L)

        var screenOnMs = 0L
        var screenOffMs = 0L
        var screenOnDrop = 0
        var screenOffDrop = 0
        var totalDrop = 0

        val recentCutoffMs = rows.last().timestampMs - RECENT_WINDOW_MS
        var recentRecordedMs = 0L
        var recentDrop = 0

        for (i in 1 until rows.size) {
            val prev = rows[i - 1]
            val curr = rows[i]
            if (prev.isCharging || curr.isCharging) continue

            val dt = curr.timestampMs - prev.timestampMs
            if (dt <= 0L) continue

            // Screen-on uses strict gap detection.
            // Screen-off allows deep Doze sleep gaps (up to 24h) so overnight/6h standby is counted accurately.
            val maxGap = if (prev.isScreenOn) maxScreenOnGapMs else MAX_SCREEN_OFF_SLEEP_GAP_MS
            if (dt > maxGap) continue

            val drop = (prev.batteryPercent - curr.batteryPercent).coerceAtLeast(0)
            if (prev.isScreenOn) {
                screenOnMs += dt
                screenOnDrop += drop
            } else {
                screenOffMs += dt
                screenOffDrop += drop
            }
            totalDrop += drop

            if (curr.timestampMs >= recentCutoffMs) {
                recentRecordedMs += dt
                recentDrop += drop
            }
        }

        val screenOnRate = if (screenOnMs >= MIN_SCREEN_ON_RATE_MS && (screenOnDrop >= 1 || screenOnMs >= 20L * 60L * 1000L)) {
            screenOnDrop / (screenOnMs / ONE_HOUR_MS)
        } else {
            null
        }
        val screenOffRate = if (screenOffMs >= MIN_SCREEN_OFF_RATE_MS && (screenOffDrop >= 1 || screenOffMs >= 60L * 60L * 1000L)) {
            screenOffDrop / (screenOffMs / ONE_HOUR_MS)
        } else {
            null
        }

        val totalRecordedMs = screenOnMs + screenOffMs
        val etaMs: Long? = if (isCharging) {
            null
        } else when {
            recentRecordedMs >= MIN_ETA_RECORDED_MS && recentDrop >= 2 -> {
                val ratePerMs = recentDrop.toDouble() / recentRecordedMs.toDouble()
                (currentReading.batteryPercent / ratePerMs).toLong().takeIf { it in 60_000L..MAX_REASONABLE_ETA_MS }
            }
            totalRecordedMs >= MIN_ETA_RECORDED_MS && totalDrop >= 2 -> {
                val ratePerMs = totalDrop.toDouble() / totalRecordedMs.toDouble()
                (currentReading.batteryPercent / ratePerMs).toLong().takeIf { it in 60_000L..MAX_REASONABLE_ETA_MS }
            }
            else -> null
        }

        return DischargeStats(
            isLastPeriod = isCharging,
            estimatedTimeRemainingMs = etaMs,
            screenOnMs = screenOnMs,
            screenOffMs = screenOffMs,
            percentUsed = totalDrop,
            screenOnDrainPerHour = screenOnRate,
            screenOffDrainPerHour = screenOffRate,
            hasEnoughData = etaMs != null || screenOnRate != null || screenOffRate != null
        )
    }
}
