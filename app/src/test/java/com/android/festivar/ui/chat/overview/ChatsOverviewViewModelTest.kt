// Co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.chat.overview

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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChatsOverviewViewModelTest {
  // The messages are stored in UTC and shown in the zone of the clock, nine hours ahead.
  private val zone = ZoneId.of("Asia/Tokyo")
  private val clock = Clock.fixed(utc(13).toInstant(), zone)

  private val me = User(ME, "Mia", "Keller")
  private val alice = User("alice", "Alice", "Martin")
  private val bob = User("bob", "Bob", "Dupont")

  // The general chat has the identifier of the event. The signed-in user is not in its members.
  private val general = chat(EVENT_ID, message("g1", "alice", 11), members = listOf("alice"))
  private val older = chat("older", message("o1", ME, 9))
  private val newer = chat("newer", message("n1", "alice", 8), message("n2", "bob", 10))
  private val empty = chat("empty")
  // Has the newest message of the listed chats, but the signed-in user is not a member.
  private val foreign = chat("foreign", message("f1", "alice", 12), members = listOf("alice"))

  private val loaded =
      ChatsOverviewUIState("Festival", item(general, alice), listOf(item(older, me, own = true)))
  private val loadFailed = R.string.chats_overview_load_failed

  @Before
  fun setUp() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  /**
   * Breaks if the first state is not loading, has an error or chats, has other permissions than
   * seeing the chats without creating one, or fetches on creation.
   */
  @Test
  fun initialStateIsLoadingWithoutErrorOrChatsAndFetchesNothing() {
    val repository = FakeChatRepository(listOf(general, older))

    val state = overviewViewModel(repository).uiState.value

    assertEquals(ChatsOverviewUIState(isLoading = true), state)
    assertEquals(
        ChatsOverviewPermissions(canSeeChats = true, canCreateChat = false),
        state.permissions,
    )
    assertTrue(state.hasNoChats)
    assertEquals(0, repository.calls)
  }

  /**
   * Breaks if the title, the general chat, the membership filter, the order of the user's chats,
   * the names, the authors, the "own" flag or the zone of the last messages are off, if a chat
   * missing from the event's chatIds is shown, or if a listed chat that no longer exists fails the
   * load.
   */
  @Test
  fun refreshShowsTheGeneralChatAndTheChatsOfTheUserMostRecentFirst() = runTest {
    // A chat of the event with the newest message of all, but not listed in its chatIds.
    val unlisted = chat("unlisted", message("u1", "alice", 12))

    val state = loadedState(empty, older, foreign, general, newer, unlisted)

    assertEquals(
        ChatsOverviewUIState(
            eventTitle = "Festival",
            generalChat = item(general, alice),
            yourChats =
                listOf(
                    item(newer, bob),
                    item(older, me, own = true),
                    ChatsOverviewItem("empty", "Chat empty"),
                ),
        ),
        state,
    )
    // 11:00 in UTC is 20:00 in Tokyo: the zone of the clock, and the same instant.
    assertEquals(today.atTime(20, 0).atZone(zone), state.generalChat?.lastMessage?.sentAt)
  }

  /**
   * Breaks if a last message whose author no longer exists fails the load, or loses its chat, the
   * message itself or the authors of the other chats.
   */
  @Test
  fun aDeletedAuthorLeavesTheLastMessageWithoutAuthor() = runTest {
    val orphan = chat("orphan", message("x1", "deleted", 12))

    assertEquals(
        loaded.copy(yourChats = listOf(item(orphan, author = null)) + loaded.yourChats),
        loadedState(general, older, orphan),
    )
  }

  /** Breaks if a failed author fetch other than a missing author is ignored instead of failing. */
  @Test
  fun aFailedAuthorFetchFailsTheLoad() = runTest {
    val users =
        object : UsersRepository by UsersRepositoryLocal() {
          override suspend fun getUser(uId: String): User = throw IllegalStateException("offline")
        }
    val viewModel = overviewViewModel(ChatRepositoryLocal(listOf(general)), users = users)

    viewModel.refreshUIState()

    assertEquals(ChatsOverviewUIState(errorMsg = loadFailed), viewModel.uiState.value)
  }

  /**
   * Breaks if a role gets the wrong permissions, or if a visitor or a user who is not a member
   * fetches the chats, gets them or gets an error.
   */
  @Test
  fun eachRoleGetsItsPermissionsAndOnlyTheStaffGetsTheChats() = runTest {
    val creators = setOf(Role.STAFF_MANAGER, Role.ADMIN, Role.OWNER)
    for (role in Role.entries + null) {
      val repository = FakeChatRepository(listOf(general, older))
      val viewModel = overviewViewModel(repository, event(myRole = role))

      viewModel.refreshUIState()

      val canSee = role != null && role != Role.VISITOR
      val permissions = ChatsOverviewPermissions(canSee, canCreateChat = role in creators)
      val expected = if (canSee) loaded else ChatsOverviewUIState("Festival")
      assertEquals("$role", expected.copy(permissions = permissions), viewModel.uiState.value)
      assertEquals("$role fetches the chats", canSee, repository.calls > 0)
    }
  }

  /**
   * Breaks if a failed refresh loses the title or the chats or shows no error, if a retry clears
   * the error when it starts, or if a successful retry keeps the error or the old chats.
   */
  @Test
  fun failedRefreshKeepsTheChatsAndTheErrorStaysUntilARetrySucceeds() = runTest {
    val repository = FakeChatRepository(listOf(general, older))
    val viewModel = overviewViewModel(repository)
    viewModel.refreshUIState()

    repository.failure = IllegalStateException("fetch failed")
    viewModel.refreshUIState()

    assertEquals(loaded.copy(errorMsg = loadFailed), viewModel.uiState.value)

    repository.failure = null
    val retry = CompletableDeferred<Unit>().also { repository.gate = it }
    viewModel.refreshUIState()

    assertEquals(loaded.copy(isLoading = true, errorMsg = loadFailed), viewModel.uiState.value)

    repository.deleteChat(EVENT_ID)
    repository.deleteChat("older")
    repository.addChat(newer)
    retry.complete(Unit)

    assertEquals(
        ChatsOverviewUIState("Festival", yourChats = listOf(item(newer, bob))),
        viewModel.uiState.value,
    )
  }

  /** Breaks if a data repository without chats crashes the refresh instead of failing it. */
  @Test
  fun refreshWithoutChatRepositoryShowsTheError() = runTest {
    val viewModel = overviewViewModel(chatRepository = null)

    viewModel.refreshUIState()

    assertEquals(ChatsOverviewUIState(errorMsg = loadFailed), viewModel.uiState.value)
  }

  /**
   * Breaks if a cancelled refresh that ends late, with chats or with a failure, stops the loading
   * or shows its chats or its error.
   */
  @Test
  fun onlyTheLatestRefreshReachesTheState() = runTest {
    val repository = FakeChatRepository(listOf(general, older))
    val viewModel = overviewViewModel(repository)
    val (staleChats, staleFailure, latest) = List(3) { CompletableDeferred<Unit>() }
    for (gate in listOf(staleChats, staleFailure, latest)) {
      repository.gate = gate
      viewModel.refreshUIState()
    }

    staleChats.complete(Unit)

    assertEquals(ChatsOverviewUIState(isLoading = true), viewModel.uiState.value)

    staleFailure.completeExceptionally(IllegalStateException("stale failure"))

    assertEquals(ChatsOverviewUIState(isLoading = true), viewModel.uiState.value)

    latest.complete(Unit)

    assertEquals(loaded, viewModel.uiState.value)
  }

  /** Breaks if a CancellationException of the repository shows an error or blocks a refresh. */
  @Test
  fun aCancellationExceptionFromTheRepositoryIsNotALoadError() = runTest {
    val repository = FakeChatRepository(listOf(general, older))
    repository.failure = CancellationException("fetch cancelled")
    val viewModel = overviewViewModel(repository)

    viewModel.refreshUIState()

    assertNull(viewModel.uiState.value.errorMsg)

    repository.failure = null
    viewModel.refreshUIState()

    assertEquals(loaded, viewModel.uiState.value)
  }

  /**
   * Breaks if a deleted event shows "Failed to load chats." with a Retry that can never succeed,
   * keeps its stale rows or its New chat button, makes the screen leave, or stays "gone" after a
   * fetch that found it.
   */
  @Test
  fun aDeletedEventIsGoneAndAFetchThatFindsItAgainShowsItsChats() = runTest {
    val creator = event(Role.STAFF_MANAGER)
    val events = EventsRepositoryLocal(listOf(creator))
    val viewModel = overviewViewModel(ChatRepositoryLocal(listOf(general, older)), creator, events)
    viewModel.refreshUIState()

    assertTrue(viewModel.uiState.value.permissions.canCreateChat)

    events.deleteEvent(EVENT_ID)
    viewModel.refreshUIState()

    assertEquals(ChatsOverviewUIState("Festival", isGone = true), viewModel.uiState.value)

    events.addEvent(creator)
    viewModel.refreshUIState()

    assertFalse(viewModel.uiState.value.isGone)
    assertEquals(loaded.yourChats, viewModel.uiState.value.yourChats)
  }

  /**
   * Breaks if one stored chat that cannot be read (e.g. a name over the limit) empties the overview
   * of every member of the event.
   */
  @Test
  fun aChatThatCannotBeReadIsLeftOutOfTheOverview() = runTest {
    val repository = FakeChatRepository(listOf(general, older, newer))
    repository.unreadable = "newer"
    val viewModel = overviewViewModel(repository)

    viewModel.refreshUIState()

    assertEquals(loaded, viewModel.uiState.value)
  }

  /** Breaks if the empty state only looks at the general chat or only at the user's chats. */
  @Test
  fun hasNoChatsOnlyWithoutGeneralChatAndWithoutChatOfTheUser() = runTest {
    assertTrue(loadedState().hasNoChats)
    assertFalse(loadedState(general).hasNoChats)
    assertFalse(loadedState(older).hasNoChats)
  }

  private fun overviewViewModel(
      chatRepository: ChatRepository?,
      event: Event = event(),
      events: EventsRepository = EventsRepositoryLocal(listOf(event)),
      users: UsersRepository = UsersRepositoryLocal(listOf(me, alice, bob)),
  ) =
      ChatsOverviewViewModel(
          EVENT_ID,
          DataRepositoryLocal(
              FakeAuthRepository(),
              eventsRepository = events,
              usersRepository = users,
              chatRepository = chatRepository,
          ),
          currentUserId = ME,
          clock = clock,
      )

  /**
   * The event, where the signed-in user has [myRole], or is not a member if it is `null`. It lists
   * the chats of this class, and "missing", a chat that no longer exists.
   */
  private fun event(myRole: Role? = Role.STAFF): Event {
    val ownerId = if (myRole == Role.OWNER) ME else "owner"
    val roles = mapOf(ownerId to Role.OWNER) + listOfNotNull(myRole?.let { ME to it })
    return Event(
        EVENT_ID,
        ownerId,
        "Festival",
        members = roles.keys.map { User(it) },
        roles = roles,
        startDate = utc(8),
        endDate = utc(18),
        chatIds = listOf(EVENT_ID, "older", "newer", "empty", "foreign", "orphan", "missing"),
    )
  }

  private fun loadedState(vararg chats: Chat): ChatsOverviewUIState {
    val viewModel = overviewViewModel(ChatRepositoryLocal(chats.toList()))
    viewModel.refreshUIState()
    return viewModel.uiState.value
  }

  /** The row of [chat] in the overview, with its last message in the zone of the clock. */
  private fun item(chat: Chat, author: User?, own: Boolean = false): ChatsOverviewItem {
    val last = chat.messages.last()
    val shown = last.copy(sentAt = last.sentAt.withZoneSameInstant(zone))
    return ChatsOverviewItem(chat.chatId, chat.name, shown, author, own)
  }

  /** A chat of the event named "Chat [chatId]", so that every chat has its own name. */
  private fun chat(
      chatId: String,
      vararg messages: ChatMessage,
      members: List<String> = listOf(ME, "alice"),
  ) = Chat(chatId, EVENT_ID, name = "Chat $chatId", messages = messages.toList(), members = members)

  private fun message(id: String, authorId: String, hour: Int) =
      ChatMessage(id, authorId, utc(hour), MessageContent.Text(id))

  private fun utc(hour: Int): ZonedDateTime = today.atTime(hour, 0).atZone(ZoneOffset.UTC)

  /**
   * Serves [chats] like [ChatRepositoryLocal], or throws [failure], and counts the chat fetches.
   * While [gate] is set, each fetch first waits for the gate set when it started, and still ends if
   * it was cancelled in the meantime.
   */
  private class FakeChatRepository(
      chats: List<Chat>,
      private val local: ChatRepository = ChatRepositoryLocal(chats),
  ) : ChatRepository by local {
    var calls = 0
    var failure: Exception? = null
    var gate: CompletableDeferred<Unit>? = null
    var unreadable: String? = null

    override suspend fun getChat(chatId: String): Chat {
      calls++
      require(chatId != unreadable) { "chat $chatId cannot be read" }
      failure?.let { throw it }
      gate?.let { withContext(NonCancellable) { it.await() } }
      return local.getChat(chatId)
    }
  }

  private companion object {
    const val EVENT_ID = "event-1"
    const val ME = "me"
    val today: LocalDate = LocalDate.of(2026, 10, 17)
  }
}
