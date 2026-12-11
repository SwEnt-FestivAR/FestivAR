// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event.map

import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.model.map.geometry.rotateClockwise
import com.android.festivar.model.map.geometry.toLocal
import com.android.festivar.ui.components.map.PinFootprint
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow

/** Metres covered by one dp at the equator when the whole world is shown, at zoom 0. */
private const val METERS_PER_DP_AT_ZOOM_ZERO = 156_543.0

/** How much each zoom level magnifies the map compared with the one below. */
private const val ZOOM_LEVEL_SCALE = 2.0

/** Pins drawn as one, at [position]. */
internal data class TaskPinGroup(val position: GeoPosition, val pins: List<EventTaskPin>) {
  /** The ids of the tasks of the pins. */
  val taskIds: Set<String>
    get() = pins.map { it.taskId }.toSet()
}

/** A point of the screen, in dp from the event pin, [x] to the right and [y] upwards. */
private data class ScreenPoint(val x: Double, val y: Double)

/** A group being made, around the drawn [point] of its [first] pin. */
private class GroupBuilder(val first: EventTaskPin, val point: ScreenPoint) {
  val pins = mutableListOf(first)
}

/**
 * Groups the [pins] that would overlap on a map showing them at [zoom], turned so that the compass
 * direction [bearing] is up. The tilt of the map is not taken into account.
 *
 * Each pin joins the first group whose drawn pin it overlaps, or starts its own, so that on a flat
 * map the pins drawn for two groups do not overlap; their titles can. A group stands on the
 * location of its first pin. The pin of the event is not taken into account, so a task pin can
 * cover it.
 *
 * @param pins what to draw, in the order in which groups are made.
 * @param event where the pin of the event is, around which the pins are measured.
 * @param zoom the zoom level of the map: each level up doubles the distance between two pins on the
 *   screen.
 * @param bearing the compass direction at the top of the map, in degrees clockwise from north: 0
 *   with the north up, 90 with the east up.
 * @param pinFootprint the size of the drawing of each of the [pins].
 */
internal fun groupTaskPins(
    pins: List<EventTaskPin>,
    event: GeoPosition,
    zoom: Float,
    bearing: Float,
    pinFootprint: PinFootprint,
): List<TaskPinGroup> {
  val metersPerDp =
      METERS_PER_DP_AT_ZOOM_ZERO * cos(Math.toRadians(event.latitude)) /
          ZOOM_LEVEL_SCALE.pow(zoom.toDouble())

  val groups = mutableListOf<GroupBuilder>()
  pins.forEach { pin ->
    // Overlaps are looked for on the screen, so turn the pin with the map. A pin stays upright and
    // is taller than wide: at 30 dp, two pins overlap one above the other but not side by side
    val local = rotateClockwise(toLocal(event, pin.position), -bearing.toDouble())
    val point = ScreenPoint(local.x / metersPerDp, local.y / metersPerDp)
    val group = groups.firstOrNull { overlap(point, it.point, pinFootprint) }
    if (group != null) group.pins += pin else groups += GroupBuilder(pin, point)
  }
  return groups.map { TaskPinGroup(it.first.position, it.pins) }
}

/** Whether the drawings of two pins of the size [size], on [a] and [b], cover a common part. */
private fun overlap(a: ScreenPoint, b: ScreenPoint, size: PinFootprint): Boolean =
    abs(a.x - b.x) < size.width && abs(a.y - b.y) < size.height
