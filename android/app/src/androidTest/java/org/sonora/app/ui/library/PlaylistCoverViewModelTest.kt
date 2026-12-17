package org.sonora.app.ui.library

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.sonora.app.SonoraApplication

/**
 * Pins the reading of a picture the listener chose on a real device or emulator.
 *
 * The guest session keeps no covers of its own, so the provider refuses the change. The
 * refusal names the missing capability, which proves the picture was read from the place
 * the listener chose it in and carried across the boundary, rather than that it could not
 * be read at all.
 */
@RunWith(AndroidJUnit4::class)
class PlaylistCoverViewModelTest {
    @Test
    fun aPickedPictureIsReadAndHandedToTheProvider() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val application = context.applicationContext as SonoraApplication
        val picture = File(context.cacheDir, "cover.png").apply {
            writeBytes(byteArrayOf(1, 2, 3, 4))
        }
        val viewModel = LibraryActionsViewModel(application)

        val message: LibraryMessage = runBlocking {
            val waiting = async(start = CoroutineStart.UNDISPATCHED) {
                viewModel.messages.first()
            }
            viewModel.setPlaylistCover("playlist-1", "A Playlist", Uri.fromFile(picture))
            withTimeout(30_000) { waiting.await() }
        }

        assertTrue(message is LibraryMessage.Failed)
        assertEquals(
            "the provider cannot change a playlist's cover",
            (message as LibraryMessage.Failed).detail,
        )
    }

    @Test
    fun aPictureThatCannotBeReadIsRefusedBeforeItReachesTheProvider() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val application = context.applicationContext as SonoraApplication
        val viewModel = LibraryActionsViewModel(application)

        val message: LibraryMessage = runBlocking {
            val waiting = async(start = CoroutineStart.UNDISPATCHED) {
                viewModel.messages.first()
            }
            viewModel.setPlaylistCover(
                "playlist-1",
                "A Playlist",
                Uri.fromFile(File(context.cacheDir, "missing.png")),
            )
            withTimeout(30_000) { waiting.await() }
        }

        assertTrue(message is LibraryMessage.Invalid)
    }
}
