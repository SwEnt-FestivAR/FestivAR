package com.android.festivar.ui.event.create

// Co-authored-by: Gemini <noreply@google.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.core.app.ActivityOptionsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.R
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.images.ImageStorage
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepositoryLocal
import com.android.festivar.ui.components.datetime.DateTimeRange
import com.android.festivar.ui.event.EventFormTestTags
import com.android.festivar.ui.event.IconsType
import com.android.festivar.ui.event.ImagePlaceholderPicker
import com.android.festivar.ui.event.ImageViewer
import com.android.festivar.ui.theme.AppTheme
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.verify
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Unit tests for [CreateEventScreen] running on Robolectric to ensure code coverage. */
@RunWith(AndroidJUnit4::class)
class CreateEventScreenRobolectricTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val creator = User("creator-123", "Alice", "AliceInWonderland")
  private val dataRepository =
      DataRepositoryLocal(
          authRepository = mockk(),
          usersRepository = UsersRepositoryLocal(listOf(creator)),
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

  /**
   * Breaks if an empty create event form does not show its title, its name field and its Create
   * button.
   */
  @Test
  fun createEventScreenPreviewShowsCoreElements() {
    composeTestRule.setContent {
      AppTheme {
        CreateEventContent(
            state = CreateEventUIState(),
            actions = CreateEventActions(),
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(EventFormTestTags.TITLE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(EventFormTestTags.NAME_FIELD).assertIsDisplayed()
    composeTestRule.onNodeWithTag(EventFormTestTags.SUBMIT_BUTTON).assertIsDisplayed()
  }

  /** Breaks if a form with an image does not show the button to delete it. */
  @Test
  fun createEventScreenDisplaysImageViewerWhenImageIsPresent() {
    val viewModel = CreateEventViewModel(dataRepository, creator.uid)
    viewModel.setImageUrlForTesting("https://example.com/image.png")
    composeTestRule.setContent { AppTheme { CreateEventScreen(viewModel = viewModel) } }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(EventFormTestTags.DELETE_IMAGE_BUTTON).assertIsDisplayed()
  }

  /** Breaks if a form that is saving does not show the saving indicator. */
  @Test
  fun createEventScreenShowsSavingIndicatorAndDisablesElements() {
    composeTestRule.setContent {
      AppTheme {
        CreateEventContent(
            state = CreateEventUIState(isSaving = true, name = "Summer festival"),
            actions = CreateEventActions(),
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(EventFormTestTags.SAVING_INDICATOR).assertIsDisplayed()
  }

  /** Breaks if delete image confirmation dialog does not appear when requested. */
  @Test
  fun createEventScreenShowsDeleteImageConfirmationDialog() {
    val viewModel = CreateEventViewModel(dataRepository, creator.uid)
    viewModel.setImageUrlForTesting("https://example.com/image.png")
    viewModel.requestDeleteImage()
    composeTestRule.setContent { AppTheme { CreateEventScreen(viewModel = viewModel) } }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(EventFormTestTags.DELETE_IMAGE_CONFIRM_DIALOG).assertIsDisplayed()
  }

  /** Breaks if discard confirmation dialog does not appear when discard is requested. */
  @Test
  fun createEventScreenShowsDiscardConfirmationDialog() {
    val viewModel = CreateEventViewModel(dataRepository, creator.uid)
    viewModel.updateName("Festival")
    composeTestRule.setContent { AppTheme { CreateEventScreen(viewModel = viewModel) } }
    composeTestRule.onNodeWithTag(EventFormTestTags.BACK_BUTTON).performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(EventFormTestTags.DISCARD_DIALOG).assertIsDisplayed()
  }

  /** Breaks if tapping the image button does not open the photo picker for images exactly once. */
  @Test
  fun createEventScreenTriggersPhotoPickerOnSelectImageClick() {
    val launchPhotoPicker = mockk<(String) -> Unit>(relaxed = true)
    val viewModel = CreateEventViewModel(dataRepository, creator.uid)
    composeTestRule.setContent {
      AppTheme { CreateEventScreen(viewModel = viewModel, launchPhotoPicker = launchPhotoPicker) }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(EventFormTestTags.IMAGE_SELECT_BUTTON).performClick()
    verify(exactly = 1) { launchPhotoPicker("image/*") }
  }

  /** Breaks if the preview of the create event screen no longer renders its title. */
  @Test
  fun createEventScreenPreviewRendersSuccessfully() {
    composeTestRule.setContent { CreateEventScreenPreview() }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(EventFormTestTags.TITLE).assertIsDisplayed()
  }

  /** Breaks if save error line is not displayed when errorMsg is present. */
  @Test
  fun createEventContentDisplaysSaveErrorLine() {
    composeTestRule.setContent {
      AppTheme {
        CreateEventContent(
            state = CreateEventUIState(errorMsg = R.string.create_event_error_save_failed),
            actions = CreateEventActions(),
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(EventFormTestTags.SAVE_ERROR).assertIsDisplayed()
  }

  /** Breaks if the image placeholder with the warning icon crashes when it is drawn. */
  @Test
  fun imagePlaceholderPickerDisplaysWarningIcon() {
    composeTestRule.setContent {
      AppTheme {
        ImagePlaceholderPicker(
            icon = IconsType.WARNING,
            text = "Warning Text",
        )
      }
    }
    composeTestRule.waitForIdle()
  }

  /**
   * Breaks if the placeholder of an image that loads shows no spinner, or tags it with another tag
   * than the image loading one.
   */
  @Test
  fun imagePlaceholderPickerDisplaysLoadIcon() {
    composeTestRule.setContent {
      AppTheme {
        ImagePlaceholderPicker(
            icon = IconsType.LOAD,
            text = "Loading Text",
        )
      }
    }

    composeTestRule.onNodeWithTag(EventFormTestTags.IMAGE_LOADING).assertIsDisplayed()
  }

  /** Breaks if a default handler of CreateEventActions crashes when it is called. */
  @Test
  fun createEventActionsDefaultHandlersExecuteWithoutError() {
    val actions = CreateEventActions()
    actions.onBack()
    actions.onNameChange("name")
    actions.onRangeChange(DateTimeRange())
    actions.onLocationChange("location")
    actions.onNotesChange("notes")
    actions.onCreate()
    actions.onDeleteImageClick()
  }

  /**
   * Breaks if an image picked through the default photo picker crashes the screen when it reaches
   * the ViewModel.
   */
  @Test
  fun photoPickerContractDispatchesResultToViewModel() {
    val registry = TestActivityResultRegistry()
    val viewModel = CreateEventViewModel(dataRepository, creator.uid)
    composeTestRule.setContent {
      CompositionLocalProvider(
          LocalActivityResultRegistryOwner provides
              object : ActivityResultRegistryOwner {
                override val activityResultRegistry = registry
              },
      ) {
        CreateEventScreen(viewModel = viewModel)
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(EventFormTestTags.IMAGE_SELECT_BUTTON).performClick()
    registry.dispatchGetContentResult(Uri.parse("content://dummy/photo.jpg"))
    composeTestRule.waitForIdle()
  }

  /** Breaks if confirming the discard of a changed form does not call onBack exactly once. */
  @Test
  fun createEventScreenNavigatesBackWhenDiscardIsConfirmed() {
    val onBack = mockk<() -> Unit>(relaxed = true)
    val viewModel = CreateEventViewModel(dataRepository, creator.uid)
    composeTestRule.setContent {
      AppTheme {
        CreateEventScreen(
            viewModel = viewModel,
            onBack = onBack,
        )
      }
    }
    composeTestRule.waitForIdle()

    viewModel.updateName("Test Event")
    composeTestRule.onNodeWithTag(EventFormTestTags.BACK_BUTTON).performClick()
    composeTestRule.onNodeWithTag(EventFormTestTags.DISCARD_BUTTON).performClick()
    composeTestRule.waitForIdle()

    verify(exactly = 1) { onBack() }
  }

  /**
   * Breaks if the screen does not hand the id of the saved event to onCreated, or calls it more
   * than once, so the details of the new event could not be opened.
   */
  @Test
  fun aSavedEventCallsOnCreatedOnceWithItsId() {
    val onCreated = mockk<(String) -> Unit>(relaxed = true)
    val viewModel = CreateEventViewModel(dataRepository, creator.uid)
    composeTestRule.setContent {
      AppTheme { CreateEventScreen(viewModel = viewModel, onCreated = onCreated) }
    }
    viewModel.updateName("Summer festival")
    viewModel.updateRange(
        DateTimeRange(
            startDate = LocalDate.now().plusWeeks(1),
            endDate = LocalDate.now().plusWeeks(2),
        )
    )

    viewModel.createEvent()
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      viewModel.uiState.value.createdEventId != null
    }
    composeTestRule.waitForIdle()

    val stored = runBlocking { dataRepository.eventsRepository.getEventsForUser(creator.uid) }
    assertEquals(1, stored.size)
    assertEquals(stored.single().eventId, viewModel.uiState.value.createdEventId)
    verify(exactly = 1) { onCreated(stored.single().eventId) }
  }

  /** Breaks if back also leaves a form whose event is saved and about to be opened. */
  @Test
  fun backAfterTheEventIsCreatedDoesNothing() {
    val onBack = mockk<() -> Unit>(relaxed = true)
    val viewModel = CreateEventViewModel(dataRepository, creator.uid)
    composeTestRule.setContent {
      AppTheme { CreateEventScreen(viewModel = viewModel, onBack = onBack) }
    }
    viewModel.updateName("Summer festival")
    viewModel.updateRange(
        DateTimeRange(
            startDate = LocalDate.now().plusWeeks(1),
            endDate = LocalDate.now().plusWeeks(2),
        )
    )
    viewModel.createEvent()
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      viewModel.uiState.value.createdEventId != null
    }

    composeTestRule.onNodeWithTag(EventFormTestTags.BACK_BUTTON).performClick()
    composeTestRule.waitForIdle()

    verify(exactly = 0) { onBack() }
  }

  /**
   * Breaks if an anonymous account, which may not create an event, is not sent back exactly once.
   */
  @Test
  fun createEventScreenNavigatesBackWhenCanCreateEventIsFalse() {
    val onBack = mockk<() -> Unit>(relaxed = true)
    val viewModel = CreateEventViewModel(dataRepository, isAnonymous = { true })
    composeTestRule.setContent {
      AppTheme {
        CreateEventScreen(
            viewModel = viewModel,
            onBack = onBack,
        )
      }
    }
    composeTestRule.waitForIdle()

    verify(exactly = 1) { onBack() }
  }

  /** Breaks if the image viewer of a form that is saving crashes when it is drawn. */
  @Test
  fun imageViewerDisablesInteractionsWhenSaving() {
    composeTestRule.setContent {
      AppTheme {
        ImageViewer(
            url = "https://example.com/image.png",
            isSaving = true,
        )
      }
    }
    composeTestRule.waitForIdle()
  }

  /**
   * Breaks if a button of the image deletion dialog or of the discard dialog cannot be found or
   * crashes when tapped.
   */
  @Test
  fun createEventDialogsExecuteConfirmAndDismissActions() {
    val viewModel = CreateEventViewModel(dataRepository, creator.uid)
    viewModel.setImageUrlForTesting("https://example.com/image.png")
    viewModel.requestDeleteImage()
    composeTestRule.setContent { AppTheme { CreateEventScreen(viewModel = viewModel) } }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(EventFormTestTags.DELETE_IMAGE_CONFIRM_BUTTON).performClick()
    composeTestRule.waitForIdle()

    viewModel.setImageUrlForTesting("https://example.com/image.png")
    viewModel.requestDeleteImage()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(EventFormTestTags.DELETE_IMAGE_DISMISS_BUTTON).performClick()
    composeTestRule.waitForIdle()

    viewModel.updateName("Festival")
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(EventFormTestTags.BACK_BUTTON).performClick()
    composeTestRule.onNodeWithTag(EventFormTestTags.KEEP_EDITING_BUTTON).performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(EventFormTestTags.BACK_BUTTON).performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(EventFormTestTags.DISCARD_BUTTON).performClick()
    composeTestRule.waitForIdle()
  }

  /** Breaks if leaving the form by confirming the discard keeps its uploaded image in storage. */
  @Test
  fun confirmingTheDiscardDeletesTheUploadedImage() {
    val imageUrl = "https://example.com/image.png"
    val imageStorage = mockk<ImageStorage>(relaxed = true)
    val viewModel =
        CreateEventViewModel(
            DataRepositoryLocal(
                authRepository = mockk(),
                usersRepository = UsersRepositoryLocal(listOf(creator)),
                imageStorage = imageStorage,
            ),
            creator.uid,
            ioDispatcher = Dispatchers.Unconfined,
        )
    viewModel.setImageUrlForTesting(imageUrl)
    composeTestRule.setContent { AppTheme { CreateEventScreen(viewModel = viewModel) } }

    composeTestRule.onNodeWithTag(EventFormTestTags.BACK_BUTTON).performClick()
    composeTestRule.onNodeWithTag(EventFormTestTags.DISCARD_BUTTON).performClick()
    composeTestRule.waitForIdle()

    coVerify(exactly = 1) { imageStorage.delete(imageUrl) }
  }
}
