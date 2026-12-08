package com.android.festivar.ui.event.edit

// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Gemini <noreply@google.com>

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.festivar.R
import com.android.festivar.model.event.Event
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.ui.components.RetryButton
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
import java.time.ZoneId
import java.time.ZonedDateTime

/** The test tags of the Edit event screen only; those of its form are [EventFormTestTags]. */
object EditEventScreenTestTags {
  const val SCREEN = "editEventScreen"
  const val LOADING = "editEventLoading"
  const val FETCH_ERROR = "editEventFetchError"
}

private val editEventLabels =
    EventFormLabels(
        title = R.string.edit_event_title,
        back = R.string.edit_event_back,
        submit = R.string.edit_event_button_save,
    )

/** Callbacks handled by the Edit event screen. */
class EditEventActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onNameChange: (String) -> Unit = {},
    val onRangeChange: (DateTimeRange) -> Unit = {},
    val onLocationChange: (String) -> Unit = {},
    val onLocationSelect: (Location) -> Unit = {},
    val onLocationFocusLost: () -> Unit = {},
    val onNotesChange: (String) -> Unit = {},
    val onSave: () -> Unit = {},
    val onCancelDiscard: () -> Unit = {},
    val onConfirmDiscard: () -> Unit = {},
    val onDeleteImageClick: () -> Unit = {},
    val onCancelDeleteImage: () -> Unit = {},
    val onConfirmDeleteImage: () -> Unit = {},
)

/**
 * Observes the edit form and reports completion through [onSaved] or [onBack]. Also calls [onBack]
 * when the current user is not allowed to edit the event.
 */
@Composable
fun EditEventScreen(
    eventId: String,
    viewModel: EditEventViewModel,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    modifier: Modifier = Modifier,
    launchPhotoPicker: ((String) -> Unit)? = null,
) {
  val uiState by viewModel.uiState.collectAsState()
  val locationSuggestions by viewModel.locationSuggestions.collectAsState()

  LaunchedEffect(eventId) { viewModel.fetchEvent(eventId) }
  LaunchedEffect(uiState.isDiscarded) { if (uiState.isDiscarded) onBack() }
  LaunchedEffect(uiState.savedEventId) { if (uiState.savedEventId != null) onSaved() }
  BackHandler(onBack = viewModel::requestDiscard)
  val canEditEvent = uiState.canEditEvent
  LaunchedEffect(canEditEvent) { if (!canEditEvent) onBack() }

  val launchPicker = rememberEventImagePicker(viewModel, launchPhotoPicker)

  EditEventContent(
      state = uiState,
      locationSuggestions = locationSuggestions,
      actions =
          EditEventActions(
              onBack = viewModel::requestDiscard,
              onRetry = { viewModel.fetchEvent(eventId) },
              onNameChange = viewModel::updateName,
              onRangeChange = viewModel::updateRange,
              onLocationChange = viewModel::updateLocation,
              onLocationSelect = viewModel::selectLocation,
              onLocationFocusLost = viewModel::onLocationFocusLost,
              onNotesChange = viewModel::updateNotes,
              onSave = viewModel::saveChanges,
              onCancelDiscard = viewModel::cancelDiscard,
              onConfirmDiscard = viewModel::confirmDiscard,
              onDeleteImageClick = viewModel::requestDeleteImage,
              onCancelDeleteImage = viewModel::cancelDeleteImage,
              onConfirmDeleteImage = viewModel::confirmDeleteImage,
          ),
      modifier = modifier,
      launchPicker = launchPicker,
  )
}

