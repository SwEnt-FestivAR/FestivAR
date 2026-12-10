// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.datarepository

import com.android.festivar.model.authentication.AuthRepository
import com.android.festivar.model.chat.CHAT_COLLECTION_PATH
import com.android.festivar.model.chat.Chat
import com.android.festivar.model.chat.ChatMessage
import com.android.festivar.model.chat.ChatRepository
import com.android.festivar.model.chat.ChatRepositoryLocal
import com.android.festivar.model.chat.MessageContent
import com.android.festivar.model.chat.WaitingMessage
import com.android.festivar.model.event.EVENT_COLLECTION_PATH
import com.android.festivar.model.event.EVENT_CREATIONS_COLLECTION
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.MemberAction
import com.android.festivar.model.event.MemberActionType
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.event.toCreation
import com.android.festivar.model.event.toStoredData
import com.android.festivar.model.event.waitingMemberActions
import com.android.festivar.model.offline.PendingChange
import com.android.festivar.model.offline.PendingChangeKind
import com.android.festivar.model.offline.PendingChangesStore
import com.android.festivar.model.task.TASK_COLLECTION_PATH
import com.android.festivar.model.task.Task
import com.android.festivar.model.task.TaskAction
import com.android.festivar.model.task.TaskActionType
import com.android.festivar.model.task.TasksRepository
import com.android.festivar.model.task.TasksRepositoryLocal
import com.android.festivar.model.task.toStoredData
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepositoryLocal
import io.mockk.mockk
import java.time.ZonedDateTime
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The task and member actions of [DataRepository] offline, through [DataRepositoryLocal] with a
 * store, under Robolectric for its JSON. `e1` is owned by alice, with bob as a visitor; its task
 * `t1`, owned by alice, is assigned to bob and open to one more user.
 */
@RunWith(RobolectricTestRunner::class)
class DataRepositoryOfflineTest {
  private val start = ZonedDateTime.parse("2026-07-01T14:00:00+02:00")

  private val alice = User("alice", joinedEvents = listOf("e1"), tasksAssigned = listOf("t1"))
  private val bob = User("bob", joinedEvents = listOf("e1"), tasksAssigned = listOf("t1"))

  private val t1 =
      Task(
          taskId = "t1",
          eventId = "e1",
          title = "Set up the stage",
          maxAssign = 2,
          assignees = listOf(bob),
          ownerId = "alice",
      )

  private val e1 =
      Event(
          eventId = "e1",
          ownerId = alice.uid,
          title = "Summer festival",
          members = listOf(alice, bob),
          tasks = listOf(t1),
          startDate = start,
          endDate = start.plusHours(10),
      )

  /** A task of `e1` that is not stored yet, owned by bob. */
  private val t2 = Task(taskId = "t2", eventId = "e1", title = "Clean up", ownerId = "bob")

  private lateinit var tasks: TasksRepositoryLocal
  private lateinit var events: EventsRepositoryLocal
  private lateinit var users: UsersRepositoryLocal
  private lateinit var store: PendingChangesStore
  private var online = false

  @Before
  fun setUp() {
    tasks = TasksRepositoryLocal()
    events = EventsRepositoryLocal(listOf(e1))
    users = UsersRepositoryLocal(listOf(alice, bob))
    runBlocking { tasks.addTask(t1) }
    store = PendingChangesStore()
    online = false
  }

  private fun repository(
      tasksRepository: TasksRepository = tasks,
      chats: ChatRepository = ChatRepositoryLocal(),
  ) =
      DataRepositoryLocal(
          mockk<AuthRepository>(),
          tasksRepository,
          events,
          users,
          chatRepository = chats,
          pendingChanges = store,
          online = { online },
      )

  /** Everything stored, to check that nothing was written. */
  private suspend fun snapshot() =
      Triple(
          events.getEvent("e1"),
          tasks.getAllTasks("e1").toSet(),
          users.getListUsers(listOf("alice", "bob")),
      )

