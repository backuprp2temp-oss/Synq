package org.sonora.app.playback

import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.SessionCommand

/** Custom Media3 session commands shared by the controller and playback service. */
@OptIn(UnstableApi::class)
object PlaybackSessionCommands {
    const val ACTION_SET_SLEEP_TIMER = "org.sonora.app.playback.SET_SLEEP_TIMER"
    const val ACTION_TOGGLE_SHUFFLE = "org.sonora.app.playback.TOGGLE_SHUFFLE"
    const val ACTION_CYCLE_REPEAT = "org.sonora.app.playback.CYCLE_REPEAT"
    const val ACTION_OPEN_QUEUE = "org.sonora.app.playback.OPEN_QUEUE"
    const val ACTION_QUEUE_REPLACE = "org.sonora.app.playback.QUEUE_REPLACE"
    const val ACTION_QUEUE_REPLACE_LIST = "org.sonora.app.playback.QUEUE_REPLACE_LIST"
    const val ACTION_QUEUE_INSERT = "org.sonora.app.playback.QUEUE_INSERT"
    const val ACTION_QUEUE_REMOVE = "org.sonora.app.playback.QUEUE_REMOVE"
    const val ACTION_QUEUE_RESTORE_ITEM = "org.sonora.app.playback.QUEUE_RESTORE_ITEM"
    const val ACTION_QUEUE_MOVE = "org.sonora.app.playback.QUEUE_MOVE"
    const val ACTION_QUEUE_CLEAR = "org.sonora.app.playback.QUEUE_CLEAR"
    const val ACTION_QUEUE_SNAPSHOT = "org.sonora.app.playback.QUEUE_SNAPSHOT"
    const val ACTION_QUEUE_PLAY = "org.sonora.app.playback.QUEUE_PLAY"
    const val ACTION_QUEUE_START_STATION = "org.sonora.app.playback.QUEUE_START_STATION"
    const val ACTION_QUEUE_RESTORE = "org.sonora.app.playback.QUEUE_RESTORE"

    const val EXTRA_SLEEP_TIMER_MODE = "sleep_timer_mode"
    const val EXTRA_SLEEP_TIMER_MINUTES = "sleep_timer_minutes"
    const val EXTRA_SLEEP_TIMER_REMAINING = "sleep_timer_remaining"
    const val EXTRA_SKIP_RANGES = "skip_ranges"
    const val EXTRA_QUEUE_SNAPSHOT = "queue_snapshot"
    const val EXTRA_QUEUE_GENERATION = "queue_generation"
    const val EXTRA_QUEUE_REVISION = "queue_revision"
    const val EXTRA_QUEUE_OWNER = "queue_owner"
    const val EXTRA_QUEUE_OPERATION_ID = "queue_operation_id"
    const val EXTRA_QUEUE_TRACK = "queue_track"
    const val EXTRA_QUEUE_TRACKS = "queue_tracks"
    const val EXTRA_QUEUE_START_INDEX = "queue_start_index"
    const val EXTRA_QUEUE_CONTEXT_LABEL = "queue_context_label"
    const val EXTRA_QUEUE_INSERT_INDEX = "queue_insert_index"
    const val EXTRA_QUEUE_SUGGESTED = "queue_suggested"
    const val EXTRA_QUEUE_SOURCE = "queue_source"
    const val EXTRA_QUEUE_OCCURRENCE_ID = "queue_occurrence_id"
    const val EXTRA_QUEUE_PLACEMENT = "queue_placement"
    const val EXTRA_QUEUE_POSITION = "queue_position"
    const val EXTRA_QUEUE_DIRECTION = "queue_direction"
    const val EXTRA_QUEUE_DESTINATION = "queue_destination"
    const val EXTRA_QUEUE_STATION_ITEMS = "queue_station_items"
    const val EXTRA_QUEUE_STATION = "queue_station"
    const val EXTRA_QUEUE_RESTORED = "queue_restored"

