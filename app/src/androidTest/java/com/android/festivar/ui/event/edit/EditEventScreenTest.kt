package com.android.festivar.ui.event.edit

// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Gemini <noreply@google.com>

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.R
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.LocationRepository
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.ui.components.RetryButtonTestTags
import com.android.festivar.ui.components.datetime.DateRangePickerTestTags
import com.android.festivar.ui.components.datetime.DateTimeRange
import com.android.festivar.ui.components.datetime.pickDays
import com.android.festivar.ui.event.EventFormTestTags
import com.android.festivar.ui.theme.AppTheme
import io.mockk.mockk
import io.mockk.verify
import java.io.IOException
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EditEventScreenTest {
  /** A day long over, to show that the edit screen accepts the days of an event that ended. */
  private val pastDay: LocalDate = LocalDate.of(2020, 3, 10)

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  /** Breaks if the preview of the Edit event screen stops showing the form. */
  @Test
  fun previewShowsTheFilledForm() {
    composeTestRule.setContent { EditEventScreenPreview() }

    composeTestRule.onNodeWithTag(EventFormTestTags.NAME_FIELD).assertIsDisplayed()
  }

  /**
   * Breaks if a changed form loses one of its fields or buttons, or Save is disabled or does not
   * call onSave.
   */
  @Test
  fun changedEventRendersFormAndSavesOnButtonClick() {
    var saveCount = 0
    composeTestRule.setContent {
      AppTheme {
        EditEventContent(
            state = testState(),
            actions = EditEventActions(onSave = { saveCount++ }),
        )
      }
    }

    listOf(
            EventFormTestTags.BACK_BUTTON,
            EventFormTestTags.TITLE,
            EventFormTestTags.NAME_FIELD,
            EventFormTestTags.DATES_FIELD,
            EventFormTestTags.START_TIME_FIELD,
            EventFormTestTags.END_TIME_FIELD,
            EventFormTestTags.LOCATION_FIELD,
            EventFormTestTags.DESCRIPTION_FIELD,
            EventFormTestTags.SUBMIT_BUTTON,
        )
        .forEach { composeTestRule.onNodeWithTag(it).assertIsDisplayed() }

    composeTestRule.onNodeWithTag(EventFormTestTags.SUBMIT_BUTTON).assertIsEnabled().performClick()
    assertEquals(1, saveCount)
  }

  /**
   * Breaks if the loading or fetch error state is not shown, Retry does not call onRetry, or Save
   * shows without a loaded event.
   */
  @Test
  fun loadingAndFetchFailureStatesAreShown() {
    val state = mutableStateOf(EditEventUIState(isLoading = true))
    var retryCount = 0
    composeTestRule.setContent {
      AppTheme { EditEventContent(state.value, EditEventActions(onRetry = { retryCount++ })) }
    }
    composeTestRule.onNodeWithTag(EditEventScreenTestTags.SCREEN).assertIsDisplayed()
    composeTestRule.onNodeWithTag(EditEventScreenTestTags.LOADING).assertIsDisplayed()
    composeTestRule.onNodeWithTag(EventFormTestTags.SUBMIT_BUTTON).assertDoesNotExist()
    composeTestRule.onNodeWithTag(EditEventScreenTestTags.FETCH_ERROR).assertDoesNotExist()

    state.value = EditEventUIState(errorFetchMsg = R.string.edit_event_error_fetch_failed)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(EditEventScreenTestTags.FETCH_ERROR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(RetryButtonTestTags.BUTTON).assertIsDisplayed().performClick()
    assertEquals(1, retryCount)
    composeTestRule.onNodeWithTag(EventFormTestTags.SUBMIT_BUTTON).assertDoesNotExist()

    state.value = EditEventUIState()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(EditEventScreenTestTags.FETCH_ERROR).assertDoesNotExist()
    composeTestRule.onNodeWithTag(RetryButtonTestTags.BUTTON).assertDoesNotExist()
    composeTestRule.onNodeWithTag(EventFormTestTags.SUBMIT_BUTTON).assertDoesNotExist()
  }

  /**
   * Breaks if the edit screen hides the errors of a blank name, an end not after the start or a
   * failed save, keeps Save enabled with them, or shows no spinner while saving.
   */
  @Test
  fun invalidAndSavingFormsShowErrorsAndDisableSave() {
    val state =
        mutableStateOf(
            testState()
                .copy(
                    name = "",
                    nameEdited = true,
                    range = endBeforeStartRange(),
                    errorMsg = R.string.edit_event_error_save_failed,
                )
        )
    composeTestRule.setContent { AppTheme { EditEventContent(state.value, EditEventActions()) } }

    composeTestRule.onNodeWithTag(EventFormTestTags.NAME_ERROR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(EventFormTestTags.END_DATE_ERROR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(EventFormTestTags.SAVE_ERROR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(EventFormTestTags.SUBMIT_BUTTON).assertIsNotEnabled()

    state.value = testState().copy(isSaving = true)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(EventFormTestTags.SAVING_INDICATOR).assertIsDisplayed()
  }

  /**
   * Breaks if a field or the image picker stays enabled while the event saves, or stays disabled
   * once the save has failed.
   */
  @Test
  fun fieldsAreDisabledWhileSavingAndEnabledAfterAFailedSave() {
    val state = mutableStateOf(testState().copy(isSaving = true))
    composeTestRule.setContent { AppTheme { EditEventContent(state.value, EditEventActions()) } }
    val tags =
        listOf(
            EventFormTestTags.NAME_FIELD,
            EventFormTestTags.LOCATION_FIELD,
            EventFormTestTags.DATES_FIELD,
            EventFormTestTags.START_TIME_FIELD,
            EventFormTestTags.END_TIME_FIELD,
            EventFormTestTags.DESCRIPTION_FIELD,
            EventFormTestTags.IMAGE_SELECT_BUTTON,
        )

    tags.forEach { composeTestRule.onNodeWithTag(it).assertIsNotEnabled() }

    state.value = testState().copy(errorMsg = R.string.edit_event_error_save_failed)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(EventFormTestTags.SAVE_ERROR).assertIsDisplayed()
    tags.forEach { composeTestRule.onNodeWithTag(it).assertIsEnabled() }
  }

  /** Breaks if the date picker of an event that already ended opens without its days selected. */
  @Test
  fun anEventThatEndedOpensItsDaysSelected() {
    composeTestRule.setContent {
      AppTheme {
        EditEventContent(
            state = testState().copy(range = pastRange()),
            actions = EditEventActions(),
        )
      }
    }

    composeTestRule.onNodeWithTag(EventFormTestTags.DATES_FIELD).performClick()

    composeTestRule.onNodeWithTag(DateRangePickerTestTags.CLEAR_BUTTON).assertIsDisplayed()
  }

  /** Breaks if the saved days are not reported as one range that keeps the times. */
  @Test
  fun savingTheDatesReportsOneRangeWithTheSameTimes() {
    val state = testState()
    val ranges = mutableListOf<DateTimeRange>()
    composeTestRule.setContent {
      AppTheme {
        EditEventContent(state = state, actions = EditEventActions(onRangeChange = ranges::add))
      }
    }
    val start = state.range.startDate!!.plusDays(1)
    val end = start.plusDays(2)

    composeTestRule.pickDays(EventFormTestTags.DATES_FIELD, start, end)

    assertEquals(listOf(state.range.copy(startDate = start, endDate = end)), ranges)
  }

  /** Breaks if the dates picker of the edit screen refuses days that are over. */
  @Test
  fun pastDaysCanBePicked() {
    val ranges = mutableListOf<DateTimeRange>()
    composeTestRule.setContent {
      AppTheme {
        EditEventContent(
            state = testState(),
            actions = EditEventActions(onRangeChange = ranges::add),
        )
      }
    }
    composeTestRule.pickDays(EventFormTestTags.DATES_FIELD, pastDay)

    assertEquals(pastDay, ranges.single().startDate)
  }

  /**
   * Breaks if back on a changed form does not ask to discard, Keep editing leaves the form, or
   * confirming does not call onBack once.
   */
  @Test
  fun screenCallsBackWhenDiscardIsConfirmed() {
    var backCount = 0
    showScreen(testState().event!!, onBack = { backCount++ })

    composeTestRule.onNodeWithTag(EventFormTestTags.NAME_FIELD).performTextClearance()
    composeTestRule.onNodeWithTag(EventFormTestTags.NAME_FIELD).performTextInput("Changed festival")
    pressSystemBack()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(EventFormTestTags.DISCARD_DIALOG).assertIsDisplayed()
    composeTestRule.onNodeWithTag(EventFormTestTags.KEEP_EDITING_BUTTON).performClick()
    composeTestRule.onNodeWithTag(EventFormTestTags.DISCARD_DIALOG).assertDoesNotExist()
    assertEquals(0, backCount)

    composeTestRule.onNodeWithTag(EventFormTestTags.BACK_BUTTON).performClick()
    composeTestRule.onNodeWithTag(EventFormTestTags.DISCARD_BUTTON).performClick()
    composeTestRule.waitForIdle()

    assertEquals(1, backCount)
  }

  /**
   * Breaks if back, by the top bar or the system, leaves or asks to discard while the event saves,
   * or stays blocked once the save has failed.
   */
  @Test
  fun backDoesNothingWhileSavingAndWorksAgainAfterAFailedSave() {
    val gate = CompletableDeferred<Unit>()
    var backCount = 0
    val event = testState().event!!
    showScreen(event, repository = GatedFailingRepository(event, gate), onBack = { backCount++ })
    composeTestRule.onNodeWithTag(EventFormTestTags.NAME_FIELD).performTextInput(" updated")
    composeTestRule.onNodeWithTag(EventFormTestTags.SUBMIT_BUTTON).performClick()
    waitForTag(EventFormTestTags.SAVING_INDICATOR)

    composeTestRule.onNodeWithTag(EventFormTestTags.BACK_BUTTON).performClick()
    pressSystemBack()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(EventFormTestTags.DISCARD_DIALOG).assertDoesNotExist()
    assertEquals(0, backCount)

    gate.complete(Unit)
    waitForTag(EventFormTestTags.SAVE_ERROR)
    composeTestRule.onNodeWithTag(EventFormTestTags.BACK_BUTTON).performClick()
    composeTestRule.onNodeWithTag(EventFormTestTags.DISCARD_DIALOG).assertIsDisplayed()
  }

  /** Breaks if back on an unchanged form asks to discard instead of leaving at once. */
  @Test
  fun backOnAnUnchangedFormLeavesAtOnce() {
    var backCount = 0
    showScreen(testState().event!!, onBack = { backCount++ })

    pressSystemBack()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(EventFormTestTags.DISCARD_DIALOG).assertDoesNotExist()
    assertEquals(1, backCount)
  }

  /**
   * Breaks if the screen does not load the event, or saving does not call onSaved instead of
   * onBack.
   */
  @Test
  fun screenLoadsEventAndCallsSavedCallbackAfterSave() {
    val event = testState().event!!
    val viewModel =
        EditEventViewModel(
            DataRepositoryLocal(
                FakeAuthRepository(),
                eventsRepository = EventsRepositoryLocal(listOf(event)),
            ),
            event.ownerId,
            // The test types in the location: a fake search, never the real one.
            locationRepository = LocationRepository { emptyList() },
        )
    var savedCount = 0
    var backCount = 0
    composeTestRule.setContent {
      AppTheme {
        EditEventScreen(
            eventId = event.eventId,
            viewModel = viewModel,
            onBack = { backCount++ },
            onSaved = { savedCount++ },
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(EventFormTestTags.NAME_FIELD).performTextClearance()
    composeTestRule.onNodeWithTag(EventFormTestTags.NAME_FIELD).performTextInput("Updated festival")
    composeTestRule.onNodeWithTag(EventFormTestTags.LOCATION_FIELD).performTextInput(" entrance")
    composeTestRule.onNodeWithTag(EventFormTestTags.DESCRIPTION_FIELD).performTextInput(" details")
    composeTestRule.onNodeWithTag(EventFormTestTags.SUBMIT_BUTTON).performClick()
    composeTestRule.waitForIdle()

    assertEquals(1, savedCount)
    assertEquals(0, backCount)
  }

  /** Breaks if the screen stays open, or shows the form, for a user who cannot edit the event. */
  @Test
  fun screenCallsBackWhenTheUserCannotEditTheEvent() {
    val event = testState().event!!
    val viewModel =
        EditEventViewModel(
            DataRepositoryLocal(
                FakeAuthRepository(),
                eventsRepository = EventsRepositoryLocal(listOf(event)),
            ),
            "stranger",
        )
    var backCount = 0
    composeTestRule.setContent {
      AppTheme {
        EditEventScreen(
            eventId = event.eventId,
            viewModel = viewModel,
            onBack = { backCount++ },
            onSaved = {},
        )
      }
    }
    composeTestRule.waitForIdle()

    assertEquals(1, backCount)
    composeTestRule.onNodeWithTag(EventFormTestTags.NAME_FIELD).assertDoesNotExist()
  }

  /**
   * Breaks if clicking the add image placeholder does not trigger the photo picker on edit event.
   */
  @Test
  fun addImageButtonTriggersPhotoPickerOnEditEvent() {
    val launchPhotoPicker = mockk<(String) -> Unit>(relaxed = true)
    val event = testState().event!!
    val viewModel =
        EditEventViewModel(
            DataRepositoryLocal(
                FakeAuthRepository(),
                eventsRepository = EventsRepositoryLocal(listOf(event)),
            ),
            event.ownerId,
        )
    composeTestRule.setContent {
      AppTheme {
        EditEventScreen(
            eventId = event.eventId,
            viewModel = viewModel,
            onBack = {},
            onSaved = {},
            launchPhotoPicker = launchPhotoPicker,
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(EventFormTestTags.IMAGE_SELECT_BUTTON).performClick()
    verify(exactly = 1) { launchPhotoPicker("image/*") }
  }

  /**
   * Breaks if clicking the delete image button when an image is present on edit event does not
   * display the delete confirmation dialog and handle confirmation correctly.
   */
  @Test
  fun deleteImageButtonOpensConfirmationDialogAndConfirmsDeletionOnEditEvent() {
    val event = testState().event!!.copy(imageUrl = "https://example.com/image.png")
    val viewModel =
        EditEventViewModel(
            DataRepositoryLocal(
                FakeAuthRepository(),
                eventsRepository = EventsRepositoryLocal(listOf(event)),
            ),
            event.ownerId,
        )
    composeTestRule.setContent {
      AppTheme {
        EditEventScreen(
            eventId = event.eventId,
            viewModel = viewModel,
            onBack = {},
            onSaved = {},
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule
        .onNodeWithTag(EventFormTestTags.DELETE_IMAGE_BUTTON)
        .assertIsDisplayed()
        .performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(EventFormTestTags.DELETE_IMAGE_CONFIRM_DIALOG).assertIsDisplayed()

    // Test dismiss/cancel first
    composeTestRule.onNodeWithTag(EventFormTestTags.DELETE_IMAGE_DISMISS_BUTTON).performClick()
    composeTestRule.waitForIdle()
    assertNotNull(viewModel.uiState.value.imageUrl)

    // Open dialog again and confirm deletion
    composeTestRule.onNodeWithTag(EventFormTestTags.DELETE_IMAGE_BUTTON).performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(EventFormTestTags.DELETE_IMAGE_CONFIRM_BUTTON).performClick()
    composeTestRule.waitForIdle()

    assertNull(viewModel.uiState.value.imageUrl)
  }

  private val vidy = Location("Parc de Vidy, Lausanne", GeoPosition(46.5137, 6.6012))

  /**
   * Opens the edit screen of [event] with a ViewModel whose place search answers with [search], and
   * returns the [repository] that holds the event. Leaving the screen calls [onBack].
   */
  private fun showScreen(
      event: Event,
      search: suspend (String) -> List<Location> = { listOf(vidy) },
      repository: EventsRepository = EventsRepositoryLocal(listOf(event)),
      onBack: () -> Unit = {},
  ): EventsRepository {
    val viewModel =
        EditEventViewModel(
            DataRepositoryLocal(FakeAuthRepository(), eventsRepository = repository),
            event.ownerId,
            locationRepository = LocationRepository { query -> search(query) },
        )
    composeTestRule.setContent {
      AppTheme {
        EditEventScreen(
            eventId = event.eventId,
            viewModel = viewModel,
            onBack = onBack,
            onSaved = {},
        )
      }
    }
    composeTestRule.waitForIdle()
    return repository
  }

  private fun waitForTag(tag: String) {
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }
  }

  /** Breaks if the location field does not suggest the places found while the user types. */
  @Test
  fun typingTheLocationSuggestsPlaces() {
    showScreen(testState().event!!)

    composeTestRule.onNodeWithTag(EventFormTestTags.LOCATION_FIELD).performTextInput(" vidy")
    waitForTag(EventFormTestTags.LOCATION_RESULT)

    composeTestRule.onNodeWithText(vidy.name).assertIsDisplayed()
    composeTestRule.onNodeWithTag(EventFormTestTags.LOCATION_ATTRIBUTION).assertIsDisplayed()
  }

  /**
   * Breaks if choosing a place does not fill the field with it, close the list, or save the place
   * with its position.
   */
  @Test
  fun choosingAPlaceFillsTheLocationClosesTheListAndSavesThePosition() {
    val event = testState().event!!
    val repository = showScreen(event)
    composeTestRule.onNodeWithTag(EventFormTestTags.LOCATION_FIELD).performTextInput(" vidy")
    waitForTag(EventFormTestTags.LOCATION_RESULT)

    composeTestRule.onNodeWithTag(EventFormTestTags.LOCATION_RESULT).performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(EventFormTestTags.LOCATION_FIELD).assertTextContains(vidy.name)
    composeTestRule.onNodeWithTag(EventFormTestTags.LOCATION_RESULT).assertDoesNotExist()
    composeTestRule.onNodeWithTag(EventFormTestTags.SUBMIT_BUTTON).performClick()
    composeTestRule.waitForIdle()
    assertEquals(vidy, runBlocking { repository.getEvent(event.eventId) }.location)
  }

  /** Breaks if a location edited without choosing a place keeps the old position when saved. */
  @Test
  fun aLocationEditedWithoutChoosingAPlaceIsSavedWithoutLocation() {
    val event = testState().event!!
    val repository = showScreen(event)

    composeTestRule.onNodeWithTag(EventFormTestTags.LOCATION_FIELD).performTextInput(" bis")
    composeTestRule.onNodeWithTag(EventFormTestTags.SUBMIT_BUTTON).performClick()
    composeTestRule.waitForIdle()

    assertNull(runBlocking { repository.getEvent(event.eventId) }.location)
  }

  /**
   * Breaks if a location typed without choosing a place stays in the field once the focus leaves.
   */
  @Test
  fun leavingTheLocationBlanksATextThatNamesNoPlace() {
    showScreen(testState().event!!)
    composeTestRule.onNodeWithTag(EventFormTestTags.LOCATION_FIELD).performTextInput(" bis")

    composeTestRule.onNodeWithTag(EventFormTestTags.NAME_FIELD).performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(EventFormTestTags.LOCATION_FIELD).assertLocationIsEmpty()
  }

  /** Breaks if the location the event already has is blanked when the focus passes through it. */
  @Test
  fun leavingTheUntouchedLocationKeepsIt() {
    val event = testState().event!!
    showScreen(event)
    composeTestRule.onNodeWithTag(EventFormTestTags.LOCATION_FIELD).performClick()

    composeTestRule.onNodeWithTag(EventFormTestTags.NAME_FIELD).performClick()
    composeTestRule.waitForIdle()

    composeTestRule
        .onNodeWithTag(EventFormTestTags.LOCATION_FIELD)
        .assertTextContains(event.location!!.name)
  }

  /** Breaks if the "No place found" message is not shown when the search finds nothing. */
  @Test
  fun aSearchWithoutAPlaceShowsTheNoPlaceFoundMessage() {
    showScreen(testState().event!!, search = { emptyList() })

    composeTestRule.onNodeWithTag(EventFormTestTags.LOCATION_FIELD).performTextInput("zzz")
    waitForTag(EventFormTestTags.LOCATION_NO_RESULT)

    composeTestRule.onNodeWithTag(EventFormTestTags.LOCATION_NO_RESULT).assertIsDisplayed()
    composeTestRule.onNodeWithTag(EventFormTestTags.LOCATION_RESULT).assertDoesNotExist()
  }

  /** Breaks if the search error message is not shown when the search service cannot be reached. */
  @Test
  fun aFailedSearchShowsTheSearchErrorMessage() {
    showScreen(testState().event!!, search = { throw IOException("offline") })

    composeTestRule.onNodeWithTag(EventFormTestTags.LOCATION_FIELD).performTextInput("vidy")
    waitForTag(EventFormTestTags.LOCATION_ERROR)

    composeTestRule.onNodeWithTag(EventFormTestTags.LOCATION_ERROR).assertIsDisplayed()
  }

  /**
   * Breaks if the edit form of an event that has no location yet, as opened to add it, hides the
   * location field or fills it with a text.
   */
  @Test
  fun anEventWithoutALocationShowsAnEmptyLocationField() {
    showScreen(testState().event!!.copy(location = null))

    composeTestRule
        .onNodeWithTag(EventFormTestTags.LOCATION_FIELD)
        .assertIsDisplayed()
        .assertLocationIsEmpty()
    composeTestRule.onNodeWithTag(EventFormTestTags.SUBMIT_BUTTON).assertIsNotEnabled()
  }

  /** Asserts the text typed in the field is empty; its label is not part of what is typed. */
  private fun SemanticsNodeInteraction.assertLocationIsEmpty() =
      assert(
          SemanticsMatcher("has no text typed") {
            it.config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty().isEmpty()
          }
      )

  /** A range that ended long ago, which the edit screen must still open with its days selected. */
  private fun pastRange(): DateTimeRange {
    return DateTimeRange(pastDay, LocalTime.of(9, 0), pastDay, LocalTime.of(10, 0))
  }

  /** A range whose end is before its start, which the edit screen reports under the times. */
  private fun endBeforeStartRange(): DateTimeRange {
    val day = LocalDate.now().plusWeeks(1)
    return DateTimeRange(day, LocalTime.of(17, 0), day, LocalTime.of(9, 0))
  }

  private fun testState(): EditEventUIState {
    val zone = ZoneId.of("Europe/Zurich")
    val startDate = LocalDate.now().plusDays(5)
    val endDate = startDate.plusDays(2)
    val event =
        Event(
            eventId = "test-event",
            ownerId = "owner",
            title = "Festival",
            description = "Original notes",
            startDate = ZonedDateTime.of(startDate, LocalTime.of(16, 0), zone),
            endDate = ZonedDateTime.of(endDate, LocalTime.of(10, 0), zone),
            location = Location("Parc de Vidy", GeoPosition(0.0, 0.0)),
        )
    return EditEventUIState(
        event = event,
        name = event.title,
        range = DateTimeRange(startDate, LocalTime.of(16, 0), endDate, LocalTime.of(10, 0)),
        query = event.location?.name.orEmpty(),
        notes = "Updated notes",
        zone = zone,
        endZone = zone,
    )
  }

  /** Holds [event]; saving it waits for [gate], then fails. */
  private class GatedFailingRepository(event: Event, private val gate: CompletableDeferred<Unit>) :
      EventsRepository by EventsRepositoryLocal(listOf(event)) {
    override suspend fun editEvent(eventId: String, newValue: Event) {
      gate.await()
      throw IllegalStateException("offline")
    }
  }

  private fun pressSystemBack() {
    composeTestRule.runOnUiThread {
      composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
    }
  }
}
