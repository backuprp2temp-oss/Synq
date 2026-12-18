package org.sonora.app.ui.navigation

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import org.sonora.app.R

/** The four top-level destinations in the bottom navigation. */
enum class AppDestination(
    val route: String,
    @StringRes val label: Int,
    val icon: ImageVector,
) {
    Home("home", R.string.nav_home, Icons.Rounded.Home),
    Search("search", R.string.nav_search, Icons.Rounded.Search),
    Library("library", R.string.nav_library, Icons.Rounded.LibraryMusic),
    Settings("settings", R.string.nav_settings, Icons.Rounded.Settings),
}

/** The kinds of native detail pages the navigation graph can open. */
enum class DetailKind {
    Album,
    Artist,
    Playlist,
    Song,
}

/** The kinds of browse page the navigation graph can open. */
enum class BrowseKind {
    /** A category of the provider's browse page. */
    Category,

    /** A shelf of the provider's home feed in full. */
    Shelf,

    /** The page of what the provider's editors picked as new. */
    Picks,
}

/** Route builders keep route arguments encoded in one place. */
object SonoraRoutes {
    const val HOME = "home"
    const val SEARCH = "search"
    const val LIBRARY = "library"
    const val SETTINGS = "settings"
    const val NOW_PLAYING = "now_playing"
    const val LYRICS = "lyrics"
    const val HISTORY = "history"
    const val DETAIL = "detail/{kind}/{id}"
    const val BROWSE = "browse"
    const val BROWSE_PAGE = "browse/{kind}/{id}"
    const val BROWSE_PICKS = "browse/picks"
    const val FOLDER = "folder/{id}"
    const val PINS = "pins"
    const val STATIONS = "stations"
    const val DOWNLOADS = "downloads"
    const val SMART_PLAYLIST = "smart_playlist/{id}"
    const val SMART_PLAYLIST_NEW = "smart_playlist_new"
    const val NEW_RELEASES = "new_releases"
    const val USER = "user/{id}"
    const val SESSIONS = "sessions"
    const val REMOTE_DEVICES = "remote_devices"

    /** Builds a detail route with a provider id that may contain URL punctuation. */
    fun detail(kind: DetailKind, id: String): String =
        "detail/${kind.name.lowercase()}/${Uri.encode(id)}"

    /** Builds a route for one folder of the listener's playlists. */
    fun folder(id: String): String = "folder/${Uri.encode(id)}"

    /** Builds a route for the rules of one smart playlist. */
    fun smartPlaylist(id: String): String = "smart_playlist/${Uri.encode(id)}"

    /** Builds a browse route for a category of the provider's browse page. */
    fun category(id: String): String =
        "browse/${BrowseKind.Category.name.lowercase()}/${Uri.encode(id)}"

    /** Builds a browse route for a shelf of the provider's home feed. */
    fun shelf(id: String): String =
        "browse/${BrowseKind.Shelf.name.lowercase()}/${Uri.encode(id)}"

    /** Builds a route for a user's public profile page. */
    fun user(id: String): String = "user/${Uri.encode(id)}"
}
