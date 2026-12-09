// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.datarepository

import com.android.festivar.model.authentication.AuthRepository
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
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
 * Tests the task actions of [DataRepository] offline, through [DataRepositoryLocal] with a store of
 * pending changes. Under Robolectric, since the store turns the changes into the JSON of Android.
 *
 * Every test starts from `e1`, with the members alice and bob, and its task `t1`, owned by alice,
 * assigned to bob and open to one more user.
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

  private fun repository(tasksRepository: TasksRepository = tasks) =
      DataRepositoryLocal(
          mockk<AuthRepository>(),
          tasksRepository,
          events,
          users,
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

  /**
   * Breaks if a member assigned to a task with a change still waiting can quit the event, be kicked
   * or lose the right to hold tasks: the task waits behind that change and an edit does not send
   * its assignees, so they would stay assigned.
   */
  @Test
  fun online_leavingTheTasksWhileAChangeOfThemWaits_throwsAndWritesNothing() = runTest {
    online = true
    val repository = repository()
    store.add(TaskAction(TaskActionType.MARK_DONE, "t1", "alice").toPendingChange())
    val before = snapshot()

    assertThrows(IllegalStateException::class.java) {
      runBlocking { repository.changeRole("e1", "alice", "bob", Role.VISITOR) }
    }
    assertThrows(IllegalStateException::class.java) {
      runBlocking { repository.kickMember("e1", "alice", "bob") }
    }
    assertThrows(IllegalStateException::class.java) {
      runBlocking { repository.quitEvent("e1", "bob") }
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

  /** Breaks if a repository without a store stops writing at once. */
  @Test
  fun withoutAStore_theActionsAreWrittenAtOnce() = runTest {
    val repository = DataRepositoryLocal(mockk(), tasks, events, users)

    repository.joinTask("t1", "alice")

    assertTrue(repository.isOnline())
    assertEquals(null, repository.pendingChanges)
    assertEquals(listOf(bob, alice), tasks.getTask("t1").assignees)
  }
}
