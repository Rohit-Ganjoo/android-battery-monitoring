package com.local.batterymonitor.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.local.batterymonitor.ui.PermissionsHelper
import com.local.batterymonitor.ui.theme.BatteryColors

@Composable
fun GraphPlaceholderScreen(rawCount: Int) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BatteryColors.Background)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = BatteryColors.Surface),
            border = BorderStroke(1.dp, BatteryColors.Border)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Graph — Stage 2",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = BatteryColors.TextPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "$rawCount samples already recorded locally and ready to plot.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = BatteryColors.Charging,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Interactive pinch-to-zoom, pan, gap detection, and color-coded charging/discharging curves will be added in Stage 2.",
                    style = MaterialTheme.typography.bodySmall,
                    color = BatteryColors.TextSecondary,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
fun AppsPlaceholderScreen(usageAccessGranted: Boolean) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BatteryColors.Background)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = BatteryColors.Surface),
            border = BorderStroke(1.dp, BatteryColors.Border)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Apps — Stages 3 & 4",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = BatteryColors.TextPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Daily screen time (UsageStatsManager) arrives in Stage 3, followed by Estimated per-app and screen-off battery drain in Stage 4.",
                    style = MaterialTheme.typography.bodySmall,
                    color = BatteryColors.TextSecondary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(16.dp))
                if (!usageAccessGranted) {
                    OutlinedButton(
                        onClick = { PermissionsHelper.openUsageAccessSettings(context) },
                        border = BorderStroke(1.dp, BatteryColors.Accent)
                    ) {
                        Text("Grant Usage Access", color = BatteryColors.Accent)
                    }
                } else {
                    Text(
                        text = "Usage Access granted ✓",
                        style = MaterialTheme.typography.bodyMedium,
                        color = BatteryColors.Charging
                    )
                }
            }
        }
    }
}
