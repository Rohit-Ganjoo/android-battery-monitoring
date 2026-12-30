package com.local.batterymonitor.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.local.batterymonitor.data.AppPreferences
import com.local.batterymonitor.data.BackupManager
import com.local.batterymonitor.ui.theme.AppThemeId
import com.local.batterymonitor.ui.theme.BatteryColors
import com.local.batterymonitor.ui.theme.CURATED_COLOR_SWATCHES
import com.local.batterymonitor.ui.theme.GraphColorKey
import com.local.batterymonitor.ui.theme.GraphPalette
import com.local.batterymonitor.ui.theme.LocalIsNothingTheme
import com.local.batterymonitor.ui.theme.NothingFonts
import com.local.batterymonitor.ui.theme.toHexLabel
import kotlinx.coroutines.launch

private val SECTION_ORANGE = Color(0xFFFF9F43)
private val SECTION_BLUE = Color(0xFF4F9CF9)
private val SECTION_PURPLE = Color(0xFFC084FC)
private val SECTION_GREEN = Color(0xFF34D399)
private val SETTINGS_CARD_BG = Color(0xFF0A0A0A)
private val SETTINGS_CARD_BORDER = Color(0xFF262626)
private val SETTINGS_CARD_SHAPE = RoundedCornerShape(18.dp)

private enum class SettingsSheet {
    BATTERY_ALERTS,
    SAMPLING_INTERVAL,
    GRAPH_COLORS,
    REFRESH_RATE,
    BACKUP_RESTORE,
    STORAGE_DETAILS
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    selectedThemeId: AppThemeId,
    graphPalette: GraphPalette,
    matchAppIconToTheme: Boolean,
    widgetAnimationEnabled: Boolean,
    refreshRateHz: Int,
    supportedRefreshRates: List<Int>,
    screenOnIntervalSec: Int,
    screenOffIntervalSec: Int,
    rawCount: Int,
    minuteCount: Int,
    onSelectTheme: (AppThemeId) -> Unit,
    onToggleMatchAppIcon: (Boolean) -> Unit,
    onToggleWidgetAnimation: (Boolean) -> Unit,
    onSetGraphColor: (GraphColorKey, Color) -> Unit,
    onResetGraphColors: () -> Unit,
    onSelectRefreshRate: (Int) -> Unit,
    onSelectScreenOnInterval: (Int) -> Unit,
    onSelectScreenOffInterval: (Int) -> Unit,
    onOpenReports: () -> Unit,
    onOpenHealthCheck: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { AppPreferences(context) }
    val isNothing = LocalIsNothingTheme.current

    var activeSheet by remember { mutableStateOf<SettingsSheet?>(null) }
    var editingColorKey by remember { mutableStateOf<GraphColorKey?>(null) }

    // Reactive alert summaries for subtitle display
    var chargeEnabled by remember { mutableStateOf(prefs.alertChargeTargetEnabled) }
    var chargeTarget by remember { mutableStateOf(prefs.alertChargeTargetPercent) }
    var tempEnabled by remember { mutableStateOf(prefs.alertHighTempEnabled) }
    var tempThreshold by remember { mutableStateOf(prefs.alertHighTempC) }
    var lowEnabled by remember { mutableStateOf(prefs.alertLowBatteryEnabled) }
    var lowThreshold by remember { mutableStateOf(prefs.alertLowBatteryPercent) }

    val alertsSubtitle = remember(chargeEnabled, chargeTarget, tempEnabled, tempThreshold, lowEnabled, lowThreshold) {
        val parts = mutableListOf<String>()
        if (chargeEnabled) parts.add("Charge $chargeTarget%")
        if (tempEnabled) parts.add("High temperature ${tempThreshold.toInt()} °C")
        if (lowEnabled) parts.add("Low battery $lowThreshold%")
        if (parts.isEmpty()) "All alerts off" else parts.joinToString(" · ")
    }

