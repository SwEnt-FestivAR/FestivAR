// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.map

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.android.festivar.R
import com.android.festivar.model.map.geometry.EPFL_LOCATION
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.ui.components.forms.FestivarTextField
import com.android.festivar.ui.components.forms.FormBackHandling
import com.android.festivar.ui.components.forms.FormBarTags
import com.android.festivar.ui.components.forms.FormSaveBar
import com.android.festivar.ui.event.location.EventLocationScreenTestTags
import com.android.festivar.ui.task.location.TaskLocationScreenTestTags
import com.android.festivar.ui.theme.AppTheme

/**
 * Which place a position screen is for, with what differs from one screen to another.
 *
 * @property title What the screen asks.
 * @property hint How to choose, shown while there is no place.
 * @property save The text of the button which saves the place.
 * @property pinKind The kind of the pin of the place.
 * @property saveTag The test tag of the button which saves.
 * @property savingIndicatorTag The test tag of the spinner shown while saving.
 * @property saveErrorTag The test tag of the error of a failed save.
 */
enum class LocationScreenKind(
    @param:StringRes val title: Int,
    @param:StringRes val hint: Int,
    @param:StringRes val save: Int,
    val pinKind: MapPinKind,
    val saveTag: String,
    val savingIndicatorTag: String,
    val saveErrorTag: String,
) {
  /** The position screen of an event. */
  EVENT(
      title = R.string.event_location_title,
      hint = R.string.event_location_hint,
      save = R.string.event_location_save,
      pinKind = MapPinKind.EVENT,
      saveTag = EventLocationScreenTestTags.SAVE_POSITION,
      savingIndicatorTag = EventLocationScreenTestTags.SAVING_INDICATOR,
      saveErrorTag = EventLocationScreenTestTags.SAVE_ERROR,
  ),
  /** The position screen of a task. */
  TASK(
      title = R.string.task_location_title,
      hint = R.string.task_location_hint,
      save = R.string.task_location_save,
      pinKind = MapPinKind.TASK,
      saveTag = TaskLocationScreenTestTags.PLACE_HERE,
      savingIndicatorTag = TaskLocationScreenTestTags.SAVING_INDICATOR,
      saveErrorTag = TaskLocationScreenTestTags.SAVE_ERROR,
  ),
}

/**
 * A screen where a place is chosen on the map and saved.
 *
 * @param viewModel Holds the chosen place and saves it.
 * @param kind Which place is chosen: it gives the texts, the pin and the test tags.
 * @param onBack Called when the user goes back, which does nothing while the place is saved, or
 *   cannot set the place.
 * @param onSaved Called once the place is stored.
 */
@Composable
fun LocationScreen(
    viewModel: LocationViewModel,
    kind: LocationScreenKind,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    modifier: Modifier = Modifier,
) {
  val state by viewModel.uiState.collectAsState()
  // Loading does nothing once loaded: resuming only retries a failed load.
  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.load() }
  // Read outside the effects: an effect which reads the state itself can see a newer value than its
  // key, and would then leave twice.
  val isSaved = state.isSaved
  val canEdit = state.canEdit
  LaunchedEffect(isSaved) { if (isSaved) onSaved() }
  LaunchedEffect(canEdit) { if (!canEdit) onBack() }
  FormBackHandling(isSaving = { state.isSaving }, onBack = onBack) { requestBack ->
    LocationContent(
        state = state,
        kind = kind,
        onBack = requestBack,
        onRetry = viewModel::load,
        onMapClick = viewModel::placeAt,
        onNameChange = viewModel::rename,
        onSave = viewModel::save,
        modifier = modifier,
    )
  }
}

/** The space between the error of a failed save and the button. */
private val ErrorGap = 8.dp

/**
 * The stateless content of a position screen: a spinner while it loads, an error with a retry if it
 * could not be loaded, and otherwise the map where the place is chosen.
 */
@Composable
internal fun LocationContent(
    state: LocationUiState,
    kind: LocationScreenKind,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onMapClick: (GeoPosition) -> Unit,
    onNameChange: (String) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
  val title = stringResource(kind.title)
  val cameraCenter = state.cameraCenter
  when {
    state.isLoading -> MapLoadingScreen(title, onBack, modifier)
    cameraCenter != null ->
        PlaceLocationScreen(
            state = state,
            cameraCenter = cameraCenter,
            kind = kind,
            onBack = onBack,
            onMapClick = onMapClick,
            onNameChange = onNameChange,
            onSave = onSave,
            modifier = modifier.fillMaxSize(),
        )
    else ->
        MapErrorScreen(
            title = title,
            message = stringResource(R.string.map_error),
            hint = stringResource(R.string.map_error_hint),
            onBack = onBack,
            onRetry = onRetry,
            modifier = modifier,
        )
  }
}

/**
 * The preview of a position screen, from [initialState]. It keeps the place as the screen would, so
 * the pin and the name can be tried on a device.
 */
