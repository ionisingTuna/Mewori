package com.mewori.app.core.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import com.mewori.app.data.local.datastore.UserPreferencesDataStore
import com.mewori.app.data.local.db.MeworiDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

data class RemoteSyncBackupInfo(
    val documentUri: Uri,
    val lastModifiedMillis: Long,
    val sizeBytes: Long,
    val signature: String,
)

data class AutoSyncExportResult(
    val success: Boolean,
    val error: BackupExportError = BackupExportError.NONE,
    val exportedAtMillis: Long? = null,
    val signature: String? = null,
)

object AutoBackupSyncManager {

    const val AUTO_BACKUP_FILE_NAME = "mewori-auto-backup.mewori"
    private const val AUTO_BACKUP_TEMP_FILE_NAME = "mewori-auto-backup.tmp.mewori"
    private const val AUTO_BACKUP_PREV_FILE_NAME = "mewori-auto-backup.prev.mewori"
    private const val CLOCK_SKEW_TOLERANCE_MS = 2_000L
    private val autoSyncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val autoSyncMutex = Mutex()

    fun triggerAutoBackupIfNeeded(
        context: Context,
        database: MeworiDatabase,
        userPreferencesDataStore: UserPreferencesDataStore,
    ) {
        if (BackupManager.isOperationInFlight) return
        val appContext = context.applicationContext
        autoSyncScope.launch {
            if (!autoSyncMutex.tryLock()) return@launch
            try {
                if (BackupManager.isOperationInFlight) return@launch
                val prefs = runCatching { userPreferencesDataStore.preferencesFlow.first() }.getOrNull()
                    ?: return@launch
                if (!prefs.autoBackupEnabled || prefs.autoBackupFolderUri.isNullOrBlank()) return@launch
                if (!hasLocalDatabaseChangedSince(appContext, prefs.autoBackupLastExportedAtMillis)) {
                    return@launch
                }
                val result = exportToSyncFolderLocked(
                    context = appContext,
                    database = database,
                    treeUriString = prefs.autoBackupFolderUri,
                )
                if (result.success) {
                    userPreferencesDataStore.recordAutoBackupSync(result.exportedAtMillis, result.signature)
                }
            } finally {
                autoSyncMutex.unlock()
            }
        }
    }

    fun takePersistableFolderPermission(context: Context, treeUri: Uri): Boolean {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        return runCatching {
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
            true
        }.getOrDefault(false)
    }

