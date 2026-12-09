// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.task

import com.android.festivar.model.datarepository.DataInconsistencyException
import com.android.festivar.model.datarepository.DataRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.offline.ReplayResult
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepositoryLocal
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreException.Code
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import java.time.ZonedDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/**
 * The rules of [TaskActionReplayer], on data kept in memory as the server holds it.
 *
 * Every test starts from `e1`, owned by alice, where bob is staff and carla a visitor, and its task
 * `t1`, owned by alice, open to two users and held by no one. dave is in no event.
 */
class TaskActionReplayerTest {
  private val start = ZonedDateTime.parse("2026-07-01T14:00:00+02:00")

  private val alice = User("alice", joinedEvents = listOf("e1"), tasksAssigned = listOf("t1"))
  private val bob = User("bob", joinedEvents = listOf("e1"))
  private val carla = User("carla", joinedEvents = listOf("e1"))
  private val dave = User("dave")

  private val t1 =
      Task(taskId = "t1", eventId = "e1", title = "Stage", maxAssign = 2, ownerId = "alice")

  private val e1 =
      Event(
          eventId = "e1",
          ownerId = "alice",
          title = "Summer festival",
          members = listOf(alice, bob, carla),
          roles = mapOf("alice" to Role.OWNER, "bob" to Role.STAFF, "carla" to Role.VISITOR),
          tasks = listOf(t1),
          startDate = start,
          endDate = start.plusHours(10),
      )

  /** A task of `e1` that is not stored yet, created by alice and assigned to bob. */
  private val t2 =
      Task(taskId = "t2", eventId = "e1", title = "Bar", assignees = listOf(bob), ownerId = "alice")

  private lateinit var tasks: TasksRepositoryLocal
  private lateinit var events: EventsRepositoryLocal
  private lateinit var users: UsersRepositoryLocal
  private lateinit var data: DataRepository

  @Before
  fun setUp() {
    tasks = TasksRepositoryLocal()
    events = EventsRepositoryLocal(listOf(e1))
    users = UsersRepositoryLocal(listOf(alice, bob, carla, dave))
    runBlocking { tasks.addTask(t1) }
    data = DataRepositoryLocal(mockk(), tasks, events, users)
  }

  /** The created task is read back from its fields as the Firebase repository does. */
  private fun replayer(on: DataRepository = data) =
      TaskActionReplayer(on) { id, fields ->
        assertEquals(t2.toStoredData(), fields)
        t2.copy(taskId = id)
      }

  private suspend fun replay(type: TaskActionType, userId: String, taskId: String = "t1") =
      replayer()
          .replay(
              TaskAction(
                      type,
                      taskId,
                      userId,
                      if (type == TaskActionType.CREATE) t2.toStoredData() else null,
                  )
                  .toPendingChange()
          )

  /** Everything stored, to check that nothing was written. */
  private suspend fun snapshot() =
      Triple(
          events.getEvent("e1"),
          tasks.getAllTasks("e1").toSet(),
          users.getListUsers(listOf("alice", "bob", "carla", "dave")),
      )

  private fun assertRefused(result: ReplayResult) =
      assertTrue("Expected a refusal but got $result", result is ReplayResult.Refused)

  /** Breaks if a take still possible is not written in the task, its event and the user. */
  @Test
  fun take_stillPossible_isWrittenEverywhere() = runTest {
    assertEquals(ReplayResult.Applied, replay(TaskActionType.TAKE, "bob"))

    assertEquals(listOf("bob"), tasks.getTask("t1").assignees.map { it.uid })
    assertEquals(listOf("bob"), events.getEvent("e1").tasks.single().assignees.map { it.uid })
    assertEquals(listOf("t1"), users.getUser("bob").tasksAssigned)
  }

  /**
   * Breaks if a take is written while the role of the user no longer allows it, they left the
   * event, the task was deleted, completed or became full.
   */
  @Test
  fun take_noLongerPossible_isRefusedWithoutWriting() = runTest {
    val before = snapshot()
    assertRefused(replay(TaskActionType.TAKE, "carla"))
    assertRefused(replay(TaskActionType.TAKE, "dave"))
    assertRefused(replay(TaskActionType.TAKE, "bob", taskId = "missing"))
    assertEquals(before, snapshot())

    tasks.editTask("t1", t1.complete())
    assertRefused(replay(TaskActionType.TAKE, "bob"))

    tasks.editTask("t1", t1.copy(maxAssign = 1, assignees = listOf(alice)))
    val full = snapshot()
    assertRefused(replay(TaskActionType.TAKE, "bob"))
    assertEquals(full, snapshot())
  }

