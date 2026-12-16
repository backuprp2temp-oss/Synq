package org.sonora.app.core

import org.junit.Assert.assertEquals
import org.junit.Test

/** Pins the themes the app draws itself in. */
class AppThemeTest {
    @Test
    fun `a theme is named the way the app keeps it`() {
        assertEquals("system", AppTheme.SYSTEM.id)
        assertEquals("light", AppTheme.LIGHT.id)
        assertEquals("dark", AppTheme.DARK.id)
    }

    @Test
    fun `a known name finds its theme`() {
        assertEquals(AppTheme.DARK, AppTheme.fromId("dark"))
        assertEquals(AppTheme.LIGHT, AppTheme.fromId("light"))
        assertEquals(AppTheme.SYSTEM, AppTheme.fromId("system"))
    }

    @Test
    fun `an unknown name falls back to the device's own theme`() {
        assertEquals(AppTheme.SYSTEM, AppTheme.fromId(null))
        assertEquals(AppTheme.SYSTEM, AppTheme.fromId("sepia"))
    }
}
