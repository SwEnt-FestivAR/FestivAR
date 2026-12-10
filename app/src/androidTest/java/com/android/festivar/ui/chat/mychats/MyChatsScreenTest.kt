// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.chat.mychats

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.android.festivar.R
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.chat.Chat
import com.android.festivar.model.chat.ChatMessage
import com.android.festivar.model.chat.ChatRepositoryLocal
import com.android.festivar.model.chat.MessageContent
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepositoryLocal
import com.android.festivar.ui.components.offline.LocalIsOnline
import com.android.festivar.ui.components.states.EmptyStateTestTags
import com.android.festivar.ui.components.states.RefreshableListTestTags
import com.android.festivar.ui.theme.AppTheme
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

private const val USER_ID = "member"

class MyChatsScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val zone = ZoneId.of("Europe/Zurich")
  private val today = LocalDate.of(2026, 10, 19)

  private fun at(hour: Int, minute: Int): ZonedDateTime = today.atTime(hour, minute).atZone(zone)

  private fun text(id: String, authorId: String, sentAt: ZonedDateTime, text: String) =
      ChatMessage(id, authorId, sentAt, MessageContent.Text(text))

  // In the order of the state, which is neither alphabetical, nor by id, nor by time of day.
  private val vidy =
      MyChatsItem(
          "e2",
          "Vidy Fest",
          text("m1", USER_ID, at(11, 15), "Thanks everyone!"),
          User(USER_ID, "Andi"),
          isLastMessageOwn = true,
      )
  private val asso =
      MyChatsItem(
          "e1",
          "Fête de l'Asso 2026",
          text("m2", "u2", at(14, 2), "Gates open at 10:00"),
          User("u2", "Muriel"),
      )
  private val sysmic = MyChatsItem("e3", "Sysmic Fair")
  private val loaded = MyChatsUIState(chats = listOf(vidy, asso, sysmic))

  /** What the content reports back through its callbacks. */
  private class Callbacks {
    val selected = mutableListOf<String>()
    var refreshes = 0
  }

  /** Shows [MyChatsContent] with the state held by the returned setter, relative to today. */
  private fun setContent(initial: MyChatsUIState): Pair<Callbacks, (MyChatsUIState) -> Unit> {
    val callbacks = Callbacks()
    var uiState by mutableStateOf(initial)
    composeTestRule.setContent {
      AppTheme {
        MyChatsContent(
            uiState = uiState,
            today = today,
            onRefresh = { callbacks.refreshes++ },
            onSelectEvent = { callbacks.selected += it },
        )
      }
    }
    return callbacks to { uiState = it }
  }

  /** The texts of the row of the event [eventId], in reading order. */
  private fun rowTexts(eventId: String): List<String> =
      composeTestRule
          .onNodeWithTag(MyChatsScreenTestTags.chatRow(eventId))
          .fetchSemanticsNode()
          .config[SemanticsProperties.Text]
          .map { it.text }

  /**
   * Breaks if the screen sorts or reverses the list, if the rows stop touching because the list
   * gets its default spacing back, if a row shows the event id instead of its title or loses the
   * author, the own flag or today, or if a tap reports another event.
   */
  @Test
  fun rowsTouchInTheStateOrderShowTheirEventAndReportTheTappedOne() {
    val (callbacks) = setContent(loaded)
    val tags = MyChatsScreenTestTags

    composeTestRule.onNodeWithTag(tags.TITLE).assertTextEquals("My chats")
    val rows =
        listOf("e2", "e1", "e3").map {
          composeTestRule.onNodeWithTag(tags.chatRow(it)).getUnclippedBoundsInRoot()
        }
    rows.zipWithNext { above, below -> assertEquals(above.bottom.value, below.top.value, 1f) }
    assertEquals(listOf("Vidy Fest", "11:15", "You: Thanks everyone!"), rowTexts("e2"))
    assertEquals(
        listOf("Fête de l'Asso 2026", "14:02", "Muriel: Gates open at 10:00"),
        rowTexts("e1"),
    )
    composeTestRule.onNodeWithTag(tags.EMPTY_STATE).assertDoesNotExist()

    composeTestRule.onNodeWithTag(tags.chatRow("e1")).performClick()
    composeTestRule.onNodeWithTag(tags.chatRow("e3")).performClick()

    assertEquals(listOf("e1", "e3"), callbacks.selected)
  }

  /**
   * Breaks if the empty state flashes during the first load, if the rows are replaced by the full
   * error on a failed refresh, if the empty state does not say how to get a chat, if the error is
   * not worded from its string resource or if Retry does not refresh.
   */
  @Test
  fun loadingEmptyAndErrorStatesFollowTheState() {
    val (callbacks, show) = setContent(MyChatsUIState(isLoading = true))
    val tags = MyChatsScreenTestTags
    val list = RefreshableListTestTags

    composeTestRule.onNodeWithTag(list.LOADING).assertIsDisplayed()
    composeTestRule.onNodeWithTag(tags.EMPTY_STATE).assertDoesNotExist()

    show(MyChatsUIState())
    composeTestRule.onNodeWithTag(tags.EMPTY_STATE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(EmptyStateTestTags.TITLE).assertTextEquals("No chats yet")
    composeTestRule
        .onNodeWithText("Join or create an event and its chats show up here.")
        .assertIsDisplayed()

    show(MyChatsUIState(errorMsg = R.string.my_chats_load_failed))
    composeTestRule.onNodeWithTag(list.ERROR_MESSAGE).assertTextEquals("Failed to load chats.")
    composeTestRule.onNodeWithTag(list.RETRY).performClick()
    assertEquals(1, callbacks.refreshes)

    show(loaded.copy(errorMsg = R.string.my_chats_load_failed))
    composeTestRule.onNodeWithTag(list.INLINE_ERROR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(tags.chatRow("e2")).assertIsDisplayed()
    composeTestRule.onNodeWithTag(list.RETRY).performClick()
    assertEquals(2, callbacks.refreshes)
  }

  /** Serves the events of [EventsRepositoryLocal], or throws while [fails] is set. */
  private class FlakyEventsRepository(
      events: List<Event>,
      private val local: EventsRepository = EventsRepositoryLocal(events),
  ) : EventsRepository by local {
    @Volatile var fails = false
    val fetches = AtomicInteger()

    override suspend fun getEventsForUser(userId: String): List<Event> {
      fetches.incrementAndGet()
      check(!fails) { "fetch failed" }
      return local.getEventsForUser(userId)
    }
  }

  /** A lifecycle the test moves by hand. */
  private class TestLifecycleOwner : LifecycleOwner {
    val registry = LifecycleRegistry.createUnsafe(this)
    override val lifecycle: Lifecycle
      get() = registry
  }

  private val event =
      Event(
          "e1",
          "owner",
          "Balelec",
          members = listOf(User("owner"), User(USER_ID)),
          roles = mapOf("owner" to Role.OWNER, USER_ID to Role.STAFF),
          startDate = at(8, 0),
          endDate = at(23, 0),
          chatIds = listOf("e1"),
      )

  /** A ViewModel of [USER_ID] reading [events] and the General chat of [event], with a message. */
  private fun viewModel(events: EventsRepository): MyChatsViewModel {
    val general = Chat("e1", "e1", messages = listOf(text("m1", USER_ID, at(10, 0), "Hello")))
    return MyChatsViewModel(
        DataRepositoryLocal(
            FakeAuthRepository(),
            eventsRepository = events,
            usersRepository = UsersRepositoryLocal(listOf(User(USER_ID, "Andi"))),
            chatRepository = ChatRepositoryLocal(listOf(general)),
        ),
        currentUserId = USER_ID,
    )
  }

  private fun waitForTag(tag: String) = composeTestRule.waitUntil {
    composeTestRule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()
  }

  /**
   * Breaks if the screen does not fetch when it is shown or each time it is resumed, if its Retry
   * does not reach the ViewModel, or if a tap on a row does not report its event.
   */
  @Test
  fun theScreenFetchesOnEachResumeRetriesAndReportsTheTappedEvent() {
    val events = FlakyEventsRepository(listOf(event))
    events.fails = true
    val viewModel = viewModel(events)
    val selected = mutableListOf<String>()
    val lifecycleOwner = TestLifecycleOwner()
    composeTestRule.runOnUiThread { lifecycleOwner.registry.currentState = Lifecycle.State.RESUMED }
    composeTestRule.setContent {
      CompositionLocalProvider(LocalLifecycleOwner provides lifecycleOwner) {
        AppTheme { MyChatsScreen(viewModel = viewModel, onSelectEvent = { selected += it }) }
      }
    }

    waitForTag(RefreshableListTestTags.RETRY)
    events.fails = false
    composeTestRule.onNodeWithTag(RefreshableListTestTags.RETRY).performClick()

    waitForTag(MyChatsScreenTestTags.chatRow("e1"))
    composeTestRule.onNodeWithTag(MyChatsScreenTestTags.chatRow("e1")).performClick()
    assertEquals(listOf("e1"), selected)

    composeTestRule.runOnUiThread { lifecycleOwner.registry.currentState = Lifecycle.State.CREATED }
    events.fails = true
    composeTestRule.runOnUiThread { lifecycleOwner.registry.currentState = Lifecycle.State.RESUMED }
    waitForTag(RefreshableListTestTags.INLINE_ERROR)
  }

  /**
   * Breaks if My chats does not fetch its chats again when the connection comes back, or fetches
   * them when it drops or twice on opening.
   */
  @Test
  fun theChatsAreFetchedAgainWhenTheConnectionComesBack() {
    val events = FlakyEventsRepository(listOf(event))
    val viewModel = viewModel(events)
    val online = mutableStateOf(true)
    composeTestRule.setContent {
      CompositionLocalProvider(LocalIsOnline provides online.value) {
        AppTheme { MyChatsScreen(viewModel = viewModel, onSelectEvent = {}) }
      }
    }
    waitForTag(MyChatsScreenTestTags.chatRow("e1"))
    assertEquals(1, events.fetches.get())

    online.value = false
    composeTestRule.waitForIdle()
    assertEquals(1, events.fetches.get())
    runBlocking { events.editEvent("e1", event.copy(title = "Balelec 2027")) }

    online.value = true
    composeTestRule.waitUntil {
      composeTestRule
          .onAllNodes(
              hasTestTag(MyChatsScreenTestTags.chatRow("e1"))
                  .and(hasText("Balelec 2027", substring = true))
          )
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    assertEquals(2, events.fetches.get())
  }
}
