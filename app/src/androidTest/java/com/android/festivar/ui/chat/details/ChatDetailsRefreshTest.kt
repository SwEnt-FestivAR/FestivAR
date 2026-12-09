// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.chat.details

import android.annotation.SuppressLint
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.chat.Chat
import com.android.festivar.model.chat.ChatRepository
import com.android.festivar.model.chat.ChatRepositoryLocal
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepositoryLocal
import com.android.festivar.ui.components.states.assertFailedReloadKeeps
import com.android.festivar.ui.theme.AppTheme
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ChatDetailsRefreshTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val loads = AtomicInteger()
  @Volatile private var fails = false

  /** Counts the fetches of a chat and fails them while [fails] is set. */
  private inner class CountingChatRepository(
      private val local: ChatRepository = ChatRepositoryLocal(listOf(bar))
  ) : ChatRepository by local {
    override suspend fun getChat(chatId: String): Chat {
      loads.incrementAndGet()
      check(!fails) { "fetch failed" }
      return local.getChat(chatId)
    }
  }

  private val bar = Chat("bar", "event-1", name = "Bar crew", members = listOf("me", "noah"))

  /**
   * Breaks if swiping down on the shown chat does not reload it (the page is outside the
   * pull-to-refresh list, or the member list swallows the pull), or a failed reload hides the chat
   * or shows no Retry.
   */
  @SuppressLint("ViewModelConstructorInComposable")
  @Test
  fun swipingDownReloadsAndAFailureKeepsTheChatWithARetry() {
    val roles = mapOf("owner" to Role.OWNER, "me" to Role.ADMIN, "noah" to Role.TEAM_LEAD)
    val event =
        Event(
            "event-1",
            "owner",
            "Festival",
            members = roles.keys.map { User(it) },
            roles = roles,
            startDate = ZonedDateTime.of(2026, 10, 17, 8, 0, 0, 0, ZoneOffset.UTC),
            endDate = ZonedDateTime.of(2026, 10, 17, 18, 0, 0, 0, ZoneOffset.UTC),
            chatIds = listOf("event-1", "bar"),
        )
    val data =
        DataRepositoryLocal(
            FakeAuthRepository(),
            eventsRepository = EventsRepositoryLocal(listOf(event)),
            usersRepository = UsersRepositoryLocal(listOf(User("me"), User("noah"))),
            chatRepository = CountingChatRepository(),
        )
    composeTestRule.setContent {
      AppTheme {
        ChatDetailsScreen(
            viewModel = ChatDetailsViewModel("bar", data, "me"),
            onBack = {},
            onEditChat = {},
            onChatDeleted = {},
        )
      }
    }
    composeTestRule.waitUntil(5_000) {
      composeTestRule
          .onAllNodesWithTag(ChatDetailsScreenTestTags.CHAT_NAME)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }

    composeTestRule.assertFailedReloadKeeps(
        contentTag = ChatDetailsScreenTestTags.CHAT_NAME,
        loads = { loads.get() },
        setFails = { fails = it },
    )
  }
}
