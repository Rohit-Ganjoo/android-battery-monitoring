package com.local.batterymonitor.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.local.batterymonitor.graph.GraphMath
import com.local.batterymonitor.graph.GraphMetric
import com.local.batterymonitor.graph.GraphPoint
import com.local.batterymonitor.graph.GraphPointContext
import com.local.batterymonitor.graph.GraphRange
import com.local.batterymonitor.ui.GraphUiState
import com.local.batterymonitor.ui.theme.BatteryColors
import com.local.batterymonitor.ui.theme.GraphPalette
import com.local.batterymonitor.ui.theme.LocalGraphPalette
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max

private const val CHART_LEFT_PAD = 74f
private const val CHART_RIGHT_PAD = 18f

private fun colorForPoint(point: GraphPoint, palette: GraphPalette): Color = when {
    !point.isCharging -> palette.discharging
    point.chargerType == "Wireless" -> palette.wirelessCharging
    else -> palette.wiredCharging // Wired or legacy null (Unknown)
}

private fun accentForMetric(metric: GraphMetric, palette: GraphPalette): Color = when (metric) {
    GraphMetric.PERCENT -> palette.batteryPercentAccent
    GraphMetric.CURRENT -> palette.currentAccent
    GraphMetric.VOLTAGE -> palette.voltageAccent
    GraphMetric.POWER -> palette.powerAccent
    GraphMetric.TEMP -> palette.temperatureAccent
}

