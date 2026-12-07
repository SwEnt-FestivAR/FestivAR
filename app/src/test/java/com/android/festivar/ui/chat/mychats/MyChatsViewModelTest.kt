// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.chat.mychats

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
import com.android.festivar.model.user.UsersRepository
import com.android.festivar.model.user.UsersRepositoryLocal
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MyChatsViewModelTest {
  // The messages are stored in UTC and shown in the zone of the clock, nine hours ahead.
  private val zone = ZoneId.of("Asia/Tokyo")
  private val clock = Clock.fixed(utc(13).toInstant(), zone)

  private val me = User(ME, "Mia", "Keller")
  private val alice = User("alice", "Alice", "Martin")
  private val bob = User("bob", "Bob", "Dupont")
  private val users = listOf(me, alice, bob)

  // One event where the user is staff, with a general chat: the smallest list that loads.
  private val fest = event("e1", "Fest", Role.STAFF, "e1")
  private val festMessage = message("m1", "alice", 10)
  private val festChat = chat("e1", "e1", festMessage)
  private val loaded = MyChatsUIState(listOf(item(fest, festMessage, alice)))
  private val loadFailed = R.string.my_chats_load_failed

  @Before
  fun setUp() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  /** Breaks if the screen is not loading at first, or if a ViewModel fetches on creation. */
  @Test
  fun initialStateIsLoadingAndFetchesNothing() {
    val state = viewModel(FakeEventsRepository(listOf(fest)), listOf(festChat)).uiState.value

    assertEquals(MyChatsUIState(isLoading = true), state)
    assertTrue(state.hasNoChats)
  }

  /**
   * Breaks if the list is not most recent message first (events without message last), lists an
   * event of a visitor or of another user, takes a last message from a chat the user cannot see or
   * that the event does not list, takes the last listed chat instead of the newest message, takes
   * the first message of a chat instead of its last, fails on a missing chat or on a deleted author
   * (item without author), or gets the author, the own flag or the zone wrong.
   */
  @Test
  fun refreshListsTheEventsOfTheUserMostRecentMessageFirst() = runTest {
    // The repository order, the titles and the ids all differ from the expected order.
    val gala = event("e1", "Autumn Gala", Role.OWNER, "e1", "gala-team", "gone")
    val quiet = event("e2", "Moon Quiet", Role.STAFF, "e2")
    val team = event("e3", "Winter Fest", Role.STAFF, "e3", "fest-team", "fest-old")
    val visit = event("e4", "Visit", Role.VISITOR, "e4")
    val other = event("e5", "Other", null, "e5")
    val galaGeneral = chat("e1", "e1", message("a", "ghost", 11), members = listOf("bob"))
    val teamMessage = message("b", ME, 12)
    val chats =
        listOf(
            galaGeneral,
            // Newest of its event, but the user is not a member of this chat.
            chat("gala-team", "e1", message("c", "alice", 13), members = listOf("alice")),
            // Of the event, but not listed in its chatIds.
            chat("gala-hidden", "e1", message("d", "alice", 15)),
            chat("e2", "e2"),
            chat("e3", "e3", message("e", "alice", 9), members = listOf("alice")),
            // An older message is stored first: the last message of the chat is the newest.
            chat("fest-team", "e3", message("i", "alice", 7), teamMessage),
            // Listed last and visible, but older: only the newest message wins.
            chat("fest-old", "e3", message("h", "alice", 8)),
            chat("e4", "e4", message("f", "alice", 14)),
            chat("e5", "e5", message("g", "alice", 16)),
        )

    val viewModel = viewModel(FakeEventsRepository(listOf(gala, quiet, team, visit, other)), chats)
    viewModel.refreshUIState()

    assertEquals(
        MyChatsUIState(
            listOf(
                item(team, teamMessage, me, own = true),
                item(gala, galaGeneral.messages.last(), null),
                item(quiet),
            )
        ),
        viewModel.uiState.value,
    )
  }

  /** Breaks if an empty result is an error, or an event without a visible chat is listed. */
  @Test
  fun aUserWithoutAnyEventWithAVisibleChatGetsAnEmptyListWithoutError() = runTest {
    val visit = event("e4", "Visit", Role.VISITOR, "e4")
    // The general chat document is missing, and the user is not a member of the other chat.
    val legacy = event("e5", "Legacy", Role.STAFF, "e5", "legacy-team")
    val chats =
        listOf(
            chat("e4", "e4", message("a", "alice", 9)),
            chat("legacy-team", "e5", members = emptyList()),
        )
    val events = FakeEventsRepository(listOf(visit, legacy))

    for (userId in listOf("stranger", ME)) {
      val viewModel = viewModel(events, chats, userId = userId)
      viewModel.refreshUIState()

      assertEquals(userId, MyChatsUIState(), viewModel.uiState.value)
    }
  }

  /**
   * Breaks if any failure, or a missing chat repository, is swallowed, crashes or keeps loading.
   */
  @Test
  fun aFailedFirstLoadShowsTheErrorWhateverFails() = runTest {
    val offline = IllegalStateException("offline")
    val failingChats =
        object : ChatRepository by ChatRepositoryLocal(listOf(festChat)) {
          override suspend fun getChat(chatId: String): Chat = throw offline
        }
    val failingUsers =
        object : UsersRepository by UsersRepositoryLocal(users) {
          override suspend fun getUser(uId: String): User = throw offline
        }
    val healthy = FakeEventsRepository(listOf(fest))
    val viewModels =
        listOf(
            viewModel(healthy, chatRepository = failingChats),
            viewModel(healthy, listOf(festChat), users = failingUsers),
            viewModel(healthy, chatRepository = null),
        )

    for ((index, viewModel) in viewModels.withIndex()) {
      viewModel.refreshUIState()

      assertEquals("case $index", MyChatsUIState(errorMsg = loadFailed), viewModel.uiState.value)
    }
  }

  /**
   * Breaks if a failed refresh loses the list or shows no error, if a retry clears the error when
   * it starts, or if a successful retry keeps the error or the old list.
   */
  @Test
  fun failedRefreshKeepsTheListAndTheErrorStaysUntilARetrySucceeds() = runTest {
    val events = FakeEventsRepository(listOf(fest))
    val chats = ChatRepositoryLocal(listOf(festChat))
    val viewModel = viewModel(events, chatRepository = chats)
    viewModel.refreshUIState()

    events.failure = IllegalStateException("fetch failed")
    viewModel.refreshUIState()

    assertEquals(loaded.copy(errorMsg = loadFailed), viewModel.uiState.value)

    events.failure = null
    val retry = CompletableDeferred<Unit>().also { events.gate = it }
    viewModel.refreshUIState()

    assertEquals(loaded.copy(isLoading = true, errorMsg = loadFailed), viewModel.uiState.value)

    val added = event("e2", "Added", Role.STAFF, "e2")
    val addedMessage = message("n", "bob", 11)
    events.addEvent(added)
    chats.addChat(chat("e2", "e2", addedMessage))
    retry.complete(Unit)

    // The new event has the newer message, so it comes first: the whole list was replaced.
    assertEquals(
        MyChatsUIState(listOf(item(added, addedMessage, bob)) + loaded.chats),
        viewModel.uiState.value,
    )
  }

  /**
   * Breaks if a cancelled refresh that ends late, with events or with a failure, stops the loading
   * or shows its list or its error.
   */
  @Test
  fun onlyTheLatestRefreshReachesTheState() = runTest {
    val events = FakeEventsRepository(listOf(fest))
    val viewModel = viewModel(events, listOf(festChat))
    val (staleList, staleFailure, latest) = List(3) { CompletableDeferred<Unit>() }
    for (gate in listOf(staleList, staleFailure, latest)) {
      events.gate = gate
      viewModel.refreshUIState()
    }

    staleList.complete(Unit)

    assertEquals(MyChatsUIState(isLoading = true), viewModel.uiState.value)

    staleFailure.completeExceptionally(IllegalStateException("stale failure"))

    assertEquals(MyChatsUIState(isLoading = true), viewModel.uiState.value)

    latest.complete(Unit)

    assertEquals(loaded, viewModel.uiState.value)
  }

  /** Breaks if a CancellationException of the repository is shown as a load error. */
  @Test
  fun aCancellationExceptionFromTheRepositoryIsNotALoadError() = runTest {
    val events = FakeEventsRepository(listOf(fest))
    events.failure = CancellationException("fetch cancelled")
    val viewModel = viewModel(events, listOf(festChat))

    viewModel.refreshUIState()

    assertNull(viewModel.uiState.value.errorMsg)
  }

  private fun viewModel(
      events: EventsRepository,
      chats: List<Chat> = emptyList(),
      userId: String = ME,
      users: UsersRepository = UsersRepositoryLocal(this.users),
      chatRepository: ChatRepository? = ChatRepositoryLocal(chats),
  ) =
      MyChatsViewModel(
          DataRepositoryLocal(
              FakeAuthRepository(),
              eventsRepository = events,
              usersRepository = users,
              chatRepository = chatRepository,
          ),
          currentUserId = userId,
          clock = clock,
      )

  /**
   * An event where the signed-in user has [myRole], or is not a member if it is `null`, listing
   * [chatIds].
   */
  private fun event(id: String, title: String, myRole: Role?, vararg chatIds: String): Event {
    val ownerId = if (myRole == Role.OWNER) ME else "owner"
    val roles = mapOf(ownerId to Role.OWNER) + listOfNotNull(myRole?.let { ME to it })
    return Event(
        id,
        ownerId,
        title,
        members = roles.keys.map { User(it) },
        roles = roles,
        startDate = utc(8),
        endDate = utc(18),
        chatIds = chatIds.toList(),
    )
  }

  /** The row of [event], with [last] in the zone of the clock. */
  private fun item(
      event: Event,
      last: ChatMessage? = null,
      author: User? = null,
      own: Boolean = false,
  ) =
      MyChatsItem(
          event.eventId,
          event.title,
          last?.copy(sentAt = last.sentAt.withZoneSameInstant(zone)),
          author,
          own,
      )

  /** A chat of [eventId]; the general chat of an event has the identifier of the event. */
  private fun chat(
      chatId: String,
      eventId: String,
      vararg messages: ChatMessage,
      members: List<String> = listOf(ME, "alice"),
  ) = Chat(chatId, eventId, name = "Chat $chatId", messages = messages.toList(), members = members)

  private fun message(id: String, authorId: String, hour: Int) =
      ChatMessage(id, authorId, utc(hour), MessageContent.Text(id))

  private fun utc(hour: Int): ZonedDateTime = today.atTime(hour, 0).atZone(ZoneOffset.UTC)

  /**
   * Serves [events] like [EventsRepositoryLocal], or throws [failure]. While [gate] is set, each
   * fetch first waits for the gate set when it started, and still ends if it was cancelled in the
   * meantime.
   */
  private class FakeEventsRepository(
      events: List<Event>,
      private val local: EventsRepository = EventsRepositoryLocal(events),
  ) : EventsRepository by local {
    var failure: Exception? = null
    var gate: CompletableDeferred<Unit>? = null

    override suspend fun getEventsForUser(userId: String): List<Event> {
      failure?.let { throw it }
      gate?.let { withContext(NonCancellable) { it.await() } }
      return local.getEventsForUser(userId)
    }
  }

  private companion object {
    const val ME = "me"
    val today: LocalDate = LocalDate.of(2026, 10, 17)
  }
}
