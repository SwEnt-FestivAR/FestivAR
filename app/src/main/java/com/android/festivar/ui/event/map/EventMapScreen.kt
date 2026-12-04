// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event.map

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.ui.components.map.FullScreenMap
import com.android.festivar.ui.components.map.MapPin
import com.android.festivar.ui.event.details.eventMapPin

/**
 * The full-screen map of an event, loaded by [viewModel] each time it comes back to the foreground.
 * It shows nothing while the event loads, and leaves with [onBack] if there is no location to show,
 * so the user never sees a map of nowhere.
 *
 * @param viewModel gives the location of the event.
 * @param onBack called when the user taps the back button, or when there is no location to show.
 */
@Composable
fun EventMapScreen(
    viewModel: EventMapViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
  val state by viewModel.uiState.collectAsState()
  // Reloads each time the screen comes back, like the Event Details screen.
  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.fetchLocation() }
  // The effect first runs at composition. If `fetchLocation` returns before it has started, `state`
  // is already "loaded, no location", and since `state` is a delegate read when the body runs, the
  // body sees that state and calls onBack(). The change of `state` then restarts the effect, which
  // calls onBack() again. Computing `nothingToShow` here fixes each effect on the decision of its
  // own composition, so only one of them calls onBack().
  val nothingToShow = !state.isLoading && state.location == null
  LaunchedEffect(nothingToShow) { if (nothingToShow) onBack() }
  state.location?.let { EventMapContent(it, onBack, modifier) }
}

/**
 * The stateless full-screen map of an event: the map centred on [location] with the pin of the
 * event, the same one as on the map card of the Event Details screen.
 *
 * @param location Where the event is.
 * @param onBack Called when the user taps the back button.
 */
@Composable
internal fun EventMapContent(
    location: GeoPosition,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
  val pin = eventMapPin(location)
  FullScreenMap(listOf(pin.position), onBack, modifier.fillMaxSize()) {
    MapPin(pin.position, pin.kind)
  }
}
