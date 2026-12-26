package com.local.batterymonitor.data

import androidx.room.withTransaction
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import kotlin.math.abs

/**
 * Keeps per-second/raw data for 7 days, then compacts older rows into:
 * - permanent [HourlySummaryEntity] & [DailySummaryEntity] (surviving 7-day cleanup forever)
 * - per-minute averages inside [BatteryReadingMinute]
 *
 * Raw rows are NEVER deleted before their summaries are persisted in the same transaction.
 */
object RetentionManager {
    const val SEVEN_DAYS_MS = 7L * 24L * 60L * 60L * 1000L
    const val ONE_MINUTE_MS = 60L * 1000L
    const val ONE_HOUR_MS = 60L * 60L * 1000L
    private const val MIN_RUN_INTERVAL_MS = 6L * 60L * 60L * 1000L
    private const val BATCH_SIZE = 5_000

    suspend fun compactIfDue(
        database: BatteryDatabase,
        prefs: AppPreferences,
        force: Boolean = false
    ): Int {
        val now = System.currentTimeMillis()
        if (!force && now - prefs.lastRetentionRunMs < MIN_RUN_INTERVAL_MS) {
            return 0
        }

        val dao = database.batteryDao()
        val summaryDao = database.summaryDao()
        val cutoffMs = now - SEVEN_DAYS_MS
        val fallbackFcc = prefs.measuredFullCapacityMah.takeIf { it > 500f } ?: 5000f
        var totalCompacted = 0

        while (true) {
            val batch = dao.getRawOlderThan(cutoffMs, BATCH_SIZE)
            if (batch.isEmpty()) break

            val lastTs = batch.last().timestampMs
            val safeBatch = if (batch.size == BATCH_SIZE) {
                val lastMinuteStart = (lastTs / ONE_MINUTE_MS) * ONE_MINUTE_MS
                val filtered = batch.filter { it.timestampMs < lastMinuteStart }
                if (filtered.isEmpty()) batch else filtered
            } else {
                batch
            }

            val maxTs = safeBatch.last().timestampMs

            val minuteAggs = safeBatch
                .groupBy { (it.timestampMs / ONE_MINUTE_MS) * ONE_MINUTE_MS }
                .map { (minuteTs, rows) ->
                    val nonNullCurrents = rows.mapNotNull { it.currentMa }
                    val chargingCount = rows.count { it.isCharging }
                    val dominantState = rows.groupingBy { it.chargingState }
                        .eachCount()
                        .maxByOrNull { it.value }?.key ?: "Unknown"
                    val topApp = rows.mapNotNull { it.foregroundApp }
                        .groupingBy { it }
                        .eachCount()
                        .maxByOrNull { it.value }?.key

                    BatteryReadingMinute(
                        minuteTimestampMs = minuteTs,
                        avgPercent = rows.map { it.batteryPercent }.average().toFloat(),
                        avgCurrentMa = if (nonNullCurrents.isNotEmpty()) nonNullCurrents.average().toFloat() else null,
                        avgVoltageMv = rows.map { it.voltageMv }.average().toFloat(),
                        avgTemperatureC = rows.map { it.temperatureC }.average().toFloat(),
                        isCharging = chargingCount * 2 >= rows.size,
                        dominantChargingState = dominantState,
                        screenOnRatio = rows.count { it.isScreenOn }.toFloat() / rows.size.toFloat(),
                        topForegroundApp = topApp,
                        sampleCount = rows.size
                    )
                }

            val hourlyAggs = safeBatch
                .groupBy { (it.timestampMs / ONE_HOUR_MS) * ONE_HOUR_MS }
                .map { (hourStart, rows) -> summarizeHour(hourStart, rows, fallbackFcc) }

            val dailyAggs = safeBatch
                .groupBy { dayStartFor(it.timestampMs) }
                .map { (dayStart, rows) -> summarizeDay(dayStart, rows, fallbackFcc) }

            // Single transaction: write minute + hourly + daily summaries FIRST, only then delete raw!
            database.withTransaction {
                summaryDao.upsertHourlyBatch(hourlyAggs)
                summaryDao.upsertDailyBatch(dailyAggs)
                dao.insertMinuteBatch(minuteAggs)
                dao.deleteRawUpTo(maxTs)
            }
            totalCompacted += safeBatch.size

            if (batch.size < BATCH_SIZE) break
        }

        prefs.lastRetentionRunMs = now
        return totalCompacted
    }

