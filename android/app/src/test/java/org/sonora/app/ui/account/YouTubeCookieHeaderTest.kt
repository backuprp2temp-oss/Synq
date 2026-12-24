package org.sonora.app.ui.account

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pins the narrow cookie scope used by the Android browser handoff. */
class YouTubeCookieHeaderTest {
    @Test
    fun `keeps only browser name value pairs`() {
        val header = youTubeCookieHeader(
            "SID=abc; __Secure-3PAPISID=proof; PREF=f1; malformed; =empty",
        )

        assertEquals("SID=abc; __Secure-3PAPISID=proof; PREF=f1", header)
    }

    @Test
    fun `keeps duplicate cookie names instead of choosing one scope`() {
        val header = youTubeCookieHeader("SID=first; SID=second")

        assertEquals("SID=first; SID=second", header)
    }

    @Test
    fun `an absent browser cookie becomes an empty header`() {
        assertEquals("", youTubeCookieHeader(null))
    }

    @Test
    fun `detects signed-in youtube auth cookies only`() {
        assertFalse(hasYouTubeAuthCookie(""))
        assertFalse(hasYouTubeAuthCookie("PREF=f1; VISITOR_INFO1_LIVE=xyz"))
        assertTrue(hasYouTubeAuthCookie("PREF=f1; SAPISID=abc"))
        assertTrue(hasYouTubeAuthCookie("PREF=f1; __Secure-3PAPISID=proof"))
        assertTrue(hasYouTubeAuthCookie("__Secure-1PAPISID=proof"))
    }
}
