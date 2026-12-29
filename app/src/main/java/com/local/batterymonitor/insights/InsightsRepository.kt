package com.local.batterymonitor.insights

import android.content.Context
import com.local.batterymonitor.data.AppPreferences
import com.local.batterymonitor.data.BatteryDatabase
import com.local.batterymonitor.data.BatteryReadingRaw
import com.local.batterymonitor.data.ForecastHistoryEntity
import com.local.batterymonitor.data.RetentionManager
import com.local.batterymonitor.usage.AppClassifier
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

class InsightsRepository(context: Context) {
    private val appContext = context.applicationContext
    private val db = BatteryDatabase.getInstance(appContext)
    private val batteryDao = db.batteryDao()
    private val summaryDao = db.summaryDao()
    private val forecastDao = db.forecastHistoryDao()
    private val prefs = AppPreferences(appContext)
    private val classifier = AppClassifier(appContext)

    suspend fun computeInsights(
        forecastHoursAhead: Int = 9,
        nowMs: Long = System.currentTimeMillis()
    ): InsightsUiState {
        val todayStart = RetentionManager.dayStartFor(nowMs)
        val sevenDaysAgo = todayStart - 7L * DAY_MS
        val rawRows = batteryDao.getRawInRange(sevenDaysAgo, nowMs)
        val dailySummaries = summaryDao.getDailyInRange(todayStart - 30L * DAY_MS, todayStart - 1L)
        val hourlySummaries = summaryDao.getHourlyInRange(todayStart - 30L * DAY_MS, nowMs)

        val todayRows = rawRows.filter { it.timestampMs >= todayStart }
        val latest = rawRows.lastOrNull()
        val currentBatteryTempC = latest?.temperatureC

        // Resolve any past due forecast predictions
        resolvePendingPredictions(nowMs, rawRows)

        // Distinct recorded days
        val rawDayStarts = rawRows.map { RetentionManager.dayStartFor(it.timestampMs) }.toSet()
        val summaryDayStarts = dailySummaries.map { it.dayStartMs }.toSet()
        val allDays = (rawDayStarts + summaryDayStarts).sorted()
        val daysRecorded = allDays.size

        // Group raw rows by day for 7-day baseline comparisons
        val rowsByDay = rawRows.groupBy { RetentionManager.dayStartFor(it.timestampMs) }
        val priorDayKeys = rowsByDay.keys.filter { it < todayStart }.sorted()

        val todayMetrics = summarizeSlice(todayRows)
        val elapsedTodayMs = (nowMs - todayStart).coerceAtLeast(HOUR_MS)

        // Baseline average over prior recorded days (same elapsed window or full day scaled)
        val avgPriorDrainPct = priorDayKeys.mapNotNull { day ->
            val dRows = rowsByDay[day].orEmpty()
            val windowEnd = day + elapsedTodayMs
            val slice = dRows.filter { it.timestampMs <= windowEnd }
            if (slice.size < 2) null else summarizeSlice(slice).totalDropPct
        }.takeIf { it.isNotEmpty() }?.average()?.toFloat()

        val avgPriorScreenOnMs = priorDayKeys.mapNotNull { day ->
            val dRows = rowsByDay[day].orEmpty()
            val slice = dRows.filter { it.timestampMs <= day + elapsedTodayMs }
            if (slice.size < 2) null else summarizeSlice(slice).screenOnMs.toDouble()
        }.takeIf { it.isNotEmpty() }?.average()?.toLong()

        val avgPriorScreenOffPct = priorDayKeys.mapNotNull { day ->
            val dRows = rowsByDay[day].orEmpty()
            val slice = dRows.filter { it.timestampMs <= day + elapsedTodayMs }
            if (slice.size < 2) null else summarizeSlice(slice).screenOffDropPct.toDouble()
        }.takeIf { it.isNotEmpty() }?.average()?.toFloat()

        // Daily story
        val (storyHeadline, storyDetail, storyHighlightPct) = buildDailyStory(
            todayMetrics = todayMetrics,
            avgPriorDrainPct = avgPriorDrainPct,
            avgPriorScreenOnMs = avgPriorScreenOnMs,
            todayRows = todayRows
        )

        // Why did it drain bars
        val drainBars = buildDrainBars(
            todayRows = todayRows,
            priorRowsByDay = priorDayKeys.associateWith { rowsByDay[it].orEmpty() },
            elapsedTodayMs = elapsedTodayMs,
            todayMetrics = todayMetrics,
            avgPriorScreenOnMs = avgPriorScreenOnMs,
            avgPriorScreenOffPct = avgPriorScreenOffPct
        )

        // Same time yesterday
        val yesterdayStart = todayStart - DAY_MS
        val sameTimeYestMs = nowMs - DAY_MS
        val yestRows = rowsByDay[yesterdayStart].orEmpty()
        val yestAtSameTime = yestRows.minByOrNull { abs(it.timestampMs - sameTimeYestMs) }
            ?.takeIf { abs(it.timestampMs - sameTimeYestMs) <= 2L * HOUR_MS }
        val yestScreenTimeMs = summarizeSlice(yestRows.filter { it.timestampMs <= sameTimeYestMs }).screenOnMs
        val sameTimeYesterday = SameTimeYesterday(
            currentPercent = latest?.batteryPercent,
            yesterdayPercent = yestAtSameTime?.batteryPercent,
            currentScreenTimeMs = todayMetrics.screenOnMs,
            yesterdayScreenTimeMs = yestScreenTimeMs,
            currentTempC = currentBatteryTempC,
            yesterdayTempC = yestAtSameTime?.temperatureC
        )

        // Habit Score (last 7 days or available raw rows)
        val habitScore = computeHabitScore(todayRows.ifEmpty { rawRows })

        // Heat Map (12 two-hour blocks across today)
        val (heatMapBlocks, oftenWarmerDuring, peakTempC, peakTempTimeMs) = buildHeatMap(todayStart, nowMs, todayRows)

        // Routine (usual plug-in time, start %, end %, avg duration)
        val routine = computeRoutine(rawRows)

        // Offline Forecast (requires >= 7 distinct days of data)
        val forecast = buildOfflineForecast(
            daysRecorded = daysRecorded,
            currentPercent = latest?.batteryPercent,
            nowMs = nowMs,
            forecastHoursAhead = forecastHoursAhead,
            rawRows = rawRows,
            hourlySummariesEmpty = hourlySummaries.isEmpty(),
            hourlyDrainByHour = hourlySummaries.groupBy {
                Calendar.getInstance().apply { timeInMillis = it.hourStartMs }.get(Calendar.HOUR_OF_DAY)
            }.mapValues { (_, list) ->
                list.mapNotNull { h ->
                    val hrs = h.coveredMs / 3_600_000f
                    if (hrs > 0.2f && h.estimatedDrainMah > 0f) (h.estimatedDrainMah / 5000f * 100f) / hrs else null
                }.average().toFloat()
            }
        )

        return InsightsUiState(
            isLoading = false,
            updatedAtMs = nowMs,
            storyHeadline = storyHeadline,
            storyDetail = storyDetail,
            storyHighlightPercent = storyHighlightPct,
            forecast = forecast,
            selectedForecastHoursAhead = forecastHoursAhead,
            sameTimeYesterday = sameTimeYesterday,
            habitScore = habitScore,
            drainBars = drainBars,
            heatMapBlocks = heatMapBlocks,
            oftenWarmerDuring = oftenWarmerDuring,
            peakTempC = peakTempC,
            peakTempTimeMs = peakTempTimeMs,
            routine = routine,
            currentBatteryTempC = currentBatteryTempC,
            weather = WeatherClient.loadCached(prefs)
        )
    }

