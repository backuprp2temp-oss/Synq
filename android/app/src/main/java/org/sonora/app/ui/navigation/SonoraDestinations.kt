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

    /** Builds a detail route with a provider id that may contain URL punctuation. */
    fun detail(kind: DetailKind, id: String): String =
        "detail/${kind.name.lowercase()}/${Uri.encode(id)}"
}