    // Color swatch picker dialog
    editingColorKey?.let { key ->
        val currentColor = graphPalette.colorFor(key)
        AlertDialog(
            onDismissRequest = { editingColorKey = null },
            containerColor = BatteryColors.SurfaceElevated,
            title = { Text(key.label, color = BatteryColors.TextPrimary) },
            text = {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CURATED_COLOR_SWATCHES.forEach { swatch ->
                        val selected = swatch.red == currentColor.red &&
                            swatch.green == currentColor.green &&
                            swatch.blue == currentColor.blue
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(swatch)
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) BatteryColors.TextPrimary else BatteryColors.Border,
                                    shape = CircleShape
                                )
                                .clickable {
                                    onSetGraphColor(key, swatch)
                                    editingColorKey = null
                                }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { editingColorKey = null }) {
                    Text("Close", color = BatteryColors.TextPrimary)
                }
            }
        )
    }

    // Active detail dialog
    when (activeSheet) {
        SettingsSheet.BATTERY_ALERTS -> BatteryAlertsDialog(
            chargeEnabled = chargeEnabled,
            chargeTarget = chargeTarget,
            tempEnabled = tempEnabled,
            tempThreshold = tempThreshold,
            lowEnabled = lowEnabled,
            lowThreshold = lowThreshold,
            onChargeToggle = { chargeEnabled = it; prefs.alertChargeTargetEnabled = it },
            onChargeTarget = { chargeTarget = it; prefs.alertChargeTargetPercent = it },
            onTempToggle = { tempEnabled = it; prefs.alertHighTempEnabled = it },
            onTempThreshold = { tempThreshold = it; prefs.alertHighTempC = it },
            onLowToggle = { lowEnabled = it; prefs.alertLowBatteryEnabled = it },
            onLowThreshold = { lowThreshold = it; prefs.alertLowBatteryPercent = it },
            onDismiss = { activeSheet = null }
        )

        SettingsSheet.SAMPLING_INTERVAL -> SamplingIntervalDialog(
            screenOnIntervalSec = screenOnIntervalSec,
            screenOffIntervalSec = screenOffIntervalSec,
            onSelectScreenOn = onSelectScreenOnInterval,
            onSelectScreenOff = onSelectScreenOffInterval,
            onDismiss = { activeSheet = null }
        )

        SettingsSheet.GRAPH_COLORS -> GraphColorsDialog(
            graphPalette = graphPalette,
            onPickColor = { editingColorKey = it },
            onReset = onResetGraphColors,
            onDismiss = { activeSheet = null }
        )

        SettingsSheet.REFRESH_RATE -> RefreshRateDialog(
            refreshRateHz = refreshRateHz,
            supportedRefreshRates = supportedRefreshRates,
            onSelect = onSelectRefreshRate,
            onDismiss = { activeSheet = null }
        )

        SettingsSheet.BACKUP_RESTORE -> BackupRestoreDialog(
            onDismiss = { activeSheet = null }
        )

        SettingsSheet.STORAGE_DETAILS -> StorageDetailsDialog(
            rawCount = rawCount,
            minuteCount = minuteCount,
            onDismiss = { activeSheet = null }
        )

        null -> Unit
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF000000)),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Header: back arrow + Doto Settings title
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = BatteryColors.TextPrimary
                    )
                }
                Spacer(modifier = Modifier.size(4.dp))
                Text(
                    text = "Settings",
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = if (isNothing) NothingFonts.Doto else null,
                    color = BatteryColors.TextPrimary
                )
            }
        }

        // 1. Alerts (Orange)
        item {
            SettingsGroup(title = "Alerts", titleColor = SECTION_ORANGE) {
                SettingsRow(
                    title = "Battery alerts",
                    subtitle = alertsSubtitle,
                    chevronColor = SECTION_ORANGE,
                    onClick = { activeSheet = SettingsSheet.BATTERY_ALERTS }
                )
            }
        }

        // 2. Monitoring (Blue)
        item {
            SettingsGroup(title = "Monitoring", titleColor = SECTION_BLUE) {
                SettingsRow(
                    title = "Sampling interval",
                    subtitle = "Screen on ${screenOnIntervalSec}s · Screen off ${screenOffIntervalSec}s",
                    chevronColor = SECTION_BLUE,
                    onClick = { activeSheet = SettingsSheet.SAMPLING_INTERVAL }
                )
                HorizontalDivider(color = SETTINGS_CARD_BORDER, modifier = Modifier.padding(horizontal = 18.dp))
                SettingsRow(
                    title = "Recording health",
                    subtitle = "Check for recording gaps",
                    chevronColor = SECTION_BLUE,
                    onClick = onOpenHealthCheck
                )
            }
        }

        // 3. Appearance (Purple)
        item {
            SettingsGroup(title = "Appearance", titleColor = SECTION_PURPLE) {
                SettingsRow(
                    title = "Graph colors",
                    chevronColor = SECTION_PURPLE,
                    trailingContent = {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            listOf(
                                graphPalette.wiredCharging,
                                graphPalette.wirelessCharging,
                                graphPalette.discharging,
                                SECTION_PURPLE
                            ).forEach { dot ->
                                Box(
                                    modifier = Modifier
                                        .size(11.dp)
                                        .clip(CircleShape)
                                        .background(dot)
                                )
                            }
                        }
                    },
                    onClick = { activeSheet = SettingsSheet.GRAPH_COLORS }
                )
                HorizontalDivider(color = SETTINGS_CARD_BORDER, modifier = Modifier.padding(horizontal = 18.dp))
                SettingsRow(
                    title = "Display refresh rate",
                    chevronColor = SECTION_PURPLE,
                    trailingContent = {
                        Text(
                            text = if (refreshRateHz == 0) "Auto" else "$refreshRateHz Hz",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = SECTION_PURPLE
                        )
                    },
                    onClick = { activeSheet = SettingsSheet.REFRESH_RATE }
                )
            }
        }

        // 4. Data & reports (Green)
        item {
            SettingsGroup(title = "Data & reports", titleColor = SECTION_GREEN) {
                SettingsRow(
                    title = "Export PDF report",
                    chevronColor = SECTION_GREEN,
                    onClick = onOpenReports
                )
                HorizontalDivider(color = SETTINGS_CARD_BORDER, modifier = Modifier.padding(horizontal = 18.dp))
                SettingsRow(
                    title = "Backup & restore",
                    chevronColor = SECTION_GREEN,
                    onClick = { activeSheet = SettingsSheet.BACKUP_RESTORE }
                )
                HorizontalDivider(color = SETTINGS_CARD_BORDER, modifier = Modifier.padding(horizontal = 18.dp))
                SettingsRow(
                    title = "Storage details",
                    chevronColor = SECTION_GREEN,
                    onClick = { activeSheet = SettingsSheet.STORAGE_DETAILS }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun SettingsGroup(
    title: String,
    titleColor: Color,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = title,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = titleColor,
            modifier = Modifier.padding(start = 4.dp)
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = SETTINGS_CARD_SHAPE,
            color = SETTINGS_CARD_BG,
            border = BorderStroke(1.dp, SETTINGS_CARD_BORDER)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                content()
            }
        }
    }
}