/**
 * Stateless edit form. All visible state and user actions come from [state], [locationSuggestions]
 * (the places listed under the location) and [actions].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditEventContent(
    state: EditEventUIState,
    actions: EditEventActions,
    modifier: Modifier = Modifier,
    locationSuggestions: LocationSearchState = LocationSearchState.Idle,
    launchPicker: ((String) -> Unit) = {},
) {
  Scaffold(
      modifier = modifier.testTag(EditEventScreenTestTags.SCREEN),
      containerColor = MaterialTheme.colorScheme.background,
      topBar = { EventFormTopBar(editEventLabels, actions.onBack) },
      bottomBar = {
        if (state.event != null) {
          EventFormSaveBar(
              labels = editEventLabels,
              canSubmit = state.canSave,
              isSaving = state.isSaving,
              errorMsg = state.errorMsg,
              onSubmit = actions.onSave,
          )
        }
      },
  ) { padding ->
    when {
      state.event != null ->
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
                allowPast = true,
                enabled = !state.isSaving,
                onNameChange = actions.onNameChange,
                onRangeChange = actions.onRangeChange,
                onLocationChange = actions.onLocationChange,
                locationSuggestions = locationSuggestions,
                onLocationSelect = actions.onLocationSelect,
                onLocationFocusLost = actions.onLocationFocusLost,
                onNotesChange = actions.onNotesChange,
            )
          }
      state.isLoading ->
          Box(
              modifier = Modifier.fillMaxSize().padding(padding),
              contentAlignment = Alignment.Center,
          ) {
            CircularProgressIndicator(
                modifier = Modifier.testTag(EditEventScreenTestTags.LOADING),
            )
          }
      state.errorFetchMsg != null ->
          Box(
              modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
              contentAlignment = Alignment.Center,
          ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                  text = stringResource(state.errorFetchMsg),
                  color = MaterialTheme.colorScheme.error,
                  style = MaterialTheme.typography.bodyMedium,
                  textAlign = TextAlign.Center,
                  modifier = Modifier.testTag(EditEventScreenTestTags.FETCH_ERROR),
              )
              RetryButton(onClick = actions.onRetry)
            }
          }
    }
  }

  if (state.showDiscardConfirmation) {
    FestivarDiscardDialog(
        title = stringResource(R.string.edit_event_discard_title),
        onConfirm = actions.onConfirmDiscard,
        onDismiss = actions.onCancelDiscard,
        modifier = Modifier.testTag(EventFormTestTags.DISCARD_DIALOG),
        confirmModifier = Modifier.testTag(EventFormTestTags.DISCARD_BUTTON),
        dismissModifier = Modifier.testTag(EventFormTestTags.KEEP_EDITING_BUTTON),
    )
  }

  if (state.showDeleteImageConfirmation) {
    FestivarConfirmDialog(
        title = stringResource(R.string.create_event_delete_image_title),
        message = stringResource(R.string.create_event_delete_image_message),
        confirmText = stringResource(R.string.create_event_image_del),
        dismissText = stringResource(R.string.create_event_delete_image_cancel),
        onConfirm = actions.onConfirmDeleteImage,
        onDismiss = actions.onCancelDeleteImage,
        modifier = Modifier.testTag(EventFormTestTags.DELETE_IMAGE_CONFIRM_DIALOG),
        confirmModifier = Modifier.testTag(EventFormTestTags.DELETE_IMAGE_CONFIRM_BUTTON),
        dismissModifier = Modifier.testTag(EventFormTestTags.DELETE_IMAGE_DISMISS_BUTTON),
    )
  }
}

@Preview(showBackground = true)
@Composable
internal fun EditEventScreenPreview() {
  val zone = ZoneId.of("Europe/Zurich")
  val event =
      Event(
          eventId = "preview-event",
          ownerId = "owner",
          title = "Balelec",
          description = "Annual music festival by the lake.",
          startDate = ZonedDateTime.of(2037, 10, 17, 16, 0, 0, 0, zone),
          endDate = ZonedDateTime.of(2037, 10, 18, 2, 0, 0, 0, zone),
          location = Location("Parc de Vidy", GeoPosition(46.5137, 6.6012)),
      )

  AppTheme {
    EditEventContent(state = EditEventUIState().load(event), actions = EditEventActions())
  }
}
