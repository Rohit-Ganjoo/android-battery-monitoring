package com.local.batterymonitor.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.local.batterymonitor.insights.BatteryForecast
import com.local.batterymonitor.insights.DrainComparisonBar
import com.local.batterymonitor.insights.HabitScoreBreakdown
import com.local.batterymonitor.insights.HeatMapBlock
import com.local.batterymonitor.insights.InsightsUiState
import com.local.batterymonitor.insights.RoutineSummary
import com.local.batterymonitor.insights.SameTimeYesterday
import com.local.batterymonitor.insights.WeatherClient
import com.local.batterymonitor.insights.WeatherState
import com.local.batterymonitor.ui.rememberIsResumed
import com.local.batterymonitor.ui.rememberReducedMotion
import com.local.batterymonitor.ui.theme.BatteryColors
import com.local.batterymonitor.ui.theme.LocalGraphPalette
import com.local.batterymonitor.ui.theme.LocalIsNothingTheme
import com.local.batterymonitor.ui.theme.NothingFonts
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val CARD_RADIUS = RoundedCornerShape(24.dp)

@Composable
fun InsightsScreen(
    uiState: InsightsUiState,
    onRefresh: () -> Unit,
    onSelectForecastHours: (Int) -> Unit,
    onEnableWeather: () -> Unit,
    onLocationDenied: () -> Unit,
    onDisableWeather: () -> Unit,
    onDeleteWeather: () -> Unit,
    onRefreshWeather: () -> Unit
) {
    val context = LocalContext.current
    val isResumed = rememberIsResumed()
    val reducedMotion = rememberReducedMotion()
    val palette = LocalGraphPalette.current
    val isNothing = LocalIsNothingTheme.current

    var showHabitBreakdown by remember { mutableStateOf(false) }
    var selectedHeatBlock by remember { mutableStateOf<HeatMapBlock?>(null) }
    var showWeatherExplainDialog by remember { mutableStateOf(false) }

    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onEnableWeather() else onLocationDenied()
    }

    // One-time opening animations (respect reduced motion & pause when not resumed)
    val openProgress = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val storyGlow = remember { Animatable(0f) }

    LaunchedEffect(isResumed, reducedMotion) {
        if (isResumed) {
            onRefresh()
            if (reducedMotion) {
                openProgress.snapTo(1f)
                storyGlow.snapTo(0f)
            } else {
                openProgress.snapTo(0f)
                storyGlow.snapTo(1f)
                openProgress.animateTo(1f, animationSpec = tween(750, easing = FastOutSlowInEasing))
                storyGlow.animateTo(0f, animationSpec = tween(900, easing = FastOutSlowInEasing))
            }
        }
    }

    if (showHabitBreakdown) {
        HabitScoreDialog(uiState.habitScore) { showHabitBreakdown = false }
    }
    selectedHeatBlock?.let { block ->
        HeatMapBlockDialog(block) { selectedHeatBlock = null }
    }
    if (showWeatherExplainDialog) {
        AlertDialog(
            onDismissRequest = { showWeatherExplainDialog = false },
            containerColor = BatteryColors.SurfaceElevated,
            title = { Text("Share location for weather", color = BatteryColors.TextPrimary) },
            text = {
                Text(
                    "Only your approximate location (rounded to ~1 km) is sent to Open-Meteo when the app is open to fetch the outdoor temperature. Nothing else is sent, and no GPS coordinates are saved on your phone.",
                    color = BatteryColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showWeatherExplainDialog = false
                    if (WeatherClient.hasCoarseLocationPermission(context)) {
                        onEnableWeather()
                    } else {
                        locationLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                    }
                }) {
                    Text("Allow approximate", color = BatteryColors.Accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { showWeatherExplainDialog = false }) {
                    Text("Cancel", color = BatteryColors.TextSecondary)
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(BatteryColors.Background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header: Insights + PREMIUM label
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Insights",
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = if (isNothing) NothingFonts.Doto else null,
                    color = BatteryColors.TextPrimary
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.Transparent,
                    border = BorderStroke(1.dp, Color(0xFFD9A648).copy(alpha = 0.7f))
                ) {
                    Text(
                        text = "★ PREMIUM",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFE8BE68),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // 1. Today's Story card with single-pass border glow
        item {
            StoryCard(
                headline = uiState.storyHeadline,
                detail = uiState.storyDetail,
                updatedAtMs = uiState.updatedAtMs,
                glowAlpha = storyGlow.value,
                accentOrange = palette.discharging,
                accentPurple = BatteryColors.Purple
            )
        }

        // 2. Offline Battery Forecast card
        item {
            ForecastCard(
                forecast = uiState.forecast,
                selectedHoursAhead = uiState.selectedForecastHoursAhead,
                progress = openProgress.value,
                dischargingColor = palette.discharging,
                purpleColor = BatteryColors.Purple,
                onSelectHoursAhead = onSelectForecastHours
            )
        }

        // 3. Two-column: Same Time Yesterday + Habit Score
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SameTimeYesterdayCard(
                    data = uiState.sameTimeYesterday,
                    dischargingColor = palette.discharging,
                    modifier = Modifier.weight(1f)
                )
                HabitScoreCard(
                    score = uiState.habitScore,
                    progress = openProgress.value,
                    ringColor = palette.wirelessCharging,
                    onClick = { showHabitBreakdown = true },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 4. Why Did It Drain?
        item {
            WhyDidItDrainCard(
                bars = uiState.drainBars,
                progress = openProgress.value,
                orange = palette.discharging,
                blue = palette.wiredCharging,
                purple = BatteryColors.Purple
            )
        }

        // 5. Heat Map (Today)
        item {
            HeatMapCard(
                blocks = uiState.heatMapBlocks,
                oftenWarmerDuring = uiState.oftenWarmerDuring,
                peakTempC = uiState.peakTempC,
                peakTempTimeMs = uiState.peakTempTimeMs,
                onSelectBlock = { selectedHeatBlock = it }
            )
        }

        // 6. Two-column: My Routine + Outside (Optional Weather)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                RoutineCard(
                    routine = uiState.routine,
                    modifier = Modifier.weight(1f)
                )
                OutsideWeatherCard(
                    weather = uiState.weather,
                    batteryTempC = uiState.currentBatteryTempC,
                    onEnableClick = { showWeatherExplainDialog = true },
                    onDisableClick = onDisableWeather,
                    onDeleteClick = onDeleteWeather,
                    onRefreshClick = onRefreshWeather,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun StoryCard(
    headline: String,
    detail: String,
    updatedAtMs: Long,
    glowAlpha: Float,
    accentOrange: Color,
    accentPurple: Color
) {
    val timeText = if (updatedAtMs > 0L) {
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(updatedAtMs))
    } else ""
    val borderBrush = Brush.linearGradient(
        listOf(
            accentPurple.copy(alpha = 0.55f + 0.45f * glowAlpha),
            accentOrange.copy(alpha = 0.55f + 0.45f * glowAlpha)
        )
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CARD_RADIUS)
            .background(
                Brush.linearGradient(
                    listOf(
                        accentPurple.copy(alpha = 0.22f),
                        BatteryColors.Surface
                    )
                )
            )
            .border(
                width = (1.2f + glowAlpha * 1.4f).dp,
                brush = borderBrush,
                shape = CARD_RADIUS
            )
            .padding(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "✦ TODAY'S STORY",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = accentPurple
                )
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = BatteryColors.TextSecondary
                )
            }
            Text(
                text = headline,
                fontSize = 21.sp,
                lineHeight = 26.sp,
                fontWeight = FontWeight.Bold,
                color = BatteryColors.TextPrimary
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = BatteryColors.TextSecondary
            )
        }
    }
}

@Composable
private fun ForecastCard(
    forecast: BatteryForecast,
    selectedHoursAhead: Int,
    progress: Float,
    dischargingColor: Color,
    purpleColor: Color,
    onSelectHoursAhead: (Int) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CARD_RADIUS,
        color = BatteryColors.Surface,
        border = BorderStroke(1.dp, BatteryColors.Border)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "BATTERY FORECAST",
                    style = MaterialTheme.typography.labelSmall,
                    color = BatteryColors.TextSecondary
                )
                Text(
                    text = "OFFLINE",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = purpleColor
                )
            }

            if (!forecast.hasEnoughData) {
                Text(
                    text = "Still learning",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = BatteryColors.TextPrimary
                )
                Text(
                    text = "Recorded ${forecast.daysRecorded}/7 days. Forecast unlocks automatically after 7 days of local data.",
                    style = MaterialTheme.typography.bodySmall,
                    color = BatteryColors.TextSecondary
                )
            } else {
                val fmt = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
                val etaStr = forecast.timeTo15Ms?.let { fmt.format(Date(it)) } ?: ">36h"
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "15%",
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = BatteryColors.TextPrimary
                    )
                    Text(
                        text = "around $etaStr",
                        style = MaterialTheme.typography.bodyMedium,
                        color = BatteryColors.TextSecondary,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
                if (forecast.timeTo15LowMs != null && forecast.timeTo15HighMs != null) {
                    Text(
                        text = "Likely ${fmt.format(Date(forecast.timeTo15LowMs))} – ${fmt.format(Date(forecast.timeTo15HighMs))}",
                        style = MaterialTheme.typography.labelSmall,
                        color = BatteryColors.TextMuted
                    )
                }

                // Animated self-drawing forecast curve
                if (forecast.curvePoints.size >= 2) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(100.dp)
                    ) {
                        val pts = forecast.curvePoints
                        val minTs = pts.first().timestampMs.toFloat()
                        val maxTs = pts.last().timestampMs.toFloat().coerceAtLeast(minTs + 1f)
                        val w = size.width
                        val h = size.height

                        // 15% reference line
                        val y15 = h * (1f - 0.15f)
                        drawLine(
                            color = BatteryColors.Error.copy(alpha = 0.55f),
                            start = Offset(0f, y15),
                            end = Offset(w, y15),
                            strokeWidth = 1.5f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                        )

                        val histPts = pts.filter { it.isHistorical }
                        val projPts = pts.filter { !it.isHistorical }

                        if (histPts.size >= 2) {
                            val path = Path()
                            histPts.forEachIndexed { idx, p ->
                                val x = ((p.timestampMs - minTs) / (maxTs - minTs)) * w
                                val y = h * (1f - (p.percent / 100f).coerceIn(0f, 1f))
                                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                            }
                            drawPath(path, color = dischargingColor, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
                        }

                        if (projPts.size >= 2) {
                            val visibleCount = (projPts.size * progress).roundToInt().coerceAtLeast(2)
                            val sub = projPts.take(visibleCount)
                            val projPath = Path()
                            sub.forEachIndexed { idx, p ->
                                val x = ((p.timestampMs - minTs) / (maxTs - minTs)) * w
                                val y = h * (1f - (p.percent / 100f).coerceIn(0f, 1f))
                                if (idx == 0) projPath.moveTo(x, y) else projPath.lineTo(x, y)
                            }
                            drawPath(
                                projPath,
                                color = purpleColor,
                                style = Stroke(
                                    width = 3.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))
                                )
                            )
                        }
                    }
                }

                // Target time selector
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(3, 6, 9, 12).forEach { hrs ->
                        FilterChip(
                            selected = selectedHoursAhead == hrs,
                            onClick = { onSelectHoursAhead(hrs) },
                            label = { Text("+${hrs}h", fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = purpleColor.copy(alpha = 0.22f),
                                selectedLabelColor = BatteryColors.TextPrimary
                            )
                        )
                    }
                }

                val targetFmt = fmt.format(Date(forecast.targetTimeMs))
                val rangeText = if (forecast.predictedAtTargetLow != null && forecast.predictedAtTargetHigh != null) {
                    "${forecast.predictedAtTargetLow}–${forecast.predictedAtTargetHigh}%"
                } else "—"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "At $targetFmt you should have",
                        style = MaterialTheme.typography.bodySmall,
                        color = BatteryColors.TextSecondary
                    )
                    Text(
                        text = rangeText,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = BatteryColors.TextPrimary
                    )
                }
                if (forecast.accuracyMeanErrorPct != null) {
                    Text(
                        text = String.format(
                            Locale.US,
                            "Past accuracy: ±%.1f%% avg error (%d checks)",
                            forecast.accuracyMeanErrorPct,
                            forecast.resolvedPredictionCount
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = BatteryColors.TextMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun SameTimeYesterdayCard(
    data: SameTimeYesterday,
    dischargingColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = CARD_RADIUS,
        color = BatteryColors.Surface,
        border = BorderStroke(1.dp, BatteryColors.Border)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "SAME TIME YESTERDAY",
                style = MaterialTheme.typography.labelSmall,
                color = BatteryColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = data.currentPercent?.let { "$it%" } ?: "—",
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                color = BatteryColors.TextPrimary
            )
            Text(
                text = data.yesterdayPercent?.let { "Yesterday $it%" } ?: "No data yesterday",
                style = MaterialTheme.typography.bodySmall,
                color = BatteryColors.TextSecondary
            )
            if (data.currentPercent != null && data.yesterdayPercent != null) {
                val delta = data.currentPercent - data.yesterdayPercent
                val arrow = if (delta >= 0) "▲" else "▼"
                val label = if (delta >= 0) "higher" else "lower"
                Text(
                    text = "$arrow ${kotlin.math.abs(delta)}% $label",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (delta >= 0) BatteryColors.Charging else dischargingColor
                )
            }
            if (data.currentTempC != null && data.yesterdayTempC != null) {
                Text(
                    text = String.format(Locale.US, "Temp %.1f° vs %.1f°C", data.currentTempC, data.yesterdayTempC),
                    style = MaterialTheme.typography.labelSmall,
                    color = BatteryColors.TextMuted
                )
            }
        }
    }
}

