package org.sonora.app.ui.components

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import org.sonora.app.R
import org.sonora.app.core.model.Track

/**
 * Whether the running Android can carry a state description of its own.
 *
 * Android gained the state description in API 30. On the older versions the app supports,
 * the words that say what state a control is in go into the words the control speaks, so a
 * listener hears them either way.
 */
private val carriesStateDescription = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

/**
 * Where a row sits in the list it belongs to.
 *
 * @param index the row's place in the list, counting from zero.
 * @param total how many rows the list holds.
 */
data class RowPosition(val index: Int, val total: Int)

/**
 * What tells one song from another in the accessibility tree.
 *
 * The name stays the same across frames, so a test can point at one song and not another.
 *
 * @param track the song the row draws.
 */
fun songTag(track: Track): String = "song:${track.id ?: "${track.name}:${track.artistNames}"}"

/**
 * The semantics of a row in a list of songs.
 *
 * The row says where it sits, so a listener who hears one row knows how many rows came
 * before it and how many are left. The tag names the song itself, so a test can point at
 * one row and not another.
 *
 * The modifier belongs after the click of the row, so the words land on the node the
 * listener presses rather than on a node of their own.
 *
 * @param position where the row sits in its list, or null when the row stands alone.
 * @param tag what tells this row from the others.
 */
@Composable
fun Modifier.sonoraRow(position: RowPosition?, tag: String): Modifier {
    val place = position?.let {
        stringResource(R.string.common_position_in_set, it.index + 1, it.total)
    }
    return semantics {
        testTag = tag
        if (place != null) {
            if (carriesStateDescription) {
                stateDescription = place
            } else {
                text = AnnotatedString(place)
            }
        }
    }
}

/**
 * The words a button says about the menu it opens.
 *
 * @param expanded whether the menu is open right now.
 */
@Composable
fun menuState(expanded: Boolean): String = stringResource(
    if (expanded) R.string.common_expanded else R.string.common_collapsed,
)

/**
 * The name of a button that opens a menu.
 *
 * The name says which song the menu belongs to. On the Android versions that cannot carry
 * a state description, the words that say whether the menu is open go into the name as
 * well, so a listener hears them either way.
 *
 * @param name what the button is called.
 * @param expanded whether the menu is open right now.
 */
@Composable
fun menuButtonName(name: String, expanded: Boolean): String {
    if (carriesStateDescription) {
        return name
    }
    return "$name, ${menuState(expanded)}"
}

/**
 * The semantics of a button that opens a menu.
 *
 * The button says whether its menu is open, so a listener knows what a press will do.
 * The modifier belongs inside the button, on the icon it draws, so the words land on the
 * node the listener presses.
 *
 * @param expanded whether the menu is open right now.
 */
@Composable
fun Modifier.sonoraMenuButton(expanded: Boolean): Modifier {
    val state = menuState(expanded)
    return semantics {
        if (carriesStateDescription) {
            stateDescription = state
        }
    }
}

/**
 * The semantics of a control that is on or off.
 *
 * The control says what state it is in, so a listener hears the state and not only the
 * action the control would take. The modifier belongs inside the control, on the icon it
 * draws, so the words land on the node the listener presses.
 *
 * @param state what the control says about itself right now.
 */
fun Modifier.sonoraState(state: String): Modifier = semantics { stateDescription = state }

/**
 * The semantics of a heading.
 *
 * A heading lets a screen reader jump from one part of a page to the next. The modifier
 * gathers the words of the heading into the same node, so the heading is read with its
 * own text and not as an empty node in front of it.
 */
fun Modifier.sonoraHeading(): Modifier = semantics(mergeDescendants = true) { heading() }
