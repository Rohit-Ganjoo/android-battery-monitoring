package com.local.batterymonitor.insights

data class DrainComparisonBar(
    val label: String,
    val deltaText: String,
    val ratio: Float, // 0..1 visual bar length
    val isHigher: Boolean
)

data class SameTimeYesterday(
    val currentPercent: Int?,
    val yesterdayPercent: Int?,
    val currentScreenTimeMs: Long,
    val yesterdayScreenTimeMs: Long,
    val currentTempC: Float?,
    val yesterdayTempC: Float?
)

data class HabitScoreBreakdown(
    val score: Int,
    val label: String,
    val tip: String,
    val dropsBelow15Count: Int,
    val dropsBelow15Penalty: Int,
    val timeAt100Minutes: Long,
    val timeAt100Penalty: Int,
    val hotChargingMinutes: Long,
    val hotChargingPenalty: Int
)

data class HeatMapBlock(
    val index: Int, // 0..11 (2-hour blocks across today)
    val startMs: Long,
    val endMs: Long,
    val avgTempC: Float?,
    val maxTempC: Float?,
    val dominantState: String,
    val chargerType: String?,
    val topAppName: String?,
    val hasData: Boolean
)

data class RoutineSummary(
    val usualPlugInTimeMsOfDay: Long?, // ms since midnight
    val avgStartPercent: Int?,
    val avgEndPercent: Int?,
    val avgDurationMs: Long?,
    val sessionCount: Int
)

data class ForecastPoint(
    val timestampMs: Long,
    val percent: Float,
    val lowPercent: Float,
    val highPercent: Float,
    val isHistorical: Boolean
)

data class BatteryForecast(
    val hasEnoughData: Boolean,
    val daysRecorded: Int,
    val currentPercent: Int?,
    val timeTo15Ms: Long?,
    val timeTo15LowMs: Long?,
    val timeTo15HighMs: Long?,
    val targetTimeMs: Long,
    val predictedAtTargetLow: Int?,
    val predictedAtTargetHigh: Int?,
    val accuracyMeanErrorPct: Float?,
    val resolvedPredictionCount: Int,
    val curvePoints: List<ForecastPoint>
)

data class WeatherState(
    val enabled: Boolean = false,
    val outdoorTempC: Float? = null,
    val weatherCode: Int = -1,
    val updatedMs: Long = 0L,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

data class InsightsUiState(
    val isLoading: Boolean = true,
    val updatedAtMs: Long = 0L,
    val storyHeadline: String = "Gathering today's battery story…",
    val storyDetail: String = "Keep recording to unlock daily comparisons.",
    val storyHighlightPercent: Int? = null,
    val forecast: BatteryForecast = BatteryForecast(
        hasEnoughData = false,
        daysRecorded = 0,
        currentPercent = null,
        timeTo15Ms = null,
        timeTo15LowMs = null,
        timeTo15HighMs = null,
        targetTimeMs = 0L,
        predictedAtTargetLow = null,
        predictedAtTargetHigh = null,
        accuracyMeanErrorPct = null,
        resolvedPredictionCount = 0,
        curvePoints = emptyList()
    ),
    val selectedForecastHoursAhead: Int = 9,
    val sameTimeYesterday: SameTimeYesterday = SameTimeYesterday(null, null, 0L, 0L, null, null),
    val habitScore: HabitScoreBreakdown = HabitScoreBreakdown(100, "Good", "Keep unplugging near 80–85%.", 0, 0, 0L, 0, 0L, 0),
    val drainBars: List<DrainComparisonBar> = emptyList(),
    val heatMapBlocks: List<HeatMapBlock> = emptyList(),
    val oftenWarmerDuring: String = "Not enough data",
    val peakTempC: Float? = null,
    val peakTempTimeMs: Long? = null,
    val routine: RoutineSummary = RoutineSummary(null, null, null, null, 0),
    val currentBatteryTempC: Float? = null,
    val weather: WeatherState = WeatherState()
)
