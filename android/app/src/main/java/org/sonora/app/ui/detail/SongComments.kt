package org.sonora.app.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.sonora.app.R
import org.sonora.app.core.model.Comment
import org.sonora.app.core.model.SongComments
import org.sonora.app.core.model.Track

/** How long ago a comment was written, in the words the desktop app uses. */
sealed interface CommentAge {
    /** The comment was written less than a minute ago. */
    data object JustNow : CommentAge

    /** The comment was written within the hour, [count] minutes ago. */
    data class Minutes(val count: Long) : CommentAge

    /** The comment was written earlier, on [date] at [time]. */
    data class Earlier(val date: LocalDate, val time: LocalTime) : CommentAge
}

/**
 * How long ago a comment was written.
 *
 * The buckets are the desktop app's own: a comment written just now, one written
 * within the hour, and one written earlier, which is shown with the day and the
 * time it was written. A comment the provider did not date shows no age at all.
 */
internal fun commentAge(
    posted: Long?,
    now: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): CommentAge? {
    if (posted == null) return null
    val minutes = (now - posted).coerceAtLeast(0L) / 60L
    if (minutes == 0L) return CommentAge.JustNow
    if (minutes < 60L) return CommentAge.Minutes(minutes)
    val written = Instant.ofEpochSecond(posted).atZone(zone)
    return CommentAge.Earlier(written.toLocalDate(), written.toLocalTime())
}

/** The moment of a song a comment was left at, as the listener reads it. */
internal fun commentMomentLabel(momentMillis: Long): String {
    val totalSeconds = momentMillis.coerceAtLeast(0L) / 1_000L
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.getDefault(), "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.getDefault(), "%d:%02d", minutes, seconds)
    }
}

/**
 * The comments listeners left on the song.
 *
 * The list is the provider's own, so a provider that keeps no comments says so instead of
 * showing an empty list, and a comment left at a moment of the song can be played from there.
 * A provider that lets the listener take part in the comments offers the likes, the field
 * and the replies, and a provider that does not keeps them away.
 *
 * The words the listener writes and the comment they answer live outside this section, so
 * they survive the list of the page scrolling out of view.
 */
