package org.sonora.app.ui

import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.SemanticsConfiguration
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.sonora.app.core.model.Comment
import org.sonora.app.core.model.SongComments
import org.sonora.app.core.model.Track
import org.sonora.app.playback.PlaybackRepeatMode
import org.sonora.app.playback.PlaybackUiState
import org.sonora.app.ui.components.CatalogRow
import org.sonora.app.ui.components.NowPlayingBar
import org.sonora.app.ui.components.RowPosition
import org.sonora.app.ui.components.TrackRow
import org.sonora.app.ui.detail.CoverState
import org.sonora.app.ui.detail.SongCommentsSection
import org.sonora.app.ui.detail.SongCoverSheet
import org.sonora.app.ui.nowplaying.NowPlayingScreen

/**
 * Pins the screen-reader semantics of the surfaces a listener touches.
 *
 * The desktop app keeps a headless tree test for its own primitives. This is the Android
 * counterpart: it renders a surface, walks the tree Android hands to a screen reader, and
 * checks that every control is named, says where it sits, and says what state it is in.
 *
 * Android can carry a state description of its own from API 30. On the older versions the
 * app supports, the words that say what state a control is in go into the words the
 * control speaks, so the expectations follow the running Android.
 */
@RunWith(AndroidJUnit4::class)
class AccessibilityTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun a_song_row_says_where_it_sits_in_its_list() {
        compose.setContent {
            MaterialTheme {
                Column {
                    TrackRow(
                        track = track("one", "Abbey Road", "The Beatles"),
                        onPlay = {},
                        onQueue = {},
                        onPlayNext = {},
                        onPlayLast = {},
                        position = RowPosition(2, 5),
                    )
                }
            }
        }