    private data class SliceMetrics(
        val totalDropPct: Float = 0f,
        val screenOnMs: Long = 0L,
        val screenOffMs: Long = 0L,
        val screenOffDropPct: Float = 0f,
        val peakHour: Int? = null,
        val appTimeMs: Map<String, Long> = emptyMap()
    )

    private fun summarizeSlice(rows: List<BatteryReadingRaw>): SliceMetrics {
        if (rows.size < 2) return SliceMetrics()
        var totalDrop = 0f
        var onMs = 0L
        var offMs = 0L
        var offDrop = 0f
        val dropByHour = FloatArray(24)
        val appTime = mutableMapOf<String, Long>()
        val cal = Calendar.getInstance()

        for (i in 1 until rows.size) {
            val prev = rows[i - 1]
            val curr = rows[i]
            val dt = curr.timestampMs - prev.timestampMs
            if (dt <= 0L) continue
            val maxGap = if (prev.isScreenOn) 180_000L else DAY_MS
            if (dt > maxGap) continue

            if (!prev.isCharging && !curr.isCharging) {
                val drop = (prev.batteryPercent - curr.batteryPercent).coerceAtLeast(0).toFloat()
                totalDrop += drop
                cal.timeInMillis = prev.timestampMs
                dropByHour[cal.get(Calendar.HOUR_OF_DAY)] += drop
                if (prev.isScreenOn) {
                    onMs += dt
                    prev.foregroundApp?.let { pkg -> appTime[pkg] = (appTime[pkg] ?: 0L) + dt }
                } else {
                    offMs += dt
                    offDrop += drop
                }
            }
        }
        val peakHr = dropByHour.indices.maxByOrNull { dropByHour[it] }?.takeIf { dropByHour[it] >= 2f }
        return SliceMetrics(totalDrop, onMs, offMs, offDrop, peakHr, appTime)
    }

