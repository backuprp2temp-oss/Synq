package org.sonora.app.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.sonora.app.core.model.ProviderScope
import org.sonora.app.core.model.StreamSource
import org.sonora.app.core.model.StreamSourceKind
import org.sonora.app.core.model.Track

/** Pins the semantic queue and live-source contract used by Media3 playback. */
class PlaybackQueueWriterTest {
    @Test
    fun `the same track can occupy the queue twice with distinct occurrence ids`() {
        val fixture = fixture()
        val track = track("track-1")

        fixture.writer.replace(fixture.owner, track, source("source-1"))
        fixture.writer.insert(
            fixture.owner,
            track,
            source("source-2", "track-1"),
            QueuePlacement.APPEND,
        )

        val queue = fixture.writer.snapshot().entries
        assertEquals(2, queue.size)
        assertNotEquals(queue[0].occurrenceId, queue[1].occurrenceId)
        assertEquals(setOf("source-1", "source-2"), fixture.registry.sourceIds)
    }

    @Test
    fun `replacing the queue drops every old source handle`() {
        val fixture = fixture()
        val track = track("track-1")

        fixture.writer.replace(fixture.owner, track, source("source-1"))
        fixture.writer.insert(
            fixture.owner,
            track,
            source("source-2", "track-1"),
            QueuePlacement.APPEND,
        )
        fixture.writer.replace(fixture.owner, track, source("source-3", "track-1"))

        assertEquals(listOf("source-3"), fixture.registry.sourceIds.toList())
        assertEquals(1, fixture.writer.snapshot().entries.size)
    }

    @Test
    fun `play next inserts immediately after the current occurrence`() {
        val fixture = fixture()

        fixture.writer.replace(fixture.owner, track("track-1"), source("source-1"))
        fixture.writer.insert(
            fixture.owner,
            track("track-2"),
            source("source-2"),
            QueuePlacement.NEXT,
        )
        fixture.writer.insert(
            fixture.owner,
            track("track-3"),
            source("source-3"),
            QueuePlacement.NEXT,
        )

        assertEquals(
            listOf("track-1", "track-3", "track-2"),
            fixture.writer.snapshot().entries.map { entry -> entry.track.id },
        )
    }

    @Test
    fun `removing one duplicate forgets only the removed source`() {
        val fixture = fixture()
        val track = track("track-1")

        fixture.writer.replace(fixture.owner, track, source("source-1"))
        fixture.writer.insert(
            fixture.owner,
            track,
            source("source-2", "track-1"),
            QueuePlacement.APPEND,
        )
        assertTrue(fixture.writer.remove(fixture.owner, 1))

        assertEquals(listOf("source-1"), fixture.registry.sourceIds.toList())
        assertEquals(1, fixture.writer.snapshot().entries.size)
        assertEquals("track-1", fixture.writer.snapshot().entries.single().track.id)
    }

    @Test
    fun `moving an upcoming occurrence changes order without losing its source`() {
        val fixture = fixture()

        fixture.writer.replace(fixture.owner, track("track-1"), source("source-1"))
        fixture.writer.insert(
            fixture.owner,
            track("track-2"),
            source("source-2"),
            QueuePlacement.APPEND,
        )
        fixture.writer.insert(
            fixture.owner,
            track("track-3"),
            source("source-3"),
            QueuePlacement.APPEND,
        )
        assertTrue(fixture.writer.move(fixture.owner, 2, QueueMoveDirection.UP))

        assertEquals(
            listOf("track-1", "track-3", "track-2"),
            fixture.writer.snapshot().entries.map { entry -> entry.track.id },
        )
        assertEquals(setOf("source-1", "source-2", "source-3"), fixture.registry.sourceIds)
    }

