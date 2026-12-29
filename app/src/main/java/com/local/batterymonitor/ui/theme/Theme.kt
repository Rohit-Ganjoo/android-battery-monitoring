package com.local.batterymonitor.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

enum class AppThemeId(val label: String, val subtitle: String, val isLight: Boolean = false) {
    NOTHING("Nothing Style", "Minimal monochrome with red accent")
}

enum class GraphColorKey(val label: String) {
    WIRED_CHARGING("Wired charging"),
    WIRELESS_CHARGING("Wireless charging"),
    DISCHARGING("Discharging"),
    MARKER_LINE("Marker line"),
    BATTERY_PERCENT("Battery % accent"),
    CURRENT("Current accent"),
    VOLTAGE("Voltage accent"),
    POWER("Power accent"),
    TEMPERATURE("Temperature accent"),
    TEMP_WARNING("Temp warning (>40°C)"),
    SCREEN_ON_SHADE("Screen-on shading")
}

data class GraphPalette(
    val wiredCharging: Color = Color(0xFF4F9CF9),
    val wirelessCharging: Color = Color(0xFF34D399),
    val discharging: Color = Color(0xFFF58231),
    val markerLine: Color = NothingPalette.TextPrimary.copy(alpha = 0.85f),
    val batteryPercentAccent: Color = NothingPalette.TextPrimary,
    val currentAccent: Color = Color(0xFF4F9CF9),
    val voltageAccent: Color = Color(0xFFA78BFA),
    val powerAccent: Color = Color(0xFF34D399),
    val temperatureAccent: Color = Color(0xFFF58231),
    val tempWarning: Color = Color(0x38EF4444),
    val screenOnShade: Color = Color(0x16FFFFFF)
) {
    fun colorFor(key: GraphColorKey): Color = when (key) {
        GraphColorKey.WIRED_CHARGING -> wiredCharging
        GraphColorKey.WIRELESS_CHARGING -> wirelessCharging
        GraphColorKey.DISCHARGING -> discharging
        GraphColorKey.MARKER_LINE -> markerLine
        GraphColorKey.BATTERY_PERCENT -> batteryPercentAccent
        GraphColorKey.CURRENT -> currentAccent
        GraphColorKey.VOLTAGE -> voltageAccent
        GraphColorKey.POWER -> powerAccent
        GraphColorKey.TEMPERATURE -> temperatureAccent
        GraphColorKey.TEMP_WARNING -> tempWarning
        GraphColorKey.SCREEN_ON_SHADE -> screenOnShade
    }

    fun withColor(key: GraphColorKey, color: Color): GraphPalette = when (key) {
        GraphColorKey.WIRED_CHARGING -> copy(wiredCharging = color)
        GraphColorKey.WIRELESS_CHARGING -> copy(wirelessCharging = color)
        GraphColorKey.DISCHARGING -> copy(discharging = color)
        GraphColorKey.MARKER_LINE -> copy(markerLine = color)
        GraphColorKey.BATTERY_PERCENT -> copy(batteryPercentAccent = color)
        GraphColorKey.CURRENT -> copy(currentAccent = color)
        GraphColorKey.VOLTAGE -> copy(voltageAccent = color)
        GraphColorKey.POWER -> copy(powerAccent = color)
        GraphColorKey.TEMPERATURE -> copy(temperatureAccent = color)
        GraphColorKey.TEMP_WARNING -> copy(tempWarning = color)
        GraphColorKey.SCREEN_ON_SHADE -> copy(screenOnShade = color)
    }

    companion object {
        fun defaultFor(themeId: AppThemeId = AppThemeId.NOTHING): GraphPalette = GraphPalette(
            // Preserve orange/blue/green data colors — NEVER use red accent for data
            wiredCharging = Color(0xFF4F9CF9),
            wirelessCharging = Color(0xFF34D399),
            discharging = Color(0xFFF58231),
            markerLine = NothingPalette.TextPrimary.copy(alpha = 0.85f),
            batteryPercentAccent = NothingPalette.TextPrimary,
            currentAccent = Color(0xFF4F9CF9),
            voltageAccent = Color(0xFFA78BFA),
            powerAccent = Color(0xFF34D399),
            temperatureAccent = Color(0xFFF58231),
            tempWarning = Color(0x38EF4444),
            screenOnShade = Color(0x16FFFFFF)
        )
    }
}

