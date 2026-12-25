package org.sonora.app.playback

import androidx.media3.common.Player
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import org.sonora.app.core.model.StreamSource
import org.sonora.app.core.model.Track

/** The live registry of resolved provider sources used by the Media3 service. */
internal interface PlaybackSourceRegistry {
    /** Records one resolved source under its opaque handle. */
    fun register(source: StreamSource)

    /** Removes one source once its timeline entry is gone. */
    fun forget(sourceId: String)

    /** Removes every source from the live registry. */
    fun clear()
}

/** One semantic queue item, before it is mirrored into the Media3 timeline. */
internal data class PlaybackQueueItem(
    val occurrenceId: String,
    val track: Track,
    val source: StreamSource,
    val suggested: Boolean = false,
)

/** A restorable semantic queue state used to roll back a failed projection. */
internal data class PlaybackQueueState(
    val items: List<PlaybackQueueItem>,
    val currentOccurrenceId: String?,
    val owner: PlaybackQueueOwner?,
    val revision: Long,
    val contextLabel: String? = null,
)

/** The Media3 playback state captured before a semantic queue mutation. */
internal data class PlaybackTimelineState(
    val currentOccurrenceId: String?,
    val positionMillis: Long,
    val playWhenReady: Boolean,
)

/** The timeline operations owned by the Android queue writer. */
internal interface PlaybackTimeline {
    /** The number of items in the live Media3 timeline. */
    val itemCount: Int

    /** The current timeline index, or -1 when the timeline is empty. */
    val currentIndex: Int

    /** The occurrence id at a timeline index. */
    fun itemId(index: Int): String?

    /** The current occurrence id, or null when the timeline is empty. */
    fun currentItemId(): String?

    /** Replaces the entire timeline with one item, starting it at the given position. */
    fun replace(item: PlaybackQueueItem, positionMillis: Long = 0L)

    /** Inserts one item at a timeline index. */
    fun insert(index: Int, item: PlaybackQueueItem)

    /** Removes one item at a timeline index. */
    fun remove(index: Int)

    /** Removes a contiguous half-open range `[fromIndex, toIndexExclusive)`. */
    fun removeRange(fromIndex: Int, toIndexExclusive: Int) {
        for (index in (toIndexExclusive - 1) downTo fromIndex) {
            remove(index)
        }
    }

    /** Moves one item to another timeline index. */
    fun move(fromIndex: Int, toIndex: Int)

    /** Seeks to one item and starts it from the given position. */
    fun seekTo(index: Int, positionMillis: Long)

    /** Captures the current item, position, and play intent for rollback. */
    fun captureState(): PlaybackTimelineState

    /** Rebuilds the entire timeline from a known semantic and playback state. */
    fun replaceAll(
        items: List<PlaybackQueueItem>,
        currentOccurrenceId: String?,
        positionMillis: Long,
        playWhenReady: Boolean,
    )

    /** Removes every timeline item and the old playback intent. */
    fun clear()
}

/** Mirrors semantic queue commands into a Media3 player timeline. */
internal class Media3PlaybackTimeline(
    private val player: Player,
    private val sourceRegistry: NativeSourceRegistry,
) : PlaybackTimeline {
    override val itemCount: Int
        get() = player.mediaItemCount

    override val currentIndex: Int
        get() = player.currentMediaItemIndex

    override fun itemId(index: Int): String? = player.getMediaItemAt(index).mediaId

    override fun currentItemId(): String? = player.currentMediaItem?.mediaId

    override fun replace(item: PlaybackQueueItem, positionMillis: Long) {
        player.setMediaItem(
            PlaybackMediaFactory.mediaItem(item, sourceRegistry),
            positionMillis.coerceAtLeast(0L),
        )
    }

    override fun insert(index: Int, item: PlaybackQueueItem) {
        player.addMediaItem(index, PlaybackMediaFactory.mediaItem(item, sourceRegistry))
    }

    override fun remove(index: Int) {
        player.removeMediaItem(index)
    }

    override fun removeRange(fromIndex: Int, toIndexExclusive: Int) {
        if (fromIndex >= toIndexExclusive) return
        player.removeMediaItems(fromIndex, toIndexExclusive)
    }

    override fun move(fromIndex: Int, toIndex: Int) {
        player.moveMediaItem(fromIndex, toIndex)
    }

    override fun seekTo(index: Int, positionMillis: Long) {
        player.seekTo(index, positionMillis)
    }

    override fun captureState(): PlaybackTimelineState = PlaybackTimelineState(
        currentOccurrenceId = currentItemId(),
        positionMillis = player.currentPosition.coerceAtLeast(0L),
        playWhenReady = player.playWhenReady,
    )

    override fun replaceAll(
        items: List<PlaybackQueueItem>,
        currentOccurrenceId: String?,
        positionMillis: Long,
        playWhenReady: Boolean,
    ) {
        val mediaItems = items.map { item ->
            PlaybackMediaFactory.mediaItem(item, sourceRegistry)
        }
        val currentIndex = currentOccurrenceId?.let { occurrenceId ->
            items.indexOfFirst { item -> item.occurrenceId == occurrenceId }
        } ?: -1
        if (currentIndex >= 0) {
            player.setMediaItems(mediaItems, currentIndex, positionMillis.coerceAtLeast(0L))
        } else {
            player.setMediaItems(mediaItems)
        }
        player.playWhenReady = playWhenReady
    }

    override fun clear() {
        player.playWhenReady = false
        player.clearMediaItems()
        player.stop()
    }
}

