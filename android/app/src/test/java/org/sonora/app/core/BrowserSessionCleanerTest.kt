package org.sonora.app.core

import java.util.concurrent.atomic.AtomicBoolean
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pins the missing-WebView-provider fallback used by browser-session cleanup. */
class BrowserSessionCleanerTest {
    @Test
    fun `a missing WebView provider is recognized`() {
        assertTrue(isMissingWebViewProvider(MissingWebViewPackageException()))
    }

    @Test
    fun `another browser failure is not treated as a missing provider`() {
        assertFalse(isMissingWebViewProvider(IllegalStateException("broken")))
    }

    @Test
    fun `only account-flow origins are cleared`() {
        assertTrue(isAccountFlowOrigin("https://accounts.google.com"))
        assertTrue(isAccountFlowOrigin("https://music.youtube.com/"))
        assertFalse(isAccountFlowOrigin("https://example.test"))
    }

    @Test
    fun `account-flow cookies use their provider domain`() {
        assertEquals(".google.com", accountFlowCookieDomain("https://accounts.google.com/"))
        assertEquals(".youtube.com", accountFlowCookieDomain("https://music.youtube.com/"))
        assertNull(accountFlowCookieDomain("https://example.test/"))
    }

    @Test
    fun `browser cleanup reports its result exactly once`() {
        val completed = AtomicBoolean(false)
        val failures = mutableListOf<Throwable?>()

        completeOnce(completed, { failure -> failures += failure }, null)
        completeOnce(completed, { failure -> failures += failure }, IllegalStateException("late"))

        assertEquals(1, failures.size)
        assertNull(failures.single())
    }

    private class MissingWebViewPackageException : Exception()
}
