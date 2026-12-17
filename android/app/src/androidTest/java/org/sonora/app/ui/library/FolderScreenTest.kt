package org.sonora.app.ui.library

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.sonora.app.core.model.OutlineEntry
import org.sonora.app.core.model.Playlist
import org.sonora.app.ui.components.menuButtonName

/**
 * Pins the page of one folder of a listener's playlists.
 *
 * A folder has no page of its own on the provider, so the page is built from the listener's
 * own outline and from the playlists the library already holds. The test draws that page and
 * reads what it says, so a row that names the wrong thing is caught here.
 */
@RunWith(AndroidJUnit4::class)
class FolderScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun a_folder_lists_the_playlists_and_the_folders_inside_it() {
        var openedPlaylist: String? = null
        var openedFolder: String? = null

        compose.setContent {
            MaterialTheme {
                FolderScreen(
                    folder = folder(),
                    playlists = listOf(Playlist(id = "playlist-7", name = "Long Drive")),
                    onBack = {},
                    onOpenPlaylist = { openedPlaylist = it },
                    onOpenFolder = { openedFolder = it },
                )
            }
        }

        compose.onNodeWithText("Road Trip").assertIsDisplayed()
        compose.onNodeWithText("Long Drive").assertIsDisplayed()
        compose.onNodeWithText("Night").assertIsDisplayed()

        compose.onNodeWithText("Long Drive").performClick()
        compose.onNodeWithText("Night").performClick()

        assertEquals("playlist-7", openedPlaylist)
        assertEquals("folder-3", openedFolder)
    }

    @Test
    fun a_folder_offers_its_own_actions_only_when_they_are_given() {
        var renamed: String? = null
        var menuName = ""

        compose.setContent {
            MaterialTheme {
                menuName = menuButtonName("More options for Road Trip", expanded = false)
                FolderScreen(
                    folder = folder(),
                    playlists = emptyList(),
                    onBack = {},
                    onOpenPlaylist = {},
                    onOpenFolder = {},
                    onRenameFolder = { renamed = it.id },
                )
            }
        }

        compose.onNodeWithContentDescription(menuName).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Rename folder").performClick()

        assertEquals("folder-2", renamed)
    }

    private fun folder(): OutlineEntry = OutlineEntry(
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
    )
}
