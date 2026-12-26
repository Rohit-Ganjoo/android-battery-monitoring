package com.local.batterymonitor.ui.theme

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.local.batterymonitor.R

/**
 * True ONLY when the existing [AppThemeId.NOTHING] theme is actively selected.
 * All Nothing OS typography, dot-matrix accents, and geometric icons are gated on this flag.
 */
val LocalIsNothingTheme = staticCompositionLocalOf { false }

object NothingPalette {
    val Background = Color(0xFF000000)
    val BackgroundSecondary = Color(0xFF0C0C0C)
    val Surface = Color(0xFF141414)
    val SurfaceElevated = Color(0xFF1C1C1C)
    val Border = Color(0xFF232323)
    val BorderStrong = Color(0xFF383838)
    val TextPrimary = Color(0xFFF4F4F4)
    val TextSecondary = Color(0xFF828282)
    val TextMuted = Color(0xFF6B6B6B)
    val AccentRed = Color(0xFFD71921)
}

@OptIn(ExperimentalTextApi::class)
object NothingFonts {
    val Doto: FontFamily = FontFamily(
        Font(
            resId = R.font.doto_variable,
            weight = FontWeight.SemiBold,
            variationSettings = FontVariation.Settings(
                FontVariation.weight(600)
            )
        ),
        Font(
            resId = R.font.doto_variable,
            weight = FontWeight.Bold,
            variationSettings = FontVariation.Settings(
                FontVariation.weight(700)
            )
        )
    )

    val SpaceMono: FontFamily = FontFamily(
        Font(resId = R.font.space_mono_regular, weight = FontWeight.Normal),
        Font(resId = R.font.space_mono_bold, weight = FontWeight.Bold)
    )
}

val NothingTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = NothingFonts.Doto,
        fontWeight = FontWeight.Bold,
        fontSize = 54.sp,
        lineHeight = 58.sp,
        letterSpacing = (-0.5).sp
    ),
    displayMedium = TextStyle(
        fontFamily = NothingFonts.Doto,
        fontWeight = FontWeight.Bold,
        fontSize = 40.sp,
        lineHeight = 44.sp
    ),
    displaySmall = TextStyle(
        fontFamily = NothingFonts.Doto,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 36.sp
    ),
    headlineLarge = TextStyle(
        fontFamily = NothingFonts.Doto,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 36.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = NothingFonts.Doto,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 30.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = NothingFonts.Doto,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.4.sp
    ),
    titleLarge = TextStyle(
        fontFamily = NothingFonts.Doto,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontFamily = NothingFonts.SpaceMono,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    titleSmall = TextStyle(
        fontFamily = NothingFonts.SpaceMono,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.5.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = NothingFonts.SpaceMono,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = NothingFonts.SpaceMono,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    bodySmall = TextStyle(
        fontFamily = NothingFonts.SpaceMono,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontFamily = NothingFonts.SpaceMono,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.4.sp
    ),
    labelMedium = TextStyle(
        fontFamily = NothingFonts.SpaceMono,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.4.sp
    ),
    labelSmall = TextStyle(
        fontFamily = NothingFonts.SpaceMono,
        fontWeight = FontWeight.Normal,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.3.sp
    )
)

val NothingShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(22.dp)
)

/**
 * Subtle uniform dot-matrix background drawn only while [AppThemeId.NOTHING] is active.
 * Static (zero animation loop) so it adds negligible battery overhead.
 */
@Composable
fun NothingDotMatrixBackground(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val spacing = 22.dp.toPx()
        val radius = 1.dp.toPx()
        val dotColor = Color(0x14FFFFFF)
        var y = spacing / 2f
        while (y < size.height) {
            var x = spacing / 2f
            while (x < size.width) {
                drawCircle(color = dotColor, radius = radius, center = Offset(x, y))
                x += spacing
            }
            y += spacing
        }
    }
}

/**
 * Subtle pulsing dot indicator exclusive to the Nothing OS theme.
 * Stops automatically when the composable leaves composition (theme switched away or backgrounded).
 */
@Composable
fun NothingStatusDot(
    isActive: Boolean,
    activeColor: Color,
    modifier: Modifier = Modifier
) {
    val alpha = if (isActive) {
        val transition = rememberInfiniteTransition(label = "nothing_dot_pulse")
        val anim by transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.35f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "nothing_dot_alpha"
        )
        anim
    } else {
        0.55f
    }
    Canvas(modifier = modifier.size(8.dp)) {
        drawCircle(color = activeColor.copy(alpha = alpha))
    }
}

/**
 * Geometric monochromatic line icons (1.8dp stroke) for Nothing OS bottom navigation.
 */
@Composable
fun NothingNavIcon(
    tabIndex: Int,
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(20.dp)) {
        val stroke = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val w = size.width
        val h = size.height
        when (tabIndex) {
            0 -> {
                // Geometric battery cell icon
                drawRoundRect(
                    color = color,
                    topLeft = Offset(w * 0.22f, h * 0.16f),
                    size = Size(w * 0.56f, h * 0.72f),
                    cornerRadius = CornerRadius(2.5.dp.toPx()),
                    style = stroke
                )
                drawLine(
                    color = color,
                    start = Offset(w * 0.38f, h * 0.10f),
                    end = Offset(w * 0.62f, h * 0.10f),
                    strokeWidth = 1.8.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = color,
                    start = Offset(w * 0.38f, h * 0.64f),
                    end = Offset(w * 0.62f, h * 0.64f),
                    strokeWidth = 1.8.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
            1 -> {
                // Crisp stepped waveform icon
                val path = Path().apply {
                    moveTo(w * 0.10f, h * 0.65f)
                    lineTo(w * 0.32f, h * 0.65f)
                    lineTo(w * 0.45f, h * 0.25f)
                    lineTo(w * 0.62f, h * 0.78f)
                    lineTo(w * 0.74f, h * 0.45f)
                    lineTo(w * 0.90f, h * 0.45f)
                }
                drawPath(path = path, color = color, style = stroke)
            }
            else -> {
                // 2x2 dotted geometric grid
                val r = 2.6.dp.toPx()
                val pts = listOf(
                    Offset(w * 0.30f, h * 0.30f),
                    Offset(w * 0.70f, h * 0.30f),
                    Offset(w * 0.30f, h * 0.70f),
                    Offset(w * 0.70f, h * 0.70f)
                )
                pts.forEach { pt ->
                    drawCircle(color = color, radius = r, center = pt, style = stroke)
                }
            }
        }
    }
}
