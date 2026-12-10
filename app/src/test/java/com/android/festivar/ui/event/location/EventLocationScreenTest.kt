// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event.location

import android.content.Context
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.R
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.map.geometry.EPFL_LOCATION
import com.android.festivar.model.user.User
import com.android.festivar.ui.components.map.LocationChoice
import com.android.festivar.ui.components.map.LocationContent
import com.android.festivar.ui.components.map.LocationScreenKind
import com.android.festivar.ui.components.map.LocationUiState
import com.android.festivar.ui.components.map.MapSheetTestTags
import com.android.festivar.ui.components.map.MapStateScreenTestTags
import com.android.festivar.ui.theme.AppTheme
import java.time.ZonedDateTime
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Unit tests of the position screen of an event. The map itself cannot be tapped here. */
@RunWith(AndroidJUnit4::class)
class EventLocationScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  private var saves = 0
  private var retries = 0

  private val chosen =
      LocationUiState(
          choice = LocationChoice(EPFL_LOCATION, "Stage"),
          cameraCenter = EPFL_LOCATION,
          isLoading = false,
      )

  private fun setContent(state: LocationUiState) {
    composeTestRule.setContent {
      AppTheme {
        LocationContent(
            state = state,
            kind = LocationScreenKind.EVENT,
            onBack = {},
            onRetry = { retries++ },
            onMapClick = {},
            onNameChange = {},
            onSave = { saves++ },
        )
      }
    }
  }

  private fun node(tag: String) = composeTestRule.onNodeWithTag(tag)

  /** Breaks if a loading screen has no spinner, or already shows the sheet. */
  @Test
  fun whileLoading_showsASpinner() {
    setContent(LocationUiState())

    node(MapStateScreenTestTags.LOADING).assertIsDisplayed()
    node(EventLocationScreenTestTags.SAVE_POSITION).assertDoesNotExist()
  }

  /** Breaks if a failed load offers no way to try again. */
  @Test
  fun afterAFailedLoad_retryLoadsAgain() {
    setContent(LocationUiState(isLoading = false))

    node(MapStateScreenTestTags.RETRY).performClick()

    composeTestRule.runOnIdle { assertEquals(1, retries) }
  }

  /**
   * Breaks if the screen does not ask where the event is with its hint, or offers to save before a
   * place is chosen.
   */
  @Test
  fun withoutPlace_hasNoButton() {
    setContent(chosen.copy(choice = LocationChoice()))

    val context = ApplicationProvider.getApplicationContext<Context>()

    node(MapSheetTestTags.TITLE).assertTextEquals(context.getString(R.string.event_location_title))
    node(MapSheetTestTags.TEXT).assertTextEquals(context.getString(R.string.event_location_hint))
    node(EventLocationScreenTestTags.BACK).assertIsDisplayed()
    node(EventLocationScreenTestTags.SAVE_POSITION).assertDoesNotExist()
  }

  /** Breaks if "Save position" can be pressed with a blank name. */
  @Test
  fun withABlankName_theButtonIsDisabled() {
    setContent(chosen.copy(choice = LocationChoice(EPFL_LOCATION, " ")))

    node(EventLocationScreenTestTags.SAVE_POSITION).assertIsNotEnabled()
  }

  /** Breaks if a named place cannot be saved, or an error shows before any save. */
  @Test
  fun withANamedPlace_theButtonSaves() {
    setContent(chosen)

    node(EventLocationScreenTestTags.SAVE_POSITION).assertIsEnabled().performClick()

    node(EventLocationScreenTestTags.SAVE_ERROR).assertDoesNotExist()
    composeTestRule.runOnIdle { assertEquals(1, saves) }
  }

  /** Breaks if saving shows no spinner, or the button can be pressed again. */
  @Test
  fun whileSaving_showsTheSpinnerInTheDisabledButton() {
    setContent(chosen.copy(isSaving = true))

    composeTestRule
        .onNodeWithTag(EventLocationScreenTestTags.SAVING_INDICATOR, useUnmergedTree = true)
        .assertExists()
    node(EventLocationScreenTestTags.SAVE_POSITION).assertIsNotEnabled()
  }

  /** Breaks if a failed save is silent, or does not let the user try again. */
  @Test
  fun afterAFailedSave_showsTheErrorAboveTheButton() {
    setContent(chosen.copy(errorMsg = R.string.event_location_save_failed))

    node(EventLocationScreenTestTags.SAVE_ERROR).assertIsDisplayed()
    node(EventLocationScreenTestTags.SAVE_POSITION).assertIsEnabled()
  }

  /** Breaks if the preview no longer shows a chosen place. */
  @Test
  fun preview_showsAChosenPlace() {
    composeTestRule.setContent { EventLocationContentPreview() }

    node(EventLocationScreenTestTags.SAVE_POSITION).assertIsDisplayed()
  }

  /** Breaks if the preview ignores what is typed, so the screen cannot be tried from it. */
  @Test
  fun preview_keepsTheTypedName() {
    composeTestRule.setContent { EventLocationContentPreview() }

    node(EventLocationScreenTestTags.NAME_FIELD).performTextReplacement("Bar")

    node(EventLocationScreenTestTags.NAME_FIELD).assertTextContains("Bar")
  }

  /** Breaks if the loading preview no longer shows the spinner. */
  @Test
  fun loadingPreview_showsASpinner() {
    composeTestRule.setContent { EventLocationLoadingPreview() }

    node(MapStateScreenTestTags.LOADING).assertIsDisplayed()
  }

  /** Breaks if the load error preview no longer offers a retry. */
  @Test
  fun loadErrorPreview_offersARetry() {
    composeTestRule.setContent { EventLocationLoadErrorPreview() }

    node(MapStateScreenTestTags.RETRY).assertIsDisplayed()
  }

  /** Breaks if the save error preview no longer shows the error. */
  @Test
  fun saveErrorPreview_showsTheError() {
    composeTestRule.setContent { EventLocationSaveErrorPreview() }

    node(EventLocationScreenTestTags.SAVE_ERROR).assertIsDisplayed()
  }

  /**
   * A ViewModel for "owner", who can edit the event, or for "staff", who cannot. Its first
   * [failedReads] reads of the event fail, and its writes wait for [editGate] when there is one.
   */
  private fun viewModel(
      userId: String,
      failedReads: Int = 0,
      editGate: CompletableDeferred<Unit>? = null,
  ): EventLocationViewModel {
    val start = ZonedDateTime.now().plusDays(1)
    val event =
        Event(
            eventId = "event-1",
            ownerId = "owner",
            title = "Summer festival",
            members = listOf(User(uid = "owner"), User(uid = "staff")),
            roles = mapOf("owner" to Role.OWNER, "staff" to Role.STAFF),
            startDate = start,
            endDate = start.plusDays(1),
        )
    val events = EventsRepositoryLocal(listOf(event))
    var failures = failedReads
    val unreliable =
        object : EventsRepository by events {
          override suspend fun getEvent(eventId: String): Event {
            if (failures-- > 0) throw IllegalStateException("offline")
            return events.getEvent(eventId)
          }

          override suspend fun editEvent(eventId: String, newValue: Event) {
            editGate?.await()
            events.editEvent(eventId, newValue)
          }
        }
    return EventLocationViewModel(
        "event-1",
        userId,
        DataRepositoryLocal(FakeAuthRepository(), eventsRepository = unreliable),
    )
  }

  /** Breaks if the typed name is not kept, or the screen does not leave once the place is saved. */
  @Test
  fun screen_afterASave_callsOnSaved() {
    val viewModel = viewModel("owner")
    var saved = 0
    composeTestRule.setContent {
      AppTheme { EventLocationScreen(viewModel, onBack = {}, onSaved = { saved++ }) }
    }
    composeTestRule.waitForIdle()
    composeTestRule.runOnIdle { viewModel.placeAt(EPFL_LOCATION) }
    node(EventLocationScreenTestTags.NAME_FIELD).performTextInput("Stage")

    node(EventLocationScreenTestTags.SAVE_POSITION).performClick()

    composeTestRule.waitForIdle()

    composeTestRule.runOnIdle { assertEquals(1, saved) }
  }

  /** Breaks if the retry of the screen does not load the event again. */
  @Test
  fun screen_afterAFailedLoad_retryShowsTheMap() {
    val viewModel = viewModel("owner", failedReads = 1)
    composeTestRule.setContent {
      AppTheme { EventLocationScreen(viewModel, onBack = {}, onSaved = {}) }
    }
    composeTestRule.waitForIdle()

    node(MapStateScreenTestTags.RETRY).performClick()
    composeTestRule.waitForIdle()

    node(MapStateScreenTestTags.RETRY).assertDoesNotExist()
    composeTestRule.runOnIdle { assertEquals(EPFL_LOCATION, viewModel.uiState.value.cameraCenter) }
  }

  /** Breaks if the back arrow or system back leaves the screen while the place is saved. */
  @Test
  fun screen_whileSaving_backDoesNotLeave() {
    val viewModel = viewModel("owner", editGate = CompletableDeferred())
    var backs = 0
    lateinit var dispatcher: OnBackPressedDispatcher
    composeTestRule.setContent {
      dispatcher = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher
      AppTheme { EventLocationScreen(viewModel, onBack = { backs++ }, onSaved = {}) }
    }
    composeTestRule.waitForIdle()
    composeTestRule.runOnIdle { viewModel.placeAt(EPFL_LOCATION) }
    node(EventLocationScreenTestTags.NAME_FIELD).performTextInput("Stage")
    node(EventLocationScreenTestTags.SAVE_POSITION).performClick()
    node(EventLocationScreenTestTags.SAVING_INDICATOR).assertIsDisplayed()

    node(EventLocationScreenTestTags.BACK).performClick()
    composeTestRule.runOnIdle { dispatcher.onBackPressed() }

    composeTestRule.runOnIdle { assertEquals(0, backs) }
  }

  /** Breaks if the back arrow or system back no longer leaves a screen which is not saving. */
  @Test
  fun screen_whenNotSaving_backLeaves() {
    val viewModel = viewModel("owner")
    var backs = 0
    lateinit var dispatcher: OnBackPressedDispatcher
    composeTestRule.setContent {
      dispatcher = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher
      AppTheme { EventLocationScreen(viewModel, onBack = { backs++ }, onSaved = {}) }
    }
    composeTestRule.waitForIdle()

    node(EventLocationScreenTestTags.BACK).performClick()
    composeTestRule.runOnIdle { dispatcher.onBackPressed() }

    composeTestRule.runOnIdle { assertEquals(2, backs) }
  }

  /** Breaks if a member who cannot edit the event stays on the screen, or is sent back twice. */
  @Test
  fun screen_withoutPermission_callsOnBack() {
    var backs = 0
    val viewModel = viewModel("staff")
    composeTestRule.setContent {
      AppTheme { EventLocationScreen(viewModel, onBack = { backs++ }, onSaved = {}) }
    }

    composeTestRule.waitForIdle()

    composeTestRule.runOnIdle { assertEquals(1, backs) }
  }
}