    fun dayStartFor(timestampMs: Long): Long {
        return Calendar.getInstance().apply {
            timeInMillis = timestampMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun summarizeHour(hourStartMs: Long, rows: List<BatteryReadingRaw>, fallbackFcc: Float): HourlySummaryEntity {
        val chargeCurrents = rows.filter { it.isCharging }.mapNotNull { it.currentMa?.takeIf { c -> c > 0f } }
        val dischargeCurrents = rows.filter { !it.isCharging }.mapNotNull { it.currentMa?.takeIf { c -> c < 0f }?.let { abs(it) } }
        var coveredMs = 0L
        var screenOnMs = 0L
        var screenOffMs = 0L
        var wiredMs = 0L
        var wirelessMs = 0L
        var over40Ms = 0L
        var drainMah = 0f

        for (i in 1 until rows.size) {
            val prev = rows[i - 1]
            val curr = rows[i]
            val dt = curr.timestampMs - prev.timestampMs
            if (dt <= 0L) continue
            val isReasonable = if (prev.isScreenOn) dt <= 180_000L else dt <= 24L * ONE_HOUR_MS
            if (!isReasonable) continue
            coveredMs += dt
            if (prev.temperatureC > 40f) over40Ms += dt
            if (prev.isCharging) {
                if (prev.chargerType == "Wireless") wirelessMs += dt else wiredMs += dt
            } else {
                if (prev.isScreenOn) screenOnMs += dt else screenOffMs += dt
                drainMah += if (dt <= 150_000L && prev.currentMa != null && curr.currentMa != null) {
                    ((abs(minOf(prev.currentMa, 0f)) + abs(minOf(curr.currentMa, 0f))) / 2f) * (dt / 3_600_000f)
                } else {
                    ((prev.batteryPercent - curr.batteryPercent).coerceAtLeast(0) / 100f) * fallbackFcc
                }
            }
        }

        return HourlySummaryEntity(
            hourStartMs = hourStartMs,
            sampleCount = rows.size,
            coveredMs = coveredMs,
            startPercent = rows.first().batteryPercent,
            endPercent = rows.last().batteryPercent,
            minPercent = rows.minOf { it.batteryPercent },
            maxPercent = rows.maxOf { it.batteryPercent },
            avgPercent = rows.map { it.batteryPercent }.average().toFloat(),
            avgChargeCurrentMa = chargeCurrents.takeIf { it.isNotEmpty() }?.average()?.toFloat(),
            maxChargeCurrentMa = chargeCurrents.maxOrNull(),
            avgDischargeCurrentMa = dischargeCurrents.takeIf { it.isNotEmpty() }?.average()?.toFloat(),
            maxDischargeCurrentMa = dischargeCurrents.maxOrNull(),
            avgVoltageMv = rows.map { it.voltageMv }.average().toFloat(),
            avgTempC = rows.map { it.temperatureC }.average().toFloat(),
            maxTempC = rows.maxOf { it.temperatureC },
            timeAbove40CMs = over40Ms,
            screenOnMs = screenOnMs,
            screenOffMs = screenOffMs,
            wiredChargeMs = wiredMs,
            wirelessChargeMs = wirelessMs,
            estimatedDrainMah = drainMah
        )
    }

    fun summarizeDay(dayStartMs: Long, rows: List<BatteryReadingRaw>, fallbackFcc: Float): DailySummaryEntity {
        val h = summarizeHour(dayStartMs, rows, fallbackFcc)
        // Hysteresis event counts so small fluctuations aren't double-counted
        var chargesAbove95 = 0
        var armed95 = true
        var below15 = 0
        var armed15 = true
        var overcharged = 0
        var at100StartMs: Long? = null
        var countedOvercharge = false
        var lastChargeEnd: Long? = null
        var longestBetween = 0L

        data class AppAcc(var timeMs: Long = 0L, var drainMah: Float = 0f)
        val appMap = mutableMapOf<String, AppAcc>()

        for (i in 1 until rows.size) {
            val prev = rows[i - 1]
            val curr = rows[i]
            val dt = curr.timestampMs - prev.timestampMs
            if (dt <= 0L) continue

            if (curr.isCharging && curr.batteryPercent >= 95 && armed95) {
                chargesAbove95++
                armed95 = false
            } else if (curr.batteryPercent <= 90) {
                armed95 = true
            }

            if (!curr.isCharging && curr.batteryPercent <= 15 && armed15) {
                below15++
                armed15 = false
            } else if (curr.batteryPercent >= 20) {
                armed15 = true
            }

            if (curr.isCharging && curr.batteryPercent >= 100) {
                if (at100StartMs == null) at100StartMs = curr.timestampMs
                if (!countedOvercharge && curr.timestampMs - at100StartMs >= 30L * 60_000L) {
                    overcharged++
                    countedOvercharge = true
                }
            } else {
                at100StartMs = null
                countedOvercharge = false
            }

            if (prev.isCharging && !curr.isCharging) {
                lastChargeEnd = curr.timestampMs
            } else if (!prev.isCharging && curr.isCharging && lastChargeEnd != null) {
                val gap = curr.timestampMs - lastChargeEnd
                if (gap > longestBetween) longestBetween = gap
            }

            if (!prev.isCharging && !curr.isCharging && prev.isScreenOn && dt <= 180_000L) {
                val pkg = prev.foregroundApp ?: continue
                val dMah = if (prev.currentMa != null && curr.currentMa != null) {
                    ((abs(minOf(prev.currentMa, 0f)) + abs(minOf(curr.currentMa, 0f))) / 2f) * (dt / 3_600_000f)
                } else {
                    ((prev.batteryPercent - curr.batteryPercent).coerceAtLeast(0) / 100f) * fallbackFcc
                }
                val acc = appMap.getOrPut(pkg) { AppAcc() }
                acc.timeMs += dt
                acc.drainMah += dMah
            }
        }

        val jsonArr = JSONArray()
        appMap.entries.sortedByDescending { it.value.drainMah }.take(25).forEach { (pkg, acc) ->
            jsonArr.put(
                JSONObject()
                    .put("pkg", pkg)
                    .put("timeMs", acc.timeMs)
                    .put("drainMah", acc.drainMah.toDouble())
            )
        }

        return DailySummaryEntity(
            dayStartMs = dayStartMs,
            sampleCount = h.sampleCount,
            coveredMs = h.coveredMs,
            startPercent = h.startPercent,
            endPercent = h.endPercent,
            minPercent = h.minPercent,
            maxPercent = h.maxPercent,
            avgPercent = h.avgPercent,
            avgChargeCurrentMa = h.avgChargeCurrentMa,
            maxChargeCurrentMa = h.maxChargeCurrentMa,
            avgDischargeCurrentMa = h.avgDischargeCurrentMa,
            maxDischargeCurrentMa = h.maxDischargeCurrentMa,
            avgVoltageMv = h.avgVoltageMv,
            avgTempC = h.avgTempC,
            maxTempC = h.maxTempC,
            timeAbove40CMs = h.timeAbove40CMs,
            screenOnMs = h.screenOnMs,
            screenOffMs = h.screenOffMs,
            wiredChargeMs = h.wiredChargeMs,
            wirelessChargeMs = h.wirelessChargeMs,
            chargesAbove95Count = chargesAbove95,
            overchargedCount = overcharged,
            below15Count = below15,
            longestBetweenChargesMs = longestBetween,
            estimatedDrainMah = h.estimatedDrainMah,
            appUsageJson = jsonArr.toString()
        )
    }
}
