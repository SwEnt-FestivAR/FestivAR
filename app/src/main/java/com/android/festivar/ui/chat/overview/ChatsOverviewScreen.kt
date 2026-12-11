// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.chat.overview

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.android.festivar.R
import com.android.festivar.model.chat.ChatMessage
import com.android.festivar.model.chat.MessageContent
import com.android.festivar.model.user.User
import com.android.festivar.ui.components.chat.ChatRow
import com.android.festivar.ui.components.layout.SectionLabel
import com.android.festivar.ui.components.layout.floatingShadow
import com.android.festivar.ui.components.offline.LocalIsOnline
import com.android.festivar.ui.components.states.EmptyState
import com.android.festivar.ui.components.states.RefreshableStateList
import com.android.festivar.ui.theme.AppTheme
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

/** Space between the top bar and the chat list. */
private val ListTopPadding = 4.dp

object ChatsOverviewScreenTestTags {
  const val BACK_BUTTON = "chatsOverviewBackButton"
  const val TITLE = "chatsOverviewTitle"
  const val CHAT_LIST = "chatsOverviewList"
  const val EVERYONE_HEADER = "chatsOverviewEveryoneHeader"
  const val YOUR_CHATS_HEADER = "chatsOverviewYourChatsHeader"
  const val EMPTY_STATE = "chatsOverviewEmptyState"
  const val GONE = "chatsOverviewGone"
  const val CREATE_CHAT_FAB = "chatsOverviewCreateChatFab"

  fun chatRow(chatId: String): String = "chatsOverviewRow$chatId"
}

/**
 * Screen showing the chats of an event: the general chat of every member under "Everyone", then the
 * other chats the user is a member of under "Your chats". The chats are fetched again every time
 * the screen comes back to the front, e.g. after creating a new one, when the user pulls the list
 * down, and again when the connection comes back. Offline, "New chat" is greyed out and does
 * nothing, as a chat is not created offline.
 *
 * The create button is shown only to a user whose role may create chats, and a user who may not see
 * the chats, e.g. one no longer a member of the event, leaves the screen. An event that no longer
 * exists shows a "not found" state instead of the empty one, without the create button.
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
  // Back online, the chats are fetched again, as they may have changed meanwhile. drop(1) skips the
  // value at the first composition, where ON_RESUME already fetches.
  // Keyed on Unit, the ViewModel read through rememberUpdatedState: the current one is always
  // called. launchIn makes the effect body return at once.
  val isOnline by rememberUpdatedState(LocalIsOnline.current)
  val currentViewModel by rememberUpdatedState(viewModel)
  LaunchedEffect(Unit) {
    snapshotFlow { isOnline }
        .drop(1)
        .filter { it }
        .onEach { currentViewModel.refreshUIState() }
        .launchIn(this)
  }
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
        errorMessage = uiState.errorMsg?.let { stringResource(it) },
        onRefresh = onRefresh,
        emptyState = {
          if (uiState.isGone) {
            EmptyState(
                icon = R.drawable.ic_forum,
                title = stringResource(R.string.chats_overview_gone_title),
                subtitle = stringResource(R.string.chats_overview_gone_subtitle),
                modifier = Modifier.testTag(ChatsOverviewScreenTestTags.GONE),
            )
          } else {
            EmptyState(
                icon = R.drawable.ic_forum,
                title = stringResource(R.string.chats_overview_empty_title),
                subtitle = stringResource(R.string.chats_overview_no_team_chats),
            )
          }
        },
        modifier = Modifier.fillMaxSize().padding(pd).padding(top = ListTopPadding),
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
          OverviewChatRow(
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
          OverviewChatRow(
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

/** Row of [item] in the list, with the icon and colours of the general chat if [isGeneral]. */
@Composable
private fun OverviewChatRow(
    item: ChatsOverviewItem,
    isGeneral: Boolean,
    today: LocalDate,
    onClick: () -> Unit,
) {
  ChatRow(
      name = item.name,
      lastMessage = item.lastMessage,
      lastMessageAuthor = item.lastMessageAuthor,
      isLastMessageOwn = item.isLastMessageOwn,
      today = today,
      onClick = onClick,
      modifier = Modifier.testTag(ChatsOverviewScreenTestTags.chatRow(item.chatId)),
      icon = if (isGeneral) R.drawable.ic_forum else R.drawable.ic_groups,
      highlighted = isGeneral,
  )
}

/**
 * Floating "New chat" button, with the design's own shadow like the announcement feed. While the
 * app is offline it is greyed out and does nothing: a chat is not created offline.
 */
@Composable
private fun CreateChatButton(onClick: () -> Unit) {
  val enabled = LocalIsOnline.current
  val colors = MaterialTheme.colorScheme
  ExtendedFloatingActionButton(
      text = {
        Text(
            text = stringResource(R.string.chats_overview_create),
            style = MaterialTheme.typography.labelLarge,
        )
      },
      icon = { Icon(painter = painterResource(R.drawable.ic_add), contentDescription = null) },
      // It has no enabled state: offline, the click is ignored, the colours are the disabled ones
      // of the form buttons (as the announcement feed's button), and accessibility services are
      // told.
      onClick = { if (enabled) onClick() },
      shape = CircleShape,
      containerColor = if (enabled) colors.primary else colors.surfaceContainerHighest,
      contentColor = if (enabled) colors.onPrimary else colors.onSurface,
      elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
      modifier =
          Modifier.floatingShadow(colors.onSurface)
              .semantics { if (!enabled) disabled() }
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
