package org.sonora.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/** Canonical Obsidian card shape (`16.dp` radius) matching `android/DESIGN.md`. */
val SonoraCardShape: Shape = RoundedCornerShape(16.dp)

/** Canonical hairline border used on elevated Obsidian containers. */
@Composable
fun sonoraCardBorder(): BorderStroke = BorderStroke(
    width = 0.5.dp,
    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f),
)

/** Canonical Obsidian card colors (`surfaceContainer` instead of M3's louder highest tier). */
@Composable
fun sonoraCardColors(): CardColors = CardDefaults.cardColors(
    containerColor = MaterialTheme.colorScheme.surfaceContainer,
    contentColor = MaterialTheme.colorScheme.onSurface,
)

/** Canonical translucent Obsidian surface color for modal bottom sheets. */
@Composable
fun sonoraSheetContainerColor(): Color = MaterialTheme.colorScheme.surfaceContainer

/** Subtle dark scrim behind modal bottom sheets. */
fun sonoraSheetScrimColor(): Color = Color.Black.copy(alpha = 0.65f)

/** Canonical hairline divider matching the Obsidian Listening Room system. */
@Composable
fun SonoraDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier,
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
    )
}

/** Shared Obsidian container card with subtle hairline border and zero heavy shadow. */
@Composable
fun ObsidianCard(
    modifier: Modifier = Modifier,
    shape: Shape = SonoraCardShape,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier,
        shape = shape,
        colors = sonoraCardColors(),
        border = sonoraCardBorder(),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        content = content,
    )
}

/** Shared dark text-field colors matching the Obsidian search bars and sheets. */
@Composable
fun sonoraInputColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
    focusedBorderColor = MaterialTheme.colorScheme.outline,
    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
    focusedTextColor = MaterialTheme.colorScheme.onSurface,
    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
    focusedLeadingIconColor = MaterialTheme.colorScheme.onSurface,
    unfocusedLeadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
    focusedTrailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
    unfocusedTrailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
    focusedLabelColor = MaterialTheme.colorScheme.onSurface,
    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
)