@Composable
private fun HabitScoreCard(
    score: HabitScoreBreakdown,
    progress: Float,
    ringColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shownScore = (score.score * progress).roundToInt()
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = CARD_RADIUS,
        color = BatteryColors.Surface,
        border = BorderStroke(1.dp, BatteryColors.Border)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "HABIT SCORE",
                style = MaterialTheme.typography.labelSmall,
                color = BatteryColors.TextSecondary,
                modifier = Modifier.fillMaxWidth()
            )
            Box(
                modifier = Modifier.size(86.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val stroke = 9.dp.toPx()
                    drawArc(
                        color = BatteryColors.Border,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                        topLeft = Offset(stroke / 2, stroke / 2),
                        size = Size(size.width - stroke, size.height - stroke)
                    )
                    drawArc(
                        color = ringColor,
                        startAngle = -90f,
                        sweepAngle = 360f * (score.score / 100f) * progress,
                        useCenter = false,
                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                        topLeft = Offset(stroke / 2, stroke / 2),
                        size = Size(size.width - stroke, size.height - stroke)
                    )
                }
                Text(
                    text = "$shownScore",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = BatteryColors.TextPrimary
                )
            }
            Text(
                text = "${score.label} · tap for math",
                style = MaterialTheme.typography.labelSmall,
                color = BatteryColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun WhyDidItDrainCard(
    bars: List<DrainComparisonBar>,
    progress: Float,
    orange: Color,
    blue: Color,
    purple: Color
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CARD_RADIUS,
        color = BatteryColors.Surface,
        border = BorderStroke(1.dp, BatteryColors.Border)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "WHY DID IT DRAIN?",
                style = MaterialTheme.typography.labelSmall,
                color = BatteryColors.TextSecondary
            )
            if (bars.isEmpty()) {
                Text(
                    text = "Not enough data recorded today yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = BatteryColors.TextMuted
                )
            } else {
                val colors = listOf(orange, blue, purple)
                bars.forEachIndexed { idx, bar ->
                    val fillColor = colors.getOrElse(idx) { orange }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = bar.label,
                                style = MaterialTheme.typography.bodySmall,
                                color = BatteryColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 8.dp)
                            )
                            Text(
                                text = bar.deltaText,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = BatteryColors.TextPrimary
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(50))
                                .background(BatteryColors.Border)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth((bar.ratio * progress).coerceIn(0.02f, 1f))
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(fillColor)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeatMapCard(
    blocks: List<HeatMapBlock>,
    oftenWarmerDuring: String,
    peakTempC: Float?,
    peakTempTimeMs: Long?,
    onSelectBlock: (HeatMapBlock) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CARD_RADIUS,
        color = BatteryColors.Surface,
        border = BorderStroke(1.dp, BatteryColors.Border)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("HEAT MAP", style = MaterialTheme.typography.labelSmall, color = BatteryColors.TextSecondary)
                Text("TODAY", style = MaterialTheme.typography.labelSmall, color = BatteryColors.TextMuted)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                blocks.forEach { block ->
                    val color = heatColorFor(block.avgTempC)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(28.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(color)
                            .clickable(enabled = block.hasData) { onSelectBlock(block) }
                    )
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("12 am", style = MaterialTheme.typography.labelSmall, color = BatteryColors.TextMuted)
                Text("12 pm", style = MaterialTheme.typography.labelSmall, color = BatteryColors.TextMuted)
                Text("now", style = MaterialTheme.typography.labelSmall, color = BatteryColors.TextMuted)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Often warmer during", style = MaterialTheme.typography.bodySmall, color = BatteryColors.TextSecondary)
                Text(oftenWarmerDuring, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = BatteryColors.TextPrimary)
            }
            val peakStr = if (peakTempC != null && peakTempTimeMs != null) {
                val t = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(peakTempTimeMs))
                String.format(Locale.US, "%.1f °C · %s", peakTempC, t)
            } else "Not available"
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Peak", style = MaterialTheme.typography.bodySmall, color = BatteryColors.TextSecondary)
                Text(peakStr, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = BatteryColors.TextPrimary)
            }
        }
    }
}

