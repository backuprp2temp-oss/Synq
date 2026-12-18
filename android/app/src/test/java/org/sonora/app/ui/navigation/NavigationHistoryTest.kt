package org.sonora.app.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationHistoryTest {
    @Test
    fun recordsBackAndForwardAndTruncatesForwardBranch() {
        val history = NavigationHistory()
        assertFalse(history.canGoBack)
        assertFalse(history.canGoForward)
        assertNull(history.stepBack())
        assertNull(history.stepForward())

        history.record("home")
        history.record("search")
        history.record("detail/album/1")
        assertTrue(history.canGoBack)
        assertFalse(history.canGoForward)
        assertEquals("detail/album/1", history.current)

        assertEquals("search", history.stepBack())
        assertTrue(history.canGoBack)
        assertTrue(history.canGoForward)

        assertEquals("detail/album/1", history.stepForward())
        assertFalse(history.canGoForward)

        assertEquals("search", history.stepBack())
        history.record("library")
        assertFalse(history.canGoForward)
        assertEquals(listOf("home", "search", "library"), history.routes)
        assertEquals("library", history.current)
    }

    @Test
    fun ignoresConsecutiveDuplicatesAndEnforcesCap() {
        val history = NavigationHistory(maxEntries = 3)
        history.record("home")
        history.record("home")
        history.record("search")
        history.record("library")
        history.record("settings")

        assertEquals(listOf("search", "library", "settings"), history.routes)
        assertEquals(2, history.currentIndex)
        assertEquals("library", history.stepBack())
        assertEquals("search", history.stepBack())
        assertNull(history.stepBack())
    }

    @Test
    fun restoresClampedSnapshot() {
        val history = NavigationHistory(maxEntries = 2)
        history.restore(listOf("home", "search", "library"), savedIndex = 1)
        assertEquals(listOf("search", "library"), history.routes)
        assertEquals("search", history.current)
        assertTrue(history.canGoForward)
        assertEquals("library", history.stepForward())
    }
}
