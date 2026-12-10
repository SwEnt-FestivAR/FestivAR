// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.layout

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Unit tests of the shared bottom sheet. */
@RunWith(AndroidJUnit4::class)
class FestivarSheetTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val contentTag = "content"
  private val mapTag = "map"

  private fun setSheetWithContent(text: String?) {
    composeTestRule.setContent {
      FestivarSheet(title = "Title", text = text) { Text("Content", Modifier.testTag(contentTag)) }
    }
  }

  private fun boundsOf(tag: String) =
      composeTestRule.onNodeWithTag(tag).assertIsDisplayed().getUnclippedBoundsInRoot()

  /** Breaks if the sheet does not show the title and the line it was given. */
  @Test
  fun sheet_showsItsTitleAndItsLine() {
    composeTestRule.setContent { FestivarSheet(title = "Title", text = "Line") }

    composeTestRule.onNodeWithTag(FestivarSheetTestTags.SHEET).assertIsDisplayed()
    composeTestRule.onNodeWithTag(FestivarSheetTestTags.TITLE).assertTextEquals("Title")
    composeTestRule.onNodeWithTag(FestivarSheetTestTags.TEXT).assertTextEquals("Line")
  }

  /** Breaks if a sheet without a line still draws an empty one. */
  @Test
  fun sheetWithoutLine_hasNoTextNode() {
    composeTestRule.setContent { FestivarSheet(title = "Title") }

    composeTestRule.onNodeWithTag(FestivarSheetTestTags.TEXT).assertDoesNotExist()
  }

  /** Breaks if the line or the slot is drawn out of order or over the part above it. */
  @Test
  fun sheet_stacksTheTitleTheLineAndTheContent() {
    setSheetWithContent(text = "Line")

    assertTrue(
        boundsOf(FestivarSheetTestTags.TITLE).bottom <= boundsOf(FestivarSheetTestTags.TEXT).top
    )
    assertTrue(boundsOf(FestivarSheetTestTags.TEXT).bottom <= boundsOf(contentTag).top)
  }

  /** Breaks if the slot is only shown when the sheet has a line. */
  @Test
  fun sheetWithoutLine_showsTheContentBelowTheTitle() {
    setSheetWithContent(text = null)

    assertTrue(boundsOf(FestivarSheetTestTags.TITLE).bottom <= boundsOf(contentTag).top)
  }

  /** Breaks if the sheet covers the map with a scrim, or lets a touch on it fall through. */
  @Test
  fun sheet_blocksTouchesOnItselfOnly() {
    var mapTaps = 0
    composeTestRule.setContent {
      Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().testTag(mapTag).clickable { mapTaps++ })
        FestivarSheet(title = "Title", modifier = Modifier.align(Alignment.BottomCenter))
      }
    }

    composeTestRule.onNodeWithTag(FestivarSheetTestTags.SHEET).performTouchInput {
      down(center)
      up()
    }
    composeTestRule.runOnIdle { assertEquals(0, mapTaps) }

    composeTestRule.onNodeWithTag(mapTag).performTouchInput {
      down(topCenter)
      up()
    }
    composeTestRule.runOnIdle { assertEquals(1, mapTaps) }
  }

  /** Breaks if a preview no longer shows its case: a line or content missing or added. */
  @Test
  fun previews_showTheSheetWithAndWithoutLineAndContent() {
    composeTestRule.setContent {
      Column {
        FestivarSheetTitlePreview()
        FestivarSheetTextPreview()
        FestivarSheetContentPreview()
        FestivarSheetTaskListPreview()
      }
    }

    composeTestRule.onAllNodesWithTag(FestivarSheetTestTags.TITLE).assertCountEquals(4)
    composeTestRule.onAllNodesWithTag(FestivarSheetTestTags.TEXT).assertCountEquals(2)
    // One button to save the position, and one to open each of the three tasks
    composeTestRule.onAllNodes(hasClickAction()).assertCountEquals(4)
  }
}
