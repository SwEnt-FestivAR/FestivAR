// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.map

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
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
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.R
import com.android.festivar.model.map.geometry.EPFL_LOCATION
import com.android.festivar.ui.components.layout.FestivarSheetTestTags
import com.android.festivar.ui.task.location.TaskLocationKind
import com.android.festivar.ui.task.location.TaskLocationScreenTestTags
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Unit tests of the content of the position screens. The map itself cannot be tapped here. */
@RunWith(AndroidJUnit4::class)
class PlaceLocationScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val chosen = LocationChoice(EPFL_LOCATION, "Parc de Vidy")
  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val title = context.getString(R.string.task_location_title)

  private fun setContent(
      choice: LocationChoice,
      onBack: () -> Unit = {},
      onNameChange: (String) -> Unit = {},
      onSave: () -> Unit = {},
  ) {
    composeTestRule.setContent {
      PlaceLocationScreen(
          state = LocationUiState(choice = choice, isLoading = false),
          cameraCenter = EPFL_LOCATION,
          kind = TaskLocationKind,
          onBack = onBack,
          onMapClick = {},
          onNameChange = onNameChange,
          onSave = onSave,
      )
    }
  }

  /** Breaks if the sheet asks for a name, or offers to save, before a place is chosen. */
  @Test
  fun withoutPlace_showsTheTitleAndTheHintOnly() {
    setContent(LocationChoice())

    composeTestRule.onNodeWithTag(FestivarSheetTestTags.TITLE).assertTextEquals(title)
    composeTestRule
        .onNodeWithTag(FestivarSheetTestTags.TEXT)
        .assertTextEquals(context.getString(R.string.task_location_hint))
    composeTestRule.onNodeWithTag(PlaceLocationScreenTestTags.NAME_FIELD).assertDoesNotExist()
    composeTestRule.onNodeWithTag(TaskLocationScreenTestTags.PLACE_HERE).assertDoesNotExist()
  }

  /** Breaks if a chosen place keeps the hint, or lacks its name field or the save button. */
  @Test
  fun withPlace_showsTheNameFieldAndTheSaveButton() {
    setContent(chosen)

    composeTestRule.onNodeWithTag(FestivarSheetTestTags.TITLE).assertTextEquals(title)
    composeTestRule.onNodeWithTag(FestivarSheetTestTags.TEXT).assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(PlaceLocationScreenTestTags.NAME_FIELD)
        .assertIsDisplayed()
        .assertTextContains("Parc de Vidy")
    composeTestRule.onNodeWithTag(TaskLocationScreenTestTags.PLACE_HERE).assertIsDisplayed()
  }

  /** Breaks if the save button does not call the callback. */
  @Test
  fun saveButton_whenTapped_callsOnSaveOnce() {
    var saveCalls = 0
    setContent(chosen, onSave = { saveCalls++ })

    composeTestRule.onNodeWithTag(TaskLocationScreenTestTags.PLACE_HERE).performClick()

    composeTestRule.runOnIdle { assertEquals(1, saveCalls) }
  }

  /** Breaks if the typed name is not reported, or is cut at the default length of a field. */
  @Test
  fun typingAName_reportsItCutAt200Characters() {
    var name = ""
    setContent(chosen.copy(name = ""), onNameChange = { name = it })

    composeTestRule
        .onNodeWithTag(PlaceLocationScreenTestTags.NAME_FIELD)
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
        Column(Modifier.height(300.dp)) { PlaceLocationScreenEmptyPreview() }
        Column(Modifier.height(300.dp)) { PlaceLocationScreenChosenPreview() }
      }
    }

    composeTestRule.onAllNodesWithTag(FestivarSheetTestTags.SHEET).assertCountEquals(2)
    composeTestRule.onAllNodesWithTag(FestivarSheetTestTags.TEXT).assertCountEquals(1)
    composeTestRule.onAllNodesWithTag(PlaceLocationScreenTestTags.NAME_FIELD).assertCountEquals(1)
  }
}
