// Co-authored-by: Gemini
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.android.festivar.R
import com.android.festivar.model.chat.ChatMessage
import com.android.festivar.model.chat.MessageContent
import com.android.festivar.model.user.User
import com.android.festivar.ui.components.people.Avatar
import com.android.festivar.ui.theme.AppTheme
import com.android.festivar.ui.theme.thinBorderWidth
import com.android.festivar.ui.voicenote.VoiceNotePlayer
import com.bumptech.glide.integration.compose.ExperimentalGlideComposeApi
import com.bumptech.glide.integration.compose.GlideImage
import com.bumptech.glide.integration.compose.placeholder
import java.time.Duration
import java.time.ZoneOffset
import java.time.ZonedDateTime

/** The width of a voice message and of an image message. */
private val ATTACHMENT_WIDTH = 220.dp
private val IMAGE_HEIGHT = 160.dp
private val IMAGE_CORNER = 12.dp

/** The bubble is rounded, with a smaller corner on the side of its author. */
private val BUBBLE_CORNER = 16.dp
private val BUBBLE_TAIL_CORNER = 4.dp

private val ROW_PADDING = 4.dp
private val AVATAR_GAP = 8.dp
private val AUTHOR_GAP = 2.dp
private val TEXT_PADDING = 12.dp
private val IMAGE_PADDING = 8.dp
private val CAPTION_GAP = 8.dp
private val CloseButtonPadding = 8.dp

object ChatMessageTestTags {
  const val MESSAGE_ROW = "chatMessageRow"
  const val MESSAGE_TEXT = "chatMessageText"
  const val MESSAGE_IMAGE = "chatMessageImage"
  const val MESSAGE_IMAGE_FAILURE = "chatMessageImageFailure"
  const val AUTHOR_TIME = "chatMessageAuthorTime"
  const val AVATAR = "chatMessageAvatar"
  const val FULL_SCREEN_IMAGE = "chatFullScreenImage"
  const val CLOSE_IMAGE_BUTTON = "chatCloseImageButton"
}

/**
 * A UI component representing a chat message (text or image) in a conversation.
 *
 * @param message The [ChatMessage] to display.
 * @param authorName The name of the message author (e.g., "Kim" or "Marc").
 * @param authorUser The [User] object of the author (used for avatar rendering).
 * @param isCurrentUser Whether the message was sent by the current user.
 * @param formattedTime The formatted timestamp string (e.g., "13:58").
 * @param onHold Invoked when the user holds the message, or asks to delete it with a screen reader.
 *   `null` for a message the user may not delete.
 * @param modifier The [Modifier] applied to this component.
 * @param isPlaying Whether the voice message plays now.
 * @param onTogglePlay Plays the voice message, or pauses/resumes it.
 * @param position How far the voice message was played, or `null` if it is neither playing nor
 *   paused.
 * @param onSeek Moves the voice message to a position, when the user lifts the finger from its
 *   waveform.
 */
@Composable
@OptIn(ExperimentalGlideComposeApi::class)
fun ChatMessageRow(
    message: ChatMessage,
    authorName: String,
    authorUser: User?,
    isCurrentUser: Boolean,
    formattedTime: String,
    modifier: Modifier = Modifier,
    onHold: (() -> Unit)? = null,
    isPlaying: Boolean = false,
    onTogglePlay: () -> Unit = {},
    position: Duration? = null,
    onSeek: (Duration) -> Unit = {},
) {
  val textContent = (message.content as? MessageContent.Text)?.text ?: ""
  val imageUrl = (message.content as? MessageContent.Text)?.imageUrl
  val voiceContent = (message.content as? MessageContent.Voice)

  val bubbleColor =
      if (isCurrentUser) {
        MaterialTheme.colorScheme.primaryContainer
      } else {
        MaterialTheme.colorScheme.surfaceContainerLow
      }

  val shape =
      RoundedCornerShape(
          topStart = BUBBLE_CORNER,
          topEnd = BUBBLE_CORNER,
          bottomStart = if (isCurrentUser) BUBBLE_CORNER else BUBBLE_TAIL_CORNER,
          bottomEnd = if (isCurrentUser) BUBBLE_TAIL_CORNER else BUBBLE_CORNER,
      )

  val bubbleModifier = Modifier.holdToDelete(onHold)
  val messageColumn =
      @Composable {
        MessageContentColumn(
            authorName = authorName,
            formattedTime = formattedTime,
            text = textContent,
            imageUrl = imageUrl,
            voiceContent = voiceContent,
            bubbleColor = bubbleColor,
            shape = shape,
            modifier = bubbleModifier,
            isCurrentUser = isCurrentUser,
            isPlaying = isPlaying,
            onTogglePlay = onTogglePlay,
            position = position,
            onSeek = onSeek,
        )
      }

  Row(
      modifier =
          modifier
              .fillMaxWidth()
              .padding(vertical = ROW_PADDING)
              .testTag(ChatMessageTestTags.MESSAGE_ROW),
      horizontalArrangement = if (isCurrentUser) Arrangement.End else Arrangement.Start,
      verticalAlignment = Alignment.Top,
  ) {
    if (!isCurrentUser && authorUser != null) {
      Avatar(user = authorUser, modifier = Modifier.testTag(ChatMessageTestTags.AVATAR))
      Spacer(Modifier.width(AVATAR_GAP))
    }
    messageColumn()
    if (isCurrentUser && authorUser != null) {
      Spacer(Modifier.width(AVATAR_GAP))
      Avatar(user = authorUser, modifier = Modifier.testTag(ChatMessageTestTags.AVATAR))
    }
  }
}

