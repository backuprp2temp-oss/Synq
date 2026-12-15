package org.sonora.app.core

import javax.crypto.KeyGenerator
import javax.crypto.AEADBadTagException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pins the authenticated encryption used for the stored YouTube browser session. */
class CredentialCipherTest {
    @Test
    fun encryptedCredentialsRoundTrip() {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val plaintext = "SAPISID=secret; __Secure-1PSID=value".toByteArray()

        val encrypted = CredentialCipher.encrypt(plaintext, key)
        val decrypted = CredentialCipher.decrypt(encrypted.ciphertext, encrypted.iv, key)

        assertArrayEquals(plaintext, decrypted)
    }

    @Test
    fun aChangedCiphertextIsRejected() {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val encrypted = CredentialCipher.encrypt("secret".toByteArray(), key)
        val changed = encrypted.ciphertext.copyOf().also { it[0] = (it[0].toInt() xor 1).toByte() }

        assertThrows(AEADBadTagException::class.java) {
            CredentialCipher.decrypt(changed, encrypted.iv, key)
        }
    }

    @Test
    fun storedSessionDiagnosticsRedactTheCookieHeader() {
        val session = YouTubeStoredSession(
            cookieHeader = "SAPISID=secret",
            accountId = "profile-1",
            authuser = 0,
            pageId = null,
        )

        assertFalse(session.toString().contains("secret"))
        assertTrue(session.toString().contains("redacted"))
    }
}
