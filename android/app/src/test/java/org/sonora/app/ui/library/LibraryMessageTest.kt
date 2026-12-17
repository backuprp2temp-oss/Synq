package org.sonora.app.ui.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.sonora.app.R

/** Pins the text every library edit reports to the listener. */
class LibraryMessageTest {
    @Test
    fun `every library edit reports its own text`() {
        val messages = listOf(
            LibraryMessage.AddedToPlaylist("A Song", "A Playlist") to R.string.library_added_to_playlist,
            LibraryMessage.CreatedPlaylist("A Playlist") to R.string.library_created_playlist,
            LibraryMessage.RenamedPlaylist("A Playlist") to R.string.library_renamed_playlist,
            LibraryMessage.DeletedPlaylist to R.string.library_deleted_playlist,
            LibraryMessage.PlaylistUnsaved("A Playlist") to R.string.library_unsaved_item,
            LibraryMessage.Saved("A Song") to R.string.library_saved_item,
            LibraryMessage.Unsaved("A Song") to R.string.library_unsaved_item,
            LibraryMessage.RemovedFromPlaylist("A Song") to R.string.library_removed_from_playlist,
            LibraryMessage.PlaylistVisibilityChanged("A Playlist", true) to R.string.library_playlist_visibility,
            LibraryMessage.FolderCreated("Road Trip") to R.string.library_folder_created,
            LibraryMessage.FolderRenamed("Road Trip") to R.string.library_folder_renamed,
            LibraryMessage.FolderDeleted to R.string.library_folder_deleted,
            LibraryMessage.MovedToFolder("Road Trip") to R.string.library_folder_moved,
            LibraryMessage.FolderLeft to R.string.library_folder_left,
            LibraryMessage.Invalid(R.string.library_failed_playlist_name) to R.string.library_failed_playlist_name,
            LibraryMessage.Failed("The provider is busy") to R.string.library_failed,
        )

        messages.forEach { (message, resource) ->
            assertEquals(resource, libraryMessageResource(message))
        }
    }

    @Test
    fun `saving and unsaving an item read differently`() {
        assertNotEquals(
            libraryMessageResource(LibraryMessage.Saved("A Song")),
            libraryMessageResource(LibraryMessage.Unsaved("A Song")),
        )
    }
}
