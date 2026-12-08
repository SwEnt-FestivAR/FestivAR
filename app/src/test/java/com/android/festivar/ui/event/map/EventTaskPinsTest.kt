// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event.map

import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.model.task.Task
import org.junit.Assert.assertEquals
import org.junit.Test

class EventTaskPinsTest {
  private fun task(id: String, position: GeoPosition?) =
      Task(
          taskId = id,
          eventId = "event-1",
          title = "Title of $id",
          location = position?.let { Location("Somewhere", it) },
          ownerId = "owner",
      )

  /** Breaks if a pin takes the identifier, the title or the position of another task. */
  @Test
  fun eachTaskWithALocationHasItsPin() {
    val first = GeoPosition(46.52, 6.56)
    val second = GeoPosition(46.53, 6.57)

    val pins = eventTaskPins(listOf(task("a", first), task("b", second)), canSeeTasks = true)

    assertEquals(
        listOf(EventTaskPin("a", "Title of a", first), EventTaskPin("b", "Title of b", second)),
        pins,
    )
  }

  /** Breaks if a task without a location gets a pin. */
  @Test
  fun aTaskWithoutALocationHasNoPin() {
    val tasks = listOf(task("a", null), task("b", GeoPosition(46.52, 6.56)))

    val pins = eventTaskPins(tasks, canSeeTasks = true)

    assertEquals(listOf("b"), pins.map { it.taskId })
  }

  /** Breaks if a task of the previews loses its location, so the previews lose its pin. */
  @Test
  fun everyTaskOfThePreviewsHasAPin() {
    val pins = eventTaskPins(previewEventTasks, canSeeTasks = true)

    assertEquals(listOf("power", "bar"), pins.map { it.taskId })
  }

  /** Breaks if a user who cannot see the tasks gets their pins. */
  @Test
  fun aUserWhoCannotSeeTheTasksHasNoPin() {
    val tasks = listOf(task("a", GeoPosition(46.52, 6.56)))

    assertEquals(emptyList<EventTaskPin>(), eventTaskPins(tasks, canSeeTasks = false))
  }
}
