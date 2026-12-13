package com.mewori.app.core.util

import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.datastore.preferences.core.PreferencesFileSerializer
import com.mewori.app.BuildConfig
import com.mewori.app.core.alarm.AlarmScheduler
import com.mewori.app.data.local.datastore.UserPreferences
import com.mewori.app.data.local.datastore.UserPreferencesDataStore
import com.mewori.app.data.local.db.MeworiDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.PushbackInputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@Serializable
data class MeworiBackupManifest(
    val formatVersion: Int = BackupManager.CURRENT_FORMAT_VERSION,
    val appVersionName: String = "",
    val appVersionCode: Int = 0,
    val dbSchemaVersion: Int = BackupManager.CURRENT_DB_SCHEMA_VERSION,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val dbSha256: String = "",
    val mediaCount: Int = 0,
)

data class BackupImportResult(
    val success: Boolean,
    val requiresRestart: Boolean,
)

object BackupManager {

    const val BACKUP_EXTENSION = "mewori"
    const val BACKUP_MIME_TYPE = "application/octet-stream"
    const val CURRENT_FORMAT_VERSION = 1
    const val CURRENT_DB_SCHEMA_VERSION = 16

    internal const val MAX_ARCHIVE_ENTRIES = 5_000
    internal const val MAX_TOTAL_EXTRACTED_BYTES = 1_024L * 1024L * 1024L
    internal const val MAX_MANIFEST_BYTES = 64L * 1024L
    internal const val SQLITE_HEADER_SIZE = 100
    private const val SQLITE_USER_VERSION_OFFSET = 60

    internal val MAGIC_HEADER = byteArrayOf(
        'M'.code.toByte(),
        'E'.code.toByte(),
        'W'.code.toByte(),
        'O'.code.toByte(),
        'R'.code.toByte(),
        'I'.code.toByte(),
        0x00,
        0x01,
    )

