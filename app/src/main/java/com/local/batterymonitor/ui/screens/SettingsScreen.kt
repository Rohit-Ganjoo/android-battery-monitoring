package com.local.batterymonitor.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.rememberCoroutineScope
import com.local.batterymonitor.data.BackupManager
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.local.batterymonitor.data.AppPreferences
import com.local.batterymonitor.ui.theme.AppThemeId
import com.local.batterymonitor.ui.theme.BatteryColors
import com.local.batterymonitor.ui.theme.CURATED_COLOR_SWATCHES
import com.local.batterymonitor.ui.theme.GraphColorKey
import com.local.batterymonitor.ui.theme.GraphPalette
import com.local.batterymonitor.ui.theme.toHexLabel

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
    var advancedExpanded by remember { mutableStateOf(false) }
    var editingColorKey by remember { mutableStateOf<GraphColorKey?>(null) }

    if (editingColorKey != null) {
        val key = editingColorKey!!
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
                        val selected = (swatch.red == currentColor.red && swatch.green == currentColor.green && swatch.blue == currentColor.blue)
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

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(BatteryColors.Background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = BatteryColors.TextPrimary
                    )
                }
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = BatteryColors.TextPrimary
                )
            }
        }

        // Graph colors (Nothing Style is the only theme)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = BatteryColors.Surface),
                border = BorderStroke(1.5.dp, BatteryColors.Accent.copy(alpha = 0.4f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Advanced graph color customization
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { advancedExpanded = !advancedExpanded }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Graph Colors",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = BatteryColors.TextPrimary
                            )
                            Text(
                                text = "Customize every line, marker, accent, and shade",
                                style = MaterialTheme.typography.labelSmall,
                                color = BatteryColors.TextMuted
                            )
                        }
                        Text(
                            text = if (advancedExpanded) "Hide" else "Edit",
                            style = MaterialTheme.typography.labelMedium,
                            color = BatteryColors.Accent
                        )
                    }

                    AnimatedVisibility(visible = advancedExpanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            GraphColorKey.entries.forEach { key ->
                                val c = graphPalette.colorFor(key)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { editingColorKey = key }
                                        .padding(vertical = 6.dp, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = key.label,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = BatteryColors.TextPrimary
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = c.toHexLabel(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = BatteryColors.TextMuted
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(c)
                                                .border(1.dp, BatteryColors.Border, CircleShape)
                                        )
                                    }
                                }
                            }
                            OutlinedButton(
                                onClick = onResetGraphColors,
                                border = BorderStroke(1.dp, BatteryColors.Border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Reset graph colors", color = BatteryColors.TextSecondary)
                            }
                        }
                    }
                }
            }
        }

        // Display refresh rate selector
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = BatteryColors.Surface),
                border = BorderStroke(1.5.dp, BatteryColors.Accent.copy(alpha = 0.4f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Display Refresh Rate",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = BatteryColors.TextPrimary
                    )
                    Text(
                        text = "Choose a target refresh rate to eliminate scrolling or animation stutter. Higher rates may use slightly more battery.",
                        style = MaterialTheme.typography.bodySmall,
                        color = BatteryColors.TextSecondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AppPreferences.ALLOWED_REFRESH_RATES.forEach { hz ->
                            val label = if (hz == 0) "Auto (Max)" else "${hz} Hz"
                            FilterChip(
                                selected = refreshRateHz == hz,
                                onClick = { onSelectRefreshRate(hz) },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = BatteryColors.Accent.copy(alpha = 0.22f),
                                    selectedLabelColor = BatteryColors.Accent
                                )
                            )
                        }
                    }
                    if (supportedRefreshRates.isNotEmpty()) {
                        Text(
                            text = "Supported on this display: ${supportedRefreshRates.joinToString(", ")} Hz",
                            style = MaterialTheme.typography.labelSmall,
                            color = BatteryColors.TextMuted
                        )
                    }
                }
            }
        }

        // Sampling intervals
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = BatteryColors.Surface),
                border = BorderStroke(1.5.dp, BatteryColors.Accent.copy(alpha = 0.4f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Sampling Interval",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = BatteryColors.TextPrimary
                    )
                    Text(
                        text = "Changes apply immediately without restarting recording. The graph treats your chosen interval as normal and only shows gaps when samples are actually missed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = BatteryColors.TextSecondary
                    )

                    IntervalSelectorRow(
                        label = "Screen on",
                        selectedSec = screenOnIntervalSec,
                        onSelect = onSelectScreenOnInterval
                    )

                    IntervalSelectorRow(
                        label = "Screen off",
                        selectedSec = screenOffIntervalSec,
                        onSelect = onSelectScreenOffInterval
                    )

                    if (screenOffIntervalSec == 1 || screenOffIntervalSec == 10) {
                        Text(
                            text = "Warning: Sampling every ${screenOffIntervalSec}s while the screen is off uses noticeably more battery.",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = BatteryColors.Warning
                        )
                    }
                }
            }
        }

        // Local Battery Alerts section
        item {
            LocalBatteryAlertsCard()
        }

        // Recording Health Check section
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenHealthCheck),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = BatteryColors.Surface),
                border = BorderStroke(1.5.dp, BatteryColors.Accent.copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Recording Health Check",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = BatteryColors.TextPrimary
                        )
                        Text(
                            text = "Last night sleep report, gaps, permissions & brand tips.",
                            style = MaterialTheme.typography.bodySmall,
                            color = BatteryColors.TextSecondary
                        )
                    }
                    Text("›", color = BatteryColors.Accent, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Reports section (opens dedicated Reports screen)
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenReports),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = BatteryColors.Surface),
                border = BorderStroke(1.5.dp, BatteryColors.Accent.copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Reports",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = BatteryColors.TextPrimary
                        )
                        Text(
                            text = "Generate printable A4 PDF reports (Hour, Day, Week, Month) saved to Downloads.",
                            style = MaterialTheme.typography.bodySmall,
                            color = BatteryColors.TextSecondary
                        )
                    }
                    Text("›", color = BatteryColors.Accent, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Local Room Database info
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = BatteryColors.Surface),
                border = BorderStroke(1.5.dp, BatteryColors.Border)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Local Room Database",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = BatteryColors.TextPrimary
                    )
                    Text(
                        text = "Raw samples (7-day retention): $rawCount",
                        style = MaterialTheme.typography.bodySmall,
                        color = BatteryColors.TextSecondary
                    )
                    Text(
                        text = "1-minute averaged history: $minuteCount",
                        style = MaterialTheme.typography.bodySmall,
                        color = BatteryColors.TextSecondary
                    )
                    Text(
                        text = "Network access: Optional weather only (off by default)",
                        style = MaterialTheme.typography.bodySmall,
                        color = BatteryColors.Charging
                    )
                }
            }
        }

        // Full Local Backup & Restore (survives uninstall)
        item {
            FullBackupRestoreCard()
        }
    }
}

