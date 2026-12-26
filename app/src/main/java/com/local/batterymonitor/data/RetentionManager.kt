package com.local.batterymonitor.data

import androidx.room.withTransaction

/**
 * Keeps per-second/raw data for 7 days, then compacts older rows into
 * per-minute averages inside [BatteryReadingMinute].
 */
object RetentionManager {
    const val SEVEN_DAYS_MS = 7L * 24L * 60L * 60L * 1000L
    const val ONE_MINUTE_MS = 60L * 1000L
    private const val MIN_RUN_INTERVAL_MS = 6L * 60L * 60L * 1000L // Run at most once every 6h
    private const val BATCH_SIZE = 5_000

    suspend fun compactIfDue(
        database: BatteryDatabase,
        prefs: AppPreferences,
        force: Boolean = false
    ): Int {
        val now = System.currentTimeMillis()
        if (!force && now - prefs.lastRetentionRunMs < MIN_RUN_INTERVAL_MS) {
            return 0
        }

        val dao = database.batteryDao()
        val cutoffMs = now - SEVEN_DAYS_MS
        var totalCompacted = 0

        while (true) {
            val batch = dao.getRawOlderThan(cutoffMs, BATCH_SIZE)
            if (batch.isEmpty()) break

            // Avoid splitting a partial minute across batches when more rows exist
            val lastTs = batch.last().timestampMs
            val safeBatch = if (batch.size == BATCH_SIZE) {
                val lastMinuteStart = (lastTs / ONE_MINUTE_MS) * ONE_MINUTE_MS
                val filtered = batch.filter { it.timestampMs < lastMinuteStart }
                if (filtered.isEmpty()) batch else filtered
            } else {
                batch
            }

            val maxTs = safeBatch.last().timestampMs
            val aggregates = safeBatch
                .groupBy { (it.timestampMs / ONE_MINUTE_MS) * ONE_MINUTE_MS }
                .map { (minuteTs, rows) ->
                    val nonNullCurrents = rows.mapNotNull { it.currentMa }
                    val chargingCount = rows.count { it.isCharging }
                    val dominantState = rows.groupingBy { it.chargingState }
                        .eachCount()
                        .maxByOrNull { it.value }?.key ?: "Unknown"
                    val topApp = rows.mapNotNull { it.foregroundApp }
                        .groupingBy { it }
                        .eachCount()
                        .maxByOrNull { it.value }?.key

                    BatteryReadingMinute(
                        minuteTimestampMs = minuteTs,
                        avgPercent = rows.map { it.batteryPercent }.average().toFloat(),
                        avgCurrentMa = if (nonNullCurrents.isNotEmpty()) nonNullCurrents.average().toFloat() else null,
                        avgVoltageMv = rows.map { it.voltageMv }.average().toFloat(),
                        avgTemperatureC = rows.map { it.temperatureC }.average().toFloat(),
                        isCharging = chargingCount * 2 >= rows.size,
                        dominantChargingState = dominantState,
                        screenOnRatio = rows.count { it.isScreenOn }.toFloat() / rows.size.toFloat(),
                        topForegroundApp = topApp,
                        sampleCount = rows.size
                    )
                }

            database.withTransaction {
                dao.insertMinuteBatch(aggregates)
                dao.deleteRawUpTo(maxTs)
            }
            totalCompacted += safeBatch.size

            if (batch.size < BATCH_SIZE) break
        }

        prefs.lastRetentionRunMs = now
        return totalCompacted
    }
}
