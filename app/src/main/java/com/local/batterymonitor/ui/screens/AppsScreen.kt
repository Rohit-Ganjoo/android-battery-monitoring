package com.local.batterymonitor.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.drawable.Drawable
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.local.batterymonitor.data.AppCategoryEntity
import com.local.batterymonitor.graph.GraphRange
import com.local.batterymonitor.ui.AnimatedProgressBar
import com.local.batterymonitor.ui.AppsSortColumn
import com.local.batterymonitor.ui.AppsUiState
import com.local.batterymonitor.ui.rememberFillProgress
import com.local.batterymonitor.ui.theme.BatteryColors
import androidx.compose.material3.Checkbox
import com.local.batterymonitor.data.BuiltInCategories
import com.local.batterymonitor.usage.AppUsageRow
import com.local.batterymonitor.usage.BackgroundNetworkClue
import com.local.batterymonitor.usage.BackgroundNetworkScanner
import com.local.batterymonitor.usage.SystemGroupBreakdown
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.hypot

// Share-based tier colors:
// High (>= 30%): Orange shades, Medium (10% to <30%): Blue shades, Low (< 10%): Green shades
private val HIGH_SHADES = listOf(Color(0xFFF97316), Color(0xFFFB923C), Color(0xFFEA580C))
private val MEDIUM_SHADES = listOf(Color(0xFF3B82F6), Color(0xFF60A5FA), Color(0xFF2563EB))
private val LOW_SHADES = listOf(Color(0xFF10B981), Color(0xFF34D399), Color(0xFF059669))

private data class ChartEntry(
    val id: String,
    val label: String,
    val drainMah: Float,
    val sharePercent: Float,
    val isGroupedOthers: Boolean = false
)

private fun colorForShare(sharePercent: Float, shadeIndex: Int): Color = when {
    sharePercent >= 30f -> HIGH_SHADES[shadeIndex % HIGH_SHADES.size]
    sharePercent >= 10f -> MEDIUM_SHADES[shadeIndex % MEDIUM_SHADES.size]
    else -> LOW_SHADES[shadeIndex % LOW_SHADES.size]
}

