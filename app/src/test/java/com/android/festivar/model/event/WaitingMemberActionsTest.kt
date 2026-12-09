// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.event

import com.android.festivar.model.event.role.Role
import com.android.festivar.model.offline.PendingChange
import com.android.festivar.model.offline.PendingChangeKind
import com.android.festivar.model.offline.PendingChangesStore
import com.android.festivar.model.task.TASK_COLLECTION_PATH
import com.android.festivar.model.task.Task
import com.android.festivar.model.task.TaskAction
import com.android.festivar.model.task.TaskActionType
import com.android.festivar.model.user.User
import java.time.ZonedDateTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Under Robolectric, since the store turns the changes into the JSON of Android.
 *
 * `e1` is owned by alice, with bob and carol as staff. Its task `t1` is held by bob, with no place
 * left.
 */
@RunWith(RobolectricTestRunner::class)
class WaitingMemberActionsTest {
  private val start = ZonedDateTime.parse("2026-07-01T14:00:00+02:00")
  private val alice = User("alice")
  private val bob = User("bob")
  private val carol = User("carol")

  private val e1 =
      Event(
          eventId = "e1",
          ownerId = "alice",
          title = "Summer festival",
          members = listOf(alice, bob, carol),
          roles = mapOf("alice" to Role.OWNER, "bob" to Role.STAFF, "carol" to Role.STAFF),
          startDate = start,
          endDate = start.plusHours(10),
      )

  private val t1 =
      Task(
          taskId = "t1",
          eventId = "e1",
          title = "Set up the stage",
          maxAssign = 1,
          assignees = listOf(bob),
          takenAt = mapOf("bob" to start),
          ownerId = "alice",
      )

  private fun kick(userId: String = "bob", eventId: String = "e1") =
      MemberAction(MemberActionType.KICK, eventId, "alice", userId)

  private fun changeRole(role: Role, userId: String = "bob", eventId: String = "e1") =
      MemberAction(MemberActionType.CHANGE_ROLE, eventId, "alice", userId, role)

  /** Breaks if a waiting kick or change of role is not shown on its event. */
  @Test
  fun eachAction_isShownOnItsEvent() {
    assertEquals(e1.removeMember("bob"), e1.withMemberActions(listOf(kick())))
    assertEquals(
        e1.copy(roles = e1.roles + ("carol" to Role.TEAM_LEAD)),
        e1.withMemberActions(listOf(changeRole(Role.TEAM_LEAD, userId = "carol"))),
    )
  }

  /**
   * Breaks if an action of another event is shown, or one that no longer fits makes the event
   * unreadable instead of being left out: a member who already left, or the owner.
   */
  @Test
  fun anActionThatDoesNotFit_isNotShown() {
    val actions =
        listOf(
            kick(eventId = "e2"),
            changeRole(Role.VISITOR, eventId = "e2"),
            kick(userId = "dave"),
            changeRole(Role.STAFF, userId = "dave"),
            kick(userId = "alice"),
            changeRole(Role.STAFF, userId = "alice"),
        )

    assertSame(e1, e1.withMemberActions(actions))
  }

  /** Breaks if the actions on members are not shown in the order they were made. */
  @Test
  fun theActions_areShownInOrder() {
    val kicked = e1.removeMember("bob")

    assertEquals(kicked, e1.withMemberActions(listOf(changeRole(Role.TEAM_LEAD), kick())))
    assertEquals(kicked, e1.withMemberActions(listOf(kick(), changeRole(Role.TEAM_LEAD))))
  }

  /**
   * Breaks if a member kicked out or given a role that cannot hold tasks is still shown on a task,
   * with when they took it.
   */
  @Test
  fun aMemberLeavingTheTasks_isNoLongerOnTheTask() {
    val without = t1.copy(assignees = emptyList(), takenAt = emptyMap())

    assertEquals(without, t1.withMemberActions(listOf(kick())))
    assertEquals(without, t1.withMemberActions(listOf(changeRole(Role.VISITOR))))
  }

  /**
   * Breaks if a task loses a member given a role that still holds tasks, one kicked out of another
   * event, or one who does not hold it.
   */
  @Test
  fun aMemberWhoKeepsTheTask_staysOnIt() {
    val actions = listOf(changeRole(Role.TEAM_LEAD), kick(eventId = "e2"), kick(userId = "carol"))

    assertSame(t1, t1.withMemberActions(actions))
  }

  /**
   * Breaks if the actions on tasks and on members are not shown in the order they were made: a take
   * made after a kick that freed the place is shown, one made before it is not, as it is refused. A
   * change that is not an action is left out.
   */
  @Test
  fun withWaitingActions_showsTheTaskAndMemberActionsInOrder() = runTest {
    val take = TaskAction(TaskActionType.TAKE, "t1", "carol").toPendingChange()
    val edit =
        PendingChange(
            "c1",
            TASK_COLLECTION_PATH,
            "t1",
            PendingChangeKind.EDIT,
            mapOf("title" to "Set up"),
        )

    val kickThenTake = PendingChangesStore()
    kickThenTake.add(kick().toPendingChange())
    kickThenTake.add(take)
    kickThenTake.add(edit)
    val takeThenKick = PendingChangesStore()
    takeThenKick.add(take)
    takeThenKick.add(kick().toPendingChange())

    assertEquals(
        t1.copy(assignees = listOf(carol), takenAt = emptyMap()),
        t1.withWaitingActions(kickThenTake) { uid -> User(uid) },
    )
    assertEquals(
        t1.copy(assignees = emptyList(), takenAt = emptyMap()),
        t1.withWaitingActions(takeThenKick) { uid -> User(uid) },
    )
  }
}
