// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.model.event

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.FirebaseEmulatorSetup
import com.android.festivar.model.event.announcement.Announcement
import com.android.festivar.model.event.announcement.AnnouncementPriority
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.firestore.NotCachedException
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepositoryFirebase
import com.android.festivar.whileOffline
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.firestore
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EventRepositoryFirebaseTest {
  private lateinit var repository: EventRepositoryFirebase
  private lateinit var event: Event

  private val start = ZonedDateTime.parse("2026-10-17T10:00:00+02:00")

  @Before
  fun setUp() {
    FirebaseEmulatorSetup.configure()
    runBlocking {
      Firebase.auth.signInAnonymously().await()
      val userRepo = UsersRepositoryFirebase(Firebase.firestore)
      userRepo.addUser(User("user-1"))
      userRepo.addUser(User("user-2", "Alex", "Lee"))
    }
    event =
        Event(
            eventId = "event-${UUID.randomUUID()}",
            ownerId = "user-1",
            title = "Fête de l'Asso",
            description = "Description",
            members = listOf(User("user-1")),
            startDate = start,
            endDate = start.plusHours(5),
            location = Location("EPFL", GeoPosition(46.5191, 6.5668)),
            closed = false,
        )
    repository = EventRepositoryFirebase(Firebase.firestore)
  }

  @After
  fun tearDown() {
    runBlocking {
      if (::event.isInitialized) {
        Firebase.firestore.collection("events").document(event.eventId).delete().await()
      }
      val userRepo = UsersRepositoryFirebase(Firebase.firestore)
      runCatching { userRepo.deleteUser("user-1") }
      runCatching { userRepo.deleteUser("user-2") }
      Firebase.auth.signOut()
    }
  }

  /** Breaks if getNewUid returns an empty id or the same id twice. */
  @Test
  fun getNewUid_returnsNonEmptyUniqueIds() {
    val first = repository.getNewUid()
    val second = repository.getNewUid()

    assertTrue(first.isNotEmpty())
    assertNotEquals(first, second)
  }

  /**
   * Breaks if a field of the event is not written to Firestore in its stored form: the members as
   * uids, the dates as ISO text, the location as a map, the tasks as ids, the join code or the
   * roles as names.
   */
  @Test
  fun toFirestoreData_serializesEventFields() {
    val data = invokeToFirestoreData(event)

    assertEquals(event.eventId, data["eventId"])
    assertEquals(event.title, data["title"])
    assertEquals(event.description, data["description"])
    assertEquals(event.members.map { it.uid }, data["members"])
    assertEquals(event.startDate.toString(), data["startDate"])
    assertEquals(event.endDate.toString(), data["endDate"])
    assertEquals(event.location?.toMap(), data["location"])
    assertEquals(emptyList<String>(), data["tasks"])
    assertEquals(event.closed, data["closed"])
    assertEquals(joinCodeOf(event), data["joinCode"])
    assertEquals(mapOf("user-1" to "OWNER"), data["roles"])
  }

  /** Breaks if an added event is not returned the same by getEvent. */
  @Test
  fun addEvent_thenGetEventReturnsIt() = runBlocking {
    repository.addEvent(event)

    assertEquals(event, repository.getEvent(event.eventId))
  }

  /** Breaks if an event whose id is already stored can be added again. */
  @Test
  fun addEvent_withExistingIdThrows() = runBlocking {
    repository.addEvent(event)

    assertThrows { repository.addEvent(event.copy(title = "Other")) }
  }

  /** Breaks if getEvent does not throw for an unknown id. */
  @Test
  fun getEvent_unknownIdThrows() = runBlocking {
    assertThrows { repository.getEvent(event.eventId) }
  }

  /**
   * Breaks if an event without `ownerId` is accepted or the exception does not identify the event.
   */
  @Test
  fun getEvent_withoutOwnerIdIsRefused() = runBlocking {
    eventDocument()
        .set(
            mapOf(
                "eventId" to event.eventId,
                "title" to event.title,
                "startDate" to event.startDate.toString(),
                "endDate" to event.endDate.toString(),
            )
        )
        .await()

    assertThrowsOfType<IllegalArgumentException>("Event '${event.eventId}' has no owner") {
      repository.getEvent(event.eventId)
    }
  }

  /** Breaks if getEventsForUser returns an event the user is not a member of, or misses one. */
  @Test
  fun getEventsForUser_returnsOnlyMatchingEvents() = runBlocking {
    val otherEvent =
        event.copy(
            eventId = "event-${UUID.randomUUID()}",
            ownerId = "other-owner",
            members = listOf(User("other-owner")),
            roles = mapOf("other-owner" to Role.OWNER),
        )
    repository.addEvent(event)
    repository.addEvent(otherEvent)

    try {
      assertEquals(listOf(event), repository.getEventsForUser("user-1"))
      assertTrue(repository.getEventsForUser("unknown").isEmpty())
    } finally {
      Firebase.firestore.collection("events").document(otherEvent.eventId).delete().await()
    }
  }

  /** Breaks if the document lacks the joinCode field, or the lookup reads another field. */
  @Test
  fun getEventsByJoinCode_returnsOnlyTheEventsWithThatCode() = runBlocking {
    val coded = event.copy(eventId = UUID.randomUUID().toString())
    repository.addEvent(coded)
    repository.addEvent(event)

    try {
      assertEquals(listOf(coded), repository.getEventsByJoinCode(joinCodeOf(coded)))
      assertTrue(repository.getEventsByJoinCode("ZZZZZZ").isEmpty())
    } finally {
      Firebase.firestore.collection("events").document(coded.eventId).delete().await()
    }
  }

  /** Breaks if one malformed document carrying the code makes the whole lookup fail. */
  @Test
  fun getEventsByJoinCode_skipsAMalformedDocumentAndReturnsTheGoodEventAlone() = runBlocking {
    val coded = event.copy(eventId = UUID.randomUUID().toString())
    repository.addEvent(coded)
    val events = Firebase.firestore.collection("events")
    val broken = events.document("${coded.eventId}-broken")
    // No title, so the mapper cannot build an event from it.
    broken.set(mapOf("eventId" to broken.id, "joinCode" to joinCodeOf(coded))).await()

    try {
      assertEquals(listOf(coded), repository.getEventsByJoinCode(joinCodeOf(coded)))
    } finally {
      events.document(coded.eventId).delete().await()
      broken.delete().await()
    }
  }

  /**
   * Breaks if one malformed event of a user makes the whole fetch of their events fail, instead of
   * being left out of the result.
   */
  @Test
  fun getEventsForUser_skipsAMalformedDocumentAndReturnsTheGoodEventAlone() = runBlocking {
    repository.addEvent(event)
    val broken = Firebase.firestore.collection("events").document("${event.eventId}-broken")
    // No title, so the mapper cannot build an event from it.
    broken
        .set(mapOf("eventId" to broken.id, "ownerId" to "user-1", "members" to listOf("user-1")))
        .await()

    try {
      assertEquals(listOf(event), repository.getEventsForUser("user-1"))
    } finally {
      broken.delete().await()
    }
  }

  /** Breaks if editEvent does not replace the stored event. */
  @Test
  fun editEvent_updatesExistingEvent() = runBlocking {
    repository.addEvent(event)
    val updatedEvent = event.copy(title = "Updated event", closed = true)

    repository.editEvent(event.eventId, updatedEvent)

    assertEquals(updatedEvent, repository.getEvent(event.eventId))
  }

  /** Breaks if editEvent accepts a new value with another id. */
  @Test
  fun editEvent_withDifferentIdThrows() = runBlocking {
    assertThrows { repository.editEvent(event.eventId, event.copy(eventId = "other-event")) }
  }

  /** Breaks if editEvent does not throw NoSuchElementException for an unknown id. */
  @Test
  fun editEvent_unknownIdThrows() = runBlocking {
    assertThrowsOfType<NoSuchElementException> { repository.editEvent(event.eventId, event) }
  }

  /** Breaks if editing an unknown event creates it. */
  @Test
  fun editEvent_doesNotCreateEventWhenEventDoesNotExist() = runBlocking {
    assertThrowsOfType<NoSuchElementException> { repository.editEvent(event.eventId, event) }

    assertThrowsOfType<NoSuchElementException> { repository.getEvent(event.eventId) }
  }

  /** Breaks if deleteEvent keeps the event. */
  @Test
  fun deleteEvent_removesEvent() = runBlocking {
    repository.addEvent(event)

    repository.deleteEvent(event.eventId)

    assertThrows { repository.getEvent(event.eventId) }
  }

  /** Breaks if deleteEvent does not throw NoSuchElementException for an unknown id. */
  @Test
  fun deleteEvent_unknownIdThrows() = runBlocking {
    assertThrowsOfType<NoSuchElementException> { repository.deleteEvent(event.eventId) }
  }

  /** Breaks if deleting an event already deleted does not throw NoSuchElementException. */
  @Test
  fun deleteEvent_throwsWhenEventWasAlreadyDeleted() = runBlocking {
    repository.addEvent(event)
    repository.deleteEvent(event.eventId)

    assertThrowsOfType<NoSuchElementException> { repository.deleteEvent(event.eventId) }
  }

  /** Breaks if two concurrent deletes of the same event both succeed. */
  @Test
  fun deleteEvent_concurrentDeletesOnlySucceedOnce() = runBlocking {
    repository.addEvent(event)

    val results =
        listOf(
                async { runCatching { repository.deleteEvent(event.eventId) } },
                async { runCatching { repository.deleteEvent(event.eventId) } },
            )
            .awaitAll()

    assertEquals(1, results.count { it.isSuccess })
    assertTrue(results.single { it.isFailure }.exceptionOrNull() is NoSuchElementException)
  }

  /** Breaks if the stored member ids are not read back as their users. */
  @Test
  fun getEvent_deserializesMemberIdsToUsers() = runBlocking {
    val document = Firebase.firestore.collection("events").document(event.eventId)
    document
        .set(
            mapOf(
                "eventId" to event.eventId,
                "ownerId" to event.ownerId,
                "title" to event.title,
                "members" to listOf("user-1", "user-2"),
                "startDate" to event.startDate.toString(),
                "endDate" to event.endDate.toString(),
            )
        )
        .await()

    assertEquals(
        listOf(User("user-1"), User("user-2", "Alex", "Lee")),
        repository.getEvent(event.eventId).members,
    )
  }

  /**
   * Breaks if an event listing a task that does not exist is reported as a missing event: only the
   * event itself missing may throw NoSuchElementException, since Event details leaves the screen on
   * it.
   */
  @Test
  fun getEvent_withAMissingTaskThrowsIllegalStateNotNoSuchElement() = runBlocking {
    storeEventListing(tasks = listOf("missing-task-${UUID.randomUUID()}"))

    assertThrowsOfType<IllegalStateException> { repository.getEvent(event.eventId) }
  }

  /** Breaks if an event listing a member that does not exist is reported as a missing event. */
  @Test
  fun getEvent_withAMissingMemberThrowsIllegalStateNotNoSuchElement() = runBlocking {
    storeEventListing(members = listOf("user-1", "missing-user-${UUID.randomUUID()}"))

    assertThrowsOfType<IllegalStateException> { repository.getEvent(event.eventId) }
  }

  /**
   * Breaks if an event without a members field, whose owner has no document, is reported as a
   * missing event: the owner is read in place of the members.
   */
  @Test
  fun getEvent_withAMissingOwnerAndNoMembersThrowsIllegalStateNotNoSuchElement() = runBlocking {
    storeEventListing(members = null, ownerId = "missing-owner-${UUID.randomUUID()}")

    assertThrowsOfType<IllegalStateException> { repository.getEvent(event.eventId) }
  }

  /**
   * Breaks if an event listing a task that does not exist makes the whole fetch of a user's events
   * fail, instead of being left out while the other events are still returned.
   */
  @Test
  fun getEventsForUser_leavesOutAnEventWithAMissingTask() = runBlocking {
    val readable = event.copy(eventId = "${event.eventId}-readable")
    repository.addEvent(readable)
    storeEventListing(tasks = listOf("missing-task-${UUID.randomUUID()}"))

    try {
      assertEquals(listOf(readable), repository.getEventsForUser("user-1"))
    } finally {
      Firebase.firestore.collection("events").document(readable.eventId).delete().await()
    }
  }

  /** Breaks if the location of an event is not saved with its coordinates and read back. */
  @Test
  fun location_isSavedAndReadBack() = runBlocking {
    repository.addEvent(event)

    assertEquals(event.location, repository.getEvent(event.eventId).location)
  }

  /** Breaks if editing an event to no location keeps the place it had before. */
  @Test
  fun location_isClearedByAnEditWithoutLocation() = runBlocking {
    repository.addEvent(event)

    repository.editEvent(event.eventId, event.copy(location = null))

    assertNull(repository.getEvent(event.eventId).location)
  }

  /** Breaks if an event saved with a text location, before the coordinates, stops loading. */
  @Test
  fun location_savedAsTextReadsAsNoLocation() = runBlocking {
    repository.addEvent(event)
    eventDocument().update("location", "EPFL").await()

    assertNull(repository.getEvent(event.eventId).location)
  }

  /**
   * Breaks if a document missing optional fields, or with null announcements, is not read with
   * their default values.
   */
  @Test
  fun getEvent_usesDefaultsForMissingOptionalFields() = runBlocking {
    val document = Firebase.firestore.collection("events").document(event.eventId)
    document
        .set(
            mapOf(
                "ownerId" to event.ownerId,
                "title" to event.title,
                "startDate" to event.startDate.toString(),
                "endDate" to event.endDate.toString(),
            )
        )
        .await()

    val result = repository.getEvent(event.eventId)

    assertEquals(event.eventId, result.eventId)
    assertEquals("", result.description)
    assertNull(result.location)
    assertEquals(listOf(User("user-1")), result.members)
    assertTrue(result.tasks.isEmpty())
    assertFalse(result.closed)
    assertTrue(result.announcements.isEmpty())

    // A null field reads as absent, while another type is malformed (see the test below).
    document.update("announcements", null).await()
    assertTrue(repository.getEvent(event.eventId).announcements.isEmpty())
  }

  /** Breaks if stored chat IDs are not deserialized from Firestore. */
  @Test
  fun getEvent_readsStoredChatIds() = runBlocking {
    val chatIds = listOf("chat-1", "chat-2")
    repository.addEvent(event.copy(chatIds = chatIds))

    assertEquals(chatIds, repository.getEvent(event.eventId).chatIds)
  }

  /** Breaks if a non-string stored chat ID is accepted. */
  @Test
  fun getEvent_rejectsNonStringChatIds() = runBlocking {
    repository.addEvent(event)
    eventDocument().update("chatIds", listOf(42)).await()

    assertThrowsOfType<IllegalArgumentException>("Invalid chatId data: 42") {
      repository.getEvent(event.eventId)
    }
  }

  /**
   * Breaks if an event stored without chatIds does not take its legacy chatId as its chat or,
   * without that either, its document id.
   */
  @Test
  fun getEvent_fallsBackToLegacyChatIdThenDocumentId() = runBlocking {
    writeEventDocument()
    eventDocument().update("chatId", "legacy-chat").await()

    assertEquals(listOf("legacy-chat"), repository.getEvent(event.eventId).chatIds)

    eventDocument()
        .update(mapOf("chatId" to FieldValue.delete(), "eventId" to FieldValue.delete()))
        .await()

    assertEquals(listOf(event.eventId), repository.getEvent(event.eventId).chatIds)
  }

  // --------------------------------------- roles ------------------------------------------ //

  /** Breaks if addEvent or editEvent do not write the roles, so a role change vanishes on save. */
  @Test
  fun addEventAndEditEvent_saveTheRoles() = runBlocking {
    val created = event.addMember(User("user-2", "Alex", "Lee"))
    repository.addEvent(created)
    assertEquals(created, repository.getEvent(event.eventId))

    val edited = created.setRole("user-1", "user-2", Role.STAFF)
    repository.editEvent(event.eventId, edited)
    assertEquals(edited, repository.getEvent(event.eventId))
  }

  /** Writes the event document by hand, with the members user-1 and user-2 and the raw [roles]. */
  private suspend fun writeTwoMemberEvent(roles: Any?) {
    eventDocument()
        .set(
            mapOf(
                "eventId" to event.eventId,
                "ownerId" to event.ownerId,
                "title" to event.title,
                "members" to listOf("user-1", "user-2"),
                "roles" to roles,
                "startDate" to event.startDate.toString(),
                "endDate" to event.endDate.toString(),
            )
        )
        .await()
  }

  /**
   * Breaks if an event saved before roles were stored, with a null or no roles field, does not give
   * OWNER to its owner and the default role to the other members. TEMPORARY, like repairRoles in
   * EventRepositoryFirebase: delete it with it.
   */
  @Test
  fun getEvent_withoutRoles_givesOwnerToTheOwnerAndTheDefaultRoleToTheOthers() = runBlocking {
    val defaultRoles = mapOf("user-1" to Role.OWNER, "user-2" to DEFAULT_ROLE)

    // A null field reads as absent, while another type is malformed (see the test below).
    writeTwoMemberEvent(roles = null)
    assertEquals(defaultRoles, repository.getEvent(event.eventId).roles)

    eventDocument().update(mapOf("roles" to FieldValue.delete())).await()
    assertEquals(defaultRoles, repository.getEvent(event.eventId).roles)
  }

  /**
   * Breaks if roles out of sync with the members, as an older version of the app writes them, are
   * read as stored: the owner must get OWNER back, a user who left loses their role and another
   * OWNER drops to the default role. TEMPORARY, like repairRoles in EventRepositoryFirebase: delete
   * them together.
   */
  @Test
  fun getEvent_repairsRolesOutOfSyncWithTheMembers() = runBlocking {
    // The owner lost OWNER, and a user who left the event kept a role.
    writeTwoMemberEvent(
        roles = mapOf("user-1" to "VISITOR", "user-2" to "STAFF", "gone" to "ADMIN")
    )
    assertEquals(
        mapOf("user-1" to Role.OWNER, "user-2" to Role.STAFF),
        repository.getEvent(event.eventId).roles,
    )

    // The owner has no role, and another member has OWNER.
    writeTwoMemberEvent(roles = mapOf("user-2" to "OWNER"))
    assertEquals(
        mapOf("user-1" to Role.OWNER, "user-2" to DEFAULT_ROLE),
        repository.getEvent(event.eventId).roles,
    )
  }

  /** Breaks if malformed stored roles are read with made-up values, or if the error is unclear. */
  @Test
  fun malformedStoredRoles_areRefused_namingTheEvent() = runBlocking {
    val invalid = "Invalid role data for event ${event.eventId}"

    writeEventDocument(roles = "not a map")
    assertThrowsOfType<IllegalArgumentException>("$invalid.") { repository.getEvent(event.eventId) }

    writeEventDocument(roles = mapOf("user-1" to 3))
    assertThrowsOfType<IllegalArgumentException>("$invalid: user-1=3.") {
      repository.getEvent(event.eventId)
    }

    writeEventDocument(roles = mapOf("user-1" to "KING"))
    assertThrowsOfType<IllegalArgumentException>("$invalid: unknown role 'KING'.") {
      repository.getEvent(event.eventId)
    }
  }

  // ----------------------------------- announcements -------------------------------------- //

  /** Every field away from its default, with a named zone, so a lossy mapping shows. */
  private val fullAnnouncement =
      Announcement(
          announcementId = "a-full",
          title = "Gates open",
          authorId = "author-1",
          content = "Main gate at 18:00.",
          priority = AnnouncementPriority.WARNING,
          updatedAt = ZonedDateTime.of(2026, 10, 17, 9, 30, 15, 0, ZoneId.of("Europe/Zurich")),
          links = listOf("https://example.com/map", "https://example.com/faq"),
          pinned = true,
      )

  private fun announcement(id: String, title: String = "Announcement $id") =
      Announcement(announcementId = id, title = title, authorId = "author-1", updatedAt = start)

  /**
   * Breaks if an added announcement loses a field, comes back in another order, or changes the
   * event.
   */
  @Test
  fun addAnnouncement_storesItAfterTheExistingOnes_andKeepsTheEvent() = runBlocking {
    val first = announcement("a1")
    repository.addEvent(event.copy(announcements = listOf(first)))

    repository.addAnnouncement(event.eventId, fullAnnouncement)

    assertEquals(
        event.copy(announcements = listOf(first, fullAnnouncement)),
        repository.getEvent(event.eventId),
    )
  }

  /** Breaks if a used id replaces the stored announcement, or a full event goes past the limit. */
  @Test
  fun addAnnouncement_refusesAUsedIdAndAFullEvent_andAddsNothing() = runBlocking {
    val full = (1..MAX_ANNOUNCEMENTS_PER_EVENT).map { announcement("a$it") }
    repository.addEvent(event.copy(announcements = full))

    assertThrowsOfType<IllegalArgumentException>("This announcement is already in the event.") {
      repository.addAnnouncement(event.eventId, announcement("a1", title = "Other"))
    }
    assertThrowsOfType<IllegalArgumentException>(
        "An event cannot have more than $MAX_ANNOUNCEMENTS_PER_EVENT announcements."
    ) {
      repository.addAnnouncement(event.eventId, announcement("one-too-many"))
    }

    assertEquals(full, repository.getEvent(event.eventId).announcements)
  }

  /** Breaks if two concurrent adds overwrite each other instead of keeping both. */
  @Test
  fun addAnnouncement_concurrentAddsKeepBoth() = runBlocking {
    repository.addEvent(event)
    val added = listOf(announcement("a1"), announcement("a2"))

    added.map { async { repository.addAnnouncement(event.eventId, it) } }.awaitAll()

    assertEquals(added.toSet(), repository.getEvent(event.eventId).announcements.toSet())
  }

  /** Breaks if an edited announcement moves, or a delete removes or reorders the others. */
  @Test
  fun editAnnouncement_replacesItInPlace_andDeleteAnnouncementRemovesOnlyIt() = runBlocking {
    val (a1, a2, a3) = listOf(announcement("a1"), announcement("a2"), announcement("a3"))
    repository.addEvent(event.copy(announcements = listOf(a1, a2, a3)))
    val edited = fullAnnouncement.copy(announcementId = "a2")

    repository.editAnnouncement(event.eventId, edited)
    assertEquals(
        event.copy(announcements = listOf(a1, edited, a3)),
        repository.getEvent(event.eventId),
    )

    repository.deleteAnnouncement(event.eventId, "a2")
    assertEquals(event.copy(announcements = listOf(a1, a3)), repository.getEvent(event.eventId))
  }

  /** Breaks if pinning an announcement overwrites an edit made to it elsewhere. */
  @Test
  fun setAnnouncementPinned_preservesTheLatestAnnouncementFields() = runBlocking {
    val original = fullAnnouncement.copy(pinned = false)
    repository.addEvent(event.copy(announcements = listOf(original)))
    val editedElsewhere = original.copy(title = "Updated elsewhere", content = "New details")
    repository.editAnnouncement(event.eventId, editedElsewhere)

    val pinned = repository.setAnnouncementPinned(event.eventId, original.announcementId, true)

    assertEquals(editedElsewhere.copy(pinned = true), pinned)
    assertEquals(listOf(pinned), repository.getEvent(event.eventId).announcements)
  }

  /**
   * Breaks if pinning in a missing event or a missing announcement does not throw, or changes or
   * creates anything.
   */
  @Test
  fun setAnnouncementPinned_missingEventOrAnnouncementThrowsAndChangesNothing() = runBlocking {
    assertThrowsOfType<NoSuchElementException> {
      repository.setAnnouncementPinned(event.eventId, "a1", true)
    }
    assertFalse(eventDocument().get().await().exists())

    val stored = announcement("a1")
    repository.addEvent(event.copy(announcements = listOf(stored)))
    assertThrowsOfType<IllegalArgumentException> {
      repository.setAnnouncementPinned(event.eventId, "missing", true)
    }

    assertEquals(listOf(stored), repository.getEvent(event.eventId).announcements)
  }

  /**
   * Breaks if editing or deleting an unknown announcement succeeds, adds it, or changes the stored
   * ones.
   */
  @Test
  fun editAndDeleteAnnouncement_withAnUnknownIdThrow_andChangeNothing() = runBlocking {
    val stored = announcement("a1")
    repository.addEvent(event.copy(announcements = listOf(stored)))

    assertThrowsOfType<IllegalArgumentException> {
      repository.editAnnouncement(event.eventId, announcement("unknown"))
    }
    assertThrowsOfType<IllegalArgumentException> {
      repository.deleteAnnouncement(event.eventId, "unknown")
    }

    assertEquals(listOf(stored), repository.getEvent(event.eventId).announcements)
  }

  /**
   * Breaks if an announcement change in a missing event fails with another error or creates the
   * event.
   */
  @Test
  fun announcementChanges_inAMissingEventThrow_andCreateNothing() = runBlocking {
    assertThrowsOfType<NoSuchElementException> {
      repository.addAnnouncement(event.eventId, announcement("a1"))
    }
    assertThrowsOfType<NoSuchElementException> {
      repository.editAnnouncement(event.eventId, announcement("a1"))
    }
    assertThrowsOfType<NoSuchElementException> {
      repository.deleteAnnouncement(event.eventId, "a1")
    }

    assertFalse(eventDocument().get().await().exists())
  }

  /** Breaks if addEvent or editEvent do not write the announcements, so they vanish on save. */
  @Test
  fun addEventAndEditEvent_saveTheAnnouncements() = runBlocking {
    val created = event.copy(announcements = listOf(fullAnnouncement, announcement("a1")))
    repository.addEvent(created)
    assertEquals(created, repository.getEvent(event.eventId))

    val edited = created.copy(announcements = listOf(announcement("a2")))
    repository.editEvent(event.eventId, edited)
    assertEquals(edited, repository.getEvent(event.eventId))
  }

  /**
   * Breaks if malformed stored announcements are skipped, read with made-up values or overwritten
   * by an add, or the error does not name the event.
   */
  @Test
  fun malformedStoredAnnouncements_areRefused_namingTheEvent() = runBlocking {
    val invalid = "Invalid announcement data for event ${event.eventId}"

    writeEventDocument(announcements = "not a list")
    assertThrowsOfType<IllegalArgumentException>("$invalid.") { repository.getEvent(event.eventId) }
    assertThrowsOfType<IllegalArgumentException>("$invalid.") {
      repository.addAnnouncement(event.eventId, announcement("a1"))
    }
    assertEquals("not a list", eventDocument().get().await().get("announcements"))

    writeEventDocument(announcements = listOf("not an announcement"))
    assertThrowsOfType<IllegalArgumentException>("$invalid.") { repository.getEvent(event.eventId) }

    writeEventDocument(announcements = listOf(fullAnnouncement.toMap() - "title"))
    assertThrowsOfType<IllegalArgumentException>(
        "$invalid: Invalid announcement data: 'title' is missing or invalid."
    ) {
      repository.getEvent(event.eventId)
    }
  }

  private fun eventDocument() = Firebase.firestore.collection("events").document(event.eventId)

  /**
   * Stores the event with ids, which no document backs, as its tasks, members or owner. A null
   * [members] leaves the field out, so the owner is read in its place.
   */
  private suspend fun storeEventListing(
      tasks: List<String> = emptyList(),
      members: List<String>? = listOf("user-1"),
      ownerId: String = event.ownerId,
  ) {
    eventDocument()
        .set(
            mapOf(
                "eventId" to event.eventId,
                "ownerId" to ownerId,
                "title" to event.title,
                "tasks" to tasks,
                "startDate" to event.startDate.toString(),
                "endDate" to event.endDate.toString(),
            ) + if (members == null) emptyMap() else mapOf("members" to members)
        )
        .await()
  }

  /** Writes the event document by hand, with the given raw `announcements` and `roles` fields. */
  private suspend fun writeEventDocument(
      announcements: Any = emptyList<Any>(),
      roles: Any? = null,
  ) {
    eventDocument()
        .set(
            mapOf(
                "eventId" to event.eventId,
                "ownerId" to event.ownerId,
                "title" to event.title,
                "startDate" to event.startDate.toString(),
                "endDate" to event.endDate.toString(),
                "announcements" to announcements,
                "roles" to roles,
            )
        )
        .await()
  }

  /** Breaks if an event read online, with its announcements, cannot be read again offline. */
  @Test
  fun getEvent_offline_returnsTheEventReadBefore() = runBlocking {
    event = event.copy(announcements = listOf(announcement("a1")))
    repository.addEvent(event)
    repository.getEvent(event.eventId)

    assertEquals(event, whileOffline { repository.getEvent(event.eventId) })
  }

  /** Breaks if an event never read fails offline with another error than not cached. */
  @Test
  fun getEvent_offline_throwsNotCachedForAnEventNeverRead() = runBlocking {
    whileOffline { assertThrowsOfType<NotCachedException> { repository.getEvent(event.eventId) } }
  }

  /** Breaks if the events of a user read online are not listed again offline. */
  @Test
  fun getEventsForUser_offline_returnsTheEventsReadBefore() = runBlocking {
    repository.addEvent(event)
    repository.getEventsForUser("user-1")

    // Other tests may have cached other events of user-1, so only this one is looked for.
    assertTrue(whileOffline { repository.getEventsForUser("user-1") }.contains(event))
  }

  /** Breaks if the events of a user never read are shown offline as an empty list. */
  @Test
  fun getEventsForUser_offline_throwsNotCachedForAUserNeverRead() = runBlocking {
    whileOffline {
      assertThrowsOfType<NotCachedException> {
        repository.getEventsForUser("user-${UUID.randomUUID()}")
      }
    }
  }

  /** Breaks if an event read online is lost from the disk cache when the app restarts. */
  @Test
  fun getEvent_offlineAfterARestart_returnsTheEventReadBefore() = runBlocking {
    repository.addEvent(event)
    repository.getEvent(event.eventId)

    FirebaseEmulatorSetup.restartFirestore()
    val restarted = EventRepositoryFirebase(Firebase.firestore)

    assertEquals(event, whileOffline { restarted.getEvent(event.eventId) })
  }

  private suspend fun assertThrows(block: suspend () -> Unit) {
    var thrown = false
    try {
      block()
    } catch (_: Exception) {
      thrown = true
    }
    assertTrue("Expected an exception", thrown)
  }

  /** Checks that [block] throws a [T], with [message] when it is given. */
  private suspend inline fun <reified T : Throwable> assertThrowsOfType(
      message: String? = null,
      crossinline block: suspend () -> Unit,
  ) {
    var thrown: Throwable? = null
    try {
      block()
    } catch (exception: Exception) {
      thrown = exception
    }
    assertTrue("Expected ${T::class.java.simpleName} but got $thrown", thrown is T)
    if (message != null) assertEquals(message, thrown?.message)
  }

  @Suppress("UNCHECKED_CAST")
  private fun invokeToFirestoreData(event: Event): Map<String, Any?> {
    val method =
        EventRepositoryFirebase::class.java.getDeclaredMethod("toFirestoreData", Event::class.java)
    method.isAccessible = true
    return method.invoke(repository, event) as Map<String, Any?>
  }

  private companion object {
    @JvmStatic
    @BeforeClass
    fun configureFirestoreEmulator() {
      FirebaseEmulatorSetup.configure()
    }
  }
}
