// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.chat.details

import com.android.festivar.R
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.chat.Chat
import com.android.festivar.model.chat.ChatRepository
import com.android.festivar.model.chat.ChatRepositoryLocal
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepository
import com.android.festivar.model.user.UsersRepositoryLocal
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChatDetailsViewModelTest {
  private val me = User(ME, "Mia", "Keller")
  private val owner = User("owner", "Olga", "Owner")
  private val teamLead = User("tl", "Tess", "Lead")
  // A lower case name, to tell a case-insensitive order from a case-sensitive one.
  private val alice = User("alice", "alice", "martin")
  private val bob = User("bob", "Bob", "Dupont")
  // Still stored, but no longer a member of the event. "ghost", a member, is not stored.
  private val zed = User("zed", "Zed", "Gone")
  private val stored = listOf(me, owner, teamLead, alice, bob, zed)

  private val bar = chat(BAR, ME, "alice")
  private val deleteFailed = R.string.chat_details_delete_failed
  private val gone = ChatDetailsUIState(isLoading = false, isGone = true)

  @Before
  fun setUp() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  /**
   * Breaks if the first state is not loading and empty, so that the screen flashes empty, or if
   * anything is fetched before the screen asks for it.
   */
  @Test
  fun initialStateIsLoadingAndFetchesNothing() {
    val chats = FakeChatRepository(listOf(bar))
    val events = FakeEventsRepository(eventsOf(Role.STAFF))
    val users = FakeUsers(stored)

    val state = viewModel(chats, events, users).uiState.value

    assertEquals(ChatDetailsUIState(), state)
    assertTrue(state.isLoading)
    assertEquals(0, chats.getCalls + events.calls + users.calls)
  }

  /**
   * Breaks if a name comes from the event instead of the stored users, if a missing user fails the
   * load or drops the member, if the order is not role first (highest first), then named before
   * unnamed, then by name ignoring case, if a former member of the event has a role or is not last,
   * or if the current user is not the only one flagged, or if a normal chat is flagged as the
   * General chat.
   */
  @Test
  fun loadShowsTheChatItsEventAndItsMembersByRoleThenName() = runTest {
    val members = listOf("bob", "alice", ME, "owner", "ghost", "tl", "zed")
    val crew = chat(BAR, *members.toTypedArray())

    val state = loadedState(crew)

    assertEquals(
        ChatDetailsUIState(
            chat = crew,
            eventTitle = "Festival",
            members =
                listOf(
                    member(owner, Role.OWNER),
                    member(teamLead, Role.TEAM_LEAD),
                    member(User("ghost"), Role.TEAM_LEAD),
                    member(alice, Role.STAFF),
                    member(bob, Role.STAFF),
                    member(me, Role.STAFF),
                    member(zed, null),
                ),
            isLoading = false,
        ),
        state,
    )
    assertFalse(state.isGeneralChat)
  }

  /**
   * Breaks if the General chat lists no member (its stored members are empty), lists the visitors,
   * allows editing or deleting it, or if deleting it reaches the repository or marks it as being
   * deleted.
   */
  @Test
  fun theGeneralChatListsTheEventMembersWhoMaySeeChatsAndCannotBeEditedOrDeleted() = runTest {
    val chats = FakeChatRepository(listOf(Chat(EVENT_ID, EVENT_ID)))
    val viewModel = viewModel(chats, eventsOf(Role.OWNER), chatId = EVENT_ID)

    viewModel.load()
    viewModel.deleteChat()

    val state = viewModel.uiState.value
    assertEquals(listOf(ME, "tl", "ghost", "alice", "bob"), state.members.map { it.user.uid })
    assertTrue(state.isGeneralChat)
    assertEquals(ChatDetailsPermissions(), state.permissions)
    assertFalse(state.canDelete)
    assertEquals(0, chats.deleteCalls)
    assertFalse(state.isDeleting)
    assertEquals(listOf(EVENT_ID), chats.getAllChats().map { it.chatId })
  }

  /**
   * Breaks if a role gets the permissions of another, if a user outside the event or outside the
   * chat, or a visitor, gets the chat, its members, an error or a load error, or makes a user
   * fetch.
   */
  @Test
  fun eachRoleGetsItsPermissions() = runTest {
    val creators = setOf(Role.STAFF_MANAGER, Role.ADMIN, Role.OWNER)
    val cases =
        (Role.entries + null).map { Triple("$it", it, bar) } +
            Triple("staff outside the chat", Role.STAFF, chat(BAR, "alice"))

    for ((label, role, chat) in cases) {
      val users = FakeUsers(stored)
      val viewModel = viewModel(FakeChatRepository(listOf(chat)), eventsOf(role), users)

      viewModel.load()

      val state = viewModel.uiState.value
      val canSee = role != null && role != Role.VISITOR && ME in chat.members
      val creates = canSee && role in creators
      assertEquals(label, ChatDetailsPermissions(canSee, creates, creates), state.permissions)
      assertEquals(label, creates, state.canDelete)
      assertEquals(label, if (canSee) chat else null, state.chat)
      assertEquals(label, canSee, state.members.isNotEmpty())
      assertEquals(label, canSee, users.calls > 0)
      assertNull(label, state.errorMsg)
      assertFalse(label, state.hasLoadError)
      assertFalse(label, state.isLoading)
    }
  }

  /**
   * Breaks if a failing chat, event or user fetch (not a missing user) or a missing chat repository
   * is not a load error (a crash, or members shown without names), if a failed reload loses the
   * chat, if a failed load is reported as a deletion error (errorMsg), if a reload in progress
   * drops the load error or the chat, or if a successful retry keeps the load error.
   */
  @Test
  fun aFailedLoadShowsTheErrorAndARetryRecovers() = runTest {
    val chats = FakeChatRepository(listOf(bar))
    val events = FakeEventsRepository(eventsOf(Role.STAFF))
    val users = FakeUsers(stored)
    val viewModel = viewModel(chats, events, users)
    viewModel.load()
    val shown = viewModel.uiState.value
    val sources: List<(Exception?) -> Unit> =
        listOf({ chats.failure = it }, { events.failure = it }, { users.failure = it })

    for (setFailure in sources) {
      setFailure(IllegalStateException("offline"))
      viewModel.load()

      assertEquals(shown.copy(hasLoadError = true), viewModel.uiState.value)

      setFailure(null)
    }
    chats.gate = CompletableDeferred()
    viewModel.load()

    assertEquals(shown.copy(isLoading = true, hasLoadError = true), viewModel.uiState.value)

    chats.gate?.complete(Unit)

    assertEquals(shown, viewModel.uiState.value)

    val withoutChats = viewModel(null)
    withoutChats.load()

    assertEquals(
        ChatDetailsUIState(isLoading = false, hasLoadError = true),
        withoutChats.uiState.value,
    )
  }

  /**
   * Breaks if the chat is deleted without going through the data repository (a dangling id stays in
   * the event's chatIds), if the state never says the chat is deleted, or if a reload still running
   * when the user deletes the chat replaces "deleted" by "not found", so the screen never leaves.
   */
  @Test
  fun deleteChatDeletesItUnlinksItFromTheEventAndIsDeleted() = runTest {
    val chats = FakeChatRepository(listOf(bar))
    val events = eventsOf(Role.OWNER)
    val viewModel = loadedViewModel(chats, events)

    viewModel.deleteChat()

    assertTrue(viewModel.uiState.value.isDeleted)
    assertEquals(emptyList<Chat>(), chats.getAllChats())
    assertEquals(listOf(EVENT_ID), events.getEvent(EVENT_ID).chatIds)

    val late = FakeChatRepository(listOf(bar))
    val lateModel = loadedViewModel(late)
    val reload = CompletableDeferred<Unit>()
    late.gate = reload
    lateModel.load()
    late.gate = null
    lateModel.deleteChat()
    reload.complete(Unit)

    assertTrue(lateModel.uiState.value.isDeleted)
  }

  /**
   * Breaks if a failed deletion drops the chat, marks it deleted, leaves the deletion running (no
   * retry), shows no error, keeps it after clearError, keeps the error of a failed deletion while
   * the next one runs, or if a reload (rotation, return to the app, swipe) wipes the deletion
   * error.
   */
  @Test
  fun aFailedDeletionKeepsTheChatAndShowsItsErrorUntilCleared() = runTest {
    val chats = FakeChatRepository(listOf(bar))
    val viewModel = loadedViewModel(chats)
    val shown = viewModel.uiState.value
    chats.deleteFailure = IllegalStateException("denied")

    viewModel.deleteChat()

    assertEquals(shown.copy(errorMsg = deleteFailed), viewModel.uiState.value)

    viewModel.load()

    assertEquals(shown.copy(errorMsg = deleteFailed), viewModel.uiState.value)

    viewModel.clearError()

    assertEquals(shown, viewModel.uiState.value)

    viewModel.deleteChat()
    assertEquals(deleteFailed, viewModel.uiState.value.errorMsg)

    chats.deleteFailure = null
    chats.deleteGate = CompletableDeferred()
    viewModel.deleteChat()

    assertTrue(viewModel.uiState.value.isDeleting)
    assertNull(viewModel.uiState.value.errorMsg)

    chats.deleteGate?.complete(Unit)

    assertTrue(viewModel.uiState.value.isDeleted)
  }

  /**
   * Breaks if a deleted chat or event is reported as a load error to retry, keeps the stale chat
   * and its menu, or stays "gone" after a load that found it.
   */
  @Test
  fun aMissingChatOrEventIsGoneNotALoadErrorAndALaterLoadFindsItAgain() = runTest {
    val chats = FakeChatRepository(listOf(bar))
    val events = eventsOf(Role.OWNER)
    val viewModel = loadedViewModel(chats, events)
    val shown = viewModel.uiState.value

    chats.deleteChat(BAR)
    viewModel.load()

    assertEquals(gone, viewModel.uiState.value)

    chats.addChat(bar)
    viewModel.load()

    assertEquals(shown, viewModel.uiState.value)

    events.deleteEvent(EVENT_ID)
    viewModel.load()

    assertEquals(gone, viewModel.uiState.value)
  }

  /**
   * Breaks if deleting a chat somebody already deleted shows "Unable to delete, try again" for ever
   * or reports it as deleted by this user.
   */
  @Test
  fun deletingAChatThatNoLongerExistsIsGoneNotAFailureNorDeleted() = runTest {
    val chats = FakeChatRepository(listOf(bar))
    val viewModel = loadedViewModel(chats)
    chats.deleteChat(BAR)

    viewModel.deleteChat()

    assertEquals(gone, viewModel.uiState.value)
  }

  /**
   * Breaks if a user whose role was lowered, or who was removed from the chat, since the last load
   * can still delete it, or keeps seeing it after the refused deletion.
   */
  @Test
  fun theRoleIsReadAgainBeforeDeletingAndARefusedDeletionDeletesNothing() = runTest {
    val chats = FakeChatRepository(listOf(bar))
    val events = eventsOf(Role.OWNER)
    val viewModel = loadedViewModel(chats, events)
    val shown = viewModel.uiState.value
    events.editEvent(EVENT_ID, event(Role.STAFF))

    viewModel.deleteChat()

    assertEquals(shown.copy(permissions = ChatDetailsPermissions()), viewModel.uiState.value)

    // A view model that still believes it may delete, as the first one no longer does.
    val removedFrom = FakeChatRepository(listOf(bar))
    val stale = loadedViewModel(removedFrom)
    removedFrom.editChat(BAR, bar.copy(members = listOf("alice")))

    stale.deleteChat()

    assertEquals(
        shown.copy(
            chat = null,
            members = emptyList(),
            permissions = ChatDetailsPermissions(canSeeChat = false),
        ),
        stale.uiState.value,
    )
    assertEquals(0, removedFrom.deleteCalls)
    assertEquals(0, chats.deleteCalls)
  }

  /**
   * Breaks if a second load or delete runs during a load or a deletion (a double tap, a resume), if
   * a load runs once the chat is deleted, or if a retry after a failed load does not show as
   * loading while it keeps the load error.
   */
  @Test
  fun nothingRunsTwice() = runTest {
    val loading = FakeChatRepository(listOf(bar))
    val loadingModel = viewModel(loading)
    loading.failure = IllegalStateException("offline")
    loadingModel.load()
    loading.failure = null
    loading.gate = CompletableDeferred()
    loadingModel.load()
    loadingModel.load()

    assertEquals(2, loading.getCalls)
    assertEquals(ChatDetailsUIState(hasLoadError = true), loadingModel.uiState.value)

    val deleting = FakeChatRepository(listOf(bar))
    val deletingModel = loadedViewModel(deleting)
    val fetches = deleting.getCalls
    deleting.deleteGate = CompletableDeferred()
    deletingModel.deleteChat()
    deletingModel.deleteChat()
    deletingModel.load()

    // One deletion reads the chat twice: the view model's own check, then the data repository's.
    assertEquals(1, deleting.deleteCalls)
    assertEquals(fetches + 2, deleting.getCalls)

    deleting.deleteGate?.complete(Unit)
    deletingModel.load()

    assertEquals(fetches + 2, deleting.getCalls)
  }

  /**
   * Breaks if a CancellationException of the chat fetch is shown as a load error or blocks the next
   * load, or if a cancelled deletion stays "deleting" or shows the deletion error.
   */
  @Test
  fun aCancellationIsNeverAnError() = runTest {
    val chats = FakeChatRepository(listOf(bar))
    chats.failure = CancellationException("cancelled")
    val viewModel = viewModel(chats, eventsOf(Role.OWNER))

    viewModel.load()

    assertFalse(viewModel.uiState.value.hasLoadError)

    chats.failure = null
    viewModel.load()

    assertEquals(bar, viewModel.uiState.value.chat)

    chats.deleteFailure = CancellationException("cancelled")
    viewModel.deleteChat()

    assertFalse(viewModel.uiState.value.isDeleting)
    assertNull(viewModel.uiState.value.errorMsg)
  }

  private fun viewModel(
      chats: ChatRepository?,
      events: EventsRepository = eventsOf(Role.STAFF),
      users: UsersRepository = FakeUsers(stored),
      chatId: String = BAR,
  ) =
      ChatDetailsViewModel(
          chatId,
          DataRepositoryLocal(
              FakeAuthRepository(),
              eventsRepository = events,
              usersRepository = users,
              chatRepository = chats,
          ),
          currentUserId = ME,
      )

  /** A view model that has loaded, as the owner unless told otherwise. */
  private fun loadedViewModel(
      chats: ChatRepository,
      events: EventsRepository = eventsOf(Role.OWNER),
  ) = viewModel(chats, events).also { it.load() }

  private fun loadedState(chat: Chat) =
      loadedViewModel(FakeChatRepository(listOf(chat)), eventsOf(Role.STAFF)).uiState.value

  private fun member(user: User, role: Role?) = ChatDetailsMember(user, role, user.uid == ME)

  private fun chat(chatId: String, vararg members: String) =
      Chat(chatId, EVENT_ID, name = "Bar crew", members = members.toList())

  private fun eventsOf(myRole: Role?) = EventsRepositoryLocal(listOf(event(myRole)))

  /**
   * The event, where the signed-in user has [myRole], or is not a member if it is `null`. "ghost"
   * is a member without a stored user, and "visitor" the only one who may not see chats.
   */
  private fun event(myRole: Role?): Event {
    val ownerId = if (myRole == Role.OWNER) ME else "owner"
    val roles =
        mapOf(
            ownerId to Role.OWNER,
            "tl" to Role.TEAM_LEAD,
            "ghost" to Role.TEAM_LEAD,
            "alice" to Role.STAFF,
            "bob" to Role.STAFF,
            "visitor" to Role.VISITOR,
        ) + listOfNotNull(myRole?.let { ME to it })
    return Event(
        EVENT_ID,
        ownerId,
        "Festival",
        members = roles.keys.map { User(it) },
        roles = roles,
        startDate = ZonedDateTime.of(2026, 10, 17, 8, 0, 0, 0, ZoneOffset.UTC),
        endDate = ZonedDateTime.of(2026, 10, 17, 18, 0, 0, 0, ZoneOffset.UTC),
        chatIds = listOf(EVENT_ID, BAR),
    )
  }

  /**
   * Serves [chats] like [ChatRepositoryLocal], or throws [failure] on a fetch and [deleteFailure]
   * on a deletion, and counts both. While a gate is set, the fetch or the deletion waits for it.
   */
  private class FakeChatRepository(
      chats: List<Chat>,
      private val local: ChatRepository = ChatRepositoryLocal(chats),
  ) : ChatRepository by local {
    var getCalls = 0
    var deleteCalls = 0
    var failure: Exception? = null
    var deleteFailure: Exception? = null
    var gate: CompletableDeferred<Unit>? = null
    var deleteGate: CompletableDeferred<Unit>? = null

    override suspend fun getChat(chatId: String): Chat {
      getCalls++
      failure?.let { throw it }
      gate?.await()
      return local.getChat(chatId)
    }

    override suspend fun deleteChat(chatId: String) {
      deleteCalls++
      deleteFailure?.let { throw it }
      deleteGate?.await()
      local.deleteChat(chatId)
    }
  }

  /** Serves [local], or throws [failure], and counts the event fetches. */
  private class FakeEventsRepository(
      private val local: EventsRepository,
  ) : EventsRepository by local {
    var calls = 0
    var failure: Exception? = null

    override suspend fun getEvent(eventId: String): Event {
      calls++
      failure?.let { throw it }
      return local.getEvent(eventId)
    }
  }

  /** Serves [users], or throws [failure], and counts the user fetches. */
  private class FakeUsers(
      users: List<User>,
      private val local: UsersRepository = UsersRepositoryLocal(users),
  ) : UsersRepository by local {
    var calls = 0
    var failure: Exception? = null

    override suspend fun getUser(uId: String): User {
      calls++
      failure?.let { throw it }
      return local.getUser(uId)
    }
  }

  private companion object {
    const val EVENT_ID = "event-1"
    const val BAR = "bar"
    const val ME = "me"
  }
}
