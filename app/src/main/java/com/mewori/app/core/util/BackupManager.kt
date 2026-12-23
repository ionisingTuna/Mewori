package com.mewori.app.core.util

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.datastore.preferences.core.PreferencesFileSerializer
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.room.Room
import com.mewori.app.BuildConfig
import com.mewori.app.MainActivity
import com.mewori.app.core.alarm.AlarmScheduler
import com.mewori.app.core.media.VoicePlaybackService
import com.mewori.app.core.media.VoiceRecordingService
import com.mewori.app.data.local.datastore.UserPreferences
import com.mewori.app.data.local.datastore.UserPreferencesDataStore
import com.mewori.app.data.local.db.DatabaseMigrations
import com.mewori.app.data.local.db.MeworiDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.PushbackInputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.AEADBadTagException
import javax.crypto.BadPaddingException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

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

enum class BackupImportError {
    NONE,
    PASSWORD_REQUIRED,
    WRONG_PASSWORD,
    TOO_LARGE,
    INVALID_ARCHIVE,
}

enum class BackupExportError {
    NONE,
    TOO_LARGE,
    INSUFFICIENT_STORAGE,
    PERMISSION_DENIED,
    IO_ERROR,
    FAILED,
}

data class BackupExportResult(
    val success: Boolean,
    val error: BackupExportError = BackupExportError.NONE,
)

data class BackupImportResult(
    val success: Boolean,
    val requiresRestart: Boolean,
    val error: BackupImportError = BackupImportError.NONE,
)

internal class BackupTooLargeException(message: String) : IOException(message)

object BackupManager {

    const val BACKUP_EXTENSION = "mewori"
    const val BACKUP_MIME_TYPE = "application/octet-stream"
    const val FORMAT_VERSION_V1 = 1
    const val FORMAT_VERSION_V2 = 2
    const val CURRENT_FORMAT_VERSION = FORMAT_VERSION_V2
    const val CURRENT_DB_SCHEMA_VERSION = MeworiDatabase.SCHEMA_VERSION
    internal const val CURRENT_ROOM_IDENTITY_HASH = "c856f5a888820766dbf2a815741ab05b"

    internal const val MAX_ARCHIVE_ENTRIES = 5_000
    internal const val MAX_TOTAL_EXTRACTED_BYTES = 1_024L * 1024L * 1024L
    internal const val MAX_MANIFEST_BYTES = 64L * 1024L
    internal const val SQLITE_HEADER_SIZE = 100
    private const val SQLITE_USER_VERSION_OFFSET = 60

    internal const val V2_SALT_BYTES = 16
    internal const val V2_IV_BYTES = 12
    internal const val V2_GCM_TAG_BITS = 128
    internal const val V2_GCM_TAG_BYTES = V2_GCM_TAG_BITS / 8
    internal const val V2_KEY_BITS = 256
    const val MIN_BACKUP_PASSWORD_LENGTH = 8
    internal const val V2_DEFAULT_PBKDF2_ITERATIONS = 600_000
    internal const val V2_MIN_ITERATIONS = 10_000
    internal const val V2_MAX_ITERATIONS = 1_000_000

    fun isValidBackupPassword(password: String): Boolean {
        return password.length >= MIN_BACKUP_PASSWORD_LENGTH
    }
    internal const val V2_DEFAULT_CHUNK_SIZE = 256 * 1024
    internal const val V2_MIN_CHUNK_SIZE = 4 * 1024
    internal const val V2_MAX_CHUNK_SIZE = 4 * 1024 * 1024
    private const val V2_CHUNK_FLAG_MORE: Byte = 0x00
    private const val V2_CHUNK_FLAG_FINAL: Byte = 0x01

    private val activeBackupOperations = java.util.concurrent.atomic.AtomicInteger(0)
    private val restartPending = java.util.concurrent.atomic.AtomicBoolean(false)
    private val operationMutex = Mutex()
    val isOperationInFlight: Boolean
        get() = activeBackupOperations.get() > 0 || restartPending.get()
    val isRestartPending: Boolean
        get() = restartPending.get()

    internal fun resetRestartPendingForTest() {
        restartPending.set(false)
    }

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

    internal val MAGIC_HEADER_V2 = byteArrayOf(
        'M'.code.toByte(),
        'E'.code.toByte(),
        'W'.code.toByte(),
        'O'.code.toByte(),
        'R'.code.toByte(),
        'I'.code.toByte(),
        0x00,
        0x02,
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

    suspend fun isBackupEncrypted(context: Context, sourceUri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val stream = context.contentResolver.openInputStream(sourceUri) ?: return@runCatching false
            stream.use { input ->
                val header = ByteArray(MAGIC_HEADER_V2.size)
                readFully(input, header) == MAGIC_HEADER_V2.size && header.contentEquals(MAGIC_HEADER_V2)
            }
        }.getOrDefault(false)
    }

    fun detectInstalledDatabaseDowngradeVersion(context: Context): Int? {
        val liveDb = context.getDatabasePath(MeworiDatabase.DATABASE_NAME)
        return isDatabaseDowngradeDetected(liveDb)
    }

    internal fun isDatabaseDowngradeDetected(
        dbFile: File,
        supportedSchemaVersion: Int = CURRENT_DB_SCHEMA_VERSION,
    ): Int? {
        val walVersion = readSqliteUserVersionFromWal(File("${dbFile.absolutePath}-wal"))
        val version = walVersion ?: readSqliteUserVersion(dbFile) ?: return null
        return version.takeIf { it > supportedSchemaVersion }
    }

    suspend fun exportEmergencyRawBackup(
        context: Context,
        destinationUri: Uri,
    ): BackupExportResult = withContext(Dispatchers.IO) {
        operationMutex.withLock {
            activeBackupOperations.incrementAndGet()
            val timestamp = System.currentTimeMillis()
            val tempArchiveFile = File(context.cacheDir, "mewori_emergency_export_$timestamp.$BACKUP_EXTENSION")
            val snapshotDbFile = File(context.cacheDir, "mewori_emergency_export_db_$timestamp.db")
            try {
                val liveDb = context.getDatabasePath(MeworiDatabase.DATABASE_NAME)
                if (!liveDb.exists()) {
                    return@withLock BackupExportResult(success = false, error = BackupExportError.FAILED)
                }
                var dbVersion: Int? = null
                val snapshotCreated = runCatching {
                    val sqlDb = SQLiteDatabase.openDatabase(
                        liveDb.absolutePath,
                        null,
                        SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
                    )
                    try {
                        dbVersion = sqlDb.rawQuery("PRAGMA user_version", null).use { cursor ->
                            if (cursor.moveToFirst()) cursor.getInt(0) else null
                        }
                        val vacuumOk = runCatching {
                            val escapedPath = snapshotDbFile.absolutePath.replace("'", "''")
                            sqlDb.execSQL("VACUUM INTO '$escapedPath'")
                            isValidSqliteHeader(snapshotDbFile)
                        }.getOrDefault(false)
                        if (vacuumOk) {
                            true
                        } else {
                            sqlDb.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { cursor ->
                                cursor.moveToFirst()
                            }
                            liveDb.copyTo(snapshotDbFile, overwrite = true)
                            isValidSqliteHeader(snapshotDbFile)
                        }
                    } finally {
                        sqlDb.close()
                    }
                }.getOrDefault(false)

                val dbFileToArchive = if (snapshotCreated) snapshotDbFile else liveDb
                val resolvedVersion = dbVersion
                    ?: readSqliteUserVersion(dbFileToArchive)
                    ?: return@withLock BackupExportResult(success = false, error = BackupExportError.FAILED)
                val prefsFile = File(context.filesDir, PREFS_ENTRY).takeIf { it.exists() }
                val mediaFiles = collectMediaFiles(context.filesDir)
                val manifest = MeworiBackupManifest(
                    formatVersion = FORMAT_VERSION_V1,
                    appVersionName = BuildConfig.VERSION_NAME,
                    appVersionCode = BuildConfig.VERSION_CODE,
                    dbSchemaVersion = resolvedVersion,
                    createdAtMillis = System.currentTimeMillis(),
                    dbSha256 = sha256Hex(dbFileToArchive),
                    mediaCount = mediaFiles.size,
                )
                val manifestBytesSize = json.encodeToString(manifest).toByteArray(Charsets.UTF_8).size.toLong()
                if (exceedsArchiveLimits(manifestBytesSize, dbFileToArchive, prefsFile, mediaFiles)) {
                    return@withLock BackupExportResult(success = false, error = BackupExportError.TOO_LARGE)
                }
                FileOutputStream(tempArchiveFile).use { stream ->
                    writeMeworiArchive(
                        outputStream = stream,
                        manifest = manifest,
                        dbFile = dbFileToArchive,
                        prefsFile = prefsFile,
                        mediaEntries = mediaFiles,
                    )
                }
                if (!verifyStagedExportArchive(tempArchiveFile, encrypted = false)) {
                    return@withLock BackupExportResult(success = false, error = BackupExportError.FAILED)
                }
                val outStream = openTruncatedOutputStream(context, destinationUri)
                    ?: return@withLock BackupExportResult(success = false, error = BackupExportError.IO_ERROR)
                outStream.use { out ->
                    FileInputStream(tempArchiveFile).use { input ->
                        input.copyTo(out)
                    }
                    out.flush()
                }
                BackupExportResult(success = true, error = BackupExportError.NONE)
            } catch (t: Throwable) {
                BackupExportResult(success = false, error = classifyExportFailure(t))
            } finally {
                snapshotDbFile.delete()
                tempArchiveFile.delete()
                activeBackupOperations.decrementAndGet()
            }
        }
    }

