package org.sonora.app.ui.library

import org.junit.Assert.assertEquals
import org.junit.Test

/** Pins the rule that narrows the library to the files of the device or to the streaming rows. */
class LibraryFilterTest {
    private data class Row(val name: String, val local: Boolean)

    private val rows = listOf(
        Row("Airbag", local = true),
        Row("Karma Police", local = false),
    )

    @Test
    fun `every row is shown when no filter is chosen`() {
        val kept = libraryRows(rows, LibraryFilter.ALL) { it.local }

        assertEquals(listOf("Airbag", "Karma Police"), kept.map { it.name })
    }

    @Test
    fun `only the files of the device are shown under the local filter`() {
        val kept = libraryRows(rows, LibraryFilter.LOCAL) { it.local }

        assertEquals(listOf("Airbag"), kept.map { it.name })
    }

    @Test
    fun `only the streaming rows are shown under the streaming filter`() {
        val kept = libraryRows(rows, LibraryFilter.STREAMING) { it.local }

        assertEquals(listOf("Karma Police"), kept.map { it.name })
    }

    @Test
    fun `the library starts with every row in it`() {
        assertEquals(LibraryFilter.ALL, LibraryFilter.DEFAULT)
    }
}
