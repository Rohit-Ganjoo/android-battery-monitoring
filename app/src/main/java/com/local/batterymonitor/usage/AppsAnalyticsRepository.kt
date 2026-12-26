package com.local.batterymonitor.usage

import android.content.Context
import android.graphics.drawable.Drawable
import com.local.batterymonitor.data.AppCategoryEntity
import com.local.batterymonitor.data.AppPreferences
import com.local.batterymonitor.data.BatteryDatabase
import com.local.batterymonitor.data.BatteryReadingRaw
import com.local.batterymonitor.data.BuiltInCategories
import kotlin.math.abs

const val SYSTEM_ROLLUP_KEY = "__system__"

data class AppUsageRow(
    val packageName: String,
    val label: String,
    val categoryId: String,
    val isSystemApp: Boolean,
    val isSystemRollup: Boolean,
    val icon: Drawable?,
    val screenTimeMs: Long,
    val estimatedDrainMah: Float,
    val sharePercent: Float,
    val drainPerHourMah: Float,
    val usageSpans: List<Pair<Long, Long>> = emptyList()
)

data class CategoryUsageRow(
    val categoryId: String,
    val categoryName: String,
    val screenTimeMs: Long,
    val estimatedDrainMah: Float,
    val sharePercent: Float,
    val apps: List<AppUsageRow>
)

data class AppsWindowReport(
    val windowStartMs: Long,
    val windowEndMs: Long,
    val hasAnyRecordedData: Boolean,
    val recordedCoveragePercent: Float,
    val totalAppDrainMah: Float,
    val totalScreenTimeMs: Long,
    val screenOffDrainMah: Float,
    val screenOffTimeMs: Long,
    val categories: List<CategoryUsageRow>,
    val allAppRows: List<AppUsageRow>
)

class AppsAnalyticsRepository(context: Context) {
    private val appContext = context.applicationContext
    private val database = BatteryDatabase.getInstance(appContext)
    private val batteryDao = database.batteryDao()
    private val categoryDao = database.appCategoryDao()
    private val prefs = AppPreferences(appContext)
    private val classifier = AppClassifier(appContext)

    suspend fun ensureBuiltInCategoriesSeeded() {
        categoryDao.insertAllIgnore(BuiltInCategories.ALL)
    }