@Composable
fun GraphScreen(
    uiState: GraphUiState,
    onRefreshIfToday: () -> Unit,
    onSelectDay: (Int) -> Unit,
    onSelectRange: (GraphRange) -> Unit,
    onJumpToNow: () -> Unit,
    onToggleMetric: (GraphMetric) -> Unit,
    onToggleCharging: () -> Unit,
    onToggleDischarging: () -> Unit,
    onUpdateViewport: (Long, Long) -> Unit,
    onSelectPointAtTimestamp: (Long) -> Unit,
    onSelectWindowPosition: (Int) -> Unit,
    onStepPrevious: () -> Unit,
    onStepNext: () -> Unit
) {
    // Keep Today's graph advancing live with new samples (without moving a user-placed marker)
    LaunchedEffect(uiState.selectedDayIndex) {
        onRefreshIfToday()
        if (uiState.selectedDayIndex == 0) {
            while (true) {
                delay(30_000L)
                onRefreshIfToday()
            }
        }
    }

    val windowIndices = remember(
        uiState.points,
        uiState.viewStartMs,
        uiState.viewEndMs,
        uiState.showCharging,
        uiState.showDischarging
    ) {
        uiState.windowIndices
    }

    val selectedWindowPos = remember(windowIndices, uiState.selectedPointIndex) {
        windowIndices.indexOf(uiState.selectedPointIndex).coerceAtLeast(0)
    }

    var dateMenuExpanded by remember { mutableStateOf(false) }
    var rangeMenuExpanded by remember { mutableStateOf(false) }
    val palette = LocalGraphPalette.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(BatteryColors.Background),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = "Graph",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = BatteryColors.TextPrimary
                )
                if (uiState.includesAveragedMinuteData) {
                    Text(
                        text = "INCLUDES 1-MIN AVG",
                        style = MaterialTheme.typography.labelSmall,
                        color = BatteryColors.Warning
                    )
                }
            }
        }

        // Day & Range dropdown filters
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    OutlinedButton(
                        onClick = { dateMenuExpanded = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, BatteryColors.Border),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = uiState.currentDay.label,
                            color = BatteryColors.TextPrimary,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = "Select day",
                            tint = BatteryColors.TextSecondary
                        )
                    }
                    DropdownMenu(
                        expanded = dateMenuExpanded,
                        onDismissRequest = { dateMenuExpanded = false },
                        modifier = Modifier.background(BatteryColors.SurfaceElevated)
                    ) {
                        uiState.days.forEachIndexed { index, day ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = day.label,
                                        color = if (index == uiState.selectedDayIndex) {
                                            palette.wiredCharging
                                        } else {
                                            BatteryColors.TextPrimary
                                        }
                                    )
                                },
                                onClick = {
                                    dateMenuExpanded = false
                                    onSelectDay(index)
                                }
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    OutlinedButton(
                        onClick = { rangeMenuExpanded = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, BatteryColors.Border),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "Range: ${uiState.selectedRange.label}",
                            color = BatteryColors.TextPrimary,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = "Select range",
                            tint = BatteryColors.TextSecondary
                        )
                    }
                    DropdownMenu(
                        expanded = rangeMenuExpanded,
                        onDismissRequest = { rangeMenuExpanded = false },
                        modifier = Modifier.background(BatteryColors.SurfaceElevated)
                    ) {
                        GraphRange.entries.forEach { range ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = range.label,
                                        color = if (range == uiState.selectedRange) {
                                            palette.wiredCharging
                                        } else {
                                            BatteryColors.TextPrimary
                                        }
                                    )
                                },
                                onClick = {
                                    rangeMenuExpanded = false
                                    onSelectRange(range)
                                }
                            )
                        }
                    }
                }
            }
        }

        // Charging / Discharging chips on the left + Now button on the right
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StateToggleChip(
                        label = "Charging",
                        dotColor = palette.wiredCharging,
                        selected = uiState.showCharging,
                        onClick = onToggleCharging
                    )
                    StateToggleChip(
                        label = "Discharging",
                        dotColor = palette.discharging,
                        selected = uiState.showDischarging,
                        onClick = onToggleDischarging
                    )
                }
                PillChip(
                    label = "Now",
                    selected = false,
                    selectedBorderColor = palette.wiredCharging,
                    selectedFillColor = palette.wiredCharging.copy(alpha = 0.16f),
                    onClick = onJumpToNow
                )
            }
        }

        // Small color legend for Wired / Wireless / Discharging
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LegendItem(color = palette.wiredCharging, label = "Wired")
                LegendItem(color = palette.wirelessCharging, label = "Wireless")
                LegendItem(color = palette.discharging, label = "Discharging")
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "Shaded = Screen on",
                    style = MaterialTheme.typography.labelSmall,
                    color = BatteryColors.TextMuted
                )
            }
        }

        // Stacked synchronized graph card (borderless 24dp card matching mockup)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = BatteryColors.Surface)
            ) {
                when {
                    uiState.isLoading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = palette.wiredCharging)
                        }
                    }
                    uiState.points.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No data recorded",
                                style = MaterialTheme.typography.titleMedium,
                                color = BatteryColors.TextSecondary
                            )
                        }
                    }
                    else -> {
                        StackedChartsContainer(
                            uiState = uiState,
                            windowIndices = windowIndices,
                            selectedWindowPos = selectedWindowPos,
                            onUpdateViewport = onUpdateViewport,
                            onSelectPointAtTimestamp = onSelectPointAtTimestamp,
                            onSelectWindowPosition = onSelectWindowPosition
                        )
                    }
                }
            }
        }

        // Multi-select Measure chips below the graphs (matching mockup)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GraphMetric.entries.forEach { metric ->
                    val selected = metric in uiState.selectedMetrics
                    MeasurePillChip(
                        label = metric.label,
                        selected = selected,
                        onClick = { onToggleMetric(metric) }
                    )
                }
            }
        }

        // Details Panel (matching mockup, strictly for the marked point inside the window)
        item {
            val selected = uiState.selectedPoint
            if (selected != null) {
                PointDetailsCard(
                    point = selected,
                    context = uiState.selectedPointContext,
                    canStepPrev = selectedWindowPos > 0,
                    canStepNext = selectedWindowPos < windowIndices.lastIndex,
                    onStepPrevious = onStepPrevious,
                    onStepNext = onStepNext
                )
            } else if (!uiState.isLoading && uiState.points.isNotEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = BatteryColors.Surface),
                    border = BorderStroke(1.dp, BatteryColors.Border)
                ) {
                    Text(
                        text = "No matching data in this time window.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = BatteryColors.TextSecondary,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StackedChartsContainer(
    uiState: GraphUiState,
    windowIndices: List<Int>,
    selectedWindowPos: Int,
    onUpdateViewport: (Long, Long) -> Unit,
    onSelectPointAtTimestamp: (Long) -> Unit,
    onSelectWindowPosition: (Int) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val palette = LocalGraphPalette.current
    val viewStart = uiState.viewStartMs
    val viewEnd = uiState.viewEndMs
    val span = (viewEnd - viewStart).coerceAtLeast(1L)
    var chartWidthPx by remember { mutableFloatStateOf(800f) }

    val currentViewStart by rememberUpdatedState(viewStart)
    val currentViewEnd by rememberUpdatedState(viewEnd)
    val currentOnUpdateViewport by rememberUpdatedState(onUpdateViewport)
    val currentOnSelectAtTs by rememberUpdatedState(onSelectPointAtTimestamp)

    // Visible slice (+1 neighbor on each side for edge continuity across the window boundary)
    val visibleSlice = remember(uiState.points, viewStart, viewEnd) {
        if (uiState.points.isEmpty()) emptyList()
        else {
            val firstIdx = (GraphMath.findNearestIndex(uiState.points, viewStart) - 1).coerceAtLeast(0)
            val lastIdx = (GraphMath.findNearestIndex(uiState.points, viewEnd) + 1).coerceAtMost(uiState.points.lastIndex)
            uiState.points.subList(firstIdx, lastIdx + 1)
        }
    }

    val maxBuckets = max(120, (chartWidthPx / 2.5f).toInt())
    val orderedMetrics = uiState.orderedSelectedMetrics
    val valuePoint = uiState.selectedPoint ?: uiState.points.lastOrNull()

    // Keep gesture handling strictly on the chart panels ONLY so the Slider below
    // moves only the marker and never triggers graph panning.
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { chartWidthPx = (it.width - CHART_LEFT_PAD - CHART_RIGHT_PAD).coerceAtLeast(100f) }
                .pointerInput(uiState.currentDay.startMs) {
                val longPressTimeoutMs = viewConfiguration.longPressTimeoutMillis
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val downPos = down.position
                    val downTime = System.currentTimeMillis()
                    val plotW = (size.width - CHART_LEFT_PAD - CHART_RIGHT_PAD).coerceAtLeast(1f)

                    var isLongPressScrub = false
                    var isHorizontalPan = false
                    var movedBeyondSlop = false
                    val touchSlop = viewConfiguration.touchSlop

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) {
                            // Released: treat as tap if barely moved and not long-pressed
                            if (!movedBeyondSlop && !isLongPressScrub && !isHorizontalPan) {
                                val curStart = currentViewStart
                                val curSpan = (currentViewEnd - curStart).coerceAtLeast(1L)
                                val ratio = ((downPos.x - CHART_LEFT_PAD) / plotW).coerceIn(0f, 1f)
                                currentOnSelectAtTs(curStart + (ratio * curSpan).toLong())
                            }
                            break
                        }

                        if (pressed.size >= 2) {
                            // Multi-touch pinch zoom + pan across all panels simultaneously
                            movedBeyondSlop = true
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            val centroid = event.calculateCentroid(useCurrent = true)
                            if (zoom != 1f || pan.x != 0f) {
                                val curStart = currentViewStart
                                val curEnd = currentViewEnd
                                val curSpan = (curEnd - curStart).coerceAtLeast(1L)
                                val newSpan = (curSpan.toDouble() / zoom.coerceIn(0.6f, 2.0f).toDouble())
                                    .toLong()
                                    .coerceAtLeast(30_000L)
                                val anchorRatio = ((centroid.x - CHART_LEFT_PAD) / plotW).coerceIn(0f, 1f).toDouble()
                                val anchorTs = curStart + (curSpan.toDouble() * anchorRatio).toLong()
                                val panMs = ((-pan.x.toDouble() / plotW.toDouble()) * newSpan.toDouble()).toLong()
                                val newStart = anchorTs - (newSpan.toDouble() * anchorRatio).toLong() + panMs
                                currentOnUpdateViewport(newStart, newStart + newSpan)
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        } else {
                            val change = pressed.first()
                            val dx = change.position.x - downPos.x
                            val dy = change.position.y - downPos.y
                            val dist = kotlin.math.hypot(dx, dy)
                            val elapsed = System.currentTimeMillis() - downTime

                            if (!movedBeyondSlop && dist > touchSlop) {
                                movedBeyondSlop = true
                                if (abs(dx) > abs(dy) * 1.1f) {
                                    isHorizontalPan = true
                                } else {
                                    // Vertical swipe: let LazyColumn scroll naturally!
                                    break
                                }
                            }

                            if (!movedBeyondSlop && !isLongPressScrub && elapsed >= longPressTimeoutMs) {
                                isLongPressScrub = true
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val curStart = currentViewStart
                                val curSpan = (currentViewEnd - curStart).coerceAtLeast(1L)
                                val ratio = ((change.position.x - CHART_LEFT_PAD) / plotW).coerceIn(0f, 1f)
                                currentOnSelectAtTs(curStart + (ratio * curSpan).toLong())
                                change.consume()
                            } else if (isLongPressScrub) {
                                val curStart = currentViewStart
                                val curSpan = (currentViewEnd - curStart).coerceAtLeast(1L)
                                val ratio = ((change.position.x - CHART_LEFT_PAD) / plotW).coerceIn(0f, 1f)
                                currentOnSelectAtTs(curStart + (ratio * curSpan).toLong())
                                change.consume()
                            } else if (isHorizontalPan) {
                                val pan = event.calculatePan()
                                if (pan.x != 0f) {
                                    val curStart = currentViewStart
                                    val curEnd = currentViewEnd
                                    val curSpan = (curEnd - curStart).coerceAtLeast(1L)
                                    val panMs = ((-pan.x.toDouble() / plotW.toDouble()) * curSpan.toDouble()).toLong()
                                    currentOnUpdateViewport(curStart + panMs, curEnd + panMs)
                                    change.consume()
                                }
                            }
                        }
                    }
                }
            },
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        GraphMetric.entries.forEach { metric ->
            val isVisible = metric in uiState.selectedMetrics
            val isBottomPanel = orderedMetrics.lastOrNull() == metric
            AnimatedVisibility(
                visible = isVisible,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                MeasureChartPanel(
                    metric = metric,
                    visibleSlice = visibleSlice,
                    valuePoint = valuePoint,
                    selectedPoint = uiState.selectedPoint,
                    viewStart = viewStart,
                    viewEnd = viewEnd,
                    span = span,
                    maxBuckets = maxBuckets,
                    showCharging = uiState.showCharging,
                    showDischarging = uiState.showDischarging,
                    screenOnIntervalSec = uiState.screenOnIntervalSec,
                    screenOffIntervalSec = uiState.screenOffIntervalSec,
                    showTimeAxis = isBottomPanel
                )
            }
        }
        } // end gesture-listening chart panels Column

        // Thin custom track + crisp round handle slider (strictly bounded to visible window)
        Slider(
            value = if (windowIndices.size > 1) selectedWindowPos.coerceIn(0, windowIndices.lastIndex).toFloat() else 0f,
            onValueChange = { pos -> onSelectWindowPosition(pos.toInt()) },
            enabled = windowIndices.size > 1,
            valueRange = 0f..max(1, windowIndices.lastIndex).toFloat(),
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .padding(horizontal = 4.dp),
            thumb = {
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(
                            if (windowIndices.size > 1) BatteryColors.TextPrimary else BatteryColors.TextMuted
                        )
                )
            },
            track = { sliderState ->
                val range = (sliderState.valueRange.endInclusive - sliderState.valueRange.start).coerceAtLeast(1f)
                val fraction = ((sliderState.value - sliderState.valueRange.start) / range).coerceIn(0f, 1f)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(50))
                        .background(BatteryColors.Border)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .height(3.dp)
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (windowIndices.size > 1) palette.wiredCharging.copy(alpha = 0.8f) else BatteryColors.Border
                            )
                    )
                }
            }
        )

        // Time edge labels below the thin slider (matching mockup)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val edgeFmt = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
            Text(
                text = edgeFmt.format(Date(viewStart)),
                style = MaterialTheme.typography.labelSmall,
                color = BatteryColors.TextMuted
            )
            Text(
                text = edgeFmt.format(Date(viewEnd)),
                style = MaterialTheme.typography.labelSmall,
                color = BatteryColors.TextMuted
            )
        }
    }
}

