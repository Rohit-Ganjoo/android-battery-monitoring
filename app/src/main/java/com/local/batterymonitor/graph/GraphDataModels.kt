package com.local.batterymonitor.graph

import com.local.batterymonitor.data.BatteryReadingMinute
import com.local.batterymonitor.data.BatteryReadingRaw
import java.util.Calendar
import kotlin.math.max
import kotlin.math.min

enum class GraphMetric(val label: String, val unit: String) {
    PERCENT("Battery %", "%"),
    CURRENT("Current", "mA"),
    VOLTAGE("Voltage", "V"),
    POWER("Power", "W"),
    TEMP("Temp", "°C")
}

enum class GraphRange(val label: String, val durationMs: Long) {
    M30("30m", 30L * 60L * 1000L),
    H1("1h", 1L * 60L * 60L * 1000L),
    H6("6h", 6L * 60L * 60L * 1000L),
    H24("24h", 24L * 60L * 60L * 1000L)
}

data class GraphPoint(
    val timestampMs: Long,
    val batteryPercent: Float,
    val currentMa: Float?,
    val voltageMv: Float,
    val temperatureC: Float,
    val isCharging: Boolean,
    val isScreenOn: Boolean,
    val foregroundApp: String?,
    val isAveragedMinute: Boolean,
    val chargerType: String? = null
) {
    val powerWatts: Float?
        get() = currentMa?.let { (it * voltageMv) / 1_000_000f }

    fun valueFor(metric: GraphMetric): Float? = when (metric) {
        GraphMetric.PERCENT -> batteryPercent
        GraphMetric.CURRENT -> currentMa
        GraphMetric.VOLTAGE -> voltageMv / 1000f
        GraphMetric.POWER -> powerWatts
        GraphMetric.TEMP -> temperatureC
    }
}

data class GraphPointContext(
    // Charging context
    val sessionStartMs: Long? = null,
    val sessionStartPercent: Float? = null,
    val gainedSoFarPercent: Float? = null,
    val chargeSpeedPerHour: Float? = null,
    val estimatedTimeToFullMs: Long? = null,
    // Discharging context
    val percentUsedSinceLastCharge: Float? = null,
    val localDrainPerHour: Float? = null
)

data class GraphDayBounds(
    val daysAgo: Int,
    val label: String,
    val startMs: Long,
    val endMs: Long
)

object GraphMath {
    private const val ONE_HOUR_MS = 3_600_000f

    fun buildLast7Days(nowMs: Long = System.currentTimeMillis()): List<GraphDayBounds> {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val dayFmt = java.text.SimpleDateFormat("EEE d", java.util.Locale.getDefault())
        return (0..6).map { daysAgo ->
            val dayCal = (cal.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, -daysAgo)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val start = dayCal.timeInMillis
            val end = dayCal.apply {
                set(Calendar.HOUR_OF_DAY, 23)
                set(Calendar.MINUTE, 59)
                set(Calendar.SECOND, 59)
                set(Calendar.MILLISECOND, 999)
            }.timeInMillis
            val label = when (daysAgo) {
                0 -> "Today"
                1 -> "Yesterday"
                else -> dayFmt.format(java.util.Date(start))
            }
            GraphDayBounds(daysAgo = daysAgo, label = label, startMs = start, endMs = end)
        }
    }

    fun fromRaw(row: BatteryReadingRaw): GraphPoint = GraphPoint(
        timestampMs = row.timestampMs,
        batteryPercent = row.batteryPercent.toFloat(),
        currentMa = row.currentMa,
        voltageMv = row.voltageMv.toFloat(),
        temperatureC = row.temperatureC,
        isCharging = row.isCharging,
        isScreenOn = row.isScreenOn,
        foregroundApp = row.foregroundApp,
        isAveragedMinute = false,
        chargerType = row.chargerType
    )

    fun fromMinute(row: BatteryReadingMinute): GraphPoint = GraphPoint(
        timestampMs = row.minuteTimestampMs,
        batteryPercent = row.avgPercent,
        currentMa = row.avgCurrentMa,
        voltageMv = row.avgVoltageMv,
        temperatureC = row.avgTemperatureC,
        isCharging = row.isCharging,
        isScreenOn = row.screenOnRatio >= 0.5f,
        foregroundApp = row.topForegroundApp,
        isAveragedMinute = true
    )

