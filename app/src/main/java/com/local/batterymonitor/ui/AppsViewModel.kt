package com.local.batterymonitor.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.local.batterymonitor.data.AppCategoryEntity
import com.local.batterymonitor.data.AppCategoryOverrideEntity
import com.local.batterymonitor.data.BatteryDatabase
import com.local.batterymonitor.data.BuiltInCategories
import com.local.batterymonitor.graph.GraphDayBounds
import com.local.batterymonitor.graph.GraphMath
import com.local.batterymonitor.graph.GraphRange
import com.local.batterymonitor.usage.AppsAnalyticsRepository
import com.local.batterymonitor.usage.AppsWindowReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

enum class AppsSortColumn {
    NAME,
    SCREEN_TIME,
    DRAIN_MAH,
    SHARE,
    DRAIN_PER_HOUR
}

data class AppsUiState(
    val days: List<GraphDayBounds> = GraphMath.buildLast7Days(),
    val selectedDayIndex: Int = 0, // 0 = Today
    val selectedRange: GraphRange = GraphRange.H24,
    val windowStartMs: Long = 0L,
    val windowEndMs: Long = 0L,
    val showSystemApps: Boolean = false,
    val selectedCategoryId: String? = null, // null = Level 1 (All categories)
    val sortColumn: AppsSortColumn = AppsSortColumn.DRAIN_MAH,
    val sortAscending: Boolean = false,
    val isLoading: Boolean = true,
    val report: AppsWindowReport? = null
) {
    val currentDay: GraphDayBounds get() = days.getOrElse(selectedDayIndex) { days.first() }
}

class AppsViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val repository = AppsAnalyticsRepository(appContext)
    private val categoryDao = BatteryDatabase.getInstance(appContext).appCategoryDao()

    val categories: StateFlow<List<AppCategoryEntity>> = categoryDao.observeCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BuiltInCategories.ALL)

    private val _uiState = MutableStateFlow(AppsUiState())
    val uiState: StateFlow<AppsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            repository.ensureBuiltInCategoriesSeeded()
        }
        selectDay(0)
    }

    fun refresh() {
        repository.clearClassifierCache()
        val state = _uiState.value
        val updatedDays = GraphMath.buildLast7Days()
        val day = updatedDays.getOrElse(state.selectedDayIndex) { updatedDays.first() }
        val (start, end) = if (state.windowEndMs > state.windowStartMs &&
            state.windowStartMs >= day.startMs &&
            state.windowEndMs <= day.endMs
        ) {
            state.windowStartMs to state.windowEndMs
        } else {
            defaultWindowFor(day, state.selectedRange, isToday = state.selectedDayIndex == 0)
        }
        loadWindow(updatedDays, state.selectedDayIndex, state.selectedRange, start, end, state.showSystemApps)
    }

    fun selectDay(index: Int) {
        val days = GraphMath.buildLast7Days()
        val clamped = index.coerceIn(0, days.lastIndex)
        val day = days[clamped]
        val range = _uiState.value.selectedRange
        val (start, end) = defaultWindowFor(day, range, isToday = clamped == 0)
        _uiState.value = _uiState.value.copy(selectedCategoryId = null)
        loadWindow(days, clamped, range, start, end, _uiState.value.showSystemApps)
    }

    fun selectRange(range: GraphRange) {
        val state = _uiState.value
        val day = state.currentDay
        val (start, end) = defaultWindowFor(day, range, isToday = state.selectedDayIndex == 0)
        loadWindow(state.days, state.selectedDayIndex, range, start, end, state.showSystemApps)
    }

    fun stepWindowPrevious() {
        val state = _uiState.value
        val day = state.currentDay
        val span = state.selectedRange.durationMs
        if (state.selectedRange == GraphRange.H24) return
        val newStart = (state.windowStartMs - span).coerceAtLeast(day.startMs)
        val newEnd = (newStart + span).coerceAtMost(day.endMs)
        loadWindow(state.days, state.selectedDayIndex, state.selectedRange, newStart, newEnd, state.showSystemApps)
    }

    fun stepWindowNext() {
        val state = _uiState.value
        val day = state.currentDay
        val span = state.selectedRange.durationMs
        if (state.selectedRange == GraphRange.H24) return
        val maxEnd = if (state.selectedDayIndex == 0) {
            System.currentTimeMillis().coerceIn(day.startMs + span, day.endMs)
        } else {
            day.endMs
        }
        val newEnd = (state.windowEndMs + span).coerceAtMost(maxEnd)
        val newStart = (newEnd - span).coerceAtLeast(day.startMs)
        loadWindow(state.days, state.selectedDayIndex, state.selectedRange, newStart, newEnd, state.showSystemApps)
    }

    fun toggleShowSystemApps(show: Boolean) {
        val state = _uiState.value
        loadWindow(state.days, state.selectedDayIndex, state.selectedRange, state.windowStartMs, state.windowEndMs, show)
    }

    fun drillIntoCategory(categoryId: String) {
        _uiState.value = _uiState.value.copy(selectedCategoryId = categoryId)
    }

    fun navigateBackToAllCategories() {
        _uiState.value = _uiState.value.copy(selectedCategoryId = null)
    }

    fun toggleSort(column: AppsSortColumn) {
        val state = _uiState.value
        if (state.sortColumn == column) {
            _uiState.value = state.copy(sortAscending = !state.sortAscending)
        } else {
            _uiState.value = state.copy(sortColumn = column, sortAscending = (column == AppsSortColumn.NAME))
        }
    }

    fun assignAppCategory(packageName: String, categoryId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            categoryDao.setOverride(AppCategoryOverrideEntity(packageName, categoryId))
            refresh()
        }
    }

    fun assignMultipleAppsCategory(packageNames: List<String>, categoryId: String) {
        if (packageNames.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            packageNames.forEach { pkg ->
                categoryDao.setOverride(AppCategoryOverrideEntity(pkg, categoryId))
            }
            refresh()
        }
    }

    fun addCustomCategory(rawName: String) {
        val name = rawName.trim()
        if (name.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val existing = categoryDao.getCategories()
            val nextOrder = (existing.maxOfOrNull { it.sortOrder } ?: 7) + 1
            val id = "custom_${UUID.randomUUID().toString().take(8)}"
            categoryDao.upsertCategory(AppCategoryEntity(id, name, isBuiltIn = false, sortOrder = nextOrder))
            refresh()
        }
    }

    fun renameCustomCategory(id: String, rawName: String) {
        val name = rawName.trim()
        if (name.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            categoryDao.renameCategory(id, name)
            refresh()
        }
    }

    fun deleteCustomCategory(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            categoryDao.reassignCategory(id, BuiltInCategories.OTHER)
            categoryDao.deleteCustomCategory(id)
            if (_uiState.value.selectedCategoryId == id) {
                _uiState.value = _uiState.value.copy(selectedCategoryId = null)
            }
            refresh()
        }
    }

    private fun defaultWindowFor(day: GraphDayBounds, range: GraphRange, isToday: Boolean): Pair<Long, Long> {
        if (range == GraphRange.H24) return day.startMs to day.endMs
        val span = range.durationMs
        val end = if (isToday) {
            val now = System.currentTimeMillis()
            // Snap to the latest slot ending at/after now rounded down to 1 minute
            now.coerceIn(day.startMs + span, day.endMs)
        } else {
            day.endMs
        }
        val start = (end - span).coerceAtLeast(day.startMs)
        return start to end
    }

    private fun loadWindow(
        days: List<GraphDayBounds>,
        dayIndex: Int,
        range: GraphRange,
        startMs: Long,
        endMs: Long,
        showSystemApps: Boolean
    ) {
        _uiState.value = _uiState.value.copy(
            days = days,
            selectedDayIndex = dayIndex,
            selectedRange = range,
            windowStartMs = startMs,
            windowEndMs = endMs,
            showSystemApps = showSystemApps,
            isLoading = true
        )
        viewModelScope.launch(Dispatchers.IO) {
            val report = repository.computeWindowReport(startMs, endMs, showSystemApps)
            val currentSelectedCat = _uiState.value.selectedCategoryId
            val validCat = if (currentSelectedCat != null && report.categories.any { it.categoryId == currentSelectedCat }) {
                currentSelectedCat
            } else {
                null
            }
            _uiState.value = _uiState.value.copy(
                isLoading = false,
                report = report,
                selectedCategoryId = validCat
            )
        }
    }
}
