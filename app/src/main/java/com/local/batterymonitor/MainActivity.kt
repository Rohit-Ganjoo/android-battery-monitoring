package com.local.batterymonitor

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.local.batterymonitor.data.AppPreferences
import com.local.batterymonitor.ui.AppsViewModel
import com.local.batterymonitor.ui.GraphViewModel
import com.local.batterymonitor.ui.InsightsViewModel
import com.local.batterymonitor.ui.MainViewModel
import com.local.batterymonitor.ui.ReportsViewModel
import com.local.batterymonitor.ui.screens.AppsScreen
import com.local.batterymonitor.ui.screens.GraphScreen
import com.local.batterymonitor.ui.screens.InsightsScreen
import com.local.batterymonitor.ui.screens.OverviewScreen
import com.local.batterymonitor.ui.screens.RecordingHealthScreen
import com.local.batterymonitor.ui.screens.ReportsScreen
import com.local.batterymonitor.ui.screens.SettingsScreen
import com.local.batterymonitor.ui.theme.BatteryColors
import com.local.batterymonitor.ui.theme.BatteryMonitorTheme
import com.local.batterymonitor.ui.theme.LocalIsNothingTheme
import com.local.batterymonitor.ui.theme.NothingDotMatrixBackground
import com.local.batterymonitor.ui.theme.NothingNavIcon

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private val graphViewModel: GraphViewModel by viewModels()
    private val appsViewModel: AppsViewModel by viewModels()
    private val insightsViewModel: InsightsViewModel by viewModels()
    private val reportsViewModel: ReportsViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val prefs = AppPreferences(this)
        applyRefreshRate(prefs.refreshRateHz)
        if (prefs.isMonitoringEnabled) {
            viewModel.startMonitoring()
        }

        setContent {
            val selectedThemeId by viewModel.selectedThemeId.collectAsStateWithLifecycle()
            val graphPalette by viewModel.graphPalette.collectAsStateWithLifecycle()
            val refreshRateHz by viewModel.refreshRateHz.collectAsStateWithLifecycle()
            val supportedRates = remember { getSupportedRefreshRates() }

            LaunchedEffect(refreshRateHz) {
                applyRefreshRate(refreshRateHz)
            }

            LaunchedEffect(selectedThemeId) {
                if (selectedThemeId.isLight) {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    )
                } else {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    )
                }
            }

            BatteryMonitorTheme(themeId = selectedThemeId, graphPalette = graphPalette) {
                BatteryMonitorApp(
                    viewModel = viewModel,
                    graphViewModel = graphViewModel,
                    appsViewModel = appsViewModel,
                    insightsViewModel = insightsViewModel,
                    reportsViewModel = reportsViewModel,
                    supportedRefreshRates = supportedRates,
                    onExitApp = { finish() }
                )
            }
        }
    }

    private fun getSupportedRefreshRates(): List<Int> {
        return runCatching {
            val d = display ?: return@runCatching emptyList()
            val cur = d.mode
            d.supportedModes
                .filter { it.physicalWidth == cur.physicalWidth && it.physicalHeight == cur.physicalHeight }
                .map { kotlin.math.round(it.refreshRate).toInt() }
                .distinct()
                .sorted()
        }.getOrDefault(emptyList())
    }

    /**
     * Applies preferred display mode AND refresh rate hint so high-refresh displays
     * (and LTPO panels across OEMs) honor the selected Hz without stutter.
     */
    private fun applyRefreshRate(targetHz: Int) {
        runCatching {
            val currentDisplay = display ?: return@runCatching
            val currentMode = currentDisplay.mode
            val sameResModes = currentDisplay.supportedModes
                .filter { it.physicalWidth == currentMode.physicalWidth && it.physicalHeight == currentMode.physicalHeight }
                .ifEmpty { currentDisplay.supportedModes.toList() }

            val bestMode = if (targetHz <= 0) {
                sameResModes.maxByOrNull { it.refreshRate }
            } else {
                sameResModes.minByOrNull { kotlin.math.abs(it.refreshRate - targetHz.toFloat()) }
            }

            val attrs = window.attributes
            if (bestMode != null) {
                attrs.preferredDisplayModeId = bestMode.modeId
                attrs.preferredRefreshRate = bestMode.refreshRate
            } else if (targetHz > 0) {
                attrs.preferredRefreshRate = targetHz.toFloat()
            }
            window.attributes = attrs
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshPermissions()
    }

    override fun onStop() {
        super.onStop()
        // Apply any pending theme icon switch ONCE when leaving the app so OEM launchers
        // (especially Samsung One UI Home) never drop the app icon from the drawer.
        viewModel.applyLauncherIconIfNeeded()
    }
}

