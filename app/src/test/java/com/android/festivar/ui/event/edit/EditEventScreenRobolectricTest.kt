package com.android.festivar.ui.event.edit

// Co-authored-by: Gemini <noreply@google.com>

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.ui.theme.AppTheme
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Unit tests for [EditEventScreen] running on Robolectric to ensure code coverage. */
@RunWith(AndroidJUnit4::class)
class EditEventScreenRobolectricTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val event =
      Event(
          eventId = "test-event",
          ownerId = "owner",
          title = "Festival",
          description = "Original notes",
          startDate =
              ZonedDateTime.of(
                  LocalDate.now().plusDays(2),
                  LocalTime.of(16, 0),
                  ZoneId.of("Europe/Zurich"),
              ),
          endDate =
              ZonedDateTime.of(
                  LocalDate.now().plusDays(3),
                  LocalTime.of(10, 0),
                  ZoneId.of("Europe/Zurich"),
              ),
          location = Location("Parc de Vidy", GeoPosition(0.0, 0.0)),
      )

  /** Breaks if the edit event screen preview shows core elements. */
  @Test
  fun editEventScreenPreviewShowsCoreElements() {
    composeTestRule.setContent {
      AppTheme {
        EditEventContent(
            state = EditEventUIState().load(event),
            actions = EditEventActions(),
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(EditEventScreenTestTags.TITLE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(EditEventScreenTestTags.NAME_FIELD).assertIsDisplayed()
    composeTestRule.onNodeWithTag(EditEventScreenTestTags.SAVE_BUTTON).assertIsDisplayed()
  }

  /** Breaks if image viewer and delete button display when an image is present. */
  @Test
  fun editEventScreenDisplaysImageViewerWhenImageIsPresent() {
    val state = EditEventUIState().load(event.copy(imageUrl = "https://example.com/image.png"))
    composeTestRule.setContent {
      AppTheme {
        EditEventContent(
            state = state,
            actions = EditEventActions(),
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(EditEventScreenTestTags.DELETE_IMAGE_BUTTON).assertIsDisplayed()
  }

  /** Breaks if image select button displays when no image is set. */
  @Test
  fun editEventScreenDisplaysImageSelectButtonWhenNoImage() {
    val state = EditEventUIState().load(event.copy(imageUrl = ""))
    composeTestRule.setContent {
      AppTheme {
        EditEventContent(
            state = state,
            actions = EditEventActions(),
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(EditEventScreenTestTags.IMAGE_SELECT_BUTTON).assertIsDisplayed()
  }

  /** Breaks if delete image confirmation dialog displays when requested. */
  @Test
  fun editEventScreenDisplaysDeleteImageConfirmationDialog() {
    val state =
        EditEventUIState()
            .load(event.copy(imageUrl = "https://example.com/image.png"))
            .copy(showDeleteImageConfirmation = true)
    composeTestRule.setContent {
      AppTheme {
        EditEventContent(
            state = state,
            actions = EditEventActions(),
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule
        .onNodeWithTag(EditEventScreenTestTags.DELETE_IMAGE_CONFIRM_DIALOG)
        .assertIsDisplayed()
  }

  /** Breaks if EditEventScreen does not fetch event and render content. */
  @Test
  fun editEventScreenFetchesEventAndRenders() {
    val dataRepo =
        DataRepositoryLocal(
            FakeAuthRepository(),
            eventsRepository = EventsRepositoryLocal(listOf(event)),
        )
    val viewModel = EditEventViewModel(dataRepo, { "owner" })

    composeTestRule.setContent {
      AppTheme {
        EditEventScreen(
            eventId = event.eventId,
            viewModel = viewModel,
            onBack = {},
            onSaved = {},
            launchPhotoPicker = {},
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(EditEventScreenTestTags.TITLE).assertIsDisplayed()
  }

  /** Breaks if EditEventScreen does not invoke launchPhotoPicker when image select is clicked. */
  @Test
  fun editEventScreenInvokesLaunchPhotoPicker() {
    val dataRepo =
        DataRepositoryLocal(
            FakeAuthRepository(),
            eventsRepository = EventsRepositoryLocal(listOf(event)),
        )
    val viewModel = EditEventViewModel(dataRepo, { "owner" })
    var launchedMimeType: String? = null

    composeTestRule.setContent {
      AppTheme {
        EditEventScreen(
            eventId = event.eventId,
            viewModel = viewModel,
            onBack = {},
            onSaved = {},
            launchPhotoPicker = { mimeType -> launchedMimeType = mimeType },
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(EditEventScreenTestTags.IMAGE_SELECT_BUTTON).assertIsDisplayed()
    composeTestRule.onNodeWithTag(EditEventScreenTestTags.IMAGE_SELECT_BUTTON).performClick()
    Assert.assertEquals("image/*", launchedMimeType)
  }

  /** Breaks if EditEventScreen does not call onBack when user cannot edit event. */
  @Test
  fun editEventScreenNavigatesBackWhenCannotEdit() {
    val dataRepo =
        DataRepositoryLocal(
            FakeAuthRepository(),
            eventsRepository = EventsRepositoryLocal(listOf(event)),
        )
    val viewModel = EditEventViewModel(dataRepo, { "non-member" })
    var backCalled = false

    composeTestRule.setContent {
      AppTheme {
        EditEventScreen(
            eventId = event.eventId,
            viewModel = viewModel,
            onBack = { backCalled = true },
            onSaved = {},
        )
      }
    }
    composeTestRule.waitForIdle()
    Assert.assertTrue(backCalled)
  }

  /** Breaks if EditEventScreen runs with default photo picker when launchPhotoPicker is null. */
  @Test
  fun editEventScreenRunsWithDefaultPhotoPicker() {
    val dataRepo =
        DataRepositoryLocal(
            FakeAuthRepository(),
            eventsRepository = EventsRepositoryLocal(listOf(event)),
        )
    val viewModel = EditEventViewModel(dataRepo, { "owner" })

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
    composeTestRule.onNodeWithTag(EditEventScreenTestTags.IMAGE_SELECT_BUTTON).assertIsDisplayed()
  }
}