/**
 * Lets the user hold a message to delete it. Screen readers get the same as an action named "Delete
 * message", so a long press is not the only way. Does nothing when [onHold] is `null`.
 */
@Composable
private fun Modifier.holdToDelete(onHold: (() -> Unit)?): Modifier {
  if (onHold == null) return this
  val label = stringResource(R.string.chat_delete_message)
  val haptics = LocalHapticFeedback.current
  val currentOnHold by rememberUpdatedState(onHold)
  return pointerInput(Unit) {
        detectTapGestures(
            onLongPress = {
              haptics.performHapticFeedback(HapticFeedbackType.LongPress)
              currentOnHold()
            }
        )
      }
      .semantics(mergeDescendants = true) {
        onLongClick(label) {
          currentOnHold()
          true
        }
        customActions =
            listOf(
                CustomAccessibilityAction(label) {
                  currentOnHold()
                  true
                }
            )
      }
}

/** A UI component representing a chat message with an image in a conversation. */
@Composable
fun ImageChatMessageRow(
    message: ChatMessage,
    authorName: String,
    authorUser: User?,
    isCurrentUser: Boolean,
    formattedTime: String,
    modifier: Modifier = Modifier,
) {
  ChatMessageRow(
      message = message,
      authorName = authorName,
      authorUser = authorUser,
      isCurrentUser = isCurrentUser,
      formattedTime = formattedTime,
      modifier = modifier,
  )
}

@Composable
@OptIn(ExperimentalGlideComposeApi::class)
private fun MessageContentColumn(
    authorName: String,
    formattedTime: String,
    text: String,
    imageUrl: String?,
    voiceContent: MessageContent.Voice?,
    bubbleColor: Color,
    shape: RoundedCornerShape,
    modifier: Modifier,
    isCurrentUser: Boolean,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    position: Duration?,
    onSeek: (Duration) -> Unit,
) {
  val isPreview = LocalInspectionMode.current
  val textColor = MaterialTheme.colorScheme.onSurface
  Column(
      horizontalAlignment = if (isCurrentUser) Alignment.End else Alignment.Start,
  ) {
    Text(
        text = "$authorName · $formattedTime".uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = AUTHOR_GAP).testTag(ChatMessageTestTags.AUTHOR_TIME),
    )
    if (voiceContent != null) {
      // A voice note is its own card: no bubble around it.
      VoiceNotePlayer(
          duration = voiceContent.voiceNote.duration,
          isPlaying = isPlaying,
          onTogglePlay = onTogglePlay,
          modifier = modifier.width(ATTACHMENT_WIDTH).testTag("chatMessageVoicePlayer"),
          waveform = voiceContent.voiceNote.waveform,
          position = position,
          onSeek = onSeek,
      )
    } else {
      Surface(
          color = bubbleColor,
          shape = shape,
          border = BorderStroke(thinBorderWidth, MaterialTheme.colorScheme.outline),
          modifier = modifier,
      ) {
        if (imageUrl != null) {
          var isFullScreen by rememberSaveable { mutableStateOf(false) }
          Column(
              modifier = Modifier.width(ATTACHMENT_WIDTH).padding(IMAGE_PADDING),
          ) {
            GlideImage(
                model = imageUrl,
                contentDescription = stringResource(R.string.chat_image_content_description),
                contentScale = ContentScale.Fit,
                failure =
                    placeholder {
                      Box(
                          modifier =
                              Modifier.fillMaxWidth()
                                  .height(IMAGE_HEIGHT)
                                  .background(MaterialTheme.colorScheme.outlineVariant)
                                  .testTag(ChatMessageTestTags.MESSAGE_IMAGE_FAILURE),
                          contentAlignment = Alignment.Center,
                      ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_event),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      }
                    },
                loading = if (isPreview) placeholder(R.drawable.app_logo) else null,
                modifier =
                    Modifier.fillMaxWidth()
                        .height(IMAGE_HEIGHT)
                        .clip(RoundedCornerShape(IMAGE_CORNER))
                        .clickable { isFullScreen = true }
                        .testTag(ChatMessageTestTags.MESSAGE_IMAGE),
            )
            if (text.isNotBlank()) {
              Spacer(Modifier.height(CAPTION_GAP))
              Text(
                  text = text,
                  style = MaterialTheme.typography.bodyMedium,
                  color = textColor,
                  modifier = Modifier.testTag(ChatMessageTestTags.MESSAGE_TEXT),
              )
            }
          }
          if (isFullScreen) {
            FullScreenImage(imageUrl = imageUrl, onClose = { isFullScreen = false })
          }
        } else {
          Text(
              text = text,
              style = MaterialTheme.typography.bodyMedium,
              color = textColor,
              modifier = Modifier.padding(TEXT_PADDING).testTag(ChatMessageTestTags.MESSAGE_TEXT),
          )
        }
      }
    }
  }
}