@Composable
fun AppsScreen(
    uiState: AppsUiState,
    categories: List<AppCategoryEntity>,
    onRefresh: () -> Unit,
    onSelectDay: (Int) -> Unit,
    onSelectRange: (GraphRange) -> Unit,
    onStepWindowPrev: () -> Unit,
    onStepWindowNext: () -> Unit,
    onToggleSystemApps: (Boolean) -> Unit,
    onDrillIntoCategory: (String) -> Unit,
    onBackToAll: () -> Unit,
    onToggleSort: (AppsSortColumn) -> Unit,
    onAssignAppCategory: (String, String) -> Unit,
    onAssignMultipleCategories: (List<String>, String) -> Unit = { _, _ -> },
    onAddCategory: (String) -> Unit,
    onRenameCategory: (String, String) -> Unit,
    onDeleteCategory: (String) -> Unit
) {
    LaunchedEffect(Unit) {
        onRefresh()
    }

    val context = LocalContext.current
    var showManageCategories by remember { mutableStateOf(false) }
    var showUncategorisedBatch by remember { mutableStateOf(false) }
    var selectedAppDetails by remember { mutableStateOf<AppUsageRow?>(null) }
    var appToReassign by remember { mutableStateOf<AppUsageRow?>(null) }
    var dateMenuExpanded by remember { mutableStateOf(false) }
    var rangeMenuExpanded by remember { mutableStateOf(false) }

    if (showManageCategories) {
        ManageCategoriesDialog(
            categories = categories,
            onAdd = onAddCategory,
            onRename = onRenameCategory,
            onDelete = onDeleteCategory,
            onDismiss = { showManageCategories = false }
        )
    }

    if (showUncategorisedBatch && uiState.report != null && uiState.report.uncategorisedApps.isNotEmpty()) {
        UncategorisedBatchDialog(
            apps = uiState.report.uncategorisedApps,
            categories = categories,
            onAssign = { pkgs, catId ->
                onAssignMultipleCategories(pkgs, catId)
                showUncategorisedBatch = false
            },
            onDismiss = { showUncategorisedBatch = false }
        )
    }

    if (selectedAppDetails != null) {
        val app = selectedAppDetails!!
        val catName = categories.firstOrNull { it.id == app.categoryId }?.name ?: "Other"
        AppDetailDialog(
            app = app,
            categoryName = catName,
            onChangeCategory = {
                selectedAppDetails = null
                appToReassign = app
            },
            onForceStop = {
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:${app.packageName}")
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                runCatching { context.startActivity(intent) }
            },
            onDismiss = { selectedAppDetails = null }
        )
    }

    if (appToReassign != null) {
        ReassignCategoryDialog(
            app = appToReassign!!,
            categories = categories,
            onSelect = { catId ->
                onAssignAppCategory(appToReassign!!.packageName, catId)
                appToReassign = null
            },
            onDismiss = { appToReassign = null }
        )
    }

    val report = uiState.report
    val selectedCategory = report?.categories?.firstOrNull { it.categoryId == uiState.selectedCategoryId }
    val isLevel2 = selectedCategory != null

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(BatteryColors.Background),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header + Manage Categories
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Apps",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = BatteryColors.TextPrimary
                    )
                    Text(
                        text = "Screen time & Estimated battery drain",
                        style = MaterialTheme.typography.bodySmall,
                        color = BatteryColors.TextSecondary
                    )
                }
                OutlinedButton(
                    onClick = { showManageCategories = true },
                    border = BorderStroke(1.dp, BatteryColors.Border),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text("Categories", color = BatteryColors.TextPrimary, style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        // Date & Interval dropdown menus (matching Graph tab)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        OutlinedButton(
                            onClick = { dateMenuExpanded = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, BatteryColors.Border),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = uiState.currentDay.label,
                                color = BatteryColors.TextPrimary,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(
                                imageVector = Icons.Default.ArrowDropDown,
                                contentDescription = "Select date",
                                tint = BatteryColors.TextSecondary
                            )
                        }
                        DropdownMenu(
                            expanded = dateMenuExpanded,
                            onDismissRequest = { dateMenuExpanded = false },
                            modifier = Modifier.background(BatteryColors.SurfaceElevated)
                        ) {
                            uiState.days.forEachIndexed { index, day ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = day.label,
                                            color = if (index == uiState.selectedDayIndex) BatteryColors.Accent else BatteryColors.TextPrimary
                                        )
                                    },
                                    onClick = {
                                        dateMenuExpanded = false
                                        onSelectDay(index)
                                    }
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        OutlinedButton(
                            onClick = { rangeMenuExpanded = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, BatteryColors.Border),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "Range: ${uiState.selectedRange.label}",
                                color = BatteryColors.TextPrimary,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(
                                imageVector = Icons.Default.ArrowDropDown,
                                contentDescription = "Select interval",
                                tint = BatteryColors.TextSecondary
                            )
                        }
                        DropdownMenu(
                            expanded = rangeMenuExpanded,
                            onDismissRequest = { rangeMenuExpanded = false },
                            modifier = Modifier.background(BatteryColors.SurfaceElevated)
                        ) {
                            GraphRange.entries.forEach { range ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = range.label,
                                            color = if (range == uiState.selectedRange) BatteryColors.Accent else BatteryColors.TextPrimary
                                        )
                                    },
                                    onClick = {
                                        rangeMenuExpanded = false
                                        onSelectRange(range)
                                    }
                                )
                            }
                        }
                    }
                }

                if (uiState.selectedRange != GraphRange.H24 && uiState.windowEndMs > uiState.windowStartMs) {
                    val fmt = SimpleDateFormat("h:mm a", Locale.getDefault())
                    val winLabel = "${fmt.format(Date(uiState.windowStartMs))} – ${fmt.format(Date(uiState.windowEndMs))}"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(onClick = onStepWindowPrev, enabled = uiState.windowStartMs > uiState.currentDay.startMs) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous window", tint = BatteryColors.TextPrimary)
                        }
                        Text(
                            text = winLabel,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = BatteryColors.TextPrimary
                        )
                        val maxEnd = if (uiState.selectedDayIndex == 0) System.currentTimeMillis() else uiState.currentDay.endMs
                        IconButton(onClick = onStepWindowNext, enabled = uiState.windowEndMs < maxEnd - 15_000L) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next window", tint = BatteryColors.TextPrimary)
                        }
                    }
                }
            }
        }

        // Show system apps toggle
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = BatteryColors.Surface),
                border = BorderStroke(1.dp, BatteryColors.Border)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Show system apps", style = MaterialTheme.typography.bodyMedium, color = BatteryColors.TextPrimary)
                        Text(
                            text = if (uiState.showSystemApps) "Showing individual system apps" else "Grouped as one \"System\" row",
                            style = MaterialTheme.typography.labelSmall,
                            color = BatteryColors.TextMuted
                        )
                    }
                    Switch(checked = uiState.showSystemApps, onCheckedChange = onToggleSystemApps)
                }
            }
        }

        // Loading or Empty state
        if (uiState.isLoading) {
            item {
                Box(modifier = Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = BatteryColors.Accent)
                }
            }
        } else if (report == null || !report.hasAnyRecordedData) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = BatteryColors.Surface),
                    border = BorderStroke(1.dp, BatteryColors.Border)
                ) {
                    Text(
                        text = "No data recorded",
                        style = MaterialTheme.typography.titleMedium,
                        color = BatteryColors.TextSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(32.dp)
                    )
                }
            }
        } else {
            // Partial recording notice
            if (report.recordedCoveragePercent < 90f) {
                item {
                    Text(
                        text = String.format(
                            Locale.US,
                            "Partly recorded: %.0f%% of this window has battery data (gaps are excluded).",
                            report.recordedCoveragePercent
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = BatteryColors.Warning,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }

            // Breadcrumb & back button when drilled into Level 2
            if (isLevel2 && selectedCategory != null) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBackToAll) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = BatteryColors.TextPrimary)
                        }
                        Text(
                            text = "All  >  ${selectedCategory.categoryName}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = BatteryColors.Accent
                        )
                    }
                }
            }

            // Build chart entries from the exact same report & level
            val barEntries: List<ChartEntry> = if (isLevel2 && selectedCategory != null) {
                selectedCategory.apps.map {
                    ChartEntry(it.packageName, it.label, it.estimatedDrainMah, it.sharePercent)
                }
            } else {
                report.categories.map {
                    ChartEntry(it.categoryId, it.categoryName, it.estimatedDrainMah, it.sharePercent)
                }
            }

            // Pie-only grouping: slices under 3% go into "Others"
            val pieEntries: List<ChartEntry> = run {
                val main = barEntries.filter { it.sharePercent >= 3f }
                val small = barEntries.filter { it.sharePercent < 3f }
                if (small.size >= 2) {
                    val othersDrain = small.sumOf { it.drainMah.toDouble() }.toFloat()
                    val othersShare = small.sumOf { it.sharePercent.toDouble() }.toFloat()
                    main + ChartEntry("__others__", "Others", othersDrain, othersShare, isGroupedOthers = true)
                } else {
                    barEntries
                }
            }

            val centerDrainMah = if (isLevel2 && selectedCategory != null) selectedCategory.estimatedDrainMah else report.totalAppDrainMah
            val centerTitle = if (isLevel2) "Category\nEstimated" else "Estimated\nApp Drain"

            // Two-column summary tiles: Screen time + App drain (matching mockup)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Card(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = BatteryColors.Surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Screen time", style = MaterialTheme.typography.labelMedium, color = BatteryColors.TextSecondary)
                            Text(
                                text = formatAppDuration(if (isLevel2 && selectedCategory != null) selectedCategory.screenTimeMs else report.totalScreenTimeMs),
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Bold,
                                color = BatteryColors.TextPrimary,
                                maxLines = 1
                            )
                        }
                    }
                    Card(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = BatteryColors.Surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("App drain", style = MaterialTheme.typography.labelMedium, color = BatteryColors.TextSecondary)
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    text = String.format(Locale.US, "%.0f", centerDrainMah),
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = BatteryColors.TextPrimary,
                                    maxLines = 1
                                )
                                Text(
                                    text = " mAh",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BatteryColors.TextSecondary,
                                    modifier = Modifier.padding(bottom = 3.dp)
                                )
                            }
                            Text("Estimated", style = MaterialTheme.typography.labelSmall, color = BatteryColors.TextMuted)
                        }
                    }
                }
            }

            // Donut Pie Chart (borderless 24dp card with animated sweep fill on open)
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = BatteryColors.Surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DonutChart(
                            entries = pieEntries,
                            centerTitle = centerTitle,
                            centerValue = String.format(Locale.US, "%.0f mAh", centerDrainMah),
                            onEntryClick = { entry ->
                                if (!isLevel2 && !entry.isGroupedOthers) {
                                    onDrillIntoCategory(entry.id)
                                }
                            }
                        )
                        // Share tier legend
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TierLegend(HIGH_SHADES[0], "High ≥30%")
                            TierLegend(MEDIUM_SHADES[0], "Med 10–29%")
                            TierLegend(LOW_SHADES[0], "Low <10%")
                        }
                    }
                }
            }

            // Sorted Horizontal Bar Chart (borderless 24dp card with animated bars)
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
                            text = if (isLevel2) "Apps in ${selectedCategory?.categoryName} (Estimated)" else "Drain by Category (Estimated)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = BatteryColors.TextPrimary
                        )
                        val maxVal = (barEntries.maxOfOrNull { it.drainMah } ?: 1f).coerceAtLeast(1f)
                        barEntries.forEachIndexed { idx, entry ->
                            val barColor = colorForShare(entry.sharePercent, idx)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(enabled = !isLevel2) { onDrillIntoCategory(entry.id) }
                                    .padding(vertical = 2.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = entry.label,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = BatteryColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = String.format(Locale.US, "%.0f mAh (%.1f%%)", entry.drainMah, entry.sharePercent),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = BatteryColors.TextSecondary
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                AnimatedProgressBar(
                                    fraction = (entry.drainMah / maxVal).coerceIn(0.02f, 1f),
                                    fillColor = barColor,
                                    height = 10.dp
                                )
                            }
                        }
                    }
                }
            }

            // Screen-off drain card (borderless 24dp, large purple value matching mockup)
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = BatteryColors.Surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Screen-off drain",
                            style = MaterialTheme.typography.labelMedium,
                            color = BatteryColors.TextSecondary
                        )
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = String.format(Locale.US, "%.0f", report.screenOffDrainMah),
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Bold,
                                color = BatteryColors.Purple
                            )
                            Text(
                                text = " mAh",
                                style = MaterialTheme.typography.bodySmall,
                                color = BatteryColors.TextSecondary,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }
                        Text(
                            text = "Estimated · ${formatAppDuration(report.screenOffTimeMs)} screen off",
                            style = MaterialTheme.typography.labelSmall,
                            color = BatteryColors.TextMuted
                        )
                    }
                }
            }

            // Uncategorised apps batch assignment banner
            if (report.uncategorisedApps.isNotEmpty()) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showUncategorisedBatch = true },
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = BatteryColors.Surface),
                        border = BorderStroke(1.dp, BatteryColors.Warning.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Uncategorised apps (${report.uncategorisedApps.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = BatteryColors.TextPrimary
                                )
                                Text(
                                    text = "Tap to assign several apps to categories at once",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BatteryColors.TextSecondary
                                )
                            }
                            Text("Assign ›", style = MaterialTheme.typography.labelMedium, color = BatteryColors.Warning)
                        }
                    }
                }
            }

            // Expandable System breakdown (8 sub-groups -> individual apps)
            if (!uiState.showSystemApps && report.systemGroups.isNotEmpty()) {
                item {
                    ExpandableSystemBreakdownCard(
                        groups = report.systemGroups,
                        onAppClick = { selectedAppDetails = it }
                    )
                }
            }

            // Possible background activity (NetworkStatsManager clue only)
            if (report.backgroundClues.isNotEmpty()) {
                item {
                    PossibleBackgroundActivityCard(clues = report.backgroundClues)
                }
            }

            // Sortable Table below the charts
            item {
                if (isLevel2 && selectedCategory != null) {
                    AppsLevel2Table(
                        rows = selectedCategory.apps,
                        sortColumn = uiState.sortColumn,
                        sortAscending = uiState.sortAscending,
                        onToggleSort = onToggleSort,
                        onAppClick = { row ->
                            if (!row.isSystemRollup) selectedAppDetails = row
                        }
                    )
                } else {
                    AppsLevel1Table(
                        categories = report.categories,
                        totalScreenTimeMs = report.totalScreenTimeMs,
                        totalDrainMah = report.totalAppDrainMah,
                        sortColumn = uiState.sortColumn,
                        sortAscending = uiState.sortAscending,
                        onToggleSort = onToggleSort,
                        onCategoryClick = onDrillIntoCategory
                    )
                }
            }
        }
    }
}