private fun heatColorFor(tempC: Float?): Color {
    val t = tempC ?: return Color(0xFF1A1D24)
    return when {
        t >= 40f -> Color(0xFFE12C2C)
        t >= 37f -> Color(0xFFF58231)
        t >= 34f -> Color(0xFFFBBF24)
        t >= 30f -> Color(0xFF60A5FA)
        else -> Color(0xFF2B4C7E)
    }
}

@Composable
private fun RoutineCard(
    routine: RoutineSummary,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = CARD_RADIUS,
        color = BatteryColors.Surface,
        border = BorderStroke(1.dp, BatteryColors.Border)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("MY ROUTINE", style = MaterialTheme.typography.labelSmall, color = BatteryColors.TextSecondary)
            val plugText = routine.usualPlugInTimeMsOfDay?.let { ms ->
                val totalMin = (ms / 60_000L).toInt()
                val hr24 = (totalMin / 60) % 24
                val min = totalMin % 60
                val hr12 = if (hr24 % 12 == 0) 12 else hr24 % 12
                val suffix = if (hr24 < 12) "am" else "pm"
                String.format(Locale.US, "%d:%02d %s", hr12, min, suffix)
            } ?: "—"
            Text(
                text = plugText,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = BatteryColors.TextPrimary
            )
            if (routine.sessionCount > 0 && routine.avgStartPercent != null && routine.avgEndPercent != null) {
                Text(
                    text = "Usual plug-in ${routine.avgStartPercent}% → ${routine.avgEndPercent}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = BatteryColors.TextSecondary
                )
                routine.avgDurationMs?.let { dur ->
                    Text(
                        text = "Avg ${dur / 60_000L}m charge",
                        style = MaterialTheme.typography.labelSmall,
                        color = BatteryColors.TextMuted
                    )
                }
            } else {
                Text(
                    text = "Needs more charges",
                    style = MaterialTheme.typography.labelSmall,
                    color = BatteryColors.TextMuted
                )
            }
        }
    }
}

