// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.task.location

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.android.festivar.R
import com.android.festivar.model.map.geometry.EPFL_LOCATION
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.ui.components.forms.FestivarFieldError
import com.android.festivar.ui.components.map.FullScreenMapTestTags
import com.android.festivar.ui.components.map.MapErrorScreen
import com.android.festivar.ui.components.map.MapLoadingScreen
import com.android.festivar.ui.components.map.MapPinKind
import com.android.festivar.ui.components.map.MapPinTestTags
import com.android.festivar.ui.components.map.PositionChoice
import com.android.festivar.ui.components.map.PositionContent
import com.android.festivar.ui.components.map.PositionContentTestTags
import com.android.festivar.ui.theme.AppTheme

/** Test tags of the position screen of a task, as written under its Figma frames. */
object TaskLocationScreenTestTags {
  const val BACK = FullScreenMapTestTags.BACK_BUTTON
  /** The pin of the task, which a tap puts on the map. */
  const val CENTRE_PIN = MapPinTestTags.TASK
  const val NAME_FIELD = PositionContentTestTags.NAME_FIELD
  const val PLACE_HERE = "task_location_place_here"
  const val SAVING_INDICATOR = "task_location_saving_indicator"
  const val SAVE_ERROR = "task_location_save_error"
}

/**
 * The screen where a member pins a task on the map.
 *
 * @param viewModel Holds the chosen place and saves it.
 * @param onBack Called when the user taps back, or cannot edit the task.
 * @param onSaved Called once the place is stored.
 */
@Composable
fun TaskLocationScreen(
    viewModel: TaskLocationViewModel,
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
  TaskLocationContent(
      state = state,
      onBack = onBack,
      onRetry = viewModel::load,
      onMapClick = viewModel::placeAt,
      onNameChange = viewModel::rename,
      onSave = viewModel::save,
      modifier = modifier,
  )
}

/**
 * The stateless content of the position screen of a task: a spinner while the task loads, an error
 * with a retry if it could not be loaded, and otherwise the map where the place is chosen.
 */
@Composable
internal fun TaskLocationContent(
    state: TaskLocationUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onMapClick: (GeoPosition) -> Unit,
    onNameChange: (String) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
  val title = stringResource(R.string.task_location_title)
  val cameraCenter = state.cameraCenter
  when {
    state.isLoading -> MapLoadingScreen(title, onBack, modifier)
    cameraCenter != null ->
        PositionContent(
            choice = state.choice,
            cameraCenter = cameraCenter,
            pinKind = MapPinKind.TASK,
            title = title,
            hint = stringResource(R.string.task_location_hint),
            onBack = onBack,
            onMapClick = onMapClick,
            onNameChange = onNameChange,
            modifier = modifier.fillMaxSize(),
        ) {
          state.errorMsg?.let {
            FestivarFieldError(
                message = stringResource(it),
                modifier = Modifier.testTag(TaskLocationScreenTestTags.SAVE_ERROR),
            )
          }
          PlaceHereButton(state.canSave, state.isSaving, onSave)
        }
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

/** The button which saves the place, with a spinner while it is saved. */
@Composable
private fun PlaceHereButton(enabled: Boolean, isSaving: Boolean, onClick: () -> Unit) {
  Button(
      onClick = onClick,
      enabled = enabled,
      modifier =
          Modifier.fillMaxWidth().height(52.dp).testTag(TaskLocationScreenTestTags.PLACE_HERE),
      shape = RoundedCornerShape(12.dp),
      // The disabled colours of the save button of the forms
      colors =
          ButtonDefaults.buttonColors(
              disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
              disabledContentColor = MaterialTheme.colorScheme.onSurface,
          ),
  ) {
    if (isSaving) {
      CircularProgressIndicator(
          modifier = Modifier.size(16.dp).testTag(TaskLocationScreenTestTags.SAVING_INDICATOR),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          strokeWidth = 2.dp,
      )
    } else {
      Text(
          text = stringResource(R.string.task_location_save),
          style = MaterialTheme.typography.labelLarge,
      )
    }
  }
}

/** A loaded screen with a chosen place, for the previews. */
private val previewState =
    TaskLocationUiState(
        choice = PositionChoice(EPFL_LOCATION, "Stage, north corner"),
        cameraCenter = EPFL_LOCATION,
        isLoading = false,
    )

/**
 * Preview with a chosen place, which can be moved and renamed as on the screen: use "Run Preview on
 * Device" to see the map and the pin.
 */
@Preview(showBackground = true)
@Composable
internal fun TaskLocationContentPreview() {
  PreviewTaskLocationContent(previewState)
}

/** Preview while the task loads. */
@Preview(showBackground = true)
@Composable
internal fun TaskLocationLoadingPreview() {
  PreviewTaskLocationContent(TaskLocationUiState())
}

/** Preview of a failed load, which offers a retry. */
@Preview(showBackground = true)
@Composable
internal fun TaskLocationLoadErrorPreview() {
  PreviewTaskLocationContent(TaskLocationUiState(isLoading = false))
}

/** Preview of a failed save: the chosen place stays, with the error above the button. */
@Preview(showBackground = true)
@Composable
internal fun TaskLocationSaveErrorPreview() {
  PreviewTaskLocationContent(previewState.copy(errorMsg = R.string.task_location_save_failed))
}

/** Keeps the place as the screen would, so the pin and the name can be tried on a device. */
@Composable
private fun PreviewTaskLocationContent(initialState: TaskLocationUiState) {
  var state by remember { mutableStateOf(initialState) }
  AppTheme {
    TaskLocationContent(
        state = state,
        onBack = {},
        onRetry = {},
        onMapClick = { state = state.copy(choice = state.choice.placeAt(it)) },
        onNameChange = { state = state.copy(choice = state.choice.rename(it)) },
        onSave = {},
    )
  }
}