    val SET_SLEEP_TIMER by lazy { SessionCommand(ACTION_SET_SLEEP_TIMER, Bundle.EMPTY) }
    val TOGGLE_SHUFFLE by lazy { SessionCommand(ACTION_TOGGLE_SHUFFLE, Bundle.EMPTY) }
    val CYCLE_REPEAT by lazy { SessionCommand(ACTION_CYCLE_REPEAT, Bundle.EMPTY) }
    val OPEN_QUEUE by lazy { SessionCommand(ACTION_OPEN_QUEUE, Bundle.EMPTY) }
    val QUEUE_REPLACE by lazy { SessionCommand(ACTION_QUEUE_REPLACE, Bundle.EMPTY) }
    val QUEUE_REPLACE_LIST by lazy { SessionCommand(ACTION_QUEUE_REPLACE_LIST, Bundle.EMPTY) }
    val QUEUE_INSERT by lazy { SessionCommand(ACTION_QUEUE_INSERT, Bundle.EMPTY) }
    val QUEUE_REMOVE by lazy { SessionCommand(ACTION_QUEUE_REMOVE, Bundle.EMPTY) }
    val QUEUE_RESTORE_ITEM by lazy { SessionCommand(ACTION_QUEUE_RESTORE_ITEM, Bundle.EMPTY) }
    val QUEUE_MOVE by lazy { SessionCommand(ACTION_QUEUE_MOVE, Bundle.EMPTY) }
    val QUEUE_CLEAR by lazy { SessionCommand(ACTION_QUEUE_CLEAR, Bundle.EMPTY) }
    val QUEUE_SNAPSHOT by lazy { SessionCommand(ACTION_QUEUE_SNAPSHOT, Bundle.EMPTY) }
    val QUEUE_PLAY by lazy { SessionCommand(ACTION_QUEUE_PLAY, Bundle.EMPTY) }
    val QUEUE_START_STATION by lazy { SessionCommand(ACTION_QUEUE_START_STATION, Bundle.EMPTY) }
    val QUEUE_RESTORE by lazy { SessionCommand(ACTION_QUEUE_RESTORE, Bundle.EMPTY) }

    /** Returns the custom command names every media controller may use. */
    fun publicActions(): List<String> = listOf(
        ACTION_SET_SLEEP_TIMER,
        ACTION_TOGGLE_SHUFFLE,
        ACTION_CYCLE_REPEAT,
        ACTION_OPEN_QUEUE,
    )

    /** Returns the queue command names only this app's own controller may use. */
    fun queueActions(): List<String> = listOf(
        ACTION_QUEUE_REPLACE,
        ACTION_QUEUE_REPLACE_LIST,
        ACTION_QUEUE_INSERT,
        ACTION_QUEUE_REMOVE,
        ACTION_QUEUE_RESTORE_ITEM,
        ACTION_QUEUE_MOVE,
        ACTION_QUEUE_CLEAR,
        ACTION_QUEUE_SNAPSHOT,
        ACTION_QUEUE_PLAY,
        ACTION_QUEUE_START_STATION,
        ACTION_QUEUE_RESTORE,
    )

    /** Returns the custom commands every media controller may use. */
    fun public(): List<SessionCommand> = listOf(
        SET_SLEEP_TIMER,
        TOGGLE_SHUFFLE,
        CYCLE_REPEAT,
        OPEN_QUEUE,
    )

    /** Returns the queue commands only this app's own controller may use. */
    fun queue(): List<SessionCommand> = listOf(
        QUEUE_REPLACE,
        QUEUE_REPLACE_LIST,
        QUEUE_INSERT,
        QUEUE_REMOVE,
        QUEUE_RESTORE_ITEM,
        QUEUE_MOVE,
        QUEUE_CLEAR,
        QUEUE_SNAPSHOT,
        QUEUE_PLAY,
        QUEUE_START_STATION,
        QUEUE_RESTORE,
    )

    /** Returns every custom command name exposed by the playback session. */
    fun allActions(): List<String> = publicActions() + queueActions()

    /** Returns every custom command exposed by the playback session. */
    fun all(): List<SessionCommand> = public() + queue()
}