@Composable
private fun BatteryMonitorApp(
    viewModel: MainViewModel,
    graphViewModel: GraphViewModel,
    appsViewModel: AppsViewModel,
    insightsViewModel: InsightsViewModel,
    reportsViewModel: ReportsViewModel,
    supportedRefreshRates: List<Int>,
    onExitApp: () -> Unit
) {
    val context = LocalContext.current
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 4 })
    val coroutineScope = rememberCoroutineScope()
    val selectedTab = pagerState.currentPage
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showReports by rememberSaveable { mutableStateOf(false) }
    var showHealthCheck by rememberSaveable { mutableStateOf(false) }
    var lastBackPressMs by remember { mutableLongStateOf(0L) }

    val isServiceRunning by viewModel.isServiceRunning.collectAsStateWithLifecycle()
    val latestReading by viewModel.latestReading.collectAsStateWithLifecycle()
    val overviewCurrentMa by viewModel.overviewCurrentMa.collectAsStateWithLifecycle()
    val latestDetails by viewModel.latestDetails.collectAsStateWithLifecycle()
    val dischargeStats by viewModel.dischargeStats.collectAsStateWithLifecycle()
    val top3Apps by viewModel.top3Apps.collectAsStateWithLifecycle()
    val overviewSparkData by viewModel.overviewSparkData.collectAsStateWithLifecycle()
    val rawCount by viewModel.rawCount.collectAsStateWithLifecycle()
    val minuteCount by viewModel.minuteCount.collectAsStateWithLifecycle()
    val screenOnIntervalSec by viewModel.screenOnIntervalSec.collectAsStateWithLifecycle()
    val screenOffIntervalSec by viewModel.screenOffIntervalSec.collectAsStateWithLifecycle()
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val graphUiState by graphViewModel.uiState.collectAsStateWithLifecycle()
    val appsUiState by appsViewModel.uiState.collectAsStateWithLifecycle()
    val insightsUiState by insightsViewModel.uiState.collectAsStateWithLifecycle()
    val appCategories by appsViewModel.categories.collectAsStateWithLifecycle()
    val selectedThemeId by viewModel.selectedThemeId.collectAsStateWithLifecycle()
    val graphPalette by viewModel.graphPalette.collectAsStateWithLifecycle()
    val matchAppIconToTheme by viewModel.matchAppIconToTheme.collectAsStateWithLifecycle()
    val widgetAnimationEnabled by viewModel.widgetAnimationEnabled.collectAsStateWithLifecycle()
    val sleepStartHour by viewModel.sleepStartHour.collectAsStateWithLifecycle()
    val sleepEndHour by viewModel.sleepEndHour.collectAsStateWithLifecycle()
    val morningNotificationEnabled by viewModel.morningNotificationEnabled.collectAsStateWithLifecycle()
    val refreshRateHz by viewModel.refreshRateHz.collectAsStateWithLifecycle()
    val reportsUiState by reportsViewModel.uiState.collectAsStateWithLifecycle()

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissions()
    }

    LaunchedEffect(Unit) {
        viewModel.refreshPermissions()
    }

    // Back button & predictive gesture navigation hierarchy:
    // Dialogs/dropdowns consume back automatically first.
    // 1. Reports -> Settings
    // 2. Settings -> Overview
    // 3. Apps Level 2 (category detail) -> Apps Level 1 (all categories)
    // 4. Graph or Apps tab -> Overview
    // 5. Overview -> double-press within 2s to exit (background recording keeps running!)
    BackHandler(enabled = showHealthCheck) {
        showHealthCheck = false
    }
    BackHandler(enabled = !showHealthCheck && showReports) {
        showReports = false
    }
    BackHandler(enabled = !showHealthCheck && !showReports && showSettings) {
        showSettings = false
    }
    BackHandler(enabled = !showHealthCheck && !showReports && !showSettings && selectedTab == 2 && appsUiState.selectedCategoryId != null) {
        appsViewModel.navigateBackToAllCategories()
    }
    BackHandler(enabled = !showHealthCheck && !showReports && !showSettings && selectedTab != 0 && !(selectedTab == 2 && appsUiState.selectedCategoryId != null)) {
        coroutineScope.launch { pagerState.animateScrollToPage(0) }
    }
    BackHandler(enabled = !showHealthCheck && !showReports && !showSettings && selectedTab == 0) {
        val now = System.currentTimeMillis()
        if (now - lastBackPressMs <= 2_000L) {
            onExitApp()
        } else {
            lastBackPressMs = now
            Toast.makeText(context, "Press back again to exit", Toast.LENGTH_SHORT).show()
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = BatteryColors.Background,
        bottomBar = {
            if (!showSettings && !showReports && !showHealthCheck) {
                NavigationBar(
                    containerColor = BatteryColors.Surface,
                    contentColor = BatteryColors.TextPrimary
                ) {
                    val tabs = listOf("Overview", "Graph", "Apps", "Insights")
                    tabs.forEachIndexed { index, title ->
                        NavigationBarItem(
                            selected = selectedTab == index,
                            onClick = {
                                coroutineScope.launch { pagerState.animateScrollToPage(index) }
                            },
                            icon = {
                                NothingNavIcon(
                                    tabIndex = index,
                                    color = if (selectedTab == index) BatteryColors.Accent else BatteryColors.TextMuted,
                                    selected = selectedTab == index
                                )
                            },
                            label = { Text(title) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = BatteryColors.TextPrimary,
                                selectedTextColor = BatteryColors.TextPrimary,
                                unselectedIconColor = BatteryColors.TextMuted,
                                unselectedTextColor = BatteryColors.TextMuted,
                                indicatorColor = androidx.compose.ui.graphics.Color.Transparent
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            if (LocalIsNothingTheme.current) {
                NothingDotMatrixBackground(modifier = Modifier.fillMaxSize())
            }
            if (showHealthCheck) {
                RecordingHealthScreen(
                    isServiceRunning = isServiceRunning,
                    permissions = permissions,
                    sleepStartHour = sleepStartHour,
                    sleepEndHour = sleepEndHour,
                    morningNotificationEnabled = morningNotificationEnabled,
                    onChangeSleepStartHour = viewModel::setSleepStartHour,
                    onChangeSleepEndHour = viewModel::setSleepEndHour,
                    onToggleMorningNotification = viewModel::setMorningNotificationEnabled,
                    onStartRecording = { viewModel.startMonitoring() },
                    onRequestNotificationPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    onBack = { showHealthCheck = false }
                )
            } else if (showReports) {
                ReportsScreen(
                    uiState = reportsUiState,
                    onSelectPeriodType = reportsViewModel::selectPeriodType,
                    onStepBack = { reportsViewModel.stepAnchor(-1) },
                    onStepForward = { reportsViewModel.stepAnchor(1) },
                    onGeneratePdf = reportsViewModel::generatePdf,
                    onOpenPdf = reportsViewModel::openLastPdf,
                    onSharePdf = reportsViewModel::shareLastPdf,
                    onBack = { showReports = false }
                )
            } else if (showSettings) {
                SettingsScreen(
                    selectedThemeId = selectedThemeId,
                    graphPalette = graphPalette,
                    matchAppIconToTheme = matchAppIconToTheme,
                    widgetAnimationEnabled = widgetAnimationEnabled,
                    refreshRateHz = refreshRateHz,
                    supportedRefreshRates = supportedRefreshRates,
                    screenOnIntervalSec = screenOnIntervalSec,
                    screenOffIntervalSec = screenOffIntervalSec,
                    rawCount = rawCount,
                    minuteCount = minuteCount,
                    onSelectTheme = viewModel::selectTheme,
                    onToggleMatchAppIcon = viewModel::setMatchAppIconToTheme,
                    onToggleWidgetAnimation = viewModel::setWidgetAnimationEnabled,
                    onSetGraphColor = viewModel::setGraphColor,
                    onResetGraphColors = viewModel::resetGraphColors,
                    onSelectRefreshRate = viewModel::setRefreshRateHz,
                    onSelectScreenOnInterval = viewModel::setScreenOnInterval,
                    onSelectScreenOffInterval = viewModel::setScreenOffInterval,
                    onOpenReports = { showReports = true },
                    onOpenHealthCheck = { showHealthCheck = true },
                    onBack = { showSettings = false }
                )
            } else {
                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 0,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    when (page) {
                        0 -> OverviewScreen(
                            isServiceRunning = isServiceRunning,
                            latestReading = latestReading,
                            overviewCurrentMa = overviewCurrentMa,
                            latestDetails = latestDetails,
                            dischargeStats = dischargeStats,
                            top3Apps = top3Apps,
                            sparkData = overviewSparkData,
                            permissions = permissions,
                            onToggleService = { start ->
                                if (start) viewModel.startMonitoring() else viewModel.stopMonitoring()
                            },
                            onOpenSettings = { showSettings = true },
                            onOpenAppsTab = {
                                coroutineScope.launch { pagerState.animateScrollToPage(2) }
                            },
                            onRequestNotificationPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            }
                        )
                        1 -> GraphScreen(
                            uiState = graphUiState,
                            onRefreshIfToday = graphViewModel::refreshIfToday,
                            onSelectDay = graphViewModel::selectDay,
                            onSelectRange = graphViewModel::selectRange,
                            onJumpToNow = graphViewModel::jumpToNow,
                            onToggleMetric = graphViewModel::toggleMetric,
                            onToggleCharging = graphViewModel::toggleChargingFilter,
                            onToggleDischarging = graphViewModel::toggleDischargingFilter,
                            onUpdateViewport = graphViewModel::updateViewport,
                            onSelectPointAtTimestamp = graphViewModel::selectPointAtTimestamp,
                            onSelectWindowPosition = graphViewModel::selectWindowPosition,
                            onStepPrevious = graphViewModel::stepPrevious,
                            onStepNext = graphViewModel::stepNext
                        )
                        2 -> AppsScreen(
                            uiState = appsUiState,
                            categories = appCategories,
                            onRefresh = appsViewModel::refresh,
                            onSelectDay = appsViewModel::selectDay,
                            onSelectRange = appsViewModel::selectRange,
                            onStepWindowPrev = appsViewModel::stepWindowPrevious,
                            onStepWindowNext = appsViewModel::stepWindowNext,
                            onToggleSystemApps = appsViewModel::toggleShowSystemApps,
                            onDrillIntoCategory = appsViewModel::drillIntoCategory,
                            onBackToAll = appsViewModel::navigateBackToAllCategories,
                            onToggleSort = appsViewModel::toggleSort,
                            onAssignAppCategory = appsViewModel::assignAppCategory,
                            onAssignMultipleCategories = appsViewModel::assignMultipleAppsCategory,
                            onAddCategory = appsViewModel::addCustomCategory,
                            onRenameCategory = appsViewModel::renameCustomCategory,
                            onDeleteCategory = appsViewModel::deleteCustomCategory
                        )
                        3 -> InsightsScreen(
                            uiState = insightsUiState,
                            onRefresh = { insightsViewModel.refresh() },
                            onSelectForecastHours = insightsViewModel::selectForecastHoursAhead,
                            onEnableWeather = insightsViewModel::enableWeatherAndFetch,
                            onLocationDenied = insightsViewModel::onLocationPermissionDenied,
                            onDisableWeather = insightsViewModel::disableWeather,
                            onDeleteWeather = insightsViewModel::deleteSavedWeather,
                            onRefreshWeather = insightsViewModel::refreshWeather
                        )
                    }
                }
            }
        }
    }
}
