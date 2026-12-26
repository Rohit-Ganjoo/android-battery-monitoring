package com.local.batterymonitor.reports

import android.content.ContentValues
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class GeneratedPdfResult(
    val uri: Uri,
    val displayName: String
)

/**
 * Generates crisp A4 vector PDF reports offline using [PdfDocument] on a white print-friendly background.
 * Saves directly to Downloads via MediaStore.
 */
object PdfReportRenderer {
    private const val PAGE_W = 595 // A4 width in pt (72 dpi)
    private const val PAGE_H = 842 // A4 height in pt
    private const val MARGIN = 34f

    private val COLOR_TEXT = Color.parseColor("#111827")
    private val COLOR_MUTED = Color.parseColor("#6B7280")
    private val COLOR_CARD = Color.parseColor("#F8FAFC")
    private val COLOR_BORDER = Color.parseColor("#E2E8F0")
    private val COLOR_WIRED = Color.parseColor("#2563EB")      // Blue
    private val COLOR_WIRELESS = Color.parseColor("#059669")   // Green
    private val COLOR_DISCHARGE = Color.parseColor("#EA580C")  // Orange

    fun renderAndSaveToDownloads(context: Context, data: BatteryReportData): GeneratedPdfResult {
        val doc = PdfDocument()
        try {
            drawPage1SummaryAndCharging(doc, data)
            drawPage2DischargeElectricalHealth(doc, data)
            drawPage3AppsAndInsights(doc, data)

            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
            val safeType = data.periodType.label
            val fileName = "BatteryReport_${safeType}_$stamp.pdf"

            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Could not create PDF entry in Downloads")

            resolver.openOutputStream(uri)?.use { out ->
                doc.writeTo(out)
            } ?: throw IllegalStateException("Could not open PDF output stream")

            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)

            return GeneratedPdfResult(uri = uri, displayName = fileName)
        } finally {
            doc.close()
        }
    }

    private fun drawPage1SummaryAndCharging(doc: PdfDocument, d: BatteryReportData) {
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, 1).create())
        val c = page.canvas
        c.drawColor(Color.WHITE)

        val titlePaint = paint(COLOR_TEXT, 20f, bold = true)
        val subPaint = paint(COLOR_MUTED, 10f)
        val secPaint = paint(COLOR_TEXT, 13f, bold = true)
        val bodyPaint = paint(COLOR_TEXT, 9.5f)
        val boldPaint = paint(COLOR_TEXT, 9.5f, bold = true)

        var y = MARGIN + 18f
        c.drawText("Battery Monitor Report", MARGIN, y, titlePaint)
        y += 16f
        c.drawText("${d.periodType.label} Report · ${d.periodTitle}", MARGIN, y, subPaint)
        y += 20f

        // 1. Summary card
        c.drawRoundRect(RectF(MARGIN, y, PAGE_W - MARGIN, y + 54f), 8f, 8f, fillPaint(COLOR_CARD))
        drawWrappedText(c, d.summaryParagraph, MARGIN + 12f, y + 18f, PAGE_W - MARGIN * 2 - 24f, 13f, bodyPaint)
        y += 68f

        // 4 KPI stat tiles
        val tileW = (PAGE_W - MARGIN * 2 - 24f) / 4f
        drawTile(c, MARGIN, y, tileW, "Recorded", String.format(Locale.US, "%.0f%%", d.recordedPercent), COLOR_TEXT)
        drawTile(c, MARGIN + (tileW + 8f), y, tileW, "Est. Drain", String.format(Locale.US, "%.0f mAh", d.totalEstimatedDrainMah), COLOR_DISCHARGE)
        drawTile(c, MARGIN + (tileW + 8f) * 2, y, tileW, "Screen On", formatDur(d.screenOnMs), COLOR_WIRED)
        drawTile(c, MARGIN + (tileW + 8f) * 3, y, tileW, "Screen Off", formatDur(d.screenOffMs), COLOR_MUTED)
        y += 64f

        // Battery line chart
        c.drawText("Battery Level (%)", MARGIN, y, secPaint)
        y += 8f
        drawBatteryLineChart(c, RectF(MARGIN, y, PAGE_W - MARGIN, y + 165f), d.linePoints)
        y += 188f

        // 2. Charging section
        c.drawText("Charging Summary", MARGIN, y, secPaint)
        y += 14f
        val cTileW = (PAGE_W - MARGIN * 2 - 24f) / 4f
        drawTile(c, MARGIN, y, cTileW, "Sessions", "${d.chargingSessions.size} (${d.wiredSessionCount}W / ${d.wirelessSessionCount}WL)", COLOR_WIRED)
        drawTile(c, MARGIN + (cTileW + 8f), y, cTileW, "Total Time", formatDur(d.totalChargeTimeMs), COLOR_WIRELESS)
        drawTile(c, MARGIN + (cTileW + 8f) * 2, y, cTileW, "Above 95%", "${d.chargesAbove95Count}", COLOR_TEXT)
        drawTile(c, MARGIN + (cTileW + 8f) * 3, y, cTileW, "Overcharged", "${d.overchargedCount}", COLOR_DISCHARGE)
        y += 62f

        val speedLine = "Avg speed — Wired: ${d.avgWiredSpeedPerHour?.let { String.format(Locale.US, "%.1f %%/h", it) } ?: "Not available"}  |  Wireless: ${d.avgWirelessSpeedPerHour?.let { String.format(Locale.US, "%.1f %%/h", it) } ?: "Not available"}"
        c.drawText(speedLine, MARGIN, y, subPaint)
        y += 16f

        // Session table
        if (d.chargingSessions.isEmpty()) {
            c.drawText("No completed charging sessions recorded.", MARGIN, y, bodyPaint)
        } else {
            val cols = floatArrayOf(MARGIN, MARGIN + 125f, MARGIN + 185f, MARGIN + 250f, MARGIN + 315f, MARGIN + 385f, MARGIN + 455f)
            c.drawText("Time", cols[0], y, boldPaint)
            c.drawText("Type", cols[1], y, boldPaint)
            c.drawText("Range", cols[2], y, boldPaint)
            c.drawText("Duration", cols[3], y, boldPaint)
            c.drawText("Speed", cols[4], y, boldPaint)
            c.drawText("Max Temp", cols[5], y, boldPaint)
            c.drawText("Note", cols[6], y, boldPaint)
            y += 6f
            c.drawLine(MARGIN, y, PAGE_W - MARGIN, y, strokePaint(COLOR_BORDER, 1f))
            y += 13f
            val tf = SimpleDateFormat("MMM d h:mm a", Locale.getDefault())
            d.chargingSessions.take(10).forEach { s ->
                if (y > PAGE_H - 50f) return@forEach
                c.drawText(tf.format(Date(s.startMs)), cols[0], y, bodyPaint)
                c.drawText(s.chargerType, cols[1], y, paint(if (s.chargerType == "Wireless") COLOR_WIRELESS else COLOR_WIRED, 9f, bold = true))
                c.drawText("${s.startPercent}%→${s.endPercent}%", cols[2], y, bodyPaint)
                c.drawText(formatDur(s.durationMs), cols[3], y, bodyPaint)
                c.drawText(s.speedPercentPerHour?.let { String.format(Locale.US, "%.0f %%/h", it) } ?: "N/A", cols[4], y, bodyPaint)
                c.drawText(String.format(Locale.US, "%.1f°C", s.maxTempC), cols[5], y, bodyPaint)
                c.drawText(if (s.wasOvercharged) "Overcharged" else "OK", cols[6], y, paint(if (s.wasOvercharged) COLOR_DISCHARGE else COLOR_MUTED, 8.5f))
                y += 15f
            }
        }

        drawFooter(c, 1, 3)
        doc.finishPage(page)
    }

    private fun drawPage2DischargeElectricalHealth(doc: PdfDocument, d: BatteryReportData) {
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, 2).create())
        val c = page.canvas
        c.drawColor(Color.WHITE)

        val secPaint = paint(COLOR_TEXT, 13f, bold = true)
        val bodyPaint = paint(COLOR_TEXT, 9.5f)
        var y = MARGIN + 18f

        // 3. Discharge
        c.drawText("Discharge Summary", MARGIN, y, secPaint)
        y += 14f
        val tileW = (PAGE_W - MARGIN * 2 - 24f) / 4f
        drawTile(c, MARGIN, y, tileW, "Below 15%", "${d.below15Count}", COLOR_DISCHARGE)
        drawTile(c, MARGIN + (tileW + 8f), y, tileW, "On Drain", d.avgScreenOnDrainPerHour?.let { String.format(Locale.US, "%.1f %%/h", it) } ?: "Not available", COLOR_DISCHARGE)
        drawTile(c, MARGIN + (tileW + 8f) * 2, y, tileW, "Off Drain", d.avgScreenOffDrainPerHour?.let { String.format(Locale.US, "%.1f %%/h", it) } ?: "Not available", COLOR_MUTED)
        drawTile(c, MARGIN + (tileW + 8f) * 3, y, tileW, "Longest Off", d.longestBetweenChargesMs?.let { formatDur(it) } ?: "Not available", COLOR_TEXT)
        y += 72f

        // 4. Electrical & Heat
        c.drawText("Electrical & Heat", MARGIN, y, secPaint)
        y += 14f
        drawTile(c, MARGIN, y, tileW, "Chg Current", d.avgChargeCurrentMa?.let { String.format(Locale.US, "+%.0f mA", it) } ?: "N/A", COLOR_WIRED)
        drawTile(c, MARGIN + (tileW + 8f), y, tileW, "Max Chg", d.maxChargeCurrentMa?.let { String.format(Locale.US, "+%.0f mA", it) } ?: "N/A", COLOR_WIRED)
        drawTile(c, MARGIN + (tileW + 8f) * 2, y, tileW, "Dis Current", d.avgDischargeCurrentMa?.let { String.format(Locale.US, "-%.0f mA", it) } ?: "N/A", COLOR_DISCHARGE)
        drawTile(c, MARGIN + (tileW + 8f) * 3, y, tileW, "Max Dis", d.maxDischargeCurrentMa?.let { String.format(Locale.US, "-%.0f mA", it) } ?: "N/A", COLOR_DISCHARGE)
        y += 60f
        drawTile(c, MARGIN, y, tileW, "Avg Voltage", d.avgVoltageV?.let { String.format(Locale.US, "%.2f V", it) } ?: "N/A", COLOR_TEXT)
        drawTile(c, MARGIN + (tileW + 8f), y, tileW, "Avg Temp", d.avgTempC?.let { String.format(Locale.US, "%.1f °C", it) } ?: "N/A", COLOR_TEXT)
        drawTile(c, MARGIN + (tileW + 8f) * 2, y, tileW, "Max Temp", d.maxTempC?.let { String.format(Locale.US, "%.1f °C", it) } ?: "N/A", COLOR_DISCHARGE)
        drawTile(c, MARGIN + (tileW + 8f) * 3, y, tileW, "Above 40°C", formatDur(d.timeAbove40CMs), COLOR_DISCHARGE)
        y += 76f

        // Bar chart (hourly or daily drain)
        c.drawText("Estimated Drain Distribution (mAh)", MARGIN, y, secPaint)
        y += 10f
        drawBarChart(c, RectF(MARGIN, y, PAGE_W - MARGIN, y + 165f), d.barBuckets)
        y += 190f

        // Hourly heatmap
        c.drawText("Hourly Drain Heatmap (12a – 11p)", MARGIN, y, secPaint)
        y += 12f
        drawHourlyHeatmap(c, RectF(MARGIN, y, PAGE_W - MARGIN, y + 58f), d.hourlyHeatmap)
        y += 84f

        // 5. Health
        c.drawText("Battery Health", MARGIN, y, secPaint)
        y += 14f
        drawTile(c, MARGIN, y, tileW, "Status", d.healthStatus, COLOR_WIRELESS)
        drawTile(c, MARGIN + (tileW + 8f), y, tileW, "Health Est.", d.healthEstimatePercent?.let { String.format(Locale.US, "%.1f%%", it) } ?: "N/A", COLOR_TEXT)
        drawTile(c, MARGIN + (tileW + 8f) * 2, y, tileW, "Design Cap.", d.designCapacityMah?.let { String.format(Locale.US, "%.0f mAh", it) } ?: "N/A", COLOR_TEXT)
        drawTile(c, MARGIN + (tileW + 8f) * 3, y, tileW, "Cycle Count", d.cycleCount?.toString() ?: "N/A", COLOR_TEXT)
        y += 62f
        c.drawText(d.healthTrendNote, MARGIN, y, bodyPaint)

        drawFooter(c, 2, 3)
        doc.finishPage(page)
    }

    private fun drawPage3AppsAndInsights(doc: PdfDocument, d: BatteryReportData) {
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, 3).create())
        val c = page.canvas
        c.drawColor(Color.WHITE)

        val secPaint = paint(COLOR_TEXT, 13f, bold = true)
        val bodyPaint = paint(COLOR_TEXT, 9.5f)
        val subPaint = paint(COLOR_MUTED, 8.8f)
        var y = MARGIN + 18f

        // 6. Apps & Categories
        c.drawText("Apps & Category Split (Estimated)", MARGIN, y, secPaint)
        y += 14f

        // Donut chart on the left, category legend on the right
        val donutRect = RectF(MARGIN + 10f, y, MARGIN + 150f, y + 140f)
        val palette = intArrayOf(COLOR_DISCHARGE, COLOR_WIRED, COLOR_WIRELESS, Color.parseColor("#8B5CF6"), Color.parseColor("#64748B"))
        if (d.categories.isEmpty()) {
            c.drawText("No foreground app usage recorded.", MARGIN, y + 40f, bodyPaint)
        } else {
            var startA = -90f
            d.categories.take(5).forEachIndexed { idx, cat ->
                val sweep = (cat.sharePercent / 100f) * 360f
                val p = strokePaint(palette[idx % palette.size], 22f)
                c.drawArc(donutRect, startA, (sweep - 2f).coerceAtLeast(1f), false, p)
                startA += sweep
            }
            var ly = y + 22f
            d.categories.take(6).forEachIndexed { idx, cat ->
                c.drawCircle(MARGIN + 186f, ly - 3f, 4f, fillPaint(palette[idx % palette.size]))
                c.drawText("${cat.name} — ${String.format(Locale.US, "%.0f mAh (%.1f%%)", cat.estimatedDrainMah, cat.sharePercent)}", MARGIN + 198f, ly, bodyPaint)
                ly += 19f
            }
        }
        y += 166f

        // Top apps horizontal bars
        c.drawText("Top Apps by Estimated Drain", MARGIN, y, secPaint)
        y += 14f
        val maxApp = (d.topApps.maxOfOrNull { it.estimatedDrainMah } ?: 1f).coerceAtLeast(1f)
        if (d.topApps.isEmpty()) {
            c.drawText("No foreground app drain recorded.", MARGIN, y, bodyPaint)
            y += 20f
        } else {
            d.topApps.take(10).forEachIndexed { idx, app ->
                c.drawText("${idx + 1}. ${app.label} (${app.categoryName})", MARGIN, y, bodyPaint)
                val rightLabel = "${formatDur(app.screenTimeMs)} · ${String.format(Locale.US, "%.0f mAh", app.estimatedDrainMah)}"
                val rw = subPaint.measureText(rightLabel)
                c.drawText(rightLabel, PAGE_W - MARGIN - rw, y, subPaint)
                y += 5f
                val barW = PAGE_W - MARGIN * 2
                c.drawRoundRect(RectF(MARGIN, y, MARGIN + barW, y + 7f), 3.5f, 3.5f, fillPaint(COLOR_CARD))
                val fillW = (app.estimatedDrainMah / maxApp).coerceIn(0.02f, 1f) * barW
                c.drawRoundRect(RectF(MARGIN, y, MARGIN + fillW, y + 7f), 3.5f, 3.5f, fillPaint(palette[idx % palette.size]))
                y += 18f
            }
        }
        y += 16f

        // 7. Insights
        c.drawText("Insights & Recommendations", MARGIN, y, secPaint)
        y += 14f
        c.drawRoundRect(RectF(MARGIN, y, PAGE_W - MARGIN, y + (d.insights.size * 24f + 22f).coerceAtMost(210f)), 8f, 8f, fillPaint(COLOR_CARD))
        var iy = y + 20f
        d.insights.forEach { tip ->
            if (iy > PAGE_H - 60f) return@forEach
            c.drawText("• ", MARGIN + 10f, iy, paint(COLOR_WIRED, 10f, bold = true))
            drawWrappedText(c, tip, MARGIN + 22f, iy, PAGE_W - MARGIN * 2 - 34f, 12.5f, bodyPaint)
            iy += 24f
        }

        drawFooter(c, 3, 3)
        doc.finishPage(page)
    }

    private fun drawTile(c: Canvas, x: Float, y: Float, w: Float, label: String, value: String, valueColor: Int) {
        c.drawRoundRect(RectF(x, y, x + w, y + 48f), 7f, 7f, fillPaint(COLOR_CARD))
        c.drawRoundRect(RectF(x, y, x + w, y + 48f), 7f, 7f, strokePaint(COLOR_BORDER, 0.8f))
        c.drawText(label, x + 8f, y + 16f, paint(COLOR_MUTED, 8f))
        c.drawText(value, x + 8f, y + 36f, paint(valueColor, 11.5f, bold = true))
    }

    private fun drawBatteryLineChart(c: Canvas, rect: RectF, points: List<ReportLinePoint>) {
        c.drawRoundRect(rect, 7f, 7f, fillPaint(COLOR_CARD))
        c.drawRoundRect(rect, 7f, 7f, strokePaint(COLOR_BORDER, 0.8f))
        val padL = 28f
        val padB = 18f
        val plot = RectF(rect.left + padL, rect.top + 10f, rect.right - 10f, rect.bottom - padB)
        for (pct in listOf(0, 50, 100)) {
            val yy = plot.bottom - (pct / 100f) * plot.height()
            c.drawLine(plot.left, yy, plot.right, yy, strokePaint(COLOR_BORDER, 0.7f))
            c.drawText("$pct", rect.left + 6f, yy + 3f, paint(COLOR_MUTED, 7.5f))
        }
        if (points.size < 2) return
        val t0 = points.first().timestampMs
        val span = (points.last().timestampMs - t0).coerceAtLeast(1L)
        for (i in 1 until points.size) {
            val a = points[i - 1]
            val b = points[i]
            val x1 = plot.left + ((a.timestampMs - t0).toFloat() / span) * plot.width()
            val y1 = plot.bottom - (a.percent / 100f) * plot.height()
            val x2 = plot.left + ((b.timestampMs - t0).toFloat() / span) * plot.width()
            val y2 = plot.bottom - (b.percent / 100f) * plot.height()
            val col = when {
                !b.isCharging -> COLOR_DISCHARGE
                b.chargerType == "Wireless" -> COLOR_WIRELESS
                else -> COLOR_WIRED
            }
            c.drawLine(x1, y1, x2, y2, strokePaint(col, 1.8f))
        }
    }

    private fun drawBarChart(c: Canvas, rect: RectF, buckets: List<ReportBarBucket>) {
        c.drawRoundRect(rect, 7f, 7f, fillPaint(COLOR_CARD))
        if (buckets.isEmpty()) return
        val maxVal = (buckets.maxOfOrNull { it.drainMah } ?: 1f).coerceAtLeast(1f)
        val plot = RectF(rect.left + 12f, rect.top + 14f, rect.right - 12f, rect.bottom - 22f)
        val slotW = plot.width() / buckets.size.toFloat()
        val labelPaint = paint(COLOR_MUTED, 6.2f)
        buckets.forEachIndexed { idx, b ->
            val bh = (b.drainMah / maxVal) * plot.height()
            val bx = plot.left + idx * slotW + slotW * 0.18f
            val bw = (slotW * 0.64f).coerceAtLeast(2f)
            c.drawRoundRect(RectF(bx, plot.bottom - bh, bx + bw, plot.bottom), 2f, 2f, fillPaint(COLOR_DISCHARGE))
            if (buckets.size <= 12 || idx % 3 == 0) {
                c.drawText(b.label, bx, rect.bottom - 8f, labelPaint)
            }
        }
    }

    private fun drawHourlyHeatmap(c: Canvas, rect: RectF, heat: FloatArray) {
        val cellW = rect.width() / 24f
        val labelPaint = paint(COLOR_MUTED, 6.5f)
        for (h in 0 until 24) {
            val intensity = heat[h].coerceIn(0f, 1f)
            val alpha = (28 + intensity * 210).toInt().coerceIn(28, 238)
            val col = Color.argb(alpha, 234, 88, 12)
            val x = rect.left + h * cellW
            c.drawRoundRect(RectF(x + 1.5f, rect.top, x + cellW - 1.5f, rect.bottom - 18f), 3f, 3f, fillPaint(col))
            if (h % 3 == 0) {
                val lbl = if (h == 0) "12a" else if (h < 12) "${h}a" else if (h == 12) "12p" else "${h - 12}p"
                c.drawText(lbl, x + 2f, rect.bottom - 4f, labelPaint)
            }
        }
    }

    private fun drawWrappedText(c: Canvas, text: String, x: Float, startY: Float, maxW: Float, lineH: Float, p: Paint) {
        val words = text.split(" ")
        var line = ""
        var y = startY
        for (w in words) {
            val test = if (line.isEmpty()) w else "$line $w"
            if (p.measureText(test) <= maxW) {
                line = test
            } else {
                c.drawText(line, x, y, p)
                line = w
                y += lineH
            }
        }
        if (line.isNotEmpty()) c.drawText(line, x, y, p)
    }

    private fun drawFooter(c: Canvas, pageNum: Int, totalPages: Int) {
        val stamp = SimpleDateFormat("MMM d, yyyy h:mm a", Locale.getDefault()).format(Date())
        c.drawText("Generated locally on device · $stamp", MARGIN, PAGE_H - 18f, paint(COLOR_MUTED, 7.5f))
        val pText = "Page $pageNum of $totalPages"
        val p = paint(COLOR_MUTED, 7.5f)
        c.drawText(pText, PAGE_W - MARGIN - p.measureText(pText), PAGE_H - 18f, p)
    }

    private fun formatDur(ms: Long): String {
        val m = (ms / 60_000L).coerceAtLeast(0L)
        val h = m / 60L
        return if (h > 0) "${h}h ${m % 60}m" else "${m}m"
    }

    private fun paint(color: Int, size: Float, bold: Boolean = false) = Paint().apply {
        this.color = color
        textSize = size
        isAntiAlias = true
        typeface = if (bold) Typeface.create(Typeface.DEFAULT, Typeface.BOLD) else Typeface.DEFAULT
    }

    private fun fillPaint(color: Int) = Paint().apply {
        this.color = color
        style = Paint.Style.FILL
        isAntiAlias = true
    }

    private fun strokePaint(color: Int, width: Float) = Paint().apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeWidth = width
        isAntiAlias = true
    }
}
