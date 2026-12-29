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

data class SystemGroupBreakdown(
    val group: SystemGroup,
    val screenTimeMs: Long,
    val estimatedDrainMah: Float,
    val apps: List<AppUsageRow>
)

data class AppUsageRow(
    val packageName: String,
    val label: String,
    val categoryId: String,
    val categoryReason: String = "",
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
    val allAppRows: List<AppUsageRow>,
    val systemGroups: List<SystemGroupBreakdown> = emptyList(),
    val uncategorisedApps: List<AppUsageRow> = emptyList(),
    val backgroundClues: List<BackgroundNetworkClue> = emptyList()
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

    fun clearClassifierCache() {
        classifier.clearCache()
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

        val onMaxGapMs = (prefs.screenOnIntervalSec.coerceIn(1, 60) * 1000L * 2.5f).toLong().coerceAtLeast(60_000L)
        // Allow deep Doze sleep gaps (up to 24h) for screen-off TIME tracking.
        // For screen-off drain, ALWAYS use real % drop * effective capacity so post-screen-off
        // CURRENT_NOW spikes never inflate standby drain.
        val offMaxTimeGapMs = 24L * 60L * 60L * 1000L
        val effectiveCapacityMah = resolveEffectiveCapacityMah()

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

            val drainMah = if (prev.isScreenOn) {
                estimateIntervalDrainMah(prev, curr, dt, effectiveCapacityMah)
            } else {
                // Screen-off interval: use real % drop only, never integrate post-screen-off currentMa spikes
                val dropPct = (prev.batteryPercent - curr.batteryPercent).coerceAtLeast(0)
                (dropPct / 100f) * effectiveCapacityMah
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

        val usageTotals = querySystemForegroundTimeByPkg(windowStartMs, windowEndMs)
        // Ensure apps present in UsageStatsManager appear even if sampled foregroundApp was null
        for ((pkg, usageMs) in usageTotals) {
            if (usageMs > 0L) {
                val acc = appAccum.getOrPut(pkg) { Accumulator() }
                if (usageMs > acc.timeMs) acc.timeMs = usageMs
            }
        }

        val spanMs = (windowEndMs - windowStartMs).coerceAtLeast(1L)
        val coveragePct = ((recordedMs.toFloat() / spanMs.toFloat()) * 100f).coerceIn(0f, 100f)

        val resolvedRows = mutableListOf<AppUsageRow>()
        val sysAppsByGroup = mutableMapOf<SystemGroup, MutableList<AppUsageRow>>()
        var sysRollupTime = 0L
        var sysRollupDrain = 0f

        for ((pkg, acc) in appAccum) {
            val info = classifier.resolve(pkg)
            val overrideCat = overrides[pkg]?.takeIf { it in categoryMap }
            val chosenCatId = overrideCat ?: info.autoCategoryId
            val reason = if (overrideCat != null) "Manual choice" else info.categoryReason
            val drainPerHr = if (acc.timeMs >= 60_000L) {
                acc.drainMah / (acc.timeMs / 3_600_000f)
            } else {
                0f
            }

            val row = AppUsageRow(
                packageName = pkg,
                label = info.label,
                categoryId = chosenCatId,
                categoryReason = reason,
                isSystemApp = info.isSystemApp,
                isSystemRollup = false,
                icon = info.icon,
                screenTimeMs = acc.timeMs,
                estimatedDrainMah = acc.drainMah,
                sharePercent = 0f,
                drainPerHourMah = drainPerHr,
                usageSpans = acc.spans.toList()
            )

            if (!showSystemApps && info.isSystemApp) {
                sysRollupTime += acc.timeMs
                sysRollupDrain += acc.drainMah
                val grp = info.systemGroup ?: SystemGroup.OTHER_SYSTEM
                sysAppsByGroup.getOrPut(grp) { mutableListOf() }.add(row)
            } else {
                resolvedRows.add(row)
            }
        }

        val systemGroupBreakdowns = SystemGroup.entries.mapNotNull { grp ->
            val apps = sysAppsByGroup[grp]?.sortedByDescending { it.estimatedDrainMah }
            if (apps.isNullOrEmpty()) null else SystemGroupBreakdown(
                group = grp,
                screenTimeMs = apps.sumOf { it.screenTimeMs },
                estimatedDrainMah = apps.sumOf { it.estimatedDrainMah.toDouble() }.toFloat(),
                apps = apps
            )
        }.sortedByDescending { it.estimatedDrainMah }

        if (!showSystemApps && (sysRollupTime > 0L || sysRollupDrain > 0f)) {
            resolvedRows.add(
                AppUsageRow(
                    packageName = SYSTEM_ROLLUP_KEY,
                    label = "System",
                    categoryId = BuiltInCategories.OTHER,
                    categoryReason = "Grouped system components",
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

        val uncategorised = finalAppRows
            .filter { !it.isSystemRollup && it.categoryId == BuiltInCategories.UNCATEGORISED }
            .sortedByDescending { it.screenTimeMs }

        val bgClues = BackgroundNetworkScanner.scan(appContext, windowStartMs, windowEndMs)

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
            allAppRows = finalAppRows,
            systemGroups = systemGroupBreakdowns,
            uncategorisedApps = uncategorised,
            backgroundClues = bgClues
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

    private fun resolveEffectiveCapacityMah(): Float {
        if (prefs.measuredFullCapacityGainPercent >= 40 && prefs.measuredFullCapacityMah > 500f) {
            return prefs.measuredFullCapacityMah
        }
        return runCatching {
            val powerProfileClass = Class.forName("com.android.internal.os.PowerProfile")
            val ctor = powerProfileClass.getConstructor(Context::class.java)
            val profile = ctor.newInstance(appContext)
            val cap = powerProfileClass.getMethod("getBatteryCapacity").invoke(profile) as? Double
            if (cap != null && cap > 500.0) cap.toFloat() else 5000f
        }.getOrDefault(5000f)
    }

    private fun querySystemForegroundTimeByPkg(windowStartMs: Long, windowEndMs: Long): Map<String, Long> {
        if (!com.local.batterymonitor.ui.PermissionsHelper.hasUsageAccess(appContext)) return emptyMap()
        return runCatching {
            val usm = appContext.getSystemService(Context.USAGE_STATS_SERVICE) as android.app.usage.UsageStatsManager
            val stats = usm.queryUsageStats(
                android.app.usage.UsageStatsManager.INTERVAL_DAILY,
                windowStartMs,
                windowEndMs
            ) ?: return@runCatching emptyMap()
            val maxWindow = (windowEndMs - windowStartMs).coerceAtLeast(1L)
            val out = mutableMapOf<String, Long>()
            for (s in stats) {
                val t = s.totalTimeInForeground.coerceIn(0L, maxWindow)
                if (t > 0L) {
                    out[s.packageName] = maxOf(out[s.packageName] ?: 0L, t)
                }
            }
            out
        }.getOrDefault(emptyMap())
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
