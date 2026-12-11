// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.chat

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.android.festivar.R
import com.android.festivar.model.chat.ChatMessage
import com.android.festivar.model.chat.MessageContent
import com.android.festivar.model.user.User
import com.android.festivar.ui.components.datetime.formatDate
import com.android.festivar.ui.components.datetime.formatTime
import com.android.festivar.ui.components.datetime.formatWeekday
import java.time.LocalDate
import java.time.ZonedDateTime

object ChatRowTestTags {
  const val NAME = "chatRowName"
  /** Exists only when there is a last message. */
  const val TIME = "chatRowTime"
  const val PREVIEW = "chatRowPreview"
}

/** The number of days before today whose last messages show their weekday instead of their date. */
private const val WEEKDAY_DAYS = 6L

/** The gap between the icon and the texts of a chat row. */
private val RowSpacing = 12.dp

/** The vertical padding of a chat row. */
private val RowVerticalPadding = 12.dp

/** The gap between the name line and the preview line. */
private val TextLinesSpacing = 2.dp

/** The gap between the chat name and the time of its last message. */
private val NameTimeSpacing = 8.dp

/** The side of the round icon at the start of a chat row. */
private val ChatIconSize = 40.dp

/** The side of the glyph inside the chat icon. */
private val ChatIconGlyphSize = 24.dp

/**
 * The time shown on the row of a chat whose last message was sent at [sentAt]: its time if it was
 * sent on [today], e.g. "14:02", its weekday if it was sent in the 6 days before, e.g. "Fri", and
 * its date otherwise, e.g. "Sat 10 Oct".
 */
internal fun lastMessageTimeLabel(sentAt: ZonedDateTime, today: LocalDate): String {
  val date = sentAt.toLocalDate()
  return when {
    date == today -> formatTime(sentAt.toLocalTime())
    date < today && date >= today.minusDays(WEEKDAY_DAYS) -> formatWeekday(date)
    else -> formatDate(date)
  }
}

/**
 * The sender named before a last message: [ownLabel] ("You") if the signed-in user sent it
 * ([isOwn]), the first name of its stored [author] otherwise, or `null` if the author no longer
 * exists or has no name, so that the row shows only the content.
 */
internal fun lastMessageSender(author: User?, isOwn: Boolean, ownLabel: String): String? =
    if (isOwn) ownLabel else author?.name?.takeIf { it.isNotBlank() }

/**
 * Row showing a chat: a round icon, then its [name] and the time of its [lastMessage] above a
 * preview of that message.
 *
 * @param name The name of the chat.
 * @param lastMessage The last message of the chat, or `null` if it has none.
 * @param lastMessageAuthor The stored author of [lastMessage], or `null` if they no longer exist.
 * @param isLastMessageOwn Whether the signed-in user sent [lastMessage].
 * @param today The day the time of [lastMessage] is relative to.
 * @param onClick Called when the user clicks on the row.
 * @param modifier The modifier of the row, where the caller puts its own test tag.
 * @param icon The icon of the round icon.
 * @param highlighted Whether the round icon uses the primary container colours.
 */
@Composable
fun ChatRow(
    name: String,
    lastMessage: ChatMessage?,
    lastMessageAuthor: User?,
    isLastMessageOwn: Boolean,
    today: LocalDate,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int = R.drawable.ic_forum,
    highlighted: Boolean = false,
) {
  Row(
      horizontalArrangement = Arrangement.spacedBy(RowSpacing),
      verticalAlignment = Alignment.CenterVertically,
      modifier =
          modifier
              .fillMaxWidth()
              .clickable(onClick = onClick)
              .padding(vertical = RowVerticalPadding),
  ) {
    if (highlighted) {
      ChatIcon(
          icon = icon,
          containerColor = MaterialTheme.colorScheme.primaryContainer,
          contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
      )
    } else {
      ChatIcon(
          icon = icon,
          containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
          contentColor = MaterialTheme.colorScheme.onSurface,
      )
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(TextLinesSpacing),
        modifier = Modifier.weight(1f),
    ) {
      Row(
          horizontalArrangement = Arrangement.spacedBy(NameTimeSpacing),
          verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
            text = name,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).testTag(ChatRowTestTags.NAME),
        )
        lastMessage?.let { message ->
          Text(
              text = lastMessageTimeLabel(message.sentAt, today),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.testTag(ChatRowTestTags.TIME),
          )
        }
      }
      Text(
          text = lastMessagePreview(lastMessage, lastMessageAuthor, isLastMessageOwn),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.testTag(ChatRowTestTags.PREVIEW),
      )
    }
  }
}

/** The 40dp round icon at the start of a chat row. */
@Composable
private fun ChatIcon(@DrawableRes icon: Int, containerColor: Color, contentColor: Color) {
  Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier.size(ChatIconSize).background(containerColor, CircleShape),
  ) {
    Icon(
        painter = painterResource(icon),
        contentDescription = null,
        tint = contentColor,
        modifier = Modifier.size(ChatIconGlyphSize),
    )
  }
}

/**
 * The preview of [lastMessage], e.g. "You: On my way", "Léa: Doors open at 18:00" or "Voice
 * message" from a user who no longer exists, or "No messages yet" without message.
 */
@Composable
private fun lastMessagePreview(
    lastMessage: ChatMessage?,
    author: User?,
    isOwn: Boolean,
): String {
  val message = lastMessage ?: return stringResource(R.string.chat_row_no_messages)
  val content =
      when (val value = message.content) {
        is MessageContent.Text -> value.text
        // Voice is the only other kind of content today: a new kind of MessageContent must get its
        // own branch here
        else -> stringResource(R.string.chat_row_voice_message)
      }
  val sender =
      lastMessageSender(author, isOwn, stringResource(R.string.chat_row_sender_you))
          ?: return content
  return stringResource(R.string.chat_row_last_message, sender, content)
}