@Composable
private fun DonutChart(
    entries: List<ChartEntry>,
    centerTitle: String,
    centerValue: String,
    onEntryClick: (ChartEntry) -> Unit
) {
    val total = entries.sumOf { it.drainMah.toDouble() }.toFloat().coerceAtLeast(1f)
    val gapDeg = if (entries.size > 1) 2.5f else 0f
    val sweeps = entries.map { (it.drainMah / total) * 360f }
    val fillAnim = rememberFillProgress(1f, durationMs = 750)

    Box(
        modifier = Modifier
            .size(210.dp)
            .pointerInput(entries) {
                detectTapGestures { offset ->
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val dx = offset.x - cx
                    val dy = offset.y - cy
                    val r = hypot(dx, dy)
                    val outer = size.width / 2f
                    val inner = outer * 0.56f
                    if (r in inner..outer) {
                        var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat() + 90f
                        if (angle < 0f) angle += 360f
                        var acc = 0f
                        for (i in entries.indices) {
                            if (angle in acc..(acc + sweeps[i])) {
                                onEntryClick(entries[i])
                                break
                            }
                            acc += sweeps[i]
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
            val strokePx = 38f
            var startAngle = -90f
            entries.forEachIndexed { idx, entry ->
                val rawSweep = sweeps[idx] * fillAnim
                val drawSweep = (rawSweep - gapDeg).coerceAtLeast(0.5f)
                val color = if (entry.isGroupedOthers) Color(0xFF6B7280) else colorForShare(entry.sharePercent, idx)
                drawArc(
                    color = color,
                    startAngle = startAngle + gapDeg / 2f,
                    sweepAngle = drawSweep,
                    useCenter = false,
                    style = Stroke(width = strokePx, cap = StrokeCap.Butt),
                    topLeft = Offset(strokePx / 2f, strokePx / 2f),
                    size = Size(size.width - strokePx, size.height - strokePx)
                )
                startAngle += rawSweep
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = centerValue,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = BatteryColors.TextPrimary
            )
            Text(
                text = centerTitle,
                style = MaterialTheme.typography.labelSmall,
                color = BatteryColors.TextSecondary,
                textAlign = TextAlign.Center,
                lineHeight = 13.sp
            )
        }
    }
}

@Composable
private fun TierLegend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(modifier = Modifier.width(4.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = BatteryColors.TextSecondary)
    }
}

@Composable
private fun AppsLevel1Table(
    categories: List<com.local.batterymonitor.usage.CategoryUsageRow>,
    totalScreenTimeMs: Long,
    totalDrainMah: Float,
    sortColumn: AppsSortColumn,
    sortAscending: Boolean,
    onToggleSort: (AppsSortColumn) -> Unit,
    onCategoryClick: (String) -> Unit
) {
    val sorted = remember(categories, sortColumn, sortAscending) {
        val base = when (sortColumn) {
            AppsSortColumn.NAME -> categories.sortedBy { it.categoryName.lowercase() }
            AppsSortColumn.SCREEN_TIME -> categories.sortedBy { it.screenTimeMs }
            AppsSortColumn.DRAIN_MAH, AppsSortColumn.DRAIN_PER_HOUR -> categories.sortedBy { it.estimatedDrainMah }
            AppsSortColumn.SHARE -> categories.sortedBy { it.sharePercent }
        }
        if (sortAscending) base else base.reversed()
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = BatteryColors.Surface)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth()) {
                SortableHeader("Category", AppsSortColumn.NAME, sortColumn, sortAscending, onToggleSort, Modifier.weight(1.3f))
                SortableHeader("Time", AppsSortColumn.SCREEN_TIME, sortColumn, sortAscending, onToggleSort, Modifier.weight(0.9f))
                SortableHeader("Est. mAh", AppsSortColumn.DRAIN_MAH, sortColumn, sortAscending, onToggleSort, Modifier.weight(0.9f))
                SortableHeader("Share", AppsSortColumn.SHARE, sortColumn, sortAscending, onToggleSort, Modifier.weight(0.8f))
            }
            HorizontalDivider(color = BatteryColors.Border)
            sorted.forEach { cat ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onCategoryClick(cat.categoryId) }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(cat.categoryName, style = MaterialTheme.typography.bodySmall, color = BatteryColors.TextPrimary, modifier = Modifier.weight(1.3f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(formatAppDuration(cat.screenTimeMs), style = MaterialTheme.typography.bodySmall, color = BatteryColors.TextSecondary, modifier = Modifier.weight(0.9f))
                    Text(String.format(Locale.US, "%.0f", cat.estimatedDrainMah), style = MaterialTheme.typography.bodySmall, color = BatteryColors.TextPrimary, modifier = Modifier.weight(0.9f))
                    Text(String.format(Locale.US, "%.1f%%", cat.sharePercent), style = MaterialTheme.typography.bodySmall, color = BatteryColors.TextSecondary, modifier = Modifier.weight(0.8f))
                }
            }
            HorizontalDivider(color = BatteryColors.Border)
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text("Total (Estimated)", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = BatteryColors.TextPrimary, modifier = Modifier.weight(1.3f))
                Text(formatAppDuration(totalScreenTimeMs), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = BatteryColors.TextPrimary, modifier = Modifier.weight(0.9f))
                Text(String.format(Locale.US, "%.0f", totalDrainMah), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = BatteryColors.TextPrimary, modifier = Modifier.weight(0.9f))
                Text("100%", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = BatteryColors.TextPrimary, modifier = Modifier.weight(0.8f))
            }
        }
    }
}