@Composable
private fun MeasureChartPanel(
    metric: GraphMetric,
    visibleSlice: List<GraphPoint>,
    valuePoint: GraphPoint?,
    selectedPoint: GraphPoint?,
    viewStart: Long,
    viewEnd: Long,
    span: Long,
    maxBuckets: Int,
    showCharging: Boolean,
    showDischarging: Boolean,
    screenOnIntervalSec: Int,
    screenOffIntervalSec: Int,
    showTimeAxis: Boolean
) {
    val palette = LocalGraphPalette.current
    val panelAccent = accentForMetric(metric, palette)
    val plotBg = BatteryColors.PlotBg
    val gridColor = BatteryColors.GridLine
    val labelTextColorInt = if (BatteryColors.IsLight) {
        android.graphics.Color.parseColor("#475569")
    } else {
        android.graphics.Color.parseColor("#8A93A4")
    }
    val plotPoints = remember(
        visibleSlice,
        metric,
        viewStart,
        viewEnd,
        maxBuckets,
        screenOnIntervalSec,
        screenOffIntervalSec
    ) {
        GraphMath.decimatePreservingExtrema(
            points = visibleSlice,
            metric = metric,
            viewStartMs = viewStart,
            viewEndMs = viewEnd,
            maxBuckets = maxBuckets,
            screenOnIntervalSec = screenOnIntervalSec,
            screenOffIntervalSec = screenOffIntervalSec
        )
    }

    // Fit Y-axis strictly to the visible data matching active filters
    val (yMin, yMax) = remember(plotPoints, metric, showCharging, showDischarging) {
        if (metric == GraphMetric.PERCENT) {
            0f to 100f
        } else {
            var lo = Float.POSITIVE_INFINITY
            var hi = Float.NEGATIVE_INFINITY
            for (pt in plotPoints) {
                val ok = (pt.isCharging && showCharging) || (!pt.isCharging && showDischarging)
                if (!ok) continue
                val v = pt.valueFor(metric) ?: continue
                if (v < lo) lo = v
                if (v > hi) hi = v
            }
            if (lo.isInfinite() || hi.isInfinite()) {
                when (metric) {
                    GraphMetric.VOLTAGE -> 3.5f to 4.4f
                    GraphMetric.TEMP -> 20f to 45f
                    else -> 0f to 10f
                }
            } else if (lo == hi) {
                if (metric == GraphMetric.VOLTAGE) (lo - 0.05f) to (hi + 0.05f)
                else (lo - 1f) to (hi + 1f)
            } else {
                val pad = (hi - lo) * 0.14f
                if (metric == GraphMetric.VOLTAGE) {
                    (lo - pad) to (hi + pad)
                } else {
                    floor((lo - pad).toDouble()).toFloat() to ceil((hi + pad).toDouble()).toFloat()
                }
            }
        }
    }

    val yRange = (yMax - yMin).coerceAtLeast(0.1f)
    val panelHeight = if (showTimeAxis) 142.dp else 116.dp
    val bottomPad = if (showTimeAxis) 36f else 10f

    Column(modifier = Modifier.fillMaxWidth()) {
        // Panel header: Title (unit) on left, large value on right
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Text(
                text = when (metric) {
                    GraphMetric.PERCENT -> "Battery (%)"
                    GraphMetric.CURRENT -> "Current (mA)"
                    GraphMetric.VOLTAGE -> "Voltage (V)"
                    GraphMetric.POWER -> "Power (W)"
                    GraphMetric.TEMP -> "Temperature (°C)"
                },
                style = MaterialTheme.typography.bodySmall,
                color = panelAccent
            )
            Text(
                text = formatMetricLargeValue(valuePoint, metric),
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                color = BatteryColors.TextPrimary
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(panelHeight)
        ) {
            val plotW = (size.width - CHART_LEFT_PAD - CHART_RIGHT_PAD).coerceAtLeast(1f)
            val plotH = (size.height - 8f - bottomPad).coerceAtLeast(1f)
            val topPad = 8f

            fun xFor(ts: Long): Float = CHART_LEFT_PAD + ((ts - viewStart).toFloat() / span.toFloat()) * plotW
            fun yFor(v: Float): Float = topPad + (1f - ((v - yMin) / yRange).coerceIn(0f, 1f)) * plotH

            // Plot background
            drawRect(
                color = plotBg,
                topLeft = Offset(CHART_LEFT_PAD, topPad),
                size = Size(plotW, plotH)
            )

            // Temperature warning band above 40 °C
            if (metric == GraphMetric.TEMP && yMax > 40f) {
                val y40 = yFor(40f).coerceIn(topPad, topPad + plotH)
                if (y40 > topPad) {
                    drawRect(
                        color = palette.tempWarning,
                        topLeft = Offset(CHART_LEFT_PAD, topPad),
                        size = Size(plotW, y40 - topPad)
                    )
                    drawLine(
                        color = palette.tempWarning.copy(alpha = 0.75f),
                        start = Offset(CHART_LEFT_PAD, y40),
                        end = Offset(CHART_LEFT_PAD + plotW, y40),
                        strokeWidth = 1f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    )
                }
            }

            // Continuous merged screen-on shading blocks (eliminates thin vertical stripes)
            var blockStartX: Float? = null
            var blockEndX = 0f
            for (i in 1 until plotPoints.size) {
                val prev = plotPoints[i - 1]
                val curr = plotPoints[i]
                val isGap = GraphMath.isGapBetween(prev, curr, screenOnIntervalSec, screenOffIntervalSec)
                if (prev.isScreenOn && !isGap) {
                    val x1 = xFor(prev.timestampMs).coerceIn(CHART_LEFT_PAD, CHART_LEFT_PAD + plotW)
                    val x2 = xFor(curr.timestampMs).coerceIn(CHART_LEFT_PAD, CHART_LEFT_PAD + plotW)
                    if (x2 > x1) {
                        if (blockStartX == null) {
                            blockStartX = x1
                            blockEndX = x2
                        } else if (x1 <= blockEndX + 2.5f) {
                            blockEndX = max(blockEndX, x2)
                        } else {
                            drawRect(
                                color = palette.screenOnShade,
                                topLeft = Offset(blockStartX, topPad),
                                size = Size(blockEndX - blockStartX, plotH)
                            )
                            blockStartX = x1
                            blockEndX = x2
                        }
                    }
                } else if (blockStartX != null) {
                    drawRect(
                        color = palette.screenOnShade,
                        topLeft = Offset(blockStartX, topPad),
                        size = Size(blockEndX - blockStartX, plotH)
                    )
                    blockStartX = null
                }
            }
            if (blockStartX != null) {
                drawRect(
                    color = palette.screenOnShade,
                    topLeft = Offset(blockStartX, topPad),
                    size = Size(blockEndX - blockStartX, plotH)
                )
            }

            // Grid lines & Y-axis labels (3 clean ticks: min, mid, max)
            val textPaint = android.graphics.Paint().apply {
                color = labelTextColorInt
                textSize = 23f
                isAntiAlias = true
            }
            for (g in 0..2) {
                val frac = g / 2f
                val yVal = yMin + frac * yRange
                val yPos = yFor(yVal)
                drawLine(
                    color = gridColor,
                    start = Offset(CHART_LEFT_PAD, yPos),
                    end = Offset(CHART_LEFT_PAD + plotW, yPos),
                    strokeWidth = 1f
                )
                val label = when (metric) {
                    GraphMetric.PERCENT -> "${yVal.toInt()}"
                    GraphMetric.CURRENT -> "${yVal.toInt()}"
                    GraphMetric.VOLTAGE -> String.format(Locale.US, "%.2f", yVal)
                    GraphMetric.POWER -> String.format(Locale.US, "%.0f", yVal)
                    GraphMetric.TEMP -> String.format(Locale.US, "%.0f", yVal)
                }
                val tw = textPaint.measureText(label)
                drawContext.canvas.nativeCanvas.drawText(
                    label,
                    (CHART_LEFT_PAD - tw - 10f).coerceAtLeast(2f),
                    yPos + 8f,
                    textPaint
                )
            }

            // Zero line for Current & Power
            if ((metric == GraphMetric.CURRENT || metric == GraphMetric.POWER) && yMin < 0f && yMax > 0f) {
                val yZero = yFor(0f)
                drawLine(
                    color = Color(0xFF566070),
                    start = Offset(CHART_LEFT_PAD, yZero),
                    end = Offset(CHART_LEFT_PAD + plotW, yZero),
                    strokeWidth = 1.5f
                )
            }

            // Gap-aware filled areas & colored line segments
            val hasFill = metric == GraphMetric.PERCENT || metric == GraphMetric.CURRENT || metric == GraphMetric.POWER
            val baselineVal = if (metric == GraphMetric.CURRENT || metric == GraphMetric.POWER) 0f else yMin
            val baselineY = yFor(baselineVal.coerceIn(yMin, yMax))
            val fillAlpha = if (metric == GraphMetric.PERCENT) 0.16f else 0.28f

            for (idx in 1 until plotPoints.size) {
                val prev = plotPoints[idx - 1]
                val curr = plotPoints[idx]
                if (GraphMath.isGapBetween(prev, curr, screenOnIntervalSec, screenOffIntervalSec)) {
                    continue
                }
                val isChargingSeg = curr.isCharging
                if (isChargingSeg && !showCharging) continue
                if (!isChargingSeg && !showDischarging) continue

                val v1 = prev.valueFor(metric) ?: continue
                val v2 = curr.valueFor(metric) ?: continue
                val x1 = xFor(prev.timestampMs)
                val x2 = xFor(curr.timestampMs)
                if (x2 < CHART_LEFT_PAD || x1 > CHART_LEFT_PAD + plotW) continue

                val cx1 = x1.coerceIn(CHART_LEFT_PAD, CHART_LEFT_PAD + plotW)
                val cx2 = x2.coerceIn(CHART_LEFT_PAD, CHART_LEFT_PAD + plotW)
                val cy1 = yFor(v1)
                val cy2 = yFor(v2)
                val segColor = colorForPoint(curr, palette)

                if (hasFill && cx2 > cx1) {
                    val areaPath = Path().apply {
                        moveTo(cx1, baselineY)
                        lineTo(cx1, cy1)
                        lineTo(cx2, cy2)
                        lineTo(cx2, baselineY)
                        close()
                    }
                    drawPath(
                        path = areaPath,
                        color = segColor.copy(alpha = fillAlpha)
                    )
                }

                drawLine(
                    color = segColor,
                    start = Offset(cx1, cy1),
                    end = Offset(cx2, cy2),
                    strokeWidth = 3.2f,
                    cap = StrokeCap.Round
                )
            }

            // Synced dashed vertical marker line + dot
            if (selectedPoint != null && selectedPoint.timestampMs in viewStart..viewEnd) {
                val sx = xFor(selectedPoint.timestampMs)
                drawLine(
                    color = palette.markerLine,
                    start = Offset(sx, topPad),
                    end = Offset(sx, topPad + plotH),
                    strokeWidth = 2.2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                )
                val sv = selectedPoint.valueFor(metric)
                if (sv != null) {
                    val sy = yFor(sv)
                    val dotColor = colorForPoint(selectedPoint, palette)
                    drawCircle(color = Color.White, radius = 8f, center = Offset(sx, sy))
                    drawCircle(color = dotColor, radius = 5.5f, center = Offset(sx, sy))
                }
            }

            // Shared X-axis time labels on the bottom panel only
            if (showTimeAxis) {
                val timeFmt = SimpleDateFormat("h:mm a", Locale.getDefault())
                val ticks = 4
                for (t in 0..ticks) {
                    val frac = t / ticks.toFloat()
                    val ts = viewStart + (span * frac).toLong()
                    val x = CHART_LEFT_PAD + frac * plotW
                    val label = timeFmt.format(Date(ts))
                    val tw = textPaint.measureText(label)
                    val drawX = (x - tw / 2f).coerceIn(CHART_LEFT_PAD, size.width - tw - 2f)
                    drawContext.canvas.nativeCanvas.drawText(label, drawX, size.height - 6f, textPaint)
                }
            }
        }
    }
}

