// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.EPFL_LOCATION
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.model.task.Task
import com.android.festivar.ui.components.map.MapPin
import com.android.festivar.ui.components.map.MapPinKind

/** The pin of one task on a map of its event. */
internal data class EventTaskPin(val taskId: String, val title: String, val position: GeoPosition)

/**
 * The task pins of a map of an event: one for each of the [tasks] that has a location, and none for
 * a user who cannot see the tasks.
 */
internal fun eventTaskPins(tasks: List<Task>, canSeeTasks: Boolean): List<EventTaskPin> =
    if (!canSeeTasks) emptyList()
    else
        tasks.mapNotNull { task ->
          task.location?.let { EventTaskPin(task.taskId, task.title, it.position) }
        }

/** The markers of the [pins], with the titles of the tasks only when [showTitles]. */
@Composable
internal fun EventTaskPinMarkers(pins: List<EventTaskPin>, showTitles: Boolean) {
  pins.forEach { pin ->
    // Keyed by task, so that a marker is not reused for another task after a reload
    key(pin.taskId) {
      MapPin(pin.position, MapPinKind.TASK, title = pin.title.takeIf { showTitles })
    }
  }
}

/** A task of the previews, placed [north] and [east] degrees away from EPFL. */
private fun previewTask(id: String, title: String, north: Double, east: Double) =
    Task(
        taskId = id,
        eventId = "preview",
        title = title,
        location =
            Location(
                title,
                GeoPosition(EPFL_LOCATION.latitude + north, EPFL_LOCATION.longitude + east),
            ),
        ownerId = "preview",
    )

/**
 * Tasks around EPFL for the previews of the maps of an event: close enough to show on the map card,
 * and with a title long enough to be cut.
 */
internal val previewEventTasks =
    listOf(
        previewTask("power", "Run power to stage", north = 0.0006, east = 0.0008),
        previewTask("bar", "Set up the bar by the main stage", north = -0.0007, east = -0.0018),
    )