val CURATED_COLOR_SWATCHES: List<Color> = listOf(
    Color(0xFF3B82F6), // Blue
    Color(0xFF38BDF8), // Sky
    Color(0xFF06B6D4), // Cyan
    Color(0xFF14B8A6), // Teal
    Color(0xFF10B981), // Emerald
    Color(0xFF22C55E), // Green
    Color(0xFF84CC16), // Lime
    Color(0xFFEAB308), // Yellow
    Color(0xFFF59E0B), // Amber
    Color(0xFFF97316), // Orange
    Color(0xFFEF4444), // Red
    Color(0xFFE11D48), // Rose / Nothing Red
    Color(0xFFEC4899), // Pink
    Color(0xFFA855F7), // Purple
    Color(0xFF8B5CF6), // Violet
    Color(0xFF6366F1), // Indigo
    Color(0xFFFFFFFF), // White
    Color(0xFF94A3B8), // Slate
    Color(0xFF475569), // Dark Slate
    Color(0xFF111827)  // Charcoal
)

val LocalGraphPalette = staticCompositionLocalOf { GraphPalette() }

/**
 * Nothing OS theme palette read across all screens.
 */
object BatteryColors {
    var Background by mutableStateOf(NothingPalette.Background)
        internal set
    var Surface by mutableStateOf(NothingPalette.Surface)
        internal set
    var SurfaceElevated by mutableStateOf(NothingPalette.SurfaceElevated)
        internal set
    var Border by mutableStateOf(NothingPalette.Border)
        internal set
    var TextPrimary by mutableStateOf(NothingPalette.TextPrimary)
        internal set
    var TextSecondary by mutableStateOf(NothingPalette.TextSecondary)
        internal set
    var TextMuted by mutableStateOf(NothingPalette.TextMuted)
        internal set
    var Charging by mutableStateOf(Color(0xFF34D399))
        internal set
    var Discharging by mutableStateOf(Color(0xFFF58231))
        internal set
    var Accent by mutableStateOf(NothingPalette.AccentRed)
        internal set
    var Purple by mutableStateOf(Color(0xFFA78BFA))
        internal set
    var Warning by mutableStateOf(Color(0xFFFBBF24))
        internal set
    var Error by mutableStateOf(Color(0xFFEF4444))
        internal set
    var PlotBg by mutableStateOf(NothingPalette.BackgroundSecondary)
        internal set
    var GridLine by mutableStateOf(NothingPalette.Border)
        internal set
    var IsLight by mutableStateOf(false)
        internal set
}

private fun applyNothingTokens() {
    BatteryColors.Background = NothingPalette.Background
    BatteryColors.Surface = NothingPalette.Surface
    BatteryColors.SurfaceElevated = NothingPalette.SurfaceElevated
    BatteryColors.Border = NothingPalette.Border
    BatteryColors.TextPrimary = NothingPalette.TextPrimary
    BatteryColors.TextSecondary = NothingPalette.TextSecondary
    BatteryColors.TextMuted = NothingPalette.TextMuted
    // Keep semantic data colors distinct from the #D71921 accent
    BatteryColors.Charging = Color(0xFF34D399)
    BatteryColors.Discharging = Color(0xFFF58231)
    BatteryColors.Accent = NothingPalette.AccentRed
    BatteryColors.Purple = Color(0xFFA78BFA)
    BatteryColors.PlotBg = NothingPalette.BackgroundSecondary
    BatteryColors.GridLine = NothingPalette.Border
    BatteryColors.IsLight = false
}

@Composable
fun BatteryMonitorTheme(
    themeId: AppThemeId = AppThemeId.NOTHING,
    graphPalette: GraphPalette = GraphPalette.defaultFor(themeId),
    content: @Composable () -> Unit
) {
    applyNothingTokens()

    val colorScheme = darkColorScheme(
        primary = BatteryColors.Accent,
        secondary = BatteryColors.Charging,
        background = BatteryColors.Background,
        onBackground = BatteryColors.TextPrimary,
        surface = BatteryColors.Surface,
        onSurface = BatteryColors.TextPrimary,
        surfaceVariant = BatteryColors.SurfaceElevated,
        onSurfaceVariant = BatteryColors.TextSecondary,
        outline = BatteryColors.Border,
        error = BatteryColors.Error
    )

    CompositionLocalProvider(
        LocalGraphPalette provides graphPalette,
        LocalIsNothingTheme provides true
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = NothingTypography,
            shapes = NothingShapes,
            content = content
        )
    }
}

fun Color.toHexLabel(): String = String.format("#%06X", 0xFFFFFF and this.toArgb())
