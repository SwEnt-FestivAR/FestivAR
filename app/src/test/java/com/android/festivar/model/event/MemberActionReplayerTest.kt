// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.event

import com.android.festivar.model.datarepository.DataRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.offline.ReplayResult
import com.android.festivar.model.task.Task
import com.android.festivar.model.task.TasksRepositoryLocal
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepositoryLocal
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.spyk
import java.time.ZonedDateTime
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The rules of [MemberActionReplayer], on data kept in memory as the server holds it.
 *
 * Every test starts from `e1`, owned by alice, where carla is an admin and bob is staff, and its
 * task `t1`, owned by alice and held by bob.
 */
class MemberActionReplayerTest {
  private val start = ZonedDateTime.parse("2026-07-01T14:00:00+02:00")

  private val alice = User("alice", joinedEvents = listOf("e1"))
  private val bob = User("bob", joinedEvents = listOf("e1"), tasksAssigned = listOf("t1"))
  private val carla = User("carla", joinedEvents = listOf("e1"))

  private val t1 =
      Task(
          taskId = "t1",
          eventId = "e1",
          title = "Stage",
          maxAssign = 2,
          assignees = listOf(bob),
          ownerId = "alice",
      )

  private val e1 =
      Event(
          eventId = "e1",
          ownerId = "alice",
          title = "Summer festival",
          members = listOf(alice, bob, carla),
          roles = mapOf("alice" to Role.OWNER, "bob" to Role.STAFF, "carla" to Role.ADMIN),
          tasks = listOf(t1),
          startDate = start,
          endDate = start.plusHours(10),
      )

  private lateinit var tasks: TasksRepositoryLocal
  private lateinit var events: EventsRepositoryLocal
  private lateinit var users: UsersRepositoryLocal
  private lateinit var data: DataRepository

  @Before
  fun setUp() {
    tasks = TasksRepositoryLocal()
    events = EventsRepositoryLocal(listOf(e1))
    users = UsersRepositoryLocal(listOf(alice, bob, carla))
    runBlocking { tasks.addTask(t1) }
    data = DataRepositoryLocal(mockk(), tasks, events, users)
  }

  private val kick = MemberAction(MemberActionType.KICK, "e1", "carla", "bob")

  private fun changeRole(role: Role) =
      MemberAction(MemberActionType.CHANGE_ROLE, "e1", "carla", "bob", role)

  private suspend fun replay(action: MemberAction, on: DataRepository = data) =
      MemberActionReplayer(on).replay(action.toPendingChange())

  /** Everything stored, to check that nothing was written. */
  private suspend fun snapshot() =
      Triple(
          events.getEvent("e1"),
          tasks.getAllTasks("e1").toSet(),
          users.getListUsers(listOf("alice", "bob", "carla")),
      )

  /** Gives [role] to carla on the server, as if it changed while the phone was offline. */
  private suspend fun carlaBecomes(role: Role) {
    events.editEvent("e1", e1.copy(roles = e1.roles + ("carla" to role)))
  }

  private fun assertRefused(result: ReplayResult) =
      assertTrue("Expected a refusal but got $result", result is ReplayResult.Refused)

  /**
   * Breaks if a kick still possible is not written in the event, the tasks and the user, as a kick
   * made online is.
   */
  @Test
  fun kick_stillPossible_isWrittenEverywhere() = runTest {
    assertEquals(ReplayResult.Applied, replay(kick))

    assertTrue("bob" !in events.getEvent("e1").roles)
    assertEquals(emptyList<User>(), tasks.getTask("t1").assignees)
    assertEquals(User("bob"), users.getUser("bob"))
  }

  /** Breaks if a kick of a member who already left is written again or refused. */
  @Test
  fun kick_ofAMemberWhoAlreadyLeft_countsAsWrittenWithoutWriting() = runTest {
    data.quitEvent("e1", "bob")
    val before = snapshot()

    assertEquals(ReplayResult.Applied, replay(kick))
    assertEquals(before, snapshot())
  }

