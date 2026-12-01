// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.chat.overview

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.android.festivar.R
import com.android.festivar.model.chat.ChatMessage
import com.android.festivar.model.chat.MessageContent
import com.android.festivar.model.user.User
import com.android.festivar.ui.components.datetime.formatDate
import com.android.festivar.ui.components.datetime.formatTime
import com.android.festivar.ui.components.datetime.formatWeekday
import com.android.festivar.ui.components.layout.SectionLabel
import com.android.festivar.ui.components.layout.floatingShadow
import com.android.festivar.ui.components.states.EmptyState
import com.android.festivar.ui.components.states.RefreshableStateList
import com.android.festivar.ui.theme.AppTheme
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

object ChatsOverviewScreenTestTags {
  const val BACK_BUTTON = "chatsOverviewBackButton"
  const val TITLE = "chatsOverviewTitle"
  const val CHAT_LIST = "chatsOverviewList"
  const val EVERYONE_HEADER = "chatsOverviewEveryoneHeader"
  const val YOUR_CHATS_HEADER = "chatsOverviewYourChatsHeader"
  const val EMPTY_STATE = "chatsOverviewEmptyState"
  const val CREATE_CHAT_FAB = "chatsOverviewCreateChatFab"

  fun chatRow(chatId: String): String = "chatsOverviewRow$chatId"
}

/** The number of days before today whose last messages show their weekday instead of their date. */
private const val WEEKDAY_DAYS = 6L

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
 * The sender named before the last message of [item]: [ownLabel] ("You") if the signed-in user sent
 * it, the first name of its stored author otherwise, or `null` if the author no longer exists or
 * has no name, so that the row shows only the content.
 */
internal fun lastMessageSender(item: ChatsOverviewItem, ownLabel: String): String? =
    if (item.isLastMessageOwn) ownLabel
    else item.lastMessageAuthor?.name?.takeIf { it.isNotBlank() }

/**
 * Screen showing the chats of an event: the general chat of every member under "Everyone", then the
 * other chats the user is a member of under "Your chats". The chats are fetched again every time
 * the screen comes back to the front, e.g. after creating a new one, and when the user pulls the
 * list down.
 *
 * The create button is shown only to a user whose role may create chats, and a user who may not see
 * the chats, e.g. one no longer a member of the event, leaves the screen.
 *
 * @param viewModel The ViewModel providing the chats and the user's permissions.
 * @param onBack Called when the user clicks on the back arrow, or when they may not see the chats.
 * @param onCreateChat Called when the user clicks on "New chat".
 * @param onSelectChat Called with the identifier of the chat the user clicks on.
 */
@Composable
fun ChatsOverviewScreen(
    viewModel: ChatsOverviewViewModel,
    onBack: () -> Unit,
    onCreateChat: () -> Unit,
    onSelectChat: (String) -> Unit = {},
) {
  val uiState by viewModel.uiState.collectAsState()

  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshUIState() }
  val canSeeChats = uiState.permissions.canSeeChats
  LaunchedEffect(canSeeChats) { if (!canSeeChats) onBack() }

  ChatsOverviewContent(
      uiState = uiState,
      onRefresh = viewModel::refreshUIState,
      onBack = onBack,
      onCreateChat = onCreateChat,
      onSelectChat = onSelectChat,
  )
}

