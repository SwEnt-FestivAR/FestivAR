package com.android.festivar.ui.event.create

// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>

// Co-authored-by: Copilot App
// Co-authored-by: Claude Fable 5.1 <noreply@anthropic.com>
// Co-authored-by: Gemini <noreply@google.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Gemini <noreply@google.com>

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.android.festivar.R
import com.android.festivar.model.map.Location
import com.android.festivar.ui.components.datetime.DateTimeRange
import com.android.festivar.ui.components.dialogs.FestivarConfirmDialog
import com.android.festivar.ui.components.dialogs.FestivarDiscardDialog
import com.android.festivar.ui.components.map.LocationSearchState
import com.android.festivar.ui.components.map.LocationSearchTags
import com.android.festivar.ui.event.EventFields
import com.android.festivar.ui.event.EventFieldsTestTags
import com.android.festivar.ui.event.EventFormColumn
import com.android.festivar.ui.event.EventFormLabels
import com.android.festivar.ui.event.EventFormSaveBar
import com.android.festivar.ui.event.EventFormTags
import com.android.festivar.ui.event.EventFormTopBar
import com.android.festivar.ui.event.IconsType
import com.android.festivar.ui.event.ImagePlaceholderPicker
import com.android.festivar.ui.event.ImageViewer
import com.android.festivar.ui.theme.AppTheme

object CreateEventScreenTestTags {
  const val DELETE_IMAGE_BUTTON: String = "DeleteImageButton"
  const val IMAGE_PREVIEW: String = "ImagePreview"
  const val DELETE_IMAGE_CONFIRM_DIALOG = "deleteImageConfirmDialog"
  const val DELETE_IMAGE_CONFIRM_BUTTON = "deleteImageConfirmButton"
  const val DELETE_IMAGE_DISMISS_BUTTON = "deleteImageDismissButton"
  const val NAVIGATION_BUTTON = "navigationButton"
  const val TITLE = "title"
  const val NAME_FIELD = "nameField"
  const val DATES_FIELD = "datesField"
  const val START_TIME_FIELD = "startTimeField"
  const val END_TIME_FIELD = "endTimeField"
  const val LOCATION_FIELD = "locationField"
  const val LOCATION_RESULT = "locationResult"
  const val LOCATION_ATTRIBUTION = "locationAttribution"
  const val LOCATION_NO_RESULT = "locationNoResult"
  const val LOCATION_ERROR = "locationError"
  const val DESCRIPTION_FIELD = "descriptionField"
  const val NAME_ERROR = "nameError"
  const val END_DATE_ERROR = "endDateError"
  const val CREATE_BUTTON = "createButton"
  const val SAVING_INDICATOR = "createEventSaving"
  const val SAVE_ERROR = "createEventSaveError"
  const val DISCARD_DIALOG = "createEventDiscardDialog"
  const val DISCARD_BUTTON = "createEventDiscardButton"
  const val KEEP_EDITING_BUTTON = "createEventKeepEditingButton"
  const val IMAGE_SELECT_BUTTON = "imageSelectButton"
}

private val createEventFieldTags =
    EventFieldsTestTags(
        name = CreateEventScreenTestTags.NAME_FIELD,
        dates = CreateEventScreenTestTags.DATES_FIELD,
        startTime = CreateEventScreenTestTags.START_TIME_FIELD,
        endTime = CreateEventScreenTestTags.END_TIME_FIELD,
        location = CreateEventScreenTestTags.LOCATION_FIELD,
        notes = CreateEventScreenTestTags.DESCRIPTION_FIELD,
        nameError = CreateEventScreenTestTags.NAME_ERROR,
        timesError = CreateEventScreenTestTags.END_DATE_ERROR,
        locationSuggestions =
            LocationSearchTags(
                result = CreateEventScreenTestTags.LOCATION_RESULT,
                attribution = CreateEventScreenTestTags.LOCATION_ATTRIBUTION,
                noResult = CreateEventScreenTestTags.LOCATION_NO_RESULT,
                error = CreateEventScreenTestTags.LOCATION_ERROR,
            ),
    )

private val createEventFormTags =
    EventFormTags(
        title = CreateEventScreenTestTags.TITLE,
        back = CreateEventScreenTestTags.NAVIGATION_BUTTON,
        submit = CreateEventScreenTestTags.CREATE_BUTTON,
        saving = CreateEventScreenTestTags.SAVING_INDICATOR,
        saveError = CreateEventScreenTestTags.SAVE_ERROR,
    )

private val createEventLabels =
    EventFormLabels(
        title = R.string.create_event_title,
        back = R.string.create_event_back,
        submit = R.string.create_event_button,
    )

/** What the user can do on the Create event screen. Lets [CreateEventContent] stay stateless. */
class CreateEventActions(
    val onBack: () -> Unit = {},
    val onNameChange: (String) -> Unit = {},
    val onRangeChange: (DateTimeRange) -> Unit = {},
    val onLocationChange: (String) -> Unit = {},
    val onLocationSelect: (Location) -> Unit = {},
    val onLocationFocusLost: () -> Unit = {},
    val onNotesChange: (String) -> Unit = {},
    val onCreate: () -> Unit = {},
    val onDeleteImageClick: () -> Unit = {},
)

