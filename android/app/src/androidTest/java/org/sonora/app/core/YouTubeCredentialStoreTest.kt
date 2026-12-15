package org.sonora.app.core

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.security.KeyStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.sonora.app.SonoraApplication

/** Pins the encrypted Android credential lifecycle on a real device or emulator. */
@RunWith(AndroidJUnit4::class)
class YouTubeCredentialStoreTest {
    @Test
    fun storesOneEncryptedSessionAndRemovesItCompletely() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = YouTubeCredentialStore(context)
        val session = YouTubeStoredSession(
            cookieHeader = "SID=secret-session-cookie",
            accountId = "profile-1",
            authuser = 2,
            pageId = "page-1",
        )

        try {
            store.clear()
            store.write(session)

            val storedFile = File(
                context.noBackupFilesDir,
                YouTubeCredentialStore.CREDENTIAL_FILE,
            )
            val storedBytes = storedFile.readBytes().toString(Charsets.UTF_8)
            assertFalse(storedBytes.contains(session.cookieHeader))
            assertEquals(session, store.read())
            assertTrue(store.clear().removed)
            assertNull(store.read())
            assertFalse(storedFile.exists())
            val keyStore = KeyStore.getInstance(YouTubeCredentialStore.ANDROID_KEY_STORE).apply {
                load(null)
            }
            assertFalse(keyStore.containsAlias(YouTubeCredentialStore.KEY_ALIAS))
        } finally {
            store.clear()
        }
    }

    @Test
    fun aPendingSignOutSurvivesProcessDeath() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = YouTubeCredentialStore(context)

        try {
            store.clear()
            store.write(
                YouTubeStoredSession(
                    cookieHeader = "SID=pending-sign-out-cookie",
                    accountId = "profile-1",
                    authuser = 2,
                    pageId = "page-1",
                ),
            )
            store.beginSignOut()

            val restarted = YouTubeCredentialStore(context)
            assertEquals(YouTubeCredentialState.SigningOut, restarted.readState())
            val cleanup = restarted.completeSignOut()
            assertTrue(cleanup.fileRemoved)
            assertTrue(cleanup.keyRemoved)
            assertTrue(cleanup.signOutRemoved)
            assertTrue(cleanup.removed)
            assertNull(restarted.read())
        } finally {
            store.clear()
        }
    }

    @Test
    fun failedSignOutCleanupRetainsTheTombstoneAndReportsEachPart() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = YouTubeCredentialStore(context)
        val credentialPath = File(
            context.noBackupFilesDir,
            YouTubeCredentialStore.CREDENTIAL_FILE,
        )
        val signOutPath = File(
            context.noBackupFilesDir,
            YouTubeCredentialStore.SIGN_OUT_FILE,
        )

        credentialPath.deleteRecursively()
        store.clear()
        store.write(
            YouTubeStoredSession(
                cookieHeader = "SID=blocked-sign-out-cookie",
                accountId = "profile-1",
                authuser = 2,
                pageId = "page-1",
            ),
        )
        assertTrue(credentialPath.delete())
        assertTrue(credentialPath.mkdirs())
        File(credentialPath, "keep-the-directory").writeText("blocked cleanup")

        try {
            store.beginSignOut()

            val cleanup = store.completeSignOut()

            assertFalse(cleanup.removed)
            assertFalse(cleanup.fileRemoved)
            assertFalse(cleanup.keyRemoved)
            assertFalse(cleanup.signOutRemoved)
            assertTrue(signOutPath.exists())
            assertEquals(YouTubeCredentialState.SigningOut, store.readState())
        } finally {
            credentialPath.deleteRecursively()
            store.clear()
        }
    }

    @Test
    fun failedCleanupPreservesTheKeyAndAllowsRecovery() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = YouTubeCredentialStore(context)
        val credentialPath = File(
            context.noBackupFilesDir,
            YouTubeCredentialStore.CREDENTIAL_FILE,
        )
        val keyStore = KeyStore.getInstance(YouTubeCredentialStore.ANDROID_KEY_STORE).apply {
            load(null)
        }

        credentialPath.deleteRecursively()
        store.clear()
        store.write(
            YouTubeStoredSession(
                cookieHeader = "SID=recovery-session-cookie",
                accountId = "profile-1",
                authuser = 2,
                pageId = "page-1",
            ),
        )
        assertTrue(credentialPath.delete())
        assertTrue(credentialPath.mkdirs())
        File(credentialPath, "keep-the-directory").writeText("blocked cleanup")

        try {
            val cleanup = store.clear()
            assertFalse(cleanup.removed)
            assertFalse(cleanup.fileRemoved)
            assertFalse(cleanup.keyRemoved)
            assertTrue(credentialPath.exists())
            assertTrue(
                File(context.noBackupFilesDir, YouTubeCredentialStore.SIGN_OUT_FILE).exists(),
            )
            assertTrue(keyStore.containsAlias(YouTubeCredentialStore.KEY_ALIAS))
        } finally {
            credentialPath.deleteRecursively()
            store.clear()
        }

        assertFalse(keyStore.containsAlias(YouTubeCredentialStore.KEY_ALIAS))
    }

    @Test
    fun aRecoverableAtomicArtifactKeepsTheKeystoreKey() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = YouTubeCredentialStore(context)
        val credentialPath = File(
            context.noBackupFilesDir,
            YouTubeCredentialStore.CREDENTIAL_FILE,
        )
        val backupPath = File("${credentialPath.path}.bak")

        waitForApplicationInitialization(context)
        removeCredentialArtifacts(context.noBackupFilesDir)
        try {
            store.clear()
            store.write(
                YouTubeStoredSession(
                    cookieHeader = "SID=recoverable-artifact-cookie",
                    accountId = "profile-1",
                    authuser = 2,
                    pageId = "page-1",
                ),
            )
            val encryptedBytes = credentialPath.readBytes()
            assertTrue(credentialPath.delete())
            // API 26 restores .bak over the base path before opening it, so keep that path
            // occupied while preserving the encrypted backup.
            assertTrue(credentialPath.mkdirs())
            File(credentialPath, "blocked-base").writeText("keep the base path unavailable")
            backupPath.writeBytes(encryptedBytes)

            val state = store.readState()

            assertTrue(state is YouTubeCredentialState.Unavailable)
            assertTrue(backupPath.exists())
            val keyStore = KeyStore.getInstance(YouTubeCredentialStore.ANDROID_KEY_STORE).apply {
                load(null)
            }
            assertTrue(keyStore.containsAlias(YouTubeCredentialStore.KEY_ALIAS))
        } finally {
            removeCredentialArtifacts(context.noBackupFilesDir)
            store.clear()
        }

        val keyStore = KeyStore.getInstance(YouTubeCredentialStore.ANDROID_KEY_STORE).apply {
            load(null)
        }
        assertFalse(keyStore.containsAlias(YouTubeCredentialStore.KEY_ALIAS))
    }

    private fun waitForApplicationInitialization(context: Context) {
        val application = context.applicationContext as SonoraApplication
        runBlocking {
            withTimeout(30_000) {
                application.coreClient.status.first { status ->
                    status.state == CoreState.Ready || status.state is CoreState.Failed
                }
            }
        }
    }

    private fun removeCredentialArtifacts(directory: File) {
        listOf(
            YouTubeCredentialStore.CREDENTIAL_FILE,
            YouTubeCredentialStore.SIGN_OUT_FILE,
        ).forEach { baseName ->
            listOf("", ".bak", ".new", ".bak.bak").forEach { suffix ->
                File(directory, "$baseName$suffix").deleteRecursively()
            }
        }
    }
}
