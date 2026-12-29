package com.local.batterymonitor.ui.screens

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.local.batterymonitor.battery.BatteryDetails
import com.local.batterymonitor.battery.ChargingSummary
import com.local.batterymonitor.battery.DischargeStats
import com.local.batterymonitor.data.BatteryReadingRaw
import com.local.batterymonitor.ui.AnimatedProgressBar
import com.local.batterymonitor.ui.LiquidWaveFill
import com.local.batterymonitor.ui.OverviewSparkData
import com.local.batterymonitor.ui.PermissionState
import com.local.batterymonitor.ui.PermissionsHelper
import com.local.batterymonitor.ui.SparklineChart
import com.local.batterymonitor.ui.rememberFillProgress
import com.local.batterymonitor.ui.theme.BatteryColors
import com.local.batterymonitor.ui.theme.LocalGraphPalette
import com.local.batterymonitor.ui.theme.LocalIsNothingTheme
import com.local.batterymonitor.ui.theme.NothingFonts
import com.local.batterymonitor.ui.theme.NothingStatusDot
import com.local.batterymonitor.usage.AppUsageRow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val CARD_CORNER = RoundedCornerShape(24.dp)

@Composable
fun OverviewScreen(
    isServiceRunning: Boolean,
    latestReading: BatteryReadingRaw?,
    overviewCurrentMa: Float?,
    latestDetails: BatteryDetails?,
    dischargeStats: DischargeStats?,
    top3Apps: List<AppUsageRow>,
    sparkData: OverviewSparkData,
    permissions: PermissionState,
    onToggleService: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAppsTab: () -> Unit,
    onRequestNotificationPermission: () -> Unit
) {
    val context = LocalContext.current
    val palette = LocalGraphPalette.current
    var showStopConfirm by remember { mutableStateOf(false) }

    val allPermissionsReady = permissions.notificationsGranted &&
        permissions.batteryUnrestricted &&
        permissions.usageAccessGranted

    val stateAccent = when {
        latestReading == null -> BatteryColors.TextSecondary
        latestReading.isCharging && latestReading.chargerType == "Wireless" -> palette.wirelessCharging
        latestReading.isCharging -> palette.wiredCharging
        else -> palette.discharging
    }

    if (showStopConfirm) {
        AlertDialog(
            onDismissRequest = { showStopConfirm = false },
            containerColor = BatteryColors.SurfaceElevated,
            title = { Text("Stop recording?", color = BatteryColors.TextPrimary) },
            text = {
                Text(
                    "Battery data won't be recorded while paused. This will create a gap in your history and graphs.",
                    color = BatteryColors.TextSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showStopConfirm = false
                        onToggleService(false)
                    }
                ) {
                    Text("Stop", color = BatteryColors.Error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showStopConfirm = false }) {
                    Text("Keep recording", color = BatteryColors.TextPrimary)
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(BatteryColors.Background),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Battery Monitor",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = BatteryColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusPill(
                        isRunning = isServiceRunning,
                        onClick = {
                            if (isServiceRunning) showStopConfirm = true else onToggleService(true)
                        }
                    )
                    Surface(
                        shape = CircleShape,
                        color = BatteryColors.Surface,
                        modifier = Modifier.size(36.dp)
                    ) {
                        IconButton(onClick = onOpenSettings) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "Settings",
                                tint = BatteryColors.TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // 1. Hero Battery Card with animated Liquid Wave fill
        item {
            HeroLiquidBatteryCard(
                reading = latestReading,
                waveColor = heroBatteryColor(latestReading?.batteryPercent, stateAccent)
            )
        }

        // 2. Two-column tiles: Time remaining + Used since charge
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Card(
                    modifier = Modifier.weight(1f),
                    shape = CARD_CORNER,
                    colors = CardDefaults.cardColors(containerColor = BatteryColors.Surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TileHeader("Time remaining")
                        val etaText = when {
                            latestReading?.isCharging == true -> "Charging"
                            dischargeStats?.estimatedTimeRemainingMs != null -> formatDuration(dischargeStats.estimatedTimeRemainingMs)
                            else -> "Calculating..."
                        }
                        Text(
                            text = etaText,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = BatteryColors.TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Estimated",
                            style = MaterialTheme.typography.labelSmall,
                            color = BatteryColors.TextMuted
                        )
                    }
                }

                Card(
                    modifier = Modifier.weight(1f),
                    shape = CARD_CORNER,
                    colors = CardDefaults.cardColors(containerColor = BatteryColors.Surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TileHeader("Used since charge")
                        val usedPct = dischargeStats?.percentUsed ?: 0
                        Text(
                            text = if (dischargeStats != null && (dischargeStats.screenOnMs + dischargeStats.screenOffMs) > 0L) "$usedPct%" else "—",
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            color = BatteryColors.TextPrimary,
                            maxLines = 1
                        )
                        AnimatedProgressBar(
                            fraction = (usedPct / 100f).coerceIn(0f, 1f),
                            fillColor = palette.discharging
                        )
                    }
                }
            }
        }

        // 3. Full-width: Since last charge (Screen on / Screen off split bar)
        item {
            SinceLastChargeCard(stats = dischargeStats, screenOnColor = palette.discharging)
        }

        // 4. Full-width: Last charge / Live Charging Summary
        item {
            ChargingSummaryCard(
                isChargingNow = latestReading?.isCharging == true,
                summary = latestDetails?.chargingSummary,
                accentColor = if (latestReading?.isCharging == true && latestReading.chargerType == "Wireless") {
                    palette.wirelessCharging
                } else {
                    palette.wiredCharging
                }
            )
        }

        // 5. Full-width: Top 3 apps (tap opens Apps tab)
        item {
            Top3AppsCard(
                apps = top3Apps,
                barColors = listOf(palette.discharging, palette.wiredCharging, palette.wirelessCharging),
                onClick = onOpenAppsTab
            )
        }

        // 6. Two-column tiles: Current + Power sparklines
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val displayMa = overviewCurrentMa ?: latestReading?.currentMa
                SparklineTile(
                    title = "Current",
                    valueText = displayMa?.let {
                        val sign = if (it > 0f) "+" else ""
                        String.format(Locale.US, "%s%.0f", sign, it)
                    } ?: "—",
                    unitText = if (displayMa != null) "mA" else "N/A",
                    series = sparkData.currentSeries,
                    lineColor = palette.voltageAccent,
                    modifier = Modifier.weight(1f)
                )

                val powerW = latestDetails?.powerWatts
                SparklineTile(
                    title = "Power",
                    valueText = powerW?.let {
                        val sign = if (it > 0f) "+" else ""
                        String.format(Locale.US, "%s%.1f", sign, it)
                    } ?: "—",
                    unitText = if (powerW != null) "W" else "N/A",
                    series = sparkData.powerSeries,
                    lineColor = palette.voltageAccent,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 7. Two-column tiles: Voltage bar gauge + Temperature sparkline
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val vNow = latestReading?.let { it.voltageMv / 1000f }
                val vMin = sparkData.minVoltageV ?: 3.5f
                val vMax = sparkData.maxVoltageV ?: 4.4f
                val vFrac = if (vNow != null && vMax > vMin) ((vNow - vMin) / (vMax - vMin)).coerceIn(0f, 1f) else 0.5f

                Card(
                    modifier = Modifier.weight(1f),
                    shape = CARD_CORNER,
                    colors = CardDefaults.cardColors(containerColor = BatteryColors.Surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TileHeader("Voltage")
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = vNow?.let { String.format(Locale.US, "%.2f", it) } ?: "—",
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                color = BatteryColors.TextPrimary
                            )
                            Text(
                                text = " V",
                                style = MaterialTheme.typography.bodySmall,
                                color = BatteryColors.TextSecondary,
                                modifier = Modifier.padding(bottom = 3.dp)
                            )
                        }
                        AnimatedProgressBar(fraction = vFrac, fillColor = palette.voltageAccent)
                        Text(
                            text = if (sparkData.minVoltageV != null && sparkData.maxVoltageV != null) {
                                String.format(Locale.US, "Today %.2f – %.2f V", sparkData.minVoltageV, sparkData.maxVoltageV)
                            } else {
                                "Range loading…"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = BatteryColors.TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                val tNow = latestReading?.temperatureC
                SparklineTile(
                    title = "Temperature",
                    valueText = tNow?.let { String.format(Locale.US, "%.1f", it) } ?: "—",
                    unitText = "°C",
                    valueColor = palette.wiredCharging,
                    series = sparkData.tempSeries,
                    lineColor = palette.wiredCharging,
                    footerText = if (sparkData.maxTempC != null && sparkData.minTempC != null) {
                        String.format(Locale.US, "High %.1f · Low %.1f", sparkData.maxTempC, sparkData.minTempC)
                    } else null,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 8. Full-width: Battery Health
        item {
            BatteryHealthCard(details = latestDetails)
        }

        // Setup checklist (auto-hides once complete)
        if (!allPermissionsReady) {
            item {
                SetupChecklistCard(
                    permissions = permissions,
                    onRequestNotifications = {
                        if (!permissions.notificationsGranted) onRequestNotificationPermission()
                        else PermissionsHelper.openNotificationSettings(context)
                    },
                    onRequestBatteryOptimization = {
                        PermissionsHelper.requestIgnoreBatteryOptimizations(context)
                    },
                    onRequestUsageAccess = {
                        PermissionsHelper.openUsageAccessSettings(context)
                    }
                )
            }
        }
    }
}

@Composable
private fun TileHeader(title: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = BatteryColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun StatusPill(isRunning: Boolean, onClick: () -> Unit) {
    val dotColor = if (isRunning) Color(0xFF22C55E) else BatteryColors.Warning
    Surface(
        shape = RoundedCornerShape(50),
        color = BatteryColors.Surface,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (LocalIsNothingTheme.current) {
                NothingStatusDot(
                    isActive = isRunning,
                    activeColor = if (isRunning) BatteryColors.Accent else BatteryColors.Warning
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (isRunning) "Recording" else "Paused",
                style = MaterialTheme.typography.labelMedium,
                color = BatteryColors.TextPrimary
            )
        }
    }
}

private fun heroBatteryColor(percent: Int?, fallback: Color): Color {
    val pct = percent ?: return fallback
    return when {
        pct >= 60 -> Color(0xFF2D9B2B) // Forest Green
        pct >= 40 -> Color(0xFFFFD700) // Gold
        pct >= 20 -> Color(0xFFFFA500) // Orange
        pct > 5 -> Color(0xFFE12C2C)   // Red
        else -> Color(0xFFD40000)      // Engineering Orange
    }
}

@Composable
private fun HeroLiquidBatteryCard(
    reading: BatteryReadingRaw?,
    waveColor: Color
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(152.dp),
        shape = CARD_CORNER,
        colors = CardDefaults.cardColors(containerColor = BatteryColors.Surface)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            LiquidWaveFill(
                percent = reading?.batteryPercent ?: 0,
                waveColor = waveColor
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Battery",
                        style = MaterialTheme.typography.labelMedium,
                        color = BatteryColors.TextSecondary
                    )
                    Text(
                        text = reading?.chargingState ?: "Waiting…",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = waveColor
                    )
                }

                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = reading?.batteryPercent?.toString() ?: "--",
                        fontSize = 56.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = if (LocalIsNothingTheme.current) NothingFonts.Doto else null,
                        color = BatteryColors.TextPrimary,
                        lineHeight = 56.sp
                    )
                    Text(
                        text = " %",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Medium,
                        color = BatteryColors.TextSecondary,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }

                val subInfo = if (reading != null) {
                    val timeStr = SimpleDateFormat("h:mm:ss a", Locale.getDefault()).format(Date(reading.timestampMs))
                    "Last sample $timeStr"
                } else {
                    "Waiting for first sample…"
                }
                Text(
                    text = subInfo,
                    style = MaterialTheme.typography.labelSmall,
                    color = BatteryColors.TextSecondary
                )
            }
        }
    }
}

