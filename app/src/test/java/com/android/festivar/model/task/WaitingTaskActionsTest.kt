// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.task

import com.android.festivar.model.offline.PendingChange
import com.android.festivar.model.offline.PendingChangeKind
import com.android.festivar.model.offline.PendingChangesStore
import com.android.festivar.model.user.User
import java.time.ZonedDateTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Under Robolectric, since the store turns the changes into the JSON of Android. */
@RunWith(RobolectricTestRunner::class)
class WaitingTaskActionsTest {
  private val alice = User("alice")
  private val bob = User("bob")
  private val takenAt = ZonedDateTime.parse("2026-07-01T10:00:00+02:00")

  private val task =
      Task(
          taskId = "t1",
          eventId = "e1",
          title = "Set up the stage",
          maxAssign = 2,
          assignees = listOf(bob),
          takenAt = mapOf("bob" to takenAt),
          ownerId = "alice",
      )

  private fun action(type: TaskActionType, taskId: String = "t1", userId: String = "alice") =
      TaskAction(type, taskId, userId)

  private suspend fun Task.with(vararg actions: TaskAction) =
      withTaskActions(actions.toList()) { uid -> User(uid) }

  /** Breaks if a waiting take, give back or mark done is not shown on its task. */
  @Test
  fun eachAction_isShownOnItsTask() = runTest {
    assertEquals(
        task.copy(assignees = listOf(bob, alice)),
        task.with(action(TaskActionType.TAKE)),
    )
    assertEquals(
        task.copy(assignees = emptyList(), takenAt = emptyMap()),
        task.with(action(TaskActionType.GIVE_BACK, userId = "bob")),
    )
    assertEquals(task.copy(completed = true), task.with(action(TaskActionType.MARK_DONE)))
  }

  /** Breaks if the actions are not shown in the order they were made. */
  @Test
  fun theActions_areShownInOrder() = runTest {
    val takenThenGivenBack =
        task.with(action(TaskActionType.TAKE), action(TaskActionType.GIVE_BACK))
    val givenBackThenTaken =
        task.with(action(TaskActionType.GIVE_BACK), action(TaskActionType.TAKE))

    assertEquals(task, takenThenGivenBack)
    assertEquals(listOf(bob, alice), givenBackThenTaken.assignees)
  }

  /**
   * Breaks if an action on another task, a creation, or a take that no longer fits changes the
   * task, or makes it invalid.
   */
  @Test
  fun anActionThatDoesNotApply_leavesTheTask() = runTest {
    val full = task.copy(maxAssign = 1)

    assertEquals(task, task.with(action(TaskActionType.TAKE, taskId = "t2")))
    assertEquals(task, task.with(action(TaskActionType.TAKE, userId = "bob")))
    assertEquals(full, full.with(action(TaskActionType.TAKE)))
    assertEquals(
        task,
        task.with(TaskAction(TaskActionType.CREATE, "t1", "alice", task.toStoredData())),
    )
  }

  /**
   * Breaks if the tasks of a user do not list a task they take or create, or still list one they
   * give back, or if the actions of others change them.
   */
  @Test
  fun aUser_listsTheTasksTheirActionsLeaveThem() {
    val user = User("alice", tasksAssigned = listOf("t1"))
    val creation =
        TaskAction(
            TaskActionType.CREATE,
            "t3",
            "bob",
            task
                .copy(taskId = "t3", assignees = listOf(alice), takenAt = emptyMap())
                .toStoredData(),
        )

    val updated =
        user.withTaskActions(
            listOf(
                action(TaskActionType.GIVE_BACK, taskId = "t1"),
                action(TaskActionType.TAKE, taskId = "t2"),
                action(TaskActionType.TAKE, taskId = "t2"),
                action(TaskActionType.MARK_DONE, taskId = "t2"),
                creation,
                action(TaskActionType.TAKE, taskId = "t4", userId = "bob"),
            )
        )

    assertEquals(listOf("t2", "t3"), updated.tasksAssigned)
    assertEquals(listOf("t3"), User("bob").withTaskActions(listOf(creation)).tasksAssigned)
    assertSame(user, user.withTaskActions(listOf(action(TaskActionType.TAKE, userId = "bob"))))
  }

  /** Breaks if the waiting actions miss one, or hold a change that is not an action. */
  @Test
  fun waitingTaskActions_areTheActionsOfTheStoreInOrder() = runTest {
    val store = PendingChangesStore()
    val take = action(TaskActionType.TAKE)
    val done = action(TaskActionType.MARK_DONE)
    store.add(take.toPendingChange())
    store.add(
        PendingChange(
            "c1",
            TASK_COLLECTION_PATH,
            "t1",
            PendingChangeKind.EDIT,
            data = mapOf("title" to "Edited"),
        )
    )
    store.add(done.toPendingChange())

    assertEquals(listOf(take, done), store.waitingTaskActions())
  }
}
