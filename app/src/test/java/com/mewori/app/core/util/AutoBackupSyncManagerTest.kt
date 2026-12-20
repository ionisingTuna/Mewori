package com.mewori.app.core.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoBackupSyncManagerTest {

    @Test
    fun `shouldPromptAutoImport returns false when remote file is empty`() {
        assertFalse(
            AutoBackupSyncManager.shouldPromptAutoImport(
                remoteLastModifiedMillis = 10_000L,
                remoteSizeBytes = 0L,
                lastExportedAtMillis = 5_000L,
                lastSyncSignature = null,
            ),
        )
    }

    @Test
    fun `shouldPromptAutoImport returns false when signature matches last exported or ignored file`() {
        val sig = AutoBackupSyncManager.buildSignature(20_000L, 4096L)
        assertFalse(
            AutoBackupSyncManager.shouldPromptAutoImport(
                remoteLastModifiedMillis = 20_000L,
                remoteSizeBytes = 4096L,
                lastExportedAtMillis = 10_000L,
                lastSyncSignature = sig,
            ),
        )
    }

    @Test
    fun `shouldPromptAutoImport returns true when remote file is newer beyond skew tolerance`() {
        val oldSig = AutoBackupSyncManager.buildSignature(10_000L, 2048L)
        assertTrue(
            AutoBackupSyncManager.shouldPromptAutoImport(
                remoteLastModifiedMillis = 15_000L,
                remoteSizeBytes = 2500L,
                lastExportedAtMillis = 10_000L,
                lastSyncSignature = oldSig,
            ),
        )
    }

    @Test
    fun `shouldPromptAutoImport returns false when remote file is older or within skew tolerance`() {
        assertFalse(
            AutoBackupSyncManager.shouldPromptAutoImport(
                remoteLastModifiedMillis = 11_000L,
                remoteSizeBytes = 2500L,
                lastExportedAtMillis = 10_000L,
                lastSyncSignature = null,
            ),
        )
        assertFalse(
            AutoBackupSyncManager.shouldPromptAutoImport(
                remoteLastModifiedMillis = 9_000L,
                remoteSizeBytes = 2500L,
                lastExportedAtMillis = 10_000L,
                lastSyncSignature = null,
            ),
        )
    }

    @Test
    fun `shouldPromptAutoImport returns true on fresh device with existing remote backup`() {
        assertTrue(
            AutoBackupSyncManager.shouldPromptAutoImport(
                remoteLastModifiedMillis = 15_000L,
                remoteSizeBytes = 8192L,
                lastExportedAtMillis = null,
                lastSyncSignature = null,
            ),
        )
    }
}
