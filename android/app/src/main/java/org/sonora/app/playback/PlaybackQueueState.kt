package org.sonora.app.playback

/** Remembers the result of completed queue mutations so an uncertain retry is idempotent. */
internal class PlaybackOperationLedger(
    private val limit: Int = 128,
) {
    private var owner: PlaybackQueueOwner? = null
    private val completed = linkedMapOf<String, PlaybackQueueSnapshot>()

    /** Returns the snapshot produced by an already completed operation for [owner]. */
    fun completed(
        owner: PlaybackQueueOwner,
        operationId: String,
    ): PlaybackQueueSnapshot? = if (this.owner == owner) completed[operationId] else null

    /** Records one successful operation and drops the oldest entry when the ledger is full. */
    fun remember(
        owner: PlaybackQueueOwner,
        operationId: String,
        snapshot: PlaybackQueueSnapshot,
    ) {
        require(snapshot.owner == owner) { "the operation result does not belong to its queue owner" }
        if (this.owner != owner) {
            completed.clear()
            this.owner = owner
        }
        completed.remove(operationId)
        completed[operationId] = snapshot
        while (completed.size > limit) {
            val oldest = completed.keys.firstOrNull() ?: break
            completed.remove(oldest)
        }
    }

    /** Removes every remembered operation, such as after the provider session changes. */
    fun clear() {
        owner = null
        completed.clear()
    }
}

/** Accepts only the newest queue snapshot owned by the current provider session. */
internal class PlaybackQueueSnapshotTracker {
    var current: PlaybackQueueSnapshot = PlaybackQueueSnapshot()
        private set

    /** Accepts a snapshot when it belongs to [owner] and is not older than the current one. */
    fun accept(candidate: PlaybackQueueSnapshot, owner: PlaybackQueueOwner?): Boolean {
        if (owner == null || candidate.owner != owner) return false
        val previous = current
        if (candidate.generation < previous.generation) return false
        if (
            candidate.generation == previous.generation &&
            candidate.revision < previous.revision
        ) {
            return false
        }
        current = candidate
        return true
    }

    /** Clears the visible queue while a provider session is being replaced. */
    fun clear() {
        current = PlaybackQueueSnapshot()
    }
}
