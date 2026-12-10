// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.task.location

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.android.festivar.R
import com.android.festivar.model.map.geometry.EPFL_LOCATION
import com.android.festivar.ui.components.map.FullScreenMapTestTags
import com.android.festivar.ui.components.map.LocationChoice
import com.android.festivar.ui.components.map.LocationScreen
import com.android.festivar.ui.components.map.LocationScreenKind
import com.android.festivar.ui.components.map.LocationUiState
import com.android.festivar.ui.components.map.MapPinKind
import com.android.festivar.ui.components.map.PlaceLocationScreenTestTags
import com.android.festivar.ui.components.map.PreviewLocationScreen

/** Test tags of the position screen of a task, as written under its Figma frames. */
object TaskLocationScreenTestTags {
  const val BACK = FullScreenMapTestTags.BACK_BUTTON
  const val NAME_FIELD = PlaceLocationScreenTestTags.NAME_FIELD
  const val PLACE_HERE = "task_location_place_here"
  const val SAVING_INDICATOR = "task_location_saving_indicator"
  const val SAVE_ERROR = "task_location_save_error"
}

/** What the position screen of a task shows. */
val TaskLocationKind =
    LocationScreenKind(
        title = R.string.task_location_title,
        hint = R.string.task_location_hint,
        save = R.string.task_location_save,
        pinKind = MapPinKind.TASK,
        saveTag = TaskLocationScreenTestTags.PLACE_HERE,
        savingIndicatorTag = TaskLocationScreenTestTags.SAVING_INDICATOR,
        saveErrorTag = TaskLocationScreenTestTags.SAVE_ERROR,
    )

/**
 * The screen where a member pins a task on the map.
 *
 * @param viewModel Holds the chosen place and saves it.
 * @param onBack Called when the user goes back, which does nothing while the place is saved, or
 *   cannot edit the task.
 * @param onSaved Called once the place is stored.
 */
@Composable
fun TaskLocationScreen(
    viewModel: TaskLocationViewModel,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    modifier: Modifier = Modifier,
) = LocationScreen(viewModel, TaskLocationKind, onBack, onSaved, modifier)

/** A loaded screen with a chosen place, for the previews. */
private val previewState =
    LocationUiState(
        choice = LocationChoice(EPFL_LOCATION, "Stage, north corner"),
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
  PreviewLocationScreen(TaskLocationKind, previewState)
}

/** Preview while the task loads. */
@Preview(showBackground = true)
@Composable
internal fun TaskLocationLoadingPreview() {
  PreviewLocationScreen(TaskLocationKind, LocationUiState())
}

/** Preview of a failed load, which offers a retry. */
@Preview(showBackground = true)
@Composable
internal fun TaskLocationLoadErrorPreview() {
  PreviewLocationScreen(TaskLocationKind, LocationUiState(isLoading = false))
}

/** Preview of a failed save: the chosen place stays, with the error above the button. */
@Preview(showBackground = true)
@Composable
internal fun TaskLocationSaveErrorPreview() {
  PreviewLocationScreen(
      TaskLocationKind,
      previewState.copy(errorMsg = R.string.task_location_save_failed),
  )
}
