// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.task

import com.android.festivar.model.task.Task

/** Whether the user [userId] is assigned to this task. */
fun Task.isAssignedTo(userId: String): Boolean = assignees.any { it.uid == userId }

/** Whether no place is left on this task. */
val Task.isFull: Boolean
  get() = assignees.size >= maxAssign

/**
 * Whether this task can still be taken: it is neither completed nor full. It is the one rule of the
 * "Open" chips.
 */
val Task.isOpen: Boolean
  get() = !completed && !isFull