  /** The actions waiting in the store. */
  private fun waiting() = store.changes.value.map { TaskAction.fromPendingChange(it) }

  /** Breaks if an action made offline is written at once, or not kept as it was made. */
  @Test
  fun offline_theActionsAreKeptAndNothingIsWritten() = runTest {
    val before = snapshot()
    val repository = repository()

    repository.joinTask("t1", "alice")
    repository.quitTask("t1", "bob")
    repository.markTaskDone("t1", "bob")
    repository.addTask(t2)

    assertEquals(before, snapshot())
    assertEquals(
        listOf(
            TaskAction(TaskActionType.TAKE, "t1", "alice"),
            TaskAction(TaskActionType.GIVE_BACK, "t1", "bob"),
            TaskAction(TaskActionType.MARK_DONE, "t1", "bob"),
            TaskAction(TaskActionType.CREATE, "t2", "bob", t2.toStoredData()),
        ),
        waiting(),
    )
  }

  /**
   * Breaks if an action made offline is no longer checked on the data the phone has before it is
   * kept.
   */
  @Test
  fun offline_anActionThatIsNotPossible_throwsAndIsNotKept() = runTest {
    val repository = repository()

    assertThrows(IllegalArgumentException::class.java) {
      runBlocking { repository.joinTask("t1", "bob") }
    }
    assertThrows(IllegalArgumentException::class.java) {
      runBlocking { repository.quitTask("t1", "alice") }
    }
    assertThrows(NoSuchElementException::class.java) {
      runBlocking { repository.markTaskDone("missing", "bob") }
    }
    assertThrows(IllegalArgumentException::class.java) { runBlocking { repository.addTask(t1) } }

    assertTrue(store.changes.value.isEmpty())
  }

  /**
   * Breaks if an action made online while an action on the same task still waits is written before
   * it, or if an action waiting on another task holds it back.
   */
  @Test
  fun online_anActionWaitsBehindTheActionsOfItsTaskOnly() = runTest {
    val repository = repository()
    repository.joinTask("t1", "alice")
    online = true

    repository.markTaskDone("t1", "bob")
    repository.addTask(t2)

    assertEquals(
        listOf(
            TaskAction(TaskActionType.TAKE, "t1", "alice"),
            TaskAction(TaskActionType.MARK_DONE, "t1", "bob"),
        ),
        waiting(),
    )
    assertEquals(t1, tasks.getTask("t1"))
    assertEquals(t2, tasks.getTask("t2"))
  }

  /**
   * Breaks if an action made online while an edit of its task still waits is written before it, in
   * part or in full.
   */
  @Test
  fun online_anActionWaitsBehindAnEditOfItsTask() = runTest {
    val before = snapshot()
    val edit =
        PendingChange(
            id = "c1",
            collection = TASK_COLLECTION_PATH,
            documentId = "t1",
            kind = PendingChangeKind.EDIT,
            data = mapOf("title" to "Set up the main stage"),
            baseData = mapOf("title" to "Set up the stage"),
        )
    store.add(edit)
    online = true

    repository().joinTask("t1", "alice")

    assertEquals(before, snapshot())
    assertEquals(edit, store.changes.value.first())
    assertEquals(
        TaskAction(TaskActionType.TAKE, "t1", "alice"),
        TaskAction.fromPendingChange(store.changes.value[1]),
    )
  }

  /** Breaks if a member can quit the event while an action on one of their tasks waits. */
  @Test
  fun online_quittingWhileAnActionOfTheirTaskWaits_throwsAndWritesNothing() = runTest {
    online = true
    store.add(TaskAction(TaskActionType.MARK_DONE, "t1", "alice").toPendingChange())
    val before = snapshot()

    assertThrows(IllegalStateException::class.java) {
      runBlocking { repository().quitEvent("e1", "bob") }
    }
    assertEquals(before, snapshot())
  }

