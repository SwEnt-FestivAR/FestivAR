// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.android.festivar.R
import com.android.festivar.ui.components.map.FullScreenMap
import com.android.festivar.ui.components.map.MapPin
import com.android.festivar.ui.event.details.eventMapPin

/** Test tags of the loading and error states of the event map. */
object EventMapTestTags {
  const val LOADING = "event_map_loading"
  const val ERROR = "event_map_error"
  const val RETRY = "event_map_retry"
  const val BACK_BUTTON = "event_map_back_button"
}

/**
 * The full-screen map of an event, loaded by [viewModel] each time it comes back to the foreground.
 * It shows a spinner while the event loads, and an explanation with a retry if there is no location
 * to show, so the user never sees a map of nowhere nor a blank screen. It never leaves by itself.
 *
 * @param viewModel gives the location of the event.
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
  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.fetchLocation() }
  EventMapContent(state, onBack, onRetry = viewModel::fetchLocation, modifier = modifier)
}

/**
 * The stateless full-screen map of an event. It shows, according to [state]:
 * - while the event loads, a spinner under a back button and the title of the screen;
 * - once it has loaded with a location, the map centred on it with the pin of the event, the same
 *   one as on the map card of the Event Details screen;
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
    state.isLoading -> EventMapPlaceholder(onBack, modifier) { EventMapLoading() }
    location != null -> {
      val pin = eventMapPin(location)
      FullScreenMap(pin.position, onBack, modifier.fillMaxSize()) { MapPin(pin.position, pin.kind) }
    }
    else -> EventMapPlaceholder(onBack, modifier) { EventMapError(onRetry) }
  }
}

/** The screen of a map that is not there: the title and the back button around a [body]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EventMapPlaceholder(
    onBack: () -> Unit,
    modifier: Modifier,
    body: @Composable () -> Unit,
) {
  Scaffold(
      modifier = modifier,
      containerColor = MaterialTheme.colorScheme.background,
      topBar = {
        TopAppBar(
            title = {
              Text(
                  text = stringResource(R.string.event_map_title),
                  style = MaterialTheme.typography.titleLarge,
                  fontWeight = FontWeight.Bold,
              )
            },
            navigationIcon = {
              IconButton(
                  onClick = onBack,
                  modifier = Modifier.testTag(EventMapTestTags.BACK_BUTTON),
              ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.full_screen_map_back),
                )
              }
            },
            colors =
                TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
        )
      },
  ) { padding ->
    Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { body() }
  }
}

@Composable
private fun EventMapLoading() {
  CircularProgressIndicator(Modifier.testTag(EventMapTestTags.LOADING))
}

@Composable
private fun EventMapError(onRetry: () -> Unit) {
  Column(
      Modifier.padding(horizontal = 32.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(
        text = stringResource(R.string.event_map_error),
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodyMedium,
        textAlign = TextAlign.Center,
        modifier = Modifier.testTag(EventMapTestTags.ERROR),
    )
    TextButton(onClick = onRetry, modifier = Modifier.testTag(EventMapTestTags.RETRY)) {
      Text(stringResource(R.string.action_retry))
    }
  }
}