    @Test
    fun `the current and played rows cannot move`() {
        val fixture = fixture()

        fixture.writer.replace(fixture.owner, track("track-1"), source("source-1"))
        fixture.writer.insert(
            fixture.owner,
            track("track-2"),
            source("source-2"),
            QueuePlacement.APPEND,
        )
        fixture.writer.insert(
            fixture.owner,
            track("track-3"),
            source("source-3"),
            QueuePlacement.APPEND,
        )

        assertFalse(fixture.writer.move(fixture.owner, 0, QueueMoveDirection.DOWN))
        assertFalse(fixture.writer.move(fixture.owner, 1, QueueMoveDirection.UP))
        assertEquals(
            listOf("track-1", "track-2", "track-3"),
            fixture.writer.snapshot().entries.map { entry -> entry.track.id },
        )
    }

    @Test
    fun `the current row cannot be removed`() {
        val fixture = fixture()
        val current = fixture.writer.replace(
            fixture.owner,
            track("track-1"),
            source("source-1"),
        )

        assertFalse(fixture.writer.remove(fixture.owner, current.occurrenceId))
        assertFalse(fixture.writer.remove(fixture.owner, 0))
        assertEquals(1, fixture.writer.snapshot().entries.size)
        assertEquals(setOf("source-1"), fixture.registry.sourceIds)
    }

    @Test
    fun `clearing the queue preserves played and current rows`() {
        val fixture = fixture()

        fixture.writer.replace(fixture.owner, track("track-1"), source("source-1"))
        fixture.writer.insert(
            fixture.owner,
            track("track-2"),
            source("source-2"),
            QueuePlacement.APPEND,
        )
        fixture.writer.insert(
            fixture.owner,
            track("track-3"),
            source("source-3"),
            QueuePlacement.APPEND,
        )
        fixture.timeline.select(1)
        fixture.writer.onCurrentItemChanged(fixture.timeline.currentItemId())

        fixture.writer.clear(fixture.owner)

        assertEquals(
            listOf("track-1", "track-2"),
            fixture.writer.snapshot().entries.map { entry -> entry.track.id },
        )
        assertEquals(setOf("source-1", "source-2"), fixture.registry.sourceIds)
        assertEquals("track-2", fixture.writer.currentTrack()?.id)
    }

    @Test
    fun `the current track follows the Media3 occurrence identity`() {
        val fixture = fixture()

        fixture.writer.replace(fixture.owner, track("track-1"), source("source-1"))
        fixture.writer.insert(
            fixture.owner,
            track("track-2"),
            source("source-2"),
            QueuePlacement.APPEND,
        )
        fixture.timeline.select(1)
        fixture.writer.onCurrentItemChanged(fixture.timeline.currentItemId())

        assertEquals("track-2", fixture.writer.currentTrack()?.id)
        assertFalse(fixture.writer.snapshot().entries.isEmpty())
    }

    @Test
    fun `source handles are ready before Media3 is projected`() {
        val fixture = fixture()
        fixture.writer.replace(fixture.owner, track("track-1"), source("source-1"))
        fixture.timeline.beforeMutation = {
            assertEquals(2, fixture.store.items().size)
            assertEquals(setOf("source-1", "source-2"), fixture.registry.sourceIds)
        }

        fixture.writer.insert(
            fixture.owner,
            track("track-2"),
            source("source-2"),
            QueuePlacement.APPEND,
        )

        assertEquals(2, fixture.timeline.itemCount)
    }

    @Test
    fun `a failed projection rolls back the semantic queue and source registry`() {
        val fixture = fixture()
        fixture.writer.replace(fixture.owner, track("track-1"), source("source-1"))
        fixture.timeline.failAfterNextMutation = true

        val result = runCatching {
            fixture.writer.insert(
                fixture.owner,
                track("track-2"),
                source("source-2"),
                QueuePlacement.APPEND,
            )
        }

        assertTrue(result.exceptionOrNull() is PlaybackQueueProjectionException)
        assertEquals(
            listOf("track-1"),
            fixture.writer.snapshot().entries.map { entry -> entry.track.id },
        )
        assertEquals(setOf("source-1"), fixture.registry.sourceIds)
        assertEquals(listOf("occurrence-1"), fixture.timeline.occurrenceIds)
        assertEquals(1, fixture.timeline.rebuildCount)
    }