    /**
     * Gap threshold respects the user's chosen sampling interval for screen-on and screen-off.
     * Averaged 1-minute rows use a 2.5-minute gap threshold.
     */
    fun isGapBetween(
        prev: GraphPoint,
        curr: GraphPoint,
        screenOnIntervalSec: Int,
        screenOffIntervalSec: Int
    ): Boolean {
        val dt = curr.timestampMs - prev.timestampMs
        if (dt <= 0L) return false
        if (prev.isAveragedMinute || curr.isAveragedMinute) {
            return dt > 150_000L
        }
        return if (prev.isScreenOn) {
            val maxNormalMs = (screenOnIntervalSec.coerceIn(1, 60) * 1000L * 3.5f).toLong().coerceAtLeast(20_000L)
            dt > maxNormalMs
        } else {
            // Allow normal Android Doze maintenance wake intervals (up to 20 min) so standby lines stay continuous
            val maxNormalMs = (screenOffIntervalSec.coerceIn(1, 60) * 1000L * 3.5f).toLong().coerceAtLeast(20L * 60L * 1000L)
            dt > maxNormalMs
        }
    }

    /**
     * Reduces points to at most ~2 points per bucket while preserving peaks and dips (min/max).
     * When visible points are already small enough, returns them untouched for exact sample rendering.
     */
    fun decimatePreservingExtrema(
        points: List<GraphPoint>,
        metric: GraphMetric,
        viewStartMs: Long,
        viewEndMs: Long,
        maxBuckets: Int,
        screenOnIntervalSec: Int,
        screenOffIntervalSec: Int
    ): List<GraphPoint> {
        if (points.isEmpty()) return emptyList()
        val span = (viewEndMs - viewStartMs).coerceAtLeast(1L)
        if (points.size <= maxBuckets * 2) return points

        val result = ArrayList<GraphPoint>(maxBuckets * 2 + 4)
        var bucketIdx = -1
        var bucketMin: GraphPoint? = null
        var bucketMax: GraphPoint? = null
        var bucketMinVal = Float.POSITIVE_INFINITY
        var bucketMaxVal = Float.NEGATIVE_INFINITY
        var prevPoint: GraphPoint? = null

        fun flushBucket() {
            val lo = bucketMin
            val hi = bucketMax
            if (lo != null && hi != null) {
                if (lo === hi) {
                    result.add(lo)
                } else if (lo.timestampMs <= hi.timestampMs) {
                    result.add(lo)
                    result.add(hi)
                } else {
                    result.add(hi)
                    result.add(lo)
                }
            }
            bucketMin = null
            bucketMax = null
            bucketMinVal = Float.POSITIVE_INFINITY
            bucketMaxVal = Float.NEGATIVE_INFINITY
        }

        for (pt in points) {
            val prev = prevPoint
            // Always preserve gap boundaries verbatim so lines break cleanly
            if (prev != null && isGapBetween(prev, pt, screenOnIntervalSec, screenOffIntervalSec)) {
                flushBucket()
                result.add(prev)
                result.add(pt)
                bucketIdx = -1
                prevPoint = pt
                continue
            }

            val ratio = ((pt.timestampMs - viewStartMs).toDouble() / span.toDouble()).coerceIn(0.0, 0.999999)
            val idx = (ratio * maxBuckets).toInt()
            if (idx != bucketIdx) {
                flushBucket()
                bucketIdx = idx
            }

            val v = pt.valueFor(metric) ?: 0f
            if (bucketMin == null || v < bucketMinVal) {
                bucketMin = pt
                bucketMinVal = v
            }
            if (bucketMax == null || v > bucketMaxVal) {
                bucketMax = pt
                bucketMaxVal = v
            }
            prevPoint = pt
        }
        flushBucket()
        return result
    }

