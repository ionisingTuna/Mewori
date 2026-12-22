package com.mewori.app.core.util

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files

class LocalPhotoStorageTest {

    @Test
    fun calculateDirectorySize_sumsNestedFilesAndHandlesMissing() {
        val tempDir = Files.createTempDirectory("mewori_storage_test").toFile()
        try {
            val missing = File(tempDir, "does_not_exist")
            assertEquals(0L, LocalPhotoStorage.calculateDirectorySize(missing))

            val f1 = File(tempDir, "photo.jpg").apply { writeBytes(ByteArray(128)) }
            val sub = File(tempDir, "nested").apply { mkdirs() }
            File(sub, "voice.m4a").apply { writeBytes(ByteArray(256)) }

            assertEquals(128L, LocalPhotoStorage.calculateDirectorySize(f1))
            assertEquals(384L, LocalPhotoStorage.calculateDirectorySize(tempDir))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun localStorageSummary_excludesTempCacheFromTotalMediaBytes() {
        val summary = LocalStorageSummary(
            photosAndVideosBytes = 1_000L,
            voiceNotesBytes = 500L,
            alarmSoundsBytes = 250L,
            tempCacheBytes = 4_000L,
        )
        assertEquals(1_750L, summary.totalMediaBytes)
    }

    @Test
    fun copyStreamWithLimit_allowsExactLimitAndRejectsOversizedStream() {
        val exactPayload = ByteArray(10_000) { (it % 251).toByte() }
        val exactOut = ByteArrayOutputStream()
        assertTrue(
            LocalPhotoStorage.copyStreamWithLimit(
                input = ByteArrayInputStream(exactPayload),
                output = exactOut,
                maxBytes = exactPayload.size.toLong(),
            ),
        )
        assertArrayEquals(exactPayload, exactOut.toByteArray())

        val oversizedPayload = ByteArray(10_001) { (it % 251).toByte() }
        val oversizedOut = ByteArrayOutputStream()
        assertFalse(
            LocalPhotoStorage.copyStreamWithLimit(
                input = ByteArrayInputStream(oversizedPayload),
                output = oversizedOut,
                maxBytes = 10_000L,
            ),
        )
    }

    @Test
    fun deleteFileIfOwned_allowsOnlyKnownMediaFoldersAndBlocksExternalTraversalOrSymlink() {
        val rootDir = Files.createTempDirectory("mewori_delete_guard_test").toFile()
        try {
            val filesDir = File(rootDir, "files").apply { mkdirs() }
            val cacheDir = File(rootDir, "cache").apply { mkdirs() }
            val dbDir = File(rootDir, "databases").apply { mkdirs() }

            val dbFile = File(dbDir, "mewori.db").apply { writeText("sqlite") }
            val prefsFile = File(File(filesDir, "datastore").apply { mkdirs() }, "mewori.pb").apply {
                writeText("prefs")
            }
            val siblingEvilFile = File(File(filesDir, "page_images_evil").apply { mkdirs() }, "x.jpg").apply {
                writeText("sibling")
            }
            val pageImgDir = File(filesDir, "page_images").apply { mkdirs() }
            val pageImg = File(pageImgDir, "bg.jpg").apply { writeText("img") }
            val noteMedia = File(File(filesDir, "note_media").apply { mkdirs() }, "v.mp4").apply { writeText("vid") }
            val voiceNote = File(File(filesDir, "voice_notes").apply { mkdirs() }, "a.m4a").apply { writeText("aud") }
            val alarmSound = File(File(filesDir, "alarm_sounds").apply { mkdirs() }, "b.mp3").apply { writeText("snd") }
            val cameraCapture = File(File(cacheDir, "camera_captures").apply { mkdirs() }, "cam.jpg").apply {
                writeText("cam")
            }
            val otherCache = File(File(cacheDir, "other").apply { mkdirs() }, "keep.bin").apply { writeText("keep") }

            // Owned media files can be deleted
            assertTrue(LocalPhotoStorage.deleteFileIfOwned(filesDir, cacheDir, pageImg.absolutePath))
            assertFalse(pageImg.exists())
            assertTrue(LocalPhotoStorage.deleteFileIfOwned(filesDir, cacheDir, noteMedia.absolutePath))
            assertFalse(noteMedia.exists())
            assertTrue(LocalPhotoStorage.deleteFileIfOwned(filesDir, cacheDir, voiceNote.absolutePath))
            assertFalse(voiceNote.exists())
            assertTrue(LocalPhotoStorage.deleteFileIfOwned(filesDir, cacheDir, alarmSound.absolutePath))
            assertFalse(alarmSound.exists())

            // Camera cache file is blocked unless explicitly allowed
            assertFalse(
                LocalPhotoStorage.deleteFileIfOwned(
                    filesDir,
                    cacheDir,
                    cameraCapture.absolutePath,
                    allowCameraCache = false,
                ),
            )
            assertTrue(cameraCapture.exists())
            assertTrue(
                LocalPhotoStorage.deleteFileIfOwned(
                    filesDir,
                    cacheDir,
                    cameraCapture.absolutePath,
                    allowCameraCache = true,
                ),
            )
            assertFalse(cameraCapture.exists())

            // External files, datastore, sibling prefix, traversal, directory, and symlink must all be blocked
            assertFalse(LocalPhotoStorage.deleteFileIfOwned(filesDir, cacheDir, dbFile.absolutePath, allowCameraCache = true))
            assertTrue(dbFile.exists())

            assertFalse(LocalPhotoStorage.deleteFileIfOwned(filesDir, cacheDir, prefsFile.absolutePath, allowCameraCache = true))
            assertTrue(prefsFile.exists())

            assertFalse(LocalPhotoStorage.deleteFileIfOwned(filesDir, cacheDir, siblingEvilFile.absolutePath, allowCameraCache = true))
            assertTrue(siblingEvilFile.exists())

            assertFalse(LocalPhotoStorage.deleteFileIfOwned(filesDir, cacheDir, otherCache.absolutePath, allowCameraCache = true))
            assertTrue(otherCache.exists())

            val traversalPath = File(pageImgDir, "../../databases/mewori.db").path
            assertFalse(LocalPhotoStorage.deleteFileIfOwned(filesDir, cacheDir, traversalPath, allowCameraCache = true))
            assertTrue(dbFile.exists())

            assertFalse(LocalPhotoStorage.deleteFileIfOwned(filesDir, cacheDir, pageImgDir.absolutePath, allowCameraCache = true))
            assertTrue(pageImgDir.exists())

            val symlinkToDb = File(pageImgDir, "link.jpg")
            Files.createSymbolicLink(symlinkToDb.toPath(), dbFile.toPath())
            assertFalse(LocalPhotoStorage.deleteFileIfOwned(filesDir, cacheDir, symlinkToDb.absolutePath, allowCameraCache = true))
            assertTrue(dbFile.exists())
        } finally {
            rootDir.deleteRecursively()
        }
    }

    @Test
    fun resolveAudioExtension_mapsCommonAudioMimeTypesAndFallsBackToM4a() {
        assertEquals("mp3", LocalPhotoStorage.resolveAudioExtension("audio/mpeg"))
        assertEquals("mp3", LocalPhotoStorage.resolveAudioExtension("audio/mp3"))
        assertEquals("ogg", LocalPhotoStorage.resolveAudioExtension("audio/ogg"))
        assertEquals("wav", LocalPhotoStorage.resolveAudioExtension("audio/wav"))
        assertEquals("flac", LocalPhotoStorage.resolveAudioExtension("audio/flac"))
        assertEquals("m4a", LocalPhotoStorage.resolveAudioExtension("audio/mp4"))
        assertEquals("m4a", LocalPhotoStorage.resolveAudioExtension(null))
    }

    @Test
    fun nonCancellableFinallyCleanup_deletesCameraTempFileEvenWhenParentCoroutineIsCancelled() = runBlocking {
        val rootDir = Files.createTempDirectory("mewori_noncancellable_cleanup").toFile()
        try {
            val filesDir = File(rootDir, "files").apply { mkdirs() }
            val cacheDir = File(rootDir, "cache").apply { mkdirs() }
            val camTemp = File(File(cacheDir, "camera_captures").apply { mkdirs() }, "cam_temp.jpg").apply {
                writeText("raw-capture")
            }

            val job = launch(Dispatchers.Default) {
                try {
                    delay(5_000L)
                } finally {
                    withContext(NonCancellable) {
                        withContext(Dispatchers.IO) {
                            LocalPhotoStorage.deleteFileIfOwned(
                                filesDir = filesDir,
                                cacheDir = cacheDir,
                                path = camTemp.absolutePath,
                                allowCameraCache = true,
                            )
                        }
                    }
                }
            }
            delay(30L)
            job.cancel(CancellationException("screen left"))
            job.join()

            assertFalse(camTemp.exists())
        } finally {
            rootDir.deleteRecursively()
        }
    }
}
