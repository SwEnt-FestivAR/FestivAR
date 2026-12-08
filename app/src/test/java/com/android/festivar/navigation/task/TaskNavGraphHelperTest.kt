// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.task

import android.os.Bundle
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TaskNavGraphHelperTest {
  private fun argumentsWithTaskId(taskId: String) = Bundle().apply { putString("taskId", taskId) }

  private fun errorFor(arguments: Bundle?) =
      assertThrows(IllegalArgumentException::class.java) { requireTaskId(arguments) }.message

  /** Breaks if requireTaskId changes the id of the task that a route carries. */
  @Test
  fun requireTaskIdReturnsTheId() {
    assertEquals("t1", requireTaskId(argumentsWithTaskId("t1")))
  }

  /** Breaks if requireTaskId crashes without saying why on a route that has no arguments. */
  @Test
  fun requireTaskIdRejectsMissingArguments() {
    assertEquals("taskId argument is required", errorFor(null))
  }

  /** Breaks if requireTaskId accepts arguments without a task id, or loses what it says. */
  @Test
  fun requireTaskIdRejectsAMissingId() {
    assertEquals("taskId argument is required", errorFor(Bundle()))
  }

  /** Breaks if requireTaskId accepts a blank id, with which the screen would load no task. */
  @Test
  fun requireTaskIdRejectsABlankId() {
    assertEquals("taskId must not be blank", errorFor(argumentsWithTaskId("   ")))
  }
}