    @Test
    fun `a failed projection restores the previous playback position`() {
        val fixture = fixture()
        fixture.writer.replace(fixture.owner, track("track-1"), source("source-1"))
        fixture.timeline.positionMillis = 12_345L
        fixture.timeline.playWhenReady = true
        fixture.timeline.failAfterNextMutation = true

        runCatching {
            fixture.writer.insert(
                fixture.owner,
                track("track-2"),
                source("source-2"),
                QueuePlacement.APPEND,
            )
        }

        assertEquals(12_345L, fixture.timeline.positionMillis)
        assertTrue(fixture.timeline.playWhenReady)
    }

    @Test
    fun `resetting after a session change clears the queue and every source`() {
        val fixture = fixture()
        fixture.writer.replace(fixture.owner, track("track-1"), source("source-1"))
        fixture.writer.insert(
            fixture.owner,
            track("track-2"),
            source("source-2"),
            QueuePlacement.APPEND,
        )
        fixture.timeline.playWhenReady = true

        val nextOwner = fixture.owner.copy(epoch = fixture.owner.epoch + 1L)
        fixture.writer.reset(nextOwner)

        assertTrue(fixture.writer.snapshot().entries.isEmpty())
        assertEquals(nextOwner, fixture.writer.snapshot().owner)
        assertTrue(fixture.registry.sourceIds.isEmpty())
        assertTrue(fixture.timeline.occurrenceIds.isEmpty())
        assertFalse(fixture.timeline.playWhenReady)
    }

    @Test
    fun `one queue cannot mix provider profiles`() {
        val fixture = fixture()
        fixture.writer.replace(fixture.owner, track("track-1"), source("source-1"))

        val otherProfile = source("source-2").copy(
            scope = ProviderScope(
                provider = "youtube",
                account = "youtube-guest",
                profile = "other-profile",
            ),
        )
        val result = runCatching {
            fixture.writer.insert(
                fixture.owner,
                track("track-2"),
                otherProfile,
                QueuePlacement.APPEND,
            )
        }

        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        assertEquals(1, fixture.writer.snapshot().entries.size)
    }

    @Test
    fun `a stale session epoch cannot mutate an owned queue`() {
        val fixture = fixture()
        fixture.writer.replace(fixture.owner, track("track-1"), source("source-1"))
        val staleOwner = fixture.owner.copy(epoch = fixture.owner.epoch - 1L)

        val result = runCatching {
            fixture.writer.insert(
                staleOwner,
                track("track-2"),
                source("source-2").copy(sessionEpoch = staleOwner.epoch),
                QueuePlacement.APPEND,
            )
        }

        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        assertEquals(1, fixture.writer.snapshot().entries.size)
    }

    @Test
    fun `a failed owner reset stays cleared under the new session`() {
        val fixture = fixture()
        fixture.writer.replace(fixture.owner, track("track-1"), source("source-1", "track-1"))
        val nextOwner = fixture.owner.copy(epoch = fixture.owner.epoch + 1L)
        fixture.timeline.failClearCount = 2

        val result = runCatching {
            fixture.writer.reset(nextOwner)
        }

        assertTrue(result.exceptionOrNull() is PlaybackQueueProjectionException)
        assertEquals(nextOwner, fixture.writer.snapshot().owner)
        assertTrue(fixture.writer.snapshot().entries.isEmpty())
        assertTrue(fixture.registry.sourceIds.isEmpty())
        assertTrue(fixture.timeline.occurrenceIds.isEmpty())
    }

    @Test
    fun `a source from an older session cannot enter the current queue`() {
        val fixture = fixture()
        val staleSource = source("source-1").copy(sessionEpoch = fixture.owner.epoch - 1L)

        val result = runCatching {
            fixture.writer.replace(fixture.owner, track("track-1"), staleSource)
        }

        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        assertTrue(fixture.writer.snapshot().entries.isEmpty())
    }

    @Test
    fun `a source cannot be paired with another track`() {
        val fixture = fixture()
        val result = runCatching {
            fixture.writer.replace(fixture.owner, track("track-1"), source("source-2"))
        }

        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        assertTrue(fixture.writer.snapshot().entries.isEmpty())
    }