/** Holds the semantic queue order and the live source handles beside it. */
internal class PlaybackQueueStore(
    private val occurrenceIds: () -> String = { UUID.randomUUID().toString() },
) {
    private val items = mutableListOf<PlaybackQueueItem>()
    private var currentOccurrenceId: String? = null
    private var owner: PlaybackQueueOwner? = null
    private var revision = 0L
    private var contextLabel: String? = null

    /** Creates one uniquely identified queue occurrence owned by [expectedOwner]. */
    fun newItem(
        expectedOwner: PlaybackQueueOwner,
        track: Track,
        source: StreamSource,
        suggested: Boolean = false,
    ): PlaybackQueueItem = newItemWithId(expectedOwner, occurrenceIds(), track, source, suggested)

    /**
     * Creates one queue occurrence with a known id, owned by [expectedOwner].
     *
     * A queue kept across restarts brings its occurrence ids back with it, so the songs it
     * holds keep the identity they had.
     */
    fun newItemWithId(
        expectedOwner: PlaybackQueueOwner,
        occurrenceId: String,
        track: Track,
        source: StreamSource,
        suggested: Boolean = false,
    ): PlaybackQueueItem {
        require(source.scope == expectedOwner.scope) {
            "The resolved source does not belong to the queue owner"
        }
        require(source.trackId == track.id) {
            "The resolved source belongs to another track"
        }
        require(source.sessionEpoch == expectedOwner.epoch) {
            "The resolved source belongs to an older provider session"
        }
        require(owner == null || owner == expectedOwner) {
            "The playback queue belongs to another provider session"
        }
        return PlaybackQueueItem(
            occurrenceId = occurrenceId,
            track = track,
            source = source,
            suggested = suggested,
        )
    }

    /** Returns the semantic queue in its current order. */
    fun items(): List<PlaybackQueueItem> = items.toList()

    /** Returns the current occurrence id. */
    fun currentOccurrenceId(): String? = currentOccurrenceId

    /** Returns the current item's index, or -1 when there is no current item. */
    fun currentIndex(): Int = items.indexOfFirst { item ->
        item.occurrenceId == currentOccurrenceId
    }

    /** Returns the current semantic queue revision without copying entries. */
    fun revision(): Long = revision

    /** Returns whether an occurrence is still queued. */
    fun contains(occurrenceId: String): Boolean = items.any { item ->
        item.occurrenceId == occurrenceId
    }

    /** Returns the index of an occurrence, or -1 when it is not queued. */
    fun indexOf(occurrenceId: String): Int = items.indexOfFirst { item ->
        item.occurrenceId == occurrenceId
    }

    /** Returns how many tracks are queued after the current one. */
    fun upcomingCount(): Int {
        val index = currentIndex()
        return if (index < 0) items.size else items.size - index - 1
    }

    /** Returns how many autoplay suggestions are queued after the current track. */
    fun suggestedUpcomingCount(): Int {
        val index = currentIndex()
        val start = if (index < 0) 0 else index + 1
        return items.drop(start).count { item -> item.suggested }
    }

    /**
     * Returns the index of the first upcoming autoplay suggestion, or [items.size] when there are
     * none. Manual "Add to queue" insertions go here so user-queued tracks always play before
     * autoplay suggestions, matching Spotify.
     */
    fun firstSuggestedUpcomingIndex(): Int {
        val index = currentIndex()
        val start = if (index < 0) 0 else index + 1
        for (i in start until items.size) {
            if (items[i].suggested) return i
        }
        return items.size
    }

    /** Returns the provider id of the last track in the queue, when one exists. */
    fun lastTrackId(): String? = items.lastOrNull()?.track?.id

    /** Returns the provider ids of the songs the queue already holds. */
    fun heardTrackIds(): Set<String> = items.mapNotNullTo(mutableSetOf()) { item ->
        item.track.id
    }

    /** Returns the track currently selected in the semantic queue. */
    fun currentTrack(): Track? = items.firstOrNull { item ->
        item.occurrenceId == currentOccurrenceId
    }?.track

    /** Returns the source the current song plays from. */
    fun currentSource(): StreamSource? = items.firstOrNull { item ->
        item.occurrenceId == currentOccurrenceId
    }?.source

    /** Captures the complete state needed for a deterministic rollback. */
    fun state(): PlaybackQueueState = PlaybackQueueState(
        items = items.toList(),
        currentOccurrenceId = currentOccurrenceId,
        owner = owner,
        revision = revision,
        contextLabel = contextLabel,
    )

    /** Returns the next upcoming queue item after the current one, if any. */
    fun nextItem(): PlaybackQueueItem? {
        val current = currentIndex()
        return if (current >= 0) items.getOrNull(current + 1) else null
    }

    /** Updates the resolved source attached to an occurrence matched by [sourceId]. */
    fun updateSource(resolved: StreamSource): Boolean {
        val index = items.indexOfFirst { it.source.sourceId == resolved.sourceId }
        if (index < 0) return false
        items[index] = items[index].copy(source = resolved)
        return true
    }

    /** Requires a mutation to belong to the queue's current provider session. */
    fun requireOwner(expectedOwner: PlaybackQueueOwner) {
        require(owner == expectedOwner) {
            "The playback queue belongs to another provider session"
        }
    }

    /** Replaces the semantic queue and its live source set. */
    fun replace(expectedOwner: PlaybackQueueOwner, item: PlaybackQueueItem) {
        require(owner == null || owner == expectedOwner) {
            "The playback queue belongs to another provider session"
        }
        install(
            items = listOf(item),
            currentOccurrenceId = item.occurrenceId,
            owner = expectedOwner,
            revision = revision + 1L,
            contextLabel = null,
        )
    }

    /** Replaces the whole semantic queue with the songs of a radio station or collection. */
    fun replaceAll(
        expectedOwner: PlaybackQueueOwner,
        items: List<PlaybackQueueItem>,
        startIndex: Int = 0,
        contextLabel: String? = null,
    ) {
        require(owner == null || owner == expectedOwner) {
            "The playback queue belongs to another provider session"
        }
        val selected = items.getOrNull(startIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0)))
        install(
            items = items,
            currentOccurrenceId = selected?.occurrenceId,
            owner = expectedOwner,
            revision = revision + 1L,
            contextLabel = contextLabel,
        )
    }

    /** Appends several occurrences to the end of the semantic queue. */
    fun append(expectedOwner: PlaybackQueueOwner, newItems: List<PlaybackQueueItem>) {
        require(owner == null || owner == expectedOwner) {
            "The playback queue belongs to another provider session"
        }
        require(newItems.isNotEmpty()) { "Cannot append an empty set of queue items" }
        val next = items.toMutableList()
        next.addAll(newItems)
        install(
            items = next,
            currentOccurrenceId = currentOccurrenceId ?: newItems.first().occurrenceId,
            owner = expectedOwner,
            revision = revision + 1L,
        )
    }

    /** Inserts one occurrence into the semantic queue. */
    fun insert(expectedOwner: PlaybackQueueOwner, index: Int, item: PlaybackQueueItem) {
        require(owner == null || owner == expectedOwner) {
            "The playback queue belongs to another provider session"
        }
        require(index in 0..items.size) { "Cannot insert a queue item at index $index" }
        val next = items.toMutableList()
        next.add(index, item)
        install(
            items = next,
            currentOccurrenceId = currentOccurrenceId ?: item.occurrenceId,
            owner = expectedOwner,
            revision = revision + 1L,
        )
    }

    /** Removes one occurrence and restores the registry to the remaining sources. */
    fun remove(index: Int) {
        require(index in items.indices) { "Cannot remove queue item $index" }
        val next = items.toMutableList()
        val removed = next.removeAt(index)
        val nextCurrent = if (removed.occurrenceId == currentOccurrenceId) {
            next.getOrNull(index)?.occurrenceId ?: next.lastOrNull()?.occurrenceId
        } else {
            currentOccurrenceId
        }
        install(
            items = next,
            currentOccurrenceId = nextCurrent,
            owner = owner,
            revision = revision + 1L,
        )
    }

    /** Moves one occurrence without changing its source. */
    fun move(fromIndex: Int, toIndex: Int) {
        require(fromIndex in items.indices) { "Cannot move queue item $fromIndex" }
        require(toIndex in items.indices) { "Cannot move queue item to $toIndex" }
        val next = items.toMutableList()
        val moved = next.removeAt(fromIndex)
        val start = currentIndex().let { if (it < 0) 0 else it + 1 }
        // Keep the queue partitioned into [played/current, user-queued, suggested]: moving a
        // suggested song ahead of a user-queued song promotes it into the user queue.
        val firstSuggestedAfterRemoval = (start until next.size).firstOrNull { index ->
            next[index].suggested
        } ?: next.size
        val promoted = if (moved.suggested && toIndex < firstSuggestedAfterRemoval) {
            moved.copy(suggested = false)
        } else {
            moved
        }
        next.add(toIndex, promoted)
        install(
            items = next,
            currentOccurrenceId = currentOccurrenceId,
            owner = owner,
            revision = revision + 1L,
        )
    }

    /** Removes the whole queue and transfers ownership to [nextOwner]. */
    fun reset(nextOwner: PlaybackQueueOwner) {
        val currentOwner = owner
        require(
            currentOwner == null ||
                nextOwner == currentOwner ||
                nextOwner.epoch > currentOwner.epoch,
        ) {
            "The playback queue already belongs to a newer provider session"
        }
        install(
            items = emptyList(),
            currentOccurrenceId = null,
            owner = nextOwner,
            revision = revision + 1L,
            contextLabel = null,
        )
    }

    /**
     * Installs a queue that was kept across restarts.
     *
     * The songs keep the occurrence ids they had, so the queue the listener comes back to is
     * the same one they left.
     */
    fun installRestored(
        expectedOwner: PlaybackQueueOwner,
        items: List<PlaybackQueueItem>,
        currentOccurrenceId: String?,
        contextLabel: String? = null,
    ) {
        require(owner == null || owner == expectedOwner) {
            "The playback queue belongs to another provider session"
        }
        install(
            items = items,
            currentOccurrenceId = currentOccurrenceId,
            owner = expectedOwner,
            revision = revision + 1L,
            contextLabel = contextLabel,
        )
    }

    /** Removes the upcoming rows while preserving everything through the current row. */
    fun clearUpcoming() {
        val keepThrough = currentIndex()
        val next = if (keepThrough >= 0) items.take(keepThrough + 1) else emptyList()
        install(
            items = next,
            currentOccurrenceId = currentOccurrenceId,
            owner = owner,
            revision = revision + 1L,
        )
    }

    /** Removes upcoming autoplay suggestions while preserving the current and user-queued rows. */
    fun clearSuggested(): List<Int> {
        val start = currentIndex().let { if (it < 0) 0 else it + 1 }
        val removedIndices = (start until items.size).filter { index -> items[index].suggested }
        if (removedIndices.isEmpty()) return emptyList()
        val next = items.filterIndexed { index, item -> index < start || !item.suggested }
        install(
            items = next,
            currentOccurrenceId = currentOccurrenceId,
            owner = owner,
            revision = revision + 1L,
        )
        return removedIndices
    }

    /** Records the occurrence selected by the Media3 timeline. */
    fun setCurrent(occurrenceId: String?) {
        require(occurrenceId == null || contains(occurrenceId)) {
            "Cannot select an occurrence outside the semantic queue"
        }
        val index = if (occurrenceId == null) -1 else indexOf(occurrenceId)
        val clearedSuggested = if (index >= 0 && items[index].suggested) {
            items[index] = items[index].copy(suggested = false)
            true
        } else {
            false
        }
        if (occurrenceId == currentOccurrenceId && !clearedSuggested) return
        currentOccurrenceId = occurrenceId
        revision += 1L
    }

    /** Restores a captured state and exactly the source handles it needs. */
    fun restore(state: PlaybackQueueState) {
        install(
            items = state.items,
            currentOccurrenceId = state.currentOccurrenceId,
            owner = state.owner,
            revision = state.revision,
            contextLabel = state.contextLabel,
        )
    }

    /** Returns the semantic queue in its current order. */
    fun snapshot(): PlaybackQueueSnapshot = PlaybackQueueSnapshot(
        revision = revision,
        currentOccurrenceId = currentOccurrenceId,
        owner = owner,
        entries = items.map { item ->
            PlaybackQueueEntry(
                occurrenceId = item.occurrenceId,
                track = item.track,
                isCurrent = item.occurrenceId == currentOccurrenceId,
                codec = item.source.codec,
                bitrate = item.source.bitrate,
                suggested = item.suggested,
            )
        },
        contextLabel = contextLabel,
    )

    private fun install(
        items: List<PlaybackQueueItem>,
        currentOccurrenceId: String?,
        owner: PlaybackQueueOwner?,
        revision: Long,
        contextLabel: String? = this.contextLabel,
    ) {
        this.items.clear()
        this.items += items
        this.currentOccurrenceId = currentOccurrenceId
        this.owner = owner
        this.revision = revision
        this.contextLabel = contextLabel
    }
}