@Composable
private fun SettingsRow(
    title: String,
    subtitle: String? = null,
    chevronColor: Color,
    trailingContent: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.weight(1f).padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = BatteryColors.TextPrimary
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = BatteryColors.TextSecondary
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            trailingContent?.invoke()
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = chevronColor,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BatteryAlertsDialog(
    chargeEnabled: Boolean,
    chargeTarget: Int,
    tempEnabled: Boolean,
    tempThreshold: Float,
    lowEnabled: Boolean,
    lowThreshold: Int,
    onChargeToggle: (Boolean) -> Unit,
    onChargeTarget: (Int) -> Unit,
    onTempToggle: (Boolean) -> Unit,
    onTempThreshold: (Float) -> Unit,
    onLowToggle: (Boolean) -> Unit,
    onLowThreshold: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BatteryColors.SurfaceElevated,
        title = { Text("Battery alerts", color = SECTION_ORANGE) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Charge target reminder", style = MaterialTheme.typography.bodySmall, color = BatteryColors.TextPrimary, modifier = Modifier.weight(1f))
                    Switch(checked = chargeEnabled, onCheckedChange = onChargeToggle)
                }
                if (chargeEnabled) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AppPreferences.ALLOWED_CHARGE_TARGETS.forEach { pct ->
                            FilterChip(
                                selected = chargeTarget == pct,
                                onClick = { onChargeTarget(pct) },
                                label = { Text("$pct%", fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = SECTION_ORANGE.copy(alpha = 0.22f), selectedLabelColor = SECTION_ORANGE)
                            )
                        }
                    }
                }
                HorizontalDivider(color = BatteryColors.Border)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("High temperature warning", style = MaterialTheme.typography.bodySmall, color = BatteryColors.TextPrimary, modifier = Modifier.weight(1f))
                    Switch(checked = tempEnabled, onCheckedChange = onTempToggle)
                }
                if (tempEnabled) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AppPreferences.ALLOWED_HIGH_TEMPS.forEach { t ->
                            FilterChip(
                                selected = tempThreshold == t,
                                onClick = { onTempThreshold(t) },
                                label = { Text("${t.toInt()}°C", fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = SECTION_ORANGE.copy(alpha = 0.22f), selectedLabelColor = SECTION_ORANGE)
                            )
                        }
                    }
                }
                HorizontalDivider(color = BatteryColors.Border)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Low battery warning", style = MaterialTheme.typography.bodySmall, color = BatteryColors.TextPrimary, modifier = Modifier.weight(1f))
                    Switch(checked = lowEnabled, onCheckedChange = onLowToggle)
                }
                if (lowEnabled) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AppPreferences.ALLOWED_LOW_BATTERY.forEach { pct ->
                            FilterChip(
                                selected = lowThreshold == pct,
                                onClick = { onLowThreshold(pct) },
                                label = { Text("$pct%", fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = SECTION_ORANGE.copy(alpha = 0.22f), selectedLabelColor = SECTION_ORANGE)
                            )
                        }
                    }
                }
                OutlinedButton(
                    onClick = {
                        runCatching { context.startActivity(Intent(Intent.ACTION_POWER_USAGE_SUMMARY)) }
                            .onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)) } }
                    },
                    border = BorderStroke(1.dp, BatteryColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Open system Battery settings", fontSize = 11.sp, color = BatteryColors.TextSecondary)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done", color = SECTION_ORANGE) }
        }
    )
}