  /** Breaks if a take the server already has is refused, or written again. */
  @Test
  fun take_alreadyOnTheServer_countsAsWrittenWithoutWriting() = runTest {
    replay(TaskActionType.TAKE, "bob")
    val written = snapshot()

    assertEquals(ReplayResult.Applied, replay(TaskActionType.TAKE, "bob"))
    assertEquals(written, snapshot())
  }

  /**
   * Breaks if giving back is not written everywhere, or if a give back the server already has is
   * refused or written again.
   */
  @Test
  fun giveBack_isWrittenOnce() = runTest {
    replay(TaskActionType.TAKE, "bob")

    assertEquals(ReplayResult.Applied, replay(TaskActionType.GIVE_BACK, "bob"))
    assertTrue(tasks.getTask("t1").assignees.isEmpty())
    assertTrue(users.getUser("bob").tasksAssigned.isEmpty())

    val given = snapshot()
    assertEquals(ReplayResult.Applied, replay(TaskActionType.GIVE_BACK, "bob"))
    assertEquals(given, snapshot())
    assertRefused(replay(TaskActionType.GIVE_BACK, "bob", taskId = "missing"))
  }

  /**
   * Breaks if marking done is not written on the latest task, is written for a user no longer
   * assigned, no longer allowed or no longer a member, or is refused for a task already done.
   */
  @Test
  fun markDone_isWrittenOnlyWhileStillAllowed() = runTest {
    val before = snapshot()
    assertRefused(replay(TaskActionType.MARK_DONE, "bob"))
    assertRefused(replay(TaskActionType.MARK_DONE, "dave"))
    assertEquals(before, snapshot())

    replay(TaskActionType.TAKE, "bob")
    events.editEvent("e1", events.getEvent("e1").setRole("alice", "bob", Role.VISITOR))
    assertRefused(replay(TaskActionType.MARK_DONE, "bob"))
    assertTrue(!tasks.getTask("t1").completed)

    events.editEvent("e1", events.getEvent("e1").setRole("alice", "bob", Role.STAFF))
    tasks.editTask("t1", tasks.getTask("t1").copy(description = "Changed by someone else"))
    assertEquals(ReplayResult.Applied, replay(TaskActionType.MARK_DONE, "bob"))
    assertTrue(tasks.getTask("t1").completed)
    assertEquals("Changed by someone else", tasks.getTask("t1").description)

    assertEquals(ReplayResult.Applied, replay(TaskActionType.MARK_DONE, "carla"))
  }

  /**
   * Breaks if a creation is not written in the task, its event, its owner and its assignees, or if
   * a creation the server already has is refused or written again.
   */
  @Test
  fun create_isWrittenOnce() = runTest {
    assertEquals(ReplayResult.Applied, replay(TaskActionType.CREATE, "alice", taskId = "t2"))

    assertEquals(t2, tasks.getTask("t2"))
    assertTrue(events.getEvent("e1").tasks.any { it.taskId == "t2" })
    assertEquals(listOf("t1", "t2"), users.getUser("alice").tasksAssigned)
    assertEquals(listOf("t2"), users.getUser("bob").tasksAssigned)

    val created = snapshot()
    assertEquals(ReplayResult.Applied, replay(TaskActionType.CREATE, "alice", taskId = "t2"))
    assertEquals(created, snapshot())
  }

  /**
   * Breaks if a creation is written while the role of the user no longer allows it or they left the
   * event, or if its event was deleted.
   */
  @Test
  fun create_noLongerPossible_isRefusedWithoutWriting() = runTest {
    val before = snapshot()
    assertRefused(replay(TaskActionType.CREATE, "bob", taskId = "t2"))
    assertRefused(replay(TaskActionType.CREATE, "dave", taskId = "t2"))
    assertEquals(before, snapshot())

    events.deleteEvent("e1")
    assertRefused(replay(TaskActionType.CREATE, "alice", taskId = "t2"))
  }

  /**
   * Breaks if a task created is written while one of its assignees left the event or can no longer
   * hold tasks.
   */
  @Test
  fun create_withAnAssigneeNoLongerAble_isRefusedWithoutWriting() = runTest {
    events.editEvent("e1", events.getEvent("e1").setRole("alice", "bob", Role.VISITOR))
    val before = snapshot()

    assertRefused(replay(TaskActionType.CREATE, "alice", taskId = "t2"))
    assertEquals(before, snapshot())

    events.editEvent(
        "e1",
        events.getEvent("e1").let { e ->
          e.copy(members = e.members.filterNot { it.uid == "bob" }, roles = e.roles - "bob")
        },
    )
    assertRefused(replay(TaskActionType.CREATE, "alice", taskId = "t2"))
    assertTrue(tasks.getAllTasks("e1").none { it.taskId == "t2" })
  }