@Composable
private fun SinceLastChargeCard(
    stats: DischargeStats?,
    screenOnColor: Color
) {
    val onMs = stats?.screenOnMs ?: 0L
    val offMs = stats?.screenOffMs ?: 0L
    val totalMs = (onMs + offMs).coerceAtLeast(1L)
    val onFrac = rememberFillProgress(onMs.toFloat() / totalMs.toFloat())

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = CARD_CORNER,
        colors = CardDefaults.cardColors(containerColor = BatteryColors.Surface)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            TileHeader(if (stats?.isLastPeriod == true) "Last discharge" else "Since last charge")

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(screenOnColor))
                    Spacer(modifier = Modifier.width(6.dp))
                    val onRate = stats?.screenOnDrainPerHour?.let { String.format(Locale.US, " · %.1f %%/h", it) } ?: ""
                    Text(
                        text = "Screen on$onRate",
                        style = MaterialTheme.typography.bodySmall,
                        color = BatteryColors.TextPrimary
                    )
                }
                Text(
                    text = if (stats != null) formatDuration(onMs) else "Calculating...",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = BatteryColors.TextPrimary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(BatteryColors.TextMuted))
                    Spacer(modifier = Modifier.width(6.dp))
                    val offRate = stats?.screenOffDrainPerHour?.let { String.format(Locale.US, " · %.1f %%/h", it) } ?: ""
                    Text(
                        text = "Screen off$offRate",
                        style = MaterialTheme.typography.bodySmall,
                        color = BatteryColors.TextSecondary
                    )
                }
                Text(
                    text = if (stats != null) formatDuration(offMs) else "Calculating...",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = BatteryColors.TextPrimary
                )
            }

            // Split Screen-On / Screen-Off bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFF2B303A))
            ) {
                if (onFrac > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(onFrac.coerceIn(0.02f, 1f))
                            .height(8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(screenOnColor)
                    )
                }
            }
        }
    }
}