@Composable
private fun SamplingIntervalDialog(
    screenOnIntervalSec: Int,
    screenOffIntervalSec: Int,
    onSelectScreenOn: (Int) -> Unit,
    onSelectScreenOff: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BatteryColors.SurfaceElevated,
        title = { Text("Sampling interval", color = SECTION_BLUE) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                IntervalSelectorRow("Screen on", screenOnIntervalSec, onSelectScreenOn)
                IntervalSelectorRow("Screen off", screenOffIntervalSec, onSelectScreenOff)
                if (screenOffIntervalSec <= 10) {
                    Text(
                        text = "Warning: 1s or 10s with the screen off uses more battery.",
                        style = MaterialTheme.typography.labelSmall,
                        color = BatteryColors.Warning
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done", color = SECTION_BLUE) }
        }
    )
}

@Composable
private fun IntervalSelectorRow(
    label: String,
    selectedSec: Int,
    onSelect: (Int) -> Unit
) {
    Column {
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = BatteryColors.TextSecondary)
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AppPreferences.ALLOWED_INTERVALS.forEach { seconds ->
                FilterChip(
                    selected = selectedSec == seconds,
                    onClick = { onSelect(seconds) },
                    label = { Text("${seconds}s", fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = SECTION_BLUE.copy(alpha = 0.22f),
                        selectedLabelColor = SECTION_BLUE
                    )
                )
            }
        }
    }
}

