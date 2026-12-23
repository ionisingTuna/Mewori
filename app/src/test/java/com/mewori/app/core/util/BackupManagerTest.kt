package com.mewori.app.core.util

import androidx.datastore.preferences.core.PreferencesFileSerializer
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.mewori.app.data.local.datastore.AppColorTheme
import com.mewori.app.data.local.datastore.AppLanguage
import com.mewori.app.data.local.datastore.PaperToneMode
import com.mewori.app.data.local.datastore.ThemeMode
import com.mewori.app.data.local.db.MeworiDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BackupManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun createFakeSqliteDb(
        name: String = "mewori.db",
        schemaVersion: Int = BackupManager.CURRENT_DB_SCHEMA_VERSION,
    ): File {
        val db = tempFolder.newFile(name)
        val header = ByteArray(BackupManager.SQLITE_HEADER_SIZE)
        val magic = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
        System.arraycopy(magic, 0, header, 0, magic.size)
        header[60] = ((schemaVersion ushr 24) and 0xFF).toByte()
        header[61] = ((schemaVersion ushr 16) and 0xFF).toByte()
        header[62] = ((schemaVersion ushr 8) and 0xFF).toByte()
        header[63] = (schemaVersion and 0xFF).toByte()
        val payload = "dummy-mewori-db-payload-12345".toByteArray(Charsets.US_ASCII)
        db.writeBytes(header + payload)
        return db
    }

    @Test
    fun meworiArchive_roundTrip_writesMagicHeaderManifestAndVerifiesSha256() {
        val db = createFakeSqliteDb(schemaVersion = 14)
        val photo = tempFolder.newFile("sample.jpg").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        val manifest = MeworiBackupManifest(
            formatVersion = 1,
            appVersionName = "0.4.1",
            appVersionCode = 23,
            dbSchemaVersion = 14,
            dbSha256 = BackupManager.sha256Hex(db),
            mediaCount = 1,
        )

        val out = ByteArrayOutputStream()
        BackupManager.writeMeworiArchive(
            outputStream = out,
            manifest = manifest,
            dbFile = db,
            prefsFile = null,
            mediaEntries = listOf("media/note_media/sample.jpg" to photo),
        )
        val bytes = out.toByteArray()
        assertTrue(bytes.take(BackupManager.MAGIC_HEADER.size).toByteArray().contentEquals(BackupManager.MAGIC_HEADER))

        val staging = tempFolder.newFolder("extract_ok")
        assertTrue(BackupManager.extractAndVerifyArchive(ByteArrayInputStream(bytes), staging))
        assertEquals(db.readBytes().toList(), File(staging, BackupManager.DB_ENTRY).readBytes().toList())
        assertEquals(photo.readBytes().toList(), File(staging, "media/note_media/sample.jpg").readBytes().toList())
    }

    @Test
    fun meworiArchive_rejectsTamperedDbHash() {
        val db = createFakeSqliteDb("tampered.db")
        val badManifest = MeworiBackupManifest(
            dbSha256 = "0000000000000000000000000000000000000000000000000000000000000000",
        )
        val out = ByteArrayOutputStream()
        BackupManager.writeMeworiArchive(out, badManifest, db, null, emptyList())

        val staging = tempFolder.newFolder("extract_bad_hash")
        assertFalse(BackupManager.extractAndVerifyArchive(ByteArrayInputStream(out.toByteArray()), staging))
    }

    @Test
    fun legacyZipBackup_importsBackwardsCompatibly() {
        val db = createFakeSqliteDb("legacy.db")
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(BackupManager.DB_ENTRY))
            zip.write(db.readBytes())
            zip.closeEntry()
        }

        val staging = tempFolder.newFolder("extract_legacy")
        assertTrue(BackupManager.extractAndVerifyArchive(ByteArrayInputStream(out.toByteArray()), staging))
        assertEquals(db.readBytes().toList(), File(staging, BackupManager.DB_ENTRY).readBytes().toList())
    }

    @Test
    fun unknownBinaryFile_isRejectedCleanly() {
        val staging = tempFolder.newFolder("extract_invalid")
        val garbage = ByteArrayInputStream("NOT_A_MEWORI_OR_ZIP_FILE".toByteArray())
        assertFalse(BackupManager.extractAndVerifyArchive(garbage, staging))
    }

    @Test(expected = SecurityException::class)
    fun zipSlipPathTraversal_isBlocked() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("../../evil.txt"))
            zip.write("malicious".toByteArray())
            zip.closeEntry()
        }
        val staging = tempFolder.newFolder("extract_zipslip")
        BackupManager.extractAndVerifyArchive(ByteArrayInputStream(out.toByteArray()), staging)
    }

    @Test
    fun futureDbSchemaVersion_isRejected() {
        val db = createFakeSqliteDb("future.db")
        val futureManifest = MeworiBackupManifest(
            formatVersion = BackupManager.CURRENT_FORMAT_VERSION,
            dbSchemaVersion = BackupManager.CURRENT_DB_SCHEMA_VERSION + 1,
            dbSha256 = BackupManager.sha256Hex(db),
        )
        val out = ByteArrayOutputStream()
        BackupManager.writeMeworiArchive(out, futureManifest, db, null, emptyList())

        val staging = tempFolder.newFolder("extract_future_schema")
        assertFalse(BackupManager.extractAndVerifyArchive(ByteArrayInputStream(out.toByteArray()), staging))
    }

    @Test
    fun unsupportedFormatVersion_isRejected() {
        val db = createFakeSqliteDb("future_fmt.db")
        val futureManifest = MeworiBackupManifest(
            formatVersion = BackupManager.CURRENT_FORMAT_VERSION + 1,
            dbSchemaVersion = BackupManager.CURRENT_DB_SCHEMA_VERSION,
            dbSha256 = BackupManager.sha256Hex(db),
        )
        val out = ByteArrayOutputStream()
        BackupManager.writeMeworiArchive(out, futureManifest, db, null, emptyList())

        val staging = tempFolder.newFolder("extract_future_fmt")
        assertFalse(BackupManager.extractAndVerifyArchive(ByteArrayInputStream(out.toByteArray()), staging))
    }

    @Test
    fun oversizedManifest_isRejected() {
        val db = createFakeSqliteDb("big_manifest.db")
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(BackupManager.DB_ENTRY))
            zip.write(db.readBytes())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry(BackupManager.MANIFEST_ENTRY))
            val padding = "x".repeat((BackupManager.MAX_MANIFEST_BYTES + 1024).toInt())
            zip.write("""{"appVersionName":"$padding"}""".toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        val staging = tempFolder.newFolder("extract_big_manifest")
        assertFalse(BackupManager.extractAndVerifyArchive(ByteArrayInputStream(out.toByteArray()), staging))
    }

    @Test
    fun sqliteHeaderUserVersionZero_isRejected() {
        val db = createFakeSqliteDb("uninitialized.db", schemaVersion = 0)
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(BackupManager.DB_ENTRY))
            zip.write(db.readBytes())
            zip.closeEntry()
        }
        val staging = tempFolder.newFolder("extract_zero_version")
        assertFalse(BackupManager.extractAndVerifyArchive(ByteArrayInputStream(out.toByteArray()), staging))
    }

    @Test
    fun legacyZipWithFutureSqliteUserVersion_isRejected() {
        val db = createFakeSqliteDb("legacy_future.db", schemaVersion = BackupManager.CURRENT_DB_SCHEMA_VERSION + 1)
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(BackupManager.DB_ENTRY))
            zip.write(db.readBytes())
            zip.closeEntry()
        }
        val staging = tempFolder.newFolder("extract_legacy_future")
        assertFalse(BackupManager.extractAndVerifyArchive(ByteArrayInputStream(out.toByteArray()), staging))
    }

    @Test
    fun manifestSchemaVersionMismatchWithSqliteHeader_isRejected() {
        val db = createFakeSqliteDb("mismatch.db", schemaVersion = BackupManager.CURRENT_DB_SCHEMA_VERSION + 2)
        val spoofedManifest = MeworiBackupManifest(
            formatVersion = BackupManager.CURRENT_FORMAT_VERSION,
            dbSchemaVersion = BackupManager.CURRENT_DB_SCHEMA_VERSION,
            dbSha256 = BackupManager.sha256Hex(db),
        )
        val out = ByteArrayOutputStream()
        BackupManager.writeMeworiArchive(out, spoofedManifest, db, null, emptyList())

        val staging = tempFolder.newFolder("extract_mismatch")
        assertFalse(BackupManager.extractAndVerifyArchive(ByteArrayInputStream(out.toByteArray()), staging))
    }

    @Test
    fun truncatedSqliteHeader_isRejected() {
        val truncatedDb = tempFolder.newFile("truncated.db").apply {
            writeBytes("SQLite format 3\u0000short".toByteArray(Charsets.US_ASCII))
        }
        val manifest = MeworiBackupManifest(
            formatVersion = BackupManager.CURRENT_FORMAT_VERSION,
            dbSchemaVersion = BackupManager.CURRENT_DB_SCHEMA_VERSION,
            dbSha256 = BackupManager.sha256Hex(truncatedDb),
        )
        val out = ByteArrayOutputStream()
        BackupManager.writeMeworiArchive(out, manifest, truncatedDb, null, emptyList())

        val staging = tempFolder.newFolder("extract_truncated")
        assertFalse(BackupManager.extractAndVerifyArchive(ByteArrayInputStream(out.toByteArray()), staging))
    }

    @Test
    fun rebindMediaPath_rewritesCrossProfileAndPackagePathsToCurrentFilesDir() {
        val currentFilesDir = tempFolder.newFolder("new_files_dir")

        assertEquals(
            File(currentFilesDir, "note_media/img_1.jpg").absolutePath,
            BackupManager.rebindMediaPath(
                "/data/user/0/com.tempestian.mewori/files/note_media/img_1.jpg",
                currentFilesDir,
            ),
        )
        assertEquals(
            File(currentFilesDir, "page_images/bg.jpg").absolutePath,
            BackupManager.rebindMediaPath(
                "/data/data/com.tempestian.mewori.debug/files/page_images/bg.jpg",
                currentFilesDir,
            ),
        )
        assertEquals(
            File(currentFilesDir, "alarm_sounds/alarm.mp3").absolutePath,
            BackupManager.rebindMediaPath(
                "file:///data/user/10/com.tempestian.mewori/files/alarm_sounds/alarm.mp3",
                currentFilesDir,
            ),
        )
        assertEquals(
            File(currentFilesDir, "voice_notes/v1.m4a").absolutePath,
            BackupManager.rebindMediaPath("voice_notes/v1.m4a", currentFilesDir),
        )
        assertEquals(
            File(currentFilesDir, "note_media/thumb.jpg").absolutePath,
            BackupManager.rebindMediaPath("media/note_media/thumb.jpg", currentFilesDir),
        )
    }

    @Test
    fun rebindMediaPath_preservesSystemUrisAndInvalidatesTraversalOrNonMediaPaths() {
        val currentFilesDir = tempFolder.newFolder("files_dir_preserve")

        val contentUri = "content://media/external/audio/media/42"
        assertEquals(contentUri, BackupManager.rebindMediaPath(contentUri, currentFilesDir))

        val resourceUri = "android.resource://com.tempestian.mewori/raw/bell"
        assertEquals(resourceUri, BackupManager.rebindMediaPath(resourceUri, currentFilesDir))

        val traversal = "/data/user/0/com.tempestian.mewori/files/page_images/../../secret"
        assertNull(BackupManager.rebindMediaPath(traversal, currentFilesDir))
        assertNull(
            BackupManager.rebindMediaPath(
                "/data/user/0/com.tempestian.mewori/databases/mewori.db",
                currentFilesDir,
            ),
        )
        assertNull(
            BackupManager.rebindMediaPath(
                "/data/user/0/com.tempestian.mewori/files/datastore/mewori_preferences.preferences_pb",
                currentFilesDir,
            ),
        )
        assertNull(BackupManager.rebindMediaPath("file:///etc/passwd", currentFilesDir))
        assertNull(BackupManager.rebindMediaPath("page_images/..", currentFilesDir))
        assertNull(BackupManager.rebindMediaPath("page_images/.", currentFilesDir))
        assertNull(BackupManager.rebindMediaPath("page_images/bad\u0000name.jpg", currentFilesDir))
        assertNull(BackupManager.rebindMediaPath(null, currentFilesDir))
        assertNull(BackupManager.rebindMediaPath("", currentFilesDir))
        assertNull(BackupManager.rebindMediaPath("   ", currentFilesDir))
    }

    @Test
    fun readRestoredPreferences_parsesThemeAppLockAndLanguage() = runBlocking {
        val prefsFile = tempFolder.newFile("mewori_preferences.preferences_pb")
        val prefs = mutablePreferencesOf(
            stringPreferencesKey("theme_mode") to ThemeMode.AMOLED.name,
            stringPreferencesKey("app_color_theme") to AppColorTheme.OCEAN.name,
            stringPreferencesKey("paper_tone_mode") to PaperToneMode.THEME_MATCHED.name,
            booleanPreferencesKey("app_lock_enabled") to true,
            stringPreferencesKey("app_language") to AppLanguage.TURKISH.tag!!,
        )
        FileOutputStream(prefsFile).use { output ->
            PreferencesFileSerializer.writeTo(prefs, output)
        }

        val parsed = BackupManager.readRestoredPreferences(prefsFile)
        assertTrue(parsed != null)
        assertEquals(ThemeMode.AMOLED, parsed!!.themeMode)
        assertEquals(AppColorTheme.OCEAN, parsed.colorTheme)
        assertEquals(PaperToneMode.THEME_MATCHED, parsed.paperToneMode)
        assertTrue(parsed.appLockEnabled)
        assertEquals(AppLanguage.TURKISH, parsed.appLanguage)
    }

    @Test
    fun readRestoredPreferences_rejectsCorruptProtobuf() = runBlocking {
        val prefsFile = tempFolder.newFile("corrupt.preferences_pb").apply {
            writeBytes(byteArrayOf(0x7F, 0x00, 0x55, 0x11, 0x22, 0x33))
        }
        assertNull(BackupManager.readRestoredPreferences(prefsFile))
    }

    @Test
    fun encryptedBackupV2_roundTripSucceedsAndRejectsWrongOrMissingPassword() {
        val db = createFakeSqliteDb("encrypted.db")
        val photo = tempFolder.newFile("secret.jpg").apply { writeBytes(byteArrayOf(9, 8, 7, 6)) }
        val scratchZip = tempFolder.newFile("scratch_enc.zip")
        val manifest = MeworiBackupManifest(
            formatVersion = BackupManager.FORMAT_VERSION_V2,
            appVersionName = "0.6.0",
            appVersionCode = 30,
            dbSchemaVersion = BackupManager.CURRENT_DB_SCHEMA_VERSION,
            dbSha256 = BackupManager.sha256Hex(db),
            mediaCount = 1,
        )

        val out = ByteArrayOutputStream()
        BackupManager.writeEncryptedMeworiArchive(
            outputStream = out,
            manifest = manifest,
            dbFile = db,
            prefsFile = null,
            mediaEntries = listOf("media/note_media/secret.jpg" to photo),
            password = "correct-horse-battery",
            scratchZipFile = scratchZip,
            iterations = BackupManager.V2_MIN_ITERATIONS,
        )
        val encryptedBytes = out.toByteArray()
        assertTrue(
            encryptedBytes.take(BackupManager.MAGIC_HEADER_V2.size)
                .toByteArray()
                .contentEquals(BackupManager.MAGIC_HEADER_V2),
        )

        val missingPwDir = tempFolder.newFolder("extract_missing_pw")
        assertEquals(
            BackupImportError.PASSWORD_REQUIRED,
            BackupManager.extractAndVerifyArchiveWithStatus(
                ByteArrayInputStream(encryptedBytes),
                missingPwDir,
                password = null,
            ),
        )

        val wrongPwDir = tempFolder.newFolder("extract_wrong_pw")
        assertEquals(
            BackupImportError.WRONG_PASSWORD,
            BackupManager.extractAndVerifyArchiveWithStatus(
                ByteArrayInputStream(encryptedBytes),
                wrongPwDir,
                password = "wrong-password",
            ),
        )

        val tampered = encryptedBytes.copyOf().apply {
            this[lastIndex] = (this[lastIndex].toInt() xor 0xFF).toByte()
        }
        val tamperedDir = tempFolder.newFolder("extract_tampered_v2")
        assertEquals(
            BackupImportError.WRONG_PASSWORD,
            BackupManager.extractAndVerifyArchiveWithStatus(
                ByteArrayInputStream(tampered),
                tamperedDir,
                password = "correct-horse-battery",
            ),
        )

        val okDir = tempFolder.newFolder("extract_ok_v2")
        assertEquals(
            BackupImportError.NONE,
            BackupManager.extractAndVerifyArchiveWithStatus(
                ByteArrayInputStream(encryptedBytes),
                okDir,
                password = "correct-horse-battery",
            ),
        )
        assertEquals(db.readBytes().toList(), File(okDir, BackupManager.DB_ENTRY).readBytes().toList())
        assertEquals(photo.readBytes().toList(), File(okDir, "media/note_media/secret.jpg").readBytes().toList())
    }

    @Test
    fun encryptedBackupV2_multiChunkRoundTripAndCorruptionChecks() {
        val db = createFakeSqliteDb("encrypted_multi.db")
        val largePayload = ByteArray(16_384).also { java.util.Random(42L).nextBytes(it) }
        val mediaFile = tempFolder.newFile("large_secret.bin").apply { writeBytes(largePayload) }
        val scratchZip = tempFolder.newFile("scratch_multi_enc.zip")
        val manifest = MeworiBackupManifest(
            formatVersion = BackupManager.FORMAT_VERSION_V2,
            appVersionName = "0.6.0",
            appVersionCode = 30,
            dbSchemaVersion = BackupManager.CURRENT_DB_SCHEMA_VERSION,
            dbSha256 = BackupManager.sha256Hex(db),
            mediaCount = 1,
        )

        val out = ByteArrayOutputStream()
        BackupManager.writeEncryptedMeworiArchive(
            outputStream = out,
            manifest = manifest,
            dbFile = db,
            prefsFile = null,
            mediaEntries = listOf("media/note_media/large_secret.bin" to mediaFile),
            password = "multi-chunk-password",
            scratchZipFile = scratchZip,
            iterations = BackupManager.V2_MIN_ITERATIONS,
            chunkSize = BackupManager.V2_MIN_CHUNK_SIZE,
        )
        val encryptedBytes = out.toByteArray()
        assertTrue(encryptedBytes.size > BackupManager.V2_MIN_CHUNK_SIZE * 2)

        val okDir = tempFolder.newFolder("extract_multi_ok")
        assertEquals(
            BackupImportError.NONE,
            BackupManager.extractAndVerifyArchiveWithStatus(
                ByteArrayInputStream(encryptedBytes),
                okDir,
                password = "multi-chunk-password",
            ),
        )
        assertEquals(
            largePayload.toList(),
            File(okDir, "media/note_media/large_secret.bin").readBytes().toList(),
        )

        // Header-only (44 bytes) must return INVALID_ARCHIVE rather than WRONG_PASSWORD
        val headerOnly = encryptedBytes.copyOf(44)
        assertEquals(
            BackupImportError.INVALID_ARCHIVE,
            BackupManager.extractAndVerifyArchiveWithStatus(
                ByteArrayInputStream(headerOnly),
                tempFolder.newFolder("extract_header_only"),
                password = "multi-chunk-password",
            ),
        )

        // Mid-chunk truncated file must return INVALID_ARCHIVE
        val midChunkTruncated = encryptedBytes.copyOf(60)
        assertEquals(
            BackupImportError.INVALID_ARCHIVE,
            BackupManager.extractAndVerifyArchiveWithStatus(
                ByteArrayInputStream(midChunkTruncated),
                tempFolder.newFolder("extract_mid_trunc"),
                password = "multi-chunk-password",
            ),
        )

        // Truncated before final chunk (missing trailing chunks after chunk 0)
        val firstChunkFrameSize = 44 + 5 + BackupManager.V2_MIN_CHUNK_SIZE + BackupManager.V2_GCM_TAG_BYTES
        val missingFinalChunk = encryptedBytes.copyOf(firstChunkFrameSize)
        assertEquals(
            BackupImportError.INVALID_ARCHIVE,
            BackupManager.extractAndVerifyArchiveWithStatus(
                ByteArrayInputStream(missingFinalChunk),
                tempFolder.newFolder("extract_missing_final"),
                password = "multi-chunk-password",
            ),
        )

        // Trailing bytes appended after final chunk (e.g. un-truncated SAF file) must fail
        val withTrailingBytes = encryptedBytes + byteArrayOf(0x01, 0x02, 0x03)
        assertEquals(
            BackupImportError.INVALID_ARCHIVE,
            BackupManager.extractAndVerifyArchiveWithStatus(
                ByteArrayInputStream(withTrailingBytes),
                tempFolder.newFolder("extract_trailing"),
                password = "multi-chunk-password",
            ),
        )

        // Tampered ciphertext in chunk 1 (second chunk) with correct password -> INVALID_ARCHIVE
        val chunk1ByteOffset = firstChunkFrameSize + 10
        val tamperedChunk1 = encryptedBytes.copyOf().apply {
            this[chunk1ByteOffset] = (this[chunk1ByteOffset].toInt() xor 0xFF).toByte()
        }
        assertEquals(
            BackupImportError.INVALID_ARCHIVE,
            BackupManager.extractAndVerifyArchiveWithStatus(
                ByteArrayInputStream(tamperedChunk1),
                tempFolder.newFolder("extract_tampered_chunk1"),
                password = "multi-chunk-password",
            ),
        )
    }

    @Test
    fun exceedsArchiveLimits_enforcesByteAndEntryBoundaries() {
        val db = createFakeSqliteDb("limits.db")
        val media = tempFolder.newFile("clip.mp4").apply { writeBytes(ByteArray(500)) }
        val manifestSize = 200L
        val exactTotal = manifestSize + db.length() + media.length()

        assertFalse(
            BackupManager.exceedsArchiveLimits(
                manifestBytesSize = manifestSize,
                dbFile = db,
                prefsFile = null,
                mediaEntries = listOf("media/note_media/clip.mp4" to media),
                maxTotalBytes = exactTotal,
                maxEntries = 3,
            ),
        )
        assertTrue(
            BackupManager.exceedsArchiveLimits(
                manifestBytesSize = manifestSize,
                dbFile = db,
                prefsFile = null,
                mediaEntries = listOf("media/note_media/clip.mp4" to media),
                maxTotalBytes = exactTotal - 1L,
                maxEntries = 3,
            ),
        )
        assertTrue(
            BackupManager.exceedsArchiveLimits(
                manifestBytesSize = manifestSize,
                dbFile = db,
                prefsFile = null,
                mediaEntries = listOf("media/note_media/clip.mp4" to media),
                maxTotalBytes = exactTotal,
                maxEntries = 2,
            ),
        )
    }

    @Test
    fun exportArchiveWriters_enforceSameLimitsAsImport() {
        val db = createFakeSqliteDb("export_limit.db")
        val media = tempFolder.newFile("big_clip.mp4").apply { writeBytes(ByteArray(2_048)) }
        val manifest = MeworiBackupManifest(
            formatVersion = BackupManager.FORMAT_VERSION_V1,
            dbSchemaVersion = BackupManager.CURRENT_DB_SCHEMA_VERSION,
            dbSha256 = BackupManager.sha256Hex(db),
            mediaCount = 1,
        )

        var v1ThrewTooLarge = false
        try {
            BackupManager.writeMeworiArchive(
                outputStream = ByteArrayOutputStream(),
                manifest = manifest,
                dbFile = db,
                prefsFile = null,
                mediaEntries = listOf("media/note_media/big_clip.mp4" to media),
                maxTotalBytes = 1_024L,
            )
        } catch (_: BackupTooLargeException) {
            v1ThrewTooLarge = true
        }
        assertTrue(v1ThrewTooLarge)

        var v2ThrewTooLarge = false
        val scratchZip = tempFolder.newFile("scratch_limit.zip")
        try {
            BackupManager.writeEncryptedMeworiArchive(
                outputStream = ByteArrayOutputStream(),
                manifest = manifest.copy(formatVersion = BackupManager.FORMAT_VERSION_V2),
                dbFile = db,
                prefsFile = null,
                mediaEntries = listOf("media/note_media/big_clip.mp4" to media),
                password = "secret-password",
                scratchZipFile = scratchZip,
                iterations = BackupManager.V2_MIN_ITERATIONS,
                maxTotalBytes = 1_024L,
            )
        } catch (_: BackupTooLargeException) {
            v2ThrewTooLarge = true
        }
        assertTrue(v2ThrewTooLarge)
    }

    @Test
    fun extractAndVerifyArchiveWithStatus_returnsTooLargeForOversizedV1AndCleansStaging() {
        val db = createFakeSqliteDb("v1_too_large.db")
        val media = tempFolder.newFile("video_payload.bin").apply { writeBytes(ByteArray(4_096) { 0x2A }) }
        val manifest = MeworiBackupManifest(
            formatVersion = BackupManager.FORMAT_VERSION_V1,
            dbSchemaVersion = BackupManager.CURRENT_DB_SCHEMA_VERSION,
            dbSha256 = BackupManager.sha256Hex(db),
            mediaCount = 1,
        )
        val out = ByteArrayOutputStream()
        BackupManager.writeMeworiArchive(
            outputStream = out,
            manifest = manifest,
            dbFile = db,
            prefsFile = null,
            mediaEntries = listOf("media/note_media/video_payload.bin" to media),
        )
        val archiveBytes = out.toByteArray()

        val bytesLimitDir = tempFolder.newFolder("extract_v1_too_large_bytes")
        assertEquals(
            BackupImportError.TOO_LARGE,
            BackupManager.extractAndVerifyArchiveWithStatus(
                inputStream = ByteArrayInputStream(archiveBytes),
                stagingDir = bytesLimitDir,
                maxTotalExtractedBytes = 1_024L,
            ),
        )
        assertTrue(bytesLimitDir.listFiles().orEmpty().isEmpty())

        val entriesLimitDir = tempFolder.newFolder("extract_v1_too_large_entries")
        assertEquals(
            BackupImportError.TOO_LARGE,
            BackupManager.extractAndVerifyArchiveWithStatus(
                inputStream = ByteArrayInputStream(archiveBytes),
                stagingDir = entriesLimitDir,
                maxArchiveEntries = 2,
            ),
        )
        assertTrue(entriesLimitDir.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun encryptedBackupV2_streamsWithoutTempZipAndReturnsTooLargeWhenExceeded() {
        val db = createFakeSqliteDb("v2_stream.db")
        val payload = ByteArray(12_288).also { java.util.Random(7L).nextBytes(it) }
        val media = tempFolder.newFile("stream_video.mp4").apply { writeBytes(payload) }
        val scratchZip = tempFolder.newFile("scratch_stream.zip")
        val manifest = MeworiBackupManifest(
            formatVersion = BackupManager.FORMAT_VERSION_V2,
            dbSchemaVersion = BackupManager.CURRENT_DB_SCHEMA_VERSION,
            dbSha256 = BackupManager.sha256Hex(db),
            mediaCount = 1,
        )
        val out = ByteArrayOutputStream()
        BackupManager.writeEncryptedMeworiArchive(
            outputStream = out,
            manifest = manifest,
            dbFile = db,
            prefsFile = null,
            mediaEntries = listOf("media/note_media/stream_video.mp4" to media),
            password = "stream-password",
            scratchZipFile = scratchZip,
            iterations = BackupManager.V2_MIN_ITERATIONS,
            chunkSize = BackupManager.V2_MIN_CHUNK_SIZE,
        )
        val encryptedBytes = out.toByteArray()

        val tooLargeDir = tempFolder.newFolder("extract_v2_too_large")
        assertEquals(
            BackupImportError.TOO_LARGE,
            BackupManager.extractAndVerifyArchiveWithStatus(
                inputStream = ByteArrayInputStream(encryptedBytes),
                stagingDir = tooLargeDir,
                password = "stream-password",
                maxTotalExtractedBytes = 4_096L,
            ),
        )
        assertTrue(tooLargeDir.listFiles().orEmpty().isEmpty())

        val exactStagingDir = tempFolder.newFolder("extract_v2_exact")
        // Verify exact uncompressed limit succeeds despite ZIP header/central-directory overhead
        val okStatus = BackupManager.extractAndVerifyArchiveWithStatus(
            inputStream = ByteArrayInputStream(encryptedBytes),
            stagingDir = exactStagingDir,
            password = "stream-password",
            maxTotalExtractedBytes = db.length() + media.length() + 1_024L,
        )
        assertEquals(BackupImportError.NONE, okStatus)
        assertEquals(
            payload.toList(),
            File(exactStagingDir, "media/note_media/stream_video.mp4").readBytes().toList(),
        )
        assertTrue(
            exactStagingDir.listFiles().orEmpty().none { it.name.startsWith("decrypted_payload_") },
        )
    }

    @Test
    fun currentDbSchemaVersion_matchesMeworiDatabaseSchemaVersion() {
        assertEquals(MeworiDatabase.SCHEMA_VERSION, BackupManager.CURRENT_DB_SCHEMA_VERSION)
        assertTrue(BackupManager.CURRENT_DB_SCHEMA_VERSION >= 18)
    }

    @Test
    fun mergeLocalAutoBackupPrefs_preservesLocalSafFolderAndWritesAcknowledgedSignature() = runBlocking {
        val restoredFile = tempFolder.newFile("restored_prefs.preferences_pb")
        val existingFile = tempFolder.newFile("existing_prefs.preferences_pb")

        val folderKey = stringPreferencesKey("auto_backup_folder_uri")
        val enabledKey = booleanPreferencesKey("auto_backup_enabled")
        val lastSyncSigKey = stringPreferencesKey("auto_backup_last_sync_signature")
        val lastExportedKey = longPreferencesKey("auto_backup_last_exported_at_millis")
        val themeKey = stringPreferencesKey("theme_mode")

        val restoredPrefs = mutablePreferencesOf(
            folderKey to "content://other-device/tree/primary%3ABackup",
            enabledKey to false,
            lastSyncSigKey to "old-sig",
            lastExportedKey to 100L,
            themeKey to ThemeMode.DARK.name,
        )
        FileOutputStream(restoredFile).use { PreferencesFileSerializer.writeTo(restoredPrefs, it) }

        val existingPrefs = mutablePreferencesOf(
            folderKey to "content://this-device/tree/primary%3AMeworiSync",
            enabledKey to true,
            lastSyncSigKey to "local-prev-sig",
            lastExportedKey to 500L,
            themeKey to ThemeMode.LIGHT.name,
        )
        FileOutputStream(existingFile).use { PreferencesFileSerializer.writeTo(existingPrefs, it) }

        val futureExportTimestamp = System.currentTimeMillis() + 60_000L
        BackupManager.mergeLocalAutoBackupPrefs(
            restoredPrefsFile = restoredFile,
            existingLocalPrefsFile = existingFile,
            acknowledgedSyncSignature = "new-sync-sig-123",
            acknowledgedExportedAtMillis = futureExportTimestamp,
        )

        val merged = restoredFile.inputStream().use { PreferencesFileSerializer.readFrom(it) }
        assertEquals(ThemeMode.DARK.name, merged[themeKey])
        assertEquals("content://this-device/tree/primary%3AMeworiSync", merged[folderKey])
        assertEquals(true, merged[enabledKey])
        assertEquals("new-sync-sig-123", merged[lastSyncSigKey])
        assertEquals(futureExportTimestamp, merged[lastExportedKey])
    }

    @Test
    fun mergeLocalAutoBackupPrefs_writesAcknowledgedSignatureWhenArchiveHasNoPrefsFile() = runBlocking {
        val missingRestoredFile = File(tempFolder.root, "no_prefs_in_archive.preferences_pb")
        assertFalse(missingRestoredFile.exists())
        val existingFile = tempFolder.newFile("existing_only_prefs.preferences_pb")

        val folderKey = stringPreferencesKey("auto_backup_folder_uri")
        val enabledKey = booleanPreferencesKey("auto_backup_enabled")
        val lastSyncSigKey = stringPreferencesKey("auto_backup_last_sync_signature")
        val existingPrefs = mutablePreferencesOf(
            folderKey to "content://this-device/tree/primary%3AMeworiSync",
            enabledKey to true,
        )
        FileOutputStream(existingFile).use { PreferencesFileSerializer.writeTo(existingPrefs, it) }

        val ok = BackupManager.mergeLocalAutoBackupPrefs(
            restoredPrefsFile = missingRestoredFile,
            existingLocalPrefsFile = existingFile,
            acknowledgedSyncSignature = "legacy-archive-sig-42",
            acknowledgedExportedAtMillis = System.currentTimeMillis() + 60_000L,
        )

        assertTrue(ok)
        assertTrue(missingRestoredFile.exists())
        val merged = missingRestoredFile.inputStream().use { PreferencesFileSerializer.readFrom(it) }
        assertEquals("content://this-device/tree/primary%3AMeworiSync", merged[folderKey])
        assertEquals("legacy-archive-sig-42", merged[lastSyncSigKey])
    }

    @Test
    fun classifyExportFailure_distinguishesStoragePermissionIoAndSizeErrors() {
        assertEquals(
            BackupExportError.TOO_LARGE,
            BackupManager.classifyExportFailure(BackupTooLargeException("too big")),
        )
        assertEquals(
            BackupExportError.PERMISSION_DENIED,
            BackupManager.classifyExportFailure(SecurityException("Permission denied")),
        )
        assertEquals(
            BackupExportError.INSUFFICIENT_STORAGE,
            BackupManager.classifyExportFailure(
                java.io.IOException("write failed: ENOSPC (No space left on device)"),
            ),
        )
        assertEquals(
            BackupExportError.INSUFFICIENT_STORAGE,
            BackupManager.classifyExportFailure(
                RuntimeException("wrapper", java.io.IOException("Disk quota exceeded")),
            ),
        )
        assertEquals(
            BackupExportError.IO_ERROR,
            BackupManager.classifyExportFailure(java.io.FileNotFoundException("missing uri")),
        )
        assertEquals(
            BackupExportError.FAILED,
            BackupManager.classifyExportFailure(IllegalStateException("unexpected")),
        )
    }

    @Test
    fun verifyStagedExportArchive_validatesV1AndV2AndRejectsTruncatedOrCorruptFiles() {
        val db = createFakeSqliteDb("staged_verify.db")
        val manifestV1 = MeworiBackupManifest(
            formatVersion = BackupManager.FORMAT_VERSION_V1,
            dbSchemaVersion = BackupManager.CURRENT_DB_SCHEMA_VERSION,
            dbSha256 = BackupManager.sha256Hex(db),
        )
        val v1File = tempFolder.newFile("staged_v1.mewori")
        FileOutputStream(v1File).use { out ->
            BackupManager.writeMeworiArchive(out, manifestV1, db, null, emptyList())
        }
        assertTrue(BackupManager.verifyStagedExportArchive(v1File, encrypted = false))
        assertFalse(BackupManager.verifyStagedExportArchive(v1File, encrypted = true))

        val truncatedV1 = tempFolder.newFile("staged_v1_trunc.mewori").apply {
            writeBytes(v1File.readBytes().copyOf(v1File.length().toInt() / 2))
        }
        assertFalse(BackupManager.verifyStagedExportArchive(truncatedV1, encrypted = false))

        val v2File = tempFolder.newFile("staged_v2.mewori")
        val scratch = tempFolder.newFile("staged_v2_scratch.zip")
        FileOutputStream(v2File).use { out ->
            BackupManager.writeEncryptedMeworiArchive(
                outputStream = out,
                manifest = manifestV1.copy(formatVersion = BackupManager.FORMAT_VERSION_V2),
                dbFile = db,
                prefsFile = null,
                mediaEntries = emptyList(),
                password = "verify-password",
                scratchZipFile = scratch,
                iterations = BackupManager.V2_MIN_ITERATIONS,
                chunkSize = BackupManager.V2_MIN_CHUNK_SIZE,
            )
        }
        assertTrue(BackupManager.verifyStagedExportArchive(v2File, encrypted = true))
        assertFalse(BackupManager.verifyStagedExportArchive(v2File, encrypted = false))

        val truncatedV2 = tempFolder.newFile("staged_v2_trunc.mewori").apply {
            writeBytes(v2File.readBytes().copyOf(v2File.length().toInt() - 4))
        }
        assertFalse(BackupManager.verifyStagedExportArchive(truncatedV2, encrypted = true))

        val trailingV2 = tempFolder.newFile("staged_v2_trailing.mewori").apply {
            writeBytes(v2File.readBytes() + byteArrayOf(0x01))
        }
        assertFalse(BackupManager.verifyStagedExportArchive(trailingV2, encrypted = true))
    }

    @Test
    fun roomIdentityHash_matchesCurrentSchemaJsonAndRejectsMismatchedOrFutureVersions() {
        val schemaFile = File("schemas/com.mewori.app.data.local.db.MeworiDatabase/${MeworiDatabase.SCHEMA_VERSION}.json")
        assertTrue("Expected Room schema JSON at ${schemaFile.absolutePath}", schemaFile.isFile)
        val schemaText = schemaFile.readText(Charsets.UTF_8)
        assertTrue(
            "CURRENT_ROOM_IDENTITY_HASH must stay in sync with Room schema ${MeworiDatabase.SCHEMA_VERSION}.json",
            schemaText.contains(""""identityHash": "${BackupManager.CURRENT_ROOM_IDENTITY_HASH}""""),
        )

        assertTrue(
            BackupManager.isExpectedRoomIdentityHash(
                BackupManager.CURRENT_DB_SCHEMA_VERSION,
                BackupManager.CURRENT_ROOM_IDENTITY_HASH,
            ),
        )
        assertFalse(
            BackupManager.isExpectedRoomIdentityHash(
                BackupManager.CURRENT_DB_SCHEMA_VERSION,
                "00000000000000000000000000000000",
            ),
        )
        assertFalse(
            BackupManager.isExpectedRoomIdentityHash(
                BackupManager.CURRENT_DB_SCHEMA_VERSION,
                null,
            ),
        )
        assertFalse(
            BackupManager.isExpectedRoomIdentityHash(
                BackupManager.CURRENT_DB_SCHEMA_VERSION + 1,
                BackupManager.CURRENT_ROOM_IDENTITY_HASH,
            ),
        )
        assertTrue(
            BackupManager.isExpectedRoomIdentityHash(
                BackupManager.CURRENT_DB_SCHEMA_VERSION - 1,
                "previous-version-room-hash",
            ),
        )
    }

    @Test
    fun encryptedBackupV2_enforcesMinPasswordLength600kDefaultAndOpensLegacy120kArchives() {
        assertEquals(600_000, BackupManager.V2_DEFAULT_PBKDF2_ITERATIONS)
        assertFalse(BackupManager.isValidBackupPassword(""))
        assertFalse(BackupManager.isValidBackupPassword("1234567"))
        assertTrue(BackupManager.isValidBackupPassword("12345678"))

        val db = createFakeSqliteDb("pbkdf2_compat.db")
        val scratch = tempFolder.newFile("pbkdf2_scratch.zip")
        val manifest = MeworiBackupManifest(
            formatVersion = BackupManager.FORMAT_VERSION_V2,
            dbSchemaVersion = BackupManager.CURRENT_DB_SCHEMA_VERSION,
            dbSha256 = BackupManager.sha256Hex(db),
        )

        var rejectedShort = false
        try {
            BackupManager.writeEncryptedMeworiArchive(
                outputStream = ByteArrayOutputStream(),
                manifest = manifest,
                dbFile = db,
                prefsFile = null,
                mediaEntries = emptyList(),
                password = "short7!",
                scratchZipFile = scratch,
                iterations = BackupManager.V2_MIN_ITERATIONS,
            )
        } catch (_: IllegalArgumentException) {
            rejectedShort = true
        }
        assertTrue(rejectedShort)

        // Legacy archive created with old 120_000 PBKDF2 iterations must still open cleanly
        val legacyOut = ByteArrayOutputStream()
        BackupManager.writeEncryptedMeworiArchive(
            outputStream = legacyOut,
            manifest = manifest,
            dbFile = db,
            prefsFile = null,
            mediaEntries = emptyList(),
            password = "legacy-valid-pass",
            scratchZipFile = scratch,
            iterations = 120_000,
        )
        val staging = tempFolder.newFolder("extract_legacy_120k")
        assertEquals(
            BackupImportError.NONE,
            BackupManager.extractAndVerifyArchiveWithStatus(
                inputStream = ByteArrayInputStream(legacyOut.toByteArray()),
                stagingDir = staging,
                password = "legacy-valid-pass",
            ),
        )
    }

    @Test
    fun isDatabaseDowngradeDetected_flagsOnlyNewerSchemaVersions() {
        val currentDb = createFakeSqliteDb("current_v.db", schemaVersion = BackupManager.CURRENT_DB_SCHEMA_VERSION)
        val olderDb = createFakeSqliteDb("older_v.db", schemaVersion = BackupManager.CURRENT_DB_SCHEMA_VERSION - 1)
        val newerDb = createFakeSqliteDb("newer_v.db", schemaVersion = BackupManager.CURRENT_DB_SCHEMA_VERSION + 2)
        val missingDb = File(tempFolder.root, "nonexistent.db")

        assertNull(BackupManager.isDatabaseDowngradeDetected(currentDb))
        assertNull(BackupManager.isDatabaseDowngradeDetected(olderDb))
        assertNull(BackupManager.isDatabaseDowngradeDetected(missingDb))
        assertEquals(
            BackupManager.CURRENT_DB_SCHEMA_VERSION + 2,
            BackupManager.isDatabaseDowngradeDetected(newerDb),
        )
    }

    @Test
    fun mergeLocalAutoBackupPrefs_rebindsDefaultAlarmSoundUriToCurrentFilesDir() = kotlinx.coroutines.runBlocking {
        val restoredPrefsFile = tempFolder.newFile("restored_sound.preferences_pb")
        val localPrefsFile = File(tempFolder.root, "missing_local.preferences_pb")
        val targetFilesDir = tempFolder.newFolder("rebound_alarm_files")

        val restoredPrefs = androidx.datastore.preferences.core.mutablePreferencesOf(
            androidx.datastore.preferences.core.stringPreferencesKey("default_alarm_sound_uri") to
                "/data/user/99/com.tempestian.mewori/files/alarm_sounds/custom_chime.mp3",
            androidx.datastore.preferences.core.stringPreferencesKey("default_alarm_sound_title") to
                "Custom Chime",
        )
        java.io.FileOutputStream(restoredPrefsFile).use { out ->
            androidx.datastore.preferences.core.PreferencesFileSerializer.writeTo(restoredPrefs, out)
        }

        val ok = BackupManager.mergeLocalAutoBackupPrefs(
            restoredPrefsFile = restoredPrefsFile,
            existingLocalPrefsFile = localPrefsFile,
            currentFilesDir = targetFilesDir,
        )
        assertTrue(ok)

        val merged = java.io.FileInputStream(restoredPrefsFile).use { input ->
            androidx.datastore.preferences.core.PreferencesFileSerializer.readFrom(input)
        }
        val expectedPath = File(File(targetFilesDir, "alarm_sounds"), "custom_chime.mp3").absolutePath
        assertEquals(
            expectedPath,
            merged[androidx.datastore.preferences.core.stringPreferencesKey("default_alarm_sound_uri")],
        )
        assertEquals(
            "Custom Chime",
            merged[androidx.datastore.preferences.core.stringPreferencesKey("default_alarm_sound_title")],
        )
    }

    @Test
    fun isDatabaseDowngradeDetected_readsCommittedWalPage1UserVersionAndIgnoresUncommittedFrames() {
        val dbFile = createFakeSqliteDb(
            "wal_downgrade.db",
            schemaVersion = BackupManager.CURRENT_DB_SCHEMA_VERSION,
        )
        val walFile = File("${dbFile.absolutePath}-wal")
        val pageSize = 4096
        val salt1 = 0x11223344
        val salt2 = 0x55667788

        fun writeBeInt(buf: ByteArray, offset: Int, value: Int) {
            buf[offset] = ((value ushr 24) and 0xFF).toByte()
            buf[offset + 1] = ((value ushr 16) and 0xFF).toByte()
            buf[offset + 2] = ((value ushr 8) and 0xFF).toByte()
            buf[offset + 3] = (value and 0xFF).toByte()
        }

        fun makePage1(userVersion: Int): ByteArray {
            val page = ByteArray(pageSize)
            val magic = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
            System.arraycopy(magic, 0, page, 0, magic.size)
            writeBeInt(page, 60, userVersion)
            return page
        }

        val walHeader = ByteArray(32)
        writeBeInt(walHeader, 0, 0x377F0682) // little-endian checksum WAL magic
        writeBeInt(walHeader, 4, 3_007_000)
        writeBeInt(walHeader, 8, pageSize)
        writeBeInt(walHeader, 12, 1)
        writeBeInt(walHeader, 16, salt1)
        writeBeInt(walHeader, 20, salt2)
        val (hs0, hs1) = BackupManager.walChecksum(walHeader, 0, 24, 0, 0, bigEndian = false)
        writeBeInt(walHeader, 24, hs0)
        writeBeInt(walHeader, 28, hs1)

        // Frame 1 (committed): bumps user_version to CURRENT + 3
        val frame1Page = makePage1(BackupManager.CURRENT_DB_SCHEMA_VERSION + 3)
        val frame1Header = ByteArray(24)
        writeBeInt(frame1Header, 0, 1) // page 1
        writeBeInt(frame1Header, 4, 2) // commit frame (dbSizeAfterCommit > 0)
        writeBeInt(frame1Header, 8, salt1)
        writeBeInt(frame1Header, 12, salt2)
        val (f1h0, f1h1) = BackupManager.walChecksum(frame1Header, 0, 8, hs0, hs1, bigEndian = false)
        val (f1s0, f1s1) = BackupManager.walChecksum(frame1Page, 0, pageSize, f1h0, f1h1, bigEndian = false)
        writeBeInt(frame1Header, 16, f1s0)
        writeBeInt(frame1Header, 20, f1s1)

        // Frame 2 (uncommitted): sets user_version to CURRENT + 99 without commit marker
        val frame2Page = makePage1(BackupManager.CURRENT_DB_SCHEMA_VERSION + 99)
        val frame2Header = ByteArray(24)
        writeBeInt(frame2Header, 0, 1) // page 1
        writeBeInt(frame2Header, 4, 0) // uncommitted
        writeBeInt(frame2Header, 8, salt1)
        writeBeInt(frame2Header, 12, salt2)
        val (f2h0, f2h1) = BackupManager.walChecksum(frame2Header, 0, 8, f1s0, f1s1, bigEndian = false)
        val (f2s0, f2s1) = BackupManager.walChecksum(frame2Page, 0, pageSize, f2h0, f2h1, bigEndian = false)
        writeBeInt(frame2Header, 16, f2s0)
        writeBeInt(frame2Header, 20, f2s1)

        java.io.FileOutputStream(walFile).use { out ->
            out.write(walHeader)
            out.write(frame1Header)
            out.write(frame1Page)
            out.write(frame2Header)
            out.write(frame2Page)
        }

        assertEquals(
            BackupManager.CURRENT_DB_SCHEMA_VERSION + 3,
            BackupManager.isDatabaseDowngradeDetected(dbFile),
        )
    }
}