    suspend fun exportBackup(
        context: Context,
        database: MeworiDatabase,
        destinationUri: Uri,
        password: String? = null,
    ): Boolean = exportBackupWithResult(context, database, destinationUri, password).success

    suspend fun exportBackupWithResult(
        context: Context,
        database: MeworiDatabase,
        destinationUri: Uri,
        password: String? = null,
    ): BackupExportResult = withContext(Dispatchers.IO) {
        operationMutex.withLock {
            val timestamp = System.currentTimeMillis()
            val tempArchiveFile = File(context.cacheDir, "mewori_export_archive_$timestamp.$BACKUP_EXTENSION")
            try {
                val staged = exportBackupToFileLocked(context, database, tempArchiveFile, password)
                if (!staged.success) {
                    return@withLock staged
                }
                if (!verifyStagedExportArchive(tempArchiveFile, encrypted = !password.isNullOrEmpty())) {
                    return@withLock BackupExportResult(success = false, error = BackupExportError.FAILED)
                }
                val outStream = openTruncatedOutputStream(context, destinationUri)
                    ?: return@withLock BackupExportResult(success = false, error = BackupExportError.IO_ERROR)
                outStream.use { out ->
                    FileInputStream(tempArchiveFile).use { input ->
                        input.copyTo(out)
                    }
                    out.flush()
                }
                BackupExportResult(success = true, error = BackupExportError.NONE)
            } catch (t: Throwable) {
                BackupExportResult(success = false, error = classifyExportFailure(t))
            } finally {
                tempArchiveFile.delete()
            }
        }
    }

    internal suspend fun exportBackupToFile(
        context: Context,
        database: MeworiDatabase,
        destinationFile: File,
        password: String? = null,
    ): BackupExportResult = withContext(Dispatchers.IO) {
        operationMutex.withLock {
            exportBackupToFileLocked(context, database, destinationFile, password)
        }
    }

    internal suspend fun exportBackupWithCallback(
        context: Context,
        database: MeworiDatabase,
        password: String? = null,
        onArchiveReady: suspend (File) -> Boolean,
    ): BackupExportResult = withContext(Dispatchers.IO) {
        operationMutex.withLock {
            val stagedArchive = File(
                context.cacheDir,
                "mewori_staged_cb_${System.currentTimeMillis()}.$BACKUP_EXTENSION",
            )
            activeBackupOperations.incrementAndGet()
            try {
                val result = exportBackupToFileLocked(context, database, stagedArchive, password)
                if (!result.success) {
                    return@withLock result
                }
                val delivered = try {
                    onArchiveReady(stagedArchive)
                } catch (t: Throwable) {
                    return@withLock BackupExportResult(success = false, error = classifyExportFailure(t))
                }
                if (delivered) {
                    result
                } else {
                    BackupExportResult(success = false, error = BackupExportError.IO_ERROR)
                }
            } finally {
                stagedArchive.delete()
                activeBackupOperations.decrementAndGet()
            }
        }
    }