    /**
     * Computes contextual charging or discharging details for the selected point index.
     */
    fun computeContextForPoint(
        points: List<GraphPoint>,
        index: Int,
        screenOnIntervalSec: Int,
        screenOffIntervalSec: Int
    ): GraphPointContext {
        if (index !in points.indices) return GraphPointContext()
        val target = points[index]

        if (target.isCharging) {
            // Walk backwards to start of this contiguous charging session
            var startIdx = index
            while (startIdx > 0) {
                val prev = points[startIdx - 1]
                val curr = points[startIdx]
                if (!prev.isCharging || isGapBetween(prev, curr, screenOnIntervalSec, screenOffIntervalSec)) {
                    break
                }
                startIdx--
            }
            val startPt = points[startIdx]
            val gained = (target.batteryPercent - startPt.batteryPercent).coerceAtLeast(0f)
            val elapsedMs = (target.timestampMs - startPt.timestampMs).coerceAtLeast(0L)
            val speedPerHr = if (elapsedMs >= 60_000L && gained > 0f) {
                gained / (elapsedMs / ONE_HOUR_MS)
            } else {
                null
            }
            val etaMs = if (target.batteryPercent < 100f && speedPerHr != null && speedPerHr > 0.5f) {
                val remainingPct = 100f - target.batteryPercent
                ((remainingPct / speedPerHr) * ONE_HOUR_MS).toLong()
            } else {
                null
            }
            return GraphPointContext(
                sessionStartMs = startPt.timestampMs,
                sessionStartPercent = startPt.batteryPercent,
                gainedSoFarPercent = gained,
                chargeSpeedPerHour = speedPerHr,
                estimatedTimeToFullMs = etaMs
            )
        } else {
            // Walk backwards to last charging point (or start of day) for % used since last charge
            var lastChargeIdx = -1
            for (i in index - 1 downTo 0) {
                if (points[i].isCharging) {
                    lastChargeIdx = i
                    break
                }
            }
            val startIdx = if (lastChargeIdx >= 0) min(lastChargeIdx + 1, index) else 0
            var usedSinceCharge = 0f
            for (i in startIdx + 1..index) {
                val prev = points[i - 1]
                val curr = points[i]
                if (!prev.isCharging && !curr.isCharging &&
                    !isGapBetween(prev, curr, screenOnIntervalSec, screenOffIntervalSec)
                ) {
                    usedSinceCharge += (prev.batteryPercent - curr.batteryPercent).coerceAtLeast(0f)
                }
            }

            // Local drain in %/h around this point (±15 min window, skipping gaps)
            val windowHalfMs = 15L * 60L * 1000L
            val winStart = target.timestampMs - windowHalfMs
            val winEnd = target.timestampMs + windowHalfMs
            var localMs = 0L
            var localDrop = 0f
            val loIdx = max(0, index - 1800)
            val hiIdx = min(points.lastIndex, index + 1800)
            for (i in loIdx + 1..hiIdx) {
                val prev = points[i - 1]
                val curr = points[i]
                if (curr.timestampMs < winStart) continue
                if (prev.timestampMs > winEnd) break
                if (prev.isCharging || curr.isCharging) continue
                if (isGapBetween(prev, curr, screenOnIntervalSec, screenOffIntervalSec)) continue
                localMs += (curr.timestampMs - prev.timestampMs)
                localDrop += (prev.batteryPercent - curr.batteryPercent).coerceAtLeast(0f)
            }
            val localDrainPerHr = if (localMs >= 5L * 60L * 1000L) {
                localDrop / (localMs / ONE_HOUR_MS)
            } else {
                null
            }

            return GraphPointContext(
                percentUsedSinceLastCharge = usedSinceCharge,
                localDrainPerHour = localDrainPerHr
            )
        }
    }

    /** Binary search for the point index closest to [timestampMs]. */
    fun findNearestIndex(points: List<GraphPoint>, timestampMs: Long): Int {
        if (points.isEmpty()) return -1
        var lo = 0
        var hi = points.lastIndex
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (points[mid].timestampMs < timestampMs) lo = mid + 1 else hi = mid
        }
        if (lo > 0) {
            val prevDiff = kotlin.math.abs(points[lo - 1].timestampMs - timestampMs)
            val currDiff = kotlin.math.abs(points[lo].timestampMs - timestampMs)
            if (prevDiff < currDiff) return lo - 1
        }
        return lo
    }
}
