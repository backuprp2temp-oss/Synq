package org.sonora.app.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pins the rules the settings search follows. */
class SettingsSearchTest {
    private val settings = listOf(
        NamedSetting(SettingEntry(1, SettingsCard.PLAYBACK), "Streaming quality"),
        NamedSetting(SettingEntry(2, SettingsCard.PLAYBACK), "SponsorBlock"),
        NamedSetting(SettingEntry(3, SettingsCard.LYRICS), "Show lyrics"),
    )

    @Test
    fun anEmptyQueryKeepsTheWholeTree() {
        val filter = SettingsFilter("", settings)

        assertFalse(filter.searching)
        assertTrue(filter.matches.isEmpty())
    }

    @Test
    fun aQueryKeepsTheSettingsWhoseNameHoldsIt() {
        val filter = SettingsFilter("lyrics", settings)

        assertTrue(filter.searching)
        assertEquals(1, filter.matches.size)
        assertEquals("Show lyrics", filter.matches.first().title)
        assertEquals(SettingsCard.LYRICS, filter.matches.first().entry.card)
    }

    @Test
    fun aQueryIsReadWithoutItsCaseOrItsSpaces() {
        val filter = SettingsFilter("  SponsorBlock  ", settings)

        assertEquals(1, filter.matches.size)
        assertEquals("SponsorBlock", filter.matches.first().title)
    }

    @Test
    fun aQueryThatNamesNothingKeepsNothing() {
        val filter = SettingsFilter("nothing answers this", settings)

        assertTrue(filter.searching)
        assertTrue(filter.matches.isEmpty())
    }

    @Test
    fun everyCardHoldsASettingOfItsOwn() {
        val cards = SettingsCard.entries.map { card ->
            card to SETTINGS.count { entry -> entry.card == card }
        }

        assertTrue(cards.all { (_, count) -> count > 0 })
    }
}
