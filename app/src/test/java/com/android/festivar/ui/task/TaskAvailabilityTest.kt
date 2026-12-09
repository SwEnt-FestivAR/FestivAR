// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.task

import com.android.festivar.model.task.Task
import com.android.festivar.model.user.User
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskAvailabilityTest {
  private val task =
      Task(taskId = "task", eventId = "event", title = "Bar", maxAssign = 2, ownerId = "owner")

  /** Breaks if a task is said to belong to someone who is not among its assignees. */
  @Test
  fun aTaskBelongsToItsAssigneesOnly() {
    val taken = task.copy(assignees = listOf(User("a")))

    assertTrue(taken.isAssignedTo("a"))
    assertFalse(taken.isAssignedTo("owner"))
  }

  /** Breaks if a task is said to be full, or closed, while a place is still free. */
  @Test
  fun aTaskWithAFreePlaceIsOpen() {
    val taken = task.copy(assignees = listOf(User("a")))

    assertFalse(taken.isFull)
    assertTrue(taken.isOpen)
  }

  /** Breaks if a task whose every place is taken can still be taken. */
  @Test
  fun aTaskWithoutAFreePlaceIsNotOpen() {
    val full = task.copy(assignees = listOf(User("a"), User("b")))

    assertTrue(full.isFull)
    assertFalse(full.isOpen)
  }

  /** Breaks if a completed task with a free place can still be taken. */
  @Test
  fun aCompletedTaskIsNotOpen() {
    assertFalse(task.copy(completed = true).isOpen)
  }
}
