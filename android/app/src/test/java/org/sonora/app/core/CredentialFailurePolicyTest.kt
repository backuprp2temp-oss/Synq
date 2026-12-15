package org.sonora.app.core

import java.io.IOException
import javax.crypto.AEADBadTagException
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pins which encrypted-credential failures may destroy recoverable material. */
class CredentialFailurePolicyTest {
    @Test
    fun `an unreadable envelope is permanent corruption`() {
        assertFalse(credentialFailureIsTransient(SerializationException("broken envelope")))
    }

    @Test
    fun `a failed authentication tag is permanent corruption`() {
        assertFalse(credentialFailureIsTransient(AEADBadTagException()))
    }

    @Test
    fun `an invalid encoded value is permanent corruption`() {
        assertFalse(credentialFailureIsTransient(IllegalArgumentException("invalid base64")))
    }

    @Test
    fun `an io failure keeps the credential for a later retry`() {
        assertTrue(credentialFailureIsTransient(IOException("storage is busy")))
    }

    @Test
    fun `an unknown platform failure keeps the credential for a later retry`() {
        assertTrue(credentialFailureIsTransient(IllegalStateException("keystore is busy")))
    }

    @Test
    fun `a complete credential cleanup has no storage failure`() {
        val failure = credentialCleanupFailure(
            YouTubeCredentialClearResult(
                fileRemoved = true,
                keyRemoved = true,
                signOutRemoved = true,
            ),
        )

        assertNull(failure)
    }

    @Test
    fun `an incomplete credential cleanup is reported as a storage failure`() {
        val failure = credentialCleanupFailure(
            YouTubeCredentialClearResult(
                fileRemoved = false,
                keyRemoved = true,
                signOutRemoved = false,
            ),
        )

        assertEquals("storage", failure?.code)
        assertTrue(failure?.message?.contains("fileRemoved=false") == true)
        assertTrue(failure?.message?.contains("keyRemoved=true") == true)
        assertTrue(failure?.message?.contains("signOutRemoved=false") == true)
    }

    @Test
    fun `a retained tombstone keeps credential cleanup incomplete`() {
        val result = YouTubeCredentialClearResult(
            fileRemoved = true,
            keyRemoved = true,
            signOutRemoved = false,
        )

        assertFalse(result.removed)
        assertEquals("storage", credentialCleanupFailure(result)?.code)
    }

    @Test
    fun `a credential is absent only when every atomic artifact is absent`() {
        assertTrue(credentialArtifactsAreAbsent(false, false, false))
        assertFalse(credentialArtifactsAreAbsent(true, false, false))
        assertFalse(credentialArtifactsAreAbsent(false, true, false))
        assertFalse(credentialArtifactsAreAbsent(false, false, true))
    }
}
