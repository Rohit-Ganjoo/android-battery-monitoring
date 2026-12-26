package com.local.batterymonitor.ui

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        try {
            val scale = Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
            scale == 0f
        } catch (_: Throwable) {
            false
        }
    }
}

@Composable
fun rememberIsResumed(): Boolean {
    val lifecycleOwner = LocalLifecycleOwner.current
    var isResumed by remember { mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            isResumed = when (event) {
                Lifecycle.Event.ON_RESUME -> true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> false
                else -> isResumed
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return isResumed
}

@Composable
fun rememberFillProgress(target: Float, durationMs: Int = 650): Float {
    val reduced = rememberReducedMotion()
    var started by remember { mutableStateOf(reduced) }
    LaunchedEffect(Unit) { started = true }
    val clampedTarget = if (started) target.coerceIn(0f, 1f) else 0f
    val anim by animateFloatAsState(
        targetValue = clampedTarget,
        animationSpec = tween(durationMillis = if (reduced) 0 else durationMs, easing = FastOutSlowInEasing),
        label = "fill_progress"
    )
    return anim
}

/**
 * Animated liquid wave background for the Hero Battery card.
 * Pauses automatically when the screen is backgrounded or reduced motion is enabled.
 */
@Composable
fun LiquidWaveFill(
    percent: Int,
    waveColor: Color,
    modifier: Modifier = Modifier
) {
    val reduced = rememberReducedMotion()
    val isResumed = rememberIsResumed()
    val shouldAnimate = !reduced && isResumed

    val phase = if (shouldAnimate) {
        val transition = rememberInfiniteTransition(label = "liquid_wave")
        val anim by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "wave_phase"
        )
        anim
    } else {
        0f
    }

    val targetFraction = (percent.coerceIn(0, 100) / 100f)
    val animatedLevel by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(durationMillis = if (reduced) 0 else 700, easing = FastOutSlowInEasing),
        label = "liquid_level"
    )

    val backPath = remember { Path() }
    val frontPath = remember { Path() }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val baseY = h * (1f - animatedLevel * 0.85f)
        val amp = 10.dp.toPx()

        backPath.reset()
        backPath.moveTo(0f, h)
        var x = 0f
        val step = 16f
        while (x <= w + step) {
            val y = baseY + sin((x / w) * 2.2 * PI + phase + 1.4).toFloat() * (amp * 0.7f)
            backPath.lineTo(x, y)
            x += step
        }
        backPath.lineTo(w, h)
        backPath.close()
        drawPath(path = backPath, color = waveColor.copy(alpha = 0.22f))

        frontPath.reset()
        frontPath.moveTo(0f, h)
        x = 0f
        while (x <= w + step) {
            val y = baseY + sin((x / w) * 2.0 * PI + phase).toFloat() * amp
            frontPath.lineTo(x, y)
            x += step
        }
        frontPath.lineTo(w, h)
        frontPath.close()
        drawPath(path = frontPath, color = waveColor.copy(alpha = 0.34f))
    }
}

@Composable
fun SparklineChart(
    values: List<Float>,
    lineColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        if (values.size < 2) {
            drawLine(
                color = lineColor.copy(alpha = 0.35f),
                start = Offset(0f, size.height * 0.6f),
                end = Offset(size.width, size.height * 0.6f),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
            return@Canvas
        }
        val lo = values.minOrNull() ?: 0f
        val hi = values.maxOrNull() ?: 1f
        val range = (hi - lo).coerceAtLeast(0.001f)
        val padY = 4.dp.toPx()
        val usableH = (size.height - padY * 2f).coerceAtLeast(1f)
        val stepX = size.width / (values.size - 1).toFloat()

        val linePath = Path()
        val fillPath = Path()
        values.forEachIndexed { i, v ->
            val x = i * stepX
            val y = padY + (1f - ((v - lo) / range)) * usableH
            if (i == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, size.height)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(size.width, size.height)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(lineColor.copy(alpha = 0.28f), Color.Transparent),
                startY = 0f,
                endY = size.height
            )
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
fun AnimatedProgressBar(
    fraction: Float,
    fillColor: Color,
    trackColor: Color = Color(0xFF262A33),
    height: Dp = 8.dp,
    modifier: Modifier = Modifier
) {
    val progress = rememberFillProgress(fraction)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(50))
            .background(trackColor)
    ) {
        if (progress > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress.coerceAtLeast(0.02f))
                    .height(height)
                    .clip(RoundedCornerShape(50))
                    .background(fillColor)
            )
        }
    }
}