/** The whole image on black, over the screen, with a button to close it. */
@OptIn(ExperimentalGlideComposeApi::class)
@Composable
private fun FullScreenImage(imageUrl: String, onClose: () -> Unit) {
  val isPreview = LocalInspectionMode.current
  Dialog(
      onDismissRequest = onClose,
      properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
      GlideImage(
          model = imageUrl,
          contentDescription = stringResource(R.string.chat_image_content_description),
          contentScale = ContentScale.Fit,
          loading = if (isPreview) placeholder(R.drawable.app_logo) else null,
          failure =
              placeholder {
                Box(
                    modifier =
                        Modifier.fillMaxSize()
                            .background(MaterialTheme.colorScheme.outlineVariant)
                            .testTag(ChatMessageTestTags.MESSAGE_IMAGE_FAILURE),
                    contentAlignment = Alignment.Center,
                ) {
                  Icon(
                      painter = painterResource(R.drawable.ic_event),
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              },
          modifier = Modifier.fillMaxSize().testTag(ChatMessageTestTags.FULL_SCREEN_IMAGE),
      )
      IconButton(
          onClick = onClose,
          modifier =
              Modifier.statusBarsPadding()
                  .padding(CloseButtonPadding)
                  .testTag(ChatMessageTestTags.CLOSE_IMAGE_BUTTON),
      ) {
        Icon(
            imageVector = Icons.Outlined.Close,
            contentDescription = stringResource(R.string.chat_close_image),
            tint = Color.White,
        )
      }
    }
  }
}

@Preview(showBackground = true)
@Composable
internal fun IncomingMessagePreview() {
  AppTheme {
    ChatMessageRow(
        message =
            ChatMessage(
                messageId = "m1",
                authorId = "u1",
                sentAt = ZonedDateTime.of(2026, 10, 17, 13, 58, 0, 0, ZoneOffset.UTC),
                content = MessageContent.Text("Every table in the right place ?"),
            ),
        authorName = "Kim",
        authorUser = User("u1", name = "Kim", surname = "Keller"),
        isCurrentUser = false,
        formattedTime = "13:58",
        modifier = Modifier.padding(8.dp),
    )
  }
}

@Preview(showBackground = true)
@Composable
internal fun OutgoingMessagePreview() {
  AppTheme {
    ChatMessageRow(
        message =
            ChatMessage(
                messageId = "m2",
                authorId = "u2",
                sentAt = ZonedDateTime.of(2026, 10, 17, 13, 59, 0, 0, ZoneOffset.UTC),
                content = MessageContent.Text("Chaque table à sa place !"),
            ),
        authorName = "Manon",
        authorUser = User("u2", name = "Manon", surname = "Servoz"),
        isCurrentUser = true,
        formattedTime = "13:59",
        modifier = Modifier.padding(8.dp),
    )
  }
}

@Preview(showBackground = true)
@Composable
internal fun IncomingImageMessagePreview() {
  AppTheme {
    ImageChatMessageRow(
        message =
            ChatMessage(
                messageId = "m3",
                authorId = "u1",
                sentAt = ZonedDateTime.of(2026, 10, 17, 6, 7, 0, 0, ZoneOffset.UTC),
                content =
                    MessageContent.Text(
                        text = "Chaque table à sa place !",
                        imageUrl = "android.resource://com.android.festivar/drawable/app_logo",
                    ),
            ),
        authorName = "Kim",
        authorUser = User("u1", name = "Kim", surname = "Keller"),
        isCurrentUser = false,
        formattedTime = "06:07",
        modifier = Modifier.padding(8.dp),
    )
  }
}

@Preview(showBackground = true)
@Composable
internal fun OutgoingImageMessagePreview() {
  AppTheme {
    ImageChatMessageRow(
        message =
            ChatMessage(
                messageId = "m4",
                authorId = "u2",
                sentAt = ZonedDateTime.of(2026, 10, 17, 6, 7, 0, 0, ZoneOffset.UTC),
                content =
                    MessageContent.Text(
                        text = "Chaque table à sa place !",
                        imageUrl = "android.resource://com.android.festivar/drawable/app_logo",
                    ),
            ),
        authorName = "Manon",
        authorUser = User("u2", name = "Manon", surname = "Servoz"),
        isCurrentUser = true,
        formattedTime = "06:07",
        modifier = Modifier.padding(8.dp),
    )
  }
}
