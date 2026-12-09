// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event.details

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.festivar.model.map.geometry.EPFL_LOCATION
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.ui.components.map.DetailMapCardHeight
import com.android.festivar.ui.components.map.MapCard
import com.android.festivar.ui.components.map.MapPin
import com.android.festivar.ui.components.map.MapPinKind
import com.android.festivar.ui.event.map.EventTaskPin
import com.android.festivar.ui.event.map.EventTaskPinMarkers
import com.android.festivar.ui.event.map.eventTaskPins
import com.android.festivar.ui.event.map.previewEventTasks
import com.android.festivar.ui.theme.AppTheme

/** A pin of the kind [kind] drawn on the map of the event card at [position]. */
internal data class EventMapPin(val kind: MapPinKind, val position: GeoPosition)

/**
 * The pin of the event card: the pin of the event on [location]. It is a pure function because no
 * UI test sees the pins of a map.
 */
internal fun eventMapPin(location: GeoPosition): EventMapPin =
    EventMapPin(MapPinKind.EVENT, location)

/**
 * The map card of the Event Details screen, centred on [location] with the pin of the event on it
 * and the pins of its tasks, without their titles. The whole card is clickable and opens the
 * full-screen map; the card draws an expand icon.
 *
 * @param location Where the event is.
 * @param taskPins The pins of the tasks of the event that the user can see.
 * @param onClick Called when the card is tapped.
 */
@Composable
internal fun EventLocationCard(
    location: GeoPosition,
    taskPins: List<EventTaskPin>,
    onClick: () -> Unit,
) {
  val pin = eventMapPin(location)
  MapCard(
      cameraCenter = pin.position,
      modifier = Modifier.fillMaxWidth().height(DetailMapCardHeight),
      onClick = onClick,
  ) {
    EventTaskPinMarkers(taskPins, event = pin.position, showTitles = false)
    MapPin(pin.position, pin.kind)
  }
}

/** Preview of the card: use "Run Preview on Device", the preview panel cannot draw Google Maps. */
@Preview(showBackground = true)
@Composable
internal fun EventLocationCardPreview() {
  AppTheme {
    Box(Modifier.padding(20.dp)) {
      EventLocationCard(
          location = EPFL_LOCATION,
          taskPins = eventTaskPins(previewEventTasks, canSeeTasks = true),
          onClick = {},
      )
    }
  }
}
