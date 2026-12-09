// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event.map

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.android.festivar.R
import com.android.festivar.model.map.geometry.EPFL_LOCATION
import com.android.festivar.ui.components.map.FullScreenMap
import com.android.festivar.ui.components.map.MapErrorScreen
import com.android.festivar.ui.components.map.MapLoadingScreen
import com.android.festivar.ui.components.map.MapPin
import com.android.festivar.ui.event.details.eventMapPin
import com.android.festivar.ui.theme.AppTheme

/**
 * The full-screen map of an event, loaded by [viewModel] each time it comes back to the foreground.
 * It shows a spinner while the event loads, and an explanation with a retry if there is no location
 * to show, so the user never sees a map of nowhere nor a blank screen. It never leaves by itself.
 *
 * @param viewModel gives the location and the tasks of the event.
 * @param onBack called when the user taps the back button.
 */
@Composable
fun EventMapScreen(
    viewModel: EventMapViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
  val state by viewModel.uiState.collectAsState()
  // Reloads each time the screen comes back, like the Event Details screen.
  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.fetchEvent() }
  EventMapContent(state, onBack, onRetry = viewModel::fetchEvent, modifier = modifier)
}

/**
 * The stateless full-screen map of an event. It shows, according to [state]:
 * - while the event loads, a spinner under a back button and the title of the screen;
 * - once it has loaded with a location, the map centred on it with the pin of the event and the
 *   pins of its tasks: a task alone has its title, and tasks whose pins would overlap are one pin
 *   labelled with their count;
 * - once it has loaded with none, or failed to load, a message and a button to try again.
 *
 * @param state what to show.
 * @param onBack Called when the user taps the back button, whatever is shown.
 * @param onRetry Called when the user taps the retry button of the error.
 */
@Composable
internal fun EventMapContent(
    state: EventMapUIState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
  val location = state.location
  when {
    state.isLoading -> MapLoadingScreen(stringResource(R.string.event_map_title), onBack, modifier)
    location != null -> {
      val pin = eventMapPin(location)
      FullScreenMap(pin.position, onBack, modifier.fillMaxSize()) {
        EventTaskPinMarkers(
            eventTaskPins(state.tasks, state.canSeeTasks),
            event = pin.position,
            showTitles = true,
        )
        MapPin(pin.position, pin.kind)
      }
    }
    else ->
        MapErrorScreen(
            title = stringResource(R.string.event_map_title),
            message = stringResource(R.string.map_error),
            hint = stringResource(R.string.map_error_hint),
            onBack = onBack,
            onRetry = onRetry,
            modifier = modifier,
        )
  }
}

@Preview(showBackground = true)
@Composable
internal fun EventMapPreview() {
  AppTheme {
    EventMapContent(
        EventMapUIState(
            isLoading = false,
            location = EPFL_LOCATION,
            tasks = previewEventTasks,
            canSeeTasks = true,
        ),
        onBack = {},
        onRetry = {},
    )
  }
}
