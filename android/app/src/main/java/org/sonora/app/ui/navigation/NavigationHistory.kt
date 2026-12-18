package org.sonora.app.ui.navigation

/** Maximum number of visited routes kept in the in-app navigation history. */
const val MAX_NAVIGATION_HISTORY = 64

/**
 * Tracks visited routes so listeners can move backward and forward across screens,
 * matching the desktop app's navigation history.
 */
class NavigationHistory(
    private val maxEntries: Int = MAX_NAVIGATION_HISTORY,
) {
    private val entries = mutableListOf<String>()
    private var cursor = -1

    /** Whether a previous route exists in history. */
    val canGoBack: Boolean
        get() = cursor > 0

    /** Whether a forward route exists in history. */
    val canGoForward: Boolean
        get() = cursor >= 0 && cursor < entries.lastIndex

    /** The route currently at the history cursor, or null before any route is recorded. */
    val current: String?
        get() = entries.getOrNull(cursor)

    /** Snapshot of all visited routes, oldest first. */
    val routes: List<String>
        get() = entries.toList()

    /** Index of the active route inside [routes], or -1 when empty. */
    val currentIndex: Int
        get() = cursor

    /**
     * Records navigation to [route].
     *
     * Consecutive duplicates are ignored. Navigating to a new route while stepped back
     * drops the forward branch, matching standard browser and desktop history.
     */
    fun record(route: String) {
        if (route.isBlank()) return
        if (cursor >= 0 && entries[cursor] == route) return
        if (cursor < entries.lastIndex) {
            entries.subList(cursor + 1, entries.size).clear()
        }
        entries.add(route)
        cursor = entries.lastIndex
        if (entries.size > maxEntries) {
            val overflow = entries.size - maxEntries
            entries.subList(0, overflow).clear()
            cursor = (cursor - overflow).coerceAtLeast(0)
        }
    }

    /** Moves one step backward and returns the destination route, or null at the start. */
    fun stepBack(): String? {
        if (!canGoBack) return null
        cursor -= 1
        return entries[cursor]
    }

    /** Moves one step forward and returns the destination route, or null at the end. */
    fun stepForward(): String? {
        if (!canGoForward) return null
        cursor += 1
        return entries[cursor]
    }

    /** Restores a history snapshot saved across configuration changes. */
    fun restore(savedRoutes: List<String>, savedIndex: Int) {
        entries.clear()
        entries.addAll(savedRoutes.takeLast(maxEntries))
        cursor = if (entries.isEmpty()) {
            -1
        } else {
            val dropped = (savedRoutes.size - entries.size).coerceAtLeast(0)
            (savedIndex - dropped).coerceIn(0, entries.lastIndex)
        }
    }
}
