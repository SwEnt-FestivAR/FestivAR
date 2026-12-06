// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.task

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class TaskNavGraphHelperTest {
  /** Breaks if requireTaskId changes the id of the task that a route carries. */
  @Test
  fun requireTaskIdReturnsTheId() {
    assertEquals("t1", requireTaskId("t1"))
  }

  /** Breaks if requireTaskId accepts a route without a task id, or loses what it says. */
  @Test
  fun requireTaskIdRejectsAMissingId() {
    val error = assertThrows(IllegalArgumentException::class.java) { requireTaskId(null) }

    assertEquals("taskId argument is required", error.message)
  }

  /** Breaks if requireTaskId accepts a blank id, with which the map would load no task. */
  @Test
  fun requireTaskIdRejectsABlankId() {
    val error = assertThrows(IllegalArgumentException::class.java) { requireTaskId("   ") }

    assertEquals("taskId must not be blank", error.message)
  }
}
