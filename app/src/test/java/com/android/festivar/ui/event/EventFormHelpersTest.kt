// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.ui.event

import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.model.user.User
import java.io.IOException
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class EventFormHelpersTest {
  private val event =
      Event(
          eventId = "event-1",
          ownerId = "owner",
          title = "Festival",
          members = listOf(User("owner")),
          startDate = ZonedDateTime.of(2026, 12, 1, 12, 0, 0, 0, ZoneId.of("Europe/Zurich")),
          endDate = ZonedDateTime.of(2026, 12, 1, 15, 0, 0, 0, ZoneId.of("Europe/Zurich")),
          location = Location("Main square", GeoPosition(46.5191, 6.5668)),
      )

  /**
   * Breaks if the check of the stored event after a failed save does not return the event when it
   * is there, returns something else than null on a timeout or a read failure, or swallows a
   * cancellation.
   */
  @Test
  fun checkStoredEventHandlesSuccessTimeoutCancellationAndFailure() = runTest {
    val local = EventsRepositoryLocal(listOf(event))

    val found =
        checkStoredEventOnSaveFailed(
            eventId = event.eventId,
            eventsRepository = local,
            saveTimeoutMs = 1_000,
            logTag = "Test",
            error = IOException("save failed"),
        )
    assertEquals(event, found)

    val timeoutRepository =
        object : EventsRepository by local {
          override suspend fun getEvent(eventId: String): Event {
            delay(100)
            return event
          }
        }
    val timedOut =
        checkStoredEventOnSaveFailed(
            eventId = event.eventId,
            eventsRepository = timeoutRepository,
            saveTimeoutMs = 1,
            logTag = "Test",
            error = IOException("save failed"),
        )
    assertNull(timedOut)

    val cancellationRepository =
        object : EventsRepository by local {
          override suspend fun getEvent(eventId: String): Event =
              throw CancellationException("cancelled")
        }
    assertThrows(CancellationException::class.java) {
      kotlinx.coroutines.runBlocking {
        checkStoredEventOnSaveFailed(
            eventId = event.eventId,
            eventsRepository = cancellationRepository,
            saveTimeoutMs = 1_000,
            logTag = "Test",
            error = IOException("save failed"),
        )
      }
    }

    val failedRepository =
        object : EventsRepository by local {
          override suspend fun getEvent(eventId: String): Event = throw IOException("not readable")
        }
    val failed =
        checkStoredEventOnSaveFailed(
            eventId = event.eventId,
            eventsRepository = failedRepository,
            saveTimeoutMs = 1_000,
            logTag = "Test",
            error = IOException("save failed"),
        )
    assertNull(failed)
  }

  /**
   * Breaks if the start or end date-time is not built from the day, the time and the zone, a blank
   * name is not an error, or a complete form is not valid.
   */
  @Test
  fun sharedFormHelpersComputeAndValidateValues() {
    val date = java.time.LocalDate.of(2026, 12, 1)
    val time = java.time.LocalTime.of(12, 30)
    val zone = ZoneId.of("Europe/Zurich")

    assertEquals(
        ZonedDateTime.of(date, time.plusHours(2), zone),
        computeEndDateTime(date, time.plusHours(2), zone),
    )
    assertEquals(
        ZonedDateTime.of(date, time, zone),
        computeStartDateTime(date, time, zone),
    )
    assertNull(computeStartDateTime(null, null, zone))
    assertEquals(
        com.android.festivar.ui.components.forms.FieldError.EMPTY_EVENT_NAME,
        validateEventName(" ", true),
    )
    assertNull(validateEventName("Festival", true))
    assertTrue(
        isEventFormValid(
            isLoaded = true,
            name = "Festival",
            startDateTime = ZonedDateTime.of(date, time, zone),
            endDateTime = ZonedDateTime.of(date, time.plusHours(2), zone),
            nameError = null,
            endDateError = null,
        ),
    )
  }
}
