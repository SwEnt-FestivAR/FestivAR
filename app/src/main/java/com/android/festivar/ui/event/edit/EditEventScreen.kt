package com.android.festivar.ui.event.edit

// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import com.android.festivar.ui.components.datetime.DateTimeRange
import com.android.festivar.ui.components.dialogs.FestivarDiscardDialog
import com.android.festivar.ui.components.forms.FestivarFieldError
import com.android.festivar.ui.components.map.LocationSearchState
import com.android.festivar.ui.components.map.LocationSearchTags
import com.android.festivar.ui.event.EventFields
import com.android.festivar.ui.event.EventFieldsTestTags
import com.android.festivar.ui.theme.AppTheme
import java.time.ZoneId
import java.time.ZonedDateTime

object EditEventScreenTestTags {
  const val SCREEN = "editEventScreen"
  const val LOADING = "editEventLoading"
  const val BACK_BUTTON = "editEventBackButton"
  const val TITLE = "editEventTitle"
  const val NAME_FIELD = "editEventNameField"
  const val DATES_FIELD = "editEventDatesField"
  const val START_TIME_FIELD = "editEventStartTimeField"
  const val END_TIME_FIELD = "editEventEndTimeField"
  const val LOCATION_FIELD = "editEventLocationField"
  const val LOCATION_RESULT = "editEventLocationResult"
  const val LOCATION_ATTRIBUTION = "editEventLocationAttribution"
  const val LOCATION_NO_RESULT = "editEventLocationNoResult"
  const val LOCATION_ERROR = "editEventLocationError"
  const val DESCRIPTION_FIELD = "editEventDescriptionField"
  const val NAME_ERROR = "editEventNameError"
  const val END_DATE_ERROR = "editEventEndDateError"
  const val SAVE_BUTTON = "editEventSaveButton"
  const val SAVING_INDICATOR = "editEventSaving"
  const val FETCH_ERROR = "editEventFetchError"
  const val FETCH_RETRY = "editEventFetchRetry"
  const val SAVE_ERROR = "editEventSaveError"
  const val DISCARD_CONFIRM = "editEventDiscardConfirm"
  const val DISCARD_KEEP_EDITING = "editEventDiscardKeepEditing"
}

private val editEventFieldTags =
    EventFieldsTestTags(
        name = EditEventScreenTestTags.NAME_FIELD,
        dates = EditEventScreenTestTags.DATES_FIELD,
        startTime = EditEventScreenTestTags.START_TIME_FIELD,
        endTime = EditEventScreenTestTags.END_TIME_FIELD,
        venue = EditEventScreenTestTags.LOCATION_FIELD,
        notes = EditEventScreenTestTags.DESCRIPTION_FIELD,
        nameError = EditEventScreenTestTags.NAME_ERROR,
        timesError = EditEventScreenTestTags.END_DATE_ERROR,
    )

private val editEventLocationTags =
    LocationSearchTags(
        result = EditEventScreenTestTags.LOCATION_RESULT,
        attribution = EditEventScreenTestTags.LOCATION_ATTRIBUTION,
        noResult = EditEventScreenTestTags.LOCATION_NO_RESULT,
        error = EditEventScreenTestTags.LOCATION_ERROR,
    )

/** Callbacks handled by the Edit event screen. */
class EditEventActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onNameChange: (String) -> Unit = {},
    val onRangeChange: (DateTimeRange) -> Unit = {},
    val onVenueChange: (String) -> Unit = {},
    val onVenueSelect: (Location) -> Unit = {},
    val onVenueFocusLost: () -> Unit = {},
    val onNotesChange: (String) -> Unit = {},
    val onSave: () -> Unit = {},
    val onCancelDiscard: () -> Unit = {},
    val onConfirmDiscard: () -> Unit = {},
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
) {
  val uiState by viewModel.uiState.collectAsState()
  val venueSuggestions by viewModel.venueSuggestions.collectAsState()

  LaunchedEffect(eventId) { viewModel.fetchEvent(eventId) }
  LaunchedEffect(uiState.isDiscarded) { if (uiState.isDiscarded) onBack() }
  LaunchedEffect(uiState.savedEventId) { if (uiState.savedEventId != null) onSaved() }
  BackHandler(onBack = viewModel::requestDiscard)
  val canEditEvent = uiState.canEditEvent
  LaunchedEffect(canEditEvent) { if (!canEditEvent) onBack() }

  EditEventContent(
      state = uiState,
      venueSuggestions = venueSuggestions,
      actions =
          EditEventActions(
              onBack = viewModel::requestDiscard,
              onRetry = { viewModel.fetchEvent(eventId) },
              onNameChange = viewModel::updateName,
              onRangeChange = viewModel::updateRange,
              onVenueChange = viewModel::changeVenue,
              onVenueSelect = viewModel::selectVenue,
              onVenueFocusLost = viewModel::onVenueFocusLost,
              onNotesChange = viewModel::updateNotes,
              onSave = viewModel::saveChanges,
              onCancelDiscard = viewModel::cancelDiscard,
              onConfirmDiscard = viewModel::confirmDiscard,
          ),
      modifier = modifier,
  )
}