@Composable
private fun AppsLevel2Table(
    rows: List<AppUsageRow>,
    sortColumn: AppsSortColumn,
    sortAscending: Boolean,
    onToggleSort: (AppsSortColumn) -> Unit,
    onAppClick: (AppUsageRow) -> Unit
) {
    val sorted = remember(rows, sortColumn, sortAscending) {
        val base = when (sortColumn) {
            AppsSortColumn.NAME -> rows.sortedBy { it.label.lowercase() }
            AppsSortColumn.SCREEN_TIME -> rows.sortedBy { it.screenTimeMs }
            AppsSortColumn.DRAIN_MAH -> rows.sortedBy { it.estimatedDrainMah }
            AppsSortColumn.SHARE -> rows.sortedBy { it.sharePercent }
            AppsSortColumn.DRAIN_PER_HOUR -> rows.sortedBy { it.drainPerHourMah }
        }
        if (sortAscending) base else base.reversed()
    }
    val totalTime = rows.sumOf { it.screenTimeMs }
    val totalDrain = rows.sumOf { it.estimatedDrainMah.toDouble() }.toFloat()

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = BatteryColors.Surface)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth()) {
                SortableHeader("App", AppsSortColumn.NAME, sortColumn, sortAscending, onToggleSort, Modifier.weight(1.4f))
                SortableHeader("Time", AppsSortColumn.SCREEN_TIME, sortColumn, sortAscending, onToggleSort, Modifier.weight(0.8f))
                SortableHeader("mAh", AppsSortColumn.DRAIN_MAH, sortColumn, sortAscending, onToggleSort, Modifier.weight(0.7f))
                SortableHeader("%", AppsSortColumn.SHARE, sortColumn, sortAscending, onToggleSort, Modifier.weight(0.65f))
                SortableHeader("/h", AppsSortColumn.DRAIN_PER_HOUR, sortColumn, sortAscending, onToggleSort, Modifier.weight(0.7f))
            }
            HorizontalDivider(color = BatteryColors.Border)
            sorted.forEach { app ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !app.isSystemRollup) { onAppClick(app) }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(modifier = Modifier.weight(1.4f).padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        AppIconSmall(app.icon, isSystem = app.isSystemRollup)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(app.label, style = MaterialTheme.typography.bodySmall, color = BatteryColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(formatAppDuration(app.screenTimeMs), style = MaterialTheme.typography.labelSmall, color = BatteryColors.TextSecondary, modifier = Modifier.weight(0.8f))
                    Text(String.format(Locale.US, "%.0f", app.estimatedDrainMah), style = MaterialTheme.typography.labelSmall, color = BatteryColors.TextPrimary, modifier = Modifier.weight(0.7f))
                    Text(String.format(Locale.US, "%.1f", app.sharePercent), style = MaterialTheme.typography.labelSmall, color = BatteryColors.TextSecondary, modifier = Modifier.weight(0.65f))
                    Text(String.format(Locale.US, "%.0f", app.drainPerHourMah), style = MaterialTheme.typography.labelSmall, color = BatteryColors.TextSecondary, modifier = Modifier.weight(0.7f))
                }
            }
            HorizontalDivider(color = BatteryColors.Border)
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text("Total (Est.)", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = BatteryColors.TextPrimary, modifier = Modifier.weight(1.4f))
                Text(formatAppDuration(totalTime), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = BatteryColors.TextPrimary, modifier = Modifier.weight(0.8f))
                Text(String.format(Locale.US, "%.0f", totalDrain), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = BatteryColors.TextPrimary, modifier = Modifier.weight(0.7f))
                Text("—", style = MaterialTheme.typography.labelSmall, color = BatteryColors.TextMuted, modifier = Modifier.weight(0.65f))
                Text("—", style = MaterialTheme.typography.labelSmall, color = BatteryColors.TextMuted, modifier = Modifier.weight(0.7f))
            }
            Text(
                text = "Tap any app for details, force stop, or category. All drain values are Estimated.",
                style = MaterialTheme.typography.labelSmall,
                color = BatteryColors.TextMuted
            )
        }
    }
}

