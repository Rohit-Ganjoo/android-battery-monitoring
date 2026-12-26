package com.local.batterymonitor.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.local.batterymonitor.reports.PdfReportRenderer
import com.local.batterymonitor.reports.ReportBuilder
import com.local.batterymonitor.reports.ReportPeriodType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class ReportsUiState(
    val periodType: ReportPeriodType = ReportPeriodType.DAY,
    val anchorMs: Long = System.currentTimeMillis(),
    val isGenerating: Boolean = false,
    val statusMessage: String? = null,
    val lastPdfUri: Uri? = null,
    val lastPdfName: String? = null,
    val errorMessage: String? = null
) {
    fun windowBounds(): Pair<Long, Long> {
        val cal = Calendar.getInstance().apply { timeInMillis = anchorMs }
        return when (periodType) {
            ReportPeriodType.HOUR -> {
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                val start = cal.timeInMillis
                start to (start + 3_600_000L - 1L)
            }
            ReportPeriodType.DAY -> {
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                val start = cal.timeInMillis
                start to (start + 86_400_000L - 1L)
            }
            ReportPeriodType.WEEK -> {
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                val end = cal.timeInMillis + 86_400_000L - 1L
                cal.add(Calendar.DAY_OF_YEAR, -6)
                cal.timeInMillis to end
            }
            ReportPeriodType.MONTH -> {
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                val start = cal.timeInMillis
                cal.add(Calendar.MONTH, 1)
                start to (cal.timeInMillis - 1L)
            }
        }
    }

    fun formattedSelection(): String {
        val (s, e) = windowBounds()
        return when (periodType) {
            ReportPeriodType.HOUR -> SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(s)) +
                " – " + SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(e))
            ReportPeriodType.DAY -> SimpleDateFormat("EEE, MMM d, yyyy", Locale.getDefault()).format(Date(s))
            ReportPeriodType.WEEK -> SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(s)) +
                " – " + SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(e))
            ReportPeriodType.MONTH -> SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(Date(s))
        }
    }
}

class ReportsViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val builder = ReportBuilder(appContext)

    private val _uiState = MutableStateFlow(ReportsUiState())
    val uiState: StateFlow<ReportsUiState> = _uiState.asStateFlow()

    fun selectPeriodType(type: ReportPeriodType) {
        _uiState.value = _uiState.value.copy(periodType = type, errorMessage = null)
    }

    fun stepAnchor(direction: Int) {
        val state = _uiState.value
        val cal = Calendar.getInstance().apply { timeInMillis = state.anchorMs }
        when (state.periodType) {
            ReportPeriodType.HOUR -> cal.add(Calendar.HOUR_OF_DAY, direction)
            ReportPeriodType.DAY -> cal.add(Calendar.DAY_OF_YEAR, direction)
            ReportPeriodType.WEEK -> cal.add(Calendar.DAY_OF_YEAR, direction * 7)
            ReportPeriodType.MONTH -> cal.add(Calendar.MONTH, direction)
        }
        val clamped = cal.timeInMillis.coerceAtMost(System.currentTimeMillis())
        _uiState.value = state.copy(anchorMs = clamped, errorMessage = null)
    }

    fun generatePdf() {
        val state = _uiState.value
        if (state.isGenerating) return
        val (startMs, endMs) = state.windowBounds()

        _uiState.value = state.copy(
            isGenerating = true,
            statusMessage = "Collecting battery readings…",
            errorMessage = null
        )

        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val report = builder.buildReport(state.periodType, startMs, endMs)
                _uiState.value = _uiState.value.copy(statusMessage = "Rendering A4 PDF to Downloads…")
                PdfReportRenderer.renderAndSaveToDownloads(appContext, report)
            }.onSuccess { result ->
                _uiState.value = _uiState.value.copy(
                    isGenerating = false,
                    statusMessage = "Saved to Downloads/${result.displayName}",
                    lastPdfUri = result.uri,
                    lastPdfName = result.displayName,
                    errorMessage = null
                )
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isGenerating = false,
                    statusMessage = null,
                    errorMessage = err.message ?: "Failed to generate PDF"
                )
            }
        }
    }

    fun openLastPdf() {
        val uri = _uiState.value.lastPdfUri ?: return
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { appContext.startActivity(intent) }
    }

    fun shareLastPdf() {
        val uri = _uiState.value.lastPdfUri ?: return
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Share Battery Report").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { appContext.startActivity(chooser) }
    }
}