  /**
   * Breaks if a change waiting on a task the member is not assigned to keeps them from quitting the
   * event.
   */
  @Test
  fun online_aChangeOfAnotherTask_doesNotKeepAMemberFromQuitting() = runTest {
    online = true
    store.add(TaskAction(TaskActionType.MARK_DONE, "t9", "alice").toPendingChange())

    repository().quitEvent("e1", "bob")

    assertEquals(emptyList<User>(), tasks.getTask("t1").assignees)
  }

  /**
   * Breaks if a member assigned to a task with an edit still waiting can quit the event: the edit
   * would be sent after, with the member still among the assignees the phone had.
   */
  @Test
  fun online_quittingWhileAnEditOfTheirTaskWaits_throwsAndWritesNothing() = runTest {
    online = true
    store.add(
        PendingChange("c1", TASK_COLLECTION_PATH, "t1", PendingChangeKind.EDIT, t1.toStoredData())
    )
    val before = snapshot()

    assertThrows(IllegalStateException::class.java) {
      runBlocking { repository().quitEvent("e1", "bob") }
    }
    assertEquals(before, snapshot())
  }

  /**
   * Breaks if a change waiting on a task of the event the member does not hold keeps them from
   * quitting: quitting leaves that task as it is.
   */
  @Test
  fun online_aChangeOfATaskTheMemberDoesNotHold_doesNotKeepThemFromQuitting() = runTest {
    online = true
    val t3 = Task(taskId = "t3", eventId = "e1", title = "Bar", ownerId = "alice")
    tasks.addTask(t3)
    events.editEvent("e1", e1.copy(tasks = listOf(t1, t3)))
    store.add(TaskAction(TaskActionType.MARK_DONE, "t3", "alice").toPendingChange())

    repository().quitEvent("e1", "bob")

    assertEquals(emptyList<User>(), tasks.getTask("t1").assignees)
    assertEquals(t3, tasks.getTask("t3"))
  }

  /** Breaks if a kick or role change made offline is written, not kept, or reads the chats. */
  @Test
  fun offline_theMemberActionsAreKeptAndNothingIsWritten() = runTest {
    val before = snapshot()
    // Any call to these chats fails the test, since none is stubbed.
    val repository = repository(chats = mockk())

    repository.changeRole("e1", "alice", "bob", Role.STAFF)
    repository.changeRole("e1", "alice", "bob", Role.VISITOR)
    repository.kickMember("e1", "alice", "bob")

    assertEquals(before, snapshot())
    assertEquals(
        listOf(
            MemberAction(MemberActionType.CHANGE_ROLE, "e1", "alice", "bob", Role.STAFF),
            MemberAction(MemberActionType.CHANGE_ROLE, "e1", "alice", "bob", Role.VISITOR),
            MemberAction(MemberActionType.KICK, "e1", "alice", "bob"),
        ),
        store.waitingMemberActions(),
    )
  }

  /** Breaks if a kick or role change made offline is kept without being checked first. */
  @Test
  fun offline_aMemberActionThatIsNotPossible_throwsAndIsNotKept() = runTest {
    val repository = repository()

    assertThrows(IllegalArgumentException::class.java) {
      runBlocking { repository.kickMember("e1", "bob", "alice") }
    }
    assertThrows(IllegalArgumentException::class.java) {
      runBlocking { repository.kickMember("e1", "alice", "carol") }
    }
    assertThrows(IllegalArgumentException::class.java) {
      runBlocking { repository.changeRole("e1", "bob", "alice", Role.STAFF) }
    }
    assertThrows(NoSuchElementException::class.java) {
      runBlocking { repository.changeRole("missing", "alice", "bob", Role.STAFF) }
    }

    assertTrue(store.changes.value.isEmpty())
  }

  /** Breaks if a kick made online is written or refused while a task of the member waits. */
  @Test
  fun online_aKickWaitsBehindAChangeOfATaskOfTheMember() = runTest {
    online = true
    store.add(TaskAction(TaskActionType.MARK_DONE, "t1", "alice").toPendingChange())
    val before = snapshot()

    repository().kickMember("e1", "alice", "bob")

    assertEquals(before, snapshot())
    assertEquals(
        listOf(MemberAction(MemberActionType.KICK, "e1", "alice", "bob")),
        store.waitingMemberActions(),
    )
  }