@Composable
internal fun PreviewLocationScreen(kind: LocationScreenKind, initialState: LocationUiState) {
  var state by remember { mutableStateOf(initialState) }
  AppTheme {
    LocationContent(
        state = state,
        kind = kind,
        onBack = {},
        onRetry = {},
        onMapClick = { state = state.copy(choice = state.choice.placeAt(it)) },
        onNameChange = { state = state.copy(choice = state.choice.rename(it)) },
        onSave = {},
    )
  }
}

/**
 * Test tags of [PlaceLocationScreen]. The back button, the sheet and the pin have those of
 * [FullScreenMapTestTags], [MapSheetTestTags] and [MapPinKind.testTag].
 */
object PlaceLocationScreenTestTags {
  const val NAME_FIELD = "location_name_field"
}

/**
 * The map of a position screen: a [FullScreenMap] that is tapped to put the pin, and a [MapSheet]
 * over it. Until a place is chosen, the sheet shows the title and the hint of the screen. Then it
 * shows the title, a field for the name of the place and the button which saves it, with the error
 * of a failed save above.
 *
 * It keeps no state of its own: the screen gives the [state] and updates it from the callbacks.
 *
 * @param state The place being chosen, and how its save goes.
 * @param cameraCenter Where the camera starts. The camera moves back there when this changes, so it
 *   must not follow the chosen place.
 * @param kind Which place is chosen: it gives the texts, the pin and the test tags.
 * @param onBack Called when the user taps the back button.
 * @param onMapClick Called with the tapped position.
 * @param onNameChange Called with the text of the name field.
 * @param onSave Called when the user saves the place.
 */
@Composable
fun PlaceLocationScreen(
    state: LocationUiState,
    cameraCenter: GeoPosition,
    kind: LocationScreenKind,
    onBack: () -> Unit,
    onMapClick: (GeoPosition) -> Unit,
    onNameChange: (String) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
  val choice = state.choice
  var sheetHeight by remember { mutableIntStateOf(0) }
  val covered = with(LocalDensity.current) { sheetHeight.toDp() }
  Box(modifier) {
    FullScreenMap(
        cameraCenter = cameraCenter,
        onBack = onBack,
        modifier = Modifier.fillMaxSize(),
        // The bottom keeps the Google credit above the sheet. The same on top keeps the center of
        // the camera in place, so the map does not move when the sheet grows.
        contentPadding = PaddingValues(vertical = covered),
        onMapClick = onMapClick,
    ) {
      choice.position?.let { MapPin(it, kind.pinKind, centersOnTap = false) }
    }
    MapSheet(
        title = stringResource(kind.title),
        modifier = Modifier.align(Alignment.BottomCenter).onSizeChanged { sheetHeight = it.height },
        text = stringResource(kind.hint).takeIf { choice.position == null },
    ) {
      if (choice.position != null) {
        FestivarTextField(
            value = choice.name,
            onValueChange = onNameChange,
            label = stringResource(R.string.location_name_label),
            modifier = Modifier.testTag(PlaceLocationScreenTestTags.NAME_FIELD),
            maxLength = PLACE_NAME_MAX_LENGTH,
        )
        FormSaveBar(
            submit = kind.save,
            canSubmit = state.canSave,
            errorMsg = state.errorMsg,
            // The save bar reads no title or back button tag: the map has its own.
            tags =
                FormBarTags(
                    title = MapSheetTestTags.TITLE,
                    backButton = FullScreenMapTestTags.BACK_BUTTON,
                    submitButton = kind.saveTag,
                    saveError = kind.saveErrorTag,
                    savingIndicator = kind.savingIndicatorTag,
                ),
            onSubmit = onSave,
            isSaving = state.isSaving,
            // The sheet has margins of its own: only an error needs to be kept off the button
            buttonPadding = PaddingValues(top = if (state.errorMsg == null) 0.dp else ErrorGap),
        )
      }
    }
  }
}

/** Preview before a place is chosen: use "Run Preview on Device" to see the map. */
@Preview(showBackground = true)
@Composable
internal fun PlaceLocationScreenEmptyPreview() {
  PreviewPlaceLocationScreen(LocationChoice())
}

/** Preview with a chosen place: use "Run Preview on Device" to see the map and the pin. */
@Preview(showBackground = true)
@Composable
internal fun PlaceLocationScreenChosenPreview() {
  PreviewPlaceLocationScreen(LocationChoice(EPFL_LOCATION, "Parc de Vidy"))
}

/** Keeps the choice as a screen would, so the pin and the name can be tried on a device. */
@Composable
private fun PreviewPlaceLocationScreen(initialChoice: LocationChoice) {
  var state by remember {
    mutableStateOf(LocationUiState(choice = initialChoice, isLoading = false))
  }
  AppTheme {
    PlaceLocationScreen(
        state = state,
        cameraCenter = EPFL_LOCATION,
        kind = LocationScreenKind.TASK,
        onBack = {},
        onMapClick = { state = state.copy(choice = state.choice.placeAt(it)) },
        onNameChange = { state = state.copy(choice = state.choice.rename(it)) },
        onSave = {},
    )
  }
}