    @Test
    fun `a different owner cannot replace an established queue`() {
        val fixture = fixture()
        val otherOwner = fixture.owner.copy(epoch = fixture.owner.epoch + 1L)

        fixture.writer.replace(fixture.owner, track("track-1"), source("source-1"))
        val result = runCatching {
            fixture.writer.insert(
                otherOwner,
                track("track-2"),
                source("source-2").copy(sessionEpoch = otherOwner.epoch),
                QueuePlacement.APPEND,
            )
        }

        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        assertEquals(fixture.owner, fixture.writer.snapshot().owner)
    }

    @Test
    fun `inserting into an empty queue requests playback for every placement`() {
        QueuePlacement.entries.forEach { placement ->
            val fixture = fixture()

            val insertion = fixture.writer.insert(
                fixture.owner,
                track("track-1"),
                source("source-1"),
                placement,
            )

            assertTrue(insertion.wasEmpty)
            assertTrue(insertion.shouldStartPlayback)
        }
    }

    @Test
    fun `a radio station replaces the queue with its own songs`() {
        val fixture = fixture()
        fixture.writer.replace(fixture.owner, track("track-1"), source("source-1"))

        val items = fixture.writer.replaceAll(
            fixture.owner,
            listOf(
                track("track-2") to source("source-2"),
                track("track-3") to source("source-3"),
            ),
        )

        val queue = fixture.writer.snapshot().entries
        assertEquals(listOf("track-2", "track-3"), queue.map { entry -> entry.track.id })
        assertEquals(items.first().occurrenceId, fixture.writer.snapshot().currentOccurrenceId)
        assertEquals(setOf("source-2", "source-3"), fixture.registry.sourceIds)
    }

    @Test
    fun `the next stretch of a radio station is appended behind the songs already queued`() {
        val fixture = fixture()

        fixture.writer.replaceAll(
            fixture.owner,
            listOf(track("track-1") to source("source-1")),
        )
        fixture.writer.append(
            fixture.owner,
            listOf(
                track("track-2") to source("source-2"),
                track("track-3") to source("source-3"),
            ),
        )

        val queue = fixture.writer.snapshot().entries
        assertEquals(listOf("track-1", "track-2", "track-3"), queue.map { entry -> entry.track.id })
        assertEquals(
            listOf("occurrence-1", "occurrence-2", "occurrence-3"),
            fixture.timeline.occurrenceIds,
        )
    }

    @Test
    fun `an empty stretch of a radio station cannot be appended`() {
        val fixture = fixture()
        fixture.writer.replace(fixture.owner, track("track-1"), source("source-1"))

        val result = runCatching { fixture.writer.append(fixture.owner, emptyList()) }

        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        assertEquals(1, fixture.writer.snapshot().entries.size)
    }

    @Test
    fun `the queue tells what it has already heard`() {
        val fixture = fixture()
        fixture.writer.replaceAll(
            fixture.owner,
            listOf(
                track("track-1") to source("source-1"),
                track("track-2") to source("source-2"),
            ),
        )

        assertEquals(setOf("track-1", "track-2"), fixture.writer.heardTrackIds())

        fixture.writer.remove(fixture.owner, 1)

        assertEquals(setOf("track-1"), fixture.writer.heardTrackIds())
    }

    @Test
    fun `a radio station cannot be queued under another provider session`() {
        val fixture = fixture()
        fixture.writer.replace(fixture.owner, track("track-1"), source("source-1"))
        val otherOwner = fixture.owner.copy(epoch = fixture.owner.epoch + 1L)

        val result = runCatching {
            fixture.writer.append(
                otherOwner,
                listOf(track("track-2") to source("source-2").copy(sessionEpoch = otherOwner.epoch)),
            )
        }

        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        assertEquals(1, fixture.writer.snapshot().entries.size)
    }