@Composable
private fun SortableHeader(
    label: String,
    column: AppsSortColumn,
    activeColumn: AppsSortColumn,
    ascending: Boolean,
    onToggleSort: (AppsSortColumn) -> Unit,
    modifier: Modifier = Modifier
) {
    val arrow = if (activeColumn == column) (if (ascending) " ↑" else " ↓") else ""
    Text(
        text = "$label$arrow",
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = if (activeColumn == column) BatteryColors.Accent else BatteryColors.TextMuted,
        modifier = modifier.clickable { onToggleSort(column) }
    )
}

@Composable
private fun AppIconSmall(drawable: Drawable?, isSystem: Boolean = false) {
    val bitmap = remember(drawable) {
        drawable?.let {
            val size = 64
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = AndroidCanvas(bmp)
            it.setBounds(0, 0, size, size)
            it.draw(canvas)
            bmp.asImageBitmap()
        }
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            modifier = Modifier.size(22.dp).clip(RoundedCornerShape(5.dp))
        )
    } else if (isSystem) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(BatteryColors.SurfaceElevated),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Settings,
                contentDescription = "System",
                tint = BatteryColors.TextSecondary,
                modifier = Modifier.size(14.dp)
            )
        }
    } else {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(BatteryColors.SurfaceElevated)
        )
    }
}

