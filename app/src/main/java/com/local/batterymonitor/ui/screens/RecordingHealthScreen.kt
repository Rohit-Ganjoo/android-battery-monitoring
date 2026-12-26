package com.local.batterymonitor.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.local.batterymonitor.battery.LastNightReport
import com.local.batterymonitor.battery.SleepHealthAnalyzer
import com.local.batterymonitor.ui.PermissionState
import com.local.batterymonitor.ui.PermissionsHelper
import com.local.batterymonitor.ui.theme.BatteryColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RecordingHealthScreen(
    isServiceRunning: Boolean,
    permissions: PermissionState,
    sleepStartHour: Int,
    sleepEndHour: Int,
    morningNotificationEnabled: Boolean,
    onChangeSleepStartHour: (Int) -> Unit,
    onChangeSleepEndHour: (Int) -> Unit,
    onToggleMorningNotification: (Boolean) -> Unit,
    onStartRecording: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var report by remember { mutableStateOf<LastNightReport?>(null) }

    LaunchedEffect(sleepStartHour, sleepEndHour) {
        report = withContext(Dispatchers.IO) {
            SleepHealthAnalyzer.analyzeLastNight(context)
        }
    }

    val (brandTitle, brandTips) = remember { SleepHealthAnalyzer.brandSpecificTips() }
    val timeFmt = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(BatteryColors.Background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = BatteryColors.TextPrimary)
                }
                Text(
                    text = "Recording Health Check",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = BatteryColors.TextPrimary
                )
            }
        }

        // Sleep window & morning notification settings
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = BatteryColors.Surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Sleep Window", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = BatteryColors.TextPrimary)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Start: ${formatHour12(sleepStartHour)}", style = MaterialTheme.typography.bodyMedium, color = BatteryColors.TextPrimary)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(onClick = { onChangeSleepStartHour((sleepStartHour + 23) % 24) }) { Text("−1h") }
                            OutlinedButton(onClick = { onChangeSleepStartHour((sleepStartHour + 1) % 24) }) { Text("+1h") }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("End: ${formatHour12(sleepEndHour)}", style = MaterialTheme.typography.bodyMedium, color = BatteryColors.TextPrimary)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(onClick = { onChangeSleepEndHour((sleepEndHour + 23) % 24) }) { Text("−1h") }
                            OutlinedButton(onClick = { onChangeSleepEndHour((sleepEndHour + 1) % 24) }) { Text("+1h") }
                        }
                    }
                    HorizontalDivider(color = BatteryColors.Border)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("Morning summary notification", style = MaterialTheme.typography.bodyMedium, color = BatteryColors.TextPrimary)
                            Text("Sent once on first unlock after sleep window (no wakelocks).", style = MaterialTheme.typography.labelSmall, color = BatteryColors.TextMuted)
                        }
                        Switch(checked = morningNotificationEnabled, onCheckedChange = onToggleMorningNotification)
                    }
                }
            }
        }

        // Last night report card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = BatteryColors.Surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Last Night Report", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = BatteryColors.Accent)
                    val r = report
                    if (r == null) {
                        Text("Analyzing…", style = MaterialTheme.typography.bodySmall, color = BatteryColors.TextSecondary)
                    } else if (!r.hasData) {
                        Text(
                            "No data recorded between ${timeFmt.format(Date(r.windowStartMs))} and ${timeFmt.format(Date(r.windowEndMs))}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = BatteryColors.TextSecondary
                        )
                    } else {
                        Text(
                            "${timeFmt.format(Date(r.windowStartMs))} → ${timeFmt.format(Date(r.windowEndMs))}",
                            style = MaterialTheme.typography.labelSmall,
                            color = BatteryColors.TextMuted
                        )
                        HealthRow("Battery %", "${r.startPercent}% → ${r.endPercent}%")
                        HealthRow("Drain rate", r.drainPerHour?.let { String.format(Locale.US, "%.2f %%/h", it) } ?: "Not available")
                        HealthRow("Max temperature", r.maxTempC?.let { String.format(Locale.US, "%.1f °C", it) } ?: "Not available")
                        HealthRow("Recorded", String.format(Locale.US, "%.0f%% of window", r.recordedPercent))

                        if (r.chargingPeriods.isNotEmpty()) {
                            HorizontalDivider(color = BatteryColors.Border)
                            Text("Charging periods", style = MaterialTheme.typography.labelMedium, color = BatteryColors.Charging)
                            r.chargingPeriods.forEach { cp ->
                                Text(
                                    "${timeFmt.format(Date(cp.startMs))} – ${timeFmt.format(Date(cp.endMs))} · ${cp.startPercent}%→${cp.endPercent}% (${cp.chargerType})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BatteryColors.TextPrimary
                                )
                            }
                        }

                        HorizontalDivider(color = BatteryColors.Border)
                        Text("Gaps (${r.gaps.size})", style = MaterialTheme.typography.labelMedium, color = BatteryColors.TextSecondary)
                        if (r.gaps.isEmpty()) {
                            Text("No gaps detected.", style = MaterialTheme.typography.bodySmall, color = BatteryColors.Charging)
                        } else {
                            r.gaps.take(10).forEach { g ->
                                val mins = (g.durationMs / 60_000L).coerceAtLeast(1L)
                                Text(
                                    "${timeFmt.format(Date(g.startMs))} – ${timeFmt.format(Date(g.endMs))} (${mins}m) · ${g.likelyReason}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BatteryColors.TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        // System health & fix buttons
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = BatteryColors.Surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Recording Status & Permissions", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = BatteryColors.TextPrimary)
                    StatusFixRow("Background recording", isServiceRunning, "Start", onStartRecording)
                    StatusFixRow("Notifications", permissions.notificationsGranted, "Grant", onRequestNotificationPermission)
                    StatusFixRow("Battery optimization off", permissions.batteryUnrestricted, "Fix") {
                        PermissionsHelper.requestIgnoreBatteryOptimizations(context)
                    }
                    StatusFixRow("Usage Access", permissions.usageAccessGranted, "Open") {
                        PermissionsHelper.openUsageAccessSettings(context)
                    }
                }
            }
        }

        // Brand-specific guidance
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = BatteryColors.Surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Tips for $brandTitle", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = BatteryColors.Warning)
                    brandTips.forEach { tip ->
                        Text("• $tip", style = MaterialTheme.typography.bodySmall, color = BatteryColors.TextSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun HealthRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = BatteryColors.TextSecondary)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = BatteryColors.TextPrimary)
    }
}

@Composable
private fun StatusFixRow(label: String, ok: Boolean, buttonLabel: String, onFix: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = if (ok) "$label ✓" else label,
            style = MaterialTheme.typography.bodySmall,
            color = if (ok) BatteryColors.Charging else BatteryColors.TextPrimary
        )
        if (!ok) {
            Button(
                onClick = onFix,
                colors = ButtonDefaults.buttonColors(containerColor = BatteryColors.Accent)
            ) {
                Text(buttonLabel, color = Color.White, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

private fun formatHour12(hour: Int): String = when {
    hour == 0 -> "12:00 AM"
    hour < 12 -> "$hour:00 AM"
    hour == 12 -> "12:00 PM"
    else -> "${hour - 12}:00 PM"
}
