package org.sonora.app.core

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Pins how the public cover of a song is kept.
 *
 * The cover lives below the app's own private directory, so it is read back by a store
 * that is made afresh, the way the app makes it when it starts.
 */
@RunWith(AndroidJUnit4::class)
class CoverStoreTest {
    @Test
    fun aChosenCoverIsKeptAndReadBackByANewStore() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = CoverStore(context)
        store.clearCover(TRACK)

        store.setCover(TRACK, "https://cdn.example.com/cover.jpg")

        assertEquals(
            "https://cdn.example.com/cover.jpg",
            CoverStore(context).coverOf(TRACK),
        )
        store.clearCover(TRACK)
    }

    @Test
    fun aTakenBackCoverIsTheProviderOwnAgain() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = CoverStore(context)
        store.setCover(TRACK, "https://cdn.example.com/cover.jpg")

        store.clearCover(TRACK)

        assertNull(store.coverOf(TRACK))
    }

    @Test
    fun anEmptyAddressIsNotACover() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = CoverStore(context)

        store.setCover(TRACK, "  ")

        assertNull(store.coverOf(TRACK))
    }

    companion object {
        /** The song the test keeps a cover for. */
        private const val TRACK = "cover-store-test-track"
    }
}