    private fun buildDailyStory(
        todayMetrics: SliceMetrics,
        avgPriorDrainPct: Float?,
        avgPriorScreenOnMs: Long?,
        todayRows: List<BatteryReadingRaw>
    ): Triple<String, String, Int?> {
        if (todayRows.size < 2) {
            return Triple(
                "Gathering today's battery story…",
                "Keep recording so Insights can compare today with your usual day.",
                null
            )
        }
        val peakText = todayMetrics.peakHour?.let { hr ->
            val endHr = (hr + 2) % 24
            "Mostly ${formatHourShort(hr)}–${formatHourShort(endHr)}."
        } ?: "Drain has been steady so far."

        return if (avgPriorDrainPct != null && avgPriorDrainPct > 2f) {
            val diffPct = (((todayMetrics.totalDropPct - avgPriorDrainPct) / avgPriorDrainPct) * 100f).roundToInt()
            val absDiff = abs(diffPct)
            when {
                absDiff < 5 -> Triple(
                    "Right on your usual pace today.",
                    peakText,
                    0
                )
                diffPct > 0 -> Triple(
                    "You used $absDiff% more battery than usual.",
                    peakText,
                    diffPct
                )
                else -> Triple(
                    "You used $absDiff% less battery than usual.",
                    peakText,
                    diffPct
                )
            }
        } else {
            val used = todayMetrics.totalDropPct.roundToInt()
            val onMin = (todayMetrics.screenOnMs / 60_000L).toInt()
            val detail = if (avgPriorScreenOnMs != null) {
                val deltaMin = ((todayMetrics.screenOnMs - avgPriorScreenOnMs) / 60_000L).toInt()
                if (deltaMin > 5) "Screen on ${deltaMin} min longer than usual." else peakText
            } else {
                "Screen on ${onMin}m so far · $peakText"
            }
            Triple(
                "Used $used% battery so far today.",
                detail,
                null
            )
        }
    }

