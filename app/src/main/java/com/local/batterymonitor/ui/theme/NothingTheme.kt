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
val LocalIsNothingTheme = staticCompositionLocalOf { true }

object NothingPalette {
    val Background = Color(0xFF000000)
    val BackgroundSecondary = Color(0xFF000000)
    val Surface = Color(0xFF000000)
    val SurfaceElevated = Color(0xFF0A0A0A)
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
 * Custom rounded-square tinted nav icons matching the 4 stages:
 * 0: Overview (green horizontal battery with 3 bars)
 * 1: Graph (blue framed line chart)
 * 2: Apps (amber pie chart with wedge)
 * 3: Insights (purple brain-circuit icon)
 */
@Composable
fun NothingNavIcon(
    tabIndex: Int,
    color: Color,
    modifier: Modifier = Modifier,
    selected: Boolean = true
) {
    val iconColor = when (tabIndex) {
        0 -> Color(0xFF3DD68C) // Green
        1 -> Color(0xFF60B0FF) // Blue
        2 -> Color(0xFFFFB547) // Amber
        else -> Color(0xFFC084FC) // Purple
    }
    val badgeBg = if (selected) iconColor.copy(alpha = 0.18f) else iconColor.copy(alpha = 0.08f)
    val strokeColor = if (selected) iconColor else iconColor.copy(alpha = 0.65f)

    Canvas(modifier = modifier.size(34.dp)) {
        val w = size.width
        val h = size.height

        // Soft rounded-square tinted container
        drawRoundRect(
            color = badgeBg,
            topLeft = Offset.Zero,
            size = Size(w, h),
            cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
        )

        val sw = 1.9.dp.toPx()
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)

        when (tabIndex) {
            0 -> {
                // Horizontal battery with 3 vertical bars + right terminal nub
                drawRoundRect(
                    color = strokeColor,
                    topLeft = Offset(w * 0.18f, h * 0.30f),
                    size = Size(w * 0.56f, h * 0.40f),
                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                    style = stroke
                )
                // Right nub
                drawLine(
                    color = strokeColor,
                    start = Offset(w * 0.81f, h * 0.42f),
                    end = Offset(w * 0.81f, h * 0.58f),
                    strokeWidth = sw * 1.1f,
                    cap = StrokeCap.Round
                )
                // 3 charge bars
                val barX = listOf(0.30f, 0.46f, 0.62f)
                barX.forEach { x ->
                    drawLine(
                        color = strokeColor,
                        start = Offset(w * x, h * 0.41f),
                        end = Offset(w * x, h * 0.59f),
                        strokeWidth = sw,
                        cap = StrokeCap.Round
                    )
                }
            }
            1 -> {
                // Rounded square frame with zig-zag chart line
                drawRoundRect(
                    color = strokeColor,
                    topLeft = Offset(w * 0.22f, h * 0.22f),
                    size = Size(w * 0.56f, h * 0.56f),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                    style = stroke
                )
                val chartPath = Path().apply {
                    moveTo(w * 0.27f, h * 0.58f)
                    lineTo(w * 0.40f, h * 0.44f)
                    lineTo(w * 0.51f, h * 0.55f)
                    lineTo(w * 0.63f, h * 0.39f)
                    lineTo(w * 0.74f, h * 0.49f)
                }
                drawPath(path = chartPath, color = strokeColor, style = stroke)
            }
            2 -> {
                // Pie chart circle with outlined top-right wedge
                val r = w * 0.27f
                val center = Offset(w * 0.50f, h * 0.52f)
                drawArc(
                    color = strokeColor,
                    startAngle = 0f,
                    sweepAngle = 270f,
                    useCenter = false,
                    topLeft = Offset(center.x - r, center.y - r),
                    size = Size(r * 2f, r * 2f),
                    style = stroke
                )
                // Wedge shifted slightly up-right
                val wr = w * 0.27f
                val wCenter = Offset(w * 0.52f, h * 0.49f)
                drawArc(
                    color = strokeColor,
                    startAngle = -90f,
                    sweepAngle = 90f,
                    useCenter = true,
                    topLeft = Offset(wCenter.x - wr, wCenter.y - wr),
                    size = Size(wr * 2f, wr * 2f),
                    style = stroke
                )
            }
            else -> {
                // Half-brain (left) + 3 circuit traces with circular nodes (right)
                val spineX = w * 0.48f
                drawLine(
                    color = strokeColor,
                    start = Offset(spineX, h * 0.24f),
                    end = Offset(spineX, h * 0.76f),
                    strokeWidth = sw,
                    cap = StrokeCap.Round
                )
                // Brain lobe curves on the left
                val brainPath = Path().apply {
                    moveTo(spineX, h * 0.24f)
                    cubicTo(w * 0.32f, h * 0.22f, w * 0.27f, h * 0.34f, w * 0.31f, h * 0.41f)
                    cubicTo(w * 0.22f, h * 0.44f, w * 0.22f, h * 0.57f, w * 0.31f, h * 0.60f)
                    cubicTo(w * 0.27f, h * 0.68f, w * 0.34f, h * 0.78f, spineX, h * 0.76f)
                }
                drawPath(path = brainPath, color = strokeColor, style = stroke)

                // Top circuit trace + node
                val topTrace = Path().apply {
                    moveTo(spineX, h * 0.37f)
                    lineTo(w * 0.63f, h * 0.37f)
                    lineTo(w * 0.68f, h * 0.30f)
                }
                drawPath(path = topTrace, color = strokeColor, style = stroke)
                drawCircle(color = strokeColor, radius = 1.8.dp.toPx(), center = Offset(w * 0.71f, h * 0.27f))

                // Middle circuit trace + node
                drawLine(
                    color = strokeColor,
                    start = Offset(spineX, h * 0.50f),
                    end = Offset(w * 0.72f, h * 0.50f),
                    strokeWidth = sw,
                    cap = StrokeCap.Round
                )
                drawCircle(color = strokeColor, radius = 1.8.dp.toPx(), center = Offset(w * 0.75f, h * 0.50f))

                // Bottom circuit trace + node
                val botTrace = Path().apply {
                    moveTo(spineX, h * 0.63f)
                    lineTo(w * 0.63f, h * 0.63f)
                    lineTo(w * 0.68f, h * 0.70f)
                }
                drawPath(path = botTrace, color = strokeColor, style = stroke)
                drawCircle(color = strokeColor, radius = 1.8.dp.toPx(), center = Offset(w * 0.71f, h * 0.73f))
            }
        }
    }
}
