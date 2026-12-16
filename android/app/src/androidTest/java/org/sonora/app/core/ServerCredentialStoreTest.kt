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
class ServerCredentialStoreTest {
    @Test
    fun storesOneEncryptedAccountAndRemovesItCompletely() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = ServerCredentialStore(context, "subsonic")
        val account = ServerStoredAccount(
            provider = "subsonic",
            server = "https://music.example.test",
            username = "listener",
            password = "secret-server-password",
            deviceId = "device-1",
            device = "phone",
        )

        try {
            store.clear()
            store.write(account)

            val storedFile = File(
                context.noBackupFilesDir,
                ServerCredentialStore.credentialFile("subsonic"),
            )
            val storedBytes = storedFile.readBytes().toString(Charsets.UTF_8)
            assertFalse(storedBytes.contains(account.password))
            assertEquals(account, store.read())
            assertTrue(store.clear().removed)
            assertNull(store.read())
            assertFalse(storedFile.exists())
            val keyStore = KeyStore.getInstance(ServerCredentialStore.ANDROID_KEY_STORE).apply {
                load(null)
            }
            assertFalse(keyStore.containsAlias(ServerCredentialStore.keyAlias("subsonic")))
        } finally {
            store.clear()
        }
    }

    @Test
    fun everyProviderKeepsItsOwnAccount() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val subsonic = ServerCredentialStore(context, "subsonic")
        val jellyfin = ServerCredentialStore(context, "jellyfin")

        try {
            subsonic.clear()
            jellyfin.clear()
            subsonic.write(
                ServerStoredAccount(
                    provider = "subsonic",
                    server = "https://music.example.test",
                    username = "listener",
                    password = "subsonic-password",
                    deviceId = "",
                    device = "",
                ),
            )

            assertEquals("listener", subsonic.read()?.username)
            assertNull(jellyfin.read())
            assertTrue(
                File(
                    context.noBackupFilesDir,
                    ServerCredentialStore.credentialFile("subsonic"),
                ).exists(),
            )
            assertFalse(
                File(
                    context.noBackupFilesDir,
                    ServerCredentialStore.credentialFile("jellyfin"),
                ).exists(),
            )
        } finally {
            subsonic.clear()
            jellyfin.clear()
        }
    }

    @Test
    fun aPendingSignOutSurvivesProcessDeath() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = ServerCredentialStore(context, "subsonic")

        try {
            store.clear()
            store.write(
                ServerStoredAccount(
                    provider = "subsonic",
                    server = "https://music.example.test",
                    username = "listener",
                    password = "pending-sign-out-password",
                    deviceId = "",
                    device = "",
                ),
            )
            store.beginSignOut()

            val restarted = ServerCredentialStore(context, "subsonic")
            assertEquals(ServerCredentialState.SigningOut, restarted.readState())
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
        val account = ServerStoredAccount(
            provider = "subsonic",
            server = "https://music.example.test",
            username = "listener",
            password = "secret-server-password",
            deviceId = "",
            device = "",
        )

        assertFalse(account.toString().contains("secret-server-password"))
        assertTrue(account.toString().contains("listener"))
    }
}