/** The result of one semantic queue insertion. */
internal data class PlaybackQueueInsertion(
    val item: PlaybackQueueItem,
    val index: Int,
    val wasEmpty: Boolean,
) {
    /** Whether this insertion must start playback because no current item existed. */
    val shouldStartPlayback: Boolean
        get() = wasEmpty
}

/** Reports that Media3 could not mirror a semantic queue mutation. */
internal class PlaybackQueueProjectionException(
    message: String,
    cause: Throwable,
) : IllegalStateException(message, cause)

/**
 * Owns every semantic queue mutation.
 *
 * The semantic store is changed first and the Media3 timeline is projected second. A failed
 * projection restores the captured semantic state and deterministically rebuilds the timeline,
 * so the live source registry never keeps a handle without its matching queue occurrence. An
 * owner-changing reset is the exception: it clears the old owner and never restores it.
 */
internal class PlaybackQueueWriter(
    private val timeline: PlaybackTimeline,
    private val store: PlaybackQueueStore,
    private val sourceRegistry: PlaybackSourceRegistry,
    private val generation: Long = nextGeneration(),
) {
    /**
     * Replaces the queue with one track owned by [expectedOwner].
     *
     * The song starts at [positionMillis], so a comment left at a moment of the song can be
     * played from there.
     */
    fun replace(
        expectedOwner: PlaybackQueueOwner,
        track: Track,
        source: StreamSource,
        positionMillis: Long = 0L,
    ): PlaybackQueueItem {
        val item = store.newItem(expectedOwner, track, source)
        mutate(
            semantic = {
                store.replace(expectedOwner, item)
                item
            },
            projection = { projected -> timeline.replace(projected, positionMillis) },
        )
        return item
    }

    /** Inserts one track according to its requested queue placement. */
    fun insert(
        expectedOwner: PlaybackQueueOwner,
        track: Track,
        source: StreamSource,
        placement: QueuePlacement,
    ): PlaybackQueueInsertion {
        val wasEmpty = store.items().isEmpty()
        val currentIndex = store.currentIndex()
        val index = when {
            wasEmpty -> 0
            placement == QueuePlacement.NEXT -> (currentIndex + 1).coerceAtMost(store.items().size)
            // Keep manual queue additions ahead of autoplay suggestions, just like Spotify.
            else -> store.firstSuggestedUpcomingIndex()
        }
        val item = store.newItem(expectedOwner, track, source)
        mutate(
            semantic = {
                store.insert(expectedOwner, index, item)
                item
            },
            projection = { projected ->
                if (wasEmpty) {
                    timeline.replace(projected)
                } else {
                    timeline.insert(index, projected)
                }
            },
        )
        return PlaybackQueueInsertion(
            item = item,
            index = index,
            wasEmpty = wasEmpty,
        )
    }

    /** Inserts one occurrence at a specific index (used by undo-remove). */
    fun insertAt(
        expectedOwner: PlaybackQueueOwner,
        index: Int,
        occurrenceId: String,
        track: Track,
        source: StreamSource,
        suggested: Boolean = false,
    ): PlaybackQueueItem {
        store.requireOwner(expectedOwner)
        val clamped = index.coerceIn(0, store.items().size)
        val item = store.newItemWithId(expectedOwner, occurrenceId, track, source, suggested)
        mutate(
            semantic = {
                store.insert(expectedOwner, clamped, item)
                item
            },
            projection = { projected -> timeline.insert(clamped, projected) },
        )
        return item
    }

    /** Replaces the whole queue with the songs of a radio station or collection. */
    fun replaceAll(
        expectedOwner: PlaybackQueueOwner,
        entries: List<Pair<Track, StreamSource>>,
        startIndex: Int = 0,
        contextLabel: String? = null,
    ): List<PlaybackQueueItem> {
        require(entries.isNotEmpty()) { "Cannot replace the queue with an empty radio station" }
        val items = entries.map { (track, source) -> store.newItem(expectedOwner, track, source) }
        val safeStart = startIndex.coerceIn(0, items.lastIndex)
        mutate(
            semantic = {
                store.replaceAll(expectedOwner, items, safeStart, contextLabel)
                items
            },
            projection = { projected ->
                timeline.replaceAll(
                    items = projected,
                    currentOccurrenceId = projected.getOrNull(safeStart)?.occurrenceId,
                    positionMillis = 0L,
                    playWhenReady = false,
                )
            },
        )
        return items
    }

    /** Appends several tracks to the end of the queue. */
    fun append(
        expectedOwner: PlaybackQueueOwner,
        entries: List<Pair<Track, StreamSource>>,
    ): List<PlaybackQueueItem> = appendItems(expectedOwner, entries, suggested = false)

    /** Appends autoplay suggestions to the end of the queue. */
    fun appendSuggested(
        expectedOwner: PlaybackQueueOwner,
        entries: List<Pair<Track, StreamSource>>,
    ): List<PlaybackQueueItem> = appendItems(expectedOwner, entries, suggested = true)

    private fun appendItems(
        expectedOwner: PlaybackQueueOwner,
        entries: List<Pair<Track, StreamSource>>,
        suggested: Boolean,
    ): List<PlaybackQueueItem> {
        require(entries.isNotEmpty()) { "Cannot append an empty set of queue items" }
        val newItems = entries.map { (track, source) ->
            store.newItem(expectedOwner, track, source, suggested = suggested)
        }
        mutate(
            semantic = {
                store.append(expectedOwner, newItems)
                newItems
            },
            projection = { projected ->
                val start = store.items().size - projected.size
                projected.forEachIndexed { index, item -> timeline.insert(start + index, item) }
            },
        )
        return newItems
    }

    /** Removes one upcoming occurrence and its live source. */
    fun remove(expectedOwner: PlaybackQueueOwner, index: Int): Boolean {
        val occurrenceId = store.items().getOrNull(index)?.occurrenceId ?: return false
        return remove(expectedOwner, occurrenceId)
    }

    /** Removes one upcoming occurrence addressed by its stable id. */
    fun remove(expectedOwner: PlaybackQueueOwner, occurrenceId: String): Boolean {
        store.requireOwner(expectedOwner)
        val index = store.indexOf(occurrenceId)
        if (!QueueOrder.canRemove(index, store.currentIndex())) return false
        mutate(
            semantic = { store.remove(index) },
            projection = { timeline.remove(index) },
            registerSources = false,
        )
        return true
    }

    /** Moves one upcoming occurrence and keeps its source attached. */
    fun move(
        expectedOwner: PlaybackQueueOwner,
        index: Int,
        direction: QueueMoveDirection,
    ): Boolean {
        val occurrenceId = store.items().getOrNull(index)?.occurrenceId ?: return false
        return move(expectedOwner, occurrenceId, direction)
    }

    /** Moves one upcoming occurrence addressed by its stable id. */
    fun move(
        expectedOwner: PlaybackQueueOwner,
        occurrenceId: String,
        direction: QueueMoveDirection,
    ): Boolean {
        store.requireOwner(expectedOwner)
        val index = store.indexOf(occurrenceId)
        val destination = QueueOrder.destination(
            index = index,
            direction = direction,
            itemCount = store.items().size,
            currentIndex = store.currentIndex(),
        ) ?: return false
        mutate(
            semantic = { store.move(index, destination) },
            projection = { timeline.move(index, destination) },
            registerSources = false,
        )
        return true
    }

    /** Moves one upcoming occurrence directly to [destination] within the upcoming queue. */
    fun moveTo(
        expectedOwner: PlaybackQueueOwner,
        occurrenceId: String,
        destination: Int,
    ): Boolean {
        store.requireOwner(expectedOwner)
        val index = store.indexOf(occurrenceId)
        val target = QueueOrder.clampUpcomingDestination(
            index = index,
            destination = destination,
            itemCount = store.items().size,
            currentIndex = store.currentIndex(),
        ) ?: return false
        if (target == index) return false
        mutate(
            semantic = { store.move(index, target) },
            projection = { timeline.move(index, target) },
            registerSources = false,
        )
        return true
    }

    /**
     * Restores a queue kept across restarts.
     *
     * The songs come back with the occurrence ids they had, and the queue waits at the place
     * the listener left it, so the next launch offers the same queue again.
     */
    fun restore(
        expectedOwner: PlaybackQueueOwner,
        items: List<PlaybackQueueItem>,
        currentOccurrenceId: String?,
        positionMillis: Long,
        playWhenReady: Boolean,
        contextLabel: String? = null,
    ) {
        require(items.isNotEmpty()) { "Cannot restore an empty queue" }
        mutate(
            semantic = {
                store.installRestored(expectedOwner, items, currentOccurrenceId, contextLabel)
                items
            },
            projection = { projected ->
                timeline.replaceAll(
                    items = projected,
                    currentOccurrenceId = currentOccurrenceId,
                    positionMillis = positionMillis,
                    playWhenReady = playWhenReady,
                )
            },
        )
    }

    /** Creates one occurrence with a known id, owned by [expectedOwner]. */
    fun restoredItem(
        expectedOwner: PlaybackQueueOwner,
        occurrenceId: String,
        track: Track,
        source: StreamSource,
        suggested: Boolean = false,
    ): PlaybackQueueItem =
        store.newItemWithId(expectedOwner, occurrenceId, track, source, suggested = suggested)

    /** Removes the whole queue after the provider session changes. */
    fun reset(nextOwner: PlaybackQueueOwner) {
        store.reset(nextOwner)
        var sourceFailure: Exception? = null
        var timelineFailure: Exception? = null
        for (attempt in 0 until 2) {
            try {
                sourceRegistry.clear()
                sourceFailure = null
            } catch (error: Exception) {
                sourceFailure = error
            }
            try {
                timeline.clear()
                timelineFailure = null
            } catch (error: Exception) {
                timelineFailure = error
            }
            if (sourceFailure == null && timelineFailure == null) return
        }
        val cause = timelineFailure ?: sourceFailure
            ?: IllegalStateException("The playback queue could not be cleared")
        val failure = PlaybackQueueProjectionException(
            "Cannot clear the playback queue for a new provider session",
            cause,
        )
        if (sourceFailure != null && sourceFailure !== cause) failure.addSuppressed(sourceFailure)
        throw failure
    }

    /** Removes the upcoming rows while preserving the current item. */
    fun clear(expectedOwner: PlaybackQueueOwner) {
        store.requireOwner(expectedOwner)
        val currentIndex = store.currentIndex()
        if (currentIndex < 0) return
        val lastIndex = store.items().lastIndex
        if (lastIndex <= currentIndex) return
        mutate(
            semantic = { store.clearUpcoming() },
            projection = { timeline.removeRange(currentIndex + 1, lastIndex + 1) },
            registerSources = false,
        )
    }

    /** Removes upcoming autoplay suggestions while preserving the current and user-queued rows. */
    fun clearSuggested(expectedOwner: PlaybackQueueOwner): Boolean {
        store.requireOwner(expectedOwner)
        if (store.suggestedUpcomingCount() == 0) return false
        val removed = mutate(
            semantic = { store.clearSuggested() },
            projection = { indices ->
                for ((from, toExclusive) in contiguousRangesDescending(indices)) {
                    timeline.removeRange(from, toExclusive)
                }
            },
            registerSources = false,
        )
        return removed.isNotEmpty()
    }

    /** Selects one occurrence and starts it from its beginning. */
    fun play(expectedOwner: PlaybackQueueOwner, occurrenceId: String): Boolean {
        store.requireOwner(expectedOwner)
        val index = store.indexOf(occurrenceId)
        if (index < 0) return false
        mutate(
            semantic = { store.setCurrent(occurrenceId) },
            projection = { timeline.seekTo(index, 0L) },
            registerSources = false,
        )
        return true
    }

    /** Records the occurrence selected by the Media3 timeline. */
    fun onCurrentItemChanged(occurrenceId: String?) {
        if (occurrenceId == null) {
            if (store.items().isNotEmpty()) return
            store.setCurrent(null)
            return
        }
        if (!store.contains(occurrenceId)) return
        store.setCurrent(occurrenceId)
    }

    /** Rebuilds Media3 from the semantic queue when the two orders diverge. */
    fun reconcile() {
        val expected = store.items()
        val matches = timeline.itemCount == expected.size && expected.indices.all { index ->
            timeline.itemId(index) == expected[index].occurrenceId
        }
        if (!matches) {
            val playbackState = timeline.captureState()
            val currentOccurrenceId = playbackState.currentOccurrenceId
                ?.takeIf { occurrenceId -> expected.any { it.occurrenceId == occurrenceId } }
                ?: store.currentOccurrenceId()
            val positionMillis = if (
                playbackState.currentOccurrenceId == currentOccurrenceId
            ) {
                playbackState.positionMillis
            } else {
                0L
            }
            registerSources(expected)
            timeline.replaceAll(
                items = expected,
                currentOccurrenceId = currentOccurrenceId,
                positionMillis = positionMillis,
                playWhenReady = playbackState.playWhenReady,
            )
        }
    }

    /** Returns the service-owned queue snapshot. */
    fun snapshot(): PlaybackQueueSnapshot = store.snapshot().copy(generation = generation)

    /** Returns the queue generation without allocating a snapshot. */
    fun generation(): Long = generation

    /** Returns the queue revision without allocating a snapshot. */
    fun revision(): Long = store.revision()

    /** Returns the track currently selected by the semantic queue. */
    fun currentTrack(): Track? = store.currentTrack()

    /** Returns the source the current song plays from. */
    fun currentSource(): StreamSource? = store.currentSource()

    /** Returns the next upcoming item after the current one, if any. */
    fun nextItem(): PlaybackQueueItem? = store.nextItem()

    /** Updates the resolved source metadata attached to a lazy queue entry. */
    fun updateResolvedSource(resolved: StreamSource): Boolean = store.updateSource(resolved)

    /** Returns how many tracks are queued after the current one. */
    fun upcomingCount(): Int = store.upcomingCount()

    /** Returns how many autoplay suggestions are queued after the current track. */
    fun suggestedUpcomingCount(): Int = store.suggestedUpcomingCount()

    /** Returns the provider id of the last track in the queue, when one exists. */
    fun lastTrackId(): String? = store.lastTrackId()

    /** Returns the provider ids of the songs the queue already holds. */
    fun heardTrackIds(): Set<String> = store.heardTrackIds()

    private fun <T> mutate(
        semantic: () -> T,
        projection: (T) -> Unit,
        registerSources: Boolean = true,
    ): T {
        reconcile()
        val before = store.state()
        val timelineBefore = timeline.captureState()
        val result = try {
            semantic()
        } catch (error: Exception) {
            rollback(before, timelineBefore, error)
        }
        try {
            if (registerSources) {
                registerSources(store.items())
            }
            projection(result)
        } catch (projectionError: Exception) {
            rollback(before, timelineBefore, projectionError)
        }
        forgetRemovedSources(before.items, store.items())
        return result
    }

    /** Groups sorted ascending indices into contiguous half-open ranges in descending order. */
    private fun contiguousRangesDescending(indices: List<Int>): List<Pair<Int, Int>> {
        if (indices.isEmpty()) return emptyList()
        val ranges = mutableListOf<Pair<Int, Int>>()
        var rangeEnd = indices.last() + 1
        var rangeStart = indices.last()
        for (cursor in indices.lastIndex - 1 downTo 0) {
            val value = indices[cursor]
            if (value == rangeStart - 1) {
                rangeStart = value
            } else {
                ranges.add(rangeStart to rangeEnd)
                rangeEnd = value + 1
                rangeStart = value
            }
        }
        ranges.add(rangeStart to rangeEnd)
        return ranges
    }

    private fun rollback(
        before: PlaybackQueueState,
        timelineBefore: PlaybackTimelineState,
        projectionError: Exception,
    ): Nothing {
        var rollbackError: Exception? = null
        val failedItems = store.items()
        for (attempt in 0 until 2) {
            try {
                store.restore(before)
                registerSources(before.items)
                val positionMillis = if (
                    timelineBefore.currentOccurrenceId == before.currentOccurrenceId
                ) {
                    timelineBefore.positionMillis
                } else {
                    0L
                }
                timeline.replaceAll(
                    items = before.items,
                    currentOccurrenceId = before.currentOccurrenceId,
                    positionMillis = positionMillis,
                    playWhenReady = timelineBefore.playWhenReady,
                )
                break
            } catch (error: Exception) {
                rollbackError = error
            }
        }
        forgetRemovedSources(failedItems, before.items)
        val failure = PlaybackQueueProjectionException(
            "Cannot project the semantic queue into Media3",
            projectionError,
        )
        rollbackError?.let(failure::addSuppressed)
        throw failure
    }

    /** Makes every source needed by the semantic queue resolvable before projection. */
    private fun registerSources(items: List<PlaybackQueueItem>) {
        items.forEach { item -> sourceRegistry.register(item.source) }
    }

    /** Removes only source handles that the new semantic queue no longer owns. */
    private fun forgetRemovedSources(
        previous: List<PlaybackQueueItem>,
        next: List<PlaybackQueueItem>,
    ) {
        val nextSourceIds = next.mapTo(mutableSetOf()) { item -> item.source.sourceId }
        previous
            .mapTo(mutableSetOf()) { item -> item.source.sourceId }
            .filterNot(nextSourceIds::contains)
            .forEach(sourceRegistry::forget)
    }

    companion object {
        private val generationSequence = AtomicLong()

        /** Returns a process-monotonic queue generation. */
        fun nextGeneration(): Long = generationSequence.incrementAndGet()
    }
}