    @Test
    fun `a queue kept across restarts comes back with its occurrence ids`() {
        val fixture = fixture()
        val items = listOf(
            fixture.writer.restoredItem(
                fixture.owner,
                "occurrence-1",
                track("track-1"),
                source("source-1"),
            ),
            fixture.writer.restoredItem(
                fixture.owner,
                "occurrence-2",
                track("track-2"),
                source("source-2"),
            ),
        )

        fixture.writer.restore(
            expectedOwner = fixture.owner,
            items = items,
            currentOccurrenceId = "occurrence-2",
            positionMillis = 42_000L,
            playWhenReady = false,
        )

        val queue = fixture.writer.snapshot().entries
        assertEquals(listOf("track-1", "track-2"), queue.map { entry -> entry.track.id })
        assertEquals(
            listOf("occurrence-1", "occurrence-2"),
            queue.map { entry -> entry.occurrenceId },
        )
        assertEquals("occurrence-2", fixture.writer.snapshot().currentOccurrenceId)
        assertEquals(42_000L, fixture.timeline.positionMillis)
        assertFalse(fixture.timeline.playWhenReady)
        assertEquals(setOf("source-1", "source-2"), fixture.registry.sourceIds)
    }

    @Test
    fun `a restored queue waits at its place instead of playing`() {
        val fixture = fixture()
        val items = listOf(
            fixture.writer.restoredItem(
                fixture.owner,
                "occurrence-1",
                track("track-1"),
                source("source-1"),
            ),
        )

        fixture.writer.restore(
            expectedOwner = fixture.owner,
            items = items,
            currentOccurrenceId = "occurrence-1",
            positionMillis = 0L,
            playWhenReady = false,
        )

        assertEquals("track-1", fixture.writer.currentTrack()?.id)
        assertFalse(fixture.timeline.playWhenReady)
    }

    @Test
    fun `an empty queue cannot be restored`() {
        val fixture = fixture()

        val result = runCatching {
            fixture.writer.restore(
                expectedOwner = fixture.owner,
                items = emptyList(),
                currentOccurrenceId = null,
                positionMillis = 0L,
                playWhenReady = false,
            )
        }

        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        assertTrue(fixture.writer.snapshot().entries.isEmpty())
    }

    @Test
    fun `a source from another session cannot enter a restored queue`() {
        val fixture = fixture()
        val staleSource = source("source-1").copy(sessionEpoch = fixture.owner.epoch - 1L)

        val result = runCatching {
            fixture.writer.restoredItem(
                fixture.owner,
                "occurrence-1",
                track("track-1"),
                staleSource,
            )
        }

        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
    }

    @Test
    fun `a queue entry says what the provider serves its song as`() {
        val fixture = fixture()
        val source = source("source-1").copy(codec = "opus", bitrate = 96_000)

        fixture.writer.replace(fixture.owner, track("track-1"), source)

        val entry = fixture.writer.snapshot().entries.single()
        assertEquals("opus", entry.codec)
        assertEquals(96_000, entry.bitrate)
    }

    @Test
    fun `a song starts at the moment a comment was left at`() {
        val fixture = fixture()

        fixture.writer.replace(fixture.owner, track("track-1"), source("source-1"), 42_000L)

        assertEquals(42_000L, fixture.timeline.positionMillis)
    }

    @Test
    fun `a song starts at its beginning when no moment was asked for`() {
        val fixture = fixture()

        fixture.writer.replace(fixture.owner, track("track-1"), source("source-1"))

        assertEquals(0L, fixture.timeline.positionMillis)
    }

    @Test
    fun `manual queue additions insert before autoplay suggestions`() {
        val fixture = fixture()

        fixture.writer.replace(fixture.owner, track("track-1"), source("source-1"))
        fixture.writer.appendSuggested(
            fixture.owner,
            listOf(
                track("track-2") to source("source-2"),
                track("track-3") to source("source-3"),
            ),
        )
        fixture.writer.insert(
            fixture.owner,
            track("track-4"),
            source("source-4"),
            QueuePlacement.APPEND,
        )
        fixture.writer.insert(
            fixture.owner,
            track("track-5"),
            source("source-5"),
            QueuePlacement.LAST,
        )

        val entries = fixture.writer.snapshot().entries
        assertEquals(
            listOf("track-1", "track-4", "track-5", "track-2", "track-3"),
            entries.map { it.track.id },
        )
        assertEquals(
            listOf(false, false, false, true, true),
            entries.map { it.suggested },
        )
        assertEquals(2, fixture.writer.suggestedUpcomingCount())
    }