  /** Breaks if making a member a visitor online is written or refused while their task waits. */
  @Test
  fun online_aRoleThatHoldsNoTaskWaitsBehindAChangeOfATaskOfTheMember() = runTest {
    online = true
    events.editEvent("e1", e1.copy(roles = e1.roles + ("bob" to Role.STAFF)))
    store.add(
        PendingChange("c1", TASK_COLLECTION_PATH, "t1", PendingChangeKind.EDIT, t1.toStoredData())
    )
    val before = snapshot()

    repository().changeRole("e1", "alice", "bob", Role.VISITOR)

    assertEquals(before, snapshot())
    assertEquals(
        listOf(MemberAction(MemberActionType.CHANGE_ROLE, "e1", "alice", "bob", Role.VISITOR)),
        store.waitingMemberActions(),
    )
  }

  /** Breaks if a member action waits behind a change of a task it leaves as it is. */
  @Test
  fun online_aMemberActionDoesNotWaitBehindTasksItLeavesAsTheyAre() = runTest {
    online = true
    val t3 = Task(taskId = "t3", eventId = "e1", title = "Bar", ownerId = "alice")
    tasks.addTask(t3)
    events.editEvent("e1", e1.copy(tasks = listOf(t1, t3)))
    store.add(TaskAction(TaskActionType.MARK_DONE, "t1", "alice").toPendingChange())
    val repository = repository()

    repository.changeRole("e1", "alice", "bob", Role.STAFF)
    assertEquals(Role.STAFF, events.getEvent("e1").roles["bob"])
    assertEquals(t1, tasks.getTask("t1"))

    store.add(TaskAction(TaskActionType.MARK_DONE, "t3", "alice").toPendingChange())
    tasks.editTask("t1", t1.copy(assignees = emptyList()))
    repository.kickMember("e1", "alice", "bob")

    assertTrue("bob" !in events.getEvent("e1").roles)
    assertTrue(store.waitingMemberActions().isEmpty())
  }

  /** Breaks if a member action skips one waiting on its event, or waits on another event. */
  @Test
  fun online_aMemberActionWaitsBehindTheActionsOnMembersOfItsEventOnly() = runTest {
    val elsewhere = MemberAction(MemberActionType.KICK, "e2", "alice", "bob")
    store.add(elsewhere.toPendingChange())
    online = true
    val repository = repository()

    repository.changeRole("e1", "alice", "bob", Role.STAFF)
    assertEquals(Role.STAFF, events.getEvent("e1").roles["bob"])

    online = false
    repository.changeRole("e1", "alice", "bob", Role.TEAM_LEAD)
    online = true
    repository.kickMember("e1", "alice", "bob")

    assertEquals(Role.STAFF, events.getEvent("e1").roles["bob"])
    assertEquals(
        listOf(
            elsewhere,
            MemberAction(MemberActionType.CHANGE_ROLE, "e1", "alice", "bob", Role.TEAM_LEAD),
            MemberAction(MemberActionType.KICK, "e1", "alice", "bob"),
        ),
        store.waitingMemberActions(),
    )
  }

  /** Breaks if a repository without a store stops writing at once. */
  @Test
  fun withoutAStore_theActionsAreWrittenAtOnce() = runTest {
    val repository = DataRepositoryLocal(mockk(), tasks, events, users)

    repository.joinTask("t1", "alice")

    assertTrue(repository.isOnline())
    assertEquals(null, repository.pendingChanges)
    assertEquals(listOf(bob, alice), tasks.getTask("t1").assignees)
  }

  /** An edit of the event [eventId] waiting in the store. */
  private suspend fun eventEditWaits(eventId: String = "e1") {
    store.add(
        PendingChange(
            "edit-$eventId",
            EVENT_COLLECTION_PATH,
            eventId,
            PendingChangeKind.EDIT,
            mapOf("title" to "Winter festival"),
            baseData = emptyMap(),
        )
    )
  }

