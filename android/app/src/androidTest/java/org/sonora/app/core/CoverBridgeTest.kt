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
 * Pins the native bridge's handling of the public covers of a song.
 *
 * A song with nothing to search by has no cover to look for, and a picture that is not
 * there is not uploaded. Both answer without reaching the internet, so the answers are the
 * same on every device.
 */
@RunWith(AndroidJUnit4::class)
class CoverBridgeTest {
    @Test
    fun aSongWithNothingToSearchByHasNoCover() {
        readyCore()

        val raw = SonoraCore.nativeFindPublicCover(
            """{"artists":[],"album":"","title":""}""",
        )

        assertTrue(raw.contains("\"ok\":true"))
        assertTrue(raw.contains("\"url\":null"))
    }

    @Test
    fun aPictureThatIsNotThereIsNotUploaded() {
        readyCore()

        val raw = SonoraCore.nativeUploadPublicCover(
            "/data/user/0/org.sonora.app/cache/covers/there-is-no-such-picture.jpg",
            "",
        )

        assertTrue(raw.contains("\"ok\":false"))
        assertTrue(raw.contains("cannot upload the cover"))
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
