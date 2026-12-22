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

    fun takePersistableFolderPermission(context: Context, treeUri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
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
            val existing = findSyncBackupInFolder(context, treeUriString)
            val targetUri = existing?.documentUri ?: runCatching {
                val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
                val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
                DocumentsContract.createDocument(
                    context.contentResolver,
                    parentUri,
                    BackupManager.BACKUP_MIME_TYPE,
                    AUTO_BACKUP_FILE_NAME,
                )
            }.getOrNull() ?: return@exportBackupWithCallback false

            runCatching {
                val stream = runCatching { context.contentResolver.openOutputStream(targetUri, "wt") }.getOrNull()
                    ?: context.contentResolver.openOutputStream(targetUri, "w")
                    ?: return@runCatching false
                stream.use { out ->
                    if (out is FileOutputStream) {
                        runCatching { out.channel.truncate(0L) }
                    }
                    FileInputStream(stagedFile).use { input ->
                        input.copyTo(out)
                    }
                }
                true
            }.getOrDefault(false)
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
}