    private fun buildDrainBars(
        todayRows: List<BatteryReadingRaw>,
        priorRowsByDay: Map<Long, List<BatteryReadingRaw>>,
        elapsedTodayMs: Long,
        todayMetrics: SliceMetrics,
        avgPriorScreenOnMs: Long?,
        avgPriorScreenOffPct: Float?
    ): List<DrainComparisonBar> {
        val bars = mutableListOf<DrainComparisonBar>()

        // Top app delta vs prior average
        if (todayMetrics.appTimeMs.isNotEmpty()) {
            val avgAppByPkg = mutableMapOf<String, MutableList<Long>>()
            priorRowsByDay.forEach { (dayStart, rows) ->
                val slice = summarizeSlice(rows.filter { it.timestampMs <= dayStart + elapsedTodayMs })
                slice.appTimeMs.forEach { (pkg, t) -> avgAppByPkg.getOrPut(pkg) { mutableListOf() }.add(t) }
            }
            val topApp = todayMetrics.appTimeMs.entries.maxByOrNull { it.value }
            if (topApp != null) {
                val label = runCatching { classifier.resolve(topApp.key).label }.getOrDefault(topApp.key)
                val priorAvg = avgAppByPkg[topApp.key]?.average()?.toLong() ?: 0L
                val deltaMin = ((topApp.value - priorAvg) / 60_000L).toInt()
                val ratio = ((topApp.value / 60_000f) / 120f).coerceIn(0.1f, 1f)
                bars.add(
                    DrainComparisonBar(
                        label = if (deltaMin > 0 && priorAvg > 0L) "$label +${deltaMin} min" else "$label · ${topApp.value / 60_000L}m",
                        deltaText = if (deltaMin > 0 && priorAvg > 0L) "+${(deltaMin / 6).coerceAtLeast(1)}%" else "${topApp.value / 60_000L}m",
                        ratio = ratio,
                        isHigher = deltaMin >= 0
                    )
                )
            }
        }

        // Screen-on time bar
        val onMinToday = (todayMetrics.screenOnMs / 60_000L).toInt()
        val onDeltaMin = avgPriorScreenOnMs?.let { ((todayMetrics.screenOnMs - it) / 60_000L).toInt() }
        bars.add(
            DrainComparisonBar(
                label = when {
                    onDeltaMin != null && onDeltaMin > 5 -> "Screen on longer"
                    onDeltaMin != null && onDeltaMin < -5 -> "Screen on shorter"
                    else -> "Screen on time"
                },
                deltaText = if (onDeltaMin != null) {
                    val s = if (onDeltaMin >= 0) "+" else ""
                    "$s${onDeltaMin}m"
                } else {
                    "${onMinToday}m"
                },
                ratio = (onMinToday / 240f).coerceIn(0.08f, 1f),
                isHigher = (onDeltaMin ?: 0) >= 0
            )
        )

        // Screen-off drain bar
        val offDropToday = todayMetrics.screenOffDropPct.roundToInt()
        val offDelta = avgPriorScreenOffPct?.let { (todayMetrics.screenOffDropPct - it).roundToInt() }
        bars.add(
            DrainComparisonBar(
                label = "Screen-off drain",
                deltaText = if (offDelta != null) {
                    val s = if (offDelta >= 0) "+" else ""
                    "$s$offDelta%"
                } else {
                    "$offDropToday%"
                },
                ratio = (offDropToday / 25f).coerceIn(0.08f, 1f),
                isHigher = (offDelta ?: 0) >= 0
            )
        )

        return if (todayRows.size < 2) emptyList() else bars
    }

    private fun computeHabitScore(rows: List<BatteryReadingRaw>): HabitScoreBreakdown {
        var dropsBelow15 = 0
        var armed15 = true
        var timeAt100Ms = 0L
        var hotChargingMs = 0L

        for (i in 1 until rows.size) {
            val prev = rows[i - 1]
            val curr = rows[i]
            val dt = curr.timestampMs - prev.timestampMs
            if (dt <= 0L || dt > HOUR_MS) continue

            if (!curr.isCharging && curr.batteryPercent < 15 && armed15) {
                dropsBelow15++
                armed15 = false
            } else if (curr.batteryPercent >= 20) {
                armed15 = true
            }

            if (prev.isCharging && prev.batteryPercent >= 100) {
                timeAt100Ms += dt
            }
            if (prev.isCharging && prev.temperatureC >= 40f) {
                hotChargingMs += dt
            }
        }

        val timeAt100Min = timeAt100Ms / 60_000L
        val hotChargeMin = hotChargingMs / 60_000L

        val pen15 = (dropsBelow15 * 10).coerceAtMost(35)
        val pen100 = ((timeAt100Min / 30L).toInt() * 5).coerceAtMost(30)
        val penHot = ((hotChargeMin / 10L).toInt() * 8).coerceAtMost(35)
        val score = (100 - pen15 - pen100 - penHot).coerceIn(0, 100)

        val label = when {
            score >= 85 -> "Great"
            score >= 70 -> "Good"
            score >= 50 -> "Fair"
            else -> "Needs care"
        }
        val tip = when {
            penHot >= pen100 && penHot >= pen15 && penHot > 0 -> "Avoid heavy use while charging to keep it cooler."
            pen100 >= pen15 && pen100 > 0 -> "Unplug near 80–85% instead of sitting at 100%."
            pen15 > 0 -> "Try plugging in before dropping below 15%."
            else -> "Keep unplugging near 80–85%."
        }

        return HabitScoreBreakdown(
            score = score,
            label = label,
            tip = tip,
            dropsBelow15Count = dropsBelow15,
            dropsBelow15Penalty = pen15,
            timeAt100Minutes = timeAt100Min,
            timeAt100Penalty = pen100,
            hotChargingMinutes = hotChargeMin,
            hotChargingPenalty = penHot
        )
    }