@Composable
private fun ExpandableSystemBreakdownCard(
    groups: List<SystemGroupBreakdown>,
    onAppClick: (AppUsageRow) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var expandedGroupId by remember { mutableStateOf<String?>(null) }
    val totalDrain = groups.sumOf { it.estimatedDrainMah.toDouble() }.toFloat()
    val totalTime = groups.sumOf { it.screenTimeMs }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = BatteryColors.Surface)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "System breakdown",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = BatteryColors.TextPrimary
                    )
                    Text(
                        text = "Foreground only · ${formatAppDuration(totalTime)} · ${String.format(Locale.US, "%.0f mAh", totalDrain)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = BatteryColors.TextMuted
                    )
                }
                Text(
                    text = if (expanded) "Hide ▲" else "Expand ▼",
                    style = MaterialTheme.typography.labelMedium,
                    color = BatteryColors.Accent
                )
            }

            if (expanded) {
                HorizontalDivider(color = BatteryColors.Border)
                groups.forEach { grp ->
                    val isGrpOpen = expandedGroupId == grp.group.id
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(BatteryColors.SurfaceElevated)
                                .clickable { expandedGroupId = if (isGrpOpen) null else grp.group.id }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${grp.group.label} (${grp.apps.size})",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = BatteryColors.TextPrimary
                                )
                                Text(
                                    text = formatAppDuration(grp.screenTimeMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BatteryColors.TextMuted
                                )
                            }
                            Text(
                                text = String.format(Locale.US, "%.0f mAh %s", grp.estimatedDrainMah, if (isGrpOpen) "▲" else "▼"),
                                style = MaterialTheme.typography.labelSmall,
                                color = BatteryColors.TextSecondary
                            )
                        }
                        if (isGrpOpen) {
                            grp.apps.forEach { app ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onAppClick(app) }
                                        .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        AppIconSmall(app.icon, isSystem = true)
                                        Text(
                                            text = app.label,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = BatteryColors.TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = "${formatAppDuration(app.screenTimeMs)} · ${String.format(Locale.US, "%.0f mAh", app.estimatedDrainMah)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = BatteryColors.TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PossibleBackgroundActivityCard(clues: List<BackgroundNetworkClue>) {
    var expanded by remember { mutableStateOf(false) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = BatteryColors.Surface)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Possible background activity",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = BatteryColors.TextPrimary
                    )
                    Text(
                        text = "Clue only — data usage is not proof of battery drain.",
                        style = MaterialTheme.typography.labelSmall,
                        color = BatteryColors.TextMuted
                    )
                }
                Text(
                    text = if (expanded) "Hide ▲" else "Show ▼",
                    style = MaterialTheme.typography.labelMedium,
                    color = BatteryColors.Accent
                )
            }
            if (expanded) {
                HorizontalDivider(color = BatteryColors.Border)
                clues.forEach { clue ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = clue.label,
                            style = MaterialTheme.typography.bodySmall,
                            color = BatteryColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        )
                        Text(
                            text = BackgroundNetworkScanner.formatBytes(clue.totalBytes),
                            style = MaterialTheme.typography.labelSmall,
                            color = BatteryColors.TextSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UncategorisedBatchDialog(
    apps: List<AppUsageRow>,
    categories: List<AppCategoryEntity>,
    onAssign: (List<String>, String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedPkgs by remember { mutableStateOf(apps.map { it.packageName }.toSet()) }
    var targetCategoryId by remember {
        mutableStateOf(categories.firstOrNull { it.id != BuiltInCategories.UNCATEGORISED }?.id ?: BuiltInCategories.OTHER)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BatteryColors.SurfaceElevated,
        title = { Text("Uncategorised apps (${apps.size})", color = BatteryColors.TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Select apps and move them all to one category:",
                    style = MaterialTheme.typography.labelSmall,
                    color = BatteryColors.TextSecondary
                )
                Column(
                    modifier = Modifier.height(170.dp).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    LazyColumn {
                        items(apps.size) { idx ->
                            val app = apps[idx]
                            val checked = app.packageName in selectedPkgs
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedPkgs = if (checked) selectedPkgs - app.packageName else selectedPkgs + app.packageName
                                    }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = {
                                        selectedPkgs = if (it) selectedPkgs + app.packageName else selectedPkgs - app.packageName
                                    }
                                )
                                Text(
                                    text = app.label,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BatteryColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(color = BatteryColors.Border)
                Text("Move selected to:", style = MaterialTheme.typography.labelSmall, color = BatteryColors.TextMuted)
                LazyColumn(modifier = Modifier.height(120.dp)) {
                    val assignable = categories.filter { it.id != BuiltInCategories.UNCATEGORISED }
                    items(assignable.size) { idx ->
                        val cat = assignable[idx]
                        val sel = cat.id == targetCategoryId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { targetCategoryId = cat.id }
                                .padding(vertical = 6.dp, horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = cat.name,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                                color = if (sel) BatteryColors.Accent else BatteryColors.TextPrimary
                            )
                            if (sel) Text("✓", color = BatteryColors.Accent, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = selectedPkgs.isNotEmpty(),
                onClick = { onAssign(selectedPkgs.toList(), targetCategoryId) }
            ) {
                Text("Move (${selectedPkgs.size})", color = BatteryColors.Accent)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = BatteryColors.TextSecondary) }
        }
    )
}

@Composable
private fun AppDetailDialog(
    app: AppUsageRow,
    categoryName: String,
    onChangeCategory: () -> Unit,
    onForceStop: () -> Unit,
    onDismiss: () -> Unit
) {
    val timeFmt = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BatteryColors.SurfaceElevated,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AppIconSmall(app.icon, isSystem = app.isSystemApp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = app.label,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = BatteryColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (app.categoryReason.isNotEmpty()) "$categoryName · ${app.categoryReason}" else categoryName,
                        style = MaterialTheme.typography.labelSmall,
                        color = BatteryColors.Accent
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Screen-on time", style = MaterialTheme.typography.labelSmall, color = BatteryColors.TextMuted)
                        Text(formatAppDuration(app.screenTimeMs), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = BatteryColors.TextPrimary)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Drain share", style = MaterialTheme.typography.labelSmall, color = BatteryColors.TextMuted)
                        Text(String.format(Locale.US, "%.1f%%", app.sharePercent), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = BatteryColors.TextPrimary)
                    }
                }
                Row(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Estimated mAh", style = MaterialTheme.typography.labelSmall, color = BatteryColors.TextMuted)
                        Text(String.format(Locale.US, "%.0f mAh", app.estimatedDrainMah), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = BatteryColors.TextPrimary)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Drain rate", style = MaterialTheme.typography.labelSmall, color = BatteryColors.TextMuted)
                        Text(String.format(Locale.US, "%.0f mAh/h", app.drainPerHourMah), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = BatteryColors.TextPrimary)
                    }
                }

                HorizontalDivider(color = BatteryColors.Border)

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Used during this window", style = MaterialTheme.typography.labelSmall, color = BatteryColors.TextMuted)
                    if (app.usageSpans.isEmpty()) {
                        Text("Not available", style = MaterialTheme.typography.bodySmall, color = BatteryColors.TextSecondary)
                    } else {
                        val spansToShow = app.usageSpans.takeLast(6).reversed()
                        spansToShow.forEach { (start, end) ->
                            val dur = formatAppDuration((end - start).coerceAtLeast(0L))
                            Text(
                                text = "${timeFmt.format(Date(start))} – ${timeFmt.format(Date(end))}  ($dur)",
                                style = MaterialTheme.typography.bodySmall,
                                color = BatteryColors.TextPrimary
                            )
                        }
                        if (app.usageSpans.size > 6) {
                            Text(
                                text = "+${app.usageSpans.size - 6} earlier session(s)",
                                style = MaterialTheme.typography.labelSmall,
                                color = BatteryColors.TextMuted
                            )
                        }
                    }
                }

                HorizontalDivider(color = BatteryColors.Border)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onChangeCategory,
                        modifier = Modifier.weight(1f),
                        border = BorderStroke(1.dp, BatteryColors.Accent)
                    ) {
                        Text("Category", color = BatteryColors.Accent)
                    }
                    Button(
                        onClick = onForceStop,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = BatteryColors.Error)
                    ) {
                        Text("Force stop", color = Color.White)
                    }
                }
                Text(
                    text = "Force stop opens Android App Info so you can stop it safely.",
                    style = MaterialTheme.typography.labelSmall,
                    color = BatteryColors.TextMuted
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = BatteryColors.TextPrimary) }
        }
    )
}

