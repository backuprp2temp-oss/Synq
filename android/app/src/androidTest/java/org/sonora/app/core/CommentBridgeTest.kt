package org.sonora.app.core

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.sonora.app.SonoraApplication

/**
 * Pins the native bridge's handling of the comments a listener takes part in.
 *
 * The guest session neither counts likes on comments nor takes comments, so the bridge
 * refuses every request. The refusal names the missing capability, which proves the request
 * crossed the boundary and was read, rather than that it could not be read at all.
 */
@RunWith(AndroidJUnit4::class)
class CommentBridgeTest {
    @Test
    fun likingACommentIsRefusedByAProviderWithoutLikes() {
        readyCore()

        val raw = SonoraCore.nativeSetCommentLiked("track-1", "comment-1", true)

        assertTrue(raw.contains("the provider cannot like comments"))
        assertTrue(raw.contains("\"ok\":false"))
    }

    @Test
    fun writingACommentIsRefusedByAProviderWithoutComments() {
        readyCore()

        val raw = SonoraCore.nativePostComment("track-1", """{"body":"A good song"}""")

        assertTrue(raw.contains("the provider cannot take comments"))
    }

    @Test
    fun deletingACommentIsRefusedByAProviderWithoutComments() {
        readyCore()

        val raw = SonoraCore.nativeDeleteComment("track-1", "comment-1")

        assertTrue(raw.contains("the provider cannot take comments"))
    }

    /** Starts the native core and waits for it to be ready. */
    private fun readyCore() {
        val application = InstrumentationRegistry.getInstrumentation()
            .targetContext
            .applicationContext as SonoraApplication
        val status = runBlocking { application.coreClient.initialize() }
        assertEquals(CoreState.Ready, status.state)
    }
}
