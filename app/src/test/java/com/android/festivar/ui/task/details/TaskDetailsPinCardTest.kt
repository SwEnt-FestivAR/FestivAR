// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.task.details

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.model.task.Task
import com.android.festivar.ui.components.map.MapCardTestTags
import com.android.festivar.ui.components.states.EmptyStateCardTestTags
import com.android.festivar.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The invitation to place a task which is not on the map yet, on Robolectric. */
@RunWith(AndroidJUnit4::class)
class TaskDetailsPinCardTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val task = Task("t1", "e1", "Run power to stage", ownerId = "owner-1")

  private val pinned = mutableListOf<String>()

  private fun show(canEdit: Boolean, task: Task = this.task) {
    val state =
        TaskDetailsUiState(
            "u1",
            task,
            isLoading = false,
            permissions = TaskDetailsPermissions(editPermission = canEdit),
        )
    composeTestRule.setContent {
      AppTheme { TaskDetailsContent(state, onPinLocation = { pinned += it }) }
    }
  }

  private fun card() = composeTestRule.onNodeWithTag(EmptyStateCardTestTags.CARD)

  /** Breaks if someone who may edit a task without a location is not invited to place it. */
  @Test
  fun invitation_isShownToAnEditorOfATaskWithoutLocation() {
    show(canEdit = true)

    card().performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag(MapCardTestTags.CARD).assertDoesNotExist()
  }

  /** Breaks if "Pin it" does not ask, once, to place that task. */
  @Test
  fun pinIt_asksToPlaceTheTask() {
    show(canEdit = true)

    composeTestRule.onNodeWithTag(EmptyStateCardTestTags.ACTION).performScrollTo().performClick()

    assertEquals(listOf("t1"), pinned)
  }

  /** Breaks if someone who may not edit the task is invited to place it, or sees a map card. */
  @Test
  fun invitation_isHiddenFromSomeoneWhoMayNotEdit() {
    show(canEdit = false)

    card().assertDoesNotExist()
    composeTestRule.onNodeWithTag(MapCardTestTags.CARD).assertDoesNotExist()
  }

  /** Breaks if a task already on the map still shows the invitation. */
  @Test
  fun invitation_isHiddenWhenTheTaskHasALocation() {
    show(canEdit = true, task = task.copy(location = Location("Stage", GeoPosition(46.52, 6.56))))

    card().assertDoesNotExist()
  }

  /** Breaks if the preview of a task without a location fails to compose or loses the card. */
  @Test
  fun preview_showsTheInvitation() {
    composeTestRule.setContent { TaskDetailsNoLocationPreview() }

    card().performScrollTo().assertIsDisplayed()
  }
}