@Composable
private fun PillChip(
    label: String,
    selected: Boolean,
    selectedBorderColor: Color,
    selectedFillColor: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) selectedFillColor else BatteryColors.Surface,
        border = BorderStroke(1.2.dp, if (selected) selectedBorderColor else BatteryColors.Border),
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) BatteryColors.TextPrimary else BatteryColors.TextSecondary,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun StateToggleChip(
    label: String,
    dotColor: Color,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) dotColor.copy(alpha = 0.16f) else BatteryColors.Surface,
        border = BorderStroke(1.3.dp, if (selected) dotColor else BatteryColors.Border),
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (selected) dotColor else BatteryColors.TextMuted)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) dotColor else BatteryColors.TextMuted
            )
        }
    }
}

@Composable
private fun MeasurePillChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) Color(0xFF1D2430) else BatteryColors.Surface,
        border = BorderStroke(1.2.dp, if (selected) Color.White.copy(alpha = 0.85f) else BatteryColors.Border),
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = if (selected) "✓ $label" else label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            color = if (selected) BatteryColors.TextPrimary else BatteryColors.TextSecondary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun PointDetailsCard(
    point: GraphPoint,
    context: GraphPointContext,
    canStepPrev: Boolean,
    canStepNext: Boolean,
    onStepPrevious: () -> Unit,
    onStepNext: () -> Unit
) {
    val palette = LocalGraphPalette.current
    val contextRes = LocalContext.current
    val resolvedAppName = remember(point.foregroundApp) {
        val pkg = point.foregroundApp
        if (pkg.isNullOrBlank()) null
        else try {
            val pm = contextRes.packageManager
            val info = pm.getApplicationInfo(pkg, 0)
            pm.getApplicationLabel(info).toString()
        } catch (_: Throwable) {
            pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }
        }
    }
    val accent = colorForPoint(point, palette)
    val stateLabel = if (point.isCharging) "Charging" else "Discharging"
    val timeStr = SimpleDateFormat("h:mm:ss a", Locale.getDefault()).format(Date(point.timestampMs))
    val dateStr = SimpleDateFormat("EEE, MMM d, yyyy", Locale.getDefault()).format(Date(point.timestampMs))

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = BatteryColors.Surface),
        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.7f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$stateLabel · $timeStr",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                    Text(
                        text = if (point.isAveragedMinute) "$dateStr · 1-min avg" else dateStr,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (point.isAveragedMinute) BatteryColors.Warning else BatteryColors.TextSecondary
                    )
                }

                // Exact prev / next arrows inside Details card header (matching mockup)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF202632),
                        modifier = Modifier.size(34.dp)
                    ) {
                        IconButton(onClick = onStepPrevious, enabled = canStepPrev) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = "Previous sample",
                                tint = if (canStepPrev) BatteryColors.TextPrimary else BatteryColors.TextMuted
                            )
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF202632),
                        modifier = Modifier.size(34.dp)
                    ) {
                        IconButton(onClick = onStepNext, enabled = canStepNext) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Next sample",
                                tint = if (canStepNext) BatteryColors.TextPrimary else BatteryColors.TextMuted
                            )
                        }
                    }
                }
            }

            // Row 1: Battery, Current, Voltage
            Row(modifier = Modifier.fillMaxWidth()) {
                GraphDetailItem("Battery", String.format(Locale.US, "%.0f%%", point.batteryPercent), Modifier.weight(1f))
                GraphDetailItem(
                    "Current",
                    point.currentMa?.let {
                        val sign = if (it > 0f) "+" else ""
                        String.format(Locale.US, "%s%.0f mA", sign, it)
                    } ?: "Not available",
                    Modifier.weight(1f)
                )
                GraphDetailItem(
                    "Voltage",
                    String.format(Locale.US, "%.2f V", point.voltageMv / 1000f),
                    Modifier.weight(1f)
                )
            }

            // Row 2: Power, Temperature, Screen
            Row(modifier = Modifier.fillMaxWidth()) {
                GraphDetailItem(
                    "Power",
                    point.powerWatts?.let {
                        val sign = if (it > 0f) "+" else ""
                        String.format(Locale.US, "%s%.1f W", sign, it)
                    } ?: "Not available",
                    Modifier.weight(1f)
                )
                GraphDetailItem("Temperature", String.format(Locale.US, "%.1f °C", point.temperatureC), Modifier.weight(1f))
                GraphDetailItem("Screen", if (point.isScreenOn) "On" else "Off", Modifier.weight(1f))
            }

            HorizontalDivider(color = BatteryColors.Border)

            if (point.isCharging) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    val startStr = if (context.sessionStartMs != null && context.sessionStartPercent != null) {
                        val t = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(context.sessionStartMs))
                        "${context.sessionStartPercent.toInt()}% · $t"
                    } else "Not available"
                    GraphDetailItem("Session start", startStr, Modifier.weight(1f))
                    GraphDetailItem(
                        "Gained",
                        context.gainedSoFarPercent?.let { "+${it.toInt()}%" } ?: "Not available",
                        Modifier.weight(1f)
                    )
                    GraphDetailItem(
                        "Speed",
                        context.chargeSpeedPerHour?.let { String.format(Locale.US, "%.0f %%/h", it) } ?: "Calculating...",
                        Modifier.weight(1f)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth()) {
                    GraphDetailItem(
                        "Time to full",
                        when {
                            point.batteryPercent >= 100f -> "Full"
                            context.estimatedTimeToFullMs != null -> "~" + formatGraphDuration(context.estimatedTimeToFullMs)
                            else -> "Calculating..."
                        },
                        Modifier.weight(1f)
                    )
                    GraphDetailItem(
                        "Charger",
                        point.chargerType ?: "Unknown",
                        Modifier.weight(1f)
                    )
                    GraphDetailItem(
                        "Foreground app",
                        resolvedAppName ?: if (!point.isScreenOn) "None" else "Not available",
                        Modifier.weight(1f)
                    )
                }
            } else {
                Row(modifier = Modifier.fillMaxWidth()) {
                    GraphDetailItem(
                        "% used since charge",
                        context.percentUsedSinceLastCharge?.let { String.format(Locale.US, "%.0f%%", it) } ?: "Not available",
                        Modifier.weight(1f)
                    )
                    GraphDetailItem(
                        "Drain",
                        context.localDrainPerHour?.let { String.format(Locale.US, "%.1f %%/h", it) } ?: "Calculating...",
                        Modifier.weight(1f)
                    )
                    GraphDetailItem(
                        "Foreground app",
                        resolvedAppName ?: if (!point.isScreenOn) "None" else "Not available",
                        Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun GraphDetailItem(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier.padding(end = 6.dp)) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = BatteryColors.TextMuted)
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = BatteryColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun LegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = BatteryColors.TextSecondary
        )
    }
}