  /**
   * Breaks if an action made online that writes the event is written while an edit of the event
   * waits: the edit does not send the members, roles or tasks, so the action must be sent after it.
   */
  @Test
  fun online_theActionsThatWriteTheEventWaitBehindAnEditOfIt() = runTest {
    online = true
    eventEditWaits()
    val before = snapshot()
    val repository = repository()

    repository.joinTask("t1", "alice")
    repository.quitTask("t1", "bob")
    repository.addTask(t2)
    repository.changeRole("e1", "alice", "bob", Role.STAFF)
    repository.kickMember("e1", "alice", "bob")

    assertEquals(before, snapshot())
    assertEquals(
        listOf(
            TaskAction(TaskActionType.TAKE, "t1", "alice"),
            TaskAction(TaskActionType.GIVE_BACK, "t1", "bob"),
            TaskAction(TaskActionType.CREATE, "t2", "bob", t2.toStoredData()),
        ),
        store.changes.value.drop(1).take(3).map { TaskAction.fromPendingChange(it) },
    )
    assertEquals(
        listOf(
            MemberAction(MemberActionType.CHANGE_ROLE, "e1", "alice", "bob", Role.STAFF),
            MemberAction(MemberActionType.KICK, "e1", "alice", "bob"),
        ),
        store.waitingMemberActions(),
    )
  }

  /** Breaks if marking a task done, which writes only its task, waits behind an event edit. */
  @Test
  fun online_markingATaskDone_doesNotWaitBehindAnEditOfItsEvent() = runTest {
    online = true
    eventEditWaits()

    repository().markTaskDone("t1", "bob")

    assertTrue(tasks.getTask("t1").completed)
    assertEquals(1, store.changes.value.size)
  }

  /**
   * Breaks if a write of the event that cannot wait is done while an edit of the event waits, which
   * it would overtake.
   */
  @Test
  fun online_theWritesThatCannotWait_throwWhileAnEditOfTheEventWaits() = runTest {
    online = true
    eventEditWaits()
    users.addUser(User("carol"))
    val chats = ChatRepositoryLocal()
    chats.addChat(Chat(chatId = "e1", eventId = "e1"))
    val before = snapshot()
    val repository = repository(chats = chats)

    val writes =
        listOf<suspend () -> Unit>(
            { repository.joinEvent("e1", "carol") },
            { repository.quitEvent("e1", "bob") },
            { repository.deleteTask("t1") },
            { repository.createChat(Chat(chatId = "c2", eventId = "e1")) },
            { repository.deleteChat("e1") },
        )
    for (write in writes) {
      assertThrows(IllegalStateException::class.java) { runBlocking { write() } }
    }

    assertEquals(before, snapshot())
    assertEquals(listOf("e1"), chats.getChatsForEvent("e1").map { it.chatId })
    assertEquals(1, store.changes.value.size)
  }

  /**
   * Breaks if a write of the event that cannot wait is done offline, where the event would be kept
   * as an edit without the members, the tasks or the chats it changes, or if a chat is created
   * offline, which its event could not list until it is sent.
   */
  @Test
  fun offline_theWritesThatCannotWait_throw() = runTest {
    users.addUser(User("carol"))
    val before = snapshot()
    val chats = ChatRepositoryLocal()
    val repository = repository(chats = chats)

    assertThrows(IllegalStateException::class.java) {
      runBlocking { repository.joinEvent("e1", "carol") }
    }
    assertThrows(IllegalStateException::class.java) {
      runBlocking { repository.quitEvent("e1", "bob") }
    }
    assertThrows(IllegalStateException::class.java) {
      runBlocking { repository.createChat(Chat(chatId = "c2", eventId = "e1")) }
    }

    assertEquals(before, snapshot())
    assertTrue(chats.getAllChats().isEmpty())
    assertTrue(store.changes.value.isEmpty())
  }

