package com.mewori.app.ui.components

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraCaptureControllerTest {

    @Test
    fun runCameraImportWithCleanup_happyPathDeletesTempAndKeepsImported() = runBlocking {
        val deletedTemp = mutableListOf<String?>()
        val deletedOrphans = mutableListOf<List<String?>>()
        var persistedValue: String? = null

        val ok = runCameraImportWithCleanup(
            tempFilePath = "/tmp/cam.jpg",
            importMedia = { "saved.jpg" to listOf("/files/note_photos/saved.jpg") },
            persistMedia = { persistedValue = it },
            deleteTempFile = { deletedTemp += it },
            deleteOrphanFiles = { deletedOrphans += it },
        )

        assertTrue(ok)
        assertEquals("saved.jpg", persistedValue)
        assertEquals(listOf("/tmp/cam.jpg"), deletedTemp)
        assertTrue(deletedOrphans.isEmpty())
    }

    @Test
    fun runCameraImportWithCleanup_nullImportDeletesTempOnly() = runBlocking {
        val deletedTemp = mutableListOf<String?>()
        val deletedOrphans = mutableListOf<List<String?>>()
        var persistCalled = false

        val ok = runCameraImportWithCleanup<String>(
            tempFilePath = "/tmp/cam.jpg",
            importMedia = { null },
            persistMedia = { persistCalled = true },
            deleteTempFile = { deletedTemp += it },
            deleteOrphanFiles = { deletedOrphans += it },
        )

        assertFalse(ok)
        assertFalse(persistCalled)
        assertEquals(listOf("/tmp/cam.jpg"), deletedTemp)
        assertTrue(deletedOrphans.isEmpty())
    }

    @Test
    fun runCameraImportWithCleanup_persistFailureDeletesTempAndOrphans() = runBlocking {
        val deletedTemp = mutableListOf<String?>()
        val deletedOrphans = mutableListOf<List<String?>>()

        val thrown = runCatching {
            runCameraImportWithCleanup(
                tempFilePath = "/tmp/cam.mp4",
                importMedia = {
                    ("v.mp4" to "t.jpg") to listOf("/files/note_videos/v.mp4", "/files/note_videos/t.jpg")
                },
                persistMedia = { throw IllegalStateException("DB failed") },
                deleteTempFile = { deletedTemp += it },
                deleteOrphanFiles = { deletedOrphans += it },
            )
        }.exceptionOrNull()

        assertTrue(thrown is IllegalStateException)
        assertEquals(listOf("/tmp/cam.mp4"), deletedTemp)
        assertEquals(
            listOf(listOf("/files/note_videos/v.mp4", "/files/note_videos/t.jpg")),
            deletedOrphans,
        )
    }

    @Test
    fun runCameraImportWithCleanup_cancellationMidPersistStillCleansUpNonCancellably() = runBlocking {
        val deletedTemp = mutableListOf<String?>()
        val deletedOrphans = mutableListOf<List<String?>>()
        val enteredPersist = CompletableDeferred<Unit>()
        val cleanupFinished = CompletableDeferred<Unit>()

        val job = launch(Dispatchers.Default) {
            try {
                runCameraImportWithCleanup(
                    tempFilePath = "/tmp/cam.jpg",
                    importMedia = { "saved.jpg" to listOf("/files/note_photos/saved.jpg") },
                    persistMedia = {
                        enteredPersist.complete(Unit)
                        CompletableDeferred<Unit>().await()
                    },
                    deleteTempFile = { deletedTemp += it },
                    deleteOrphanFiles = {
                        deletedOrphans += it
                        cleanupFinished.complete(Unit)
                    },
                )
            } catch (_: CancellationException) {
                // Expected cancellation
            }
        }

        enteredPersist.await()
        job.cancel()
        cleanupFinished.await()
        job.join()

        assertEquals(listOf("/tmp/cam.jpg"), deletedTemp)
        assertEquals(listOf(listOf("/files/note_photos/saved.jpg")), deletedOrphans)
    }
}
