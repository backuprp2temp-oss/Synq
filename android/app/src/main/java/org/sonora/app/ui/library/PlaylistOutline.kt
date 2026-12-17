package org.sonora.app.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import org.sonora.app.R
import org.sonora.app.core.model.OutlineEntry

/**
 * One folder of a playlist outline, with the path that leads to it.
 *
 * The path names the folders above it, so two folders of the same name are told apart.
 */
internal data class FolderPath(
    /** The id the provider knows the folder by. */
    val id: String,
    /** The name the listener gave the folder. */
    val name: String,
    /** The names of the folders above it, outermost first. */
    val path: List<String>,
    /** The ids of the folders above it, outermost first. */
    val ancestors: List<String>,
) {
    /** The path as one line, with the folder's own name at the end. */
    val label: String
        get() = (path + name).joinToString(" / ")
}

/**
 * Every folder of a playlist outline, outermost first, with the path that leads to it.
 *
 * A folder inside a folder comes after the folder it sits in, so the list reads as the tree
 * the provider gave.
 */
internal fun folderPaths(entries: List<OutlineEntry>): List<FolderPath> {
    val found = mutableListOf<FolderPath>()
    walkFolders(entries, emptyList(), emptyList(), found)
    return found
}

/** The folder with this id, wherever it sits in the outline. */
internal fun findFolder(entries: List<OutlineEntry>, id: String): OutlineEntry? {
    for (entry in entries) {
        if (!entry.isFolder) continue
        if (entry.id == id) return entry
        val found = findFolder(entry.entries, id)
        if (found != null) return found
    }
    return null
}

/**
 * The folders that can hold a playlist or a folder.
 *
 * A folder cannot sit inside itself or inside one of the folders inside it, so those are
 * left out of the choices, and the folder the thing already sits in is left out too, since
 * moving it there changes nothing.
 */
internal fun moveTargets(
    folders: List<FolderPath>,
    kind: String,
    entry: String,
    current: String? = null,
): List<FolderPath> {
    val holding = folders.filter { folder ->
        if (kind == "folder") folder.id != entry && entry !in folder.ancestors else true
    }
    return holding.filter { it.id != current }
}

/** How many playlists sit inside a folder, however deep. */
internal fun playlistCount(folder: OutlineEntry): Int =
    folder.entries.count { it.isPlaylist } +
        folder.entries.filter { it.isFolder }.sumOf { playlistCount(it) }

/** How many folders sit inside a folder, however deep. */
internal fun folderCount(folder: OutlineEntry): Int =
    folder.entries.count { it.isFolder } +
        folder.entries.filter { it.isFolder }.sumOf { folderCount(it) }

/** What a folder row says about what sits inside it. */
@Composable
internal fun folderDetail(folder: OutlineEntry): String {
    val playlists = playlistCount(folder)
    val folders = folderCount(folder)
    val parts = mutableListOf<String>()
    if (playlists > 0) {
        parts += pluralStringResource(R.plurals.folder_playlist_count, playlists, playlists)
    }
    if (folders > 0) {
        parts += pluralStringResource(R.plurals.folder_count, folders, folders)
    }
    return parts.joinToString(" · ")
}

/** Reads the folders of an outline, one level at a time. */
private fun walkFolders(
    entries: List<OutlineEntry>,
    path: List<String>,
    ancestors: List<String>,
    found: MutableList<FolderPath>,
) {
    for (entry in entries) {
        if (!entry.isFolder) continue
        found += FolderPath(entry.id, entry.name, path, ancestors)
        walkFolders(entry.entries, path + entry.name, ancestors + entry.id, found)
    }
}