  /** Breaks if an edit of another event holds back the writes of this one. */
  @Test
  fun online_anEditOfAnotherEvent_doesNotHoldBackTheWritesOfThisOne() = runTest {
    online = true
    eventEditWaits("e2")
    users.addUser(User("carol"))

    repository().joinEvent("e1", "carol")
    repository().kickMember("e1", "alice", "bob")

    assertEquals(listOf("alice", "carol"), events.getEvent("e1").members.map { it.uid })
    assertEquals(1, store.changes.value.size)
  }

  /** `e2`, a new event owned by alice, alone. */
  private val e2 =
      Event(
          eventId = "e2",
          ownerId = alice.uid,
          title = "Night market",
          members = listOf(alice),
          startDate = start,
          endDate = start.plusHours(4),
      )

  /**
   * Breaks if an event created offline is written at once, or not kept with its fields to be
   * created on reconnect.
   */
  @Test
  fun offline_aCreatedEventIsKeptAndNothingIsWritten() = runTest {
    repository().createEvent(e2)

    assertThrows(NoSuchElementException::class.java) { runBlocking { events.getEvent("e2") } }
    assertEquals(listOf("e1"), users.getUser("alice").joinedEvents)
    val kept = store.changes.value.single()
    assertEquals(EVENT_CREATIONS_COLLECTION, kept.collection)
    assertEquals("e2", kept.documentId)
    assertEquals(PendingChangeKind.ACTION, kept.kind)
    assertEquals(e2.toStoredData(), kept.data)
  }

  /** Breaks if an event created offline is kept without being checked on the phone first. */
  @Test
  fun offline_anEventThatCannotBeCreated_throwsAndIsNotKept() = runTest {
    val repository = repository()

    // Alice has already joined e1.
    assertThrows(IllegalArgumentException::class.java) {
      runBlocking { repository.createEvent(e1.copy(tasks = emptyList())) }
    }
    // Carol is not stored.
    val withCarol =
        Event(
            eventId = "e3",
            ownerId = alice.uid,
            title = "Market",
            members = listOf(alice, User("carol")),
            startDate = start,
            endDate = start.plusHours(4),
        )
    assertThrows(NoSuchElementException::class.java) {
      runBlocking { repository.createEvent(withCarol) }
    }

    assertTrue(store.changes.value.isEmpty())
  }

  /** Breaks if an event created online is kept instead of being written at once. */
  @Test
  fun online_aCreatedEventIsWrittenAtOnce() = runTest {
    online = true

    repository().createEvent(e2)

    assertEquals(e2, events.getEvent("e2"))
    assertEquals(listOf("e1", "e2"), users.getUser("alice").joinedEvents)
    assertTrue(store.changes.value.isEmpty())
  }

  /**
   * Breaks if, while the creation of an event waits, an action on it is written before the event
   * exists on the server, or another write of it is not refused.
   */
  @Test
  fun online_theWritesOfAnEventWaitBehindItsCreation() = runTest {
    online = true
    store.add(e1.toCreation())
    users.addUser(User("carol"))
    val before = snapshot()
    val repository = repository()

    repository.changeRole("e1", "alice", "bob", Role.STAFF)
    repository.addTask(t2)
    assertThrows(IllegalStateException::class.java) {
      runBlocking { repository.joinEvent("e1", "carol") }
    }

    assertEquals(before, snapshot())
    assertEquals(
        listOf(MemberAction(MemberActionType.CHANGE_ROLE, "e1", "alice", "bob", Role.STAFF)),
        store.waitingMemberActions(),
    )
    assertEquals(
        TaskAction(TaskActionType.CREATE, "t2", "bob", t2.toStoredData()),
        TaskAction.fromPendingChange(store.changes.value.last()),
    )
  }

