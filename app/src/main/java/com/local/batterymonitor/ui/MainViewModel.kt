package com.local.batterymonitor.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.local.batterymonitor.battery.BatteryDetails
import com.local.batterymonitor.battery.CurrentCalibrator
import com.local.batterymonitor.battery.DischargeStats
import com.local.batterymonitor.battery.DischargeStatsCalculator
import com.local.batterymonitor.data.AppPreferences
import com.local.batterymonitor.data.BatteryDatabase
import com.local.batterymonitor.data.BatteryReadingRaw
import com.local.batterymonitor.service.BatteryMonitorService
import com.local.batterymonitor.ui.theme.AppThemeId
import com.local.batterymonitor.ui.theme.GraphColorKey
import com.local.batterymonitor.ui.theme.GraphPalette
import com.local.batterymonitor.usage.AppUsageRow
import com.local.batterymonitor.usage.AppsAnalyticsRepository
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PermissionState(
    val notificationsGranted: Boolean = false,
    val batteryUnrestricted: Boolean = false,
    val usageAccessGranted: Boolean = false
)

data class OverviewSparkData(
    val currentSeries: List<Float> = emptyList(),
    val powerSeries: List<Float> = emptyList(),
    val tempSeries: List<Float> = emptyList(),
    val minVoltageV: Float? = null,
    val maxVoltageV: Float? = null,
    val minTempC: Float? = null,
    val maxTempC: Float? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val prefs = AppPreferences(appContext)
    private val dao = BatteryDatabase.getInstance(appContext).batteryDao()
    private val appsRepo = AppsAnalyticsRepository(appContext)

    val isServiceRunning: StateFlow<Boolean> = BatteryMonitorService.isRunning
    val latestReading: StateFlow<BatteryReadingRaw?> = BatteryMonitorService.latestReading
    val overviewCurrentMa: StateFlow<Float?> = BatteryMonitorService.overviewCurrentMa
    val latestDetails: StateFlow<BatteryDetails?> = BatteryMonitorService.latestDetails
    val calibrationStatus: StateFlow<CurrentCalibrator.CalibrationStatus> = BatteryMonitorService.calibrationStatus

    val rawCount: StateFlow<Int> = dao.observeRawCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val minuteCount: StateFlow<Int> = dao.observeMinuteCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private val _screenOnIntervalSec = MutableStateFlow(prefs.screenOnIntervalSec)
    val screenOnIntervalSec: StateFlow<Int> = _screenOnIntervalSec.asStateFlow()

    private val _screenOffIntervalSec = MutableStateFlow(prefs.screenOffIntervalSec)
    val screenOffIntervalSec: StateFlow<Int> = _screenOffIntervalSec.asStateFlow()

    private val _permissions = MutableStateFlow(readPermissions())
    val permissions: StateFlow<PermissionState> = _permissions.asStateFlow()

    private val _dischargeStats = MutableStateFlow<DischargeStats?>(null)
    val dischargeStats: StateFlow<DischargeStats?> = _dischargeStats.asStateFlow()

    private val _top3Apps = MutableStateFlow<List<AppUsageRow>>(emptyList())
    val top3Apps: StateFlow<List<AppUsageRow>> = _top3Apps.asStateFlow()

    private val _overviewSparkData = MutableStateFlow(OverviewSparkData())
    val overviewSparkData: StateFlow<OverviewSparkData> = _overviewSparkData.asStateFlow()

    private val _selectedThemeId = MutableStateFlow(loadThemeId())
    val selectedThemeId: StateFlow<AppThemeId> = _selectedThemeId.asStateFlow()

    private val _graphPalette = MutableStateFlow(loadGraphPalette(_selectedThemeId.value))
    val graphPalette: StateFlow<GraphPalette> = _graphPalette.asStateFlow()

    private val _refreshRateHz = MutableStateFlow(prefs.refreshRateHz)
    val refreshRateHz: StateFlow<Int> = _refreshRateHz.asStateFlow()

    private val _matchAppIconToTheme = MutableStateFlow(prefs.matchAppIconToTheme)
    val matchAppIconToTheme: StateFlow<Boolean> = _matchAppIconToTheme.asStateFlow()

    private val _widgetAnimationEnabled = MutableStateFlow(prefs.widgetAnimationEnabled)
    val widgetAnimationEnabled: StateFlow<Boolean> = _widgetAnimationEnabled.asStateFlow()

    private val _sleepStartHour = MutableStateFlow(prefs.sleepStartHour)
    val sleepStartHour: StateFlow<Int> = _sleepStartHour.asStateFlow()

    private val _sleepEndHour = MutableStateFlow(prefs.sleepEndHour)
    val sleepEndHour: StateFlow<Int> = _sleepEndHour.asStateFlow()

    private val _morningNotificationEnabled = MutableStateFlow(prefs.morningNotificationEnabled)
    val morningNotificationEnabled: StateFlow<Boolean> = _morningNotificationEnabled.asStateFlow()

    fun setWidgetAnimationEnabled(enabled: Boolean) {
        prefs.widgetAnimationEnabled = enabled
        _widgetAnimationEnabled.value = enabled
        com.local.batterymonitor.widget.BatteryWidgetProvider.updateAll(appContext)
    }

    fun setSleepStartHour(hour: Int) {
        val h = hour.coerceIn(0, 23)
        prefs.sleepStartHour = h
        _sleepStartHour.value = h
    }

    fun setSleepEndHour(hour: Int) {
        val h = hour.coerceIn(0, 23)
        prefs.sleepEndHour = h
        _sleepEndHour.value = h
    }

    fun setMorningNotificationEnabled(enabled: Boolean) {
        prefs.morningNotificationEnabled = enabled
        _morningNotificationEnabled.value = enabled
    }

    fun setMatchAppIconToTheme(enabled: Boolean) {
        prefs.matchAppIconToTheme = enabled
        _matchAppIconToTheme.value = enabled
        AppIconManager.syncLauncherIcon(appContext, enabled, _selectedThemeId.value)
    }

    fun setRefreshRateHz(hz: Int) {
        val valid = hz.takeIf { it in AppPreferences.ALLOWED_REFRESH_RATES } ?: 0
        prefs.refreshRateHz = valid
        _refreshRateHz.value = valid
    }

    private fun loadThemeId(): AppThemeId {
        return runCatching { AppThemeId.valueOf(prefs.selectedThemeName) }.getOrDefault(AppThemeId.ONE_UI)
    }

    private fun loadGraphPalette(themeId: AppThemeId): GraphPalette {
        var palette = GraphPalette.defaultFor(themeId)
        GraphColorKey.entries.forEach { key ->
            val saved = prefs.getCustomGraphColor(themeId.name, key.name)
            if (saved != null) {
                palette = palette.withColor(key, Color(saved))
            }
        }
        return palette
    }

    fun selectTheme(themeId: AppThemeId) {
        prefs.selectedThemeName = themeId.name
        _selectedThemeId.value = themeId
        _graphPalette.value = loadGraphPalette(themeId)
        AppIconManager.syncLauncherIcon(appContext, _matchAppIconToTheme.value, themeId)
    }

    fun setGraphColor(key: GraphColorKey, color: Color) {
        val themeId = _selectedThemeId.value
        val finalColor = when (key) {
            GraphColorKey.TEMP_WARNING -> color.copy(alpha = 0.24f)
            GraphColorKey.SCREEN_ON_SHADE -> color.copy(alpha = 0.14f)
            GraphColorKey.MARKER_LINE -> color.copy(alpha = 0.85f)
            else -> color
        }
        prefs.setCustomGraphColor(themeId.name, key.name, finalColor.toArgb())
        _graphPalette.value = _graphPalette.value.withColor(key, finalColor)
    }

    fun resetGraphColors() {
        val themeId = _selectedThemeId.value
        prefs.resetCustomGraphColors(themeId.name)
        _graphPalette.value = GraphPalette.defaultFor(themeId)
    }

    init {
        viewModelScope.launch(Dispatchers.IO) {
            while (isActive) {
                recomputeDischargeStats()
                runCatching {
                    _top3Apps.value = appsRepo.computeTop3SinceLastCharge()
                    _overviewSparkData.value = computeOverviewSparkData()
                }
                delay(10_000L)
            }
        }
    }

    private suspend fun computeOverviewSparkData(): OverviewSparkData {
        val now = System.currentTimeMillis()
        val cal = java.util.Calendar.getInstance().apply {
            timeInMillis = now
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val rows = dao.getRawInRange(cal.timeInMillis, now)
        if (rows.isEmpty()) return OverviewSparkData()

        val minV = rows.minOf { it.voltageMv } / 1000f
        val maxV = rows.maxOf { it.voltageMv } / 1000f
        val minT = rows.minOf { it.temperatureC }
        val maxT = rows.maxOf { it.temperatureC }

        // Downsample last ~2 hours into at most 36 points for crisp, smooth sparklines
        val tail = rows.takeLast(1800)
        val step = (tail.size / 36).coerceAtLeast(1)
        val sampled = tail.filterIndexed { idx, _ -> idx % step == 0 || idx == tail.lastIndex }

        return OverviewSparkData(
            currentSeries = sampled.mapNotNull { it.currentMa },
            powerSeries = sampled.mapNotNull { r -> r.currentMa?.let { (it * r.voltageMv) / 1_000_000f } },
            tempSeries = sampled.map { it.temperatureC },
            minVoltageV = minV,
            maxVoltageV = maxV,
            minTempC = minT,
            maxTempC = maxT
        )
    }

    private suspend fun recomputeDischargeStats() {
        val stats = DischargeStatsCalculator.compute(
            dao = dao,
            currentReading = latestReading.value,
            lastChargeEndMs = prefs.lastChargeEndMs,
            currentChargeStartMs = prefs.currentChargeStartMs,
            screenOnIntervalSec = prefs.screenOnIntervalSec,
            screenOffIntervalSec = prefs.screenOffIntervalSec
        )
        _dischargeStats.value = stats
    }

    fun refreshPermissions() {
        _permissions.value = readPermissions()
    }

    private fun readPermissions(): PermissionState {
        return PermissionState(
            notificationsGranted = PermissionsHelper.hasNotificationPermission(appContext),
            batteryUnrestricted = PermissionsHelper.isIgnoringBatteryOptimizations(appContext),
            usageAccessGranted = PermissionsHelper.hasUsageAccess(appContext)
        )
    }

    fun setScreenOnInterval(seconds: Int) {
        val valid = seconds.takeIf { it in AppPreferences.ALLOWED_INTERVALS } ?: 1
        prefs.screenOnIntervalSec = valid
        _screenOnIntervalSec.value = valid
        BatteryMonitorService.notifyIntervalChanged(appContext)
        viewModelScope.launch(Dispatchers.IO) { recomputeDischargeStats() }
    }

    fun setScreenOffInterval(seconds: Int) {
        val valid = seconds.takeIf { it in AppPreferences.ALLOWED_INTERVALS } ?: 60
        prefs.screenOffIntervalSec = valid
        _screenOffIntervalSec.value = valid
        BatteryMonitorService.notifyIntervalChanged(appContext)
        viewModelScope.launch(Dispatchers.IO) { recomputeDischargeStats() }
    }

    fun startMonitoring() {
        prefs.isMonitoringEnabled = true
        BatteryMonitorService.start(appContext)
    }

    fun stopMonitoring() {
        prefs.isMonitoringEnabled = false
        BatteryMonitorService.stop(appContext)
    }
}