    private data class HeatMapResult(
        val blocks: List<HeatMapBlock>,
        val oftenWarmerDuring: String,
        val peakTempC: Float?,
        val peakTempTimeMs: Long?
    )

    private fun buildHeatMap(todayStart: Long, nowMs: Long, todayRows: List<BatteryReadingRaw>): HeatMapResult {
        val blocks = (0 until 12).map { idx ->
            val start = todayStart + idx * 2L * HOUR_MS
            val end = start + 2L * HOUR_MS
            val slice = todayRows.filter { it.timestampMs in start until end }
            if (slice.isEmpty() || start > nowMs) {
                HeatMapBlock(idx, start, end, null, null, "No data", null, null, false)
            } else {
                val avgT = slice.map { it.temperatureC }.average().toFloat()
                val maxT = slice.maxOf { it.temperatureC }
                val domRow = slice.groupingBy {
                    when {
                        it.isCharging && it.chargerType == "Wireless" -> "Wireless charging"
                        it.isCharging -> "Wired charging"
                        it.isScreenOn -> "Screen on"
                        else -> "Screen off"
                    }
                }.eachCount().maxByOrNull { it.value }?.key ?: "Discharging"
                val topPkg = slice.mapNotNull { it.foregroundApp }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
                val topLabel = topPkg?.let { runCatching { classifier.resolve(it).label }.getOrDefault(it) }
                HeatMapBlock(
                    index = idx,
                    startMs = start,
                    endMs = end,
                    avgTempC = avgT,
                    maxTempC = maxT,
                    dominantState = domRow,
                    chargerType = slice.firstOrNull { it.chargerType != null }?.chargerType,
                    topAppName = topLabel,
                    hasData = true
                )
            }
        }

        // Compare average temp across conditions (say "often warmer during", never "caused by")
        val conditionAvgs = mapOf(
            "Wired charging" to todayRows.filter { it.isCharging && it.chargerType != "Wireless" }.map { it.temperatureC },
            "Wireless charging" to todayRows.filter { it.isCharging && it.chargerType == "Wireless" }.map { it.temperatureC },
            "Screen on" to todayRows.filter { !it.isCharging && it.isScreenOn }.map { it.temperatureC },
            "Screen off" to todayRows.filter { !it.isCharging && !it.isScreenOn }.map { it.temperatureC }
        ).filterValues { it.size >= 3 }.mapValues { it.value.average() }

        val warmest = conditionAvgs.maxByOrNull { it.value }?.key ?: "Not enough data"
        val peakRow = todayRows.maxByOrNull { it.temperatureC }

        return HeatMapResult(
            blocks = blocks,
            oftenWarmerDuring = warmest,
            peakTempC = peakRow?.temperatureC,
            peakTempTimeMs = peakRow?.timestampMs
        )
    }

