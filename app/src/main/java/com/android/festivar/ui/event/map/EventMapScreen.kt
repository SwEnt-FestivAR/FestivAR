// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event.map

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.android.festivar.R
import com.android.festivar.model.map.geometry.EPFL_LOCATION
import com.android.festivar.model.task.Task
import com.android.festivar.model.user.User
import com.android.festivar.ui.components.map.FullScreenMap
import com.android.festivar.ui.components.map.MapErrorScreen
import com.android.festivar.ui.components.map.MapLoadingScreen
import com.android.festivar.ui.components.map.MapPin
import com.android.festivar.ui.event.details.eventMapPin
import com.android.festivar.ui.theme.AppTheme

/** The space above the chips, which puts them under the back button of the map. */
private val ChipsTopPadding = 66.dp

/**
 * The full-screen map of an event, loaded by [viewModel] each time it comes back to the foreground.
 * It shows a spinner while the event loads, and an explanation with a retry if there is no location
 * to show, so the user never sees a map of nowhere nor a blank screen. It never leaves by itself.
 *
 * @param viewModel gives the location and the tasks of the event.
 * @param onBack called when the user taps the back button.
 * @param onOpenTask called with the id of the task whose "Open" button was tapped in the task
 *   sheet.
 */
@Composable
fun EventMapScreen(
    viewModel: EventMapViewModel,
    onBack: () -> Unit,
    onOpenTask: (taskId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
  val state by viewModel.uiState.collectAsState()
  // Reloads each time the screen comes back, like the Event Details screen.
  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.fetchEvent() }
  EventMapContent(
      state,
      onBack,
      onRetry = viewModel::fetchEvent,
      onSelectFilter = viewModel::selectFilter,
      onSelectTasks = viewModel::selectTasks,
      onClearSelection = viewModel::clearSelection,
      onOpenTask = onOpenTask,
      modifier = modifier,
  )
}

/**
 * The stateless full-screen map of an event. It shows, according to [state]:
 * - while the event loads, a spinner under a back button and the title of the screen;
 * - once it has loaded with a location, the map centred on it with the pin of the event and the
 *   pins of the tasks that the selected chip keeps: a task alone has its title, and tasks whose
 *   pins would overlap are one pin labelled with their count. The chips are under the back button,
 *   when the user can see the tasks and one of them has a location. While a task pin is selected, a
 *   sheet at the bottom lists its tasks, and the map stays usable above it;
 * - once it has loaded with none, or failed to load, a message and a button to try again.
 *
 * @param state what to show.
 * @param onBack Called when the user taps the back button, whatever is shown.
 * @param onRetry Called when the user taps the retry button of the error.
 * @param onSelectFilter Called when the user taps a chip.
 * @param onSelectTasks Called with the ids of the tasks of a tapped task pin.
 * @param onClearSelection Called when the user taps the map.
 * @param onOpenTask Called with the id of the task whose "Open" button was tapped.
 */
@Composable
internal fun EventMapContent(
    state: EventMapUIState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onSelectFilter: (EventMapFilter) -> Unit,
    onSelectTasks: (taskIds: Set<String>) -> Unit,
    onClearSelection: () -> Unit,
    onOpenTask: (taskId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
  val location = state.location
  when {
    state.isLoading -> MapLoadingScreen(stringResource(R.string.event_map_title), onBack, modifier)
    location != null -> {
      val pin = eventMapPin(location)
      val selectedTasks = state.selectedTasks
      // The sheet covers the bottom of the map: the Google logo stays above it
      var sheetHeight by remember { mutableIntStateOf(0) }
      val coveredBottom =
          if (selectedTasks.isEmpty()) 0.dp else with(LocalDensity.current) { sheetHeight.toDp() }
      Box(modifier.fillMaxSize()) {
        FullScreenMap(
            pin.position,
            onBack,
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = coveredBottom),
            onMapClick = { onClearSelection() },
        ) {
          EventTaskPinMarkers(
              state.taskPins(),
              event = pin.position,
              showTitles = true,
              onPinTap = onSelectTasks,
          )
          MapPin(pin.position, pin.kind)
        }
        if (state.canSeeTasks && state.tasksOnMap(EventMapFilter.ALL).isNotEmpty()) {
          EventMapFilterChips(
              state,
              onSelectFilter,
              // Under the back button of FullScreenMap, 8dp from the top and 48dp high, as in Figma
              Modifier.align(Alignment.TopStart).padding(top = ChipsTopPadding),
          )
        }
        if (selectedTasks.isNotEmpty()) {
          SelectedTaskSheet(
              selectedTasks,
              onOpenTask = onOpenTask,
              Modifier.align(Alignment.BottomCenter).onSizeChanged { sheetHeight = it.height },
          )
        }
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

/** The sheet of the [tasks] of the selected pin, under the number of them. */
@Composable
internal fun SelectedTaskSheet(
    tasks: List<Task>,
    onOpenTask: (taskId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
  TaskSheet(
      pluralStringResource(R.plurals.event_map_tasks_here, tasks.size, tasks.size),
      tasks,
      onTaskClick = {},
      onOpenTask = onOpenTask,
      modifier = modifier,
  )
}

/** The task pins that the map shows: those of the tasks that the selected chip keeps. */
internal fun EventMapUIState.taskPins(): List<EventTaskPin> =
    eventTaskPins(tasksOnMap(filter), canSeeTasks)

/**
 * Preview of the map and of the task sheet of its pins: use "Run Preview on Device", the preview
 * panel cannot draw Google Maps. Tapping a pin opens the sheet on its tasks, and tapping the map
 * closes it.
 */
@Preview(showBackground = true)
@Composable
internal fun EventMapPreview() {
  // One task of each kind, so that every chip keeps different pins: "power" is open, "lights" is
  // full and the user's, and "bar" is completed.
  val me = User(uid = "me")
  val tasks = previewEventTasks.map { task ->
    when (task.taskId) {
      "lights" -> task.copy(assignees = listOf(me))
      "bar" -> task.copy(completed = true)
      else -> task
    }
  }
  var state by remember {
    mutableStateOf(
        EventMapUIState(
            isLoading = false,
            location = EPFL_LOCATION,
            tasks = tasks,
            canSeeTasks = true,
            myTaskIds = setOf("lights"),
        )
    )
  }
  AppTheme {
    EventMapContent(
        state,
        onBack = {},
        onRetry = {},
        onSelectFilter = { state = state.copy(filter = it, selectedTaskIds = emptySet()) },
        onSelectTasks = { state = state.copy(selectedTaskIds = it) },
        onClearSelection = { state = state.copy(selectedTaskIds = emptySet()) },
        onOpenTask = {},
    )
  }
}