    private val SQLITE_MAGIC = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)

    internal const val MANIFEST_ENTRY = "manifest.json"
    internal const val DB_ENTRY = "db/mewori.db"
    internal const val PREFS_ENTRY = "datastore/mewori_preferences.preferences_pb"
    internal val MEDIA_FOLDERS = listOf("page_images", "note_media", "voice_notes", "alarm_sounds")

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    suspend fun exportBackup(
        context: Context,
        database: MeworiDatabase,
        destinationUri: Uri,
    ): Boolean = withContext(Dispatchers.IO) {
        val snapshotFile = File(context.cacheDir, "mewori_export_${System.currentTimeMillis()}.db")
        try {
            runCatching {
                val sqlDb = database.openHelper.writableDatabase
                val dbVersion = sqlDb.version

                val snapshotCreated = runCatching {
                    val escapedPath = snapshotFile.absolutePath.replace("'", "''")
                    sqlDb.execSQL("VACUUM INTO '$escapedPath'")
                    isValidSqliteHeader(snapshotFile)
                }.getOrDefault(false)

                val dbFileToArchive = if (snapshotCreated) {
                    snapshotFile
                } else {
                    sqlDb.query("PRAGMA wal_checkpoint(TRUNCATE)").use { cursor ->
                        cursor.moveToFirst()
                    }
                    val liveDb = context.getDatabasePath(MeworiDatabase.DATABASE_NAME)
                    if (liveDb.exists()) {
                        liveDb.copyTo(snapshotFile, overwrite = true)
                        snapshotFile
                    } else {
                        null
                    }
                }
                if (dbFileToArchive == null || !isValidSqliteHeader(dbFileToArchive)) {
                    return@runCatching false
                }

                val prefsFile = File(context.filesDir, PREFS_ENTRY)
                val mediaFiles = collectMediaFiles(context.filesDir)
                val dbHash = if (dbFileToArchive != null && dbFileToArchive.exists()) {
                    sha256Hex(dbFileToArchive)
                } else {
                    ""
                }

                val manifest = MeworiBackupManifest(
                    formatVersion = CURRENT_FORMAT_VERSION,
                    appVersionName = BuildConfig.VERSION_NAME,
                    appVersionCode = BuildConfig.VERSION_CODE,
                    dbSchemaVersion = dbVersion,
                    createdAtMillis = System.currentTimeMillis(),
                    dbSha256 = dbHash,
                    mediaCount = mediaFiles.size,
                )

                val outStream = context.contentResolver.openOutputStream(destinationUri)
                    ?: return@runCatching false

                outStream.use { stream ->
                    writeMeworiArchive(
                        outputStream = stream,
                        manifest = manifest,
                        dbFile = dbFileToArchive?.takeIf { it.exists() },
                        prefsFile = prefsFile.takeIf { it.exists() },
                        mediaEntries = mediaFiles,
                    )
                }
                true
            }.getOrDefault(false)
        } finally {
            snapshotFile.delete()
        }
    }

    suspend fun importBackup(
        context: Context,
        database: MeworiDatabase,
        sourceUri: Uri,
    ): Boolean = importBackupWithResult(context, database, sourceUri).success

    suspend fun importBackupWithResult(
        context: Context,
        database: MeworiDatabase,
        sourceUri: Uri,
        alarmScheduler: AlarmScheduler = AlarmScheduler(context.applicationContext),
    ): BackupImportResult = withContext(Dispatchers.IO) {
        val timestamp = System.currentTimeMillis()
        val stagingDir = File(context.cacheDir, "mewori_restore_$timestamp")
        val rollbackDir = File(context.cacheDir, "mewori_rollback_$timestamp")
        var dbClosed = false

        try {
            stagingDir.mkdirs()

            val inStream = context.contentResolver.openInputStream(sourceUri)
                ?: return@withContext BackupImportResult(success = false, requiresRestart = false)

            val verified = inStream.use { stream ->
                runCatching { extractAndVerifyArchive(stream, stagingDir) }.getOrDefault(false)
            }
            if (!verified) {
                return@withContext BackupImportResult(success = false, requiresRestart = false)
            }

            val restoredDb = File(stagingDir, DB_ENTRY)
            if (!verifyStagedSqliteDatabase(restoredDb)) {
                return@withContext BackupImportResult(success = false, requiresRestart = false)
            }
            if (!rebindRestoredMediaPaths(restoredDb, context.filesDir)) {
                return@withContext BackupImportResult(success = false, requiresRestart = false)
            }
            val restoredPrefs = File(stagingDir, PREFS_ENTRY)
            val parsedRestoredPrefs = if (restoredPrefs.exists()) {
                readRestoredPreferences(restoredPrefs)
                    ?: return@withContext BackupImportResult(success = false, requiresRestart = false)
            } else {
                null
            }
            val preRestoreTaskIds = runCatching {
                database.taskDao().getAll().map { it.id }
            }.getOrDefault(emptyList())
            val preRestoreSpecialDayIds = runCatching {
                database.specialDayDao().getAll().map { it.id }
            }.getOrDefault(emptyList())
            val targetDb = context.getDatabasePath(MeworiDatabase.DATABASE_NAME)
            val targetPrefs = File(context.filesDir, PREFS_ENTRY)

            runCatching {
                database.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { cursor ->
                    cursor.moveToFirst()
                }
            }
            rollbackDir.mkdirs()
            database.close()
            dbClosed = true

            // Snapshot existing live data into rollback directory before mutating anything
            val rollbackDb = File(rollbackDir, DB_ENTRY)
            if (targetDb.exists()) {
                rollbackDb.parentFile?.mkdirs()
                targetDb.copyTo(rollbackDb, overwrite = true)
            }
            val targetWal = File("${targetDb.absolutePath}-wal")
            val rollbackWal = File("${rollbackDb.absolutePath}-wal")
            if (targetWal.exists()) {
                rollbackWal.parentFile?.mkdirs()
                targetWal.copyTo(rollbackWal, overwrite = true)
            }
            val targetShm = File("${targetDb.absolutePath}-shm")
            val rollbackShm = File("${rollbackDb.absolutePath}-shm")
            if (targetShm.exists()) {
                rollbackShm.parentFile?.mkdirs()
                targetShm.copyTo(rollbackShm, overwrite = true)
            }
            val rollbackPrefs = File(rollbackDir, PREFS_ENTRY)
            if (targetPrefs.exists()) {
                rollbackPrefs.parentFile?.mkdirs()
                targetPrefs.copyTo(rollbackPrefs, overwrite = true)
            }
            MEDIA_FOLDERS.forEach { folderName ->
                val liveFolder = File(context.filesDir, folderName)
                if (liveFolder.exists() && liveFolder.isDirectory) {
                    val rbFolder = File(rollbackDir, "media/$folderName")
                    liveFolder.copyRecursively(rbFolder, overwrite = true)
                }
            }

            try {
                targetDb.parentFile?.mkdirs()
                targetWal.delete()
                targetShm.delete()
                File("${targetDb.absolutePath}-journal").delete()
                restoredDb.copyTo(targetDb, overwrite = true)

                if (restoredPrefs.exists()) {
                    targetPrefs.parentFile?.mkdirs()
                    restoredPrefs.copyTo(targetPrefs, overwrite = true)
                }

                MEDIA_FOLDERS.forEach { folderName ->
                    val destFolder = File(context.filesDir, folderName)
                    if (destFolder.exists()) {
                        destFolder.deleteRecursively()
                    }
                    val srcFolder = File(stagingDir, "media/$folderName")
                    if (srcFolder.exists() && srcFolder.isDirectory) {
                        destFolder.mkdirs()
                        srcFolder.listFiles()?.forEach { child ->
                            if (child.isFile) {
                                child.copyTo(File(destFolder, child.name), overwrite = true)
                            }
                        }
                    }
                }
                preRestoreTaskIds.forEach { alarmScheduler.cancelTaskAlarm(it) }
                preRestoreSpecialDayIds.forEach { alarmScheduler.cancelSpecialDayReminders(it) }
                if (parsedRestoredPrefs != null) {
                    ThemePrefsCache.saveSync(
                        context = context,
                        mode = parsedRestoredPrefs.themeMode,
                        colorTheme = parsedRestoredPrefs.colorTheme,
                        paperToneMode = parsedRestoredPrefs.paperToneMode,
                        appLockEnabled = parsedRestoredPrefs.appLockEnabled,
                    )
                    AppLocaleManager.syncRestoredLanguage(context, parsedRestoredPrefs.appLanguage.tag)
                }
                LocalBitmapCache.evictAll()
                markAlarmsNeedReschedule(context)
                BackupImportResult(success = true, requiresRestart = true)
            } catch (_: Throwable) {
                // Roll back live DB, prefs, and media folders from rollbackDir
                runCatching {
                    targetWal.delete()
                    targetShm.delete()
                    File("${targetDb.absolutePath}-journal").delete()
                    if (rollbackDb.exists()) {
                        rollbackDb.copyTo(targetDb, overwrite = true)
                    }
                    if (rollbackWal.exists()) {
                        rollbackWal.copyTo(targetWal, overwrite = true)
                    }
                    if (rollbackShm.exists()) {
                        rollbackShm.copyTo(targetShm, overwrite = true)
                    }
                    if (rollbackPrefs.exists()) {
                        rollbackPrefs.copyTo(targetPrefs, overwrite = true)
                    }
                    MEDIA_FOLDERS.forEach { folderName ->
                        val destFolder = File(context.filesDir, folderName)
                        if (destFolder.exists()) destFolder.deleteRecursively()
                        val rbFolder = File(rollbackDir, "media/$folderName")
                        if (rbFolder.exists() && rbFolder.isDirectory) {
                            rbFolder.copyRecursively(destFolder, overwrite = true)
                        }
                    }
                }
                BackupImportResult(success = false, requiresRestart = dbClosed)
            }
        } catch (_: Throwable) {
            BackupImportResult(success = false, requiresRestart = dbClosed)
        } finally {
            stagingDir.deleteRecursively()
            rollbackDir.deleteRecursively()
        }
    }

    internal fun writeMeworiArchive(
        outputStream: OutputStream,
        manifest: MeworiBackupManifest,
        dbFile: File?,
        prefsFile: File?,
        mediaEntries: List<Pair<String, File>>,
    ) {
        BufferedOutputStream(outputStream).use { buffered ->
            buffered.write(MAGIC_HEADER)
            ZipOutputStream(buffered).use { zip ->
                val manifestBytes = json.encodeToString(manifest).toByteArray(Charsets.UTF_8)
                zip.putNextEntry(ZipEntry(MANIFEST_ENTRY))
                zip.write(manifestBytes)
                zip.closeEntry()

                if (dbFile != null && dbFile.exists()) {
                    addFileToZip(zip, dbFile, DB_ENTRY)
                }
                if (prefsFile != null && prefsFile.exists()) {
                    addFileToZip(zip, prefsFile, PREFS_ENTRY)
                }
                mediaEntries.forEach { (entryName, file) ->
                    if (file.isFile) {
                        addFileToZip(zip, file, entryName)
                    }
                }
            }
        }
    }

    internal fun extractAndVerifyArchive(
        inputStream: InputStream,
        stagingDir: File,
    ): Boolean {
        val canonicalStaging = stagingDir.canonicalPath
        PushbackInputStream(BufferedInputStream(inputStream), MAGIC_HEADER.size).use { pushback ->
            val header = ByteArray(MAGIC_HEADER.size)
            val readCount = readFully(pushback, header)
            if (readCount < 4) return false

            val isMeworiFormat = readCount == MAGIC_HEADER.size && header.contentEquals(MAGIC_HEADER)
            val isLegacyZip = header[0] == 'P'.code.toByte() && header[1] == 'K'.code.toByte()

            if (!isMeworiFormat) {
                if (!isLegacyZip) return false
                pushback.unread(header, 0, readCount)
            }

            ZipInputStream(pushback).use { zip ->
                val buffer = ByteArray(8192)
                var entryCount = 0
                var totalExtractedBytes = 0L
                var entry = zip.nextEntry
                while (entry != null) {
                    entryCount += 1
                    if (entryCount > MAX_ARCHIVE_ENTRIES) {
                        throw SecurityException("Archive exceeds maximum entry count")
                    }
                    if (!entry.isDirectory) {
                        val outFile = File(stagingDir, entry.name)
                        if (!outFile.canonicalPath.startsWith(canonicalStaging + File.separator)) {
                            throw SecurityException("Invalid archive entry path")
                        }
                        outFile.parentFile?.mkdirs()
                        FileOutputStream(outFile).use { fos ->
                            while (true) {
                                val read = zip.read(buffer)
                                if (read <= 0) break
                                totalExtractedBytes += read
                                if (totalExtractedBytes > MAX_TOTAL_EXTRACTED_BYTES) {
                                    throw SecurityException("Archive exceeds maximum extracted size")
                                }
                                fos.write(buffer, 0, read)
                            }
                        }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        }

        val restoredDb = File(stagingDir, DB_ENTRY)
        val headerUserVersion = readSqliteUserVersion(restoredDb) ?: return false
        if (headerUserVersion !in 1..CURRENT_DB_SCHEMA_VERSION) {
            return false
        }

        val manifestFile = File(stagingDir, MANIFEST_ENTRY)
        if (manifestFile.exists()) {
            if (manifestFile.length() > MAX_MANIFEST_BYTES) {
                return false
            }
            val manifest = runCatching {
                json.decodeFromString<MeworiBackupManifest>(manifestFile.readText(Charsets.UTF_8))
            }.getOrNull() ?: return false
            if (manifest.formatVersion !in 1..CURRENT_FORMAT_VERSION) {
                return false
            }
            if (manifest.dbSchemaVersion <= 0 || manifest.dbSchemaVersion > CURRENT_DB_SCHEMA_VERSION) {
                return false
            }
            if (manifest.dbSchemaVersion != headerUserVersion) {
                return false
            }
            if (manifest.dbSha256.isNotBlank()) {
                val actualHash = sha256Hex(restoredDb)
                if (!actualHash.equals(manifest.dbSha256, ignoreCase = true)) {
                    return false
                }
            }
        }
        return true
    }

    private const val RESTORE_FLAGS_PREFS = "mewori_restore_flags"
    private const val KEY_RESCHEDULE_ALARMS = "reschedule_alarms_on_start"

    fun markAlarmsNeedReschedule(context: Context) {
        context.getSharedPreferences(RESTORE_FLAGS_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_RESCHEDULE_ALARMS, true)
            .commit()
    }

    fun needsAlarmsReschedule(context: Context): Boolean {
        return context.getSharedPreferences(RESTORE_FLAGS_PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_RESCHEDULE_ALARMS, false)
    }

    fun clearAlarmsNeedReschedule(context: Context) {
        context.getSharedPreferences(RESTORE_FLAGS_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_RESCHEDULE_ALARMS, false)
            .commit()
    }

    fun consumeAlarmsNeedReschedule(context: Context): Boolean {
        val prefs = context.getSharedPreferences(RESTORE_FLAGS_PREFS, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_RESCHEDULE_ALARMS, false)) return false
        prefs.edit().putBoolean(KEY_RESCHEDULE_ALARMS, false).apply()
        return true
    }

    internal suspend fun readRestoredPreferences(prefsFile: File): UserPreferences? = withContext(Dispatchers.IO) {
        runCatching {
            val parsed = FileInputStream(prefsFile).use { input ->
                PreferencesFileSerializer.readFrom(input)
            }
            UserPreferencesDataStore.parsePreferences(parsed)
        }.getOrNull()
    }

    fun restartApp(context: Context) {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: return
        val restartIntent = Intent.makeRestartActivityTask(launchIntent.component)
        context.startActivity(restartIntent)
        Runtime.getRuntime().exit(0)
    }

    private fun collectMediaFiles(filesDir: File): List<Pair<String, File>> {
        val result = mutableListOf<Pair<String, File>>()
        MEDIA_FOLDERS.forEach { folderName ->
            val folder = File(filesDir, folderName)
            if (folder.exists() && folder.isDirectory) {
                folder.listFiles()?.forEach { child ->
                    if (child.isFile) {
                        result += "media/$folderName/${child.name}" to child
                    }
                }
            }
        }
        return result
    }

    internal fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count <= 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun readFully(stream: InputStream, target: ByteArray): Int {
        var total = 0
        while (total < target.size) {
            val read = stream.read(target, total, target.size - total)
            if (read == -1) break
            total += read
        }
        return total
    }

    internal fun readSqliteUserVersion(dbFile: File): Int? {
        if (!dbFile.exists() || dbFile.length() < SQLITE_HEADER_SIZE) return null
        val header = ByteArray(SQLITE_HEADER_SIZE)
        val bytesRead = FileInputStream(dbFile).use { fis -> readFully(fis, header) }
        if (bytesRead < SQLITE_HEADER_SIZE) return null
        for (i in SQLITE_MAGIC.indices) {
            if (header[i] != SQLITE_MAGIC[i]) return null
        }
        val o = SQLITE_USER_VERSION_OFFSET
        return ((header[o].toInt() and 0xFF) shl 24) or
            ((header[o + 1].toInt() and 0xFF) shl 16) or
            ((header[o + 2].toInt() and 0xFF) shl 8) or
            (header[o + 3].toInt() and 0xFF)
    }

    internal fun verifyStagedSqliteDatabase(dbFile: File): Boolean {
        if (readSqliteUserVersion(dbFile) !in 1..CURRENT_DB_SCHEMA_VERSION) {
            return false
        }
        return runCatching {
            val db = SQLiteDatabase.openDatabase(
                dbFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
            )
            try {
                val userVersion = db.rawQuery("PRAGMA user_version", null).use { cursor ->
                    if (cursor.moveToFirst()) cursor.getInt(0) else 0
                }
                if (userVersion !in 1..CURRENT_DB_SCHEMA_VERSION) {
                    return@runCatching false
                }
                val integrityOk = db.rawQuery("PRAGMA integrity_check", null).use { cursor ->
                    cursor.moveToFirst() &&
                        cursor.count == 1 &&
                        cursor.getString(0).equals("ok", ignoreCase = true)
                }
                if (!integrityOk) {
                    return@runCatching false
                }
                db.rawQuery(
                    "SELECT name FROM sqlite_master WHERE type = 'table' AND name = 'daily_pages'",
                    null,
                ).use { cursor ->
                    cursor.moveToFirst()
                }
            } finally {
                db.close()
            }
        }.getOrDefault(false)
    }

    internal fun rebindMediaPath(rawPath: String?, currentFilesDir: File): String? {
        if (rawPath.isNullOrBlank()) return rawPath
        val trimmed = rawPath.trim()
        if (trimmed.startsWith("content://", ignoreCase = true) ||
            trimmed.startsWith("android.resource://", ignoreCase = true)
        ) {
            return rawPath
        }
        val stripped = if (trimmed.startsWith("file://", ignoreCase = true)) {
            trimmed.substring(7)
        } else {
            trimmed
        }
        val normalized = stripped.replace('\\', '/')
        for (folder in MEDIA_FOLDERS) {
            val fileName = when {
                normalized.contains("/$folder/") -> normalized.substringAfterLast("/$folder/")
                normalized.startsWith("media/$folder/") -> normalized.removePrefix("media/$folder/")
                normalized.startsWith("$folder/") -> normalized.removePrefix("$folder/")
                else -> continue
            }
            if (fileName.isBlank() || fileName == "." || fileName == ".." || fileName.contains('/')) {
                return rawPath
            }
            return File(File(currentFilesDir, folder), fileName).absolutePath
        }
        return rawPath
    }

    internal fun rebindRestoredMediaPaths(dbFile: File, currentFilesDir: File): Boolean {
        val succeeded = runCatching {
            val db = SQLiteDatabase.openDatabase(
                dbFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
            )
            try {
                db.beginTransaction()
                try {
                    rebindColumn(db, "daily_pages", "epoch_day", "background_image_uri", currentFilesDir)
                    rebindColumn(db, "media_attachments", "id", "file_path", currentFilesDir)
                    rebindColumn(db, "media_attachments", "id", "thumbnail_path", currentFilesDir)
                    rebindColumn(db, "voice_notes", "id", "file_path", currentFilesDir)
                    rebindColumn(db, "tasks", "id", "sound_uri", currentFilesDir)
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
                db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { cursor ->
                    cursor.moveToFirst()
                }
                true
            } finally {
                db.close()
            }
        }.getOrDefault(false)

        File("${dbFile.absolutePath}-wal").delete()
        File("${dbFile.absolutePath}-shm").delete()
        File("${dbFile.absolutePath}-journal").delete()
        return succeeded
    }

    private fun hasTableColumn(db: SQLiteDatabase, table: String, column: String): Boolean {
        return db.rawQuery("PRAGMA table_info($table)", null).use { cursor ->
            val nameIndex = cursor.getColumnIndex("name")
            var found = false
            while (cursor.moveToNext()) {
                if (nameIndex >= 0 && cursor.getString(nameIndex) == column) {
                    found = true
                    break
                }
            }
            found
        }
    }

    private fun rebindColumn(
        db: SQLiteDatabase,
        table: String,
        idColumn: String,
        pathColumn: String,
        currentFilesDir: File,
    ) {
        if (!hasTableColumn(db, table, idColumn) || !hasTableColumn(db, table, pathColumn)) {
            return
        }
        val pendingUpdates = mutableListOf<Pair<Long, String>>()
        db.rawQuery(
            "SELECT $idColumn, $pathColumn FROM $table WHERE $pathColumn IS NOT NULL AND $pathColumn != ''",
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val rowId = cursor.getLong(0)
                val raw = cursor.getString(1)
                val rebound = rebindMediaPath(raw, currentFilesDir)
                if (rebound != null && rebound != raw) {
                    pendingUpdates += rowId to rebound
                }
            }
        }
        pendingUpdates.forEach { (rowId, rebound) ->
            db.execSQL(
                "UPDATE $table SET $pathColumn = ? WHERE $idColumn = ?",
                arrayOf<Any>(rebound, rowId),
            )
        }
    }

    private fun isValidSqliteHeader(file: File): Boolean {
        if (!file.exists() || file.length() < SQLITE_HEADER_SIZE) return false
        val header = ByteArray(SQLITE_MAGIC.size)
        return FileInputStream(file).use { fis ->
            readFully(fis, header) == SQLITE_MAGIC.size && header.contentEquals(SQLITE_MAGIC)
        }
    }

    private fun addFileToZip(zip: ZipOutputStream, file: File, entryName: String) {
        zip.putNextEntry(ZipEntry(entryName))
        FileInputStream(file).use { input ->
            input.copyTo(zip)
        }
        zip.closeEntry()
    }
}