@Composable
private fun OutsideWeatherCard(
    weather: WeatherState,
    batteryTempC: Float?,
    onEnableClick: () -> Unit,
    onDisableClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onRefreshClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = CARD_RADIUS,
        color = BatteryColors.Surface,
        border = BorderStroke(1.dp, BatteryColors.Border)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("OUTSIDE", style = MaterialTheme.typography.labelSmall, color = BatteryColors.TextSecondary)
            if (!weather.enabled) {
                Text(
                    text = batteryTempC?.let { String.format(Locale.US, "Battery %.1f°C", it) } ?: "Battery —",
                    style = MaterialTheme.typography.bodySmall,
                    color = BatteryColors.TextSecondary
                )
                OutlinedButton(
                    onClick = onEnableClick,
                    border = BorderStroke(1.dp, BatteryColors.Accent.copy(alpha = 0.6f)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Share location for weather", fontSize = 11.sp, color = BatteryColors.Accent)
                }
                if (weather.errorMessage != null) {
                    Text(weather.errorMessage, style = MaterialTheme.typography.labelSmall, color = BatteryColors.TextMuted)
                }
            } else {
                val outStr = weather.outdoorTempC?.let { String.format(Locale.US, "%.0f°C", it) } ?: (if (weather.isLoading) "…" else "—")
                Text(
                    text = "${WeatherClient.weatherSymbol(weather.weatherCode)} · $outStr",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = BatteryColors.TextPrimary
                )
                Text(
                    text = batteryTempC?.let { String.format(Locale.US, "Battery %.1f°C", it) } ?: "Battery —",
                    style = MaterialTheme.typography.labelSmall,
                    color = BatteryColors.TextSecondary
                )
                Text(
                    text = "May differ indoors",
                    style = MaterialTheme.typography.labelSmall,
                    color = BatteryColors.TextMuted
                )
                if (weather.errorMessage != null) {
                    Text(weather.errorMessage, style = MaterialTheme.typography.labelSmall, color = BatteryColors.Warning)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Off",
                        style = MaterialTheme.typography.labelSmall,
                        color = BatteryColors.Accent,
                        modifier = Modifier.clickable(onClick = onDisableClick)
                    )
                    Text(
                        text = "Delete",
                        style = MaterialTheme.typography.labelSmall,
                        color = BatteryColors.Error,
                        modifier = Modifier.clickable(onClick = onDeleteClick)
                    )
                    Text(
                        text = "↻",
                        style = MaterialTheme.typography.labelSmall,
                        color = BatteryColors.TextSecondary,
                        modifier = Modifier.clickable(onClick = onRefreshClick)
                    )
                }
            }
        }
    }
}