@Composable
fun SongCommentsSection(
    track: Track,
    comments: SongComments?,
    failed: Boolean,
    onPlayFrom: ((Track, Long) -> Unit)?,
    draft: String = "",
    onDraftChange: (String) -> Unit = {},
    replyToId: String? = null,
    onReplyTo: (String?) -> Unit = {},
    onLikeComment: ((Comment, Boolean) -> Unit)? = null,
    onPostComment: ((String, Comment?) -> Unit)? = null,
    onDeleteComment: ((Comment) -> Unit)? = null,
    listenerId: String? = null,
    posting: Boolean = false,
    refused: Boolean = false,
    modifier: Modifier = Modifier,
) {
    // The comment the listener is answering, by its id, so the answer survives the list being
    // read again.
    val replying = comments?.comments?.firstOrNull { comment -> comment.id == replyToId }
    Column(modifier = modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.comments_title),
                style = MaterialTheme.typography.titleLarge,
            )
            comments?.total?.let { total ->
                Text(
                    text = " · " + pluralStringResource(
                        R.plurals.comments_count,
                        total.toInt(),
                        total.toInt(),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        when {
            failed -> CommentNote(stringResource(R.string.comments_failed))
            comments == null -> CircularProgressIndicator(
                modifier = Modifier
                    .padding(top = 12.dp)
                    .size(24.dp),
                strokeWidth = 2.dp,
            )
            !comments.supported -> CommentNote(stringResource(R.string.comments_unsupported))
            comments.comments.isEmpty() -> CommentNote(stringResource(R.string.comments_empty))
            else -> comments.comments.forEach { comment ->
                CommentRow(
                    comment = comment,
                    onPlayFrom = onPlayFrom,
                    track = track,
                    onLike = onLikeComment,
                    onReply = if (onPostComment == null) {
                        null
                    } else {
                        { onReplyTo(comment.id) }
                    },
                    onDelete = if (onDeleteComment == null || !comment.isMine(listenerId)) {
                        null
                    } else {
                        { onDeleteComment(comment) }
                    },
                )
            }
        }
        if (onPostComment != null) {
            CommentField(
                replying = replying,
                draft = draft,
                posting = posting,
                refused = refused,
                onDraftChange = onDraftChange,
                onCancelReply = { onReplyTo(null) },
                onSend = {
                    onPostComment(draft, replying)
                    onDraftChange("")
                    onReplyTo(null)
                },
            )
        }
    }
}

/** One comment, with the moment it was left at and the likes beside it. */
@Composable
private fun CommentRow(
    comment: Comment,
    track: Track,
    onPlayFrom: ((Track, Long) -> Unit)?,
    onLike: ((Comment, Boolean) -> Unit)?,
    onReply: (() -> Unit)?,
    onDelete: (() -> Unit)?,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = comment.authorName,
                style = MaterialTheme.typography.titleSmall,
            )
            commentAge(comment.posted, System.currentTimeMillis() / 1_000L)?.let { age ->
                Text(
                    text = commentAgeLabel(age),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (comment.byArtist) {
                Text(
                    text = stringResource(R.string.comments_artist),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (comment.body.isNotBlank()) {
            Text(
                text = comment.body,
                modifier = Modifier.padding(top = 2.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            comment.atMs?.let { moment ->
                if (onPlayFrom != null) {
                    TextButton(onClick = { onPlayFrom(track, moment) }) {
                        Text(
                            text = stringResource(R.string.comments_play_from, commentMomentLabel(moment)),
                        )
                    }
                }
            }
            if (onLike != null) {
                IconButton(onClick = { onLike(comment, !comment.liked) }) {
                    Icon(
                        imageVector = Icons.Rounded.Favorite,
                        contentDescription = stringResource(
                            if (comment.liked) R.string.comments_unlike else R.string.comments_like,
                        ),
                        tint = if (comment.liked) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
            if (onReply != null) {
                TextButton(onClick = onReply) {
                    Text(text = stringResource(R.string.comments_reply))
                }
            }
            if (onDelete != null) {
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = stringResource(R.string.comments_delete),
                    )
                }
            }
            comment.likes?.let { likes ->
                Text(
                    text = pluralStringResource(R.plurals.comments_likes, likes.toInt(), likes.toInt()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            comment.artistLikedName?.let { artist ->
                Text(
                    text = stringResource(R.string.comments_liked_by, artist),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * The field a comment is written in.
 *
 * The field writes a comment on the song, or answers the comment the listener picked, and
 * says whose comment it answers while it does.
 */
@Composable
private fun CommentField(
    replying: Comment?,
    draft: String,
    posting: Boolean,
    refused: Boolean,
    onDraftChange: (String) -> Unit,
    onCancelReply: () -> Unit,
    onSend: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (replying != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.comments_replying, replying.authorName),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = onCancelReply) {
                    Text(text = stringResource(R.string.comments_reply_cancel))
                }
            }
        }
        OutlinedTextField(
            value = draft,
            onValueChange = onDraftChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = {
                Text(
                    text = stringResource(
                        if (replying != null) {
                            R.string.comments_reply_hint
                        } else {
                            R.string.comments_write_hint
                        },
                    ),
                )
            },
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (posting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                )
            } else {
                TextButton(
                    onClick = onSend,
                    enabled = draft.isNotBlank(),
                ) {
                    Text(text = stringResource(R.string.comments_send))
                }
            }
        }
        if (refused) {
            Text(
                text = stringResource(R.string.comments_post_failed),
                modifier = Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

/** Whether the listener wrote this comment, which is the one they may delete. */
internal fun Comment.isMine(listenerId: String?): Boolean =
    listenerId != null && listenerId.isNotBlank() && authorId == listenerId

/** The age of a comment, in the words the desktop app uses. */
@Composable
private fun commentAgeLabel(age: CommentAge): String = when (age) {
    CommentAge.JustNow -> stringResource(R.string.comments_just_now)
    is CommentAge.Minutes -> if (age.count == 1L) {
        stringResource(R.string.comments_minute_ago)
    } else {
        pluralStringResource(R.plurals.comments_minutes_ago, age.count.toInt(), age.count.toInt())
    }
    is CommentAge.Earlier -> {
        val time = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault()).format(age.time)
        val today = LocalDate.now()
        when {
            age.date == today -> stringResource(R.string.comments_today_at, time)
            age.date == today.minusDays(1) -> stringResource(R.string.comments_yesterday_at, time)
            else -> {
                val date = DateTimeFormatter
                    .ofPattern("d MMM yyyy", Locale.getDefault())
                    .format(age.date)
                stringResource(R.string.comments_date_at, date, time)
            }
        }
    }
}

/** A line the comments section says instead of a list. */
@Composable
private fun CommentNote(message: String) {
    Text(
        text = message,
        modifier = Modifier.padding(top = 8.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
