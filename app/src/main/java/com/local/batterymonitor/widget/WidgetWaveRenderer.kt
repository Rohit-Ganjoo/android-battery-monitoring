package com.local.batterymonitor.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.sin

object WidgetWaveRenderer {
    const val FRAME_COUNT = 6
    private const val W = 320
    private const val H = 140
    private const val CORNER_PX = 40f

    fun renderFrame(percent: Int, colorHex: Int, phaseIndex: Int): Bitmap {
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)

        val phase = (phaseIndex.toDouble() / FRAME_COUNT.toDouble()) * 2.0 * PI
        val level = (percent.coerceIn(0, 100) / 100f)
        val baseY = H * (1f - level * 0.88f)
        val amp = 10f

        val r = Color.red(colorHex)
        val g = Color.green(colorHex)
        val b = Color.blue(colorHex)

        // Back wave
        val backPath = Path().apply {
            moveTo(0f, H.toFloat())
            var x = 0f
            while (x <= W + 12f) {
                val y = baseY + sin((x / W) * 2.2 * PI + phase + 1.5).toFloat() * (amp * 0.7f)
                lineTo(x, y)
                x += 12f
            }
            lineTo(W.toFloat(), H.toFloat())
            close()
        }
        val backPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(95, r, g, b)
        }
        c.drawPath(backPath, backPaint)

        // Front wave
        val frontPath = Path().apply {
            moveTo(0f, H.toFloat())
            var x = 0f
            while (x <= W + 12f) {
                val y = baseY + sin((x / W) * 2.0 * PI + phase).toFloat() * amp
                lineTo(x, y)
                x += 12f
            }
            lineTo(W.toFloat(), H.toFloat())
            close()
        }
        val frontPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(145, r, g, b)
        }
        c.drawPath(frontPath, frontPaint)

        // Clip cleanly to rounded widget corners
        val mask = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val mc = Canvas(mask)
        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        mc.drawRoundRect(RectF(0f, 0f, W.toFloat(), H.toFloat()), CORNER_PX, CORNER_PX, maskPaint)

        val clipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }
        c.drawBitmap(mask, 0f, 0f, clipPaint)
        mask.recycle()
        return bmp
    }
}