@Composable
private fun ChargingSummaryCard(
    isChargingNow: Boolean,
    summary: ChargingSummary?,
    accentColor: Color
) {
    val title = when {
        isChargingNow -> "Charging · Live"
        summary != null -> {
            val endTime = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(summary.endMs))
            "Last charge · $endTime"
        }
        else -> "Last charge"
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = CARD_CORNER,
        colors = CardDefaults.cardColors(containerColor = BatteryColors.Surface)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            TileHeader(title)

            if (summary == null) {
                Text(
                    text = "No completed charge recorded yet (sessions under 1 min or with 0% gain are ignored).",
                    style = MaterialTheme.typography.bodySmall,
                    color = BatteryColors.TextSecondary
                )
            } else {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "+${summary.percentGained}%",
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = accentColor
                    )
                    Text(
                        text = "in ${formatDuration(summary.durationMs)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = BatteryColors.TextPrimary,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }

                AnimatedProgressBar(
                    fraction = (summary.endPercent / 100f).coerceIn(0f, 1f),
                    fillColor = accentColor
                )

                InfoRow(
                    left = "${summary.startPercent}% → ${summary.endPercent}%",
                    right = summary.estimatedMahAdded?.let { String.format(Locale.US, "%.0f mAh (est.)", it) } ?: "Not available"
                )
                if (isChargingNow) {
                    val etaValue = when {
                        summary.endPercent >= 100 -> "Full"
                        summary.timeToFullMs != null -> (if (summary.timeToFullFromSystem) "" else "Est. ") + formatDuration(summary.timeToFullMs)
                        else -> "Calculating..."
                    }
                    InfoRow("Time to full", etaValue)
                }
                InfoRow(
                    left = "Speed",
                    right = summary.speedPercentPerHour?.let { String.format(Locale.US, "%.1f %%/h", it) } ?: "Calculating..."
                )
                InfoRow(
                    left = "Power avg / peak",
                    right = if (summary.avgPowerWatts != null || summary.peakPowerWatts != null) {
                        val a = summary.avgPowerWatts?.let { String.format(Locale.US, "%.1f", it) } ?: "—"
                        val p = summary.peakPowerWatts?.let { String.format(Locale.US, "%.1f", it) } ?: "—"
                        "$a / $p W"
                    } else "Not available"
                )
                InfoRow(
                    left = "Max temperature",
                    right = summary.maxTemperatureC?.let { String.format(Locale.US, "%.1f °C", it) } ?: "Not available"
                )
            }
        }
    }
}

