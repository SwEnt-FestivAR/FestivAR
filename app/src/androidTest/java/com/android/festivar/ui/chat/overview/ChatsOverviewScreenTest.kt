// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.chat.overview

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.android.festivar.R
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.chat.Chat
import com.android.festivar.model.chat.ChatMessage
import com.android.festivar.model.chat.ChatRepository
import com.android.festivar.model.chat.ChatRepositoryLocal
import com.android.festivar.model.chat.MessageContent
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepositoryLocal
import com.android.festivar.model.voicenote.VoiceNote
import com.android.festivar.ui.components.offline.LocalIsOnline
import com.android.festivar.ui.components.offline.OfflineReason
import com.android.festivar.ui.components.offline.OfflineTestTags
import com.android.festivar.ui.components.states.EmptyStateTestTags
import com.android.festivar.ui.components.states.RefreshableListTestTags
import com.android.festivar.ui.components.states.assertFailedReloadKeeps
import com.android.festivar.ui.theme.AppTheme
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

private const val EVENT_ID = "e1"
private const val MEMBER_ID = "member"

class ChatsOverviewScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val zone = ZoneId.of("Europe/Zurich")

  /** A Monday. */
  private val today = LocalDate.of(2026, 10, 19)

  private fun at(daysAgo: Long, hour: Int, minute: Int = 0): ZonedDateTime =
      today.minusDays(daysAgo).atTime(hour, minute).atZone(zone)

  private fun text(id: String, authorId: String, sentAt: ZonedDateTime, text: String) =
      ChatMessage(id, authorId, sentAt, MessageContent.Text(text))

  private val general =
      ChatsOverviewItem(
          EVENT_ID,
          "General",
          text("m1", "u2", at(0, 14, 2), "Doors open at 18:00"),
          User("u2", "Léa"),
      )
  private val bar =
      ChatsOverviewItem(
          "bar",
          "Bar team",
          text("m2", MEMBER_ID, at(1, 11, 30), "On my way"),
          User(MEMBER_ID, "Andi"),
          isLastMessageOwn = true,
      )
  // A voice message whose author deleted their account since
  private val stage =
      ChatsOverviewItem(
          "stage",
          "Stage crew",
          ChatMessage(
              "m3",
              "deleted",
              at(10, 22, 15),
              MessageContent.Voice(
                  VoiceNote("v1", "https://x/v1.m4a", Duration.ofSeconds(4), at(10, 22), listOf(1f))
              ),
          ),
      )
  private val setup = ChatsOverviewItem("setup", "Setup Friday")

  private val loaded =
      ChatsOverviewUIState(
          eventTitle = "Paléo",
          generalChat = general,
          yourChats = listOf(bar, stage, setup),
          permissions = ChatsOverviewPermissions(canSeeChats = true, canCreateChat = true),
      )

  /** What the content reports back through its callbacks. */
  private class Callbacks {
    val selected = mutableListOf<String>()
    var refreshes = 0
    var backs = 0
    var creates = 0
  }

  /** Shows [ChatsOverviewContent] with the state held by the returned setter, relative to today. */
  private fun setContent(
      initial: ChatsOverviewUIState,
      online: State<Boolean> = mutableStateOf(true),
  ): Pair<Callbacks, (ChatsOverviewUIState) -> Unit> {
    val callbacks = Callbacks()
    var uiState by mutableStateOf(initial)
    composeTestRule.setContent {
      CompositionLocalProvider(LocalIsOnline provides online.value) {
        AppTheme {
          ChatsOverviewContent(
              uiState = uiState,
              today = today,
              onRefresh = { callbacks.refreshes++ },
              onBack = { callbacks.backs++ },
              onCreateChat = { callbacks.creates++ },
              onSelectChat = { callbacks.selected += it },
          )
        }
      }
    }
    return callbacks to { uiState = it }
  }

  /** The texts of the row of the chat [chatId], in reading order. */
  private fun rowTexts(chatId: String): List<String> =
      composeTestRule
          .onNodeWithTag(ChatsOverviewScreenTestTags.chatRow(chatId))
          .fetchSemanticsNode()
          .config[SemanticsProperties.Text]
          .map { it.text }

  /**
   * Breaks if the general chat is not first under "Everyone" and the user's chats under "Your
   * chats" in their order, if a row loses its name, time or preview (the "You" or author prefix),
   * if a tap reports another chat, or if the title, back arrow or "New chat" button is not wired.
   */
  @Test
  fun generalChatThenYourChatsWithTheirPreviewsAndTheButtonsWired() {
    val (callbacks) = setContent(loaded)
    val tags = ChatsOverviewScreenTestTags

    val order =
        listOf(
            tags.EVERYONE_HEADER,
            tags.chatRow(EVENT_ID),
            tags.YOUR_CHATS_HEADER,
            tags.chatRow("bar"),
            tags.chatRow("stage"),
            tags.chatRow("setup"),
        )
    val tops = order.map { composeTestRule.onNodeWithTag(it).getUnclippedBoundsInRoot().top.value }
    assertEquals(tops.sorted(), tops)
    composeTestRule.onNodeWithTag(tags.TITLE).assertTextEquals("Paléo's chats")
    assertEquals(listOf("General", "14:02", "Léa: Doors open at 18:00"), rowTexts(EVENT_ID))
    assertEquals(listOf("Bar team", "Sun", "You: On my way"), rowTexts("bar"))
    composeTestRule.onNodeWithTag(tags.EMPTY_STATE).assertDoesNotExist()

    composeTestRule.onNodeWithTag(tags.chatRow(EVENT_ID)).performClick()
    composeTestRule.onNodeWithTag(tags.chatRow("stage")).performClick()
    composeTestRule.onNodeWithTag(tags.BACK_BUTTON).performClick()
    composeTestRule.onNodeWithTag(tags.CREATE_CHAT_FAB).assertIsDisplayed().performClick()

    assertEquals(listOf(EVENT_ID, "stage"), callbacks.selected)
    assertEquals(1, callbacks.backs)
    assertEquals(1, callbacks.creates)
  }

  /**
   * Breaks if the title shows an empty event name before the first load instead of "Chats", if
   * "Everyone" is shown without general chat, if the "New chat" button ignores canCreateChat, or if
   * "Your chats" without chat of the user does not show its note.
   */
  @Test
  fun sectionsTitleAndButtonFollowTheState() {
    val (_, show) = setContent(ChatsOverviewUIState(yourChats = listOf(bar)))
    val tags = ChatsOverviewScreenTestTags

    composeTestRule.onNodeWithTag(tags.TITLE).assertTextEquals("Chats")
    composeTestRule.onNodeWithTag(tags.EVERYONE_HEADER).assertDoesNotExist()
    composeTestRule.onNodeWithTag(tags.chatRow("bar")).assertIsDisplayed()
    composeTestRule.onNodeWithTag(tags.CREATE_CHAT_FAB).assertDoesNotExist()

    show(loaded.copy(yourChats = emptyList()))

    composeTestRule.onNodeWithTag(tags.chatRow(EVENT_ID)).assertIsDisplayed()
    composeTestRule.onNodeWithTag(tags.YOUR_CHATS_HEADER).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(tags.EMPTY_STATE)
        .assertIsDisplayed()
        .assertTextEquals("No team chats yet. Make one for a crew, like Bar or Stage.")
  }

  /**
   * Breaks if an overview without any chat does not show its own empty state, or if the load error
   * is not worded from its string resource or its Retry does not refresh, or if an event that no
   * longer exists shows "No chats yet".
   */
  @Test
  fun emptyAndErrorStatesShowTheOverviewsTexts() {
    val (callbacks, show) = setContent(ChatsOverviewUIState())

    composeTestRule
        .onNodeWithTag(EmptyStateTestTags.TITLE)
        .assertIsDisplayed()
        .assertTextEquals("No chats yet")

    show(ChatsOverviewUIState(errorMsg = R.string.chats_overview_load_failed))

    composeTestRule
        .onNodeWithTag(RefreshableListTestTags.ERROR_MESSAGE)
        .assertTextEquals("Failed to load chats.")
    composeTestRule.onNodeWithTag(RefreshableListTestTags.RETRY).performClick()
    assertEquals(1, callbacks.refreshes)

    show(ChatsOverviewUIState(isGone = true))

    composeTestRule
        .onNodeWithTag(EmptyStateTestTags.TITLE)
        .assertIsDisplayed()
        .assertTextEquals("Event not found")
    composeTestRule.onNodeWithTag(ChatsOverviewScreenTestTags.GONE).assertIsDisplayed()
  }

  /** Serves the chats of [ChatRepositoryLocal], or throws while [fails] is set. */
  private class FlakyChatRepository(
      chats: List<Chat>,
      private val local: ChatRepository = ChatRepositoryLocal(chats),
  ) : ChatRepository by local {
    @Volatile var fails = false

    override suspend fun getChat(chatId: String): Chat {
      check(!fails) { "fetch failed" }
      return local.getChat(chatId)
    }
  }

  /**
   * Shows the [ChatsOverviewScreen] of a ViewModel reading [chats] as [userId], in an event where
   * [MEMBER_ID] is staff.
   *
   * @return The chats the user selected and how many times the screen asked to go back.
   */
  private fun setScreen(
      chats: ChatRepository,
      userId: String = MEMBER_ID,
      wrapEvents: (EventsRepository) -> EventsRepository = { it },
      online: State<Boolean> = mutableStateOf(true),
  ): Pair<MutableList<String>, AtomicInteger> {
    val event =
        Event(
            EVENT_ID,
            "owner",
            "Balelec",
            members = listOf(User("owner"), User(MEMBER_ID)),
            roles = mapOf("owner" to Role.OWNER, MEMBER_ID to Role.STAFF),
            startDate = at(0, 8),
            endDate = at(0, 23),
            chatIds = listOf(EVENT_ID, "bar"),
        )
    val viewModel =
        ChatsOverviewViewModel(
            EVENT_ID,
            DataRepositoryLocal(
                FakeAuthRepository(),
                eventsRepository = wrapEvents(EventsRepositoryLocal(listOf(event))),
                usersRepository = UsersRepositoryLocal(listOf(User(MEMBER_ID, "Andi"))),
                chatRepository = chats,
            ),
            currentUserId = userId,
            clock = Clock.fixed(at(0, 15).toInstant(), zone),
        )
    val selected = mutableListOf<String>()
    val backs = AtomicInteger()
    composeTestRule.setContent {
      CompositionLocalProvider(LocalIsOnline provides online.value) {
        AppTheme {
          ChatsOverviewScreen(
              viewModel = viewModel,
              onBack = { backs.incrementAndGet() },
              onCreateChat = {},
              onSelectChat = { selected += it },
          )
        }
      }
    }
    return selected to backs
  }

  private fun waitForTag(tag: String) = composeTestRule.waitUntil {
    composeTestRule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()
  }

  /**
   * Breaks if a user who is not a member of the event stays on the overview, or leaves it twice.
   */
  @Test
  fun aUserWhoIsNotAMemberLeavesTheOverviewOnce() {
    val (_, backs) = setScreen(ChatRepositoryLocal(), userId = "stranger")

    composeTestRule.waitUntil { backs.get() > 0 }
    composeTestRule.waitForIdle()
    assertEquals(1, backs.get())
  }

  /**
   * Breaks if the screen does not fetch when it is shown, if its Retry does not reach the
   * ViewModel, if a member leaves the overview, or if a tap on a row does not report its chat.
   */
  @Test
  fun aMemberSeesTheChatsAfterTheFirstFetchFailedAndARetry() {
    val chats =
        FlakyChatRepository(
            listOf(
                Chat(EVENT_ID, EVENT_ID),
                Chat("bar", EVENT_ID, "Bar team", members = listOf(MEMBER_ID)),
            )
        )
    chats.fails = true
    val (selected, backs) = setScreen(chats)
    val tags = ChatsOverviewScreenTestTags

    waitForTag(RefreshableListTestTags.RETRY)
    chats.fails = false
    composeTestRule.onNodeWithTag(RefreshableListTestTags.RETRY).performClick()

    waitForTag(tags.chatRow("bar"))
    composeTestRule.onNodeWithTag(tags.TITLE).assertTextEquals("Balelec's chats")
    composeTestRule.onNodeWithTag(tags.chatRow("bar")).performClick()
    assertEquals(listOf("bar"), selected)
    assertEquals(0, backs.get())
  }

  /** Breaks if swiping down does not reload the chats, or a failed reload drops them. */
  @Test
  fun aFailedSwipeReloadKeepsTheChats() {
    val loads = AtomicInteger()
    var fails = false
    setScreen(
        ChatRepositoryLocal(listOf(Chat("bar", EVENT_ID, "Bar team", members = listOf(MEMBER_ID)))),
        wrapEvents = { events ->
          object : EventsRepository by events {
            override suspend fun getEvent(eventId: String): Event {
              loads.incrementAndGet()
              check(!fails) { "fetch failed" }
              return events.getEvent(eventId)
            }
          }
        },
    )
    val chatRow = ChatsOverviewScreenTestTags.chatRow("bar")
    waitForTag(chatRow)

    composeTestRule.assertFailedReloadKeeps(
        contentTag = chatRow,
        loads = { loads.get() },
        setFails = { fails = it },
    )
  }

  /**
   * Breaks if, offline, "New chat" can be tapped or is not reported as disabled, a message is shown
   * under it, the chat rows stop opening their chat, or "New chat" stays disabled once back online.
   */
  @Test
  fun offlineNewChatIsGreyedOutUntilBackOnline() {
    val online = mutableStateOf(false)
    val (callbacks) = setContent(loaded, online = online)
    val tags = ChatsOverviewScreenTestTags

    val button = composeTestRule.onNodeWithTag(tags.CREATE_CHAT_FAB)
    button.assertIsDisplayed().assertIsNotEnabled().performClick()
    assertEquals(0, callbacks.creates)
    composeTestRule.onNodeWithTag(tags.chatRow("bar")).performClick()
    assertEquals(listOf("bar"), callbacks.selected)
    composeTestRule
        .onNodeWithTag(OfflineTestTags.reason(OfflineReason.NEEDS_SERVER))
        .assertDoesNotExist()

    online.value = true
    button.assertIsEnabled().performClick()
    assertEquals(1, callbacks.creates)
  }

  /**
   * Breaks if the overview does not fetch its chats again when the connection comes back, or
   * fetches them when it drops or twice on opening.
   */
  @Test
  fun theChatsAreFetchedAgainWhenTheConnectionComesBack() {
    val loads = AtomicInteger()
    val chats =
        ChatRepositoryLocal(listOf(Chat("bar", EVENT_ID, "Bar team", members = listOf(MEMBER_ID))))
    val online = mutableStateOf(true)
    setScreen(
        chats,
        wrapEvents = { events ->
          object : EventsRepository by events {
            override suspend fun getEvent(eventId: String): Event {
              loads.incrementAndGet()
              return events.getEvent(eventId)
            }
          }
        },
        online = online,
    )
    val chatRow = ChatsOverviewScreenTestTags.chatRow("bar")
    waitForTag(chatRow)
    assertEquals(1, loads.get())

    online.value = false
    composeTestRule.waitForIdle()
    assertEquals(1, loads.get())
    runBlocking {
      chats.editChat("bar", Chat("bar", EVENT_ID, "Bar crew", members = listOf(MEMBER_ID)))
    }

    online.value = true
    composeTestRule.waitUntil {
      composeTestRule
          .onAllNodes(hasTestTag(chatRow).and(hasText("Bar crew", substring = true)))
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    assertEquals(2, loads.get())
  }
}
