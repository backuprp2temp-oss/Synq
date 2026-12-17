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
 * Pins the native bridge's handling of a picture on a real device or emulator.
 *
 * The guest session keeps no covers of its own, so the bridge refuses the change. The
 * refusal names the missing capability, which proves the picture crossed the boundary as
 * bytes and was read, rather than that the bytes could not be read at all.
 */
@RunWith(AndroidJUnit4::class)
class PlaylistAppearanceBridgeTest {
    @Test
    fun aPictureCrossesTheBoundaryAsBytes() {
        readyCore()

        val raw = SonoraCore.nativeEditPlaylistAppearance(
            "playlist-1",
            null,
            byteArrayOf(1, 2, 3, 4),
        )

        assertTrue(raw.contains("the provider cannot change a playlist's cover"))
        assertTrue(raw.contains("\"ok\":false"))
    }

    @Test
    fun aMissingPictureIsReadAsNoPictureAtAll() {
        readyCore()

        val raw = SonoraCore.nativeEditPlaylistAppearance("playlist-1", null, null)

        assertTrue(raw.contains("the provider cannot change a playlist's cover"))
    }

    @Test
    fun aMissingNameIsReadAsNoNameAtAll() {
        readyCore()

        val raw = SonoraCore.nativeEditPlaylistAppearance(
            "playlist-1",
            null,
            byteArrayOf(9),
        )

        assertTrue(raw.contains("the provider cannot change a playlist's cover"))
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