@Composable
private fun HabitScoreDialog(score: HabitScoreBreakdown, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BatteryColors.SurfaceElevated,
        title = { Text("Habit Score: ${score.score}/100", color = BatteryColors.TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Starts at 100 points, minus penalties:", style = MaterialTheme.typography.bodySmall, color = BatteryColors.TextSecondary)
                Text("• Drops below 15%: ${score.dropsBelow15Count} (−${score.dropsBelow15Penalty} pts)", style = MaterialTheme.typography.bodySmall, color = BatteryColors.TextPrimary)
                Text("• Time at 100% plugged in: ${score.timeAt100Minutes}m (−${score.timeAt100Penalty} pts)", style = MaterialTheme.typography.bodySmall, color = BatteryColors.TextPrimary)
                Text("• Hot charging (≥40°C): ${score.hotChargingMinutes}m (−${score.hotChargingPenalty} pts)", style = MaterialTheme.typography.bodySmall, color = BatteryColors.TextPrimary)
                Spacer(modifier = Modifier.height(4.dp))
                Text("Tip: ${score.tip}", style = MaterialTheme.typography.bodySmall, color = BatteryColors.Charging)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = BatteryColors.TextPrimary) }
        }
    )
}

@Composable
private fun HeatMapBlockDialog(block: HeatMapBlock, onDismiss: () -> Unit) {
    val fmt = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BatteryColors.SurfaceElevated,
        title = {
            Text("${fmt.format(Date(block.startMs))} – ${fmt.format(Date(block.endMs))}", color = BatteryColors.TextPrimary)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Avg temp: ${block.avgTempC?.let { String.format(Locale.US, "%.1f °C", it) } ?: "N/A"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = BatteryColors.TextPrimary
                )
                Text(
                    text = "Max temp: ${block.maxTempC?.let { String.format(Locale.US, "%.1f °C", it) } ?: "N/A"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = BatteryColors.TextPrimary
                )
                Text(
                    text = "State: ${block.dominantState}",
                    style = MaterialTheme.typography.bodySmall,
                    color = BatteryColors.TextSecondary
                )
                if (block.topAppName != null) {
                    Text(
                        text = "Top app: ${block.topAppName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = BatteryColors.TextSecondary
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = BatteryColors.TextPrimary) }
        }
    )
}
