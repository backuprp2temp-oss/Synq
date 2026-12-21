package org.sonora.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import org.sonora.app.ui.theme.Resonance
import org.sonora.app.ui.theme.ResonanceSizes

/**
 * A menu button that opens the actions one row offers.
 *
 * Every action receives a [dismiss] callback, so a chosen action closes the menu the way a
 * dismissed menu does.
 */
@Composable
fun MoreActionsMenu(
    contentDescription: String,
    actions: @Composable (dismiss: () -> Unit) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val colors = Resonance.colors
    Box {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.size(ResonanceSizes.touchTarget),
        ) {
            Icon(
                painter = ResonanceIcons.more,
                contentDescription = menuButtonName(contentDescription, expanded),
                tint = colors.inkMuted,
                modifier = Modifier
                    .size(ResonanceSizes.iconLg)
                    .sonoraMenuButton(expanded),
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = colors.surfaceHighest,
        ) {
            actions { expanded = false }
        }
    }
}