    @Test
    fun `moving a suggested track ahead of user queue promotes it`() {
        val fixture = fixture()

        fixture.writer.replace(fixture.owner, track("track-1"), source("source-1"))
        fixture.writer.insert(
            fixture.owner,
            track("track-2"),
            source("source-2"),
            QueuePlacement.APPEND,
        )
        fixture.writer.appendSuggested(
            fixture.owner,
            listOf(track("track-3") to source("source-3")),
        )

        assertTrue(fixture.writer.move(fixture.owner, 2, QueueMoveDirection.UP))

        val entries = fixture.writer.snapshot().entries
        assertEquals(listOf("track-1", "track-3", "track-2"), entries.map { it.track.id })
        assertEquals(listOf(false, false, false), entries.map { it.suggested })
    }

    @Test
    fun `clearing suggestions removes only upcoming autoplay rows and their sources`() {
        val fixture = fixture()

        fixture.writer.replace(fixture.owner, track("track-1"), source("source-1"))
        fixture.writer.insert(
            fixture.owner,
            track("track-2"),
            source("source-2"),
            QueuePlacement.APPEND,
        )
        fixture.writer.appendSuggested(
            fixture.owner,
            listOf(
                track("track-3") to source("source-3"),
                track("track-4") to source("source-4"),
            ),
        )

        assertTrue(fixture.writer.clearSuggested(fixture.owner))

        val entries = fixture.writer.snapshot().entries
        assertEquals(listOf("track-1", "track-2"), entries.map { it.track.id })
        assertEquals(setOf("source-1", "source-2"), fixture.registry.sourceIds)
        assertEquals(0, fixture.writer.suggestedUpcomingCount())
        assertFalse(fixture.writer.clearSuggested(fixture.owner))
    }

    @Test
    fun `playing a suggested track clears its suggested flag once current`() {
        val fixture = fixture()

        fixture.writer.replace(fixture.owner, track("track-1"), source("source-1"))
        fixture.writer.appendSuggested(
            fixture.owner,
            listOf(
                track("track-2") to source("source-2"),
                track("track-3") to source("source-3"),
            ),
        )

        val suggestedId = fixture.writer.snapshot().entries[1].occurrenceId
        assertTrue(fixture.writer.play(fixture.owner, suggestedId))

        val entries = fixture.writer.snapshot().entries
        assertEquals(listOf(false, false, true), entries.map { it.suggested })
        assertEquals(1, fixture.writer.suggestedUpcomingCount())
    }

    private fun fixture(): Fixture {
        val registry = FakeSourceRegistry()
        val timeline = FakeTimeline()
        var sequence = 0
        val store = PlaybackQueueStore(
            occurrenceIds = { "occurrence-${++sequence}" },
        )
        val owner = PlaybackQueueOwner(
            scope = ProviderScope(
                provider = "youtube",
                account = "youtube-guest",
                profile = "guest",
            ),
            epoch = 1L,
        )
        return Fixture(
            writer = PlaybackQueueWriter(
                timeline = timeline,
                store = store,
                sourceRegistry = registry,
                generation = 1L,
            ),
            registry = registry,
            timeline = timeline,
            store = store,
            owner = owner,
        )
    }

    @Test
    fun `moveTo reorders upcoming track directly and clamps destination`() {
        val fixture = fixture()
        val first = fixture.writer.replace(fixture.owner, track("a"), source("source-a", "a"))
        val second = fixture.writer.insert(
            fixture.owner,
            track("b"),
            source("source-b", "b"),
            QueuePlacement.LAST,
        ).item
        val third = fixture.writer.insert(
            fixture.owner,
            track("c"),
            source("source-c", "c"),
            QueuePlacement.LAST,
        ).item
        val fourth = fixture.writer.insert(
            fixture.owner,
            track("d"),
            source("source-d", "d"),
            QueuePlacement.LAST,
        ).item

        assertTrue(fixture.writer.moveTo(fixture.owner, fourth.occurrenceId, 1))
        assertEquals(
            listOf(first.occurrenceId, fourth.occurrenceId, second.occurrenceId, third.occurrenceId),
            fixture.writer.snapshot().entries.map { it.occurrenceId },
        )
        // Clamps above current row back to first upcoming position (never replaces current).
        assertTrue(fixture.writer.moveTo(fixture.owner, third.occurrenceId, 0))
        assertEquals(
            listOf(first.occurrenceId, third.occurrenceId, fourth.occurrenceId, second.occurrenceId),
            fixture.writer.snapshot().entries.map { it.occurrenceId },
        )
        assertFalse(fixture.writer.moveTo(fixture.owner, first.occurrenceId, 2))
    }