@Composable
private fun ReassignCategoryDialog(
    app: AppUsageRow,
    categories: List<AppCategoryEntity>,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BatteryColors.SurfaceElevated,
        title = { Text("Category for ${app.label}", color = BatteryColors.TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                categories.forEach { cat ->
                    val isCurrent = cat.id == app.categoryId
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isCurrent) BatteryColors.Accent.copy(alpha = 0.2f) else Color.Transparent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelect(cat.id) }
                    ) {
                        Text(
                            text = if (isCurrent) "${cat.name} ✓" else cat.name,
                            color = if (isCurrent) BatteryColors.Accent else BatteryColors.TextPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = BatteryColors.TextPrimary) }
        }
    )
}

@Composable
private fun ManageCategoriesDialog(
    categories: List<AppCategoryEntity>,
    onAdd: (String) -> Unit,
    onRename: (String, String) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var newName by remember { mutableStateOf("") }
    var editingCat by remember { mutableStateOf<AppCategoryEntity?>(null) }
    var renameText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BatteryColors.SurfaceElevated,
        title = { Text("Manage Categories", color = BatteryColors.TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        placeholder = { Text("New category") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            if (newName.isNotBlank()) {
                                onAdd(newName)
                                newName = ""
                            }
                        }
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add category", tint = BatteryColors.Charging)
                    }
                }

                HorizontalDivider(color = BatteryColors.Border)

                categories.forEach { cat ->
                    if (editingCat?.id == cat.id) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = renameText,
                                onValueChange = { renameText = it },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = {
                                onRename(cat.id, renameText)
                                editingCat = null
                            }) {
                                Text("Save", color = BatteryColors.Accent)
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = cat.name,
                                color = if (cat.isBuiltIn) BatteryColors.TextSecondary else BatteryColors.TextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            if (!cat.isBuiltIn) {
                                Row {
                                    IconButton(onClick = {
                                        editingCat = cat
                                        renameText = cat.name
                                    }) {
                                        Icon(Icons.Default.Edit, contentDescription = "Rename", tint = BatteryColors.Accent, modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = { onDelete(cat.id) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = BatteryColors.Error, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done", color = BatteryColors.TextPrimary) }
        }
    )
}

fun formatAppDuration(durationMs: Long): String {
    val totalMin = (durationMs / 60_000L).coerceAtLeast(0L)
    val hours = totalMin / 60L
    val mins = totalMin % 60L
    return when {
        hours > 0L -> "${hours}h ${mins}m"
        totalMin > 0L -> "${mins}m"
        else -> "${(durationMs / 1000L).coerceAtLeast(0L)}s"
    }
}
