package com.local.batterymonitor.usage

import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import com.local.batterymonitor.ui.PermissionsHelper

data class BackgroundNetworkClue(
    val packageName: String,
    val label: String,
    val totalBytes: Long,
    val wifiBytes: Long,
    val mobileBytes: Long
)

/**
 * Queries per-app network traffic via NetworkStatsManager as a clue for possible background activity.
 * Clearly labeled as a clue — data usage is NOT proof of battery drain.
 */
object BackgroundNetworkScanner {

    fun scan(
        context: Context,
        windowStartMs: Long,
        windowEndMs: Long,
        limit: Int = 12
    ): List<BackgroundNetworkClue> {
        if (!PermissionsHelper.hasUsageAccess(context)) return emptyList()
        val nsm = context.getSystemService(Context.NETWORK_STATS_SERVICE) as? NetworkStatsManager
            ?: return emptyList()
        val pm = context.packageManager

        val wifiByUid = queryBytesByUid(nsm, ConnectivityManager.TYPE_WIFI, windowStartMs, windowEndMs)
        val mobileByUid = queryBytesByUid(nsm, ConnectivityManager.TYPE_MOBILE, windowStartMs, windowEndMs)
        val allUids = (wifiByUid.keys + mobileByUid.keys).filter { it > 1000 }

        return allUids.mapNotNull { uid ->
            val wifi = wifiByUid[uid] ?: 0L
            val mobile = mobileByUid[uid] ?: 0L
            val total = wifi + mobile
            if (total < 100_000L) return@mapNotNull null // Ignore tiny <100 KB background pings
            val pkg = pm.getPackagesForUid(uid)?.firstOrNull() ?: return@mapNotNull null
            val label = runCatching {
                val info = pm.getApplicationInfo(pkg, 0)
                pm.getApplicationLabel(info).toString()
            }.getOrDefault(pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() })
            BackgroundNetworkClue(pkg, label, total, wifi, mobile)
        }
            .sortedByDescending { it.totalBytes }
            .take(limit)
    }

    @Suppress("DEPRECATION")
    private fun queryBytesByUid(
        nsm: NetworkStatsManager,
        networkType: Int,
        startMs: Long,
        endMs: Long
    ): Map<Int, Long> {
        val result = mutableMapOf<Int, Long>()
        var stats: NetworkStats? = null
        try {
            stats = nsm.querySummary(networkType, null, startMs, endMs)
            val bucket = NetworkStats.Bucket()
            while (stats.hasNextBucket()) {
                stats.getNextBucket(bucket)
                val uid = bucket.uid
                val bytes = bucket.rxBytes + bucket.txBytes
                if (bytes > 0L) {
                    result[uid] = (result[uid] ?: 0L) + bytes
                }
            }
        } catch (_: Throwable) {
            // Permission or OEM restriction — fail gracefully with empty map
        } finally {
            runCatching { stats?.close() }
        }
        return result
    }

    fun formatBytes(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return when {
            mb >= 1024.0 -> String.format("%.2f GB", mb / 1024.0)
            mb >= 1.0 -> String.format("%.1f MB", mb)
            else -> String.format("%.0f KB", bytes / 1024.0)
        }
    }
}