    @Test
    fun `clear removes upcoming tracks in a single range call`() {
        val fixture = fixture()
        fixture.writer.replace(fixture.owner, track("a"), source("source-a", "a"))
        fixture.writer.insert(fixture.owner, track("b"), source("source-b", "b"), QueuePlacement.LAST)
        fixture.writer.insert(fixture.owner, track("c"), source("source-c", "c"), QueuePlacement.LAST)
        fixture.writer.insert(fixture.owner, track("d"), source("source-d", "d"), QueuePlacement.LAST)

        fixture.writer.clear(fixture.owner)

        assertEquals(listOf(1 to 4), fixture.timeline.removeRangeCalls)
        assertEquals(listOf("a"), fixture.writer.snapshot().entries.map { it.track.id })
    }

    @Test
    fun `replaceAll starts at requested index and keeps context label`() {
        val fixture = fixture()
        fixture.writer.replaceAll(
            expectedOwner = fixture.owner,
            entries = listOf(
                track("a") to LazyStreamSource.placeholder(fixture.owner, "a"),
                track("b") to LazyStreamSource.placeholder(fixture.owner, "b"),
                track("c") to LazyStreamSource.placeholder(fixture.owner, "c"),
            ),
            startIndex = 1,
            contextLabel = "My Playlist",
        )

        val snapshot = fixture.writer.snapshot()
        assertEquals("My Playlist", snapshot.contextLabel)
        assertEquals("b", snapshot.entries.firstOrNull { it.isCurrent }?.track?.id)
        assertEquals(listOf("a", "b", "c"), snapshot.entries.map { it.track.id })
    }

    @Test
    fun `insertAt restores a removed track at its original index`() {
        val fixture = fixture()
        fixture.writer.replace(fixture.owner, track("a"), source("source-a", "a"))
        val removed = fixture.writer.insert(fixture.owner, track("b"), source("source-b", "b"), QueuePlacement.LAST).item
        fixture.writer.insert(fixture.owner, track("c"), source("source-c", "c"), QueuePlacement.LAST)

        assertTrue(fixture.writer.remove(fixture.owner, removed.occurrenceId))
        assertEquals(listOf("a", "c"), fixture.writer.snapshot().entries.map { it.track.id })

        fixture.writer.insertAt(
            expectedOwner = fixture.owner,
            index = 1,
            occurrenceId = removed.occurrenceId,
            track = removed.track,
            source = LazyStreamSource.placeholder(fixture.owner, "b"),
            suggested = false,
        )
        assertEquals(listOf("a", "b", "c"), fixture.writer.snapshot().entries.map { it.track.id })
        assertEquals(removed.occurrenceId, fixture.writer.snapshot().entries[1].occurrenceId)
    }

    private fun track(id: String): Track = Track(id = id, name = "Track $id")

    private fun source(
        id: String,
        trackId: String = "track-${id.removePrefix("source-")}",
    ): StreamSource = StreamSource(
        scope = ProviderScope(
            provider = "youtube",
            account = "youtube-guest",
            profile = "guest",
        ),
        sessionEpoch = 1L,
        sourceId = id,
        trackId = trackId,
        kind = StreamSourceKind.HTTP,
        url = "https://example.test/$id",
    )

    private data class Fixture(
        val writer: PlaybackQueueWriter,
        val registry: FakeSourceRegistry,
        val timeline: FakeTimeline,
        val store: PlaybackQueueStore,
        val owner: PlaybackQueueOwner,
    )
}

private class FakeSourceRegistry : PlaybackSourceRegistry {
    private val sources = linkedMapOf<String, StreamSource>()