@Composable
private fun Top3AppsCard(
    apps: List<AppUsageRow>,
    barColors: List<Color>,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = CARD_CORNER,
        colors = CardDefaults.cardColors(containerColor = BatteryColors.Surface)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            TileHeader("Top 3 apps")
            if (apps.isEmpty()) {
                Text(
                    text = "No foreground app drain recorded since last charge yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = BatteryColors.TextSecondary
                )
            } else {
                val maxMah = (apps.maxOfOrNull { it.estimatedDrainMah } ?: 1f).coerceAtLeast(1f)
                apps.forEachIndexed { idx, app ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${app.label} · ${formatAppDuration(app.screenTimeMs)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = BatteryColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 8.dp)
                            )
                            Text(
                                text = String.format(Locale.US, "%.0f mAh", app.estimatedDrainMah),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = BatteryColors.TextPrimary
                            )
                        }
                        AnimatedProgressBar(
                            fraction = (app.estimatedDrainMah / maxMah).coerceIn(0.05f, 1f),
                            fillColor = barColors[idx % barColors.size]
                        )
                    }
                }
                Text(
                    text = "Estimated, since last charge · Tap to view all",
                    style = MaterialTheme.typography.labelSmall,
                    color = BatteryColors.TextMuted
                )
            }
        }
    }
}