  /** An edit of the chat [chatId] adding carol, waiting in the store. */
  private suspend fun chatEditWaits(chatId: String) {
    store.add(
        PendingChange(
            "edit-$chatId",
            CHAT_COLLECTION_PATH,
            chatId,
            PendingChangeKind.EDIT,
            mapOf("members" to listOf("alice", "bob", "carol")),
            baseData = emptyMap(),
        )
    )
  }

  /** The chat `e1` of `e1`, stored with alice and bob. */
  private suspend fun chatOfE1(): ChatRepositoryLocal {
    val chats = ChatRepositoryLocal()
    chats.addChat(Chat(chatId = "e1", eventId = "e1", members = listOf("alice", "bob")))
    return chats
  }

  /**
   * Breaks if a kick made online is written while an edit of a chat of the event waits: the phone
   * shows the members of that chat as the edit leaves them, and would remove the member from a chat
   * where the server does not have them yet.
   */
  @Test
  fun online_aKickWaitsBehindAnEditOfAChatOfItsEvent() = runTest {
    online = true
    val chats = chatOfE1()
    chatEditWaits("e1")
    val before = snapshot()

    repository(chats = chats).kickMember("e1", "alice", "bob")

    assertEquals(before, snapshot())
    assertEquals(listOf("alice", "bob"), chats.getChat("e1").members)
    assertEquals(
        listOf(MemberAction(MemberActionType.KICK, "e1", "alice", "bob")),
        store.waitingMemberActions(),
    )
  }

  /** Breaks if a member can quit the event while an edit of one of its chats still waits. */
  @Test
  fun online_quittingWhileAnEditOfAChatOfTheEventWaits_throwsAndWritesNothing() = runTest {
    online = true
    val chats = chatOfE1()
    chatEditWaits("e1")
    val before = snapshot()

    assertThrows(IllegalStateException::class.java) {
      runBlocking { repository(chats = chats).quitEvent("e1", "bob") }
    }
    assertEquals(before, snapshot())
    assertEquals(listOf("alice", "bob"), chats.getChat("e1").members)
  }

  /** Breaks if an edit of a chat of another event holds back a kick or a member quitting. */
  @Test
  fun online_anEditOfAChatOfAnotherEvent_holdsBackNoMember() = runTest {
    online = true
    val chats = chatOfE1()
    chatEditWaits("c9")
    val repository = repository(chats = chats)

    repository.kickMember("e1", "alice", "bob")

    assertEquals(listOf("alice"), chats.getChat("e1").members)
    assertEquals(listOf(alice.uid), events.getEvent("e1").members.map { it.uid })
    assertEquals(1, store.changes.value.size)
  }

  /**
   * Breaks if a member can quit the event while a message of theirs to one of its chats still
   * waits: sent after they left, it would be refused and lost.
   */
  @Test
  fun online_quittingWhileAMessageOfTheirsWaits_throwsAndWritesNothing() = runTest {
    online = true
    val chats = chatOfE1()
    val sentAt = ZonedDateTime.parse("2026-07-01T15:00:00Z")
    store.add(
        WaitingMessage("e1", ChatMessage("m1", "bob", sentAt, MessageContent.Text("Hi")))
            .toPendingChange()
    )
    val before = snapshot()

    assertThrows(IllegalStateException::class.java) {
      runBlocking { repository(chats = chats).quitEvent("e1", "bob") }
    }
    assertEquals(before, snapshot())
    assertEquals(listOf("alice", "bob"), chats.getChat("e1").members)
  }

  /** Breaks if a message of another member waiting keeps a member from quitting. */
  @Test
  fun online_aMessageOfAnotherMemberWaiting_doesNotHoldBackQuitting() = runTest {
    online = true
    val chats = chatOfE1()
    val sentAt = ZonedDateTime.parse("2026-07-01T15:00:00Z")
    store.add(
        WaitingMessage("e1", ChatMessage("m1", "alice", sentAt, MessageContent.Text("Hi")))
            .toPendingChange()
    )

    repository(chats = chats).quitEvent("e1", "bob")

    assertEquals(listOf("alice"), chats.getChat("e1").members)
  }
}