    private fun computeRoutine(rows: List<BatteryReadingRaw>): RoutineSummary {
        data class Session(val startMs: Long, val endMs: Long, val startPct: Int, val endPct: Int)
        val sessions = mutableListOf<Session>()
        var inCharge = false
        var sStart = 0L
        var sEnd = 0L
        var sPct = 0
        var ePct = 0

        for (r in rows) {
            if (r.isCharging) {
                if (!inCharge) {
                    inCharge = true
                    sStart = r.timestampMs
                    sPct = r.batteryPercent
                }
                sEnd = r.timestampMs
                ePct = r.batteryPercent
            } else if (inCharge) {
                if (sEnd - sStart >= 5L * 60_000L && ePct > sPct) {
                    sessions.add(Session(sStart, sEnd, sPct, ePct))
                }
                inCharge = false
            }
        }
        if (sessions.isEmpty()) return RoutineSummary(null, null, null, null, 0)

        val cal = Calendar.getInstance()
        val avgPlugInMsOfDay = sessions.map {
            cal.timeInMillis = it.startMs
            (cal.get(Calendar.HOUR_OF_DAY) * 60L + cal.get(Calendar.MINUTE)) * 60_000L
        }.average().toLong()

        return RoutineSummary(
            usualPlugInTimeMsOfDay = avgPlugInMsOfDay,
            avgStartPercent = sessions.map { it.startPct }.average().roundToInt(),
            avgEndPercent = sessions.map { it.endPct }.average().roundToInt(),
            avgDurationMs = sessions.map { it.endMs - it.startMs }.average().toLong(),
            sessionCount = sessions.size
        )
    }

