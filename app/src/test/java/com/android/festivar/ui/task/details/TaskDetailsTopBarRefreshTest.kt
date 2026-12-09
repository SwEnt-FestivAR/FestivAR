// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.task.details

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.task.Task
import com.android.festivar.model.user.User
import com.android.festivar.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/** The top bar of [TaskDetailsContent] while a shown task reloads or saves, on Robolectric. */
@RunWith(AndroidJUnit4::class)
class TaskDetailsTopBarRefreshTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val sami = User("u1", "Sami", "Kabbaj")

  private val task = Task("t1", "e1", "Run power to stage", ownerId = "owner-1")

  private val editor =
      TaskDetailsPermissions(
          takePermission = true,
          editPermission = true,
          deletePermission = true,
      )

  private val longTitle = "Festival of the very long and winding event titles ".repeat(4)

  private fun state(
      isLoading: Boolean = false,
      isUpdating: Boolean = false,
      permissions: TaskDetailsPermissions = editor,
  ) =
      TaskDetailsUiState(
          sami.uid,
          task,
          isLoading,
          isUpdating,
          eventTitle = longTitle,
          permissions = permissions,
      )

  private fun show(state: MutableState<TaskDetailsUiState>) {
    composeTestRule.setContent { AppTheme { TaskDetailsContent(state.value) } }
    composeTestRule.waitForIdle()
  }

  private fun menu() = composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.MORE_ACTIONS_BUTTON)

  /** Breaks if reloading a task already shown removes the menu from the top bar. */
  @Test
  fun menuStaysInTheBarWhileTheTaskReloads() {
    show(mutableStateOf(state(isLoading = true)))
    menu().assertIsDisplayed()
  }

  /** Breaks if saving an action removes the menu from the top bar. */
  @Test
  fun menuStaysInTheBarWhileAnActionIsSaved() {
    show(mutableStateOf(state(isUpdating = true)))
    menu().assertIsDisplayed()
  }

  /**
   * Breaks if the menu can be opened during a reload, when the ViewModel would ignore a deletion.
   */
  @Test
  fun menuIsDisabledWhileTheTaskReloads() {
    show(mutableStateOf(state(isLoading = true)))
    menu().assertIsNotEnabled()
  }

  /** Breaks if the menu can be opened while an action is being saved. */
  @Test
  fun menuIsDisabledWhileAnActionIsSaved() {
    show(mutableStateOf(state(isUpdating = true)))
    menu().assertIsNotEnabled()
  }

  /** Breaks if the screen leaves the menu disabled once the task is loaded. */
  @Test
  fun menuIsEnabledWhenNothingLoadsOrSaves() {
    show(mutableStateOf(state()))
    menu().assertIsEnabled()
    menu().performClick()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.EDIT_MENU_ITEM).assertIsDisplayed()
  }

  /**
   * Breaks if a reload changes the room the top bar gives to a long event title, so that the title
   * moves.
   */
  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE) // Measures the real text, so that the title wraps.
  fun longEventTitleKeepsItsPlaceWhileTheTaskReloads() {
    val state = mutableStateOf(state())
    show(state)
    val title = composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.EVENT_TITLE)
    val idle = title.getUnclippedBoundsInRoot()

    // Guard: without the menu the title takes its room, so the comparisons below can fail.
    state.value = state(permissions = TaskDetailsPermissions())
    composeTestRule.waitForIdle()
    val withoutMenu = title.getUnclippedBoundsInRoot()
    assertNotEquals("the title must use the room of a missing menu", idle, withoutMenu)

    state.value = state()
    composeTestRule.waitForIdle()
    assertEquals("title bounds back to idle", idle, title.getUnclippedBoundsInRoot())

    state.value = state(isLoading = true)
    composeTestRule.waitForIdle()
    val loading = title.getUnclippedBoundsInRoot()
    assertEquals("title bounds while loading", idle, loading)

    state.value = state()
    composeTestRule.waitForIdle()
    assertEquals("title bounds after the reload", idle, title.getUnclippedBoundsInRoot())
  }
}
