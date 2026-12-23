package com.mewori.app.core.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream

data class LocalStorageSummary(
    val photosAndVideosBytes: Long = 0L,
    val voiceNotesBytes: Long = 0L,
    val alarmSoundsBytes: Long = 0L,
    val tempCacheBytes: Long = 0L,
) {
    val totalMediaBytes: Long
        get() = photosAndVideosBytes + voiceNotesBytes + alarmSoundsBytes
}

object LocalPhotoStorage {

    private const val FOLDER_NAME = "page_images"
    private const val NOTE_MEDIA_FOLDER = "note_media"
    private const val VOICE_FOLDER_NAME = "voice_notes"
    private const val ALARM_SOUNDS_FOLDER = "alarm_sounds"
    private const val CAMERA_CACHE_FOLDER = "camera_captures"
    private val OWNED_MEDIA_FOLDERS = listOf(
        FOLDER_NAME,
        NOTE_MEDIA_FOLDER,
        VOICE_FOLDER_NAME,
        ALARM_SOUNDS_FOLDER,
    )
    private const val MAX_DIMENSION_PX = 1600
    private const val MAX_THUMB_PX = 480
    internal const val MAX_NOTE_VIDEO_BYTES = 100L * 1024L * 1024L
    internal const val MAX_AUDIO_FILE_BYTES = 50L * 1024L * 1024L
    internal const val MAX_ALARM_SOUND_BYTES = 25L * 1024L * 1024L

    fun createCameraCaptureUri(context: Context): Pair<Uri, File> {
        val cacheDir = File(context.cacheDir, CAMERA_CACHE_FOLDER).apply { mkdirs() }
        val photoFile = File(cacheDir, "cam_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            photoFile,
        )
        return uri to photoFile
    }