@Composable
private fun GraphColorsDialog(
    graphPalette: GraphPalette,
    onPickColor: (GraphColorKey) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BatteryColors.SurfaceElevated,
        title = { Text("Graph colors", color = SECTION_PURPLE) },
        text = {
            Column(modifier = Modifier.height(290.dp)) {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val entries = GraphColorKey.entries
                    items(entries.size) { idx ->
                        val key = entries[idx]
                        val c = graphPalette.colorFor(key)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onPickColor(key) }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(key.label, style = MaterialTheme.typography.bodySmall, color = BatteryColors.TextPrimary)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(c.toHexLabel(), style = MaterialTheme.typography.labelSmall, color = BatteryColors.TextMuted)
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(c)
                                        .border(1.dp, BatteryColors.Border, CircleShape)
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onReset,
                    border = BorderStroke(1.dp, BatteryColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Reset graph colors", fontSize = 11.sp, color = BatteryColors.TextSecondary)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done", color = SECTION_PURPLE) }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RefreshRateDialog(
    refreshRateHz: Int,
    supportedRefreshRates: List<Int>,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BatteryColors.SurfaceElevated,
        title = { Text("Display refresh rate", color = SECTION_PURPLE) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AppPreferences.ALLOWED_REFRESH_RATES.forEach { hz ->
                        FilterChip(
                            selected = refreshRateHz == hz,
                            onClick = { onSelect(hz) },
                            label = { Text(if (hz == 0) "Auto" else "$hz Hz", fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SECTION_PURPLE.copy(alpha = 0.22f),
                                selectedLabelColor = SECTION_PURPLE
                            )
                        )
                    }
                }
                if (supportedRefreshRates.isNotEmpty()) {
                    Text(
                        text = "Supported: ${supportedRefreshRates.joinToString(", ")} Hz",
                        style = MaterialTheme.typography.labelSmall,
                        color = BatteryColors.TextMuted
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done", color = SECTION_PURPLE) }
        }
    )
}

@Composable
private fun BackupRestoreDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isBusy by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var lastBackupUri by remember { mutableStateOf<Uri?>(null) }
    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }

    val restorePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) pendingRestoreUri = uri }

    pendingRestoreUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingRestoreUri = null },
            containerColor = BatteryColors.SurfaceElevated,
            title = { Text("Restore full backup?", color = BatteryColors.TextPrimary) },
            text = {
                Text(
                    "Replaces current battery history, summaries, categories, and settings with the selected ZIP.",
                    style = MaterialTheme.typography.bodySmall,
                    color = BatteryColors.TextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingRestoreUri = null
                    isBusy = true
                    statusText = "Restoring backup…"
                    scope.launch {
                        val res = BackupManager.restoreFullBackup(context, uri)
                        isBusy = false
                        statusText = res.message
                    }
                }) {
                    Text("Restore", color = SECTION_GREEN)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestoreUri = null }) { Text("Cancel", color = BatteryColors.TextSecondary) }
            }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BatteryColors.SurfaceElevated,
        title = { Text("Backup & restore", color = SECTION_GREEN) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Saves your full Room database and settings to a ZIP in Downloads so it survives app uninstall.",
                    style = MaterialTheme.typography.bodySmall,
                    color = BatteryColors.TextSecondary
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        enabled = !isBusy,
                        onClick = {
                            isBusy = true
                            statusText = "Creating backup…"
                            scope.launch {
                                val res = BackupManager.createFullBackup(context)
                                isBusy = false
                                statusText = res.message
                                if (res.success && res.uri != null) lastBackupUri = res.uri
                            }
                        },
                        border = BorderStroke(1.dp, SECTION_GREEN.copy(alpha = 0.7f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (isBusy) "Working…" else "Back up", fontSize = 12.sp, color = SECTION_GREEN)
                    }
                    OutlinedButton(
                        enabled = !isBusy,
                        onClick = { restorePicker.launch(arrayOf("application/zip", "application/octet-stream")) },
                        border = BorderStroke(1.dp, BatteryColors.Border),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Restore", fontSize = 12.sp, color = BatteryColors.TextPrimary)
                    }
                }
                if (lastBackupUri != null) {
                    OutlinedButton(
                        onClick = { BackupManager.shareBackup(context, lastBackupUri!!) },
                        border = BorderStroke(1.dp, BatteryColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Share last backup", fontSize = 12.sp, color = BatteryColors.TextSecondary)
                    }
                }
                if (statusText != null) {
                    Text(statusText!!, style = MaterialTheme.typography.labelSmall, color = BatteryColors.Charging)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = SECTION_GREEN) }
        }
    )
}

@Composable
private fun StorageDetailsDialog(
    rawCount: Int,
    minuteCount: Int,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BatteryColors.SurfaceElevated,
        title = { Text("Storage details", color = SECTION_GREEN) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Raw samples (7-day retention): $rawCount", style = MaterialTheme.typography.bodySmall, color = BatteryColors.TextPrimary)
                Text("1-minute averaged history: $minuteCount", style = MaterialTheme.typography.bodySmall, color = BatteryColors.TextPrimary)
                Text("Network access: Optional weather only (off by default)", style = MaterialTheme.typography.bodySmall, color = SECTION_GREEN)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = SECTION_GREEN) }
        }
    )
}
