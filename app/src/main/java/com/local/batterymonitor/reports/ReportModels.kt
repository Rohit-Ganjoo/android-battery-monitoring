package com.local.batterymonitor.reports

enum class ReportPeriodType(val label: String) {
    HOUR("Hour"),
    DAY("Day"),
    WEEK("Week"),
    MONTH("Month")
}

data class ChargingSessionReportRow(
    val startMs: Long,
    val endMs: Long,
    val chargerType: String, // "Wired", "Wireless", "Unknown"
    val startPercent: Int,
    val endPercent: Int,
    val avgPowerW: Float?,
    val peakPowerW: Float?,
    val maxTempC: Float,
    val wasOvercharged: Boolean
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
    val gainedPercent: Int get() = (endPercent - startPercent).coerceAtLeast(0)
    val speedPercentPerHour: Float?
        get() = if (durationMs >= 60_000L && gainedPercent > 0) {
            gainedPercent / (durationMs / 3_600_000f)
        } else null
}

data class ReportAppRow(
    val label: String,
    val categoryName: String,
    val screenTimeMs: Long,
    val estimatedDrainMah: Float
)

data class ReportCategoryRow(
    val name: String,
    val screenTimeMs: Long,
    val estimatedDrainMah: Float,
    val sharePercent: Float
)

data class ReportLinePoint(
    val timestampMs: Long,
    val percent: Float,
    val isCharging: Boolean,
    val chargerType: String?
)

data class ReportBarBucket(
    val label: String,
    val drainMah: Float,
    val chargeMs: Long
)

data class BatteryReportData(
    val periodType: ReportPeriodType,
    val periodTitle: String,
    val startMs: Long,
    val endMs: Long,
    val recordedPercent: Float,
    val sampleCount: Int,
    val summaryParagraph: String,

    // Charging
    val chargingSessions: List<ChargingSessionReportRow>,
    val wiredSessionCount: Int,
    val wirelessSessionCount: Int,
    val totalChargeTimeMs: Long,
    val avgWiredSpeedPerHour: Float?,
    val avgWirelessSpeedPerHour: Float?,
    val chargesAbove95Count: Int,
    val overchargedCount: Int,

    // Discharge
    val below15Count: Int,
    val screenOnMs: Long,
    val screenOffMs: Long,
    val avgScreenOnDrainPerHour: Float?,
    val avgScreenOffDrainPerHour: Float?,
    val longestBetweenChargesMs: Long?,
    val totalEstimatedDrainMah: Float,

    // Electrical & heat
    val avgChargeCurrentMa: Float?,
    val maxChargeCurrentMa: Float?,
    val avgDischargeCurrentMa: Float?,
    val maxDischargeCurrentMa: Float?,
    val avgVoltageV: Float?,
    val minVoltageV: Float?,
    val maxVoltageV: Float?,
    val avgTempC: Float?,
    val maxTempC: Float?,
    val timeAbove40CMs: Long,

    // Health
    val healthStatus: String,
    val healthEstimatePercent: Float?,
    val measuredFullMah: Float?,
    val designCapacityMah: Float?,
    val cycleCount: Int?,
    val healthTrendNote: String,

    // Apps & categories
    val topApps: List<ReportAppRow>,
    val categories: List<ReportCategoryRow>,

    // Charts
    val linePoints: List<ReportLinePoint>,
    val barBuckets: List<ReportBarBucket>,
    /** 24 buckets (0..23 hour of day) normalized drain intensity 0f..1f for the heatmap. */
    val hourlyHeatmap: FloatArray,

    // Insights
    val insights: List<String>
)