    fun createCameraVideoUri(context: Context): Pair<Uri, File> {
        val cacheDir = File(context.cacheDir, CAMERA_CACHE_FOLDER).apply { mkdirs() }
        val videoFile = File(cacheDir, "vid_${System.currentTimeMillis()}.mp4")
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            videoFile,
        )
        return uri to videoFile
    }

    private fun uniqueToken(): String {
        return "${System.currentTimeMillis()}_${java.util.UUID.randomUUID().toString().take(8)}"
    }

    suspend fun importPickedImage(
        context: Context,
        sourceUri: Uri,
        epochDay: Long,
        folderName: String = FOLDER_NAME,
    ): String? = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, folderName).apply { mkdirs() }
        val targetFile = File(dir, "img_${epochDay}_${uniqueToken()}.jpg")
        runCatching {
            val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(sourceUri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOptions)
            }

            val sampleSize = calculateInSampleSize(
                width = boundsOptions.outWidth,
                height = boundsOptions.outHeight,
                maxDimension = MAX_DIMENSION_PX,
            )

            val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = context.contentResolver.openInputStream(sourceUri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: return@withContext null

            val orientation = readExifOrientation(context, sourceUri)
            val bitmap = applyExifOrientation(decoded, orientation)

            FileOutputStream(targetFile).use { output ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 88, output)
            }
            if (bitmap !== decoded) decoded.recycle()
            bitmap.recycle()
            targetFile.absolutePath
        }.onFailure {
            runCatching { if (targetFile.exists()) targetFile.delete() }
        }.getOrNull()
    }

    suspend fun importNotePhoto(
        context: Context,
        sourceUri: Uri,
        epochDay: Long,
    ): String? = importPickedImage(context, sourceUri, epochDay, NOTE_MEDIA_FOLDER)

    suspend fun importNoteVideo(
        context: Context,
        sourceUri: Uri,
        epochDay: Long,
    ): Pair<String, String?>? = withContext(Dispatchers.IO) {
        val declaredSize = runCatching {
            context.contentResolver.openAssetFileDescriptor(sourceUri, "r")?.use { it.length }
        }.getOrNull()
        if (declaredSize != null && declaredSize > MAX_NOTE_VIDEO_BYTES) {
            return@withContext null
        }

        val dir = File(context.filesDir, NOTE_MEDIA_FOLDER).apply { mkdirs() }
        val token = uniqueToken()
        val targetFile = File(dir, "vid_${epochDay}_$token.mp4")
        runCatching {
            val copiedWithinLimit = context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(targetFile).use { output ->
                    copyStreamWithLimit(input, output, MAX_NOTE_VIDEO_BYTES)
                }
            } ?: return@withContext null

            if (!copiedWithinLimit) {
                runCatching { if (targetFile.exists()) targetFile.delete() }
                return@withContext null
            }

            val thumbPath = extractVideoThumbnail(
                videoPath = targetFile.absolutePath,
                targetDir = dir,
                fileName = "thumb_${epochDay}_$token.jpg",
            )
            targetFile.absolutePath to thumbPath
        }.onFailure {
            runCatching { if (targetFile.exists()) targetFile.delete() }
        }.getOrNull()
    }

    internal fun copyStreamWithLimit(
        input: InputStream,
        output: OutputStream,
        maxBytes: Long = MAX_NOTE_VIDEO_BYTES,
    ): Boolean {
        val buffer = ByteArray(8192)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            if (read.toLong() > maxBytes - total) {
                return false
            }
            output.write(buffer, 0, read)
            total += read
        }
        return true
    }

    internal fun resolveAudioExtension(mime: String?): String {
        val value = mime.orEmpty()
        return when {
            value.contains("mpeg", ignoreCase = true) || value.contains("mp3", ignoreCase = true) -> "mp3"
            value.contains("ogg", ignoreCase = true) -> "ogg"
            value.contains("wav", ignoreCase = true) -> "wav"
            value.contains("flac", ignoreCase = true) -> "flac"
            else -> "m4a"
        }
    }

    suspend fun importAudioFile(
        context: Context,
        sourceUri: Uri,
        epochDay: Long,
    ): String? = withContext(Dispatchers.IO) {
        val declaredSize = runCatching {
            context.contentResolver.openAssetFileDescriptor(sourceUri, "r")?.use { it.length }
        }.getOrNull()
        if (declaredSize != null && declaredSize > MAX_AUDIO_FILE_BYTES) {
            return@withContext null
        }
        val dir = File(context.filesDir, VOICE_FOLDER_NAME).apply { mkdirs() }
        val mime = runCatching { context.contentResolver.getType(sourceUri) }.getOrNull()
        val ext = resolveAudioExtension(mime)
        val targetFile = File(dir, "audio_${epochDay}_${uniqueToken()}.$ext")
        runCatching {
            val copiedWithinLimit = context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(targetFile).use { output ->
                    copyStreamWithLimit(input, output, MAX_AUDIO_FILE_BYTES)
                }
            } ?: return@withContext null
            if (!copiedWithinLimit || targetFile.length() <= 0L) {
                runCatching { if (targetFile.exists()) targetFile.delete() }
                return@withContext null
            }
            targetFile.absolutePath
        }.onFailure {
            runCatching { if (targetFile.exists()) targetFile.delete() }
        }.getOrNull()
    }

    fun extractAudioDurationMillis(filePath: String): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(filePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(0L)
                ?: 0L
        } catch (_: Throwable) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    suspend fun importAlarmSound(
        context: Context,
        sourceUri: Uri,
    ): String? = withContext(Dispatchers.IO) {
        val declaredSize = runCatching {
            context.contentResolver.openAssetFileDescriptor(sourceUri, "r")?.use { it.length }
        }.getOrNull()
        if (declaredSize != null && declaredSize > MAX_ALARM_SOUND_BYTES) {
            return@withContext null
        }
        val dir = File(context.filesDir, ALARM_SOUNDS_FOLDER).apply { mkdirs() }
        val mime = runCatching { context.contentResolver.getType(sourceUri) }.getOrNull()
        val ext = resolveAudioExtension(mime)
        val targetFile = File(dir, "alarm_${uniqueToken()}.$ext")
        runCatching {
            val copiedWithinLimit = context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(targetFile).use { output ->
                    copyStreamWithLimit(input, output, MAX_ALARM_SOUND_BYTES)
                }
            } ?: return@withContext null
            if (!copiedWithinLimit || targetFile.length() <= 0L) {
                runCatching { if (targetFile.exists()) targetFile.delete() }
                return@withContext null
            }
            targetFile.absolutePath
        }.onFailure {
            runCatching { if (targetFile.exists()) targetFile.delete() }
        }.getOrNull()
    }

    fun isOwnedAlarmSoundPath(context: Context, path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        return runCatching {
            val baseDir = File(context.filesDir, ALARM_SOUNDS_FOLDER).canonicalPath + File.separator
            File(path).canonicalPath.startsWith(baseDir)
        }.getOrDefault(false)
    }

    internal fun isOwnedMediaPath(filesDir: File, path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        return runCatching {
            val canonicalTarget = File(path).canonicalPath
            OWNED_MEDIA_FOLDERS.any { folder ->
                val baseDir = File(filesDir, folder).canonicalPath + File.separator
                canonicalTarget.startsWith(baseDir)
            }
        }.getOrDefault(false)
    }

    internal fun isOwnedCameraCachePath(cacheDir: File, path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        return runCatching {
            val baseDir = File(cacheDir, CAMERA_CACHE_FOLDER).canonicalPath + File.separator
            File(path).canonicalPath.startsWith(baseDir)
        }.getOrDefault(false)
    }

    internal fun deleteFileIfOwned(
        filesDir: File,
        cacheDir: File?,
        path: String?,
        allowCameraCache: Boolean = false,
    ): Boolean {
        if (path.isNullOrBlank()) return false
        val allowed = isOwnedMediaPath(filesDir, path) ||
            (allowCameraCache && cacheDir != null && isOwnedCameraCachePath(cacheDir, path))
        if (!allowed) return false
        return runCatching {
            val canonicalFile = File(path).canonicalFile
            canonicalFile.isFile && canonicalFile.delete()
        }.getOrDefault(false)
    }

    suspend fun deleteLocalImage(context: Context, path: String?) = withContext(Dispatchers.IO) {
        if (path.isNullOrBlank()) return@withContext
        LocalBitmapCache.evictPath(path)
        deleteFileIfOwned(
            filesDir = context.filesDir,
            cacheDir = context.cacheDir,
            path = path,
            allowCameraCache = true,
        )
    }

    suspend fun deleteLocalFiles(context: Context, vararg paths: String?) = withContext(Dispatchers.IO) {
        paths.forEach { path ->
            if (!path.isNullOrBlank()) {
                LocalBitmapCache.evictPath(path)
                deleteFileIfOwned(
                    filesDir = context.filesDir,
                    cacheDir = null,
                    path = path,
                    allowCameraCache = false,
                )
            }
        }
    }

    private fun extractVideoThumbnail(
        videoPath: String,
        targetDir: File,
        fileName: String,
    ): String? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(videoPath)
            val frame = retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.frameAtTime
                ?: return null
            val scaled = scaleBitmapDown(frame, MAX_THUMB_PX)
            val thumbFile = File(targetDir, fileName)
            FileOutputStream(thumbFile).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
            }
            if (scaled !== frame) scaled.recycle()
            frame.recycle()
            thumbFile.absolutePath
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun scaleBitmapDown(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxDim && h <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
        return Bitmap.createScaledBitmap(
            bitmap,
            (w * ratio).toInt().coerceAtLeast(1),
            (h * ratio).toInt().coerceAtLeast(1),
            true,
        )
    }

    private fun readExifOrientation(context: Context, uri: Uri): Int {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrDefault(bitmap)
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDimension: Int): Int {
        var sampleSize = 1
        if (width <= 0 || height <= 0) return sampleSize
        while ((width / sampleSize) > maxDimension || (height / sampleSize) > maxDimension) {
            sampleSize *= 2
        }
        return sampleSize
    }

    fun inspectStorageUsage(context: Context): LocalStorageSummary {
        val photosAndVideos = calculateDirectorySize(File(context.filesDir, FOLDER_NAME)) +
            calculateDirectorySize(File(context.filesDir, NOTE_MEDIA_FOLDER))
        val voiceNotes = calculateDirectorySize(File(context.filesDir, VOICE_FOLDER_NAME))
        val alarmSounds = calculateDirectorySize(File(context.filesDir, ALARM_SOUNDS_FOLDER))
        val cameraCache = calculateDirectorySize(File(context.cacheDir, CAMERA_CACHE_FOLDER))
        val backupTempCache = backupTempEntries(context).sumOf { calculateDirectorySize(it) }
        return LocalStorageSummary(
            photosAndVideosBytes = photosAndVideos,
            voiceNotesBytes = voiceNotes,
            alarmSoundsBytes = alarmSounds,
            tempCacheBytes = cameraCache + backupTempCache,
        )
    }

    fun clearTemporaryCache(context: Context): Long {
        var freedBytes = 0L
        val cameraDir = File(context.cacheDir, CAMERA_CACHE_FOLDER)
        if (cameraDir.exists()) {
            freedBytes += calculateDirectorySize(cameraDir)
            cameraDir.deleteRecursively()
        }
        if (!BackupManager.isOperationInFlight) {
            backupTempEntries(context).forEach { entry ->
                freedBytes += calculateDirectorySize(entry)
                entry.deleteRecursively()
            }
        }
        LocalBitmapCache.evictAll()
        return freedBytes
    }

    internal fun calculateDirectorySize(dir: File): Long {
        if (!dir.exists()) return 0L
        if (dir.isFile) return dir.length().coerceAtLeast(0L)
        return dir.listFiles()?.sumOf { calculateDirectorySize(it) } ?: 0L
    }

    private fun backupTempEntries(context: Context): List<File> {
        val prefixes = listOf(
            "mewori_export_",
            "mewori_restore_",
            "mewori_rollback_",
            "mewori_staged_cb_",
            "mewori_emergency_export_",
        )
        return context.cacheDir.listFiles { file ->
            prefixes.any { prefix -> file.name.startsWith(prefix) }
        }?.toList().orEmpty()
    }
}
