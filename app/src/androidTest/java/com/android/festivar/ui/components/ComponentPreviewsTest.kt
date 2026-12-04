// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.android.festivar.R
import com.android.festivar.ui.components.datetime.FestivarTimePickerDialogPreview
import com.android.festivar.ui.components.dialogs.FestivarConfirmDialogPreview
import com.android.festivar.ui.components.forms.FestivarChipSelectorPreview
import com.android.festivar.ui.components.forms.FestivarStepperPreview
import com.android.festivar.ui.components.forms.FormFieldsPreview
import com.android.festivar.ui.components.map.LocationSearchFieldPreview
import com.android.festivar.ui.components.map.LocationSuggestionsPreview
import com.android.festivar.ui.components.map.PreviewPlace
import com.android.festivar.ui.components.states.EmptyStatePreview
import com.android.festivar.ui.components.states.InfoNotePreview
import com.android.festivar.ui.components.states.NoticeSnackbarPreview
import com.android.festivar.ui.components.states.RefreshableListTestTags
import com.android.festivar.ui.components.states.RefreshableStateListEmptyPreview
import com.android.festivar.ui.components.states.RefreshableStateListErrorPreview
import com.android.festivar.ui.components.states.RefreshableStateListFilterEmptyPreview
import com.android.festivar.ui.components.states.RefreshableStateListItemsPreview
import com.android.festivar.ui.components.states.RefreshableStateListLoadingPreview
import com.android.festivar.ui.components.states.RefreshableStateListPreview
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Renders the previews of the shared form components, so that a preview that no longer compiles or
 * crashes when drawn is caught by the tests and not only in Android Studio.
 */
@RunWith(AndroidJUnit4::class)
class ComponentPreviewsTest {
  @get:Rule val composeTestRule = createComposeRule()

  // The form fields preview renders without crashing and shows a value, an error and a picker.
  @Test
  fun formFieldsPreview_showsEveryKindOfField() {
    composeTestRule.setContent { FormFieldsPreview() }

    composeTestRule.onNodeWithText("Run power to stage").assertIsDisplayed()
    composeTestRule.onNodeWithText("Title cannot be empty").assertIsDisplayed()
    composeTestRule.onNodeWithText("Sat 17 Oct").assertIsDisplayed()
  }

  // The time dialog preview renders without crashing and shows its OK and Cancel buttons.
  @Test
  fun timePickerDialogPreview_showsTheDialog() {
    composeTestRule.setContent { FestivarTimePickerDialogPreview() }

    composeTestRule.onNodeWithText("OK").assertIsDisplayed()
    composeTestRule.onNodeWithText("Cancel").assertIsDisplayed()
  }

  // The chip selector preview renders without crashing and shows its label and an option.
  @Test
  fun chipSelectorPreview_showsTheSelector() {
    composeTestRule.setContent { FestivarChipSelectorPreview() }

    composeTestRule.onNodeWithText("PRIORITY").assertIsDisplayed()
    composeTestRule.onNodeWithText("High").assertIsDisplayed()
  }

  // The stepper preview renders without crashing and shows two steppers, at 3 and at the minimum.
  @Test
  fun stepperPreview_showsTwoSteppers() {
    composeTestRule.setContent { FestivarStepperPreview() }

    composeTestRule.onAllNodesWithText("People needed").assertCountEquals(2)
    composeTestRule.onNodeWithText("3").assertIsDisplayed()
    composeTestRule.onNodeWithText("1").assertIsDisplayed()
  }

  // The confirm dialog preview renders without crashing and shows its two buttons.
  @Test
  fun confirmDialogPreview_showsTheDialog() {
    composeTestRule.setContent { FestivarConfirmDialogPreview() }

    composeTestRule.onNodeWithText("Discard").assertIsDisplayed()
    composeTestRule.onNodeWithText("Keep editing").assertIsDisplayed()
  }

  // The info note preview renders without crashing and shows the note and its action.
  @Test
  fun infoNotePreview_showsTheNoteAndItsAction() {
    composeTestRule.setContent { InfoNotePreview() }

    composeTestRule.onNodeWithText(string(R.string.info_note_sample_message)).assertIsDisplayed()
    composeTestRule.onNodeWithText(string(R.string.action_open_settings)).assertIsDisplayed()
  }

