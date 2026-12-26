package com.local.batterymonitor.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "hourly_summary")
data class HourlySummaryEntity(
    @PrimaryKey val hourStartMs: Long,
    val sampleCount: Int,
    val coveredMs: Long,
    val startPercent: Int,
    val endPercent: Int,
    val minPercent: Int,
    val maxPercent: Int,
    val avgPercent: Float,
    val avgChargeCurrentMa: Float?,
    val maxChargeCurrentMa: Float?,
    val avgDischargeCurrentMa: Float?,
    val maxDischargeCurrentMa: Float?,
    val avgVoltageMv: Float,
    val avgTempC: Float,
    val maxTempC: Float,
    val timeAbove40CMs: Long,
    val screenOnMs: Long,
    val screenOffMs: Long,
    val wiredChargeMs: Long,
    val wirelessChargeMs: Long,
    val estimatedDrainMah: Float
)

@Entity(tableName = "daily_summary")
data class DailySummaryEntity(
    @PrimaryKey val dayStartMs: Long,
    val sampleCount: Int,
    val coveredMs: Long,
    val startPercent: Int,
    val endPercent: Int,
    val minPercent: Int,
    val maxPercent: Int,
    val avgPercent: Float,
    val avgChargeCurrentMa: Float?,
    val maxChargeCurrentMa: Float?,
    val avgDischargeCurrentMa: Float?,
    val maxDischargeCurrentMa: Float?,
    val avgVoltageMv: Float,
    val avgTempC: Float,
    val maxTempC: Float,
    val timeAbove40CMs: Long,
    val screenOnMs: Long,
    val screenOffMs: Long,
    val wiredChargeMs: Long,
    val wirelessChargeMs: Long,
    val chargesAbove95Count: Int,
    val overchargedCount: Int,
    val below15Count: Int,
    val longestBetweenChargesMs: Long,
    val estimatedDrainMah: Float,
    /** Compact JSON array of {pkg, timeMs, drainMah} so per-app usage survives 7-day cleanup. */
    val appUsageJson: String
)
