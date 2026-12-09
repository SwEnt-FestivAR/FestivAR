// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.task.create

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.ui.task.TaskFormTags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Runs the Create task screen for a staff member, whose role cannot create a task. Which roles can
 * create one is tested in `CreateTaskViewModelTest`; this test checks that the screen sends the
 * user back.
 */
@RunWith(AndroidJUnit4::class)
class CreateTaskWithoutPermissionTest : CreateTaskTest() {
  @get:Rule val composeTestRule = createComposeRule()

  override val userId: String = STAFF_ID

  @Before
  override fun setUp() {
    super.setUp()
    composeTestRule.showCreateTaskScreen()
  }

  /**
   * Breaks if a user whose role cannot create a task stays on the screen, or is asked to discard
   * the form instead of being sent back at once.
   */
  @Test
  fun aStaffMemberIsSentBackWithoutTheDiscardDialog() {
    composeTestRule.waitUntil(UI_WAIT_TIMEOUT) { backCount > 0 }

    assertEquals(1, backCount)
    assertEquals(0, createdCount)
    assertTrue(savedTasks().isEmpty())
    composeTestRule.onNodeWithTag(TaskFormTags.DISCARD_DIALOG).assertDoesNotExist()
  }
}
