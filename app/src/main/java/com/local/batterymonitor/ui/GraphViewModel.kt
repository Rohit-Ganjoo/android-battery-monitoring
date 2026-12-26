package com.local.batterymonitor.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.local.batterymonitor.data.AppPreferences
import com.local.batterymonitor.data.BatteryDatabase
import com.local.batterymonitor.graph.GraphDayBounds
import com.local.batterymonitor.graph.GraphMath
import com.local.batterymonitor.graph.GraphMetric
import com.local.batterymonitor.graph.GraphPoint
import com.local.batterymonitor.graph.GraphPointContext
import com.local.batterymonitor.graph.GraphRange
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs

data class GraphUiState(
    val days: List<GraphDayBounds> = GraphMath.buildLast7Days(),
    val selectedDayIndex: Int = 0, // 0 = Today
    val selectedRange: GraphRange = GraphRange.H24,
    val selectedMetrics: Set<GraphMetric> = setOf(GraphMetric.PERCENT),
    val showCharging: Boolean = true,
    val showDischarging: Boolean = true,
    val isLoading: Boolean = true,
    val points: List<GraphPoint> = emptyList(),
    val includesAveragedMinuteData: Boolean = false,
    val viewStartMs: Long = 0L,
    val viewEndMs: Long = 0L,
    val selectedPointIndex: Int = -1,
    val userPlacedMarker: Boolean = false,
    val selectedPointContext: GraphPointContext = GraphPointContext(),
    val screenOnIntervalSec: Int = 1,
    val screenOffIntervalSec: Int = 60
) {
    val currentDay: GraphDayBounds get() = days.getOrElse(selectedDayIndex) { days.first() }

    /** Ordered list of active measure panels (always in canonical order). */
    val orderedSelectedMetrics: List<GraphMetric>
        get() = GraphMetric.entries.filter { it in selectedMetrics }

    fun isPointFilterVisible(point: GraphPoint): Boolean =
        (point.isCharging && showCharging) || (!point.isCharging && showDischarging)

    /**
     * STRICTLY indices of samples that are BOTH inside [viewStartMs, viewEndMs]
     * AND match the Charging/Discharging filter.
     * The slider, marker, arrows, and details panel ALL operate on this list.
     */
    val windowIndices: List<Int>
        get() {
            if (points.isEmpty() || viewEndMs <= viewStartMs) return emptyList()
            val result = ArrayList<Int>()
            for (i in points.indices) {
                val p = points[i]
                if (p.timestampMs < viewStartMs) continue
                if (p.timestampMs > viewEndMs) break
                if (isPointFilterVisible(p)) {
                    result.add(i)
                }
            }
            return result
        }

    val selectedPoint: GraphPoint?
        get() {
            val pt = points.getOrNull(selectedPointIndex) ?: return null
            if (pt.timestampMs !in viewStartMs..viewEndMs) return null
            if (!isPointFilterVisible(pt)) return null
            return pt
        }
}

class GraphViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val dao = BatteryDatabase.getInstance(appContext).batteryDao()
    private val prefs = AppPreferences(appContext)

    private val _uiState = MutableStateFlow(GraphUiState())
    val uiState: StateFlow<GraphUiState> = _uiState.asStateFlow()

    init {
        loadDay(daysAgoIndex = 0, jumpToLatest = true)
    }

    fun refreshIfToday() {
        val current = _uiState.value
        val updatedDays = GraphMath.buildLast7Days()
        _uiState.value = current.copy(
            days = updatedDays,
            screenOnIntervalSec = prefs.screenOnIntervalSec,
            screenOffIntervalSec = prefs.screenOffIntervalSec
        )
        if (current.selectedDayIndex == 0) {
            loadDay(daysAgoIndex = 0, jumpToLatest = false)
        }
    }

    fun selectDay(index: Int) {
        val clamped = index.coerceIn(0, _uiState.value.days.lastIndex)
        loadDay(daysAgoIndex = clamped, jumpToLatest = (clamped == 0))
    }

    fun selectRange(range: GraphRange) {
        val state = _uiState.value
        val day = state.currentDay
        val (newStart, newEnd) = computeRangeWindow(
            day = day,
            range = range,
            latestPointMs = state.points.lastOrNull()?.timestampMs,
            isToday = state.selectedDayIndex == 0
        )
        val updated = state.copy(
            selectedRange = range,
            viewStartMs = newStart,
            viewEndMs = newEnd
        )
        _uiState.value = reconcileMarkerWithWindow(updated, preferLatest = false)
    }

    fun jumpToNow() {
        val state = _uiState.value
        val updatedDays = GraphMath.buildLast7Days()
        if (state.selectedDayIndex != 0) {
            _uiState.value = state.copy(days = updatedDays, userPlacedMarker = false)
            loadDay(daysAgoIndex = 0, jumpToLatest = true)
        } else {
            val day = updatedDays.first()
            val latestMs = state.points.lastOrNull()?.timestampMs ?: System.currentTimeMillis()
            val span = (state.viewEndMs - state.viewStartMs).coerceIn(30_000L, day.endMs - day.startMs)
            val newEnd = latestMs.coerceIn(day.startMs + span, day.endMs)
            val newStart = (newEnd - span).coerceAtLeast(day.startMs)
            val updated = state.copy(
                days = updatedDays,
                viewStartMs = newStart,
                viewEndMs = newEnd,
                userPlacedMarker = false
            )
            _uiState.value = reconcileMarkerWithWindow(updated, preferLatest = true)
        }
    }

    fun toggleMetric(metric: GraphMetric) {
        val state = _uiState.value
        val current = state.selectedMetrics
        val next = if (metric in current) {
            // Keep at least one measure selected
            if (current.size <= 1) current else current - metric
        } else {
            current + metric
        }
        _uiState.value = state.copy(selectedMetrics = next)
    }

    fun toggleChargingFilter() {
        val state = _uiState.value
        if (state.showCharging && !state.showDischarging) return
        val updated = state.copy(showCharging = !state.showCharging)
        _uiState.value = reconcileMarkerWithWindow(updated, preferLatest = false)
    }

    fun toggleDischargingFilter() {
        val state = _uiState.value
        if (state.showDischarging && !state.showCharging) return
        val updated = state.copy(showDischarging = !state.showDischarging)
        _uiState.value = reconcileMarkerWithWindow(updated, preferLatest = false)
    }

    fun updateViewport(startMs: Long, endMs: Long) {
        val state = _uiState.value
        val day = state.currentDay
        val daySpan = (day.endMs - day.startMs).coerceAtLeast(30_000L)
        val minSpan = 30_000L
        val span = (endMs - startMs).coerceIn(minSpan, daySpan)
        val clampedStart = startMs.coerceIn(day.startMs, day.endMs - span)
        val clampedEnd = (clampedStart + span).coerceAtMost(day.endMs)
        val updated = state.copy(viewStartMs = clampedStart, viewEndMs = clampedEnd)
        _uiState.value = reconcileMarkerWithWindow(updated, preferLatest = false)
    }

    fun selectPointAtTimestamp(timestampMs: Long, byUser: Boolean = true) {
        val state = _uiState.value
        val window = state.windowIndices
        if (window.isEmpty()) return
        val bestIdx = window.minByOrNull { abs(state.points[it].timestampMs - timestampMs) } ?: return
        applySelectedIndex(bestIdx, byUser = byUser)
    }

    /** Moves ONLY the marker within [GraphUiState.windowIndices]. Never changes zoom or range. */
    fun selectWindowPosition(windowPos: Int) {
        val state = _uiState.value
        val window = state.windowIndices
        if (window.isEmpty()) return
        val idx = window[windowPos.coerceIn(0, window.lastIndex)]
        applySelectedIndex(idx, byUser = true)
    }

    fun stepPrevious() {
        val state = _uiState.value
        val window = state.windowIndices
        if (window.isEmpty()) return
        val curPos = window.indexOf(state.selectedPointIndex)
        val nextPos = if (curPos <= 0) 0 else curPos - 1
        applySelectedIndex(window[nextPos], byUser = true)
    }

    fun stepNext() {
        val state = _uiState.value
        val window = state.windowIndices
        if (window.isEmpty()) return
        val curPos = window.indexOf(state.selectedPointIndex)
        val nextPos = if (curPos < 0) 0 else (curPos + 1).coerceAtMost(window.lastIndex)
        applySelectedIndex(window[nextPos], byUser = true)
    }

    private fun applySelectedIndex(index: Int, byUser: Boolean) {
        val state = _uiState.value
        if (index !in state.points.indices) return
        val ctx = GraphMath.computeContextForPoint(
            points = state.points,
            index = index,
            screenOnIntervalSec = prefs.screenOnIntervalSec,
            screenOffIntervalSec = prefs.screenOffIntervalSec
        )
        _uiState.value = state.copy(
            selectedPointIndex = index,
            selectedPointContext = ctx,
            userPlacedMarker = byUser || state.userPlacedMarker
        )
    }

    /**
     * Ensures the marker strictly lies inside [state.windowIndices].
     * If the current marker falls outside the window (due to range, day, zoom, or filter change),
     * snaps it to the nearest visible sample inside the window.
     */
    private fun reconcileMarkerWithWindow(state: GraphUiState, preferLatest: Boolean): GraphUiState {
        val window = state.windowIndices
        if (window.isEmpty()) {
            return state.copy(
                selectedPointIndex = -1,
                selectedPointContext = GraphPointContext()
            )
        }
        val currentIdx = state.selectedPointIndex
        if (!preferLatest && currentIdx in window) {
            // Keep marker where the user placed it
            val ctx = GraphMath.computeContextForPoint(
                points = state.points,
                index = currentIdx,
                screenOnIntervalSec = prefs.screenOnIntervalSec,
                screenOffIntervalSec = prefs.screenOffIntervalSec
            )
            return state.copy(selectedPointContext = ctx)
        }
        val targetIdx = if (preferLatest || currentIdx !in state.points.indices) {
            window.last()
        } else {
            val targetTs = state.points[currentIdx].timestampMs
            window.minByOrNull { abs(state.points[it].timestampMs - targetTs) } ?: window.last()
        }
        val ctx = GraphMath.computeContextForPoint(
            points = state.points,
            index = targetIdx,
            screenOnIntervalSec = prefs.screenOnIntervalSec,
            screenOffIntervalSec = prefs.screenOffIntervalSec
        )
        return state.copy(
            selectedPointIndex = targetIdx,
            selectedPointContext = ctx
        )
    }

    private fun loadDay(daysAgoIndex: Int, jumpToLatest: Boolean) {
        val currentState = _uiState.value
        val days = GraphMath.buildLast7Days()
        val day = days.getOrElse(daysAgoIndex) { days.first() }
        val onSec = prefs.screenOnIntervalSec
        val offSec = prefs.screenOffIntervalSec
        val prevLatestMs = currentState.points.lastOrNull()?.timestampMs

        _uiState.value = currentState.copy(
            days = days,
            selectedDayIndex = daysAgoIndex,
            isLoading = currentState.selectedDayIndex != daysAgoIndex || currentState.points.isEmpty(),
            screenOnIntervalSec = onSec,
            screenOffIntervalSec = offSec
        )

        viewModelScope.launch(Dispatchers.IO) {
            val rawRows = dao.getRawInRange(day.startMs, day.endMs)
            val minuteRows = dao.getMinuteInRange(day.startMs, day.endMs)

            val combined = if (minuteRows.isEmpty()) {
                rawRows.map { GraphMath.fromRaw(it) }
            } else {
                val rawMinTs = rawRows.firstOrNull()?.timestampMs ?: Long.MAX_VALUE
                val olderMinutes = minuteRows.filter { it.minuteTimestampMs < rawMinTs }
                olderMinutes.map { GraphMath.fromMinute(it) } + rawRows.map { GraphMath.fromRaw(it) }
            }

            val hasMinute = combined.any { it.isAveragedMinute }
            val latestMs = combined.lastOrNull()?.timestampMs

            val wasFollowingLiveEdge = daysAgoIndex == 0 &&
                currentState.selectedDayIndex == 0 &&
                prevLatestMs != null &&
                currentState.viewEndMs >= prevLatestMs - 15_000L

            val (viewStart, viewEnd) = when {
                jumpToLatest || currentState.selectedDayIndex != daysAgoIndex || currentState.viewEndMs <= currentState.viewStartMs -> {
                    computeRangeWindow(
                        day = day,
                        range = currentState.selectedRange,
                        latestPointMs = latestMs,
                        isToday = daysAgoIndex == 0
                    )
                }
                wasFollowingLiveEdge && latestMs != null && latestMs > currentState.viewEndMs -> {
                    val span = (currentState.viewEndMs - currentState.viewStartMs).coerceIn(30_000L, day.endMs - day.startMs)
                    val newEnd = latestMs.coerceIn(day.startMs + span, day.endMs)
                    val newStart = (newEnd - span).coerceAtLeast(day.startMs)
                    newStart to newEnd
                }
                else -> {
                    currentState.viewStartMs.coerceIn(day.startMs, day.endMs) to
                        currentState.viewEndMs.coerceIn(day.startMs, day.endMs)
                }
            }

            val updated = _uiState.value.copy(
                isLoading = false,
                points = combined,
                includesAveragedMinuteData = hasMinute,
                viewStartMs = viewStart,
                viewEndMs = viewEnd
            )
            // Only jump marker to latest when user hasn't placed one manually (or when switching day/Now)
            val preferLatest = jumpToLatest || currentState.selectedDayIndex != daysAgoIndex || !updated.userPlacedMarker
            _uiState.value = reconcileMarkerWithWindow(updated, preferLatest = preferLatest)
        }
    }

    private fun computeRangeWindow(
        day: GraphDayBounds,
        range: GraphRange,
        latestPointMs: Long?,
        isToday: Boolean
    ): Pair<Long, Long> {
        if (range == GraphRange.H24) {
            return day.startMs to day.endMs
        }
        val anchorEnd = if (isToday && latestPointMs != null) {
            latestPointMs.coerceIn(day.startMs, day.endMs)
        } else {
            day.endMs
        }
        val start = (anchorEnd - range.durationMs).coerceAtLeast(day.startMs)
        val end = (start + range.durationMs).coerceAtMost(day.endMs)
        return start to end
    }
}