  /**
   * Breaks if a kick is written while the member who acts lost the right to kick, no longer
   * dominates the member, left the event, or the event was deleted.
   */
  @Test
  fun kick_noLongerPossible_isRefusedWithoutWriting() = runTest {
    val before = snapshot()

    carlaBecomes(Role.STAFF_MANAGER)
    assertRefused(replay(kick))
    events.editEvent("e1", e1.copy(roles = e1.roles + ("bob" to Role.ADMIN)))
    assertRefused(replay(kick))
    events.editEvent("e1", e1.removeMember("carla"))
    assertRefused(replay(kick))
    events.editEvent("e1", e1)
    assertEquals(before, snapshot())

    assertRefused(replay(kick.copy(eventId = "missing")))
  }

  /**
   * Breaks if a change of role still possible is not written, or one to a role that cannot hold
   * tasks does not take the member off their tasks, in the event, the tasks and the user.
   */
  @Test
  fun changeRole_stillPossible_isWritten() = runTest {
    assertEquals(ReplayResult.Applied, replay(changeRole(Role.TEAM_LEAD)))
    assertEquals(Role.TEAM_LEAD, events.getEvent("e1").roles["bob"])
    assertEquals(listOf(bob), tasks.getTask("t1").assignees)

    assertEquals(ReplayResult.Applied, replay(changeRole(Role.VISITOR)))
    assertEquals(Role.VISITOR, events.getEvent("e1").roles["bob"])
    assertEquals(emptyList<User>(), tasks.getTask("t1").assignees)
    assertEquals(emptyList<String>(), users.getUser("bob").tasksAssigned)
  }

  /** Breaks if a member given the role they already have is written again or refused. */
  @Test
  fun changeRole_toTheRoleTheyHave_countsAsWrittenWithoutWriting() = runTest {
    val spied = spyk(events)

    val result =
        replay(changeRole(Role.STAFF), on = DataRepositoryLocal(mockk(), tasks, spied, users))

    assertEquals(ReplayResult.Applied, result)
    coVerify(exactly = 0) { spied.editEvent(any(), any()) }
  }

  /**
   * Breaks if a change of role is written while the member left, the member who acts left or lost
   * the right to give it, or the event was deleted.
   */
  @Test
  fun changeRole_noLongerPossible_isRefusedWithoutWriting() = runTest {
    val before = snapshot()

    // A staff manager cannot give the role they have.
    carlaBecomes(Role.STAFF_MANAGER)
    assertRefused(replay(changeRole(Role.STAFF_MANAGER)))
    carlaBecomes(Role.STAFF)
    assertRefused(replay(changeRole(Role.VISITOR)))
    events.editEvent("e1", e1.removeMember("carla"))
    assertRefused(replay(changeRole(Role.VISITOR)))
    events.editEvent("e1", e1.removeMember("bob"))
    assertRefused(replay(changeRole(Role.VISITOR)))
    events.editEvent("e1", e1)
    assertEquals(before, snapshot())

    assertRefused(replay(changeRole(Role.VISITOR).copy(eventId = "missing")))
  }

  /** Breaks if an action that cannot be read stops the sync instead of being refused. */
  @Test
  fun anUnreadableAction_isRefused() = runTest {
    val change = changeRole(Role.VISITOR).toPendingChange()
    val before = snapshot()

    assertRefused(MemberActionReplayer(data).replay(change.copy(data = change.data - "actorId")))
    assertRefused(
        MemberActionReplayer(data).replay(change.copy(data = change.data + ("role" to "KING")))
    )
    assertEquals(before, snapshot())
  }

  /**
   * Breaks if the event and the member of an action written are not read back, so that the phone
   * keeps them as written; or if they are read back after a refusal.
   */
  @Test
  fun anActionWritten_readsItsDataBack() = runTest {
    val reading = mockk<DataRepository>(relaxed = true)
    coEvery { reading.eventsRepository.getEvent("e1") } returns e1

    assertEquals(ReplayResult.Applied, replay(kick, on = reading))
    coVerify(exactly = 1) { reading.kickMember("e1", "carla", "bob") }
    coVerify(exactly = 2) { reading.eventsRepository.getEvent("e1") }
    coVerify(exactly = 1) { reading.usersRepository.getUser("bob") }

    // The data repository refuses a kick the member who acts is not allowed to do.
    coEvery { reading.kickMember("e1", "bob", "carla") } throws
        IllegalArgumentException("This member cannot kick this user.")
    assertRefused(replay(MemberAction(MemberActionType.KICK, "e1", "bob", "carla"), on = reading))
    coVerify(exactly = 1) { reading.usersRepository.getUser(any()) }
  }
}
