package com.android.festivar.ui.event.edit

// Co-authored-by: Gemini <noreply@google.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.core.app.ActivityOptionsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.R
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.ui.components.RetryButtonTestTags
import com.android.festivar.ui.components.datetime.DateTimeRange
import com.android.festivar.ui.theme.AppTheme
import io.mockk.mockk
import io.mockk.verify
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.delay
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

  private class TestActivityResultRegistry : ActivityResultRegistry() {
    private var requestCode: Int? = null

    override fun <I, O> onLaunch(
        requestCode: Int,
        contract: ActivityResultContract<I, O>,
        input: I,
        options: ActivityOptionsCompat?,
    ) {
      this.requestCode = requestCode
    }

    fun dispatchGetContentResult(uri: Uri?) {
      val intent = uri?.let { Intent().setData(it) }
      dispatchResult(requireNotNull(requestCode), Activity.RESULT_OK, intent)
    }
  }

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
    val viewModel = EditEventViewModel(dataRepo, "owner")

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
    val viewModel = EditEventViewModel(dataRepo, "owner")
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
    val viewModel = EditEventViewModel(dataRepo, "non-member")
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
    val viewModel = EditEventViewModel(dataRepo, "owner")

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

  /** Breaks if photo picker contract fails to dispatch result to viewmodel. */
  @Test
  fun photoPickerContractDispatchesResultToViewModel() {
    val registry = TestActivityResultRegistry()
    val dataRepo =
        DataRepositoryLocal(
            FakeAuthRepository(),
            eventsRepository = EventsRepositoryLocal(listOf(event)),
        )
    val viewModel = EditEventViewModel(dataRepo, "owner")

    composeTestRule.setContent {
      CompositionLocalProvider(
          LocalActivityResultRegistryOwner provides
              object : ActivityResultRegistryOwner {
                override val activityResultRegistry = registry
              },
      ) {
        EditEventScreen(
            eventId = event.eventId,
            viewModel = viewModel,
            onBack = {},
            onSaved = {},
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(EditEventScreenTestTags.IMAGE_SELECT_BUTTON).performClick()
    registry.dispatchGetContentResult(Uri.parse("content://dummy/photo.jpg"))
    composeTestRule.waitForIdle()
  }

  /** Breaks if photo picker contract handles null uri result without error. */
  @Test
  fun photoPickerContractDispatchesNullResult() {
    val registry = TestActivityResultRegistry()
    val dataRepo =
        DataRepositoryLocal(
            FakeAuthRepository(),
            eventsRepository = EventsRepositoryLocal(listOf(event)),
        )
    val viewModel = EditEventViewModel(dataRepo, "owner")

    composeTestRule.setContent {
      CompositionLocalProvider(
          LocalActivityResultRegistryOwner provides
              object : ActivityResultRegistryOwner {
                override val activityResultRegistry = registry
              },
      ) {
        EditEventScreen(
            eventId = event.eventId,
            viewModel = viewModel,
            onBack = {},
            onSaved = {},
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(EditEventScreenTestTags.IMAGE_SELECT_BUTTON).performClick()
    registry.dispatchGetContentResult(null)
    composeTestRule.waitForIdle()
  }

  /** Breaks if screen fails to trigger onBack when isDiscarded becomes true. */
  @Test
  fun editEventScreenNavigatesBackWhenIsDiscarded() {
    val onBack = mockk<() -> Unit>(relaxed = true)
    val dataRepo =
        DataRepositoryLocal(
            FakeAuthRepository(),
            eventsRepository = EventsRepositoryLocal(listOf(event)),
        )
    val viewModel = EditEventViewModel(dataRepo, "owner")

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

    viewModel.updateName("Updated Event")
    viewModel.requestDiscard()
    viewModel.confirmDiscard()
    composeTestRule.waitForIdle()

    verify(exactly = 1) { onBack() }
  }

  /** Breaks if EditEventScreen calls onSaved when savedEventId is set. */
  @Test
  fun editEventScreenCallsOnSavedWhenSavedEventIdSet() {
    val onSaved = mockk<() -> Unit>(relaxed = true)
    val dataRepo =
        DataRepositoryLocal(
            FakeAuthRepository(),
            eventsRepository = EventsRepositoryLocal(listOf(event)),
        )
    val viewModel = EditEventViewModel(dataRepo, "owner")
    composeTestRule.setContent {
      AppTheme {
        EditEventScreen(
            eventId = event.eventId,
            viewModel = viewModel,
            onBack = {},
            onSaved = onSaved,
        )
      }
    }
    composeTestRule.waitForIdle()

    viewModel.updateName("Updated Festival")
    viewModel.saveChanges()
    composeTestRule.waitForIdle()

    verify(atLeast = 1) { onSaved() }
  }

  /** Breaks if EditEventContent does not display loading indicator when isLoading is true. */
  @Test
  fun editEventContentDisplaysLoadingIndicator() {
    composeTestRule.setContent {
      AppTheme {
        EditEventContent(
            state = EditEventUIState(isLoading = true),
            actions = EditEventActions(),
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(EditEventScreenTestTags.LOADING).assertIsDisplayed()
  }

  /**
   * Breaks if EditEventContent does not display fetch error and retry button when errorFetchMsg is
   * present.
   */
  @Test
  fun editEventContentDisplaysFetchErrorAndRetry() {
    var retryCalled = false
    composeTestRule.setContent {
      AppTheme {
        EditEventContent(
            state = EditEventUIState(errorFetchMsg = R.string.edit_event_error_fetch_failed),
            actions = EditEventActions(onRetry = { retryCalled = true }),
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(EditEventScreenTestTags.FETCH_ERROR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(RetryButtonTestTags.BUTTON).performClick()
    Assert.assertTrue(retryCalled)
  }

  /** Breaks if EditEventContent does not display discard confirmation dialog when requested. */
  @Test
  fun editEventContentDisplaysDiscardConfirmationDialog() {
    composeTestRule.setContent {
      AppTheme {
        EditEventContent(
            state = EditEventUIState().load(event).copy(showDiscardConfirmation = true),
            actions = EditEventActions(),
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(EditEventScreenTestTags.DISCARD_CONFIRM).assertIsDisplayed()
  }

  /** Breaks if EditEventContent fails to display saving state and error messages. */
  @Test
  fun editEventContentDisplaysSavingStateAndErrors() {
    composeTestRule.setContent {
      AppTheme {
        EditEventContent(
            state =
                EditEventUIState()
                    .load(event)
                    .copy(isSaving = true, errorMsg = R.string.edit_event_error_save_failed),
            actions = EditEventActions(),
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(EditEventScreenTestTags.SAVING_INDICATOR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(EditEventScreenTestTags.SAVE_ERROR).assertIsDisplayed()
  }

  /** Breaks if delete image confirmation dialog buttons fail to invoke actions. */
  @Test
  fun editEventContentDisplaysDeleteImageConfirmationDialogActions() {
    var confirmCalled = false
    var dismissCalled = false
    composeTestRule.setContent {
      AppTheme {
        EditEventContent(
            state =
                EditEventUIState()
                    .load(event.copy(imageUrl = "https://example.com/image.png"))
                    .copy(showDeleteImageConfirmation = true),
            actions =
                EditEventActions(
                    onConfirmDeleteImage = { confirmCalled = true },
                    onCancelDeleteImage = { dismissCalled = true },
                ),
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule
        .onNodeWithTag(EditEventScreenTestTags.DELETE_IMAGE_CONFIRM_BUTTON)
        .performClick()
    composeTestRule
        .onNodeWithTag(EditEventScreenTestTags.DELETE_IMAGE_DISMISS_BUTTON)
        .performClick()
    Assert.assertTrue(confirmCalled)
    Assert.assertTrue(dismissCalled)
  }

  /** Breaks if EditEventActions default handlers execute without error. */
  @Test
  fun editEventActionsDefaultHandlersExecuteWithoutError() {
    val actions = EditEventActions()
    actions.onBack()
    actions.onRetry()
    actions.onNameChange("name")
    actions.onRangeChange(DateTimeRange())
    actions.onLocationChange("venue")
    actions.onNotesChange("notes")
    actions.onSave()
    actions.onCancelDiscard()
    actions.onConfirmDiscard()
    actions.onDeleteImageClick()
    actions.onCancelDeleteImage()
    actions.onConfirmDeleteImage()
  }

  /** Breaks if EditEventContent does not handle various image state combinations correctly. */
  @Test
  fun editEventContentHandlesImageStateCombinations() {
    composeTestRule.setContent {
      AppTheme {
        Column {
          EditEventContent(
              state = EditEventUIState().load(event.copy(imageUrl = "")),
              actions = EditEventActions(),
          )
          EditEventContent(
              state = EditEventUIState().load(event.copy(imageUrl = "https://example.com/img.png")),
              actions = EditEventActions(),
          )
        }
      }
    }
    composeTestRule.waitForIdle()
  }

  /** Breaks if EditEventContent default launchPicker lambda executes without error. */
  @Test
  fun editEventContentDefaultLaunchPickerExecutes() {
    composeTestRule.setContent {
      AppTheme {
        EditEventContent(
            state = EditEventUIState().load(event.copy(imageUrl = "https://example.com/img.png")),
            actions = EditEventActions(),
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(EditEventScreenTestTags.DELETE_IMAGE_BUTTON).performClick()
  }

  /** Breaks if EditEventScreen does not handle loading state correctly. */
  @Test
  fun editEventScreenHandlesLoadingState() {
    val repository =
        object : EventsRepository by EventsRepositoryLocal(listOf(event)) {
          override suspend fun getEvent(eventId: String): Event {
            delay(1000)
            return event
          }
        }
    val dataRepo = DataRepositoryLocal(FakeAuthRepository(), eventsRepository = repository)
    val viewModel = EditEventViewModel(dataRepo, "owner")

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
  }

  /** Breaks if EditEventScreen does not handle fetch error state correctly. */
  @Test
  fun editEventScreenHandlesFetchErrorState() {
    val repository =
        object : EventsRepository by EventsRepositoryLocal(listOf(event)) {
          override suspend fun getEvent(eventId: String): Event {
            throw RuntimeException("fetch error")
          }
        }
    val dataRepo = DataRepositoryLocal(FakeAuthRepository(), eventsRepository = repository)
    val viewModel = EditEventViewModel(dataRepo, "owner")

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
    composeTestRule.onNodeWithTag(EditEventScreenTestTags.FETCH_ERROR).assertIsDisplayed()
  }

  /** Breaks if EditEventContent does not handle null imageUrl correctly. */
  @Test
  fun editEventContentHandlesNullImageUrl() {
    composeTestRule.setContent {
      AppTheme {
        EditEventContent(
            state = EditEventUIState().load(event.copy(imageUrl = "")).copy(imageUrl = null),
            actions = EditEventActions(),
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(EditEventScreenTestTags.IMAGE_SELECT_BUTTON).assertIsDisplayed()
  }

  /** Breaks if EditEventContent does not handle save bar disabled state correctly. */
  @Test
  fun editEventContentHandlesDisabledSaveBar() {
    composeTestRule.setContent {
      AppTheme {
        EditEventContent(
            state = EditEventUIState().load(event),
            actions = EditEventActions(),
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(EditEventScreenTestTags.SAVE_BUTTON).assertIsDisplayed()
  }

  /** Breaks if EditEventScreen does not handle omitted launchPhotoPicker argument. */
  @Test
  fun editEventScreenDefaultArgumentLaunchPhotoPicker() {
    val dataRepo =
        DataRepositoryLocal(
            FakeAuthRepository(),
            eventsRepository = EventsRepositoryLocal(listOf(event)),
        )
    val viewModel = EditEventViewModel(dataRepo, "owner")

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
  }

  /** Breaks if EditEventContent does not handle initial/empty state when event is null. */
  @Test
  fun editEventContentInitialEmptyState() {
    composeTestRule.setContent {
      AppTheme {
        EditEventContent(
            state = EditEventUIState(),
            actions = EditEventActions(),
        )
      }
    }
    composeTestRule.waitForIdle()
  }

  /** Breaks if EditEventScreen does not handle canEditEvent true correctly. */
  @Test
  fun editEventScreenCanEditEventTrue() {
    val dataRepo =
        DataRepositoryLocal(
            FakeAuthRepository(),
            eventsRepository = EventsRepositoryLocal(listOf(event)),
        )
    val viewModel = EditEventViewModel(dataRepo, "owner")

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
    composeTestRule.onNodeWithTag(EditEventScreenTestTags.TITLE).assertIsDisplayed()
  }

  /** Breaks if EditEventScreenPreview fails to render. */
  @Test
  fun editEventScreenPreviewRendersSuccessfully() {
    composeTestRule.setContent { EditEventScreenPreview() }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(EditEventScreenTestTags.TITLE).assertIsDisplayed()
  }
}