    suspend fun computeWindowReport(
        windowStartMs: Long,
        windowEndMs: Long,
        showSystemApps: Boolean
    ): AppsWindowReport {
        ensureBuiltInCategoriesSeeded()
        val categories = categoryDao.getCategories()
        val categoryMap = categories.associateBy { it.id }
        val overrides = categoryDao.getOverrides().associate { it.packageName to it.categoryId }

        val rows = batteryDao.getRawInRange(windowStartMs, windowEndMs)
        if (rows.size < 2) {
            return AppsWindowReport(
                windowStartMs = windowStartMs,
                windowEndMs = windowEndMs,
                hasAnyRecordedData = false,
                recordedCoveragePercent = 0f,
                totalAppDrainMah = 0f,
                totalScreenTimeMs = 0L,
                screenOffDrainMah = 0f,
                screenOffTimeMs = 0L,
                categories = emptyList(),
                allAppRows = emptyList()
            )
        }

        val onMaxGapMs = (prefs.screenOnIntervalSec.coerceIn(1, 60) * 1000L * 2.5f).toLong().coerceAtLeast(10_000L)
        // Allow deep Doze sleep gaps (up to 24h) for screen-off TIME tracking,
        // but NEVER integrate instantaneous currentMa across gaps > 150s (use real % drop instead).
        val offMaxTimeGapMs = 24L * 60L * 60L * 1000L
        val offMaxCurrentIntegrationGapMs = 150_000L
        val fallbackFccMah = prefs.measuredFullCapacityMah.takeIf { it > 500f } ?: 5000f

        var recordedMs = 0L
        var screenOffMs = 0L
        var screenOffDrainMah = 0f

        data class Accumulator(
            var timeMs: Long = 0L,
            var drainMah: Float = 0f,
            val spans: MutableList<Pair<Long, Long>> = mutableListOf()
        )
        val appAccum = mutableMapOf<String, Accumulator>()

        for (i in 1 until rows.size) {
            val prev = rows[i - 1]
            val curr = rows[i]
            val dt = curr.timestampMs - prev.timestampMs
            if (dt <= 0L) continue

            val maxTimeGap = if (prev.isScreenOn) onMaxGapMs else offMaxTimeGapMs
            if (dt > maxTimeGap) continue // Never invent data across gaps

            recordedMs += dt

            // Exclude charging periods from drain attribution
            if (prev.isCharging || curr.isCharging) continue

            val allowCurrentIntegration = if (prev.isScreenOn) {
                dt <= onMaxGapMs
            } else {
                dt <= offMaxCurrentIntegrationGapMs
            }
            val drainMah = if (allowCurrentIntegration) {
                estimateIntervalDrainMah(prev, curr, dt, fallbackFccMah)
            } else {
                // Deep-sleep interval: use real % drop only, never multiply stale currentMa over Doze sleep!
                val dropPct = (prev.batteryPercent - curr.batteryPercent).coerceAtLeast(0)
                (dropPct / 100f) * fallbackFccMah
            }
            if (prev.isScreenOn) {
                val pkg = prev.foregroundApp ?: continue
                val acc = appAccum.getOrPut(pkg) { Accumulator() }
                acc.timeMs += dt
                acc.drainMah += drainMah
                // Merge contiguous usage spans (allow small gaps <= 2 min between same-app intervals)
                val lastSpan = acc.spans.lastOrNull()
                if (lastSpan != null && prev.timestampMs - lastSpan.second <= 120_000L) {
                    acc.spans[acc.spans.lastIndex] = lastSpan.first to curr.timestampMs
                } else {
                    acc.spans.add(prev.timestampMs to curr.timestampMs)
                }
            } else {
                screenOffMs += dt
                screenOffDrainMah += drainMah
            }
        }

        val spanMs = (windowEndMs - windowStartMs).coerceAtLeast(1L)
        val coveragePct = ((recordedMs.toFloat() / spanMs.toFloat()) * 100f).coerceIn(0f, 100f)

        val resolvedRows = mutableListOf<AppUsageRow>()
        var sysRollupTime = 0L
        var sysRollupDrain = 0f

        for ((pkg, acc) in appAccum) {
            val info = classifier.resolve(pkg)
            val chosenCatId = overrides[pkg]?.takeIf { it in categoryMap } ?: info.autoCategoryId
            val drainPerHr = if (acc.timeMs >= 60_000L) {
                acc.drainMah / (acc.timeMs / 3_600_000f)
            } else {
                0f
            }

            if (!showSystemApps && info.isSystemApp) {
                sysRollupTime += acc.timeMs
                sysRollupDrain += acc.drainMah
            } else {
                resolvedRows.add(
                    AppUsageRow(
                        packageName = pkg,
                        label = info.label,
                        categoryId = chosenCatId,
                        isSystemApp = info.isSystemApp,
                        isSystemRollup = false,
                        icon = info.icon,
                        screenTimeMs = acc.timeMs,
                        estimatedDrainMah = acc.drainMah,
                        sharePercent = 0f,
                        drainPerHourMah = drainPerHr,
                        usageSpans = acc.spans.toList()
                    )
                )
            }
        }

        if (!showSystemApps && (sysRollupTime > 0L || sysRollupDrain > 0f)) {
            resolvedRows.add(
                AppUsageRow(
                    packageName = SYSTEM_ROLLUP_KEY,
                    label = "System",
                    categoryId = BuiltInCategories.OTHER,
                    isSystemApp = true,
                    isSystemRollup = true,
                    icon = null,
                    screenTimeMs = sysRollupTime,
                    estimatedDrainMah = sysRollupDrain,
                    sharePercent = 0f,
                    drainPerHourMah = if (sysRollupTime >= 60_000L) sysRollupDrain / (sysRollupTime / 3_600_000f) else 0f
                )
            )
        }

        val totalDrain = resolvedRows.sumOf { it.estimatedDrainMah.toDouble() }.toFloat()
        val totalTime = resolvedRows.sumOf { it.screenTimeMs }

        val finalAppRows = resolvedRows.map { row ->
            row.copy(
                sharePercent = if (totalDrain > 0f) (row.estimatedDrainMah / totalDrain) * 100f else 0f
            )
        }.sortedByDescending { it.estimatedDrainMah }

        val catRows = finalAppRows
            .groupBy { it.categoryId }
            .map { (catId, apps) ->
                val catDrain = apps.sumOf { it.estimatedDrainMah.toDouble() }.toFloat()
                val catTime = apps.sumOf { it.screenTimeMs }
                val catName = categoryMap[catId]?.name ?: "Other"
                val appsWithCatShare = apps.map { app ->
                    app.copy(sharePercent = if (totalDrain > 0f) (app.estimatedDrainMah / totalDrain) * 100f else 0f)
                }.sortedByDescending { it.estimatedDrainMah }
                CategoryUsageRow(
                    categoryId = catId,
                    categoryName = catName,
                    screenTimeMs = catTime,
                    estimatedDrainMah = catDrain,
                    sharePercent = if (totalDrain > 0f) (catDrain / totalDrain) * 100f else 0f,
                    apps = appsWithCatShare
                )
            }
            .sortedByDescending { it.estimatedDrainMah }

        return AppsWindowReport(
            windowStartMs = windowStartMs,
            windowEndMs = windowEndMs,
            hasAnyRecordedData = true,
            recordedCoveragePercent = coveragePct,
            totalAppDrainMah = totalDrain,
            totalScreenTimeMs = totalTime,
            screenOffDrainMah = screenOffDrainMah,
            screenOffTimeMs = screenOffMs,
            categories = catRows,
            allAppRows = finalAppRows
        )
    }

    /**
     * Top 3 non-system apps by Estimated drain since the last completed charge.
     */
    suspend fun computeTop3SinceLastCharge(nowMs: Long = System.currentTimeMillis()): List<AppUsageRow> {
        val startMs = if (prefs.lastChargeEndMs > 0L) {
            prefs.lastChargeEndMs
        } else {
            nowMs - 24L * 60L * 60L * 1000L
        }
        val report = computeWindowReport(
            windowStartMs = startMs,
            windowEndMs = nowMs,
            showSystemApps = false
        )
        return report.allAppRows
            .filter { !it.isSystemRollup }
            .sortedByDescending { it.estimatedDrainMah }
            .take(3)
    }

    private fun estimateIntervalDrainMah(
        prev: BatteryReadingRaw,
        curr: BatteryReadingRaw,
        dtMs: Long,
        fallbackFccMah: Float
    ): Float {
        val hours = dtMs / 3_600_000f
        val c1 = prev.currentMa
        val c2 = curr.currentMa
        return if (c1 != null && c2 != null) {
            // Discharging current is normalized negative; take positive discharge magnitude
            val avgDischargeMa = ((abs(minOf(c1, 0f)) + abs(minOf(c2, 0f))) / 2f)
            avgDischargeMa * hours
        } else {
            val dropPct = (prev.batteryPercent - curr.batteryPercent).coerceAtLeast(0)
            (dropPct / 100f) * fallbackFccMah
        }
    }
}
