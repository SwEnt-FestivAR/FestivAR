// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event.map

import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.model.map.geometry.LocalPosition
import com.android.festivar.model.map.geometry.toGeo
import com.android.festivar.ui.components.map.MapPinKind
import com.android.festivar.ui.components.map.PinFootprint
import com.android.festivar.ui.components.map.footprint
import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Test

class EventTaskPinGroupingTest {
  /** On the equator, so that a dp covers the same ground in every test. */
  private val event = GeoPosition(0.0, 10.0)
  private val metersPerDp = 156_543.0 / 2.0.pow(16)

  // Two pins overlap under 24 dp across and 36 dp up
  private val pinSize = PinFootprint(width = 24.0, height = 36.0)

  private fun taskPin(name: String, position: GeoPosition) = EventTaskPin(name, name, position)

  /** A pin [right] dp east and [up] dp north of the event, as seen at zoom 16 with north up. */
  private fun pin(name: String, right: Double, up: Double) =
      taskPin(name, toGeo(event, LocalPosition(right * metersPerDp, up * metersPerDp)))

  private fun group(vararg pins: EventTaskPin, zoom: Float = 16f, bearing: Float = 0f) =
      groupTaskPins(pins.toList(), event, zoom, bearing, pinSize)

  private fun names(groups: List<TaskPinGroup>) = groups.map { group ->
    group.pins.map { it.taskId }
  }

  /** Breaks if the narrowing of the longitudes away from the equator is ignored. */
  @Test
  fun awayFromTheEquatorADpCoversLessGround() {
    // At 60 degrees a dp covers half the ground that it covers at the equator
    val north = GeoPosition(60.0, 10.0)
    fun at(name: String, right: Double) =
        taskPin(name, toGeo(north, LocalPosition(right * metersPerDp / 2, 0.0)))

    val groups = groupTaskPins(listOf(at("a", 100.0), at("b", 130.0)), north, 16f, 0f, pinSize)

    assertEquals(2, groups.size)
  }

  /** Breaks if a map without any task gets a pin. */
  @Test
  fun noPinGivesNoGroup() {
    assertEquals(emptyList<TaskPinGroup>(), group())
  }

  /** Breaks if two pins on the same point are drawn on top of each other, or move. */
  @Test
  fun pinsOnTheSamePointAreOneGroupThere() {
    val first = pin("a", 100.0, 0.0)

    val groups = group(first, pin("b", 100.0, 0.0))

    assertEquals(listOf(listOf("a", "b")), names(groups))
    assertEquals(first.position, groups.single().position)
  }

  /** Breaks if the ids of a group miss one of its tasks, so its sheet does not list it. */
  @Test
  fun aGroupHasTheIdsOfAllItsTasks() {
    val groups = group(pin("a", 100.0, 0.0), pin("b", 100.0, 0.0), pin("c", 200.0, 0.0))

    assertEquals(listOf(setOf("a", "b"), setOf("c")), groups.map { it.taskIds })
  }

  /** Breaks if pins close enough to overlap are not grouped, whichever side the second is on. */
  @Test
  fun pinsThatWouldOverlapAreOneGroupOnTheFirstOne() {
    val first = pin("a", 100.0, 0.0)

    listOf(123.0 to 0.0, 77.0 to 0.0, 100.0 to 35.0, 100.0 to -35.0).forEach { (right, up) ->
      val groups = group(first, pin("b", right, up))

      assertEquals(listOf(listOf("a", "b")), names(groups))
      assertEquals(first.position, groups.single().position)
    }
  }

  /** Breaks if pins that do not touch are grouped, or are not drawn on their own location. */
  @Test
  fun farPinsStayAloneOnTheirLocation() {
    val first = pin("a", 100.0, 0.0)

    listOf(125.0 to 0.0, 75.0 to 0.0, 100.0 to 37.0, 100.0 to -37.0).forEach { (right, up) ->
      val second = pin("b", right, up)

      val groups = group(first, second)

      assertEquals(listOf(listOf("a"), listOf("b")), names(groups))
      assertEquals(listOf(first.position, second.position), groups.map { it.position })
    }
  }

  /** Breaks if a pin joins a group through another member, so that a row of pins becomes one. */
  @Test
  fun aPinTouchingOnlyAMemberOfAGroupStartsItsOwn() {
    val third = pin("c", 140.0, 0.0)

    val groups = group(pin("a", 100.0, 0.0), pin("b", 120.0, 0.0), third)

    assertEquals(listOf(listOf("a", "b"), listOf("c")), names(groups))
    assertEquals(third.position, groups.last().position)
  }

  /** Breaks if the size of the task pin is far from its drawing, about 25 dp by 35 dp. */
  @Test
  fun theTaskPinsGroupOnlyWhenTheirDrawingsOverlap() {
    fun countAt(right: Double, up: Double) =
        groupTaskPins(
                listOf(pin("a", 100.0, 0.0), pin("b", 100.0 + right, up)),
                event,
                16f,
                0f,
                MapPinKind.TASK.footprint,
            )
            .size

    assertEquals(1, countAt(right = 20.0, up = 0.0))
    assertEquals(2, countAt(right = 30.0, up = 0.0))
    assertEquals(1, countAt(right = 0.0, up = 30.0))
    assertEquals(2, countAt(right = 0.0, up = 40.0))
  }

  /** Breaks if a task pin under the event pin is moved away from its location. */
  @Test
  fun aPinUnderTheEventPinStaysOnItsLocation() {
    val onIt = pin("a", 0.0, 0.0)

    assertEquals(onIt.position, group(onIt).single().position)
  }

  /** Breaks if the zoom is ignored, so that zooming in never separates close pins. */
  @Test
  fun zoomingInSeparatesClosePins() {
    val groups = group(pin("a", 100.0, 0.0), pin("b", 110.0, 0.0), zoom = 18f)

    assertEquals(listOf(listOf("a"), listOf("b")), names(groups))
  }

  /** Breaks if the turn of the map is ignored when looking for overlaps. */
  @Test
  fun onATurnedMapOverlapsFollowTheScreen() {
    // 30 dp apart: they overlap one above the other, not side by side
    val groups = group(pin("a", 100.0, 0.0), pin("b", 100.0, 30.0), bearing = 90f)

    assertEquals(2, groups.size)
  }

  /** Breaks if a turned map is turned the wrong way when looking for overlaps. */
  @Test
  fun onAMapTurnedByHalfARightAngleOverlapsFollowTheScreen() {
    // With the north east up, b is 30 dp straight above a; turned the other way, beside it
    val groups = group(pin("a", 100.0, 0.0), pin("b", 121.0, 21.0), bearing = 45f)

    assertEquals(1, groups.size)
  }
}
