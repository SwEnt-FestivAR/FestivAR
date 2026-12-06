// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.navigation.task

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class TaskDetailsRouteTest {
  /** Breaks if the task details route accepts a missing task id. */
  @Test
  fun missingTaskIdIsRejected() {
    assertThrows(IllegalArgumentException::class.java) { requireTaskDetailsId(null) }
  }

  /** Breaks if the task details route accepts a blank task id. */
  @Test
  fun blankTaskIdIsRejected() {
    assertThrows(IllegalArgumentException::class.java) { requireTaskDetailsId("  ") }
  }

  /** Breaks if the task details route changes a valid task id. */
  @Test
  fun validTaskIdIsReturnedUnchanged() {
    assertEquals("task-1", requireTaskDetailsId("task-1"))
  }
}
