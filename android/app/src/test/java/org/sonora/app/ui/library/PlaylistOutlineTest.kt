package org.sonora.app.ui.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.sonora.app.core.model.OutlineEntry

/** Pins the reading of a provider's playlist outline. */
class PlaylistOutlineTest {
    @Test
    fun `a folder is found wherever it sits in the outline`() {
        val outline = outline()

        assertEquals("Night", findFolder(outline, "folder-3")?.name)
        assertEquals("Road Trip", findFolder(outline, "folder-2")?.name)
        assertNull(findFolder(outline, "folder-9"))
    }

    @Test
    fun `every folder is named by the path that leads to it`() {
        val outline = outline()

        val paths = folderPaths(outline)

        assertEquals(listOf("Road Trip", "Road Trip / Night"), paths.map { it.label })
        assertEquals(listOf("folder-2", "folder-3"), paths.map { it.id })
    }

    @Test
    fun `a folder counts what sits inside it however deep`() {
        val folder = requireNotNull(findFolder(outline(), "folder-2"))

        assertEquals(2, playlistCount(folder))
        assertEquals(1, folderCount(folder))
    }

    @Test
    fun `a playlist is not a folder`() {
        val playlist = OutlineEntry(kind = "playlist", id = "playlist-5")

        assertTrue(playlist.isPlaylist)
        assertTrue(!playlist.isFolder)
    }

    @Test
    fun `a folder cannot be moved into itself or into a folder inside it`() {
        val folders = folderPaths(outline())

        val targets = moveTargets(folders, kind = "folder", entry = "folder-2")

        assertTrue(targets.isEmpty())
    }

    @Test
    fun `a folder can be moved into a folder that does not hold it`() {
        val folders = folderPaths(outline())

        val targets = moveTargets(folders, kind = "folder", entry = "folder-3")

        assertEquals(listOf("folder-2"), targets.map { it.id })
    }

    @Test
    fun `the folder a thing already sits in is not offered`() {
        val folders = folderPaths(outline())

        val targets = moveTargets(folders, kind = "playlist", entry = "playlist-7", current = "folder-2")

        assertEquals(listOf("folder-3"), targets.map { it.id })
    }

    private fun outline(): List<OutlineEntry> = listOf(
        OutlineEntry(kind = "playlist", id = "playlist-5"),
        OutlineEntry(
            kind = "folder",
            id = "folder-2",
            name = "Road Trip",
            entries = listOf(
                OutlineEntry(kind = "playlist", id = "playlist-7"),
                OutlineEntry(
                    kind = "folder",
                    id = "folder-3",
                    name = "Night",
                    entries = listOf(OutlineEntry(kind = "playlist", id = "playlist-9")),
                ),
            ),
        ),
    )
}
