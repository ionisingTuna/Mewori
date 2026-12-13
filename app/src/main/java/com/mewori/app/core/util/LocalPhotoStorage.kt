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

object LocalPhotoStorage {

    private const val FOLDER_NAME = "page_images"
    private const val NOTE_MEDIA_FOLDER = "note_media"
    private const val VOICE_FOLDER_NAME = "voice_notes"
    private const val ALARM_SOUNDS_FOLDER = "alarm_sounds"
    private const val CAMERA_CACHE_FOLDER = "camera_captures"
    private const val MAX_DIMENSION_PX = 1600
    private const val MAX_THUMB_PX = 480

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
        val dir = File(context.filesDir, NOTE_MEDIA_FOLDER).apply { mkdirs() }
        val token = uniqueToken()
        val targetFile = File(dir, "vid_${epochDay}_$token.mp4")
        runCatching {
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(targetFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext null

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

    suspend fun importAudioFile(
        context: Context,
        sourceUri: Uri,
        epochDay: Long,
    ): String? = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, VOICE_FOLDER_NAME).apply { mkdirs() }
        val targetFile = File(dir, "audio_${epochDay}_${uniqueToken()}.m4a")
        runCatching {
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(targetFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext null
            targetFile.absolutePath
        }.onFailure {
            runCatching { if (targetFile.exists()) targetFile.delete() }
        }.getOrNull()
    }

    suspend fun importAlarmSound(
        context: Context,
        sourceUri: Uri,
    ): String? = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, ALARM_SOUNDS_FOLDER).apply { mkdirs() }
        val mime = runCatching { context.contentResolver.getType(sourceUri) }.getOrNull().orEmpty()
        val ext = when {
            mime.contains("mpeg", ignoreCase = true) || mime.contains("mp3", ignoreCase = true) -> "mp3"
            mime.contains("ogg", ignoreCase = true) -> "ogg"
            mime.contains("wav", ignoreCase = true) -> "wav"
            mime.contains("flac", ignoreCase = true) -> "flac"
            else -> "m4a"
        }
        val targetFile = File(dir, "alarm_${uniqueToken()}.$ext")
        runCatching {
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(targetFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext null
            if (targetFile.length() <= 0L) {
                targetFile.delete()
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

    suspend fun deleteLocalImage(path: String?) = withContext(Dispatchers.IO) {
        if (path.isNullOrBlank()) return@withContext
        LocalBitmapCache.evictPath(path)
        runCatching {
            val file = File(path)
            if (file.exists()) file.delete()
        }
    }

    suspend fun deleteLocalFiles(vararg paths: String?) = withContext(Dispatchers.IO) {
        paths.forEach { path ->
            if (!path.isNullOrBlank()) {
                LocalBitmapCache.evictPath(path)
                runCatching {
                    val file = File(path)
                    if (file.exists()) file.delete()
                }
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
}
