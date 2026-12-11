// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.chat.mychats

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.android.festivar.R
import com.android.festivar.model.chat.ChatMessage
import com.android.festivar.model.chat.MessageContent
import com.android.festivar.model.user.User
import com.android.festivar.model.voicenote.VoiceNote
import com.android.festivar.ui.components.chat.ChatRow
import com.android.festivar.ui.components.offline.LocalIsOnline
import com.android.festivar.ui.components.states.EmptyState
import com.android.festivar.ui.components.states.RefreshableStateList
import com.android.festivar.ui.components.states.TouchingRowsSpacing
import com.android.festivar.ui.theme.AppTheme
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

/** Space between the top bar and the chat list. */
private val ListTopPadding = 4.dp

/** Horizontal padding of the chat list. */
private val ListHorizontalPadding = 20.dp

object MyChatsScreenTestTags {
  const val TITLE = "myChatsTitle"
  const val CHAT_LIST = "myChatsList"
  const val EMPTY_STATE = "myChatsEmptyState"

  fun chatRow(eventId: String): String = "myChatsRow$eventId"
}

/**
 * Screen listing the events of the user that have a chat they can see, each with the preview of its
 * last message, the most recent first. The chats are fetched again every time the screen comes back
 * to the front, when the user pulls the list down, and again when the connection comes back.
 *
 * The bottom bar is not part of this screen: the nav graph places it around it.
 *
 * @param viewModel The ViewModel providing the chats.
 * @param onSelectEvent Called with the identifier of the event whose row the user clicks on.
 */
@Composable
fun MyChatsScreen(
    viewModel: MyChatsViewModel,
    onSelectEvent: (eventId: String) -> Unit,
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

  MyChatsContent(
      uiState = uiState,
      onRefresh = viewModel::refreshUIState,
      onSelectEvent = onSelectEvent,
  )
}

/**
 * Stateless content of the [MyChatsScreen], displaying the given [uiState] in the order it gives.
 *
 * @param uiState The state to display.
 * @param today The day the times of the last messages are relative to.
 * @param onRefresh Called when the user pulls the list down or clicks on "Retry".
 * @param onSelectEvent Called with the identifier of the event whose row the user clicks on.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyChatsContent(
    uiState: MyChatsUIState,
    today: LocalDate = LocalDate.now(),
    onRefresh: () -> Unit = {},
    onSelectEvent: (String) -> Unit = {},
) {
  Scaffold(
      topBar = {
        TopAppBar(
            title = {
              Text(
                  text = stringResource(R.string.my_chats_title),
                  style = MaterialTheme.typography.titleLarge,
                  modifier = Modifier.testTag(MyChatsScreenTestTags.TITLE),
              )
            }
        )
      }
  ) { pd ->
    RefreshableStateList(
        isLoading = uiState.isLoading,
        hasNoItems = uiState.hasNoChats,
        errorMessage = uiState.errorMsg?.let { stringResource(it) },
        onRefresh = onRefresh,
        emptyState = {
          EmptyState(
              icon = R.drawable.ic_forum,
              title = stringResource(R.string.my_chats_empty_title),
              subtitle = stringResource(R.string.my_chats_empty_subtitle),
              modifier = Modifier.testTag(MyChatsScreenTestTags.EMPTY_STATE),
          )
        },
        modifier = Modifier.fillMaxSize().padding(pd).padding(top = ListTopPadding),
        listTestTag = MyChatsScreenTestTags.CHAT_LIST,
        // No floating button to scroll the last row above
        contentPadding = PaddingValues(horizontal = ListHorizontalPadding),
        itemSpacing = TouchingRowsSpacing,
    ) {
      items(uiState.chats, key = { it.eventId }) { item ->
        ChatRow(
            name = item.eventTitle,
            lastMessage = item.lastMessage,
            lastMessageAuthor = item.lastMessageAuthor,
            isLastMessageOwn = item.isLastMessageOwn,
            today = today,
            onClick = { onSelectEvent(item.eventId) },
            modifier = Modifier.testTag(MyChatsScreenTestTags.chatRow(item.eventId)),
        )
      }
    }
  }
}

private val previewZone = ZoneId.of("Europe/Zurich")

private fun previewSentAt(day: Int, hour: Int, minute: Int) =
    ZonedDateTime.of(2026, 10, day, hour, minute, 0, 0, previewZone)

private fun previewText(id: String, authorId: String, sentAt: ZonedDateTime, text: String) =
    ChatMessage(id, authorId, sentAt, MessageContent.Text(text))

private fun previewVoice(id: String, authorId: String, sentAt: ZonedDateTime) =
    ChatMessage(
        id,
        authorId,
        sentAt,
        MessageContent.Voice(
            VoiceNote(
                id,
                "https://example.com/$id.m4a",
                Duration.ofSeconds(4),
                sentAt,
                listOf(0.5f),
            )
        ),
    )

@Preview(showBackground = true, widthDp = 412, heightDp = 915)
@Composable
internal fun MyChatsContentPreview() {
  val uiState =
      MyChatsUIState(
          chats =
              listOf(
                  MyChatsItem(
                      eventId = "asso",
                      eventTitle = "Fête de l'Asso 2026",
                      lastMessage =
                          previewText(
                              "m1",
                              "u1",
                              previewSentAt(19, 14, 2),
                              "Gates open at 10:00, see you there",
                          ),
                      lastMessageAuthor = User(uid = "u1", name = "Muriel"),
                  ),
                  MyChatsItem(
                      eventId = "vidy",
                      eventTitle = "Vidy Fest",
                      lastMessage =
                          previewText(
                              "m2",
                              "u2",
                              previewSentAt(19, 11, 15),
                              "Sound check moved to 16:00",
                          ),
                      lastMessageAuthor = User(uid = "u2", name = "Sam"),
                  ),
                  MyChatsItem(
                      eventId = "balelec",
                      eventTitle = "Balélec 2026",
                      lastMessage = previewVoice("m3", "u3", previewSentAt(16, 9, 30)),
                      lastMessageAuthor = User(uid = "u3", name = "Lea"),
                  ),
                  MyChatsItem(
                      eventId = "sysmic",
                      eventTitle = "Sysmic Fair",
                      lastMessage =
                          previewText("m4", "me", previewSentAt(12, 18, 5), "Thanks everyone!"),
                      lastMessageAuthor = User(uid = "me", name = "Andi"),
                      isLastMessageOwn = true,
                  ),
                  MyChatsItem(
                      eventId = "polynight",
                      eventTitle = "Polynight",
                      lastMessage = null,
                      lastMessageAuthor = null,
                  ),
              ),
      )
  AppTheme { MyChatsContent(uiState = uiState, today = LocalDate.of(2026, 10, 19)) }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915)
@Composable
internal fun MyChatsEmptyPreview() {
  AppTheme { MyChatsContent(uiState = MyChatsUIState()) }
}
