package org.sonora.app.ui.detail

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.sonora.app.R
import org.sonora.app.core.model.Track
import org.sonora.app.ui.components.Artwork
import org.sonora.app.ui.components.sonoraSheetContainerColor
import org.sonora.app.ui.components.sonoraSheetScrimColor

/** The largest picture the app reads, the same limit the desktop's own covers have. */
private const val MAX_PICTURE_BYTES = 40L * 1024 * 1024

/**
 * What the app knows about the public cover of a song, from what the core answered.
 *
 * A catalogue that has no cover for the song says so, rather than failing, since a miss is
 * not a failure.
 */
internal fun coverFound(url: String?): CoverState =
    if (url.isNullOrBlank()) CoverState.NotFound else CoverState.Found(url, temporary = false)

/**
 * Whether a public cover may be kept as the cover of the song.
 *
 * An uploaded cover lives at the cover server for a few hours only, so it is not kept: an
 * address that dies is worse than none.
 */
internal fun mayKeep(cover: CoverState): Boolean = cover is CoverState.Found && !cover.temporary

/** What the app knows about the public cover of a song. */
sealed interface CoverState {
    /** Nothing has been looked for or uploaded yet. */
    data object Idle : CoverState

    /** A lookup or an upload is under way. */
    data object Busy : CoverState

    /** No public catalogue has a cover for the song. */
    data object NotFound : CoverState

    /** The lookup or the upload did not go through. */
    data class Failed(val upload: Boolean) : CoverState

    /**
     * The cover was found or uploaded, and the address it is kept at.
     *
     * An uploaded cover lives at the cover server for a few hours only, so it is marked as
     * one that dies and is not kept as the cover of the song.
     */
    data class Found(val url: String, val temporary: Boolean) : CoverState
}

/**
 * The sheet that gives a song a public cover.
 *
 * A cover is found by name in the public catalogues, or uploaded from a picture on the
 * device. Both answer with an address anyone can fetch, which is what the app shows for the
 * song from then on and what the listener can hand to someone else.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongCoverSheet(
    track: Track,
    cover: CoverState,
    onLookUp: () -> Unit,
    onUpload: (String?) -> Unit,
    onUse: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        val uri = uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val path = withContext(Dispatchers.IO) { copyPickedPicture(context, uri) }
            onUpload(path)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = sonoraSheetContainerColor(),
        scrimColor = sonoraSheetScrimColor(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.cover_public),
                style = MaterialTheme.typography.titleLarge,
            )
            Artwork(
                url = (cover as? CoverState.Found)?.url ?: track.cover,
                contentDescription = stringResource(R.string.common_artwork, track.name),
                modifier = Modifier.size(120.dp),
                shape = RoundedCornerShape(12.dp),
            )
            // What the lookup or the upload answered comes before the buttons, so the
            // outcome is in sight without scrolling the sheet.
            when (cover) {
                CoverState.Idle -> Unit
                CoverState.Busy -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    Text(
                        text = stringResource(R.string.cover_looking),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                CoverState.NotFound -> Text(
                    text = stringResource(R.string.cover_not_found),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                is CoverState.Failed -> Text(
                    text = stringResource(
                        if (cover.upload) {
                            R.string.cover_upload_failed
                        } else {
                            R.string.cover_lookup_failed
                        },
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                is CoverState.Found -> {
                    Text(
                        text = cover.url,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (cover.temporary) {
                        Text(
                            text = stringResource(R.string.cover_upload_expiry),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { clipboard.setText(AnnotatedString(cover.url)) }) {
                            Text(stringResource(R.string.cover_copy_address))
                        }
                        TextButton(onClick = { shareCover(context, cover.url) }) {
                            Text(stringResource(R.string.cover_share))
                        }
                        if (!cover.temporary) {
                            Button(onClick = onUse) {
                                Text(stringResource(R.string.cover_use))
                            }
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onLookUp,
                    enabled = cover !is CoverState.Busy,
                ) {
                    Text(stringResource(R.string.cover_look_up))
                }
                OutlinedButton(
                    onClick = { picker.launch(PickVisualMediaRequest()) },
                    enabled = cover !is CoverState.Busy,
                ) {
                    Text(stringResource(R.string.cover_choose_picture))
                }
            }
        }
    }
}

/**
 * Reads a picked picture into the app's own directory, so the core can upload it.
 *
 * A picture the listener picks lives in the gallery, where the app may not read it again
 * later, so it is copied below the app's own cache first. A picture larger than the app
 * reads is refused rather than copied.
 */
internal fun copyPickedPicture(context: Context, uri: Uri): String? {
    val folder = File(context.cacheDir, "covers")
    if (!folder.isDirectory && !folder.mkdirs()) return null
    val picture = File(folder, "picked-${System.currentTimeMillis()}")
    val copied = try {
        val input = context.contentResolver.openInputStream(uri) ?: return null
        input.use { source ->
            picture.outputStream().use { target ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                var total = 0L
                var tooLarge = false
                while (true) {
                    val read = source.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_PICTURE_BYTES) {
                        tooLarge = true
                        break
                    }
                    target.write(buffer, 0, read)
                }
                total to tooLarge
            }
        }
    } catch (error: Exception) {
        picture.delete()
        return null
    }
    val (total, tooLarge) = copied
    if (tooLarge || total <= 0L) {
        picture.delete()
        return null
    }
    return picture.absolutePath
}

/** Hands the address of a cover to another app. */
private fun shareCover(context: Context, url: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, url)
    }
    runCatching {
        context.startActivity(
            Intent.createChooser(intent, context.getString(R.string.cover_share)),
        )
    }
}