    fun releasePersistableFolderPermission(context: Context, treeUriString: String?) {
        if (treeUriString.isNullOrBlank()) return
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            val uri = Uri.parse(treeUriString)
            context.contentResolver.releasePersistableUriPermission(uri, flags)
        }
    }

    fun resolveFolderDisplayName(treeUriString: String?): String {
        if (treeUriString.isNullOrBlank()) return ""
        val treeUri = runCatching { Uri.parse(treeUriString) }.getOrNull() ?: return ""
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
        if (!docId.isNullOrBlank()) {
            val cleaned = docId.substringAfter(':', docId).trim('/')
            if (cleaned.isNotEmpty()) return cleaned
        }
        return treeUri.lastPathSegment?.substringAfter(':') ?: treeUriString
    }

    internal fun buildSignature(lastModifiedMillis: Long, sizeBytes: Long): String {
        return "${lastModifiedMillis.coerceAtLeast(0L)}:${sizeBytes.coerceAtLeast(0L)}"
    }

    internal fun shouldPromptAutoImport(
        remoteLastModifiedMillis: Long,
        remoteSizeBytes: Long,
        lastExportedAtMillis: Long?,
        lastSyncSignature: String?,
    ): Boolean {
        if (remoteSizeBytes <= 0L) return false
        val signature = buildSignature(remoteLastModifiedMillis, remoteSizeBytes)
        if (!lastSyncSignature.isNullOrBlank() && signature == lastSyncSignature) {
            return false
        }
        if (lastExportedAtMillis != null && remoteLastModifiedMillis > 0L) {
            return remoteLastModifiedMillis > lastExportedAtMillis + CLOCK_SKEW_TOLERANCE_MS
        }
        return lastSyncSignature.isNullOrBlank() || signature != lastSyncSignature
    }

    suspend fun findSyncBackupInFolder(
        context: Context,
        treeUriString: String?,
    ): RemoteSyncBackupInfo? = withContext(Dispatchers.IO) {
        if (treeUriString.isNullOrBlank()) return@withContext null
        val treeUri = runCatching { Uri.parse(treeUriString) }.getOrNull() ?: return@withContext null
        val treeDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return@withContext null
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_SIZE,
        )
        runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                while (cursor.moveToNext()) {
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx) else null
                    if (name == AUTO_BACKUP_FILE_NAME && idIdx >= 0) {
                        val docId = cursor.getString(idIdx)
                        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                        val lastMod = if (modIdx >= 0 && !cursor.isNull(modIdx)) cursor.getLong(modIdx) else 0L
                        val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L
                        return@use RemoteSyncBackupInfo(
                            documentUri = docUri,
                            lastModifiedMillis = lastMod,
                            sizeBytes = size,
                            signature = buildSignature(lastMod, size),
                        )
                    }
                }
                null
            }
        }.getOrNull()
    }

    suspend fun findNewerRemoteBackup(
        context: Context,
        treeUriString: String?,
        lastExportedAtMillis: Long?,
        lastSyncSignature: String?,
    ): RemoteSyncBackupInfo? {
        val remote = findSyncBackupInFolder(context, treeUriString) ?: return null
        return if (
            shouldPromptAutoImport(
                remoteLastModifiedMillis = remote.lastModifiedMillis,
                remoteSizeBytes = remote.sizeBytes,
                lastExportedAtMillis = lastExportedAtMillis,
                lastSyncSignature = lastSyncSignature,
            )
        ) {
            remote
        } else {
            null
        }
    }

    suspend fun exportToSyncFolder(
        context: Context,
        database: MeworiDatabase,
        treeUriString: String?,
    ): AutoSyncExportResult = autoSyncMutex.withLock {
        exportToSyncFolderLocked(context, database, treeUriString)
    }

    private suspend fun exportToSyncFolderLocked(
        context: Context,
        database: MeworiDatabase,
        treeUriString: String?,
    ): AutoSyncExportResult = withContext(Dispatchers.IO) {
        if (treeUriString.isNullOrBlank()) {
            return@withContext AutoSyncExportResult(success = false, error = BackupExportError.FAILED)
        }
        val treeUri = runCatching { Uri.parse(treeUriString) }.getOrNull()
            ?: return@withContext AutoSyncExportResult(success = false, error = BackupExportError.FAILED)

        val exportResult = BackupManager.exportBackupWithCallback(
            context = context,
            database = database,
            password = null,
        ) { stagedFile ->
            writeArchiveAtomicallyToTree(
                context = context,
                treeUri = treeUri,
                treeUriString = treeUriString,
                stagedFile = stagedFile,
            )
        }
        if (!exportResult.success) {
            return@withContext AutoSyncExportResult(success = false, error = exportResult.error)
        }

        val updatedMeta = findSyncBackupInFolder(context, treeUriString)
        val exportedAt = updatedMeta?.lastModifiedMillis?.takeIf { it > 0L } ?: System.currentTimeMillis()
        val signature = updatedMeta?.signature
        AutoSyncExportResult(
            success = true,
            error = BackupExportError.NONE,
            exportedAtMillis = exportedAt,
            signature = signature,
        )
    }

    fun hasLocalDatabaseChangedSince(context: Context, lastExportedAtMillis: Long?): Boolean {
        if (lastExportedAtMillis == null) return true
        val dbFile = context.getDatabasePath(MeworiDatabase.DATABASE_NAME)
        val walFile = java.io.File("${dbFile.absolutePath}-wal")
        val latestMod = maxOf(
            if (dbFile.exists()) dbFile.lastModified() else 0L,
            if (walFile.exists()) walFile.lastModified() else 0L,
        )
        return latestMod > lastExportedAtMillis + CLOCK_SKEW_TOLERANCE_MS
    }

    private fun findDocumentByNameInTree(
        context: Context,
        treeUri: Uri,
        displayName: String,
    ): Uri? {
        val treeDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: return null
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        )
        return runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                while (cursor.moveToNext()) {
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx) else null
                    if (name == displayName && idIdx >= 0) {
                        return@use DocumentsContract.buildDocumentUriUsingTree(treeUri, cursor.getString(idIdx))
                    }
                }
                null
            }
        }.getOrNull()
    }

    private fun displayNameOf(context: Context, documentUri: Uri): String? {
        val projection = arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        return runCatching {
            context.contentResolver.query(documentUri, projection, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            }
        }.getOrNull()
    }

    private fun streamFileToDocument(context: Context, targetUri: Uri, sourceFile: File) {
        val stream = try {
            context.contentResolver.openOutputStream(targetUri, "wt")
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: UnsupportedOperationException) {
            null
        } catch (_: java.io.FileNotFoundException) {
            null
        } ?: context.contentResolver.openOutputStream(targetUri, "w")
            ?: throw java.io.IOException("Unable to open SAF output stream for $targetUri")
        stream.use { out ->
            if (out is FileOutputStream) {
                runCatching { out.channel.truncate(0L) }
            }
            FileInputStream(sourceFile).use { input ->
                input.copyTo(out)
            }
            out.flush()
            if (out is FileOutputStream) {
                runCatching { out.fd.sync() }
            }
        }
    }

    private suspend fun writeArchiveAtomicallyToTree(
        context: Context,
        treeUri: Uri,
        treeUriString: String,
        stagedFile: File,
    ): Boolean {
        val resolver = context.contentResolver
        val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)

        // Clean up any leftover temp artifact from an interrupted previous run.
        // Preserve any leftover .prev file until a valid live backup is confirmed in place.
        findDocumentByNameInTree(context, treeUri, AUTO_BACKUP_TEMP_FILE_NAME)?.let {
            runCatching { DocumentsContract.deleteDocument(resolver, it) }
        }

        val existing = findSyncBackupInFolder(context, treeUriString)
        val lingeringPrev = findDocumentByNameInTree(context, treeUri, AUTO_BACKUP_PREV_FILE_NAME)

        // Write to a sibling temp document first so mid-write interruption never corrupts the live backup.
        val tempUri = DocumentsContract.createDocument(
            resolver,
            parentUri,
            BackupManager.BACKUP_MIME_TYPE,
            AUTO_BACKUP_TEMP_FILE_NAME,
        ) ?: throw java.io.IOException("Unable to create temporary SAF backup document")

        try {
            streamFileToDocument(context, tempUri, stagedFile)
        } catch (t: Throwable) {
            runCatching { DocumentsContract.deleteDocument(resolver, tempUri) }
            throw t
        }

        if (existing == null) {
            val renamed = runCatching {
                DocumentsContract.renameDocument(resolver, tempUri, AUTO_BACKUP_FILE_NAME)
            }.getOrNull()
            if (renamed != null && displayNameOf(context, renamed) == AUTO_BACKUP_FILE_NAME) {
                lingeringPrev?.let { runCatching { DocumentsContract.deleteDocument(resolver, it) } }
                return true
            }
            // Fallback for providers that disallow renameDocument or deduplicate names.
            runCatching { DocumentsContract.deleteDocument(resolver, renamed ?: tempUri) }
            val directUri = DocumentsContract.createDocument(
                resolver,
                parentUri,
                BackupManager.BACKUP_MIME_TYPE,
                AUTO_BACKUP_FILE_NAME,
            ) ?: throw java.io.IOException("Unable to create SAF backup document")
            streamFileToDocument(context, directUri, stagedFile)
            lingeringPrev?.let { runCatching { DocumentsContract.deleteDocument(resolver, it) } }
            return true
        }

        // Live backup is intact, so any old .prev can now be removed before swapping.
        lingeringPrev?.let { runCatching { DocumentsContract.deleteDocument(resolver, it) } }

        // Safely swap existing -> .prev, temp -> live, then delete .prev.
        val prevUri = runCatching {
            DocumentsContract.renameDocument(resolver, existing.documentUri, AUTO_BACKUP_PREV_FILE_NAME)
        }.getOrNull()
        if (prevUri != null) {
            val promoted = runCatching {
                DocumentsContract.renameDocument(resolver, tempUri, AUTO_BACKUP_FILE_NAME)
            }.getOrNull()
            if (promoted != null && displayNameOf(context, promoted) == AUTO_BACKUP_FILE_NAME) {
                runCatching { DocumentsContract.deleteDocument(resolver, prevUri) }
                return true
            }
            // Promotion failed or got deduplicated: clean up temp/promoted and restore .prev.
            runCatching { DocumentsContract.deleteDocument(resolver, promoted ?: tempUri) }
            val restoredLive = runCatching {
                DocumentsContract.renameDocument(resolver, prevUri, AUTO_BACKUP_FILE_NAME)
            }.getOrNull()
            val fallbackTarget = restoredLive
                ?: findSyncBackupInFolder(context, treeUriString)?.documentUri
                ?: DocumentsContract.createDocument(
                    resolver,
                    parentUri,
                    BackupManager.BACKUP_MIME_TYPE,
                    AUTO_BACKUP_FILE_NAME,
                )
                ?: throw java.io.IOException("Unable to resolve SAF target backup document")
            streamFileToDocument(context, fallbackTarget, stagedFile)
            if (restoredLive == null) {
                runCatching { DocumentsContract.deleteDocument(resolver, prevUri) }
            }
            return true
        }

        // Provider did not rename existing, so existing.documentUri is still valid.
        runCatching { DocumentsContract.deleteDocument(resolver, tempUri) }
        streamFileToDocument(context, existing.documentUri, stagedFile)
        return true
    }
}
