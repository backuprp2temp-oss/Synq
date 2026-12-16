package org.sonora.app.core

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.security.KeyStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Pins the encrypted self-hosted account lifecycle on a real device or emulator. */
@RunWith(AndroidJUnit4::class)
class SubsonicCredentialStoreTest {
    @Test
    fun storesOneEncryptedAccountAndRemovesItCompletely() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = SubsonicCredentialStore(context)
        val account = SubsonicStoredAccount(
            server = "https://music.example.test",
            username = "listener",
            password = "secret-server-password",
        )

        try {
            store.clear()
            store.write(account)

            val storedFile = File(
                context.noBackupFilesDir,
                SubsonicCredentialStore.CREDENTIAL_FILE,
            )
            val storedBytes = storedFile.readBytes().toString(Charsets.UTF_8)
            assertFalse(storedBytes.contains(account.password))
            assertEquals(account, store.read())
            assertTrue(store.clear().removed)
            assertNull(store.read())
            assertFalse(storedFile.exists())
            val keyStore = KeyStore.getInstance(SubsonicCredentialStore.ANDROID_KEY_STORE).apply {
                load(null)
            }
            assertFalse(keyStore.containsAlias(SubsonicCredentialStore.KEY_ALIAS))
        } finally {
            store.clear()
        }
    }

    @Test
    fun aPendingSignOutSurvivesProcessDeath() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = SubsonicCredentialStore(context)

        try {
            store.clear()
            store.write(
                SubsonicStoredAccount(
                    server = "https://music.example.test",
                    username = "listener",
                    password = "pending-sign-out-password",
                ),
            )
            store.beginSignOut()

            val restarted = SubsonicCredentialStore(context)
            assertEquals(SubsonicCredentialState.SigningOut, restarted.readState())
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
    fun theStoredAccountKeepsThePasswordOutOfDiagnosticOutput() {
        val account = SubsonicStoredAccount(
            server = "https://music.example.test",
            username = "listener",
            password = "secret-server-password",
        )

        assertFalse(account.toString().contains("secret-server-password"))
        assertTrue(account.toString().contains("listener"))
    }
}
