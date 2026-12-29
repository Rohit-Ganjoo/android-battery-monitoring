package com.local.batterymonitor.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class BackupResult(
    val success: Boolean,
    val fileName: String? = null,
    val uri: Uri? = null,
    val sizeBytes: Long = 0L,
    val message: String
)

data class RestoreResult(
    val success: Boolean,
    val message: String
)

/**
 * Full local backup & restore manager.
 * Saves a single ZIP archive into Downloads/ (survives uninstall) containing:
 * - battery_monitor.db (checkpointed SQLite database with all telemetry, summaries, categories, forecast history)
 * - battery_monitor_prefs.xml (all settings, cycle counts, alert thresholds, calibration, graph colors)
 * - manifest.json (metadata & format version)
 */
object BackupManager {
    private const val BACKUP_SCHEMA_VERSION = 1
    private const val DB_NAME = "battery_monitor.db"
    private const val PREFS_FILE_NAME = "battery_monitor_prefs.xml"
    private const val MANIFEST_NAME = "manifest.json"

    suspend fun createFullBackup(context: Context): BackupResult = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val tempZip = File(appCtx.cacheDir, "bm_backup_tmp.zip")
        try {
            // Flush WAL pages into the main .db file so the backup is 100% consistent
            val db = BatteryDatabase.getInstance(appCtx)
            runCatching {
                db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { c ->
                    if (c.moveToFirst()) c.getInt(0)
                }
            }

            val dbFile = appCtx.getDatabasePath(DB_NAME)
            if (!dbFile.exists() || dbFile.length() == 0L) {
                return@withContext BackupResult(success = false, message = "Database file not found")
            }

            val prefsFile = File(appCtx.applicationInfo.dataDir, "shared_prefs/$PREFS_FILE_NAME")
            val nowMs = System.currentTimeMillis()
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(nowMs))
            val outName = "BatteryMonitor_Backup_$stamp.zip"

            val manifestJson = JSONObject()
                .put("backupVersion", BACKUP_SCHEMA_VERSION)
                .put("createdAtMs", nowMs)
                .put("deviceModel", "${Build.MANUFACTURER} ${Build.MODEL}")
                .put("androidVersion", Build.VERSION.RELEASE)
                .put("includesPrefs", prefsFile.exists())
                .toString(2)

            ZipOutputStream(FileOutputStream(tempZip).buffered()).use { zos ->
                // manifest.json
                zos.putNextEntry(ZipEntry(MANIFEST_NAME))
                zos.write(manifestJson.toByteArray(Charsets.UTF_8))
                zos.closeEntry()

                // battery_monitor.db
                zos.putNextEntry(ZipEntry(DB_NAME))
                FileInputStream(dbFile).use { it.copyTo(zos) }
                zos.closeEntry()

                // shared_prefs
                if (prefsFile.exists()) {
                    zos.putNextEntry(ZipEntry(PREFS_FILE_NAME))
                    FileInputStream(prefsFile).use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }

            val sizeBytes = tempZip.length()
            val savedUri = saveZipToDownloads(appCtx, outName, tempZip)
                ?: return@withContext BackupResult(success = false, message = "Could not write backup to Downloads")

            BackupResult(
                success = true,
                fileName = outName,
                uri = savedUri,
                sizeBytes = sizeBytes,
                message = "Saved to Downloads/$outName (${formatSize(sizeBytes)})"
            )
        } catch (t: Throwable) {
            BackupResult(success = false, message = "Backup failed: ${t.message ?: "Unknown error"}")
        } finally {
            runCatching { tempZip.delete() }
        }
    }

    suspend fun restoreFullBackup(context: Context, sourceUri: Uri): RestoreResult = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val stageDir = File(appCtx.cacheDir, "bm_restore_stage").apply {
            deleteRecursively()
            mkdirs()
        }
        try {
            var foundDb = false
            var foundManifest = false
            var foundPrefs = false

            val input = appCtx.contentResolver.openInputStream(sourceUri)
                ?: return@withContext RestoreResult(false, "Cannot open selected backup file")

            input.use { stream ->
                ZipInputStream(stream.buffered()).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val name = entry.name.substringAfterLast('/')
                        when (name) {
                            MANIFEST_NAME -> {
                                File(stageDir, MANIFEST_NAME).outputStream().use { zis.copyTo(it) }
                                foundManifest = true
                            }
                            DB_NAME -> {
                                File(stageDir, DB_NAME).outputStream().use { zis.copyTo(it) }
                                foundDb = true
                            }
                            PREFS_FILE_NAME -> {
                                File(stageDir, PREFS_FILE_NAME).outputStream().use { zis.copyTo(it) }
                                foundPrefs = true
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            }

            if (!foundDb || !foundManifest) {
                return@withContext RestoreResult(false, "Invalid backup file (missing database or manifest)")
            }

            val stagedDb = File(stageDir, DB_NAME)
            if (stagedDb.length() < 4096L) {
                return@withContext RestoreResult(false, "Backup database appears empty or corrupt")
            }

            // Close Room cleanly and remove WAL/SHM sidecars before swapping the .db file
            BatteryDatabase.closeAndReset()

            val targetDb = appCtx.getDatabasePath(DB_NAME)
            targetDb.parentFile?.mkdirs()
            File(targetDb.path + "-wal").delete()
            File(targetDb.path + "-shm").delete()
            stagedDb.copyTo(targetDb, overwrite = true)

            if (foundPrefs) {
                val stagedPrefs = File(stageDir, PREFS_FILE_NAME)
                val targetPrefs = File(appCtx.applicationInfo.dataDir, "shared_prefs/$PREFS_FILE_NAME")
                targetPrefs.parentFile?.mkdirs()
                stagedPrefs.copyTo(targetPrefs, overwrite = true)
            }

            RestoreResult(
                success = true,
                message = "Backup restored! Please close and reopen Battery Monitor to load all restored data and settings."
            )
        } catch (t: Throwable) {
            RestoreResult(false, "Restore failed: ${t.message ?: "Unknown error"}")
        } finally {
            runCatching { stageDir.deleteRecursively() }
        }
    }

    fun shareBackup(context: Context, uri: Uri) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Share Battery Monitor backup"))
        }
    }

    private fun saveZipToDownloads(context: Context, fileName: String, source: File): Uri? {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, "application/zip")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(source).use { inp -> inp.copyTo(out) }
            }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        } catch (_: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            null
        }
    }

    private fun formatSize(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1.0) String.format(Locale.US, "%.2f MB", mb)
        else String.format(Locale.US, "%.0f KB", bytes / 1024.0)
    }
}
