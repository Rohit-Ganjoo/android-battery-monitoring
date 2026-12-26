package com.local.batterymonitor.reports

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import com.local.batterymonitor.data.AppPreferences
import com.local.batterymonitor.data.BatteryDatabase
import com.local.batterymonitor.data.BatteryReadingRaw
import com.local.batterymonitor.usage.AppClassifier
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

class ReportBuilder(context: Context) {
    private val appContext = context.applicationContext
    private val db = BatteryDatabase.getInstance(appContext)
    private val batteryDao = db.batteryDao()
    private val summaryDao = db.summaryDao()
    private val categoryDao = db.appCategoryDao()
    private val prefs = AppPreferences(appContext)
    private val classifier = AppClassifier(appContext)

    suspend fun buildReport(
        periodType: ReportPeriodType,
        startMs: Long,
        endMs: Long
    ): BatteryReportData {
        val rawRows = batteryDao.getRawInRange(startMs, endMs)
        val dailySummaries = summaryDao.getDailyInRange(startMs - 86_400_000L, endMs)
        val periodSpanMs = (endMs - startMs).coerceAtLeast(1L)
        val fallbackFcc = prefs.measuredFullCapacityMah.takeIf { it > 500f } ?: 5000f

        val categories = categoryDao.getCategories().associateBy { it.id }
        val overrides = categoryDao.getOverrides().associate { it.packageName to it.categoryId }

        val periodTitle = formatPeriodTitle(periodType, startMs, endMs)

        // Health snapshot (never invent values)
        val intent = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val healthStatus = when (intent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over voltage"
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
            else -> "Unknown"
        }
        val cycleCount = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            intent?.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1)?.takeIf { it > 0 }
        } else null
        val designMah = readDesignCapacityMah()
        val measuredFcc = if (prefs.measuredFullCapacityGainPercent >= 40 && prefs.measuredFullCapacityMah > 0f) {
            prefs.measuredFullCapacityMah
        } else null
        val healthPct = if (measuredFcc != null && designMah != null && designMah > 0f) {
            ((measuredFcc / designMah) * 100f).coerceIn(1f, 100f)
        } else null

        if (rawRows.size < 2 && dailySummaries.isEmpty()) {
            return emptyReport(
                periodType, periodTitle, startMs, endMs,
                healthStatus, healthPct, measuredFcc, designMah, cycleCount
            )
        }

        // Core pass over raw rows (if available)
        var coveredMs = 0L
        var screenOnMs = 0L
        var screenOffMs = 0L
        var screenOnDrop = 0f
        var screenOffDrop = 0f
        var totalDrainMah = 0f
        var over40Ms = 0L

        var chargesAbove95 = 0
        var armed95 = true
        var below15 = 0
        var armed15 = true
        var overcharged = 0
        var at100StartMs: Long? = null
        var overchargeCounted = false

        var lastChargeEndMs: Long? = null
        var longestBetween: Long? = null

        val sessions = mutableListOf<ChargingSessionReportRow>()
        var sessStart: BatteryReadingRaw? = null
        var sessEnd: BatteryReadingRaw? = null
        var sessPowerSum = 0.0
        var sessPowerCnt = 0
        var sessPeakW = 0f
        var sessMaxTemp = 0f
        var sessOvercharged = false
        var sessChargerType = "Unknown"

        val hourlyDrainMah = FloatArray(24)
        val cal = Calendar.getInstance()

        data class AppAcc(var timeMs: Long = 0L, var drainMah: Float = 0f)
        val appAccum = mutableMapOf<String, AppAcc>()

        val onMaxGap = (prefs.screenOnIntervalSec.coerceIn(1, 60) * 1000L * 3.5f).toLong().coerceAtLeast(15_000L)

        for (i in 1 until rawRows.size) {
            val prev = rawRows[i - 1]
            val curr = rawRows[i]
            val dt = curr.timestampMs - prev.timestampMs
            if (dt <= 0L) continue

            val validGap = if (prev.isScreenOn) dt <= onMaxGap else dt <= 24L * 3_600_000L
            if (!validGap) continue

            coveredMs += dt
            if (prev.temperatureC > 40f) over40Ms += dt

            // Hysteresis events (counted once per crossing)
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
                if (!overchargeCounted && curr.timestampMs - at100StartMs >= 30L * 60_000L) {
                    overcharged++
                    overchargeCounted = true
                    sessOvercharged = true
                }
            } else {
                at100StartMs = null
                overchargeCounted = false
            }

            // Track charging sessions
            if (curr.isCharging) {
                if (sessStart == null) {
                    sessStart = curr
                    sessEnd = curr
                    sessPowerSum = 0.0
                    sessPowerCnt = 0
                    sessPeakW = 0f
                    sessMaxTemp = curr.temperatureC
                    sessOvercharged = false
                    sessChargerType = curr.chargerType ?: "Unknown"
                } else {
                    sessEnd = curr
                    if (curr.chargerType != null) sessChargerType = curr.chargerType
                    if (curr.temperatureC > sessMaxTemp) sessMaxTemp = curr.temperatureC
                }
                val pw = curr.currentMa?.let { (it * curr.voltageMv) / 1_000_000f }?.takeIf { it > 0f }
                if (pw != null) {
                    sessPowerSum += pw.toDouble()
                    sessPowerCnt++
                    if (pw > sessPeakW) sessPeakW = pw
                }
                if (lastChargeEndMs != null && !prev.isCharging) {
                    val gap = curr.timestampMs - lastChargeEndMs
                    if (gap > 0L && (longestBetween == null || gap > longestBetween)) longestBetween = gap
                }
            } else {
                if (sessStart != null && sessEnd != null) {
                    val dur = sessEnd.timestampMs - sessStart.timestampMs
                    val gain = sessEnd.batteryPercent - sessStart.startSafePercent()
                    if (dur >= 60_000L && gain >= 1) {
                        sessions.add(
                            ChargingSessionReportRow(
                                startMs = sessStart.timestampMs,
                                endMs = sessEnd.timestampMs,
                                chargerType = sessChargerType,
                                startPercent = sessStart.batteryPercent,
                                endPercent = sessEnd.batteryPercent,
                                avgPowerW = if (sessPowerCnt > 0) (sessPowerSum / sessPowerCnt).toFloat() else null,
                                peakPowerW = sessPeakW.takeIf { it > 0f },
                                maxTempC = sessMaxTemp,
                                wasOvercharged = sessOvercharged
                            )
                        )
                    }
                    lastChargeEndMs = sessEnd.timestampMs
                    sessStart = null
                    sessEnd = null
                }

                // Discharging stats
                val dropPct = (prev.batteryPercent - curr.batteryPercent).coerceAtLeast(0).toFloat()
                val drainMah = if ((prev.isScreenOn || dt <= 150_000L) && prev.currentMa != null && curr.currentMa != null) {
                    ((abs(minOf(prev.currentMa, 0f)) + abs(minOf(curr.currentMa, 0f))) / 2f) * (dt / 3_600_000f)
                } else {
                    (dropPct / 100f) * fallbackFcc
                }
                totalDrainMah += drainMah

                cal.timeInMillis = prev.timestampMs
                hourlyDrainMah[cal.get(Calendar.HOUR_OF_DAY)] += drainMah

                if (prev.isScreenOn) {
                    screenOnMs += dt
                    screenOnDrop += dropPct
                    val pkg = prev.foregroundApp
                    if (pkg != null) {
                        val acc = appAccum.getOrPut(pkg) { AppAcc() }
                        acc.timeMs += dt
                        acc.drainMah += drainMah
                    }
                } else {
                    screenOffMs += dt
                    screenOffDrop += dropPct
                }
            }
        }

        // Flush ongoing session at end of window
        if (sessStart != null && sessEnd != null) {
            val dur = sessEnd.timestampMs - sessStart.timestampMs
            val gain = sessEnd.batteryPercent - sessStart.batteryPercent
            if (dur >= 60_000L && gain >= 1) {
                sessions.add(
                    ChargingSessionReportRow(
                        startMs = sessStart.timestampMs,
                        endMs = sessEnd.timestampMs,
                        chargerType = sessChargerType,
                        startPercent = sessStart.batteryPercent,
                        endPercent = sessEnd.batteryPercent,
                        avgPowerW = if (sessPowerCnt > 0) (sessPowerSum / sessPowerCnt).toFloat() else null,
                        peakPowerW = sessPeakW.takeIf { it > 0f },
                        maxTempC = sessMaxTemp,
                        wasOvercharged = sessOvercharged
                    )
                )
            }
        }

        // Supplement with permanent daily_summary app usage if raw rows don't cover older days
        if (rawRows.size < 2 && dailySummaries.isNotEmpty()) {
            for (ds in dailySummaries) {
                coveredMs += ds.coveredMs
                screenOnMs += ds.screenOnMs
                screenOffMs += ds.screenOffMs
                totalDrainMah += ds.estimatedDrainMah
                chargesAbove95 += ds.chargesAbove95Count
                overcharged += ds.overchargedCount
                below15 += ds.below15Count
                runCatching {
                    val arr = JSONArray(ds.appUsageJson)
                    for (j in 0 until arr.length()) {
                        val obj = arr.getJSONObject(j)
                        val pkg = obj.getString("pkg")
                        val acc = appAccum.getOrPut(pkg) { AppAcc() }
                        acc.timeMs += obj.getLong("timeMs")
                        acc.drainMah += obj.getDouble("drainMah").toFloat()
                    }
                }
            }
        }

        val wiredSessions = sessions.filter { it.chargerType == "Wired" }
        val wirelessSessions = sessions.filter { it.chargerType == "Wireless" }
        val totalChargeTimeMs = sessions.sumOf { it.durationMs }
        val avgWiredSpeed = wiredSessions.mapNotNull { it.speedPercentPerHour }.takeIf { it.isNotEmpty() }?.average()?.toFloat()
        val avgWirelessSpeed = wirelessSessions.mapNotNull { it.speedPercentPerHour }.takeIf { it.isNotEmpty() }?.average()?.toFloat()

        val chargeCurrents = rawRows.filter { it.isCharging }.mapNotNull { it.currentMa?.takeIf { c -> c > 0f } }
        val dischargeCurrents = rawRows.filter { !it.isCharging }.mapNotNull { it.currentMa?.takeIf { c -> c < 0f }?.let { abs(it) } }
        val voltages = rawRows.map { it.voltageMv / 1000f }
        val temps = rawRows.map { it.temperatureC }

        val onRate = if (screenOnMs >= 5L * 60_000L) screenOnDrop / (screenOnMs / 3_600_000f) else null
        val offRate = if (screenOffMs >= 10L * 60_000L) screenOffDrop / (screenOffMs / 3_600_000f) else null

        val recordedPct = ((coveredMs.toFloat() / periodSpanMs.toFloat()) * 100f).coerceIn(0f, 100f)

        // Build App & Category lists
        val appRows = appAccum.entries
            .map { (pkg, acc) ->
                val info = classifier.resolve(pkg)
                val catId = overrides[pkg] ?: info.autoCategoryId
                val catName = categories[catId]?.name ?: "Other"
                ReportAppRow(
                    label = info.label,
                    categoryName = catName,
                    screenTimeMs = acc.timeMs,
                    estimatedDrainMah = acc.drainMah
                )
            }
            .sortedByDescending { it.estimatedDrainMah }

        val appTotalDrain = appRows.sumOf { it.estimatedDrainMah.toDouble() }.toFloat().coerceAtLeast(1f)
        val catRows = appRows
            .groupBy { it.categoryName }
            .map { (name, list) ->
                val d = list.sumOf { it.estimatedDrainMah.toDouble() }.toFloat()
                ReportCategoryRow(
                    name = name,
                    screenTimeMs = list.sumOf { it.screenTimeMs },
                    estimatedDrainMah = d,
                    sharePercent = (d / appTotalDrain) * 100f
                )
            }
            .sortedByDescending { it.estimatedDrainMah }

        // Line chart decimated to <= 180 points
        val step = (rawRows.size / 180).coerceAtLeast(1)
        val linePoints = rawRows.filterIndexed { idx, _ -> idx % step == 0 || idx == rawRows.lastIndex }
            .map { ReportLinePoint(it.timestampMs, it.batteryPercent.toFloat(), it.isCharging, it.chargerType) }

        // Bar buckets (hourly for Hour/Day, daily for Week/Month)
        val barBuckets = if (periodType == ReportPeriodType.HOUR || periodType == ReportPeriodType.DAY) {
            (0..23).mapNotNull { h ->
                if (hourlyDrainMah[h] <= 0f && periodType == ReportPeriodType.HOUR) null
                else ReportBarBucket(formatHourShort(h), hourlyDrainMah[h], 0L)
            }
        } else {
            val dayFmt = SimpleDateFormat("MMM d", Locale.getDefault())
            rawRows.groupBy { dayStartFor(it.timestampMs) }
                .toSortedMap()
                .map { (dayStart, dayRows) ->
                    val dMah = dayRows.zipWithNext { a, b ->
                        if (!a.isCharging && !b.isCharging) {
                            ((a.batteryPercent - b.batteryPercent).coerceAtLeast(0) / 100f) * fallbackFcc
                        } else 0f
                    }.sum()
                    ReportBarBucket(dayFmt.format(Date(dayStart)), dMah, 0L)
                }
        }

        val maxHeat = hourlyDrainMah.maxOrNull()?.coerceAtLeast(1f) ?: 1f
        val heatmap = FloatArray(24) { h -> (hourlyDrainMah[h] / maxHeat).coerceIn(0f, 1f) }

        // Insights (strictly grounded in recorded data)
        val insights = buildList {
            if (recordedPct < 70f) {
                add(String.format(Locale.US, "Only %.0f%% of this period was recorded. Longer recording improves accuracy.", recordedPct))
            }
            val peakHour = hourlyDrainMah.indices.maxByOrNull { hourlyDrainMah[it] } ?: 0
            if (hourlyDrainMah[peakHour] > 0f) {
                add("Peak drain occurred around ${formatHourShort(peakHour)} (${String.format(Locale.US, "%.0f", hourlyDrainMah[peakHour])} mAh est.).")
            }
            if (overcharged > 0) {
                add("Left plugged in >30 min at 100% $overcharged time(s). Unplugging earlier reduces battery wear.")
            }
            if (over40Ms >= 5L * 60_000L) {
                add("Temperature stayed above 40 °C for ${formatShortDur(over40Ms)}. Avoid heavy gaming while fast charging.")
            }
            if (avgWiredSpeed != null && avgWirelessSpeed != null) {
                add(String.format(Locale.US, "Wired averaged %.1f %%/h vs wireless %.1f %%/h.", avgWiredSpeed, avgWirelessSpeed))
            }
            // Compare with previous equal period only if sufficient data exists
            val prevRows = batteryDao.getRawInRange(startMs - periodSpanMs, startMs - 1L)
            if (prevRows.size >= 30 && rawRows.size >= 30) {
                val prevDrop = prevRows.zipWithNext { a, b ->
                    if (!a.isCharging && !b.isCharging) (a.batteryPercent - b.batteryPercent).coerceAtLeast(0) else 0
                }.sum()
                val curDrop = rawRows.zipWithNext { a, b ->
                    if (!a.isCharging && !b.isCharging) (a.batteryPercent - b.batteryPercent).coerceAtLeast(0) else 0
                }.sum()
                if (prevDrop > 0) {
                    val diff = curDrop - prevDrop
                    val word = if (diff > 0) "more" else if (diff < 0) "less" else "the same"
                    add("Used ${abs(diff)}% $word than the previous ${periodType.label.lowercase()} ($curDrop% vs $prevDrop%).")
                }
            }
            if (isEmpty()) {
                add("Keep monitoring to unlock period-over-period insights and peak-hour trends.")
            }
        }

        val summaryParagraph = buildString {
            append("Recorded ${String.format(Locale.US, "%.0f%%", recordedPct)} of $periodTitle (${rawRows.size} samples). ")
            append("Estimated total discharge was ${String.format(Locale.US, "%.0f", totalDrainMah)} mAh across ")
            append("${formatShortDur(screenOnMs)} screen-on and ${formatShortDur(screenOffMs)} screen-off. ")
            if (sessions.isNotEmpty()) {
                append("${sessions.size} charging session(s) recorded (${wiredSessions.size} wired, ${wirelessSessions.size} wireless).")
            } else {
                append("No completed charging sessions in this period.")
            }
        }

        return BatteryReportData(
            periodType = periodType,
            periodTitle = periodTitle,
            startMs = startMs,
            endMs = endMs,
            recordedPercent = recordedPct,
            sampleCount = rawRows.size,
            summaryParagraph = summaryParagraph,
            chargingSessions = sessions,
            wiredSessionCount = wiredSessions.size,
            wirelessSessionCount = wirelessSessions.size,
            totalChargeTimeMs = totalChargeTimeMs,
            avgWiredSpeedPerHour = avgWiredSpeed,
            avgWirelessSpeedPerHour = avgWirelessSpeed,
            chargesAbove95Count = chargesAbove95,
            overchargedCount = overcharged,
            below15Count = below15,
            screenOnMs = screenOnMs,
            screenOffMs = screenOffMs,
            avgScreenOnDrainPerHour = onRate,
            avgScreenOffDrainPerHour = offRate,
            longestBetweenChargesMs = longestBetween,
            totalEstimatedDrainMah = totalDrainMah,
            avgChargeCurrentMa = chargeCurrents.takeIf { it.isNotEmpty() }?.average()?.toFloat(),
            maxChargeCurrentMa = chargeCurrents.maxOrNull(),
            avgDischargeCurrentMa = dischargeCurrents.takeIf { it.isNotEmpty() }?.average()?.toFloat(),
            maxDischargeCurrentMa = dischargeCurrents.maxOrNull(),
            avgVoltageV = voltages.takeIf { it.isNotEmpty() }?.average()?.toFloat(),
            minVoltageV = voltages.minOrNull(),
            maxVoltageV = voltages.maxOrNull(),
            avgTempC = temps.takeIf { it.isNotEmpty() }?.average()?.toFloat(),
            maxTempC = temps.maxOrNull(),
            timeAbove40CMs = over40Ms,
            healthStatus = healthStatus,
            healthEstimatePercent = healthPct,
            measuredFullMah = measuredFcc,
            designCapacityMah = designMah,
            cycleCount = cycleCount,
            healthTrendNote = if (healthPct != null) "Estimated from ≥40% charge session (capped at 100%)." else "Needs a charging session gaining ≥40%.",
            topApps = appRows.take(10),
            categories = catRows,
            linePoints = linePoints,
            barBuckets = barBuckets,
            hourlyHeatmap = heatmap,
            insights = insights
        )
    }

    private fun BatteryReadingRaw.startSafePercent(): Int = this.batteryPercent

    private fun dayStartFor(ts: Long): Long = Calendar.getInstance().apply {
        timeInMillis = ts
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun formatHourShort(h: Int): String = when {
        h == 0 -> "12a"
        h < 12 -> "${h}a"
        h == 12 -> "12p"
        else -> "${h - 12}p"
    }

    private fun formatShortDur(ms: Long): String {
        val m = (ms / 60_000L).coerceAtLeast(0L)
        val h = m / 60L
        return if (h > 0) "${h}h ${m % 60}m" else "${m}m"
    }

    private fun formatPeriodTitle(type: ReportPeriodType, startMs: Long, endMs: Long): String {
        val dayFmt = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
        val hrFmt = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
        return when (type) {
            ReportPeriodType.HOUR -> "${hrFmt.format(Date(startMs))} – ${SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(endMs))}"
            ReportPeriodType.DAY -> dayFmt.format(Date(startMs))
            ReportPeriodType.WEEK -> "${SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(startMs))} – ${dayFmt.format(Date(endMs))}"
            ReportPeriodType.MONTH -> SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(Date(startMs))
        }
    }

    private fun emptyReport(
        periodType: ReportPeriodType,
        title: String,
        startMs: Long,
        endMs: Long,
        healthStatus: String,
        healthPct: Float?,
        measuredFcc: Float?,
        designMah: Float?,
        cycleCount: Int?
    ) = BatteryReportData(
        periodType = periodType,
        periodTitle = title,
        startMs = startMs,
        endMs = endMs,
        recordedPercent = 0f,
        sampleCount = 0,
        summaryParagraph = "No data recorded for this period.",
        chargingSessions = emptyList(),
        wiredSessionCount = 0,
        wirelessSessionCount = 0,
        totalChargeTimeMs = 0L,
        avgWiredSpeedPerHour = null,
        avgWirelessSpeedPerHour = null,
        chargesAbove95Count = 0,
        overchargedCount = 0,
        below15Count = 0,
        screenOnMs = 0L,
        screenOffMs = 0L,
        avgScreenOnDrainPerHour = null,
        avgScreenOffDrainPerHour = null,
        longestBetweenChargesMs = null,
        totalEstimatedDrainMah = 0f,
        avgChargeCurrentMa = null,
        maxChargeCurrentMa = null,
        avgDischargeCurrentMa = null,
        maxDischargeCurrentMa = null,
        avgVoltageV = null,
        minVoltageV = null,
        maxVoltageV = null,
        avgTempC = null,
        maxTempC = null,
        timeAbove40CMs = 0L,
        healthStatus = healthStatus,
        healthEstimatePercent = healthPct,
        measuredFullMah = measuredFcc,
        designCapacityMah = designMah,
        cycleCount = cycleCount,
        healthTrendNote = if (healthPct != null) "Estimated from ≥40% charge session." else "Needs a charging session gaining ≥40%.",
        topApps = emptyList(),
        categories = emptyList(),
        linePoints = emptyList(),
        barBuckets = emptyList(),
        hourlyHeatmap = FloatArray(24),
        insights = listOf("No data recorded in this period to generate insights.")
    )

    private fun readDesignCapacityMah(): Float? = try {
        val cls = Class.forName("com.android.internal.os.PowerProfile")
        val pp = cls.getConstructor(Context::class.java).newInstance(appContext)
        (cls.getMethod("getBatteryCapacity").invoke(pp) as? Double)?.takeIf { it > 500.0 }?.toFloat()
    } catch (_: Throwable) {
        null
    }
}