/**
 * Stateless edit form. All visible state and user actions come from [state], [venueSuggestions]
 * (the places listed under the venue) and [actions].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditEventContent(
    state: EditEventUIState,
    actions: EditEventActions,
    modifier: Modifier = Modifier,
    venueSuggestions: LocationSearchState = LocationSearchState.Idle,
) {
  Scaffold(
      modifier = modifier.testTag(EditEventScreenTestTags.SCREEN),
      containerColor = MaterialTheme.colorScheme.background,
      topBar = { EditEventTopBar(onBack = actions.onBack) },
      bottomBar = {
        if (state.event != null) {
          EditEventSaveBar(
              canSave = state.canSave,
              isSaving = state.isSaving,
              errorMsg = state.errorMsg,
              onSave = actions.onSave,
          )
        }
      },
  ) { padding ->
    when {
      state.event != null ->
          Column(
              modifier =
                  Modifier.fillMaxSize()
                      .padding(padding)
                      .verticalScroll(rememberScrollState())
                      .padding(horizontal = 12.dp),
          ) {
            EventFields(
                name = state.name,
                nameError = state.nameError,
                range = state.range,
                timesError = state.endDateError,
                venue = state.venue,
                notes = state.notes,
                allowPast = true,
                testTags = editEventFieldTags,
                onNameChange = actions.onNameChange,
                onRangeChange = actions.onRangeChange,
                onVenueChange = actions.onVenueChange,
                venueSuggestions = venueSuggestions,
                onVenueSelect = actions.onVenueSelect,
                onVenueFocusLost = actions.onVenueFocusLost,
                venueSuggestionTags = editEventLocationTags,
                onNotesChange = actions.onNotesChange,
            )
          }
      state.isLoading ->
          androidx.compose.foundation.layout.Box(
              modifier = Modifier.fillMaxSize().padding(padding),
              contentAlignment = Alignment.Center,
          ) {
            CircularProgressIndicator(
                modifier = Modifier.testTag(EditEventScreenTestTags.LOADING),
            )
          }
      state.errorFetchMsg != null ->
          androidx.compose.foundation.layout.Box(
              modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
              contentAlignment = Alignment.Center,
          ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Text(
                  text = stringResource(state.errorFetchMsg),
                  color = MaterialTheme.colorScheme.error,
                  style = MaterialTheme.typography.bodyMedium,
                  textAlign = TextAlign.Center,
                  modifier = Modifier.testTag(EditEventScreenTestTags.FETCH_ERROR),
              )
              TextButton(
                  onClick = actions.onRetry,
                  modifier = Modifier.testTag(EditEventScreenTestTags.FETCH_RETRY),
              ) {
                Text(stringResource(R.string.action_retry))
              }
            }
          }
    }
  }

  if (state.showDiscardConfirmation) {
    FestivarDiscardDialog(
        title = stringResource(R.string.edit_event_discard_title),
        onConfirm = actions.onConfirmDiscard,
        onDismiss = actions.onCancelDiscard,
        confirmModifier = Modifier.testTag(EditEventScreenTestTags.DISCARD_CONFIRM),
        dismissModifier = Modifier.testTag(EditEventScreenTestTags.DISCARD_KEEP_EDITING),
    )
  }
}

@Composable
private fun EditEventSaveBar(
    canSave: Boolean,
    isSaving: Boolean,
    errorMsg: Int?,
    onSave: () -> Unit,
) {
  Column {
    errorMsg?.let {
      FestivarFieldError(
          message = stringResource(it),
          modifier = Modifier.testTag(EditEventScreenTestTags.SAVE_ERROR),
      )
    }
    Button(
        onClick = onSave,
        enabled = canSave,
        modifier =
            Modifier.fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .height(48.dp)
                .testTag(EditEventScreenTestTags.SAVE_BUTTON),
        shape = RoundedCornerShape(8.dp),
        colors =
            ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
    ) {
      if (isSaving) {
        CircularProgressIndicator(
            modifier = Modifier.size(16.dp).testTag(EditEventScreenTestTags.SAVING_INDICATOR),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            strokeWidth = 2.dp,
        )
      } else {
        Text(
            text = stringResource(R.string.edit_event_button_save),
            style = MaterialTheme.typography.labelLarge,
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditEventTopBar(onBack: () -> Unit) {
  TopAppBar(
      title = {
        Text(
            text = stringResource(R.string.edit_event_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.testTag(EditEventScreenTestTags.TITLE),
        )
      },
      navigationIcon = {
        IconButton(
            onClick = onBack,
            modifier = Modifier.testTag(EditEventScreenTestTags.BACK_BUTTON),
        ) {
          Icon(
              imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
              contentDescription = stringResource(R.string.edit_event_back),
          )
        }
      },
      colors =
          TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
  )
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
