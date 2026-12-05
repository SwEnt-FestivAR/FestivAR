// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.model.event

import com.android.festivar.model.event.announcement.Announcement
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.model.user.User
import java.time.ZonedDateTime
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class EventsRepositoryLocalTest {
  private lateinit var repository: EventsRepositoryLocal

  private val start = ZonedDateTime.parse("2026-10-17T10:00:00+02:00")
  private val sara = User("u1")

  private val event =
      Event(
          eventId = "1",
          ownerId = sara.uid,
          title = "Fête de l'Asso",
          members = listOf(sara),
          startDate = start,
          endDate = start.plusHours(13),
      )
  private val otherEvent =
      Event(
          eventId = "2",
          ownerId = "owner",
          title = "Soirée Jazz",
          startDate = start,
          endDate = start.plusHours(5),
      )
  private val announcement =
      Announcement(announcementId = "a1", title = "Gates open", authorId = "u1", updatedAt = start)
  private val eventWithAnnouncement = event.copy(announcements = listOf(announcement))

  @Before
  fun setUp() {
    repository = EventsRepositoryLocal()
  }

  /** Breaks if getNewUid returns an empty id or the same id twice. */
  @Test
  fun getNewUid_generatesDifferentNonEmptyIdentifiers() {
    val uid = repository.getNewUid()
    val otherUid = repository.getNewUid()
    assertTrue(uid.isNotEmpty())
    assertTrue(otherUid.isNotEmpty())
    assertNotEquals(uid, otherUid)
  }

  /** Breaks if a repository built without events does not start empty. */
  @Test fun startsEmptyByDefault() = runTest { assertTrue(repository.getAllEvents().isEmpty()) }

  /** Breaks if the initial events are not all stored, in their order. */
  @Test
  fun startsWithInitialEvents() = runTest {
    repository = EventsRepositoryLocal(listOf(event, otherEvent))
    assertEquals(listOf(event, otherEvent), repository.getAllEvents())
  }

  /** Breaks if initial events with a duplicated id are accepted. */
  @Test
  fun initialEventsWithDuplicatedIdThrows() {
    assertThrows(IllegalArgumentException::class.java) {
      EventsRepositoryLocal(listOf(event, otherEvent.copy(eventId = event.eventId)))
    }
  }

  /** Breaks if an added event is not returned by getEvent and getAllEvents. */
  @Test
  fun addEvent_thenGetEventAndGetAllEventsReturnIt() = runTest {
    repository.addEvent(event)
    assertEquals(event, repository.getEvent(event.eventId))
    assertEquals(listOf(event), repository.getAllEvents())
  }

  /** Breaks if an event whose id is already stored can be added again. */
  @Test
  fun addEvent_withExistingIdThrows() = runTest {
    repository.addEvent(event)
    assertThrows(IllegalArgumentException::class.java) {
      runBlocking { repository.addEvent(event.copy(title = "Other")) }
    }
  }

  /** Breaks if the list returned by getAllEvents changes when an event is added later. */
  @Test
  fun getAllEvents_returnsACopy() = runTest {
    repository.addEvent(event)
    val events = repository.getAllEvents()
    repository.addEvent(otherEvent)
    assertEquals(listOf(event), events)
  }

  /** Breaks if getEvent returns another event than the one with the given id. */
  @Test
  fun getEvent_findsTheEventAmongOthers() = runTest {
    repository = EventsRepositoryLocal(listOf(event, otherEvent))
    assertEquals(otherEvent, repository.getEvent(otherEvent.eventId))
  }

  /** Breaks if getEvent does not throw NoSuchElementException for an unknown id. */
  @Test
  fun getEvent_unknownIdThrows() {
    assertThrows(NoSuchElementException::class.java) {
      runBlocking { repository.getEvent("unknown") }
    }
  }

  /** Breaks if getEventsForUser returns an event the user is not a member of. */
  @Test
  fun getEventsForUser_returnsOnlyEventsTheUserIsAMemberOf() = runTest {
    repository = EventsRepositoryLocal(listOf(event, otherEvent))
    assertEquals(listOf(event), repository.getEventsForUser(sara.uid))
    assertTrue(repository.getEventsForUser("unknown").isEmpty())
  }

  /** Breaks if the join code lookup compares the raw id or matches on a prefix of the code. */
  @Test
  fun getEventsByJoinCode_returnsEveryEventWithThatCodeAndNothingElse() = runTest {
    val fete = event.copy(eventId = "fete2026")
    val feteBis = otherEvent.copy(eventId = "fete-2026-bis")
    val noel = otherEvent.copy(eventId = "noel-12")
    repository = EventsRepositoryLocal(listOf(fete, feteBis, noel))

    assertEquals(listOf(fete, feteBis), repository.getEventsByJoinCode("FETE20"))
    assertTrue(repository.getEventsByJoinCode("NOEL1").isEmpty())
    assertTrue(repository.getEventsByJoinCode("ZZZZZZ").isEmpty())
  }

  /** Breaks if the local repository drops the location when it adds, edits or reads an event. */
  @Test
  fun location_isKeptByAddAndEdit() = runTest {
    val epfl = Location("EPFL", GeoPosition(46.5191, 6.5668))
    repository.addEvent(event.copy(location = epfl))
    assertEquals(epfl, repository.getEvent(event.eventId).location)

    val vidy = Location("Vidy", GeoPosition(46.5137, 6.6012))
    repository.editEvent(event.eventId, event.copy(location = vidy))
    assertEquals(vidy, repository.getEvent(event.eventId).location)

    repository.editEvent(event.eventId, event.copy(location = null))
    assertNull(repository.getEvent(event.eventId).location)
  }

  /** Breaks if editEvent does not replace the stored event or adds a second one. */
  @Test
  fun editEvent_replacesTheEvent() = runTest {
    repository.addEvent(event)
    val edited = event.copy(title = "Fête de l'Asso 2026")
    repository.editEvent(event.eventId, edited)
    assertEquals(edited, repository.getEvent(event.eventId))
    assertEquals(1, repository.getAllEvents().size)
  }

  /** Breaks if editEvent accepts a new value whose id differs from the edited one. */
  @Test
  fun editEvent_withDifferentIdThrows() = runTest {
    repository.addEvent(event)
    assertThrows(IllegalArgumentException::class.java) {
      runBlocking { repository.editEvent(event.eventId, otherEvent) }
    }
  }

  /** Breaks if editEvent does not throw NoSuchElementException for an unknown id. */
  @Test
  fun editEvent_unknownIdThrows() {
    assertThrows(NoSuchElementException::class.java) {
      runBlocking { repository.editEvent(event.eventId, event) }
    }
  }

  /** Breaks if deleteEvent keeps the event or removes another one. */
  @Test
  fun deleteEvent_removesTheEvent() = runTest {
    repository = EventsRepositoryLocal(listOf(event, otherEvent))
    repository.deleteEvent(event.eventId)
    assertEquals(listOf(otherEvent), repository.getAllEvents())
  }

  /** Breaks if deleteEvent does not throw NoSuchElementException for an unknown id. */
  @Test
  fun deleteEvent_unknownIdThrows() {
    assertThrows(NoSuchElementException::class.java) {
      runBlocking { repository.deleteEvent("unknown") }
    }
  }

  /** Breaks if addAnnouncement does not add it to the given event or also changes another event. */
  @Test
  fun addAnnouncement_addsItToTheEventOnly() = runTest {
    repository = EventsRepositoryLocal(listOf(event, otherEvent))
    repository.addAnnouncement(event.eventId, announcement)
    assertEquals(eventWithAnnouncement, repository.getEvent(event.eventId))
    assertEquals(otherEvent, repository.getEvent(otherEvent.eventId))
  }

  /** Breaks if an announcement whose id is already in the event is added or changes the event. */
  @Test
  fun addAnnouncement_withExistingIdThrowsAndKeepsTheEvent() = runTest {
    repository = EventsRepositoryLocal(listOf(eventWithAnnouncement))
    assertThrows(IllegalArgumentException::class.java) {
      runBlocking {
        repository.addAnnouncement(
            event.eventId,
            announcement.editTitle("Gates open later", at = start.plusMinutes(1)),
        )
      }
    }
    assertEquals(eventWithAnnouncement, repository.getEvent(event.eventId))
  }

  /** Breaks if an announcement is added to an event that already holds the maximum. */
  @Test
  fun addAnnouncement_toFullEventThrowsAndKeepsTheEvent() = runTest {
    val fullEvent =
        event.copy(
            announcements =
                (1..MAX_ANNOUNCEMENTS_PER_EVENT).map { i ->
                  announcement.copy(announcementId = "a$i")
                }
        )
    repository = EventsRepositoryLocal(listOf(fullEvent))
    assertThrows(IllegalArgumentException::class.java) {
      runBlocking {
        repository.addAnnouncement(
            event.eventId,
            announcement.copy(announcementId = "a${MAX_ANNOUNCEMENTS_PER_EVENT + 1}"),
        )
      }
    }
    assertEquals(fullEvent, repository.getEvent(event.eventId))
  }

  /** Breaks if addAnnouncement does not throw NoSuchElementException for an unknown event. */
  @Test
  fun addAnnouncement_unknownEventThrows() {
    assertThrows(NoSuchElementException::class.java) {
      runBlocking { repository.addAnnouncement("unknown", announcement) }
    }
  }

  /**
   * Breaks if editAnnouncement does not replace the announcement at its place or changes another.
   */
  @Test
  fun editAnnouncement_replacesTheAnnouncement() = runTest {
    val other = announcement.copy(announcementId = "a2", title = "Bar opens")
    repository =
        EventsRepositoryLocal(listOf(event.copy(announcements = listOf(announcement, other))))
    val edited = announcement.editTitle("Gates open later", at = start.plusMinutes(1)).togglePin()
    repository.editAnnouncement(event.eventId, edited)
    assertEquals(listOf(edited, other), repository.getEvent(event.eventId).announcements)
  }

  /** Breaks if editing an announcement not in the event does not throw or changes the event. */
  @Test
  fun editAnnouncement_missingAnnouncementThrowsAndKeepsTheEvent() = runTest {
    repository = EventsRepositoryLocal(listOf(eventWithAnnouncement))
    assertThrows(IllegalArgumentException::class.java) {
      runBlocking {
        repository.editAnnouncement(event.eventId, announcement.copy(announcementId = "a2"))
      }
    }
    assertEquals(eventWithAnnouncement, repository.getEvent(event.eventId))
  }

  /** Breaks if editAnnouncement does not throw NoSuchElementException for an unknown event. */
  @Test
  fun editAnnouncement_unknownEventThrows() {
    assertThrows(NoSuchElementException::class.java) {
      runBlocking { repository.editAnnouncement("unknown", announcement) }
    }
  }

  /**
   * Breaks if setAnnouncementPinned does not pin and return the target announcement, or changes
   * another announcement or event.
   */
  @Test
  fun setAnnouncementPinned_updatesOnlyTheTargetAnnouncement() = runTest {
    val otherAnnouncement = announcement.copy(announcementId = "a2", title = "Bar opens")
    val eventWithAnnouncements = event.copy(announcements = listOf(announcement, otherAnnouncement))
    repository = EventsRepositoryLocal(listOf(eventWithAnnouncements, otherEvent))

    val updated = repository.setAnnouncementPinned(event.eventId, announcement.announcementId, true)

    assertEquals(announcement.copy(pinned = true), updated)
    assertEquals(
        listOf(announcement.copy(pinned = true), otherAnnouncement),
        repository.getEvent(event.eventId).announcements,
    )
    assertEquals(otherEvent, repository.getEvent(otherEvent.eventId))
  }

  /** Breaks if pinning an announcement not in the event does not throw or changes the event. */
  @Test
  fun setAnnouncementPinned_missingAnnouncementThrowsAndKeepsTheEvent() = runTest {
    repository = EventsRepositoryLocal(listOf(eventWithAnnouncement))

    assertThrows(IllegalArgumentException::class.java) {
      runBlocking { repository.setAnnouncementPinned(event.eventId, "missing", true) }
    }

    assertEquals(eventWithAnnouncement, repository.getEvent(event.eventId))
  }

  /** Breaks if setAnnouncementPinned does not throw NoSuchElementException for an unknown event. */
  @Test
  fun setAnnouncementPinned_unknownEventThrows() {
    assertThrows(NoSuchElementException::class.java) {
      runBlocking { repository.setAnnouncementPinned("unknown", announcement.announcementId, true) }
    }
  }

  /** Breaks if deleteAnnouncement keeps the announcement or changes another field of the event. */
  @Test
  fun deleteAnnouncement_removesTheAnnouncement() = runTest {
    repository = EventsRepositoryLocal(listOf(eventWithAnnouncement))
    repository.deleteAnnouncement(event.eventId, announcement.announcementId)
    assertEquals(event, repository.getEvent(event.eventId))
  }

  /** Breaks if deleting an announcement not in the event does not throw or changes the event. */
  @Test
  fun deleteAnnouncement_missingAnnouncementThrowsAndKeepsTheEvent() = runTest {
    repository = EventsRepositoryLocal(listOf(eventWithAnnouncement))
    assertThrows(IllegalArgumentException::class.java) {
      runBlocking { repository.deleteAnnouncement(event.eventId, "unknown") }
    }
    assertEquals(eventWithAnnouncement, repository.getEvent(event.eventId))
  }

  /** Breaks if deleteAnnouncement does not throw NoSuchElementException for an unknown event. */
  @Test
  fun deleteAnnouncement_unknownEventThrows() {
    assertThrows(NoSuchElementException::class.java) {
      runBlocking { repository.deleteAnnouncement("unknown", announcement.announcementId) }
    }
  }
}
