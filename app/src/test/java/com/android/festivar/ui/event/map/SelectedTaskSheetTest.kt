// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event.map

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.task.Task
import com.android.festivar.ui.components.layout.FestivarSheetTestTags
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The task sheet of a selected pin. Its rows have their own tests in [TaskSheetTest]. */
@RunWith(AndroidJUnit4::class)
class SelectedTaskSheetTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val opened = mutableListOf<String>()

  private fun show(count: Int) {
    val tasks =
        List(count) { Task(taskId = "$it", eventId = "event", title = "Task", ownerId = "owner") }
    composeTestRule.setContent { SelectedTaskSheet(tasks, onOpenTask = opened::add) }
  }

  /** Breaks if the heading of one task is not "1 task here". */
  @Test
  fun oneTask_hasASingularHeading() {
    show(1)

    composeTestRule.onNodeWithTag(FestivarSheetTestTags.TITLE).assertTextEquals("1 task here")
  }

  /** Breaks if the heading does not give the number of tasks of a grouped pin. */
  @Test
  fun severalTasks_areCountedInTheHeading() {
    show(3)

    composeTestRule.onNodeWithTag(FestivarSheetTestTags.TITLE).assertTextEquals("3 tasks here")
  }

  /** Breaks if "Open" does not report the task of its row. */
  @Test
  fun open_reportsTheTaskOfItsRow() {
    show(1)

    composeTestRule.onNodeWithTag(TaskSheetTestTags.OPEN_TASK).performClick()

    assertEquals(listOf("0"), opened)
  }
}
