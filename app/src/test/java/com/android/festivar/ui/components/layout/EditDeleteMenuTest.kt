// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.layout

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.ui.components.offline.LocalIsOnline
import com.android.festivar.ui.components.offline.OfflineReason
import com.android.festivar.ui.components.offline.OfflineTestTags
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EditDeleteMenuTest {
  @get:Rule val composeTestRule = createComposeRule()

  private var deletes = 0

  /** Shows the menu with the app [online] or not, and opens it. */
  private fun openMenu(online: Boolean, offlineReason: OfflineReason = OfflineReason.DELETE) {
    composeTestRule.setContent {
      CompositionLocalProvider(LocalIsOnline provides online) {
        EditDeleteMenu(
            moreActionsDescription = "More",
            moreActionsTag = MORE,
            editLabel = "Edit",
            editTag = EDIT,
            onEdit = {},
            delete =
                DeleteMenuItem(
                    label = "Delete",
                    testTag = DELETE,
                    offlineReason = offlineReason,
                    onClick = { deletes++ },
                ),
        )
      }
    }
    composeTestRule.onNodeWithTag(MORE).performClick()
  }

  /** Breaks if the delete item can still delete while the app is offline. */
  @Test
  fun offlineTheDeleteItemIsGreyedOutAndDoesNothing() {
    openMenu(online = false)

    composeTestRule.onNodeWithTag(DELETE).assertIsNotEnabled().performClick()

    assertEquals(0, deletes)
  }

  /** Breaks if the greyed out delete item does not say why. */
  @Test
  fun offlineTheDeleteItemSaysWhy() {
    openMenu(online = false)

    composeTestRule
        // The item merges its content: the message is only in the unmerged tree.
        .onNodeWithTag(OfflineTestTags.reason(OfflineReason.DELETE), useUnmergedTree = true)
        .assertIsDisplayed()
  }

  /** Breaks if a red item given its own offline reason still says why a delete is greyed out. */
  @Test
  fun offlineTheRedItemSaysItsOwnReason() {
    openMenu(online = false, offlineReason = OfflineReason.LEAVE)

    composeTestRule
        // The item merges its content: the message is only in the unmerged tree.
        .onNodeWithTag(OfflineTestTags.reason(OfflineReason.LEAVE), useUnmergedTree = true)
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(OfflineTestTags.reason(OfflineReason.DELETE), useUnmergedTree = true)
        .assertDoesNotExist()
  }

  /** Breaks if the delete item no longer deletes while the app is online. */
  @Test
  fun onlineTheDeleteItemDeletes() {
    openMenu(online = true)

    composeTestRule.onNodeWithTag(DELETE).assertIsEnabled().performClick()

    assertEquals(1, deletes)
    composeTestRule
        // The item merges its content: the message is only in the unmerged tree.
        .onNodeWithTag(OfflineTestTags.reason(OfflineReason.DELETE), useUnmergedTree = true)
        .assertDoesNotExist()
  }

  /** Shows the menu, closed, with `enabled` read from the returned state. */
  private fun showMenu(enabled: Boolean): MutableState<Boolean> {
    val enabledState = mutableStateOf(enabled)
    composeTestRule.setContent {
      EditDeleteMenu(
          moreActionsDescription = "More",
          moreActionsTag = MORE,
          editLabel = "Edit",
          editTag = EDIT,
          onEdit = {},
          delete = DeleteMenuItem(label = "Delete", testTag = DELETE, onClick = {}),
          enabled = enabledState.value,
      )
    }
    return enabledState
  }

  /** Breaks if a disabled menu removes its button instead of greying it out. */
  @Test
  fun disabledMenuKeepsItsButton() {
    showMenu(enabled = false)

    composeTestRule.onNodeWithTag(MORE).assertIsDisplayed().assertIsNotEnabled()
  }

  /** Breaks if a disabled menu still opens. */
  @Test
  fun disabledMenuDoesNotOpen() {
    showMenu(enabled = false)

    composeTestRule.onNodeWithTag(MORE).performClick()

    composeTestRule.onNodeWithTag(EDIT).assertDoesNotExist()
  }

  /**
   * Breaks if a menu disabled while open keeps its items usable, or reopens by itself once enabled
   * again.
   */
  @Test
  fun menuDisabledWhileOpenClosesAndStaysClosed() {
    val enabled = showMenu(enabled = true)
    composeTestRule.onNodeWithTag(MORE).performClick()
    composeTestRule.onNodeWithTag(EDIT).assertIsDisplayed()

    enabled.value = false
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(EDIT).assertDoesNotExist()
    composeTestRule.onNodeWithTag(DELETE).assertDoesNotExist()

    enabled.value = true
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(EDIT).assertDoesNotExist()
    composeTestRule.onNodeWithTag(DELETE).assertDoesNotExist()
  }

  private companion object {
    const val MORE = "more"
    const val EDIT = "edit"
    const val DELETE = "delete"
  }
}
