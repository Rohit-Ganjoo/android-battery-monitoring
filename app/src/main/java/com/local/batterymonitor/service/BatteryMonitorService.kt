package com.local.batterymonitor.service

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.local.batterymonitor.battery.BatteryAlertManager
import com.local.batterymonitor.battery.BatteryDetails
import com.local.batterymonitor.battery.BatteryDetailsReader
import com.local.batterymonitor.battery.BatteryReader
import com.local.batterymonitor.battery.CurrentCalibrator
import com.local.batterymonitor.data.AppPreferences
import com.local.batterymonitor.data.BatteryDatabase
import com.local.batterymonitor.data.BatteryReadingRaw
import com.local.batterymonitor.data.RetentionManager
import com.local.batterymonitor.battery.SleepHealthAnalyzer
import com.local.batterymonitor.widget.BatteryWidgetProvider
import androidx.core.app.NotificationCompat
import android.app.NotificationManager
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class BatteryMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var prefs: AppPreferences
    private lateinit var database: BatteryDatabase
    private lateinit var calibrator: CurrentCalibrator
    private lateinit var reader: BatteryReader
    private lateinit var detailsReader: BatteryDetailsReader
    private lateinit var alertManager: BatteryAlertManager

    private val bufferMutex = Mutex()
    private val pendingBuffer = mutableListOf<BatteryReadingRaw>()
    private val recentCurrentSamples = ArrayDeque<Pair<Long, Float>>() // (timestampMs, currentMa)
    private var lastFlushMs = 0L
    private var lastNotifUpdateMs = 0L
    private var lastNotifPercent = -1
    private var samplingJob: Job? = null

    @Volatile
    private var isScreenInteractive = true

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_ON -> {
                    isScreenInteractive = true
                    serviceScope.launch {
                        recordBoundarySample(forceScreenOn = true)
                        maybeSendMorningNotification()
                    }
                    BatteryWidgetProvider.updateAll(this@BatteryMonitorService)
                    restartSamplingLoop()
                }
                Intent.ACTION_SCREEN_OFF -> {
                    isScreenInteractive = false
                    serviceScope.launch {
                        recordBoundarySample(forceScreenOn = false)
                    }
                    BatteryWidgetProvider.updateAll(this@BatteryMonitorService)
                    restartSamplingLoop()
                }
            }
        }
    }

    private suspend fun maybeSendMorningNotification() {
        if (!prefs.morningNotificationEnabled) return
        val cal = Calendar.getInstance()
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        if (hour < prefs.sleepEndHour || hour > prefs.sleepEndHour + 4) return
        val dayKey = cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
        if (prefs.lastMorningNotifDayKey == dayKey) return
        val r = SleepHealthAnalyzer.analyzeLastNight(this)
        if (!r.hasData) return
        prefs.lastMorningNotifDayKey = dayKey

        val drainTxt = r.drainPerHour?.let { String.format(Locale.US, " · %.1f %%/h", it) } ?: ""
        val body = "${r.startPercent}% → ${r.endPercent}%$drainTxt · ${String.format(Locale.US, "%.0f%%", r.recordedPercent)} recorded"
        val notif = NotificationCompat.Builder(this, NotificationHelper.CHANNEL_ID)
            .setSmallIcon(com.local.batterymonitor.R.drawable.ic_battery_monitor)
            .setContentTitle("Last Night Battery Summary")
            .setContentText(body)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        mgr.notify(1002, notif)
    }

    private suspend fun recordBoundarySample(forceScreenOn: Boolean) {
        val now = System.currentTimeMillis()
        val raw = reader.readSnapshot(now).copy(isScreenOn = forceScreenOn)
        _latestReading.value = raw
        _overviewCurrentMa.value = computeOverviewCurrent(raw)
        _latestDetails.value = detailsReader.readDetails(raw)
        bufferMutex.withLock { pendingBuffer.add(raw) }
        flushBuffer()
    }

    override fun onCreate() {
        super.onCreate()
        prefs = AppPreferences(this)
        database = BatteryDatabase.getInstance(this)
        calibrator = CurrentCalibrator(prefs)
        reader = BatteryReader(this, calibrator)
        detailsReader = BatteryDetailsReader(this, prefs)
        alertManager = BatteryAlertManager(this, prefs)

        NotificationHelper.ensureChannel(this)
        val initialReading = reader.readSnapshot()
        _latestReading.value = initialReading
        _overviewCurrentMa.value = computeOverviewCurrent(initialReading)
        _latestDetails.value = detailsReader.readDetails(initialReading)
        _calibrationStatus.value = calibrator.status()
        startForegroundCompat(initialReading)

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

        _isRunning.value = true
        prefs.isMonitoringEnabled = true
        isScreenInteractive = initialReading.isScreenOn

        serviceScope.launch {
            runCatching { seedCycleCountsIfNeeded() }
            runCatching { RetentionManager.compactIfDue(database, prefs) }
        }
        restartSamplingLoop()
    }

    private suspend fun seedCycleCountsIfNeeded() {
        if (prefs.cycleCountsSeeded) return
        val rows = database.batteryDao().getRawInRange(0L, System.currentTimeMillis())
        var total = 0
        var full = 0
        var inCharge = false
        var startMs = 0L
        var endMs = 0L
        var maxPct = -1

        for (row in rows) {
            if (row.isCharging) {
                if (!inCharge) {
                    inCharge = true
                    startMs = row.timestampMs
                    endMs = row.timestampMs
                    maxPct = row.batteryPercent
                } else {
                    if (row.timestampMs - endMs > 15L * 60L * 1_000L) {
                        // Treat long unrecorded gap as separate charging session
                        if (endMs - startMs >= BatteryDetailsReader.MIN_SESSION_DURATION_MS) {
                            total += 1
                            if (maxPct > BatteryDetailsReader.FULL_CHARGE_THRESHOLD_PERCENT) full += 1
                        }
                        startMs = row.timestampMs
                        maxPct = row.batteryPercent
                    }
                    endMs = row.timestampMs
                    if (row.batteryPercent > maxPct) maxPct = row.batteryPercent
                }
            } else if (inCharge) {
                if (endMs - startMs >= BatteryDetailsReader.MIN_SESSION_DURATION_MS) {
                    total += 1
                    if (maxPct > BatteryDetailsReader.FULL_CHARGE_THRESHOLD_PERCENT) full += 1
                }
                inCharge = false
                maxPct = -1
            }
        }
        // Only count the trailing open session if the phone is NOT currently charging;
        // if it IS currently charging, BatteryDetailsReader counts it live and commits on unplug.
        if (inCharge && !prefs.isCurrentlyChargingSession) {
            if (endMs - startMs >= BatteryDetailsReader.MIN_SESSION_DURATION_MS) {
                total += 1
                if (maxPct > BatteryDetailsReader.FULL_CHARGE_THRESHOLD_PERCENT) full += 1
            }
        }
        prefs.totalChargeCycles = total
        prefs.fullChargeCount = full
        prefs.cycleCountsSeeded = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                prefs.isMonitoringEnabled = false
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_REFRESH_INTERVAL -> {
                restartSamplingLoop()
            }
        }
        return START_STICKY
    }

    private fun startForegroundCompat(reading: BatteryReadingRaw) {
        val notification = NotificationHelper.buildNotification(this, reading)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NotificationHelper.NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NotificationHelper.NOTIFICATION_ID, notification)
        }
    }

    private fun restartSamplingLoop() {
        samplingJob?.cancel()
        samplingJob = serviceScope.launch {
            while (isActive) {
                val now = System.currentTimeMillis()
                val reading = reader.readSnapshot(now)
                isScreenInteractive = reading.isScreenOn

                _latestReading.value = reading
                _overviewCurrentMa.value = computeOverviewCurrent(reading)
                _latestDetails.value = detailsReader.readDetails(reading)
                _calibrationStatus.value = calibrator.status()
                alertManager.evaluate(reading)

                bufferMutex.withLock {
                    pendingBuffer.add(reading)
                }

                // Batch DB writes every 15s (or immediately when screen is off or buffer is large)
                val shouldFlush = !reading.isScreenOn ||
                    (now - lastFlushMs >= FLUSH_INTERVAL_MS) ||
                    pendingBuffer.size >= MAX_BUFFER_SIZE
                if (shouldFlush) {
                    flushBuffer()
                    lastFlushMs = now
                }

                // Throttle notification updates to reduce SystemUI wakeups
                val notifInterval = if (reading.isScreenOn) 5_000L else 45_000L
                if (reading.batteryPercent != lastNotifPercent || now - lastNotifUpdateMs >= notifInterval) {
                    NotificationHelper.updateNotification(this@BatteryMonitorService, reading)
                    if (reading.batteryPercent != lastNotifPercent) {
                        BatteryWidgetProvider.updateAll(this@BatteryMonitorService)
                    }
                    lastNotifPercent = reading.batteryPercent
                    lastNotifUpdateMs = now
                }

                // Run daily 7-day compaction check lazily
                if (now - prefs.lastRetentionRunMs >= 24L * 60L * 60L * 1000L) {
                    runCatching { RetentionManager.compactIfDue(database, prefs) }
                }

                val delayMs = if (isScreenInteractive) {
                    prefs.screenOnIntervalSec * 1_000L
                } else {
                    prefs.screenOffIntervalSec * 1_000L
                }
                delay(delayMs)
            }
        }
    }

    /**
     * Returns the average current over the last 10 seconds when sampling interval <= 10s,
     * or the latest sample when the active sampling interval is longer than 10s.
     */
    private fun computeOverviewCurrent(reading: BatteryReadingRaw): Float? {
        val current = reading.currentMa ?: return null
        val activeIntervalSec = if (reading.isScreenOn) {
            prefs.screenOnIntervalSec
        } else {
            prefs.screenOffIntervalSec
        }
        val cutoff = reading.timestampMs - 10_000L
        recentCurrentSamples.addLast(reading.timestampMs to current)
        while (recentCurrentSamples.isNotEmpty() && recentCurrentSamples.first().first < cutoff) {
            recentCurrentSamples.removeFirst()
        }
        return if (activeIntervalSec > 10 || recentCurrentSamples.size <= 1) {
            current
        } else {
            recentCurrentSamples.map { it.second }.average().toFloat()
        }
    }

    private suspend fun flushBuffer() {
        val batch = bufferMutex.withLock {
            if (pendingBuffer.isEmpty()) return
            val copy = pendingBuffer.toList()
            pendingBuffer.clear()
            copy
        }
        runCatching {
            database.batteryDao().insertRawBatch(batch)
        }
    }

    override fun onDestroy() {
        _isRunning.value = false
        runCatching { unregisterReceiver(screenReceiver) }
        samplingJob?.cancel()
        runBlocking(Dispatchers.IO) {
            flushBuffer()
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "com.local.batterymonitor.action.START"
        const val ACTION_STOP = "com.local.batterymonitor.action.STOP"
        const val ACTION_REFRESH_INTERVAL = "com.local.batterymonitor.action.REFRESH_INTERVAL"

        private const val FLUSH_INTERVAL_MS = 15_000L
        private const val MAX_BUFFER_SIZE = 30

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _latestReading = MutableStateFlow<BatteryReadingRaw?>(null)
        val latestReading: StateFlow<BatteryReadingRaw?> = _latestReading.asStateFlow()

        private val _overviewCurrentMa = MutableStateFlow<Float?>(null)
        val overviewCurrentMa: StateFlow<Float?> = _overviewCurrentMa.asStateFlow()

        private val _latestDetails = MutableStateFlow<BatteryDetails?>(null)
        val latestDetails: StateFlow<BatteryDetails?> = _latestDetails.asStateFlow()

        private val _calibrationStatus = MutableStateFlow(
            CurrentCalibrator.CalibrationStatus(unitLabel = "Detecting…", signInverted = false, isSupported = true)
        )
        val calibrationStatus: StateFlow<CurrentCalibrator.CalibrationStatus> = _calibrationStatus.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context, BatteryMonitorService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, BatteryMonitorService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }

        fun notifyIntervalChanged(context: Context) {
            if (_isRunning.value) {
                val intent = Intent(context, BatteryMonitorService::class.java).apply {
                    action = ACTION_REFRESH_INTERVAL
                }
                context.startService(intent)
            }
        }
    }
}