private fun formatMetricLargeValue(point: GraphPoint?, metric: GraphMetric): String {
    if (point == null) return "--"
    return when (metric) {
        GraphMetric.PERCENT -> String.format(Locale.US, "%.0f%%", point.batteryPercent)
        GraphMetric.CURRENT -> point.currentMa?.let {
            val sign = if (it > 0f) "+" else ""
            String.format(Locale.US, "%s%.0f mA", sign, it)
        } ?: "Not available"
        GraphMetric.VOLTAGE -> String.format(Locale.US, "%.2f V", point.voltageMv / 1000f)
        GraphMetric.POWER -> point.powerWatts?.let {
            val sign = if (it > 0f) "+" else ""
            String.format(Locale.US, "%s%.1f W", sign, it)
        } ?: "Not available"
        GraphMetric.TEMP -> String.format(Locale.US, "%.1f °C", point.temperatureC)
    }
}

private fun formatGraphDuration(durationMs: Long): String {
    val totalMin = (durationMs / 60_000L).coerceAtLeast(0L)
    val hours = totalMin / 60L
    val mins = totalMin % 60L
    return when {
        hours > 0L -> "${hours}h ${mins}m"
        totalMin > 0L -> "${mins} min"
        else -> "${(durationMs / 1000L).coerceAtLeast(0L)}s"
    }
}
