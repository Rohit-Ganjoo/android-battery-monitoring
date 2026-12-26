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

        // Theme selector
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
                        text = "Theme",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = BatteryColors.TextPrimary
                    )

                    AppThemeId.entries.forEach { theme ->
                        val selected = theme == selectedThemeId
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) BatteryColors.Accent.copy(alpha = 0.14f) else BatteryColors.SurfaceElevated,
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) BatteryColors.Accent else BatteryColors.Border
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectTheme(theme) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = theme.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (selected) BatteryColors.Accent else BatteryColors.TextPrimary
                                    )
                                    Text(
                                        text = theme.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = BatteryColors.TextSecondary
                                    )
                                }
                                if (selected) {
                                    Text("✓", color = BatteryColors.Accent, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = BatteryColors.Border)

                    // Match app icon to theme toggle (default Off)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = "Match app icon to theme",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = BatteryColors.TextPrimary
                                )
                                Text(
                                    text = "Switches the launcher icon to match any of the 5 themes.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BatteryColors.TextSecondary
                                )
                            }
                            Switch(
                                checked = matchAppIconToTheme,
                                onCheckedChange = onToggleMatchAppIcon
                            )
                        }
                        Text(
                            text = "Note: Some launchers may delay the icon change or remove the home screen shortcut.",
                            style = MaterialTheme.typography.labelSmall,
                            color = BatteryColors.TextMuted
                        )
                    }

                    HorizontalDivider(color = BatteryColors.Border)

                    // Advanced per-theme graph color customization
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
                                text = "Advanced: Graph Colors (${selectedThemeId.label})",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = BatteryColors.TextPrimary
                            )
                            Text(
                                text = "Customize every line, marker, accent, and shade for this theme",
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
                                Text("Reset ${selectedThemeId.label} graph colors", color = BatteryColors.TextSecondary)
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

        // Widget animation toggle
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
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
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "Widget Animation",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = BatteryColors.TextPrimary
                        )
                        Text(
                            text = "Flowing water frames via ViewFlipper (pauses when screen is off or in Power Saver).",
                            style = MaterialTheme.typography.bodySmall,
                            color = BatteryColors.TextSecondary
                        )
                    }
                    Switch(checked = widgetAnimationEnabled, onCheckedChange = onToggleWidgetAnimation)
                }
            }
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
                        text = "Network access: None (no INTERNET permission)",
                        style = MaterialTheme.typography.bodySmall,
                        color = BatteryColors.Charging
                    )
                }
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
