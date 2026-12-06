// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event.map

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.android.festivar.R
import com.android.festivar.model.map.geometry.EPFL_LOCATION
import com.android.festivar.ui.components.layout.FixedBottomBar
import com.android.festivar.ui.components.map.FullScreenMap
import com.android.festivar.ui.components.map.MapPin
import com.android.festivar.ui.components.states.EmptyState
import com.android.festivar.ui.event.details.eventMapPin
import com.android.festivar.ui.theme.AppTheme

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
    state.isLoading -> EventMapLoading(onBack, modifier)
    location != null -> {
      val pin = eventMapPin(location)
      FullScreenMap(pin.position, onBack, modifier.fillMaxSize()) { MapPin(pin.position, pin.kind) }
    }
    else -> EventMapError(onBack, onRetry, modifier)
  }
}

/**
 * The screen of a map that is not there: the title and the back button around a [body], with an
 * optional [bottomBar].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EventMapScaffold(
    onBack: () -> Unit,
    modifier: Modifier,
    bottomBar: @Composable () -> Unit = {},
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
      bottomBar = bottomBar,
  ) { padding ->
    Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { body() }
  }
}

@Composable
private fun EventMapLoading(onBack: () -> Unit, modifier: Modifier) {
  EventMapScaffold(onBack, modifier) {
    CircularProgressIndicator(
        Modifier.testTag(EventMapTestTags.LOADING),
        color = MaterialTheme.colorScheme.onSurface,
    )
  }
}

@Composable
private fun EventMapError(onBack: () -> Unit, onRetry: () -> Unit, modifier: Modifier) {
  EventMapScaffold(
      onBack,
      modifier,
      bottomBar = {
        FixedBottomBar {
          Button(
              onClick = onRetry,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth().height(52.dp).testTag(EventMapTestTags.RETRY),
          ) {
            Text(stringResource(R.string.action_retry))
          }
        }
      },
  ) {
    EmptyState(
        icon = R.drawable.ic_map,
        title = stringResource(R.string.event_map_error),
        subtitle = stringResource(R.string.event_map_error_hint),
        modifier = Modifier.testTag(EventMapTestTags.ERROR),
    )
  }
}

@Preview(showBackground = true)
@Composable
internal fun EventMapLoadingPreview() {
  AppTheme { EventMapContent(EventMapUIState(), onBack = {}, onRetry = {}) }
}

@Preview(showBackground = true)
@Composable
internal fun EventMapPreview() {
  AppTheme {
    EventMapContent(
        EventMapUIState(isLoading = false, location = EPFL_LOCATION),
        onBack = {},
        onRetry = {},
    )
  }
}

@Preview(showBackground = true)
@Composable
internal fun EventMapErrorPreview() {
  AppTheme { EventMapContent(EventMapUIState(isLoading = false), onBack = {}, onRetry = {}) }
}