        val row = compose.onNodeWithTag("song:one").fetchSemanticsNode()
        if (carriesStateDescription) {
            assertEquals(
                "a song row does not say where it sits in its list: " + describe(row),
                "3 of 5",
                row.config.value(SemanticsProperties.StateDescription),
            )
            assertEquals(
                "a song row says more than the name of the song: " + describe(row),
                listOf("Abbey Road", "The Beatles"),
                row.texts(),
            )
        } else {
            assertEquals(
                "a song row does not say where it sits in its list: " + describe(row),
                listOf("3 of 5", "Abbey Road", "The Beatles"),
                row.texts(),
            )
        }
    }

    @Test
    fun a_song_row_names_its_options_and_says_whether_the_menu_is_open() {
        compose.setContent {
            MaterialTheme {
                Column {
                    TrackRow(
                        track = track("one", "Abbey Road", "The Beatles"),
                        onPlay = {},
                        onQueue = {},
                        onPlayNext = {},
                        onPlayLast = {},
                    )
                }
            }
        }

        val closed = if (carriesStateDescription) {
            "More options for Abbey Road"
        } else {
            "More options for Abbey Road, collapsed"
        }
        val options = compose.onNodeWithContentDescription(closed)
        options.assertContentDescriptionEquals(closed)
        if (carriesStateDescription) {
            assertEquals(
                "a menu button does not say that its menu is closed",
                "collapsed",
                options.fetchSemanticsNode().config.value(SemanticsProperties.StateDescription),
            )
        }

        options.performClick()
        compose.waitForIdle()
        val open = if (carriesStateDescription) {
            "More options for Abbey Road"
        } else {
            "More options for Abbey Road, expanded"
        }
        val opened = compose.onNodeWithContentDescription(open)
        opened.assertContentDescriptionEquals(open)
        if (carriesStateDescription) {
            assertEquals(
                "a menu button does not say that its menu is open",
                "expanded",
                opened.fetchSemanticsNode().config.value(SemanticsProperties.StateDescription),
            )
        }
    }

    @Test
    fun the_player_bar_names_its_play_button_after_what_it_does() {
        compose.setContent {
            MaterialTheme {
                Column {
                    NowPlayingBar(
                        track = track("one", "Abbey Road", "The Beatles"),
                        playing = false,
                        onPlayPause = {},
                        onOpenQueue = {},
                        onOpenNowPlaying = {},
                    )
                    NowPlayingBar(
                        track = track("one", "Abbey Road", "The Beatles"),
                        playing = true,
                        onPlayPause = {},
                        onOpenQueue = {},
                        onOpenNowPlaying = {},
                    )
                }
            }
        }

        compose.onNodeWithContentDescription("Play").assertExists()
        compose.onNodeWithContentDescription("Pause").assertExists()
    }

    @Test
    fun the_now_playing_screen_says_whether_shuffle_is_on() {
        compose.setContent {
            MaterialTheme {
                NowPlayingScreen(
                    state = PlaybackUiState(
                        connected = true,
                        playing = true,
                        currentTrack = track("one", "Abbey Road", "The Beatles"),
                        durationMillis = 180_000L,
                        shuffleEnabled = true,
                        repeatMode = PlaybackRepeatMode.ALL,
                    ),
                    lyricsEnabled = true,
                    onBack = {},
                    onPlayPause = {},
                    onPrevious = {},
                    onNext = {},
                    onSeek = {},
                    onShuffleChange = {},
                    onCycleRepeat = {},
                    onOpenQueue = {},
                    onOpenLyrics = {},
                    onSetSleepTimer = { _, _ -> },
                )
            }
        }

        assertEquals(
            "the shuffle button does not say that shuffle is on",
            "Shuffle on",
            compose.onNodeWithContentDescription("Disable shuffle")
                .fetchSemanticsNode()
                .config
                .value(SemanticsProperties.StateDescription),
        )
        compose.onNodeWithContentDescription("Repeat all").assertExists()
    }

    @Test
    fun every_control_of_a_song_row_reaches_the_accessibility_tree() {
        compose.setContent {
            MaterialTheme {
                Column {
                    TrackRow(
                        track = track("one", "Abbey Road", "The Beatles"),
                        onPlay = {},
                        onQueue = {},
                        onPlayNext = {},
                        onPlayLast = {},
                        position = RowPosition(0, 1),
                    )
                }
            }
        }

        val spoken = spoken(compose.onRoot().fetchSemanticsNode())
        assertTrue(
            "the options button of a song row is not in the tree: $spoken",
            spoken.any { it.contains("More options for Abbey Road") },
        )
        assertTrue(
            "the place of a song row is not in the tree: $spoken",
            spoken.any { it.contains("1 of 1") },
        )
    }

    @Test
    fun every_control_of_the_comments_reaches_the_accessibility_tree() {
        compose.setContent {
            MaterialTheme {
                Column {
                    SongCommentsSection(
                        track = track("one", "Abbey Road", "The Beatles"),
                        comments = SongComments(
                            comments = listOf(
                                Comment(
                                    id = "comment-1",
                                    authorName = "A Listener",
                                    authorId = "listener-1",
                                    body = "A good song",
                                ),
                            ),
                            total = 1L,
                            supported = true,
                        ),
                        failed = false,
                        onPlayFrom = null,
                        onLikeComment = { _, _ -> },
                        onPostComment = { _, _ -> },
                        onDeleteComment = { _ -> },
                        listenerId = "listener-1",
                    )
                }
            }
        }

        val spoken = spoken(compose.onRoot().fetchSemanticsNode())
        assertTrue(
            "the like button of a comment is not in the tree: $spoken",
            spoken.any { it.contains("Like") },
        )
        assertTrue(
            "the reply button of a comment is not in the tree: $spoken",
            spoken.any { it.contains("Reply") },
        )
        assertTrue(
            "the delete button of a comment is not in the tree: $spoken",
            spoken.any { it.contains("Delete") },
        )
        assertTrue(
            "the send button of the comment field is not in the tree: $spoken",
            spoken.any { it.contains("Send") },
        )
        assertTrue(
            "the comment field is not in the tree: $spoken",
            spoken.any { it.contains("Write a comment") },
        )
    }

    @Test
    fun every_control_of_the_cover_sheet_reaches_the_accessibility_tree() {
        compose.setContent {
            MaterialTheme {
                SongCoverSheet(
                    track = track("one", "Abbey Road", "The Beatles"),
                    cover = CoverState.Found(
                        "https://cdn.example.com/cover.jpg",
                        temporary = false,
                    ),
                    onLookUp = {},
                    onUpload = {},
                    onUse = {},
                    onDismiss = {},
                )
            }
        }

        compose.onNodeWithText("Look up online").assertExists()
        compose.onNodeWithText("Choose picture").assertExists()
        compose.onNodeWithText("Copy image address").assertExists()
        compose.onNodeWithText("Share cover").assertExists()
        compose.onNodeWithText("Use this cover").assertExists()
    }

    @Test
    fun a_folder_row_says_where_it_sits_in_its_list() {
        compose.setContent {
            MaterialTheme {
                Column {
                    CatalogRow(
                        name = "Road Trip",
                        detail = "2 playlists",
                        cover = null,
                        tag = "folder:2",
                        position = RowPosition(1, 3),
                        onClick = {},
                    )
                }
            }
        }

        val row = compose.onNodeWithTag("folder:2").fetchSemanticsNode()
        if (carriesStateDescription) {
            assertEquals(
                "a folder row does not say where it sits in its list: " + describe(row),
                "2 of 3",
                row.config.value(SemanticsProperties.StateDescription),
            )
        } else {
            assertTrue(
                "a folder row does not say where it sits in its list: " + describe(row),
                row.texts().any { it == "2 of 3" },
            )
        }
        assertTrue(
            "a folder row does not say its name: " + describe(row),
            row.texts().any { it == "Road Trip" },
        )
    }

    /** The names and states the tree hands to a screen reader. */
    private fun spoken(node: SemanticsNode): List<String> {
        val words = mutableListOf<String>()
        node.config.value(SemanticsProperties.ContentDescription)?.let { words.addAll(it) }
        node.config.value(SemanticsProperties.StateDescription)?.let { words.add(it) }
        words.addAll(node.texts())
        node.children.forEach { words.addAll(spoken(it)) }
        return words
    }

    /** What the tree says about one node, for a failed expectation. */
    private fun describe(node: SemanticsNode): String = spoken(node).joinToString(", ")
}

/** Whether the running Android can carry a state description of its own. */
private val carriesStateDescription = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

/** The words a node speaks. */
private fun SemanticsNode.texts(): List<String> = config.value(SemanticsProperties.Text)
    ?.map { text -> text.text }
    .orEmpty()

/** A song with the name the test names it by. */
private fun track(id: String, name: String, artist: String): Track = Track(
    id = id,
    name = name,
    artists = listOf(artist),
)

/** What a node says about itself, or nothing when it says nothing. */
private fun <T> SemanticsConfiguration.value(key: SemanticsPropertyKey<T>): T? =
    if (contains(key)) get(key) else null
