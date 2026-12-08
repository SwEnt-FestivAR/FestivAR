package com.android.festivar.ui.event.create

// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>

// Co-authored-by: Copilot App
// Co-authored-by: Claude Fable 5.1 <noreply@anthropic.com>
// Co-authored-by: Gemini <noreply@google.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Gemini <noreply@google.com>

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.viewmodel.compose.viewModel
import com.android.festivar.R
import com.android.festivar.model.map.Location
import com.android.festivar.ui.components.datetime.DateTimeRange
import com.android.festivar.ui.components.dialogs.FestivarConfirmDialog
import com.android.festivar.ui.components.dialogs.FestivarDiscardDialog
import com.android.festivar.ui.components.map.LocationSearchState
import com.android.festivar.ui.event.EVENT_IMAGE_MIME_TYPE
import com.android.festivar.ui.event.EventFields
import com.android.festivar.ui.event.EventFormColumn
import com.android.festivar.ui.event.EventFormImage
import com.android.festivar.ui.event.EventFormLabels
import com.android.festivar.ui.event.EventFormSaveBar
import com.android.festivar.ui.event.EventFormTestTags
import com.android.festivar.ui.event.EventFormTopBar
import com.android.festivar.ui.event.rememberEventImagePicker
import com.android.festivar.ui.theme.AppTheme

/** The test tags of the Create event screen only; those of its form are [EventFormTestTags]. */
object CreateEventScreenTestTags {
  const val SCREEN = "createEventScreen"
}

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

  val launchPicker = rememberEventImagePicker(viewModel, launchPhotoPicker)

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
        modifier = Modifier.testTag(EventFormTestTags.DISCARD_DIALOG),
        confirmModifier = Modifier.testTag(EventFormTestTags.DISCARD_BUTTON),
        dismissModifier = Modifier.testTag(EventFormTestTags.KEEP_EDITING_BUTTON),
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
        modifier = Modifier.testTag(EventFormTestTags.DELETE_IMAGE_CONFIRM_DIALOG),
        confirmModifier = Modifier.testTag(EventFormTestTags.DELETE_IMAGE_CONFIRM_BUTTON),
        dismissModifier = Modifier.testTag(EventFormTestTags.DELETE_IMAGE_DISMISS_BUTTON),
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
      modifier = modifier.testTag(CreateEventScreenTestTags.SCREEN),
      containerColor = MaterialTheme.colorScheme.background,
      topBar = { EventFormTopBar(createEventLabels, actions.onBack) },
      bottomBar = {
        EventFormSaveBar(
            labels = createEventLabels,
            canSubmit = state.canCreate,
            isSaving = state.isSaving,
            errorMsg = state.errorMsg,
            onSubmit = actions.onCreate,
        )
      },
  ) { padding ->
    EventFormColumn(padding) {
      EventFormImage(
          imageUrl = state.imageUrl,
          isSaving = state.isSaving,
          onPickImage = { launchPicker(EVENT_IMAGE_MIME_TYPE) },
          onDeleteImage = actions.onDeleteImageClick,
      )
      EventFields(
          name = state.name,
          nameError = state.nameError,
          range = state.range,
          timesError = state.endDateError,
          location = state.query,
          notes = state.notes,
          allowPast = false,
          enabled = !state.isSaving,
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
