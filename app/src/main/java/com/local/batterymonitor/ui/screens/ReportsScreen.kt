package com.local.batterymonitor.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.local.batterymonitor.reports.ReportPeriodType
import com.local.batterymonitor.ui.ReportsUiState
import com.local.batterymonitor.ui.theme.BatteryColors

@Composable
fun ReportsScreen(
    uiState: ReportsUiState,
    onSelectPeriodType: (ReportPeriodType) -> Unit,
    onStepBack: () -> Unit,
    onStepForward: () -> Unit,
    onGeneratePdf: () -> Unit,
    onOpenPdf: () -> Unit,
    onSharePdf: () -> Unit,
    onBack: () -> Unit
) {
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
                        contentDescription = "Back to Settings",
                        tint = BatteryColors.TextPrimary
                    )
                }
                Text(
                    text = "Reports",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = BatteryColors.TextPrimary
                )
            }
        }

        // Period selector card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = BatteryColors.Surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Select Report Period",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = BatteryColors.TextPrimary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ReportPeriodType.entries.forEach { type ->
                            FilterChip(
                                selected = uiState.periodType == type,
                                onClick = { onSelectPeriodType(type) },
                                label = { Text(type.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = BatteryColors.Accent.copy(alpha = 0.22f),
                                    selectedLabelColor = BatteryColors.Accent
                                )
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(onClick = onStepBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = "Previous",
                                tint = BatteryColors.TextPrimary
                            )
                        }
                        Text(
                            text = uiState.formattedSelection(),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = BatteryColors.TextPrimary
                        )
                        val (_, curEnd) = uiState.windowBounds()
                        val canStepForward = curEnd < System.currentTimeMillis() - 60_000L
                        IconButton(onClick = onStepForward, enabled = canStepForward) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Next",
                                tint = if (canStepForward) BatteryColors.TextPrimary else BatteryColors.TextMuted
                            )
                        }
                    }

                    Button(
                        onClick = onGeneratePdf,
                        enabled = !uiState.isGenerating,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = BatteryColors.Accent)
                    ) {
                        if (uiState.isGenerating) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.padding(horizontal = 6.dp))
                            Text("Generating…", color = Color.White)
                        } else {
                            Text("Generate PDF Report", color = Color.White)
                        }
                    }

                    if (uiState.statusMessage != null) {
                        Text(
                            text = uiState.statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (uiState.isGenerating) BatteryColors.TextSecondary else BatteryColors.Charging
                        )
                    }
                    if (uiState.errorMessage != null) {
                        Text(
                            text = uiState.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = BatteryColors.Error
                        )
                    }
                }
            }
        }

        // Open / Share card once generated
        if (uiState.lastPdfUri != null) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = BatteryColors.Surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Latest PDF Ready",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = BatteryColors.TextPrimary
                        )
                        Text(
                            text = uiState.lastPdfName ?: "BatteryReport.pdf",
                            style = MaterialTheme.typography.bodySmall,
                            color = BatteryColors.TextSecondary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onOpenPdf,
                                modifier = Modifier.weight(1f),
                                border = BorderStroke(1.dp, BatteryColors.Accent)
                            ) {
                                Text("Open", color = BatteryColors.Accent)
                            }
                            Button(
                                onClick = onSharePdf,
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = BatteryColors.Charging)
                            ) {
                                Text("Share", color = Color(0xFF062118))
                            }
                        }
                    }
                }
            }
        }

        // What's included info card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = BatteryColors.Surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Included in PDF (3 A4 Print-Ready Pages)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = BatteryColors.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text("• Summary overview & KPI stat tiles", style = MaterialTheme.typography.bodySmall, color = BatteryColors.TextSecondary)
                    Text("• Battery line chart, drain bars & hourly heatmap", style = MaterialTheme.typography.bodySmall, color = BatteryColors.TextSecondary)
                    Text("• Charging sessions (wired vs wireless, >95%, Overcharged)", style = MaterialTheme.typography.bodySmall, color = BatteryColors.TextSecondary)
                    Text("• Discharge, electrical, heat (>40 °C) & health stats", style = MaterialTheme.typography.bodySmall, color = BatteryColors.TextSecondary)
                    Text("• Apps & category donut chart + grounded insights", style = MaterialTheme.typography.bodySmall, color = BatteryColors.TextSecondary)
                }
            }
        }
    }
}
