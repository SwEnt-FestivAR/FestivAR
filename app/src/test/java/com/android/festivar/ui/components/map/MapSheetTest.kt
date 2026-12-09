// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.map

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

/** Unit tests of the bottom sheet of the map screens. */
@RunWith(AndroidJUnit4::class)
class MapSheetTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val contentTag = "content"
  private val mapTag = "map"

  private fun setSheetWithContent(text: String?) {
    composeTestRule.setContent {
      MapSheet(title = "Title", text = text) { Text("Content", Modifier.testTag(contentTag)) }
    }
  }

  private fun boundsOf(tag: String) =
      composeTestRule.onNodeWithTag(tag).assertIsDisplayed().getUnclippedBoundsInRoot()

  /** Breaks if the sheet does not show the title and the line it was given. */
  @Test
  fun sheet_showsItsTitleAndItsLine() {
    composeTestRule.setContent { MapSheet(title = "Title", text = "Line") }

    composeTestRule.onNodeWithTag(MapSheetTestTags.SHEET).assertIsDisplayed()
    composeTestRule.onNodeWithTag(MapSheetTestTags.TITLE).assertTextEquals("Title")
    composeTestRule.onNodeWithTag(MapSheetTestTags.TEXT).assertTextEquals("Line")
  }

  /** Breaks if a sheet without a line still draws an empty one. */
  @Test
  fun sheetWithoutLine_hasNoTextNode() {
    composeTestRule.setContent { MapSheet(title = "Title") }

    composeTestRule.onNodeWithTag(MapSheetTestTags.TEXT).assertDoesNotExist()
  }

  /** Breaks if the line or the slot is drawn out of order or over the part above it. */
  @Test
  fun sheet_stacksTheTitleTheLineAndTheContent() {
    setSheetWithContent(text = "Line")

    assertTrue(boundsOf(MapSheetTestTags.TITLE).bottom <= boundsOf(MapSheetTestTags.TEXT).top)
    assertTrue(boundsOf(MapSheetTestTags.TEXT).bottom <= boundsOf(contentTag).top)
  }

  /** Breaks if the slot is only shown when the sheet has a line. */
  @Test
  fun sheetWithoutLine_showsTheContentBelowTheTitle() {
    setSheetWithContent(text = null)

    assertTrue(boundsOf(MapSheetTestTags.TITLE).bottom <= boundsOf(contentTag).top)
  }

  /** Breaks if the sheet covers the map with a scrim, or lets a touch on it fall through. */
  @Test
  fun sheet_blocksTouchesOnItselfOnly() {
    var mapTaps = 0
    composeTestRule.setContent {
      Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().testTag(mapTag).clickable { mapTaps++ })
        MapSheet(title = "Title", modifier = Modifier.align(Alignment.BottomCenter))
      }
    }

    composeTestRule.onNodeWithTag(MapSheetTestTags.SHEET).performTouchInput {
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
        MapSheetTitlePreview()
        MapSheetTextPreview()
        MapSheetContentPreview()
        MapSheetTaskListPreview()
      }
    }

    composeTestRule.onAllNodesWithTag(MapSheetTestTags.TITLE).assertCountEquals(4)
    composeTestRule.onAllNodesWithTag(MapSheetTestTags.TEXT).assertCountEquals(2)
    // One button to save the position, and one to open each of the three tasks
    composeTestRule.onAllNodes(hasClickAction()).assertCountEquals(4)
  }
}