  /**
   * Breaks if the location field preview does not show the place twice: as the value of the field
   * that holds it, and of the disabled one.
   */
  @Test
  fun locationSearchFieldPreview_showsThePlaceInTheChosenAndTheDisabledField() {
    composeTestRule.setContent { LocationSearchFieldPreview() }

    composeTestRule.onAllNodesWithText(PreviewPlace.name).assertCountEquals(2)
  }

  /**
   * Breaks if the suggestions preview does not render the credit under each of its two lists of
   * places, and both messages. The messages are checked to exist, not to be displayed: the four
   * menus are taller than a small screen, as on the emulator of the CI.
   */
  @Test
  fun locationSuggestionsPreview_showsTheResultsAndBothMessages() {
    composeTestRule.setContent { LocationSuggestionsPreview() }

    composeTestRule
        .onAllNodesWithText(string(R.string.location_search_attribution))
        .assertCountEquals(2)
    composeTestRule.onNodeWithText(string(R.string.location_search_no_result_title)).assertExists()
    composeTestRule.onNodeWithText(string(R.string.location_search_error_title)).assertExists()
  }

  // The notice snackbar preview renders without crashing and shows the message.
  @Test
  fun noticeSnackbarPreview_showsTheNotice() {
    composeTestRule.setContent { NoticeSnackbarPreview() }

    composeTestRule
        .onNodeWithText(string(R.string.notice_snackbar_sample_message))
        .assertIsDisplayed()
    composeTestRule.onNodeWithText(string(R.string.action_retry)).assertIsDisplayed()
  }

  // The loading preview of the refreshable list renders without crashing and shows the spinner.
  @Test
  fun refreshableStateListLoadingPreview_showsTheSpinner() {
    composeTestRule.setContent { RefreshableStateListLoadingPreview() }

    composeTestRule.onNodeWithTag(RefreshableListTestTags.LOADING).assertIsDisplayed()
  }

  // The error preview of the refreshable list renders without crashing and shows the error state.
  @Test
  fun refreshableStateListErrorPreview_showsTheErrorState() {
    composeTestRule.setContent { RefreshableStateListErrorPreview() }

    composeTestRule.onNodeWithTag(RefreshableListTestTags.ERROR_STATE).assertIsDisplayed()
  }

  // The empty preview of the refreshable list renders without crashing and shows the empty state.
  @Test
  fun refreshableStateListEmptyPreview_showsTheEmptyState() {
    composeTestRule.setContent { RefreshableStateListEmptyPreview() }

    composeTestRule.onNodeWithText("No items yet").assertIsDisplayed()
  }

  // The filter empty preview of the list renders without crashing and shows its message.
  @Test
  fun refreshableStateListFilterEmptyPreview_showsTheFilterMessage() {
    composeTestRule.setContent { RefreshableStateListFilterEmptyPreview() }

    composeTestRule.onNodeWithTag(RefreshableListTestTags.FILTER_EMPTY).assertIsDisplayed()
  }

  // The items preview of the refreshable list renders without crashing and shows the items.
  @Test
  fun refreshableStateListItemsPreview_showsTheItems() {
    composeTestRule.setContent { RefreshableStateListItemsPreview() }

    composeTestRule.onNodeWithText("First item").assertIsDisplayed()
  }

  // The refreshable list preview renders without crashing and shows its items under an error.
  @Test
  fun refreshableStateListPreview_showsTheItemsAndTheError() {
    composeTestRule.setContent { RefreshableStateListPreview() }

    composeTestRule.onNodeWithText("First item").assertIsDisplayed()
    composeTestRule.onNodeWithText("Failed to load: no connection").assertIsDisplayed()
    composeTestRule.onNodeWithText(string(R.string.action_retry)).assertIsDisplayed()
  }

  // The empty state preview renders without crashing and shows its title and its action.
  @Test
  fun emptyStatePreview_showsTheTitleAndTheAction() {
    composeTestRule.setContent { EmptyStatePreview() }

    composeTestRule.onNodeWithText("No events yet").assertIsDisplayed()
    composeTestRule.onNodeWithText("Create").assertIsDisplayed()
  }

  // The texts come from the shared strings file, so changing the wording there changes the test
  // too.
  private fun string(id: Int): String =
      InstrumentationRegistry.getInstrumentation().targetContext.getString(id)
}