    private suspend fun buildOfflineForecast(
        daysRecorded: Int,
        currentPercent: Int?,
        nowMs: Long,
        forecastHoursAhead: Int,
        rawRows: List<BatteryReadingRaw>,
        hourlySummariesEmpty: Boolean,
        hourlyDrainByHour: Map<Int, Float>
    ): BatteryForecast {
        val targetTimeMs = nowMs + forecastHoursAhead * HOUR_MS
        val resolved = forecastDao.getResolvedRecent()
        val mae = if (resolved.isNotEmpty()) {
            resolved.map { abs(it.predictedPercent - (it.actualPercent ?: it.predictedPercent)).toFloat() }
                .average().toFloat()
        } else null

        // Build historical 8-hour curve from real raw rows
        val histStart = nowMs - 8L * HOUR_MS
        val histPoints = rawRows
            .filter { it.timestampMs >= histStart }
            .chunked(maxOf(1, rawRows.size / 24))
            .map { chunk ->
                val r = chunk.last()
                ForecastPoint(r.timestampMs, r.batteryPercent.toFloat(), r.batteryPercent.toFloat(), r.batteryPercent.toFloat(), true)
            }

        if (daysRecorded < 7 || currentPercent == null) {
            return BatteryForecast(
                hasEnoughData = false,
                daysRecorded = daysRecorded,
                currentPercent = currentPercent,
                timeTo15Ms = null,
                timeTo15LowMs = null,
                timeTo15HighMs = null,
                targetTimeMs = targetTimeMs,
                predictedAtTargetLow = null,
                predictedAtTargetHigh = null,
                accuracyMeanErrorPct = mae,
                resolvedPredictionCount = resolved.size,
                curvePoints = histPoints
            )
        }

        // Exponentially recency-weighted hourly drain rates (%/h)
        val weightedSum = FloatArray(24)
        val weightTotal = FloatArray(24)
        val cal = Calendar.getInstance()
        val nowIsWeekend = isWeekend(nowMs, cal)

        for (i in 1 until rawRows.size) {
            val prev = rawRows[i - 1]
            val curr = rawRows[i]
            val dt = curr.timestampMs - prev.timestampMs
            if (dt <= 0L || dt > HOUR_MS || prev.isCharging || curr.isCharging) continue
            val drop = (prev.batteryPercent - curr.batteryPercent).coerceAtLeast(0).toFloat()
            val ageDays = ((nowMs - prev.timestampMs).coerceAtLeast(0L)) / DAY_MS.toFloat()
            val recencyWeight = exp(-ageDays / 4f)
            val weekendMatch = if (isWeekend(prev.timestampMs, cal) == nowIsWeekend) 1.3f else 0.7f
            val w = recencyWeight * weekendMatch
            cal.timeInMillis = prev.timestampMs
            val hr = cal.get(Calendar.HOUR_OF_DAY)
            val hrs = dt / 3_600_000f
            if (hrs > 0f) {
                weightedSum[hr] += (drop / hrs) * w
                weightTotal[hr] += w
            }
        }

        val overallRate = if (weightTotal.sum() > 0f) {
            (weightedSum.sum() / weightTotal.sum()).coerceIn(1.5f, 18f)
        } else 5f

        val rateByHour = FloatArray(24) { hr ->
            val rawRate = if (weightTotal[hr] > 0.1f) weightedSum[hr] / weightTotal[hr] else null
            val sumRate = if (!hourlySummariesEmpty) hourlyDrainByHour[hr] else null
            (rawRate ?: sumRate ?: overallRate).coerceIn(0.8f, 22f)
        }

        // Project forward hour-by-hour up to 36h
        var pct = currentPercent.toFloat()
        var lowPct = currentPercent.toFloat()
        var highPct = currentPercent.toFloat()
        var t15Mid: Long? = null
        var t15Low: Long? = null
        var t15High: Long? = null
        var targetLow: Int? = null
        var targetHigh: Int? = null

        val projPoints = mutableListOf(ForecastPoint(nowMs, pct, pct, pct, false))
        for (h in 1..36) {
            val ts = nowMs + h * HOUR_MS
            cal.timeInMillis = ts
            val rate = rateByHour[cal.get(Calendar.HOUR_OF_DAY)]
            val spread = (rate * 0.22f).coerceAtLeast(0.6f)
            pct = (pct - rate).coerceAtLeast(0f)
            lowPct = (lowPct - (rate + spread)).coerceAtLeast(0f)
            highPct = (highPct - (rate - spread).coerceAtLeast(0.4f)).coerceAtLeast(0f)
            projPoints.add(ForecastPoint(ts, pct, lowPct, highPct, false))

            if (t15Low == null && lowPct <= 15f) t15Low = ts
            if (t15Mid == null && pct <= 15f) t15Mid = ts
            if (t15High == null && highPct <= 15f) t15High = ts

            if (h == forecastHoursAhead) {
                targetLow = lowPct.roundToInt()
                targetHigh = highPct.roundToInt()
            }
        }

        // Persist one forecast snapshot per hour so we can measure past accuracy later
        val latestPred = forecastDao.getLatestActivePrediction(nowMs)
        if (latestPred == null || nowMs - latestPred.predictedAtMs >= HOUR_MS) {
            if (targetLow != null && targetHigh != null) {
                forecastDao.insert(
                    ForecastHistoryEntity(
                        predictedAtMs = nowMs,
                        targetTimeMs = targetTimeMs,
                        predictedPercent = (targetLow + targetHigh) / 2,
                        rangeLow = targetLow,
                        rangeHigh = targetHigh
                    )
                )
            }
        }

        return BatteryForecast(
            hasEnoughData = true,
            daysRecorded = daysRecorded,
            currentPercent = currentPercent,
            timeTo15Ms = t15Mid,
            timeTo15LowMs = t15Low,
            timeTo15HighMs = t15High,
            targetTimeMs = targetTimeMs,
            predictedAtTargetLow = targetLow,
            predictedAtTargetHigh = targetHigh,
            accuracyMeanErrorPct = mae,
            resolvedPredictionCount = resolved.size,
            curvePoints = histPoints + projPoints.take(18)
        )
    }

    private suspend fun resolvePendingPredictions(nowMs: Long, recentRows: List<BatteryReadingRaw>) {
        if (recentRows.isEmpty()) return
        val pending = forecastDao.getPendingToResolve(nowMs)
        for (p in pending) {
            val match = recentRows.minByOrNull { abs(it.timestampMs - p.targetTimeMs) }
            if (match != null && abs(match.timestampMs - p.targetTimeMs) <= 30L * 60_000L) {
                forecastDao.resolvePrediction(p.id, match.batteryPercent)
            }
        }
    }

    private fun isWeekend(ts: Long, cal: Calendar): Boolean {
        cal.timeInMillis = ts
        val d = cal.get(Calendar.DAY_OF_WEEK)
        return d == Calendar.SATURDAY || d == Calendar.SUNDAY
    }

    private fun formatHourShort(hour24: Int): String {
        val h = if (hour24 % 12 == 0) 12 else hour24 % 12
        val suffix = if (hour24 < 12) "am" else "pm"
        return String.format(Locale.US, "%d %s", h, suffix)
    }

    companion object {
        private const val HOUR_MS = 60L * 60L * 1_000L
        private const val DAY_MS = 24L * HOUR_MS
    }
}
