package com.mewori.app.core.util

import org.junit.Assert.assertEquals
import org.junit.Test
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
}
