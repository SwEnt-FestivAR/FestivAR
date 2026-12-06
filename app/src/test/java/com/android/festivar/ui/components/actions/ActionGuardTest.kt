// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.ui.components.actions

import org.junit.Assert.assertEquals
import org.junit.Test

class ActionGuardTest {
  /** Breaks if repeated calls run an action more than once before the guard resets. */
  @Test
  fun repeatedCallRunsActionOnce() {
    val guard = ActionGuard()
    var count = 0

    guard.run { count++ }
    guard.run { count++ }
    assertEquals(1, count)

    guard.reset()
    guard.run { count++ }
    assertEquals(2, count)
  }
}
