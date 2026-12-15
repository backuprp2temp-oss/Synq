package org.sonora.app.core

import org.junit.Assert.assertEquals
import org.junit.Test

/** Pins the rule that only an explicit credential rejection removes a stored session. */
class StoredSessionPolicyTest {
    @Test
    fun `an explicit authentication failure removes the stored session`() {
        val error = SonoraCoreException(
            message = "The browser session was rejected",
            code = "authentication",
        )

        assertEquals(
            StoredSessionDisposition.REMOVE,
            storedSessionDisposition(error),
        )
    }

    @Test
    fun `a transient provider failure keeps the stored session`() {
        val error = SonoraCoreException(
            message = "The provider was busy",
            code = "rate_limited",
            retryable = true,
        )

        assertEquals(
            StoredSessionDisposition.KEEP,
            storedSessionDisposition(error),
        )
    }

    @Test
    fun `an unknown provider failure keeps the stored session`() {
        val error = SonoraCoreException(
            message = "The provider changed its response",
            code = "provider",
        )

        assertEquals(
            StoredSessionDisposition.KEEP,
            storedSessionDisposition(error),
        )
    }
}