@Composable
private fun FullBackupRestoreCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var isBusy by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var lastBackupUri by remember { mutableStateOf<Uri?>(null) }
    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }

    val restorePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) pendingRestoreUri = uri
    }

    pendingRestoreUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingRestoreUri = null },
            containerColor = BatteryColors.SurfaceElevated,
            title = { Text("Restore full backup?", color = BatteryColors.TextPrimary) },
            text = {
                Text(
                    "This replaces your current battery history, summaries, categories, and settings with the selected backup file.",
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
                    Text("Restore", color = BatteryColors.Accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestoreUri = null }) {
                    Text("Cancel", color = BatteryColors.TextSecondary)
                }
            }
        )
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = BatteryColors.Surface),
        border = BorderStroke(1.5.dp, BatteryColors.Accent.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Full Backup & Restore",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = BatteryColors.TextPrimary
            )
            Text(
                text = "Saves your entire database (raw samples, summaries, categories, cycle counts) and settings as a ZIP in Downloads so it stays safe if you uninstall the app.",
                style = MaterialTheme.typography.bodySmall,
                color = BatteryColors.TextSecondary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    enabled = !isBusy,
                    onClick = {
                        isBusy = true
                        statusText = "Creating backup…"
                        scope.launch {
                            val res = BackupManager.createFullBackup(context)
                            isBusy = false
                            statusText = res.message
                            if (res.success && res.uri != null) {
                                lastBackupUri = res.uri
                            }
                        }
                    },
                    border = BorderStroke(1.dp, BatteryColors.Accent.copy(alpha = 0.7f)),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (isBusy) "Working…" else "Back up", color = BatteryColors.Accent)
                }
                OutlinedButton(
                    enabled = !isBusy,
                    onClick = { restorePicker.launch(arrayOf("application/zip", "application/octet-stream")) },
                    border = BorderStroke(1.dp, BatteryColors.Border),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Restore", color = BatteryColors.TextPrimary)
                }
            }

            if (lastBackupUri != null) {
                OutlinedButton(
                    onClick = { BackupManager.shareBackup(context, lastBackupUri!!) },
                    border = BorderStroke(1.dp, BatteryColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Share last backup", color = BatteryColors.TextSecondary)
                }
            }

            if (statusText != null) {
                Text(
                    text = statusText!!,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (statusText!!.startsWith("Saved") || statusText!!.startsWith("Backup restored")) {
                        BatteryColors.Charging
                    } else {
                        BatteryColors.TextSecondary
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LocalBatteryAlertsCard() {
    val context = LocalContext.current
    val prefs = remember { AppPreferences(context) }

    var chargeEnabled by remember { mutableStateOf(prefs.alertChargeTargetEnabled) }
    var chargeTarget by remember { mutableStateOf(prefs.alertChargeTargetPercent) }
    var tempEnabled by remember { mutableStateOf(prefs.alertHighTempEnabled) }
    var tempThreshold by remember { mutableStateOf(prefs.alertHighTempC) }
    var lowEnabled by remember { mutableStateOf(prefs.alertLowBatteryEnabled) }
    var lowThreshold by remember { mutableStateOf(prefs.alertLowBatteryPercent) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = BatteryColors.Surface),
        border = BorderStroke(1.5.dp, BatteryColors.Accent.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Local Battery Alerts",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = BatteryColors.TextPrimary
                )
                Text(
                    text = "Runs inside background recording with zero extra wakeups.",
                    style = MaterialTheme.typography.bodySmall,
                    color = BatteryColors.TextSecondary
                )
            }

            // Charge target reminder
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "Charge target reminder",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = BatteryColors.TextPrimary
                        )
                        Text(
                            text = "Notify when to unplug (non-root apps cannot stop charging).",
                            style = MaterialTheme.typography.labelSmall,
                            color = BatteryColors.TextMuted
                        )
                    }
                    Switch(
                        checked = chargeEnabled,
                        onCheckedChange = {
                            chargeEnabled = it
                            prefs.alertChargeTargetEnabled = it
                        }
                    )
                }
                AnimatedVisibility(visible = chargeEnabled) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AppPreferences.ALLOWED_CHARGE_TARGETS.forEach { pct ->
                            FilterChip(
                                selected = chargeTarget == pct,
                                onClick = {
                                    chargeTarget = pct
                                    prefs.alertChargeTargetPercent = pct
                                },
                                label = { Text("$pct%") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = BatteryColors.Accent.copy(alpha = 0.22f),
                                    selectedLabelColor = BatteryColors.Accent
                                )
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = BatteryColors.Border)

            // High temperature warning
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "High temperature warning",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = BatteryColors.TextPrimary
                        )
                        Text(
                            text = "Alert once when temp hits the limit (15-min cooldown).",
                            style = MaterialTheme.typography.labelSmall,
                            color = BatteryColors.TextMuted
                        )
                    }
                    Switch(
                        checked = tempEnabled,
                        onCheckedChange = {
                            tempEnabled = it
                            prefs.alertHighTempEnabled = it
                        }
                    )
                }
                AnimatedVisibility(visible = tempEnabled) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AppPreferences.ALLOWED_HIGH_TEMPS.forEach { t ->
                            FilterChip(
                                selected = tempThreshold == t,
                                onClick = {
                                    tempThreshold = t
                                    prefs.alertHighTempC = t
                                },
                                label = { Text("${t.toInt()}°C") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = BatteryColors.Accent.copy(alpha = 0.22f),
                                    selectedLabelColor = BatteryColors.Accent
                                )
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = BatteryColors.Border)

            // Low battery warning
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "Low battery warning",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = BatteryColors.TextPrimary
                        )
                        Text(
                            text = "Alert while discharging below your threshold.",
                            style = MaterialTheme.typography.labelSmall,
                            color = BatteryColors.TextMuted
                        )
                    }
                    Switch(
                        checked = lowEnabled,
                        onCheckedChange = {
                            lowEnabled = it
                            prefs.alertLowBatteryEnabled = it
                        }
                    )
                }
                AnimatedVisibility(visible = lowEnabled) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AppPreferences.ALLOWED_LOW_BATTERY.forEach { pct ->
                            FilterChip(
                                selected = lowThreshold == pct,
                                onClick = {
                                    lowThreshold = pct
                                    prefs.alertLowBatteryPercent = pct
                                },
                                label = { Text("$pct%") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = BatteryColors.Accent.copy(alpha = 0.22f),
                                    selectedLabelColor = BatteryColors.Accent
                                )
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = BatteryColors.Border)

            OutlinedButton(
                onClick = {
                    val primary = Intent(Intent.ACTION_POWER_USAGE_SUMMARY)
                    val fallback = Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)
                    runCatching {
                        context.startActivity(primary)
                    }.onFailure {
                        runCatching { context.startActivity(fallback) }
                    }
                },
                border = BorderStroke(1.dp, BatteryColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Open system Battery settings", color = BatteryColors.TextSecondary)
            }
        }
    }
}

@Composable
private fun IntervalSelectorRow(
    label: String,
    selectedSec: Int,
    onSelect: (Int) -> Unit
) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = BatteryColors.TextSecondary
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppPreferences.ALLOWED_INTERVALS.forEach { seconds ->
                val selected = selectedSec == seconds
                FilterChip(
                    selected = selected,
                    onClick = { onSelect(seconds) },
                    label = { Text("${seconds}s") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = BatteryColors.Accent.copy(alpha = 0.22f),
                        selectedLabelColor = BatteryColors.Accent
                    )
                )
            }
        }
    }
}
