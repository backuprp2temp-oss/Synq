package org.sonora.app.ui.pins

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.sonora.app.R
import org.sonora.app.core.model.Pin
import org.sonora.app.ui.components.CatalogRow
import org.sonora.app.ui.components.EmptyState
import org.sonora.app.ui.components.RowPosition
import org.sonora.app.ui.components.sonoraHeading

/** The rows the listener pinned, whichever provider each one came from. */
@Composable
fun PinsScreen(
    pins: List<Pin>,
    onBack: () -> Unit,
    onOpenPin: (Pin) -> Unit,
    onUnpin: (Pin) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.common_back),
                )
            }
            Text(
                text = stringResource(R.string.pins_title),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier
                    .weight(1f)
                    .sonoraHeading(),
            )
        }
        if (pins.isEmpty()) {
            EmptyState(message = stringResource(R.string.pins_empty))
            return
        }
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            itemsIndexed(
                items = pins,
                key = { _, pin -> "${pin.kind}:${pin.id}" },
            ) { index, pin ->
                CatalogRow(
                    name = pin.name,
                    detail = pin.subtitle,
                    cover = pin.cover,
                    tag = "pin:${pin.kind}:${pin.id}",
                    position = RowPosition(index, pins.size),
                    onClick = { onOpenPin(pin) },
                    actions = { dismiss ->
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.common_unpin)) },
                            onClick = {
                                dismiss()
                                onUnpin(pin)
                            },
                        )
                    },
                )
            }
        }
    }
}