/**
 * Stateless content of the [ChatsOverviewScreen], displaying the given [uiState]. The create button
 * is shown only if [ChatsOverviewPermissions.canCreateChat] of [uiState] is `true`.
 *
 * @param uiState The state to display.
 * @param today The day the times of the last messages are relative to.
 * @param onRefresh Called when the user pulls the list down or clicks on "Retry".
 * @param onBack Called when the user clicks on the back arrow.
 * @param onCreateChat Called when the user clicks on "New chat".
 * @param onSelectChat Called with the identifier of the chat the user clicks on.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatsOverviewContent(
    uiState: ChatsOverviewUIState,
    today: LocalDate = LocalDate.now(),
    onRefresh: () -> Unit = {},
    onBack: () -> Unit = {},
    onCreateChat: () -> Unit = {},
    onSelectChat: (String) -> Unit = {},
) {
  Scaffold(
      topBar = {
        TopAppBar(
            navigationIcon = {
              IconButton(
                  onClick = onBack,
                  modifier = Modifier.testTag(ChatsOverviewScreenTestTags.BACK_BUTTON),
                  colors =
                      IconButtonDefaults.iconButtonColors(
                          containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                      ),
              ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = stringResource(R.string.chats_overview_navigate_back),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
              }
            },
            title = {
              Text(
                  // The event title is empty until the first load
                  text =
                      if (uiState.eventTitle.isBlank())
                          stringResource(R.string.chats_overview_title_fallback)
                      else stringResource(R.string.chats_overview_title, uiState.eventTitle),
                  style = MaterialTheme.typography.titleLarge,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.testTag(ChatsOverviewScreenTestTags.TITLE),
              )
            },
        )
      },
      floatingActionButton = {
        if (uiState.permissions.canCreateChat) CreateChatButton(onClick = onCreateChat)
      },
  ) { pd ->
    RefreshableStateList(
        isLoading = uiState.isLoading,
        hasNoItems = uiState.hasNoChats,
        // There is no filter: every loaded chat is shown
        hasNoShownItems = false,
        errorMessage = uiState.errorMsg?.let { stringResource(it) },
        onRefresh = onRefresh,
        filterEmptyMessage = "",
        emptyState = {
          EmptyState(
              icon = R.drawable.ic_forum,
              title = stringResource(R.string.chats_overview_empty_title),
              subtitle = stringResource(R.string.chats_overview_no_team_chats),
          )
        },
        modifier = Modifier.fillMaxSize().padding(pd).padding(top = 4.dp),
        listTestTag = ChatsOverviewScreenTestTags.CHAT_LIST,
    ) {
      uiState.generalChat?.let { generalChat ->
        item(key = "everyoneHeader") {
          SectionLabel(
              text = stringResource(R.string.chats_overview_everyone),
              modifier = Modifier.testTag(ChatsOverviewScreenTestTags.EVERYONE_HEADER),
          )
        }
        item(key = "chat${generalChat.chatId}") {
          ChatRow(
              item = generalChat,
              isGeneral = true,
              today = today,
              onClick = { onSelectChat(generalChat.chatId) },
          )
        }
      }
      item(key = "yourChatsHeader") {
        SectionLabel(
            text = stringResource(R.string.chats_overview_your_chats),
            modifier = Modifier.testTag(ChatsOverviewScreenTestTags.YOUR_CHATS_HEADER),
        )
      }
      if (uiState.yourChats.isEmpty()) {
        item(key = "noTeamChats") {
          Text(
              text = stringResource(R.string.chats_overview_no_team_chats),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.testTag(ChatsOverviewScreenTestTags.EMPTY_STATE),
          )
        }
      } else {
        items(uiState.yourChats, key = { "chat${it.chatId}" }) { chat ->
          ChatRow(
              item = chat,
              isGeneral = false,
              today = today,
              onClick = { onSelectChat(chat.chatId) },
          )
        }
      }
    }
  }
}

/**
 * Row showing a chat: a round icon, then its name and the time of its last message above a preview
 * of that message. The general chat [isGeneral] has its own icon and colours.
 */