  /** Breaks if an action that cannot be read stops the sync instead of being refused. */
  @Test
  fun anUnreadableAction_isRefused() = runTest {
    val change = TaskAction(TaskActionType.TAKE, "t1", "bob").toPendingChange()
    val before = snapshot()

    assertRefused(replayer().replay(change.copy(data = change.data + ("type" to "FLY"))))
    assertRefused(replayer().replay(change.copy(data = change.data - "userId")))
    assertEquals(before, snapshot())
  }

  /**
   * Breaks if an action sent while the server is out of reach is refused, and so lost, instead of
   * being sent again later; or if a failure that never goes through is not refused.
   */
  @Test
  fun aFirestoreFailure_isRetriedOnlyWhenTheServerIsOutOfReach() = runTest {
    val failing = mockk<TasksRepository>()
    val down = DataRepositoryLocal(mockk(), failing, events, users)
    for (code in listOf(Code.UNAVAILABLE, Code.DEADLINE_EXCEEDED, Code.ABORTED)) {
      val error = FirebaseFirestoreException("Down", code)
      coEvery { failing.getTask("t1") } throws error
      try {
        replayer(down).replay(TaskAction(TaskActionType.TAKE, "t1", "bob").toPendingChange())
        fail("Expected $code to be thrown")
      } catch (e: FirebaseFirestoreException) {
        assertSame(error, e)
      }
    }

    coEvery { failing.getTask("t1") } throws
        FirebaseFirestoreException("No", Code.PERMISSION_DENIED)
    assertRefused(
        replayer(down).replay(TaskAction(TaskActionType.TAKE, "t1", "bob").toPendingChange())
    )
  }

  /** Breaks if an action written in part is sent again, which could do it twice. */
  @Test
  fun anActionWrittenInPart_isRefused() = runTest {
    val broken = mockk<DataRepository>(relaxed = true)
    coEvery { broken.tasksRepository } returns tasks
    coEvery { broken.eventsRepository } returns events
    coEvery { broken.joinTask("t1", "bob") } throws DataInconsistencyException("Half written")

    assertRefused(
        replayer(broken).replay(TaskAction(TaskActionType.TAKE, "t1", "bob").toPendingChange())
    )
  }

  /**
   * Breaks if the task, its event and the users of an action written are not read back, so that the
   * phone keeps them as written; or if they are read back after a refusal.
   */
  @Test
  fun anActionWritten_readsItsDataBack() = runTest {
    val reading = mockk<DataRepository>(relaxed = true)
    val task = t1.copy(assignees = listOf(bob))
    coEvery { reading.tasksRepository.getTask("t1") } returns task
    coEvery { reading.eventsRepository.getEvent("e1") } returns e1

    assertEquals(
        ReplayResult.Applied,
        replayer(reading).replay(TaskAction(TaskActionType.TAKE, "t1", "bob").toPendingChange()),
    )
    coVerify(exactly = 1) { reading.eventsRepository.getEvent("e1") }
    coVerify(exactly = 1) { reading.usersRepository.getListUsers(listOf("bob", "alice")) }

    coEvery { reading.tasksRepository.getTask("t1") } returns t1
    coEvery { reading.eventsRepository.getEvent("e1") } returns e1
    assertRefused(
        replayer(reading).replay(TaskAction(TaskActionType.TAKE, "t1", "carla").toPendingChange())
    )
    coVerify(exactly = 1) { reading.usersRepository.getListUsers(any()) }
  }

  /**
   * Breaks if an action written counts as not written when its data cannot be read back, or if a
   * sync stopped while it reads them back goes on.
   */
  @Test
  fun aFailedReadBack_keepsTheActionWritten() = runTest {
    val reading = mockk<DataRepository>(relaxed = true)
    coEvery { reading.tasksRepository.getTask("t1") } returns t1.copy(assignees = listOf(bob))
    coEvery { reading.eventsRepository.getEvent("e1") } returns e1
    coEvery { reading.usersRepository.getListUsers(any()) } throws
        FirebaseFirestoreException("Down", Code.UNAVAILABLE)
    val action = TaskAction(TaskActionType.TAKE, "t1", "bob").toPendingChange()

    assertEquals(ReplayResult.Applied, replayer(reading).replay(action))

    coEvery { reading.usersRepository.getListUsers(any()) } throws CancellationException("Stopped")
    try {
      replayer(reading).replay(action)
      fail("Expected the replay to stop")
    } catch (_: CancellationException) {}
  }
}
