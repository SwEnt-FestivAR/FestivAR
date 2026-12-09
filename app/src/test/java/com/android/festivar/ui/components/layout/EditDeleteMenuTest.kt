// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.layout

import androidx.compose.runtime.CompositionLocalProvider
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
  private fun openMenu(online: Boolean) {
    composeTestRule.setContent {
      CompositionLocalProvider(LocalIsOnline provides online) {
        EditDeleteMenu(
            moreActionsDescription = "More",
            moreActionsTag = MORE,
            editLabel = "Edit",
            editTag = EDIT,
            onEdit = {},
            delete = DeleteMenuItem(label = "Delete", testTag = DELETE, onClick = { deletes++ }),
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

  private companion object {
    const val MORE = "more"
    const val EDIT = "edit"
    const val DELETE = "delete"
  }
}