    val sourceIds: Set<String>
        get() = sources.keys

    override fun register(source: StreamSource) {
        sources[source.sourceId] = source
    }

    override fun forget(sourceId: String) {
        sources.remove(sourceId)
    }

    override fun clear() {
        sources.clear()
    }
}

private class FakeTimeline : PlaybackTimeline {
    private val items = mutableListOf<PlaybackQueueItem>()
    private var selectedIndex = -1
    var beforeMutation: (() -> Unit)? = null
    var failAfterNextMutation = false
    val removeRangeCalls = mutableListOf<Pair<Int, Int>>()
    var failClearCount = 0
    var rebuildCount = 0
    var positionMillis = 0L
    var playWhenReady = false

    override val itemCount: Int
        get() = items.size

    override val currentIndex: Int
        get() = selectedIndex

    override fun itemId(index: Int): String? = items.getOrNull(index)?.occurrenceId

    override fun currentItemId(): String? = items.getOrNull(selectedIndex)?.occurrenceId

    val occurrenceIds: List<String>
        get() = items.map { item -> item.occurrenceId }

    fun select(index: Int) {
        selectedIndex = index
    }

    override fun replace(item: PlaybackQueueItem, positionMillis: Long) {
        beforeMutation?.invoke()
        items.clear()
        items += item
        selectedIndex = 0
        this.positionMillis = positionMillis
        failAfterMutation()
    }

    override fun insert(index: Int, item: PlaybackQueueItem) {
        beforeMutation?.invoke()
        items.add(index, item)
        failAfterMutation()
    }

    override fun remove(index: Int) {
        beforeMutation?.invoke()
        val currentId = currentItemId()
        items.removeAt(index)
        selectedIndex = currentId?.let { id -> items.indexOfFirst { item -> item.occurrenceId == id } }
            ?: -1
        failAfterMutation()
    }

    override fun removeRange(fromIndex: Int, toIndexExclusive: Int) {
        beforeMutation?.invoke()
        removeRangeCalls.add(fromIndex to toIndexExclusive)
        val currentId = currentItemId()
        items.subList(fromIndex, toIndexExclusive).clear()
        selectedIndex = currentId?.let { id -> items.indexOfFirst { item -> item.occurrenceId == id } }
            ?: -1
        failAfterMutation()
    }

    override fun move(fromIndex: Int, toIndex: Int) {
        beforeMutation?.invoke()
        val currentId = currentItemId()
        val item = items.removeAt(fromIndex)
        items.add(toIndex, item)
        selectedIndex = currentId?.let { id -> items.indexOfFirst { item -> item.occurrenceId == id } }
            ?: -1
        failAfterMutation()
    }

    override fun seekTo(index: Int, positionMillis: Long) {
        beforeMutation?.invoke()
        selectedIndex = index
        this.positionMillis = positionMillis
        failAfterMutation()
    }

    override fun captureState(): PlaybackTimelineState = PlaybackTimelineState(
        currentOccurrenceId = currentItemId(),
        positionMillis = positionMillis,
        playWhenReady = playWhenReady,
    )

    override fun replaceAll(
        items: List<PlaybackQueueItem>,
        currentOccurrenceId: String?,
        positionMillis: Long,
        playWhenReady: Boolean,
    ) {
        rebuildCount += 1
        beforeMutation?.invoke()
        this.items.clear()
        this.items += items
        selectedIndex = currentOccurrenceId?.let { id ->
            items.indexOfFirst { item -> item.occurrenceId == id }
        } ?: -1
        this.positionMillis = positionMillis
        this.playWhenReady = playWhenReady
        failAfterMutation()
    }

    override fun clear() {
        beforeMutation?.invoke()
        items.clear()
        selectedIndex = -1
        positionMillis = 0L
        playWhenReady = false
        if (failClearCount > 0) {
            failClearCount -= 1
            throw IllegalStateException("clear failed")
        }
    }

    private fun failAfterMutation() {
        if (!failAfterNextMutation) return
        failAfterNextMutation = false
        throw IllegalStateException("projection failed")
    }
}
