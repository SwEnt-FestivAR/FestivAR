// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event.location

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

/** Test tags of the position screen of an event, as written under its Figma frames. */
object EventLocationScreenTestTags {
  const val BACK = FullScreenMapTestTags.BACK_BUTTON
  const val NAME_FIELD = PlaceLocationScreenTestTags.NAME_FIELD
  const val SAVE_POSITION = "event_location_save_position"
  const val SAVING_INDICATOR = "event_location_saving_indicator"
  const val SAVE_ERROR = "event_location_save_error"
}

/** What the position screen of an event shows. */
val EventLocationKind =
    LocationScreenKind(
        title = R.string.event_location_title,
        hint = R.string.event_location_hint,
        save = R.string.event_location_save,
        pinKind = MapPinKind.EVENT,
        saveTag = EventLocationScreenTestTags.SAVE_POSITION,
        savingIndicatorTag = EventLocationScreenTestTags.SAVING_INDICATOR,
        saveErrorTag = EventLocationScreenTestTags.SAVE_ERROR,
    )

/**
 * The screen where a member sets the position of an event on the map.
 *
 * @param viewModel Holds the chosen place and saves it.
 * @param onBack Called when the user goes back, which does nothing while the place is saved, or
 *   when the user cannot edit the event.
 * @param onSaved Called once the place is stored.
 */
@Composable
fun EventLocationScreen(
    viewModel: EventLocationViewModel,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    modifier: Modifier = Modifier,
) = LocationScreen(viewModel, EventLocationKind, onBack, onSaved, modifier)

/** A loaded screen with a chosen place, for the previews. */
private val previewState =
    LocationUiState(
        choice = LocationChoice(EPFL_LOCATION, "Parc de Vidy"),
        cameraCenter = EPFL_LOCATION,
        isLoading = false,
    )

/**
 * Preview with a chosen place, which can be moved and renamed as on the screen: use "Run Preview on
 * Device" to see the map and the pin.
 */
@Preview(showBackground = true)
@Composable
internal fun EventLocationContentPreview() {
  PreviewLocationScreen(EventLocationKind, previewState)
}

/** Preview while the event loads. */
@Preview(showBackground = true)
@Composable
internal fun EventLocationLoadingPreview() {
  PreviewLocationScreen(EventLocationKind, LocationUiState())
}

/** Preview of a failed load, which offers a retry. */
@Preview(showBackground = true)
@Composable
internal fun EventLocationLoadErrorPreview() {
  PreviewLocationScreen(EventLocationKind, LocationUiState(isLoading = false))
}

/** Preview of a failed save: the chosen place stays, with the error above the button. */
@Preview(showBackground = true)
@Composable
internal fun EventLocationSaveErrorPreview() {
  PreviewLocationScreen(
      EventLocationKind,
      previewState.copy(errorMsg = R.string.event_location_save_failed),
  )
}