@Composable
private fun SparklineTile(
    title: String,
    valueText: String,
    unitText: String,
    series: List<Float>,
    lineColor: Color,
    valueColor: Color = BatteryColors.TextPrimary,
    footerText: String? = null,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = CARD_CORNER,
        colors = CardDefaults.cardColors(containerColor = BatteryColors.Surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TileHeader(title)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = valueText,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = valueColor,
                    maxLines = 1
                )
                Text(
                    text = " $unitText",
                    style = MaterialTheme.typography.bodySmall,
                    color = BatteryColors.TextSecondary,
                    modifier = Modifier.padding(bottom = 3.dp)
                )
            }
            SparklineChart(
                values = series,
                lineColor = lineColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
            )
            if (footerText != null) {
                Text(
                    text = footerText,
                    style = MaterialTheme.typography.labelSmall,
                    color = BatteryColors.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun BatteryHealthCard(details: BatteryDetails?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = CARD_CORNER,
        colors = CardDefaults.cardColors(containerColor = BatteryColors.Surface)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TileHeader("Battery health")
            Text(
                text = details?.healthStatus ?: "Unknown",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = BatteryColors.TextPrimary
            )
            InfoRow(
                left = "Estimate",
                right = details?.healthPercent?.let {
                    String.format(Locale.US, "%.1f%% (Estimated)", it.coerceAtMost(100f))
                } ?: "Needs a longer charge"
            )
            InfoRow(
                left = "Remaining",
                right = details?.remainingMah?.let { String.format(Locale.US, "%.0f mAh", it) } ?: "Not available"
            )
            InfoRow(
                left = "Design capacity",
                right = details?.designCapacityMah?.let { String.format(Locale.US, "%.0f mAh", it) } ?: "Not available"
            )
            InfoRow(
                left = "Cycle count",
                right = details?.cycleCount?.toString() ?: "0"
            )
            InfoRow(
                left = "Full charging count (>90%)",
                right = details?.fullChargeCount?.toString() ?: "0"
            )
        }
    }
}

@Composable
private fun InfoRow(left: String, right: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = left,
            style = MaterialTheme.typography.bodySmall,
            color = BatteryColors.TextSecondary,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = right,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = BatteryColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun formatDuration(durationMs: Long): String {
    val totalMin = (durationMs / 60_000L).coerceAtLeast(0L)
    val hours = totalMin / 60L
    val mins = totalMin % 60L
    return when {
        hours > 0L -> "${hours}h ${mins}m"
        totalMin > 0L -> "${mins}m"
        else -> "${(durationMs / 1000L).coerceAtLeast(0L)}s"
    }
}

@Composable
private fun SetupChecklistCard(
    permissions: PermissionState,
    onRequestNotifications: () -> Unit,
    onRequestBatteryOptimization: () -> Unit,
    onRequestUsageAccess: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = CARD_CORNER,
        colors = CardDefaults.cardColors(containerColor = BatteryColors.Surface),
        border = BorderStroke(1.dp, BatteryColors.Warning.copy(alpha = 0.4f))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val deviceName = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}"
            val androidVer = "Android ${Build.VERSION.RELEASE}"
            Text(
                text = "Setup Recommended ($deviceName · $androidVer)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = BatteryColors.Warning
            )
            PermissionRow(
                title = "Notifications",
                desc = "Required to display the persistent monitoring notification.",
                granted = permissions.notificationsGranted,
                buttonLabel = "Grant",
                onClick = onRequestNotifications
            )
            PermissionRow(
                title = "Battery Optimization Off",
                desc = "Set Battery to \"Unrestricted\" so recording is never paused.",
                granted = permissions.batteryUnrestricted,
                buttonLabel = "Configure",
                onClick = onRequestBatteryOptimization
            )
            PermissionRow(
                title = "Usage Access",
                desc = "Lets the app record the foreground app for screen time & drain estimates.",
                granted = permissions.usageAccessGranted,
                buttonLabel = "Open",
                onClick = onRequestUsageAccess
            )
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    desc: String,
    granted: Boolean,
    buttonLabel: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(
                text = if (granted) "$title ✓" else title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = if (granted) BatteryColors.Charging else BatteryColors.TextPrimary
            )
            Text(
                text = desc,
                style = MaterialTheme.typography.bodySmall,
                color = BatteryColors.TextSecondary
            )
        }
        if (!granted) {
            OutlinedButton(
                onClick = onClick,
                border = BorderStroke(1.dp, BatteryColors.Accent)
            ) {
                Text(buttonLabel, color = BatteryColors.Accent)
            }
        }
    }
}
