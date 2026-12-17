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
 * Pins the native bridge's handling of playlist folders on a real device or emulator.
 *
 * The guest session files no playlists into folders, so the bridge refuses every request.
 * The refusal names the missing capability, which proves the request crossed the boundary
 * and was read, rather than that it could not be read at all.
 */
@RunWith(AndroidJUnit4::class)
class PlaylistOutlineBridgeTest {
    @Test
    fun readingTheOutlineIsRefusedByAProviderWithoutFolders() {
        readyCore()

        val raw = SonoraCore.nativePlaylistOutline()

        assertTrue(raw.contains("the provider cannot file playlists into folders"))
        assertTrue(raw.contains("\"ok\":false"))
    }

    @Test
    fun makingAFolderIsRefusedByAProviderWithoutFolders() {
        readyCore()

        val raw = SonoraCore.nativeCreatePlaylistFolder("Road Trip", null)

        assertTrue(raw.contains("the provider cannot make playlist folders"))
    }

    @Test
    fun renamingAFolderIsRefusedByAProviderWithoutFolders() {
        readyCore()

        val raw = SonoraCore.nativeRenamePlaylistFolder("folder-2", "Night")

        assertTrue(raw.contains("the provider cannot change playlist folders"))
    }

    @Test
    fun deletingAFolderIsRefusedByAProviderWithoutFolders() {
        readyCore()

        val raw = SonoraCore.nativeDeletePlaylistFolder("folder-2")

        assertTrue(raw.contains("the provider cannot change playlist folders"))
    }

    @Test
    fun movingIntoAFolderIsRefusedByAProviderWithoutFolders() {
        readyCore()

        val raw = SonoraCore.nativeMoveToFolder("playlist", "playlist-5", "folder-2")

        assertTrue(raw.contains("the provider cannot file playlists into folders"))
    }

    @Test
    fun movingSomethingThatIsNotAPlaylistIsRefused() {
        readyCore()

        val raw = SonoraCore.nativeMoveToFolder("song", "track-5", "folder-2")

        assertTrue(raw.contains("is not something that sits in a playlist folder"))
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