@Composable
private fun ChatRow(
    item: ChatsOverviewItem,
    isGeneral: Boolean,
    today: LocalDate,
    onClick: () -> Unit,
) {
  Row(
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
      modifier =
          Modifier.fillMaxWidth()
              .testTag(ChatsOverviewScreenTestTags.chatRow(item.chatId))
              .clickable(onClick = onClick)
              .padding(vertical = 12.dp),
  ) {
    if (isGeneral) {
      ChatIcon(
          icon = R.drawable.ic_forum,
          containerColor = MaterialTheme.colorScheme.primaryContainer,
          contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
      )
    } else {
      ChatIcon(
          icon = R.drawable.ic_groups,
          containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
          contentColor = MaterialTheme.colorScheme.onSurface,
      )
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
      Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
            text = item.name,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        item.lastMessage?.let { message ->
          Text(
              text = lastMessageTimeLabel(message.sentAt, today),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      Text(
          text = lastMessagePreview(item),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

/** The 40dp round icon at the start of a chat row. */
@Composable
private fun ChatIcon(@DrawableRes icon: Int, containerColor: Color, contentColor: Color) {
  Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier.size(40.dp).background(containerColor, CircleShape),
  ) {
    Icon(
        painter = painterResource(icon),
        contentDescription = null,
        tint = contentColor,
        modifier = Modifier.size(24.dp),
    )
  }
}

/**
 * The preview of the last message of [item], e.g. "You: On my way", "Léa: Doors open at 18:00" or
 * "Voice message" from a user who no longer exists, or "No messages yet" without message.
 */
@Composable
private fun lastMessagePreview(item: ChatsOverviewItem): String {
  val message = item.lastMessage ?: return stringResource(R.string.chats_overview_no_messages)
  val content =
      when (val value = message.content) {
        is MessageContent.Text -> value.text
        is MessageContent.Voice -> stringResource(R.string.chats_overview_voice_message)
      }
  val sender =
      lastMessageSender(item, stringResource(R.string.chats_overview_sender_you)) ?: return content
  return stringResource(R.string.chats_overview_last_message, sender, content)
}

/** Floating "New chat" button, with the design's own shadow like the announcement feed. */
@Composable
private fun CreateChatButton(onClick: () -> Unit) {
  ExtendedFloatingActionButton(
      text = {
        Text(
            text = stringResource(R.string.chats_overview_create),
            style = MaterialTheme.typography.labelLarge,
        )
      },
      icon = { Icon(painter = painterResource(R.drawable.ic_add), contentDescription = null) },
      onClick = onClick,
      shape = CircleShape,
      containerColor = MaterialTheme.colorScheme.primary,
      contentColor = MaterialTheme.colorScheme.onPrimary,
      elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
      modifier =
          Modifier.floatingShadow(MaterialTheme.colorScheme.onSurface)
              .testTag(ChatsOverviewScreenTestTags.CREATE_CHAT_FAB),
  )
}

private val previewZone = ZoneId.of("Europe/Zurich")

private fun previewTime(day: Int, hour: Int, minute: Int) =
    ZonedDateTime.of(2026, 10, day, hour, minute, 0, 0, previewZone)

private fun previewMessage(id: String, authorId: String, sentAt: ZonedDateTime, text: String) =
    ChatMessage(id, authorId, sentAt, MessageContent.Text(text))

private val previewGeneralChat =
    ChatsOverviewItem(
        chatId = "event1",
        name = "General",
        lastMessage = previewMessage("m1", "u2", previewTime(19, 14, 2), "Doors open at 18:00"),
        lastMessageAuthor = User(uid = "u2", name = "Léa"),
    )

@Preview(showBackground = true, widthDp = 412, heightDp = 915)
@Composable
internal fun ChatsOverviewContentPreview() {
  val uiState =
      ChatsOverviewUIState(
          eventTitle = "Paléo",
          generalChat = previewGeneralChat,
          yourChats =
              listOf(
                  ChatsOverviewItem(
                      chatId = "bar",
                      name = "Bar team",
                      lastMessage =
                          previewMessage("m2", "u1", previewTime(19, 11, 30), "On my way"),
                      lastMessageAuthor = User(uid = "u1", name = "Andi"),
                      isLastMessageOwn = true,
                  ),
                  ChatsOverviewItem(
                      chatId = "stage",
                      name = "Stage crew",
                      lastMessage =
                          previewMessage(
                              "m3",
                              "u3",
                              previewTime(18, 22, 15),
                              "The mics of stage B need new batteries",
                          ),
                      lastMessageAuthor = User(uid = "u3", name = "Marc"),
                  ),
                  ChatsOverviewItem(
                      chatId = "setup",
                      name = "Setup Friday",
                      lastMessage =
                          previewMessage("m4", "u4", previewTime(16, 9, 0), "Tents are up"),
                      lastMessageAuthor = User(uid = "u4", name = "Zoé"),
                  ),
              ),
          permissions = ChatsOverviewPermissions(canSeeChats = true, canCreateChat = true),
      )
  AppTheme { ChatsOverviewContent(uiState = uiState, today = LocalDate.of(2026, 10, 19)) }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915)
@Composable
internal fun ChatsOverviewVolunteerPreview() {
  val uiState =
      ChatsOverviewUIState(
          eventTitle = "Paléo",
          generalChat = previewGeneralChat,
          permissions = ChatsOverviewPermissions(canSeeChats = true, canCreateChat = false),
      )
  AppTheme { ChatsOverviewContent(uiState = uiState, today = LocalDate.of(2026, 10, 19)) }
}
