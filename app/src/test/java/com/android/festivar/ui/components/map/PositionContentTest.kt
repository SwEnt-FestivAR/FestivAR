// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.map

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.map.geometry.EPFL_LOCATION
import com.android.festivar.ui.components.layout.FestivarSheetTestTags
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Unit tests of the content of the position screens. The map itself cannot be tapped here. */
@RunWith(AndroidJUnit4::class)
class PositionContentTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val actionTag = "action"
  private val chosen = PositionChoice(EPFL_LOCATION, "Parc de Vidy")

  private fun setContent(
      choice: PositionChoice,
      onBack: () -> Unit = {},
      onNameChange: (String) -> Unit = {},
  ) {
    composeTestRule.setContent {
      PositionContent(
          choice = choice,
          cameraCenter = EPFL_LOCATION,
          pinKind = MapPinKind.EVENT,
          title = "Title",
          hint = "Hint",
          onBack = onBack,
          onMapClick = {},
          onNameChange = onNameChange,
      ) {
        Text("Action", Modifier.testTag(actionTag))
      }
    }
  }

  /** Breaks if the sheet asks for a name, or shows the slot, before a place is chosen. */
  @Test
  fun withoutPlace_showsTheTitleAndTheHintOnly() {
    setContent(PositionChoice())

    composeTestRule.onNodeWithTag(FestivarSheetTestTags.TITLE).assertTextEquals("Title")
    composeTestRule.onNodeWithTag(FestivarSheetTestTags.TEXT).assertTextEquals("Hint")
    composeTestRule.onNodeWithTag(PositionContentTestTags.NAME_FIELD).assertDoesNotExist()
    composeTestRule.onNodeWithTag(actionTag).assertDoesNotExist()
  }

  /** Breaks if a chosen place keeps the hint, or lacks its name field or the slot. */
  @Test
  fun withPlace_showsTheNameFieldAndTheSlot() {
    setContent(chosen)

    composeTestRule.onNodeWithTag(FestivarSheetTestTags.TITLE).assertTextEquals("Title")
    composeTestRule.onNodeWithTag(FestivarSheetTestTags.TEXT).assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(PositionContentTestTags.NAME_FIELD)
        .assertIsDisplayed()
        .assertTextContains("Parc de Vidy")
    composeTestRule.onNodeWithTag(actionTag).assertIsDisplayed()
  }

  /** Breaks if the typed name is not reported, or is cut at the default length of a field. */
  @Test
  fun typingAName_reportsItCutAt200Characters() {
    var name = ""
    setContent(chosen.copy(name = ""), onNameChange = { name = it })

    composeTestRule
        .onNodeWithTag(PositionContentTestTags.NAME_FIELD)
        .performTextInput("a".repeat(250))

    composeTestRule.runOnIdle { assertEquals("a".repeat(PLACE_NAME_MAX_LENGTH), name) }
  }

  /** Breaks if the sheet covers the back button, or the button does not call the callback. */
  @Test
  fun backButton_whenTapped_callsOnBackOnce() {
    var backCalls = 0
    setContent(chosen, onBack = { backCalls++ })

    composeTestRule.onNodeWithTag(FullScreenMapTestTags.BACK_BUTTON).performClick()

    composeTestRule.runOnIdle { assertEquals(1, backCalls) }
  }

  /** Breaks if a preview no longer shows its case, with or without a chosen place. */
  @Test
  fun previews_showTheContentWithAndWithoutPlace() {
    composeTestRule.setContent {
      Column {
        Column(Modifier.height(300.dp)) { PositionContentEmptyPreview() }
        Column(Modifier.height(300.dp)) { PositionContentChosenPreview() }
      }
    }

    composeTestRule.onAllNodesWithTag(FestivarSheetTestTags.SHEET).assertCountEquals(2)
    composeTestRule.onAllNodesWithTag(FestivarSheetTestTags.TEXT).assertCountEquals(1)
    composeTestRule.onAllNodesWithTag(PositionContentTestTags.NAME_FIELD).assertCountEquals(1)
  }
}
