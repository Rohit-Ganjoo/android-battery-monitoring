package com.local.batterymonitor.ui.theme

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext

enum class AppThemeId(val label: String, val subtitle: String, val isLight: Boolean = false) {
    AMOLED_BLACK("AMOLED Black", "Pure black for OLED displays"),
    ONE_UI("One UI Style", "Soft dark slate with One UI blue"),
    NOTHING("Nothing Style", "Minimal monochrome with red accent"),
    MATERIAL_YOU("Material You", "Dynamic colors from your wallpaper"),
    LIGHT("Light Theme", "Crisp daylight interface", isLight = true)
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
    val markerLine: Color = Color(0xD9FFFFFF),
    val batteryPercentAccent: Color = Color(0xFF4F9CF9),
    val currentAccent: Color = Color(0xFF60A5FA),
    val voltageAccent: Color = Color(0xFFA78BFA),
    val powerAccent: Color = Color(0xFF34D399),
    val temperatureAccent: Color = Color(0xFFF58231),
    val tempWarning: Color = Color(0x38EF4444),
    val screenOnShade: Color = Color(0x18FFFFFF)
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
        fun defaultFor(themeId: AppThemeId): GraphPalette = when (themeId) {
            AppThemeId.AMOLED_BLACK -> GraphPalette(
                wiredCharging = Color(0xFF38BDF8),
                wirelessCharging = Color(0xFF22C55E),
                discharging = Color(0xFFFB923C),
                markerLine = Color(0xE6FFFFFF),
                screenOnShade = Color(0x1CFFFFFF)
            )
            AppThemeId.ONE_UI -> GraphPalette(
                wiredCharging = Color(0xFF3B82F6),
                wirelessCharging = Color(0xFF10B981),
                discharging = Color(0xFFF58231),
                markerLine = Color(0xD9FFFFFF),
                screenOnShade = Color(0x18FFFFFF)
            )
            AppThemeId.NOTHING -> GraphPalette(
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
            AppThemeId.MATERIAL_YOU -> GraphPalette(
                wiredCharging = Color(0xFF60A5FA),
                wirelessCharging = Color(0xFF34D399),
                discharging = Color(0xFFF59E0B),
                markerLine = Color(0xD9FFFFFF),
                screenOnShade = Color(0x18FFFFFF)
            )
            AppThemeId.LIGHT -> GraphPalette(
                wiredCharging = Color(0xFF2563EB),
                wirelessCharging = Color(0xFF059669),
                discharging = Color(0xFFEA580C),
                markerLine = Color(0xCC111827),
                batteryPercentAccent = Color(0xFF2563EB),
                currentAccent = Color(0xFF1D4ED8),
                voltageAccent = Color(0xFF7C3AED),
                powerAccent = Color(0xFF059669),
                temperatureAccent = Color(0xFFEA580C),
                tempWarning = Color(0x28DC2626),
                screenOnShade = Color(0x120F172A)
            )
        }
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
 * Reactive palette read across all screens so switching themes updates the entire app instantly.
 */
object BatteryColors {
    var Background by mutableStateOf(Color(0xFF0E1014))
        internal set
    var Surface by mutableStateOf(Color(0xFF171A21))
        internal set
    var SurfaceElevated by mutableStateOf(Color(0xFF1E222B))
        internal set
    var Border by mutableStateOf(Color(0xFF282D38))
        internal set
    var TextPrimary by mutableStateOf(Color(0xFFF3F4F6))
        internal set
    var TextSecondary by mutableStateOf(Color(0xFF9CA3AF))
        internal set
    var TextMuted by mutableStateOf(Color(0xFF6B7280))
        internal set
    var Charging by mutableStateOf(Color(0xFF34D399))
        internal set
    var Discharging by mutableStateOf(Color(0xFFF97316))
        internal set
    var Accent by mutableStateOf(Color(0xFF60A5FA))
        internal set
    var Purple by mutableStateOf(Color(0xFFA78BFA))
        internal set
    var Warning by mutableStateOf(Color(0xFFFBBF24))
        internal set
    var Error by mutableStateOf(Color(0xFFEF4444))
        internal set
    var PlotBg by mutableStateOf(Color(0xFF141821))
        internal set
    var GridLine by mutableStateOf(Color(0xFF232833))
        internal set
    var IsLight by mutableStateOf(false)
        internal set
}

private fun applyThemeTokens(themeId: AppThemeId, dynamicPrimary: Color? = null, dynamicBg: Color? = null, dynamicSurface: Color? = null) {
    when (themeId) {
        AppThemeId.AMOLED_BLACK -> {
            BatteryColors.Background = Color(0xFF000000)
            BatteryColors.Surface = Color(0xFF0C0D10)
            BatteryColors.SurfaceElevated = Color(0xFF16181D)
            BatteryColors.Border = Color(0xFF24262E)
            BatteryColors.TextPrimary = Color(0xFFF9FAFB)
            BatteryColors.TextSecondary = Color(0xFF9CA3AF)
            BatteryColors.TextMuted = Color(0xFF6B7280)
            BatteryColors.Charging = Color(0xFF22C55E)
            BatteryColors.Discharging = Color(0xFFFB923C)
            BatteryColors.Accent = Color(0xFF38BDF8)
            BatteryColors.Purple = Color(0xFFA78BFA)
            BatteryColors.PlotBg = Color(0xFF050608)
            BatteryColors.GridLine = Color(0xFF1D2028)
            BatteryColors.IsLight = false
        }
        AppThemeId.ONE_UI -> {
            BatteryColors.Background = Color(0xFF0E1014)
            BatteryColors.Surface = Color(0xFF171A21)
            BatteryColors.SurfaceElevated = Color(0xFF1E222B)
            BatteryColors.Border = Color(0xFF282D38)
            BatteryColors.TextPrimary = Color(0xFFF3F4F6)
            BatteryColors.TextSecondary = Color(0xFF9CA3AF)
            BatteryColors.TextMuted = Color(0xFF6B7280)
            BatteryColors.Charging = Color(0xFF34D399)
            BatteryColors.Discharging = Color(0xFFF97316)
            BatteryColors.Accent = Color(0xFF60A5FA)
            BatteryColors.Purple = Color(0xFFA78BFA)
            BatteryColors.PlotBg = Color(0xFF141821)
            BatteryColors.GridLine = Color(0xFF232833)
            BatteryColors.IsLight = false
        }
        AppThemeId.NOTHING -> {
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
        AppThemeId.MATERIAL_YOU -> {
            val p = dynamicPrimary ?: Color(0xFF60A5FA)
            BatteryColors.Background = dynamicBg ?: Color(0xFF101218)
            BatteryColors.Surface = dynamicSurface ?: Color(0xFF191C24)
            BatteryColors.SurfaceElevated = Color(0xFF232732)
            BatteryColors.Border = p.copy(alpha = 0.25f)
            BatteryColors.TextPrimary = Color(0xFFF3F4F6)
            BatteryColors.TextSecondary = Color(0xFF9CA3AF)
            BatteryColors.TextMuted = Color(0xFF757D8C)
            BatteryColors.Charging = Color(0xFF34D399)
            BatteryColors.Discharging = Color(0xFFF59E0B)
            BatteryColors.Accent = p
            BatteryColors.Purple = Color(0xFFC084FC)
            BatteryColors.PlotBg = Color(0xFF13161E)
            BatteryColors.GridLine = Color(0xFF252A36)
            BatteryColors.IsLight = false
        }
        AppThemeId.LIGHT -> {
            BatteryColors.Background = Color(0xFFF3F5F9)
            BatteryColors.Surface = Color(0xFFFFFFFF)
            BatteryColors.SurfaceElevated = Color(0xFFEBEFF5)
            BatteryColors.Border = Color(0xFFD5DCE6)
            BatteryColors.TextPrimary = Color(0xFF0F172A)
            BatteryColors.TextSecondary = Color(0xFF475569)
            BatteryColors.TextMuted = Color(0xFF64748B)
            BatteryColors.Charging = Color(0xFF059669)
            BatteryColors.Discharging = Color(0xFFEA580C)
            BatteryColors.Accent = Color(0xFF2563EB)
            BatteryColors.Purple = Color(0xFF7C3AED)
            BatteryColors.PlotBg = Color(0xFFF8FAFC)
            BatteryColors.GridLine = Color(0xFFE2E8F0)
            BatteryColors.IsLight = true
        }
    }
}

@Composable
fun BatteryMonitorTheme(
    themeId: AppThemeId = AppThemeId.ONE_UI,
    graphPalette: GraphPalette = GraphPalette.defaultFor(themeId),
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val dynamicScheme = if (themeId == AppThemeId.MATERIAL_YOU && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        dynamicDarkColorScheme(context)
    } else {
        null
    }

    applyThemeTokens(
        themeId = themeId,
        dynamicPrimary = dynamicScheme?.primary,
        dynamicBg = dynamicScheme?.background,
        dynamicSurface = dynamicScheme?.surfaceContainerLow
    )

    val colorScheme = if (dynamicScheme != null) {
        dynamicScheme
    } else if (themeId.isLight) {
        lightColorScheme(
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
    } else {
        darkColorScheme(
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
    }

    val isNothing = themeId == AppThemeId.NOTHING
    CompositionLocalProvider(
        LocalGraphPalette provides graphPalette,
        LocalIsNothingTheme provides isNothing
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = if (isNothing) NothingTypography else Typography(),
            shapes = if (isNothing) NothingShapes else Shapes(),
            content = content
        )
    }
}

fun Color.toHexLabel(): String = String.format("#%06X", 0xFFFFFF and this.toArgb())