    private fun exportBackupToFileLocked(
        context: Context,
        database: MeworiDatabase,
        destinationFile: File,
        password: String? = null,
    ): BackupExportResult {
        activeBackupOperations.incrementAndGet()
        val timestamp = System.currentTimeMillis()
        val snapshotFile = File(context.cacheDir, "mewori_export_$timestamp.db")
        val tempZipFile = File(context.cacheDir, "mewori_export_zip_$timestamp.zip")
        try {
            return try {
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
                    val liveDb = context.getDatabasePath(MeworiDatabase.DATABASE_NAME)
                    val walFile = File("${liveDb.absolutePath}-wal")
                    val copied = runCatching {
                        var success = false
                        for (attempt in 0 until 2) {
                            // PRAGMA wal_checkpoint(TRUNCATE) must run outside any active transaction.
                            val checkpointOk = sqlDb.query("PRAGMA wal_checkpoint(TRUNCATE)").use { cursor ->
                                cursor.moveToFirst() && cursor.getInt(0) == 0
                            }
                            if (!checkpointOk || !liveDb.exists()) continue

                            var needsRetry = false
                            sqlDb.beginTransaction()
                            try {
                                if (walFile.exists() && walFile.length() > 0L) {
                                    needsRetry = true
                                } else {
                                    liveDb.copyTo(snapshotFile, overwrite = true)
                                }
                            } finally {
                                sqlDb.endTransaction()
                            }
                            if (!needsRetry && verifyStagedSqliteDatabase(snapshotFile)) {
                                success = true
                                break
                            }
                        }
                        success
                    }.getOrDefault(false)
                    if (copied) snapshotFile else null
                }
                if (dbFileToArchive == null || !isValidSqliteHeader(dbFileToArchive)) {
                    return BackupExportResult(success = false, error = BackupExportError.FAILED)
                }

                val prefsFile = File(context.filesDir, PREFS_ENTRY).takeIf { it.exists() }
                val mediaFiles = collectMediaFiles(context.filesDir)
                val dbHash = sha256Hex(dbFileToArchive)
                val hasPassword = !password.isNullOrEmpty()
                if (hasPassword && !isValidBackupPassword(password)) {
                    return BackupExportResult(success = false, error = BackupExportError.FAILED)
                }

                val manifest = MeworiBackupManifest(
                    formatVersion = if (hasPassword) FORMAT_VERSION_V2 else FORMAT_VERSION_V1,
                    appVersionName = BuildConfig.VERSION_NAME,
                    appVersionCode = BuildConfig.VERSION_CODE,
                    dbSchemaVersion = dbVersion,
                    createdAtMillis = System.currentTimeMillis(),
                    dbSha256 = dbHash,
                    mediaCount = mediaFiles.size,
                )

                val manifestBytesSize = json.encodeToString(manifest).toByteArray(Charsets.UTF_8).size.toLong()
                if (exceedsArchiveLimits(manifestBytesSize, dbFileToArchive, prefsFile, mediaFiles)) {
                    return BackupExportResult(success = false, error = BackupExportError.TOO_LARGE)
                }

                destinationFile.parentFile?.mkdirs()
                FileOutputStream(destinationFile).use { stream ->
                    if (!password.isNullOrEmpty()) {
                        writeEncryptedMeworiArchive(
                            outputStream = stream,
                            manifest = manifest,
                            dbFile = dbFileToArchive,
                            prefsFile = prefsFile,
                            mediaEntries = mediaFiles,
                            password = password,
                            scratchZipFile = tempZipFile,
                        )
                    } else {
                        writeMeworiArchive(
                            outputStream = stream,
                            manifest = manifest,
                            dbFile = dbFileToArchive,
                            prefsFile = prefsFile,
                            mediaEntries = mediaFiles,
                        )
                    }
                }
                BackupExportResult(success = true, error = BackupExportError.NONE)
            } catch (_: BackupTooLargeException) {
                destinationFile.delete()
                BackupExportResult(success = false, error = BackupExportError.TOO_LARGE)
            } catch (t: Throwable) {
                destinationFile.delete()
                BackupExportResult(success = false, error = classifyExportFailure(t))
            }
        } finally {
            snapshotFile.delete()
            tempZipFile.delete()
            activeBackupOperations.decrementAndGet()
        }
    }

    internal fun classifyExportFailure(throwable: Throwable): BackupExportError {
        val chain = generateSequence(throwable) { it.cause }
        for (t in chain) {
            if (t is BackupTooLargeException) return BackupExportError.TOO_LARGE
            if (t is SecurityException) return BackupExportError.PERMISSION_DENIED
            if (isInsufficientStorageThrowable(t)) return BackupExportError.INSUFFICIENT_STORAGE
        }
        if (chain.any { it is IOException }) {
            return BackupExportError.IO_ERROR
        }
        return BackupExportError.FAILED
    }

    private fun isInsufficientStorageThrowable(t: Throwable): Boolean {
        val errnoField = runCatching {
            if (t.javaClass.name == "android.system.ErrnoException") {
                t.javaClass.getField("errno").getInt(t)
            } else {
                null
            }
        }.getOrNull()
        if (errnoField != null && (errnoField == 28 || errnoField == 122)) { // ENOSPC / EDQUOT
            return true
        }
        val msg = t.message.orEmpty()
        return msg.contains("ENOSPC", ignoreCase = true) ||
            msg.contains("No space left", ignoreCase = true) ||
            msg.contains("EDQUOT", ignoreCase = true) ||
            msg.contains("Disk quota", ignoreCase = true) ||
            msg.contains("not enough space", ignoreCase = true)
    }

    internal fun verifyStagedExportArchive(archiveFile: File, encrypted: Boolean): Boolean {
        if (!archiveFile.isFile || archiveFile.length() <= MAGIC_HEADER.size) return false
        return runCatching {
            BufferedInputStream(FileInputStream(archiveFile)).use { input ->
                val expectedMagic = if (encrypted) MAGIC_HEADER_V2 else MAGIC_HEADER
                val header = ByteArray(expectedMagic.size)
                if (readFully(input, header) != expectedMagic.size || !header.contentEquals(expectedMagic)) {
                    return@runCatching false
                }
                if (encrypted) {
                    val saltAndIv = ByteArray(V2_SALT_BYTES + V2_IV_BYTES)
                    if (readFully(input, saltAndIv) != saltAndIv.size) return@runCatching false
                    val iterBytes = ByteArray(4)
                    if (readFully(input, iterBytes) != 4) return@runCatching false
                    val iterations = decodeBigEndianInt(iterBytes)
                    if (iterations !in V2_MIN_ITERATIONS..V2_MAX_ITERATIONS) return@runCatching false
                    val chunkSizeBytes = ByteArray(4)
                    if (readFully(input, chunkSizeBytes) != 4) return@runCatching false
                    val chunkSize = decodeBigEndianInt(chunkSizeBytes)
                    if (chunkSize !in V2_MIN_CHUNK_SIZE..V2_MAX_CHUNK_SIZE) return@runCatching false

                    val frameHeader = ByteArray(5)
                    val sink = ByteArray(8192)
                    var sawFinal = false
                    while (true) {
                        if (readFully(input, frameHeader) != frameHeader.size) return@runCatching false
                        val plainLen = decodeBigEndianInt(frameHeader)
                        val flags = frameHeader[4]
                        if (plainLen !in 1..chunkSize ||
                            (flags != V2_CHUNK_FLAG_MORE && flags != V2_CHUNK_FLAG_FINAL)
                        ) {
                            return@runCatching false
                        }
                        var remaining = plainLen.toLong() + V2_GCM_TAG_BYTES
                        while (remaining > 0L) {
                            val toRead = minOf(remaining, sink.size.toLong()).toInt()
                            val read = input.read(sink, 0, toRead)
                            if (read <= 0) return@runCatching false
                            remaining -= read
                        }
                        if (flags == V2_CHUNK_FLAG_FINAL) {
                            sawFinal = true
                            break
                        }
                    }
                    sawFinal && input.read() == -1
                } else {
                    var sawManifest = false
                    var sawDb = false
                    ZipInputStream(input).use { zip ->
                        val sink = ByteArray(8192)
                        var entry = zip.nextEntry
                        while (entry != null) {
                            when (entry.name) {
                                MANIFEST_ENTRY -> sawManifest = true
                                DB_ENTRY -> sawDb = true
                            }
                            while (zip.read(sink) > 0) {
                                // Validate ZIP stream CRC/framing
                            }
                            zip.closeEntry()
                            entry = zip.nextEntry
                        }
                    }
                    sawManifest && sawDb
                }
            }
        }.getOrDefault(false)
    }

    private fun openTruncatedOutputStream(context: Context, uri: Uri): OutputStream? {
        val stream = runCatching { context.contentResolver.openOutputStream(uri, "wt") }.getOrNull()
            ?: context.contentResolver.openOutputStream(uri, "w")
            ?: return null
        if (stream is FileOutputStream) {
            runCatching { stream.channel.truncate(0L) }
        }
        return stream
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
        password: String? = null,
        acknowledgedSyncSignature: String? = null,
        acknowledgedExportedAtMillis: Long? = null,
    ): BackupImportResult = withContext(Dispatchers.IO) {
        operationMutex.withLock {
            importBackupWithResultLocked(
                context = context,
                database = database,
                sourceUri = sourceUri,
                alarmScheduler = alarmScheduler,
                password = password,
                acknowledgedSyncSignature = acknowledgedSyncSignature,
                acknowledgedExportedAtMillis = acknowledgedExportedAtMillis,
            )
        }
    }

    private suspend fun importBackupWithResultLocked(
        context: Context,
        database: MeworiDatabase,
        sourceUri: Uri,
        alarmScheduler: AlarmScheduler,
        password: String?,
        acknowledgedSyncSignature: String?,
        acknowledgedExportedAtMillis: Long?,
    ): BackupImportResult {
        activeBackupOperations.incrementAndGet()
        val timestamp = System.currentTimeMillis()
        val stagingDir = File(context.cacheDir, "mewori_restore_$timestamp")
        val rollbackDir = File(context.cacheDir, "mewori_rollback_$timestamp")
        var dbClosed = false

        return try {
            stagingDir.mkdirs()

            val inStream = context.contentResolver.openInputStream(sourceUri)
                ?: return BackupImportResult(
                    success = false,
                    requiresRestart = false,
                    error = BackupImportError.INVALID_ARCHIVE,
                )

            val extractError = inStream.use { stream ->
                runCatching {
                    extractAndVerifyArchiveWithStatus(stream, stagingDir, password)
                }.getOrDefault(BackupImportError.INVALID_ARCHIVE)
            }
            if (extractError != BackupImportError.NONE) {
                return BackupImportResult(
                    success = false,
                    requiresRestart = false,
                    error = extractError,
                )
            }

            val restoredDb = File(stagingDir, DB_ENTRY)
            if (!verifyStagedSqliteDatabase(restoredDb) || !verifyStagedRoomSchema(context, restoredDb)) {
                return BackupImportResult(
                    success = false,
                    requiresRestart = false,
                    error = BackupImportError.INVALID_ARCHIVE,
                )
            }
            if (!rebindRestoredMediaPaths(restoredDb, context.filesDir)) {
                return BackupImportResult(success = false, requiresRestart = false)
            }
            val restoredPrefs = File(stagingDir, PREFS_ENTRY)
            val parsedRestoredPrefs = if (restoredPrefs.exists()) {
                readRestoredPreferences(restoredPrefs)
                    ?: return BackupImportResult(success = false, requiresRestart = false)
            } else {
                null
            }
            val targetPrefs = File(context.filesDir, PREFS_ENTRY)
            val shouldWriteRestoredPrefs = restoredPrefs.exists() || !acknowledgedSyncSignature.isNullOrBlank()
            if (shouldWriteRestoredPrefs) {
                val mergedOk = mergeLocalAutoBackupPrefs(
                    restoredPrefsFile = restoredPrefs,
                    existingLocalPrefsFile = targetPrefs,
                    acknowledgedSyncSignature = acknowledgedSyncSignature,
                    acknowledgedExportedAtMillis = acknowledgedExportedAtMillis,
                    currentFilesDir = context.filesDir,
                )
                if (!mergedOk) {
                    return BackupImportResult(success = false, requiresRestart = false)
                }
            }
            val preRestoreTaskIds = runCatching {
                database.taskDao().getAll().map { it.id }
            }.getOrDefault(emptyList())
            val preRestoreSpecialDayIds = runCatching {
                database.specialDayDao().getAll().map { it.id }
            }.getOrDefault(emptyList())
            val targetDb = context.getDatabasePath(MeworiDatabase.DATABASE_NAME)

            VoiceRecordingService.stop(context)
            VoicePlaybackService.stop(context)
            runCatching {
                database.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { cursor ->
                    cursor.moveToFirst()
                }
            }
            rollbackDir.mkdirs()
            database.close()
            dbClosed = true
            restartPending.set(true)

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
                        alarmSnoozeMinutes = parsedRestoredPrefs.alarmSnoozeMinutes,
                        showCornerCat = parsedRestoredPrefs.showCornerCat,
                        appIconShowCat = parsedRestoredPrefs.appIconShowCat,
                        cornerCatStickerId = parsedRestoredPrefs.cornerCatStickerId,
                        calendarSystem = parsedRestoredPrefs.calendarSystem,
                        use24HourTime = parsedRestoredPrefs.use24HourTime,
                    )
                    AppIconManager.applyIcon(context, parsedRestoredPrefs.resolvedAppIconVariant)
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
                    } else {
                        targetDb.delete()
                    }
                    if (rollbackWal.exists()) {
                        rollbackWal.copyTo(targetWal, overwrite = true)
                    }
                    if (rollbackShm.exists()) {
                        rollbackShm.copyTo(targetShm, overwrite = true)
                    }
                    if (rollbackPrefs.exists()) {
                        rollbackPrefs.copyTo(targetPrefs, overwrite = true)
                    } else {
                        targetPrefs.delete()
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
            activeBackupOperations.decrementAndGet()
        }
    }

    internal fun exceedsArchiveLimits(
        manifestBytesSize: Long,
        dbFile: File?,
        prefsFile: File?,
        mediaEntries: List<Pair<String, File>>,
        maxTotalBytes: Long = MAX_TOTAL_EXTRACTED_BYTES,
        maxEntries: Int = MAX_ARCHIVE_ENTRIES,
    ): Boolean {
        var entryCount = 1
        if (entryCount > maxEntries || manifestBytesSize > maxTotalBytes) return true
        var totalBytes = manifestBytesSize

        fun addSize(file: File?): Boolean {
            if (file == null || !file.isFile) return false
            entryCount += 1
            if (entryCount > maxEntries) return true
            val size = file.length().coerceAtLeast(0L)
            if (size > maxTotalBytes - totalBytes) return true
            totalBytes += size
            return false
        }

        if (addSize(dbFile)) return true
        if (addSize(prefsFile)) return true
        for ((_, file) in mediaEntries) {
            if (addSize(file)) return true
        }
        return false
    }

    internal fun writeMeworiArchive(
        outputStream: OutputStream,
        manifest: MeworiBackupManifest,
        dbFile: File?,
        prefsFile: File?,
        mediaEntries: List<Pair<String, File>>,
        maxTotalBytes: Long = MAX_TOTAL_EXTRACTED_BYTES,
        maxEntries: Int = MAX_ARCHIVE_ENTRIES,
    ) {
        val manifestBytes = json.encodeToString(manifest).toByteArray(Charsets.UTF_8)
        if (exceedsArchiveLimits(manifestBytes.size.toLong(), dbFile, prefsFile, mediaEntries, maxTotalBytes, maxEntries)) {
            throw BackupTooLargeException("Backup exceeds maximum archive size or entry count")
        }
        BufferedOutputStream(outputStream).use { buffered ->
            buffered.write(MAGIC_HEADER)
            writeZipPayload(buffered, manifestBytes, dbFile, prefsFile, mediaEntries, maxTotalBytes, maxEntries)
        }
    }

    internal fun writeEncryptedMeworiArchive(
        outputStream: OutputStream,
        manifest: MeworiBackupManifest,
        dbFile: File?,
        prefsFile: File?,
        mediaEntries: List<Pair<String, File>>,
        password: String,
        scratchZipFile: File,
        iterations: Int = V2_DEFAULT_PBKDF2_ITERATIONS,
        chunkSize: Int = V2_DEFAULT_CHUNK_SIZE,
        maxTotalBytes: Long = MAX_TOTAL_EXTRACTED_BYTES,
        maxEntries: Int = MAX_ARCHIVE_ENTRIES,
    ) {
        require(isValidBackupPassword(password)) {
            "Backup encryption password must be at least $MIN_BACKUP_PASSWORD_LENGTH characters"
        }
        require(chunkSize in V2_MIN_CHUNK_SIZE..V2_MAX_CHUNK_SIZE) { "Invalid v2 chunk size" }
        val manifestBytes = json.encodeToString(manifest).toByteArray(Charsets.UTF_8)
        if (exceedsArchiveLimits(manifestBytes.size.toLong(), dbFile, prefsFile, mediaEntries, maxTotalBytes, maxEntries)) {
            throw BackupTooLargeException("Backup exceeds maximum archive size or entry count")
        }
        FileOutputStream(scratchZipFile).use { fos ->
            BufferedOutputStream(fos).use { bufferedZip ->
                writeZipPayload(bufferedZip, manifestBytes, dbFile, prefsFile, mediaEntries, maxTotalBytes, maxEntries)
            }
        }
        var remaining = scratchZipFile.length()
        require(remaining > 0L) { "Backup ZIP payload cannot be empty" }

        val secureRandom = SecureRandom()
        val salt = ByteArray(V2_SALT_BYTES).also { secureRandom.nextBytes(it) }
        val baseIv = ByteArray(V2_IV_BYTES).also { secureRandom.nextBytes(it) }
        val header = buildV2Header(salt, baseIv, iterations, chunkSize)
        val keyBytes = deriveAesKeyBytes(password.toCharArray(), salt, iterations)
        val plainBuf = ByteArray(chunkSize)
        try {
            val keySpec = SecretKeySpec(keyBytes, "AES")
            BufferedOutputStream(outputStream).use { buffered ->
                buffered.write(header)
                FileInputStream(scratchZipFile).use { fis ->
                    var chunkIndex = 0L
                    while (remaining > 0L) {
                        val toRead = minOf(remaining, chunkSize.toLong()).toInt()
                        val actuallyRead = readFully(fis, plainBuf, toRead)
                        require(actuallyRead == toRead) { "Unexpected EOF reading backup ZIP payload" }
                        remaining -= toRead
                        val flags = if (remaining == 0L) V2_CHUNK_FLAG_FINAL else V2_CHUNK_FLAG_MORE
                        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
                            init(
                                Cipher.ENCRYPT_MODE,
                                keySpec,
                                GCMParameterSpec(V2_GCM_TAG_BITS, deriveChunkIv(baseIv, chunkIndex)),
                            )
                            updateAAD(buildChunkAad(header, chunkIndex, flags))
                        }
                        val sealed = cipher.doFinal(plainBuf, 0, toRead)
                        buffered.write(encodeBigEndianInt(toRead))
                        buffered.write(flags.toInt())
                        buffered.write(sealed)
                        chunkIndex++
                    }
                }
                buffered.flush()
            }
        } finally {
            keyBytes.fill(0)
            plainBuf.fill(0)
        }
    }

    private fun writeZipPayload(
        outputStream: OutputStream,
        manifestBytes: ByteArray,
        dbFile: File?,
        prefsFile: File?,
        mediaEntries: List<Pair<String, File>>,
        maxTotalBytes: Long,
        maxEntries: Int,
    ) {
        ZipOutputStream(outputStream).use { zip ->
            var entryCount = 1
            var totalBytes = manifestBytes.size.toLong()
            if (entryCount > maxEntries || totalBytes > maxTotalBytes) {
                throw BackupTooLargeException("Backup exceeds maximum archive size or entry count")
            }
            zip.putNextEntry(ZipEntry(MANIFEST_ENTRY))
            zip.write(manifestBytes)
            zip.closeEntry()

            fun writeFile(file: File, entryName: String) {
                entryCount += 1
                if (entryCount > maxEntries) {
                    throw BackupTooLargeException("Backup exceeds maximum entry count")
                }
                val written = addFileToZip(zip, file, entryName, maxTotalBytes - totalBytes)
                totalBytes += written
            }

            if (dbFile != null && dbFile.isFile) {
                writeFile(dbFile, DB_ENTRY)
            }
            if (prefsFile != null && prefsFile.isFile) {
                writeFile(prefsFile, PREFS_ENTRY)
            }
            mediaEntries.forEach { (entryName, file) ->
                if (file.isFile) {
                    writeFile(file, entryName)
                }
            }
            zip.finish()
        }
    }

    internal fun extractAndVerifyArchive(
        inputStream: InputStream,
        stagingDir: File,
        password: String? = null,
    ): Boolean {
        return extractAndVerifyArchiveWithStatus(inputStream, stagingDir, password) == BackupImportError.NONE
    }

    internal fun extractAndVerifyArchiveWithStatus(
        inputStream: InputStream,
        stagingDir: File,
        password: String? = null,
        maxTotalExtractedBytes: Long = MAX_TOTAL_EXTRACTED_BYTES,
        maxArchiveEntries: Int = MAX_ARCHIVE_ENTRIES,
    ): BackupImportError {
        var result = BackupImportError.INVALID_ARCHIVE
        try {
            PushbackInputStream(BufferedInputStream(inputStream), MAGIC_HEADER.size).use { pushback ->
                val header = ByteArray(MAGIC_HEADER.size)
                val readCount = readFully(pushback, header)
                if (readCount < 4) return BackupImportError.INVALID_ARCHIVE

                val isMeworiV2 = readCount == MAGIC_HEADER_V2.size && header.contentEquals(MAGIC_HEADER_V2)
                if (isMeworiV2) {
                    if (password.isNullOrEmpty()) {
                        result = BackupImportError.PASSWORD_REQUIRED
                        return result
                    }
                    val salt = ByteArray(V2_SALT_BYTES)
                    if (readFully(pushback, salt) != V2_SALT_BYTES) return BackupImportError.INVALID_ARCHIVE
                    val baseIv = ByteArray(V2_IV_BYTES)
                    if (readFully(pushback, baseIv) != V2_IV_BYTES) return BackupImportError.INVALID_ARCHIVE
                    val iterBytes = ByteArray(4)
                    if (readFully(pushback, iterBytes) != 4) return BackupImportError.INVALID_ARCHIVE
                    val iterations = decodeBigEndianInt(iterBytes)
                    if (iterations !in V2_MIN_ITERATIONS..V2_MAX_ITERATIONS) {
                        return BackupImportError.INVALID_ARCHIVE
                    }
                    val chunkSizeBytes = ByteArray(4)
                    if (readFully(pushback, chunkSizeBytes) != 4) return BackupImportError.INVALID_ARCHIVE
                    val chunkSize = decodeBigEndianInt(chunkSizeBytes)
                    if (chunkSize !in V2_MIN_CHUNK_SIZE..V2_MAX_CHUNK_SIZE) {
                        return BackupImportError.INVALID_ARCHIVE
                    }
                    val v2Header = buildV2Header(salt, baseIv, iterations, chunkSize)
                    val keyBytes = deriveAesKeyBytes(password.toCharArray(), salt, iterations)
                    try {
                        val decryptStream = V2DecryptingInputStream(
                            source = pushback,
                            keySpec = SecretKeySpec(keyBytes, "AES"),
                            v2Header = v2Header,
                            baseIv = baseIv,
                            chunkSize = chunkSize,
                            maxDecryptedBytes = computeMaxDecryptedPayloadBytes(maxTotalExtractedBytes),
                        )
                        result = decryptStream.use { stream ->
                            val nonClosing = object : FilterInputStream(stream) {
                                override fun close() = Unit
                            }
                            val extractStatus = try {
                                extractZipStreamAndVerify(
                                    zipStreamSource = nonClosing,
                                    stagingDir = stagingDir,
                                    maxTotalExtractedBytes = maxTotalExtractedBytes,
                                    maxArchiveEntries = maxArchiveEntries,
                                )
                            } catch (e: V2DecryptException) {
                                return@use e.error
                            } catch (e: SecurityException) {
                                throw e
                            } catch (_: Throwable) {
                                return@use stream.error ?: BackupImportError.INVALID_ARCHIVE
                            }
                            if (extractStatus != BackupImportError.NONE) {
                                return@use stream.error ?: extractStatus
                            }
                            try {
                                stream.verifyRemainingAndEof()
                                BackupImportError.NONE
                            } catch (e: V2DecryptException) {
                                e.error
                            }
                        }
                        return result
                    } finally {
                        keyBytes.fill(0)
                    }
                }

                val isMeworiV1 = readCount == MAGIC_HEADER.size && header.contentEquals(MAGIC_HEADER)
                val isLegacyZip = header[0] == 'P'.code.toByte() && header[1] == 'K'.code.toByte()
                if (!isMeworiV1) {
                    if (!isLegacyZip) return BackupImportError.INVALID_ARCHIVE
                    pushback.unread(header, 0, readCount)
                }
                result = extractZipStreamAndVerify(
                    zipStreamSource = pushback,
                    stagingDir = stagingDir,
                    maxTotalExtractedBytes = maxTotalExtractedBytes,
                    maxArchiveEntries = maxArchiveEntries,
                )
                return result
            }
        } finally {
            if (result != BackupImportError.NONE) {
                clearDirectoryContents(stagingDir)
            }
        }
    }

    private fun computeMaxDecryptedPayloadBytes(maxTotalExtractedBytes: Long): Long {
        val overhead = minOf(16L * 1024L * 1024L, maxOf(64L * 1024L, maxTotalExtractedBytes / 16L))
        return if (maxTotalExtractedBytes > Long.MAX_VALUE - overhead) {
            Long.MAX_VALUE
        } else {
            maxTotalExtractedBytes + overhead
        }
    }

    private fun clearDirectoryContents(dir: File) {
        dir.listFiles()?.forEach { it.deleteRecursively() }
    }

    private class V2DecryptException(val error: BackupImportError) : IOException(error.name)

    private class V2DecryptingInputStream(
        private val source: InputStream,
        private val keySpec: SecretKeySpec,
        private val v2Header: ByteArray,
        private val baseIv: ByteArray,
        private val chunkSize: Int,
        private val maxDecryptedBytes: Long,
    ) : InputStream() {
        private val frameHeader = ByteArray(5)
        private var chunkIndex = 0L
        private var totalDecrypted = 0L
        private var currentChunk: ByteArray? = null
        private var currentOffset = 0
        private var reachedFinalChunk = false
        var error: BackupImportError? = null
            private set

        private fun fail(err: BackupImportError): Nothing {
            error = err
            throw V2DecryptException(err)
        }

        private fun ensureChunkLoaded(): Boolean {
            val existing = currentChunk
            if (existing != null && currentOffset < existing.size) {
                return true
            }
            if (existing != null) {
                existing.fill(0)
                currentChunk = null
                currentOffset = 0
            }
            if (reachedFinalChunk) {
                return false
            }
            if (readFully(source, frameHeader) != frameHeader.size) {
                fail(BackupImportError.INVALID_ARCHIVE)
            }
            val plainLen = decodeBigEndianInt(frameHeader)
            val flags = frameHeader[4]
            if (plainLen !in 1..chunkSize ||
                (flags != V2_CHUNK_FLAG_MORE && flags != V2_CHUNK_FLAG_FINAL)
            ) {
                fail(BackupImportError.INVALID_ARCHIVE)
            }
            if (plainLen.toLong() > maxDecryptedBytes - totalDecrypted) {
                fail(BackupImportError.TOO_LARGE)
            }
            val cipherBuf = ByteArray(plainLen + V2_GCM_TAG_BYTES)
            if (readFully(source, cipherBuf) != cipherBuf.size) {
                fail(BackupImportError.INVALID_ARCHIVE)
            }
            val plainChunk = try {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
                    init(
                        Cipher.DECRYPT_MODE,
                        keySpec,
                        GCMParameterSpec(V2_GCM_TAG_BITS, deriveChunkIv(baseIv, chunkIndex)),
                    )
                    updateAAD(buildChunkAad(v2Header, chunkIndex, flags))
                }
                cipher.doFinal(cipherBuf)
            } catch (_: AEADBadTagException) {
                fail(if (chunkIndex == 0L) BackupImportError.WRONG_PASSWORD else BackupImportError.INVALID_ARCHIVE)
            } catch (_: BadPaddingException) {
                fail(if (chunkIndex == 0L) BackupImportError.WRONG_PASSWORD else BackupImportError.INVALID_ARCHIVE)
            }
            if (plainChunk.size != plainLen) {
                plainChunk.fill(0)
                fail(BackupImportError.INVALID_ARCHIVE)
            }
            totalDecrypted += plainChunk.size
            if (flags == V2_CHUNK_FLAG_FINAL) {
                if (source.read() != -1) {
                    plainChunk.fill(0)
                    fail(BackupImportError.INVALID_ARCHIVE)
                }
                reachedFinalChunk = true
            }
            chunkIndex++
            currentChunk = plainChunk
            currentOffset = 0
            return true
        }

        override fun read(): Int {
            val single = ByteArray(1)
            val count = read(single, 0, 1)
            return if (count == -1) -1 else (single[0].toInt() and 0xFF)
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            if (!ensureChunkLoaded()) return -1
            val chunk = currentChunk ?: return -1
            val available = chunk.size - currentOffset
            val toCopy = minOf(len, available)
            System.arraycopy(chunk, currentOffset, b, off, toCopy)
            currentOffset += toCopy
            if (currentOffset >= chunk.size) {
                chunk.fill(0)
                currentChunk = null
                currentOffset = 0
            }
            return toCopy
        }

        fun verifyRemainingAndEof() {
            val sink = ByteArray(8192)
            while (read(sink, 0, sink.size) != -1) {
                // Drain remaining chunks (e.g. ZIP central directory) to authenticate every chunk and EOF
            }
            if (!reachedFinalChunk) {
                fail(BackupImportError.INVALID_ARCHIVE)
            }
        }

        override fun close() {
            currentChunk?.fill(0)
            currentChunk = null
            currentOffset = 0
        }
    }

    private fun extractZipStreamAndVerify(
        zipStreamSource: InputStream,
        stagingDir: File,
        maxTotalExtractedBytes: Long = MAX_TOTAL_EXTRACTED_BYTES,
        maxArchiveEntries: Int = MAX_ARCHIVE_ENTRIES,
    ): BackupImportError {
        val canonicalStaging = stagingDir.canonicalPath
        ZipInputStream(zipStreamSource).use { zip ->
            val buffer = ByteArray(8192)
            var entryCount = 0
            var totalExtractedBytes = 0L
            var entry = zip.nextEntry
            while (entry != null) {
                entryCount += 1
                if (entryCount > maxArchiveEntries) {
                    return BackupImportError.TOO_LARGE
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
                            if (read.toLong() > maxTotalExtractedBytes - totalExtractedBytes) {
                                return BackupImportError.TOO_LARGE
                            }
                            totalExtractedBytes += read
                            fos.write(buffer, 0, read)
                        }
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }

        val restoredDb = File(stagingDir, DB_ENTRY)
        val headerUserVersion = readSqliteUserVersion(restoredDb) ?: return BackupImportError.INVALID_ARCHIVE
        if (headerUserVersion !in 1..CURRENT_DB_SCHEMA_VERSION) {
            return BackupImportError.INVALID_ARCHIVE
        }

        val manifestFile = File(stagingDir, MANIFEST_ENTRY)
        if (manifestFile.exists()) {
            if (manifestFile.length() > MAX_MANIFEST_BYTES) {
                return BackupImportError.INVALID_ARCHIVE
            }
            val manifest = runCatching {
                json.decodeFromString<MeworiBackupManifest>(manifestFile.readText(Charsets.UTF_8))
            }.getOrNull() ?: return BackupImportError.INVALID_ARCHIVE
            if (manifest.formatVersion !in 1..CURRENT_FORMAT_VERSION) {
                return BackupImportError.INVALID_ARCHIVE
            }
            if (manifest.dbSchemaVersion <= 0 || manifest.dbSchemaVersion > CURRENT_DB_SCHEMA_VERSION) {
                return BackupImportError.INVALID_ARCHIVE
            }
            if (manifest.dbSchemaVersion != headerUserVersion) {
                return BackupImportError.INVALID_ARCHIVE
            }
            if (manifest.dbSha256.isNotBlank()) {
                val actualHash = sha256Hex(restoredDb)
                if (!actualHash.equals(manifest.dbSha256, ignoreCase = true)) {
                    return BackupImportError.INVALID_ARCHIVE
                }
            }
        }
        return BackupImportError.NONE
    }

    private fun deriveAesKeyBytes(
        passwordChars: CharArray,
        salt: ByteArray,
        iterations: Int,
    ): ByteArray {
        val spec = PBEKeySpec(passwordChars, salt, iterations, V2_KEY_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            passwordChars.fill('\u0000')
        }
    }

    private fun buildV2Header(
        salt: ByteArray,
        iv: ByteArray,
        iterations: Int,
        chunkSize: Int,
    ): ByteArray {
        return MAGIC_HEADER_V2 + salt + iv + encodeBigEndianInt(iterations) + encodeBigEndianInt(chunkSize)
    }

    private fun deriveChunkIv(baseIv: ByteArray, chunkIndex: Long): ByteArray {
        val derived = baseIv.copyOf()
        val counter = encodeBigEndianLong(chunkIndex)
        for (i in counter.indices) {
            derived[4 + i] = (derived[4 + i].toInt() xor counter[i].toInt()).toByte()
        }
        return derived
    }

    private fun buildChunkAad(v2Header: ByteArray, chunkIndex: Long, flags: Byte): ByteArray {
        return v2Header + encodeBigEndianLong(chunkIndex) + byteArrayOf(flags)
    }

    private fun encodeBigEndianInt(value: Int): ByteArray {
        return byteArrayOf(
            ((value ushr 24) and 0xFF).toByte(),
            ((value ushr 16) and 0xFF).toByte(),
            ((value ushr 8) and 0xFF).toByte(),
            (value and 0xFF).toByte(),
        )
    }

    private fun encodeBigEndianLong(value: Long): ByteArray {
        return byteArrayOf(
            ((value ushr 56) and 0xFF).toByte(),
            ((value ushr 48) and 0xFF).toByte(),
            ((value ushr 40) and 0xFF).toByte(),
            ((value ushr 32) and 0xFF).toByte(),
            ((value ushr 24) and 0xFF).toByte(),
            ((value ushr 16) and 0xFF).toByte(),
            ((value ushr 8) and 0xFF).toByte(),
            (value and 0xFF).toByte(),
        )
    }

    private fun decodeBigEndianInt(bytes: ByteArray): Int {
        return ((bytes[0].toInt() and 0xFF) shl 24) or
            ((bytes[1].toInt() and 0xFF) shl 16) or
            ((bytes[2].toInt() and 0xFF) shl 8) or
            (bytes[3].toInt() and 0xFF)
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

    internal suspend fun mergeLocalAutoBackupPrefs(
        restoredPrefsFile: File,
        existingLocalPrefsFile: File,
        acknowledgedSyncSignature: String? = null,
        acknowledgedExportedAtMillis: Long? = null,
        currentFilesDir: File? = null,
    ): Boolean = withContext(Dispatchers.IO) {
        val tempFile = File(restoredPrefsFile.parentFile, "${restoredPrefsFile.name}.merge.tmp")
        try {
            val existing = if (existingLocalPrefsFile.exists()) {
                runCatching {
                    FileInputStream(existingLocalPrefsFile).use { PreferencesFileSerializer.readFrom(it) }
                }.getOrNull()
            } else {
                null
            }
            val restored = if (restoredPrefsFile.exists()) {
                FileInputStream(restoredPrefsFile).use { PreferencesFileSerializer.readFrom(it) }
            } else {
                existing ?: androidx.datastore.preferences.core.emptyPreferences()
            }
            val folderKey = stringPreferencesKey("auto_backup_folder_uri")
            val enabledKey = booleanPreferencesKey("auto_backup_enabled")
            val lastExportedKey = longPreferencesKey("auto_backup_last_exported_at_millis")
            val lastSigKey = stringPreferencesKey("auto_backup_last_sync_signature")

            val merged = restored.toMutablePreferences()
            val localFolder = existing?.get(folderKey)
            if (!localFolder.isNullOrBlank()) {
                merged[folderKey] = localFolder
            } else {
                merged.remove(folderKey)
            }
            val localEnabled = existing?.get(enabledKey) ?: false
            merged[enabledKey] = localEnabled && !localFolder.isNullOrBlank()

            val effectiveExportedAt = maxOf(
                acknowledgedExportedAtMillis ?: 0L,
                existing?.get(lastExportedKey) ?: 0L,
                System.currentTimeMillis(),
            )
            if (acknowledgedSyncSignature != null || existing?.get(lastExportedKey) != null) {
                merged[lastExportedKey] = effectiveExportedAt
            } else {
                merged.remove(lastExportedKey)
            }

            val effectiveSig = acknowledgedSyncSignature?.takeIf { it.isNotBlank() }
                ?: existing?.get(lastSigKey)?.takeIf { it.isNotBlank() }
            if (effectiveSig != null) {
                merged[lastSigKey] = effectiveSig
            } else {
                merged.remove(lastSigKey)
            }

            if (currentFilesDir != null) {
                val defaultSoundUriKey = stringPreferencesKey("default_alarm_sound_uri")
                val defaultSoundTitleKey = stringPreferencesKey("default_alarm_sound_title")
                val rawDefaultSound = merged[defaultSoundUriKey]
                if (!rawDefaultSound.isNullOrBlank()) {
                    val rebound = rebindMediaPath(rawDefaultSound, currentFilesDir)
                    if (rebound != null) {
                        merged[defaultSoundUriKey] = rebound
                    } else {
                        merged.remove(defaultSoundUriKey)
                        merged.remove(defaultSoundTitleKey)
                    }
                }
            }

            restoredPrefsFile.parentFile?.mkdirs()
            FileOutputStream(tempFile).use { output ->
                PreferencesFileSerializer.writeTo(merged.toPreferences(), output)
                output.fd.sync()
            }
            if (!tempFile.renameTo(restoredPrefsFile)) {
                tempFile.copyTo(restoredPrefsFile, overwrite = true)
                tempFile.delete()
            }
            true
        } catch (_: Throwable) {
            tempFile.delete()
            false
        }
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
        val targetComponent = context.packageManager
            .getLaunchIntentForPackage(context.packageName)
            ?.component
            ?: ComponentName(context, MainActivity::class.java)
        val restartIntent = Intent.makeRestartActivityTask(targetComponent)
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

    private fun readFully(stream: InputStream, target: ByteArray, length: Int = target.size): Int {
        var total = 0
        while (total < length) {
            val read = stream.read(target, total, length - total)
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
        return readSqliteUserVersionFromHeaderBytes(header)
    }

    private fun readSqliteUserVersionFromHeaderBytes(header: ByteArray): Int? {
        if (header.size < SQLITE_HEADER_SIZE) return null
        for (i in SQLITE_MAGIC.indices) {
            if (header[i] != SQLITE_MAGIC[i]) return null
        }
        val o = SQLITE_USER_VERSION_OFFSET
        return ((header[o].toInt() and 0xFF) shl 24) or
            ((header[o + 1].toInt() and 0xFF) shl 16) or
            ((header[o + 2].toInt() and 0xFF) shl 8) or
            (header[o + 3].toInt() and 0xFF)
    }

    internal fun readSqliteUserVersionFromWal(walFile: File): Int? {
        if (!walFile.exists() || walFile.length() < 32L) return null
        return runCatching {
            FileInputStream(walFile).use { fis ->
                val walHeader = ByteArray(32)
                if (readFully(fis, walHeader) < 32) return@use null
                val magic = readBigEndianInt(walHeader, 0)
                val bigEndianChecksum = when (magic) {
                    0x377F0682 -> false
                    0x377F0683 -> true
                    else -> return@use null
                }
                val formatVersion = readBigEndianInt(walHeader, 4)
                if (formatVersion != 3_007_000) return@use null
                val pageSize = readBigEndianInt(walHeader, 8)
                if (pageSize < 512 || pageSize > 65_536 || (pageSize and (pageSize - 1)) != 0) {
                    return@use null
                }
                val salt1 = readBigEndianInt(walHeader, 16)
                val salt2 = readBigEndianInt(walHeader, 20)
                val expectedHeaderS0 = readBigEndianInt(walHeader, 24)
                val expectedHeaderS1 = readBigEndianInt(walHeader, 28)
                val headerCheck = walChecksum(walHeader, 0, 24, 0, 0, bigEndianChecksum)
                if (headerCheck.first != expectedHeaderS0 || headerCheck.second != expectedHeaderS1) {
                    return@use null
                }

                var s0 = headerCheck.first
                var s1 = headerCheck.second
                val frameHeader = ByteArray(24)
                val pageBuf = ByteArray(pageSize)
                var pendingPage1Version: Int? = null
                var committedPage1Version: Int? = null

                while (true) {
                    if (readFully(fis, frameHeader) < 24) break
                    if (readFully(fis, pageBuf) < pageSize) break
                    val frameSalt1 = readBigEndianInt(frameHeader, 8)
                    val frameSalt2 = readBigEndianInt(frameHeader, 12)
                    if (frameSalt1 != salt1 || frameSalt2 != salt2) break

                    val afterHeader = walChecksum(frameHeader, 0, 8, s0, s1, bigEndianChecksum)
                    val afterPage = walChecksum(pageBuf, 0, pageSize, afterHeader.first, afterHeader.second, bigEndianChecksum)
                    val expectedS0 = readBigEndianInt(frameHeader, 16)
                    val expectedS1 = readBigEndianInt(frameHeader, 20)
                    if (afterPage.first != expectedS0 || afterPage.second != expectedS1) break
                    s0 = afterPage.first
                    s1 = afterPage.second

                    val pageNumber = readBigEndianInt(frameHeader, 0)
                    val dbSizeAfterCommit = readBigEndianInt(frameHeader, 4)
                    if (pageNumber == 1) {
                        readSqliteUserVersionFromHeaderBytes(pageBuf)?.let { pendingPage1Version = it }
                    }
                    if (dbSizeAfterCommit > 0) {
                        if (pendingPage1Version != null) {
                            committedPage1Version = pendingPage1Version
                        }
                        pendingPage1Version = null
                    }
                }
                committedPage1Version
            }
        }.getOrNull()
    }

    private fun readBigEndianInt(bytes: ByteArray, offset: Int): Int {
        return ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)
    }

    private fun readLittleEndianInt(bytes: ByteArray, offset: Int): Int {
        return (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)
    }

    internal fun walChecksum(
        data: ByteArray,
        offset: Int,
        length: Int,
        initS0: Int,
        initS1: Int,
        bigEndian: Boolean,
    ): Pair<Int, Int> {
        var s0 = initS0
        var s1 = initS1
        var i = offset
        val end = offset + length
        while (i + 8 <= end) {
            val x0 = if (bigEndian) readBigEndianInt(data, i) else readLittleEndianInt(data, i)
            val x1 = if (bigEndian) readBigEndianInt(data, i + 4) else readLittleEndianInt(data, i + 4)
            s0 += x0 + s1
            s1 += x1 + s0
            i += 8
        }
        return s0 to s1
    }

    internal fun isExpectedRoomIdentityHash(userVersion: Int, identityHash: String?): Boolean {
        if (userVersion !in 1..CURRENT_DB_SCHEMA_VERSION) return false
        if (identityHash.isNullOrBlank()) return false
        return if (userVersion == CURRENT_DB_SCHEMA_VERSION) {
            identityHash.equals(CURRENT_ROOM_IDENTITY_HASH, ignoreCase = true)
        } else {
            // Older versions are validated by running Room migrations in verifyStagedRoomSchema
            true
        }
    }

    internal fun verifyStagedRoomSchema(context: Context, stagedDbFile: File): Boolean {
        val probeDbName = "mewori_restore_probe_${System.currentTimeMillis()}.db"
        val probeDbFile = context.getDatabasePath(probeDbName)
        return try {
            probeDbFile.parentFile?.mkdirs()
            stagedDbFile.copyTo(probeDbFile, overwrite = true)
            val probeDb = Room.databaseBuilder(
                context.applicationContext,
                MeworiDatabase::class.java,
                probeDbName,
            )
                .addMigrations(*DatabaseMigrations.ALL_MIGRATIONS)
                .build()
            try {
                probeDb.openHelper.readableDatabase
                    .query("SELECT COUNT(*) FROM daily_pages")
                    .use { cursor -> cursor.moveToFirst() }
            } finally {
                probeDb.close()
            }
        } catch (_: Throwable) {
            false
        } finally {
            probeDbFile.delete()
            File("${probeDbFile.absolutePath}-wal").delete()
            File("${probeDbFile.absolutePath}-shm").delete()
            File("${probeDbFile.absolutePath}-journal").delete()
        }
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
                val hasDailyPages = db.rawQuery(
                    "SELECT name FROM sqlite_master WHERE type = 'table' AND name = 'daily_pages'",
                    null,
                ).use { cursor ->
                    cursor.moveToFirst()
                }
                if (!hasDailyPages) {
                    return@runCatching false
                }
                val hasRoomMaster = db.rawQuery(
                    "SELECT name FROM sqlite_master WHERE type = 'table' AND name = 'room_master_table'",
                    null,
                ).use { cursor ->
                    cursor.moveToFirst()
                }
                if (!hasRoomMaster) {
                    return@runCatching false
                }
                val identityHash = db.rawQuery(
                    "SELECT identity_hash FROM room_master_table WHERE id = 42 LIMIT 1",
                    null,
                ).use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
                isExpectedRoomIdentityHash(userVersion, identityHash)
            } finally {
                db.close()
            }
        }.getOrDefault(false)
    }

    internal fun rebindMediaPath(rawPath: String?, currentFilesDir: File): String? {
        if (rawPath.isNullOrBlank()) return null
        val trimmed = rawPath.trim()
        if (trimmed.contains('\u0000')) return null
        if (trimmed.startsWith("content://", ignoreCase = true) ||
            trimmed.startsWith("android.resource://", ignoreCase = true)
        ) {
            return trimmed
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
                return null
            }
            val folderDir = File(currentFilesDir, folder)
            val targetFile = File(folderDir, fileName)
            val isContained = runCatching {
                val canonicalFolder = folderDir.canonicalPath + File.separator
                targetFile.canonicalPath.startsWith(canonicalFolder)
            }.getOrDefault(false)
            if (!isContained) {
                return null
            }
            return targetFile.absolutePath
        }
        return null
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
                    rebindColumn(db, "daily_pages", "epoch_day", "background_image_uri", currentFilesDir, deleteRowOnInvalid = false)
                    rebindColumn(db, "media_attachments", "id", "file_path", currentFilesDir, deleteRowOnInvalid = true)
                    rebindColumn(db, "media_attachments", "id", "thumbnail_path", currentFilesDir, deleteRowOnInvalid = false)
                    rebindColumn(db, "voice_notes", "id", "file_path", currentFilesDir, deleteRowOnInvalid = true)
                    rebindColumn(db, "tasks", "id", "sound_uri", currentFilesDir, deleteRowOnInvalid = false)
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
        deleteRowOnInvalid: Boolean,
    ) {
        if (!hasTableColumn(db, table, idColumn) || !hasTableColumn(db, table, pathColumn)) {
            return
        }
        val pendingUpdates = mutableListOf<Pair<Long, String>>()
        val invalidRowIds = mutableListOf<Long>()
        db.rawQuery(
            "SELECT $idColumn, $pathColumn FROM $table WHERE $pathColumn IS NOT NULL AND $pathColumn != ''",
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val rowId = cursor.getLong(0)
                val raw = cursor.getString(1)
                val rebound = rebindMediaPath(raw, currentFilesDir)
                if (rebound == null) {
                    invalidRowIds += rowId
                } else if (rebound != raw) {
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
        invalidRowIds.forEach { rowId ->
            if (deleteRowOnInvalid) {
                db.execSQL(
                    "DELETE FROM $table WHERE $idColumn = ?",
                    arrayOf<Any>(rowId),
                )
            } else {
                db.execSQL(
                    "UPDATE $table SET $pathColumn = NULL WHERE $idColumn = ?",
                    arrayOf<Any>(rowId),
                )
            }
        }
    }

    private fun isValidSqliteHeader(file: File): Boolean {
        if (!file.exists() || file.length() < SQLITE_HEADER_SIZE) return false
        val header = ByteArray(SQLITE_MAGIC.size)
        return FileInputStream(file).use { fis ->
            readFully(fis, header) == SQLITE_MAGIC.size && header.contentEquals(SQLITE_MAGIC)
        }
    }

    private fun addFileToZip(
        zip: ZipOutputStream,
        file: File,
        entryName: String,
        maxBytesRemaining: Long,
    ): Long {
        zip.putNextEntry(ZipEntry(entryName))
        var copied = 0L
        FileInputStream(file).use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                if (read.toLong() > maxBytesRemaining - copied) {
                    throw BackupTooLargeException("Backup exceeds maximum archive size")
                }
                zip.write(buffer, 0, read)
                copied += read
            }
        }
        zip.closeEntry()
        return copied
    }
}