/**
 * A screen for creating events.
 *
 * @param onCreated Called once the event is saved, so the caller can leave the screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateEventScreen(
    modifier: Modifier = Modifier,
    viewModel: CreateEventViewModel = viewModel(),
    onBack: () -> Unit = {},
    onCreated: () -> Unit = {},
    launchPhotoPicker: ((String) -> Unit)? = null,
) {
  val uiState by viewModel.uiState.collectAsState()
  val locationSuggestions by viewModel.locationSuggestions.collectAsState()
  LaunchedEffect(uiState.isDiscarded) { if (uiState.isDiscarded) onBack() }
  LaunchedEffect(uiState.createdEventId) { if (uiState.createdEventId != null) onCreated() }
  BackHandler(onBack = viewModel::requestDiscard)
  LaunchedEffect(uiState.canCreateEvent) { if (!uiState.canCreateEvent) onBack() }

  val context = LocalContext.current
  val photoPicker =
      rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { viewModel.updateImage(it, context.contentResolver, context.cacheDir) }
      }
  val launchPicker = launchPhotoPicker ?: { mimeType -> photoPicker.launch(mimeType) }

  CreateEventContent(
      state = uiState,
      locationSuggestions = locationSuggestions,
      actions =
          CreateEventActions(
              onBack = viewModel::requestDiscard,
              onNameChange = viewModel::updateName,
              onRangeChange = viewModel::updateRange,
              onLocationChange = viewModel::updateLocation,
              onLocationSelect = viewModel::selectLocation,
              onLocationFocusLost = viewModel::onLocationFocusLost,
              onNotesChange = viewModel::updateNotes,
              onCreate = viewModel::createEvent,
              onDeleteImageClick = viewModel::requestDeleteImage,
          ),
      modifier = modifier,
      launchPicker = launchPicker,
  )

  if (uiState.showDiscardConfirmation) {
    FestivarDiscardDialog(
        title = stringResource(R.string.create_event_discard_title),
        onConfirm = viewModel::confirmDiscard,
        onDismiss = viewModel::cancelDiscard,
        modifier = Modifier.testTag(CreateEventScreenTestTags.DISCARD_DIALOG),
        confirmModifier = Modifier.testTag(CreateEventScreenTestTags.DISCARD_BUTTON),
        dismissModifier = Modifier.testTag(CreateEventScreenTestTags.KEEP_EDITING_BUTTON),
    )
  }

  if (uiState.showDeleteImageConfirmation) {
    FestivarConfirmDialog(
        title = stringResource(R.string.create_event_delete_image_title),
        message = stringResource(R.string.create_event_delete_image_message),
        confirmText = stringResource(R.string.create_event_image_del),
        dismissText = stringResource(R.string.create_event_delete_image_cancel),
        onConfirm = viewModel::confirmDeleteImage,
        onDismiss = viewModel::cancelDeleteImage,
        modifier = Modifier.testTag(CreateEventScreenTestTags.DELETE_IMAGE_CONFIRM_DIALOG),
        confirmModifier = Modifier.testTag(CreateEventScreenTestTags.DELETE_IMAGE_CONFIRM_BUTTON),
        dismissModifier = Modifier.testTag(CreateEventScreenTestTags.DELETE_IMAGE_DISMISS_BUTTON),
    )
  }
}

/**
 * Stateless Create event screen: draws [state] and [locationSuggestions] (the places listed under
 * the location) and reports user input through [actions].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateEventContent(
    state: CreateEventUIState,
    actions: CreateEventActions,
    modifier: Modifier = Modifier,
    locationSuggestions: LocationSearchState = LocationSearchState.Idle,
    launchPicker: ((String) -> Unit) = {},
) {
  Scaffold(
      modifier = modifier,
      containerColor = MaterialTheme.colorScheme.background,
      topBar = { EventFormTopBar(createEventLabels, createEventFormTags, actions.onBack) },
      bottomBar = {
        EventFormSaveBar(
            labels = createEventLabels,
            tags = createEventFormTags,
            canSubmit = state.canCreate,
            isSaving = state.isSaving,
            errorMsg = state.errorMsg,
            onSubmit = actions.onCreate,
        )
      },
  ) { padding ->
    EventFormColumn(padding) {
      if (state.hasImage && !state.imageUrl.isNullOrEmpty()) {
        ImageViewer(
            url = state.imageUrl,
            onEditImageClick = { launchPicker("image/*") },
            onDeleteImageClick = actions.onDeleteImageClick,
            isSaving = state.isSaving,
            hasImage = state.hasImage,
            imagePreviewTestTag = CreateEventScreenTestTags.IMAGE_PREVIEW,
            deleteImageButtonTestTag = CreateEventScreenTestTags.DELETE_IMAGE_BUTTON,
        )
      } else {
        ImagePlaceholderPicker(
            modifier =
                Modifier.padding(top = 5.dp).testTag(CreateEventScreenTestTags.IMAGE_SELECT_BUTTON),
            icon = IconsType.CAM,
            text = stringResource(R.string.create_event_image_add),
            enabled = !state.isSaving,
            onEditImageClick = { launchPicker("image/*") },
        )
      }

      Spacer(modifier = Modifier.height(14.dp))
      EventFields(
          name = state.name,
          nameError = state.nameError,
          range = state.range,
          timesError = state.endDateError,
          location = state.query,
          notes = state.notes,
          allowPast = false,
          enabled = !state.isSaving,
          testTags = createEventFieldTags,
          onNameChange = actions.onNameChange,
          onRangeChange = actions.onRangeChange,
          onLocationChange = actions.onLocationChange,
          onNotesChange = actions.onNotesChange,
          locationSuggestions = locationSuggestions,
          onLocationSelect = actions.onLocationSelect,
          onLocationFocusLost = actions.onLocationFocusLost,
      )
    }
  }
}

@Preview
@Composable
internal fun CreateEventScreenPreview() {
  AppTheme { CreateEventContent(CreateEventUIState(), CreateEventActions()) }
}
