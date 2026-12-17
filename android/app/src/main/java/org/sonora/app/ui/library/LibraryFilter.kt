package org.sonora.app.ui.library

/**
 * Which rows of the library the listener is looking at.
 *
 * The files the device holds sit beside the rows a streaming provider serves, so the
 * library can be narrowed to one of the two.
 */
enum class LibraryFilter {
    /** Every row, whatever it is. */
    ALL,

    /** Only the files the device holds. */
    LOCAL,

    /** Only the rows a streaming provider serves. */
    STREAMING,
    ;

    companion object {
        /** The filter that shows everything. */
        val DEFAULT: LibraryFilter = ALL
    }
}

/**
 * The rows of one kind that the filter keeps.
 *
 * A row is a file of the listener's own music when it says so, so the filter reads the
 * marker the native core put on it rather than its id.
 */
internal fun <T> libraryRows(
    rows: List<T>,
    filter: LibraryFilter,
    local: (T) -> Boolean,
): List<T> = when (filter) {
    LibraryFilter.ALL -> rows
    LibraryFilter.LOCAL -> rows.filter(local)
    LibraryFilter.STREAMING -> rows.filter { !local(it) }
}
