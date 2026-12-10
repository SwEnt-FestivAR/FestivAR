// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event.join

import com.android.festivar.R
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepository
import com.android.festivar.model.user.UsersRepositoryLocal
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class JoinEventViewModelTest {
  private val start = ZonedDateTime.of(2026, 10, 17, 10, 0, 0, 0, ZoneId.of("Europe/Zurich"))
  private val ada = User(uid = "uid-ada", name = "Ada", surname = "Lovelace")
  private val sami =
      User(uid = "uid-sami", name = "Sami", surname = "Kabbaj", joinedEvents = listOf("fete2026"))

  // The code of fete2026 is FETE20.
  private val fete =
      Event(
          eventId = "fete2026",
          ownerId = sami.uid,
          title = "Fete de l'Asso 2026",
          members = listOf(sami),
          startDate = start,
          endDate = start.plusHours(8),
      )
  private val noel =
      Event(
          eventId = "noel-12",
          ownerId = "owner",
          title = "Noel",
          startDate = start.plusDays(60),
          endDate = start.plusDays(60).plusHours(3),
      )

  /** Delegates to [local] and counts the calls to [editEvent]. */
  private class CountingEvents(private val local: EventsRepository) : EventsRepository by local {
    var writes = 0

    override suspend fun editEvent(eventId: String, newValue: Event) {
      writes++
      local.editEvent(eventId, newValue)
    }
  }

  /** Delegates to [local] and counts the calls to [editUser]. */
  private class CountingUsers(private val local: UsersRepository) : UsersRepository by local {
    var writes = 0

    override suspend fun editUser(uId: String, newValue: User) {
      writes++
      local.editUser(uId, newValue)
    }
  }

  private val events = CountingEvents(EventsRepositoryLocal(listOf(fete, noel)))
  private val users = CountingUsers(UsersRepositoryLocal(listOf(ada, sami)))

  @Before
  fun setUp() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private fun viewModel(
      userId: String = ada.uid,
      eventsRepository: EventsRepository = events,
      usersRepository: UsersRepository = users,
  ) =
      JoinEventViewModel(
          userId,
          DataRepositoryLocal(
              FakeAuthRepository(),
              eventsRepository = eventsRepository,
              usersRepository = usersRepository,
          ),
      )

  private fun memberIds(eventId: String) = runBlocking {
    events.getEvent(eventId)
  }
      .members
      .map { it.uid }

  private fun joinedEvents(uid: String) = runBlocking { users.getUser(uid) }.joinedEvents

  /** An events repository whose lookup by join code fails with `offline`. */
  private fun offlineEvents() =
      object : EventsRepository by events {
        override suspend fun getEventsByJoinCode(code: String): List<Event> =
            throw IllegalStateException("offline")
      }

  /** Breaks if a typed code is not uppercased or keeps characters other than letters and digits. */
  @Test
  fun aTypedCodeIsUppercasedAndStrippedToLettersAndDigits() {
    val viewModel = viewModel()

    viewModel.setCode("fe-te 2")

    assertEquals("FETE2", viewModel.uiState.value.code)
  }

  /**
   * Breaks if a letter with an accent, a digit of another script or a letter that grows when
   * uppercased takes a cell: no event id holds one, so the code could never match.
   */
  @Test
  fun aCharacterNoEventIdCanHoldIsDroppedInsteadOfTakingACell() {
    val viewModel = viewModel()

    viewModel.setCode("\u00e9f\u0663e\u00dft\u4e2d2")

    assertEquals("FET2", viewModel.uiState.value.code)
  }

  /**
   * Breaks if a complete code being read shows nothing, or if the mark stays once the events came.
   */
  @Test
  fun aCompleteCodeIsMarkedAsLookedUpUntilItsEventsCame() {
    val gate = CompletableDeferred<Unit>()
    val slow =
        object : EventsRepository by events {
          override suspend fun getEventsByJoinCode(code: String): List<Event> {
            gate.await()
            return events.getEventsByJoinCode(code)
          }
        }
    val viewModel = viewModel(eventsRepository = slow)

    viewModel.setCode("FETE2")
    assertFalse(viewModel.uiState.value.isLookingUp)
    viewModel.setCode("FETE20")
    assertTrue(viewModel.uiState.value.isLookingUp)
    gate.complete(Unit)

    assertFalse(viewModel.uiState.value.isLookingUp)
    assertEquals(listOf(fete.eventId), viewModel.uiState.value.matches.map { it.id })
  }

  /** Breaks if the mark of a running lookup stays after the lookup failed or was given up. */
  @Test
  fun aLookupThatFailedOrWasGivenUpIsNoLongerMarkedAsRunning() {
    val failed = viewModel(eventsRepository = offlineEvents())
    failed.setCode("FETE20")
    assertFalse(failed.uiState.value.isLookingUp)

    val never =
        object : EventsRepository by events {
          override suspend fun getEventsByJoinCode(code: String): List<Event> =
              CompletableDeferred<List<Event>>().await()
        }
    val givenUp = viewModel(eventsRepository = never)
    givenUp.setCode("FETE20")
    assertTrue(givenUp.uiState.value.isLookingUp)
    givenUp.setCode("FETE2")
    assertFalse(givenUp.uiState.value.isLookingUp)
  }

  /** An events repository where [goneId] was deleted after the lookup: reading it finds nothing. */
  private fun eventsWhereIsGone(goneId: String) =
      object : EventsRepository by events {
        override suspend fun getEvent(eventId: String): Event =
            if (eventId == goneId) throw NoSuchElementException("gone")
            else events.getEvent(eventId)
      }

  /**
   * Breaks if joining an event deleted since the code matched keeps its card, whose button could
   * never work, says only that the join failed, or stays on joining.
   */
  @Test
  fun anEventDeletedSinceTheCodeMatchedLosesItsCardAndIsSaidToBeGone() {
    val viewModel = viewModel(eventsRepository = eventsWhereIsGone(noel.eventId))
    viewModel.setCode("NOEL12")
    assertEquals(listOf(noel.eventId), viewModel.uiState.value.matches.map { it.id })

    viewModel.join(noel.eventId)

    val state = viewModel.uiState.value
    assertEquals(emptyList<FoundEventUi>(), state.matches)
    assertEquals(R.string.join_event_gone, state.errorRes)
    assertFalse(state.isJoining)
    assertNull(state.joinedEventId)
    assertEquals(0, events.writes)
    assertEquals(0, users.writes)
  }

  /** Breaks if a deleted event takes with it the card of another event sharing its code. */
  @Test
  fun aDeletedEventLeavesTheCardOfAnotherEventSharingItsCode() {
    val twin = fete.copy(eventId = "fete20-bis", title = "Twin")
    val both = EventsRepositoryLocal(listOf(fete, twin))
    val goneFete =
        object : EventsRepository by both {
          override suspend fun getEvent(eventId: String): Event =
              if (eventId == fete.eventId) throw NoSuchElementException("gone")
              else both.getEvent(eventId)
        }
    val viewModel = viewModel(eventsRepository = goneFete)
    viewModel.setCode("FETE20")

    viewModel.join(fete.eventId)
    assertEquals(listOf(twin.eventId), viewModel.uiState.value.matches.map { it.id })
    viewModel.join(twin.eventId)

    assertEquals(twin.eventId, viewModel.uiState.value.joinedEventId)
  }

  /**
   * Breaks if a signed-in person whose own record is missing is told the event is gone: the event
   * is still there, so its card stays and the join is what failed.
   */
  @Test
  fun aMissingUserRecordIsAFailedJoinAndNotAGoneEvent() {
    val viewModel = viewModel(userId = "uid-nobody")
    viewModel.setCode("NOEL12")

    viewModel.join(noel.eventId)

    assertEquals(R.string.join_event_join_failed, viewModel.uiState.value.errorRes)
    assertEquals(listOf(noel.eventId), viewModel.uiState.value.matches.map { it.id })
  }

  /** Breaks if the code keeps more than six characters. */
  @Test
  fun theCodeStopsAtSixCharacters() {
    val viewModel = viewModel()

    viewModel.setCode("FETE2026")

    assertEquals("FETE20", viewModel.uiState.value.code)
  }

  /** Breaks if a code shorter than six characters shows a match or the not found message. */
  @Test
  fun anIncompleteCodeIsNeitherFoundNorNotFound() {
    val viewModel = viewModel()

    viewModel.setCode("FETE2")

    assertEquals(emptyList<FoundEventUi>(), viewModel.uiState.value.matches)
    assertFalse(viewModel.uiState.value.notFound)
  }

  /** Breaks if a lookup asks the repository for the code more than once. */
  @Test
  fun aLookupAsksTheRepositoryForTheCodeOnce() {
    var byCode = 0
    val counting =
        object : EventsRepository by events {
          override suspend fun getEventsByJoinCode(code: String): List<Event> {
            byCode++
            return events.getEventsByJoinCode(code)
          }
        }
    val viewModel = viewModel(eventsRepository = counting)

    viewModel.setCode("FETE20")

    assertEquals(1, byCode)
    assertEquals("fete2026", viewModel.uiState.value.matches.single().id)
  }

  /** Breaks if a full code does not find its event with its name, start and member count. */
  @Test
  fun sixMatchingCharactersFindTheOneEventWithItsNameDateAndMemberCount() {
    val viewModel = viewModel()

    viewModel.setCode("fete20")

    assertEquals(
        FoundEventUi(
            id = "fete2026",
            name = "Fete de l'Asso 2026",
            start = start,
            members = 1,
        ),
        viewModel.uiState.value.matches.single(),
    )
    assertFalse(viewModel.uiState.value.notFound)
  }

  /** Breaks if the card of an event is flagged as member for a stranger, or not for a member. */
  @Test
  fun theCardOfAnEventTheUserBelongsToIsFlaggedAsMemberAndAStrangersCardIsNot() {
    val member = viewModel(userId = sami.uid)
    val stranger = viewModel(userId = ada.uid)

    member.setCode("FETE20")
    stranger.setCode("FETE20")

    assertTrue(member.uiState.value.matches.single().isMember)
    assertFalse(stranger.uiState.value.matches.single().isMember)
  }

  /**
   * Breaks if a full code matching nothing does not say not found, or joining then changes
   * anything.
   */
  @Test
  fun sixCharactersThatMatchNothingSayNotFoundAndJoinChangesNothing() {
    val viewModel = viewModel()

    viewModel.setCode("ZZZZZZ")
    viewModel.join("fete2026")

    assertTrue(viewModel.uiState.value.notFound)
    assertEquals(emptyList<FoundEventUi>(), viewModel.uiState.value.matches)
    assertNull(viewModel.uiState.value.joinedEventId)
    assertEquals(emptyList<String>(), joinedEvents(ada.uid))
  }

  /** Breaks if editing a found code keeps the match or shows not found. */
  @Test
  fun editingAFoundCodeClearsTheResultAndTheNotFoundMark() {
    val viewModel = viewModel()
    viewModel.setCode("FETE20")

    viewModel.setCode("FETE2")

    assertEquals(emptyList<FoundEventUi>(), viewModel.uiState.value.matches)
    assertFalse(viewModel.uiState.value.notFound)
  }

  /**
   * Breaks if joining does not add the event to the user's joined events and the user to its
   * members.
   */
  @Test
  fun joiningPutsTheEventInTheUsersJoinedEventsAndTheUserAmongTheMembers() {
    val viewModel = viewModel()
    viewModel.setCode("FETE20")

    viewModel.join("fete2026")

    assertEquals("fete2026", viewModel.uiState.value.joinedEventId)
    assertFalse(viewModel.uiState.value.isJoining)
    assertEquals(listOf("fete2026"), joinedEvents(ada.uid))
    assertEquals(listOf(sami.uid, ada.uid), memberIds("fete2026"))
  }

  /**
   * Breaks if joining an event the user already belongs to writes anything or adds a second
   * membership.
   */
  @Test
  fun joiningAnEventThePersonAlreadyBelongsToAddsNoSecondMembership() {
    val viewModel = viewModel(userId = sami.uid)
    viewModel.setCode("FETE20")

    viewModel.join("fete2026")

    assertEquals("fete2026", viewModel.uiState.value.joinedEventId)
    assertNull(viewModel.uiState.value.errorRes)
    assertEquals(listOf(sami.uid), memberIds("fete2026"))
    assertEquals(listOf("fete2026"), joinedEvents(sami.uid))
    assertEquals(0, events.writes)
    assertEquals(0, users.writes)
  }

  /** Breaks if joining before any code matched writes anything or reports a join. */
  @Test
  fun joinDoesNothingForAnIdTheCodeDidNotMatch() {
    val viewModel = viewModel()

    viewModel.join("fete2026")

    assertNull(viewModel.uiState.value.joinedEventId)
    assertFalse(viewModel.uiState.value.isJoining)
    assertNull(viewModel.uiState.value.errorRes)
    assertEquals(0, events.writes)
    assertEquals(0, users.writes)
  }

  /** Breaks if a failed lookup shows no error, or shows a match or not found. */
  @Test
  fun aFailingLookupIsReported() {
    val viewModel = viewModel(eventsRepository = offlineEvents())

    viewModel.setCode("FETE20")

    assertEquals(R.string.join_event_lookup_failed, viewModel.uiState.value.errorRes)
    assertEquals(emptyList<FoundEventUi>(), viewModel.uiState.value.matches)
    assertFalse(viewModel.uiState.value.notFound)
  }

  /** Breaks if a failed user write leaves the user among the members or shows no error. */
  @Test
  fun aFailingUserWriteUndoesTheEventSideAndReportsIt() {
    val failing =
        object : UsersRepository by users {
          override suspend fun editUser(uId: String, newValue: User) =
              throw IllegalStateException("denied")
        }
    val viewModel = viewModel(usersRepository = failing)
    viewModel.setCode("FETE20")

    viewModel.join("fete2026")

    assertEquals(R.string.join_event_join_failed, viewModel.uiState.value.errorRes)
    assertFalse(viewModel.uiState.value.isJoining)
    assertNull(viewModel.uiState.value.joinedEventId)
    assertEquals(listOf(sami.uid), memberIds("fete2026"))
  }

  /** Breaks if a join that throws without a message does not show the join failed message. */
  @Test
  fun aJoinFailingWithoutAMessageShowsTheJoinFailedMessage() {
    val failing =
        object : EventsRepository by events {
          override suspend fun editEvent(eventId: String, newValue: Event) =
              throw RuntimeException()
        }
    val viewModel = viewModel(eventsRepository = failing)
    viewModel.setCode("FETE20")

    viewModel.join("fete2026")

    assertEquals(R.string.join_event_join_failed, viewModel.uiState.value.errorRes)
    assertFalse(viewModel.uiState.value.isJoining)
    assertEquals(emptyList<String>(), joinedEvents(ada.uid))
  }

  /** Breaks if a member whose open fails is told the join failed instead of the open. */
  @Test
  fun aMemberWhoseOpenFailsIsToldTheEventCouldNotBeOpenedNotJoined() {
    val failing =
        object : UsersRepository by users {
          override suspend fun getUser(uId: String): User = throw IllegalStateException("offline")
        }
    val viewModel = viewModel(userId = sami.uid, usersRepository = failing)
    viewModel.setCode("FETE20")

    viewModel.join("fete2026")

    assertEquals(R.string.join_event_open_failed, viewModel.uiState.value.errorRes)
    assertFalse(viewModel.uiState.value.isJoining)
    assertNull(viewModel.uiState.value.joinedEventId)
  }

  /**
   * Breaks if a user listing the event but missing from its members does not end with one
   * membership on each side.
   */
  @Test
  fun aUserWhoseRecordHoldsTheEventButIsMissingFromItsMembersEndsWithOneMembershipOnEachSide() {
    val halfJoined = ada.addJoinedEvent("fete2026")
    val halfUsers = UsersRepositoryLocal(listOf(halfJoined, sami))
    val viewModel = viewModel(userId = halfJoined.uid, usersRepository = halfUsers)
    viewModel.setCode("FETE20")

    viewModel.join("fete2026")

    assertEquals("fete2026", viewModel.uiState.value.joinedEventId)
    assertNull(viewModel.uiState.value.errorRes)
    assertEquals(listOf(sami.uid, ada.uid), memberIds("fete2026"))
    assertEquals(
        listOf("fete2026"),
        runBlocking { halfUsers.getUser(ada.uid) }.joinedEvents,
    )
  }

  /**
   * Breaks if a member whose user lost the event cannot open it, or if the event is written again.
   */
  @Test
  fun aMemberMissingTheEventOnTheUserSideOpensItAndOnlyTheUserSideIsRepaired() {
    val withAda = CountingEvents(EventsRepositoryLocal(listOf(fete.addMember(ada))))
    val viewModel = viewModel(userId = ada.uid, eventsRepository = withAda)
    viewModel.setCode("FETE20")
    assertTrue(viewModel.uiState.value.matches.single().isMember)

    viewModel.join("fete2026")

    assertEquals("fete2026", viewModel.uiState.value.joinedEventId)
    assertNull(viewModel.uiState.value.errorRes)
    assertEquals(listOf("fete2026"), joinedEvents(ada.uid))
    assertEquals(0, withAda.writes)
    assertEquals(1, users.writes)
  }

  /** Breaks if a user listing the event whose join then fails keeps it in their joined events. */
  @Test
  fun aStaleUserSideWhoseJoinThenFailsIsLeftConsistentWithTheEvent() {
    val halfUsers = UsersRepositoryLocal(listOf(ada.addJoinedEvent("fete2026"), sami))
    val failing =
        object : EventsRepository by events {
          override suspend fun editEvent(eventId: String, newValue: Event) =
              throw IllegalStateException("denied")
        }
    val viewModel = viewModel(eventsRepository = failing, usersRepository = halfUsers)
    viewModel.setCode("FETE20")

    viewModel.join("fete2026")

    assertEquals(R.string.join_event_join_failed, viewModel.uiState.value.errorRes)
    assertNull(viewModel.uiState.value.joinedEventId)
    assertEquals(listOf(sami.uid), memberIds("fete2026"))
    assertEquals(
        emptyList<String>(),
        runBlocking { halfUsers.getUser(ada.uid) }.joinedEvents,
    )
  }

  /**
   * Breaks if a join failing on the event side records the event on the user, or the retry fails.
   */
  @Test
  fun aJoinThatFailedOnTheEventSideLeavesTheUserUnrecordedAndTheRetrySucceeds() {
    var failures = 1
    val flaky =
        object : EventsRepository by events {
          override suspend fun editEvent(eventId: String, newValue: Event) {
            if (failures-- > 0) throw IllegalStateException("flaky")
            events.editEvent(eventId, newValue)
          }
        }
    val viewModel = viewModel(eventsRepository = flaky)
    viewModel.setCode("FETE20")

    viewModel.join("fete2026")

    assertEquals(R.string.join_event_join_failed, viewModel.uiState.value.errorRes)
    assertFalse(viewModel.uiState.value.isJoining)
    assertEquals(emptyList<String>(), joinedEvents(ada.uid))

    viewModel.join("fete2026")

    assertEquals("fete2026", viewModel.uiState.value.joinedEventId)
    assertEquals(listOf(sami.uid, ada.uid), memberIds("fete2026"))
    assertEquals(listOf("fete2026"), joinedEvents(ada.uid))
  }

  /** Breaks if joining loses the user's other joined events or assigned tasks. */
  @Test
  fun joiningKeepsTheOtherJoinedEventsAndTheAssignedTasksOfTheStoredUser() {
    val stored = ada.addJoinedEvent("noel-12").addAssignedTask("task-1")
    val storedUsers = UsersRepositoryLocal(listOf(stored, sami))
    val viewModel = viewModel(userId = ada.uid, usersRepository = storedUsers)
    viewModel.setCode("FETE20")

    viewModel.join("fete2026")

    val after = runBlocking { storedUsers.getUser(ada.uid) }
    assertEquals(listOf("noel-12", "fete2026"), after.joinedEvents)
    assertEquals(listOf("task-1"), after.tasksAssigned)
  }

  /** Breaks if typing while joining changes the code or loses the joined event. */
  @Test
  fun aKeystrokeWhileJoiningDoesNotLoseTheJoinedEvent() {
    val gate = CompletableDeferred<Unit>()
    val slow =
        object : EventsRepository by events {
          override suspend fun editEvent(eventId: String, newValue: Event) {
            gate.await()
            events.editEvent(eventId, newValue)
          }
        }
    val viewModel = viewModel(eventsRepository = slow)
    viewModel.setCode("FETE20")
    viewModel.join("fete2026")

    viewModel.setCode("FETE2")
    gate.complete(Unit)

    assertEquals("fete2026", viewModel.uiState.value.joinedEventId)
    assertEquals("FETE20", viewModel.uiState.value.code)
  }

  /** Breaks if a lookup cancelled by a new code shows an error, or the new code's match is lost. */
  @Test
  fun aCancelledLookupIsNotReportedAsAFailure() {
    // Only the first lookup suspends; cancelling it throws a CancellationException out of await.
    val gate = CompletableDeferred<Unit>()
    var calls = 0
    val slow =
        object : EventsRepository by events {
          override suspend fun getEventsByJoinCode(code: String): List<Event> {
            if (calls++ == 0) gate.await()
            return events.getEventsByJoinCode(code)
          }
        }
    val viewModel = viewModel(eventsRepository = slow)
    viewModel.setCode("FETE20")
    viewModel.setCode("NOEL12")

    gate.complete(Unit)

    assertNull(viewModel.uiState.value.errorRes)
    assertEquals("noel-12", viewModel.uiState.value.matches.single().id)
  }

  /** Breaks if a keystroke that filtering removes looks the event up again. */
  @Test
  fun aCodeUnchangedByFilteringDoesNotLookTheEventUpAgain() {
    var lookups = 0
    val counting =
        object : EventsRepository by events {
          override suspend fun getEventsByJoinCode(code: String): List<Event> {
            lookups++
            return events.getEventsByJoinCode(code)
          }
        }
    val viewModel = viewModel(eventsRepository = counting)

    viewModel.setCode("FETE20")
    viewModel.setCode("FETE20-")

    assertEquals(1, lookups)
    assertEquals("fete2026", viewModel.uiState.value.matches.single().id)
  }

  /** Breaks if a second join during a running one writes again. */
  @Test
  fun aSecondJoinWhileJoiningWritesNothingTwice() {
    val gate = CompletableDeferred<Unit>()
    var writes = 0
    val slow =
        object : UsersRepository by users {
          override suspend fun editUser(uId: String, newValue: User) {
            writes++
            gate.await()
            users.editUser(uId, newValue)
          }
        }
    val viewModel = viewModel(usersRepository = slow)
    viewModel.setCode("FETE20")

    viewModel.join("fete2026")
    viewModel.join("fete2026")

    assertTrue(viewModel.uiState.value.isJoining)
    assertEquals(1, writes)
    gate.complete(Unit)
    assertEquals("fete2026", viewModel.uiState.value.joinedEventId)
    assertEquals(listOf(sami.uid, ada.uid), memberIds("fete2026"))
  }

  /** Breaks if a lookup still running when the code gets shorter shows its matches. */
  @Test
  fun shorteningTheCodeCancelsTheRunningLookupSoItsMatchesNeverShow() {
    val gate = CompletableDeferred<Unit>()
    val slow =
        object : EventsRepository by events {
          override suspend fun getEventsByJoinCode(code: String): List<Event> {
            gate.await()
            return events.getEventsByJoinCode(code)
          }
        }
    val viewModel = viewModel(eventsRepository = slow)
    viewModel.setCode("FETE20")

    viewModel.setCode("FETE2")
    gate.complete(Unit)

    assertEquals("FETE2", viewModel.uiState.value.code)
    assertEquals(emptyList<FoundEventUi>(), viewModel.uiState.value.matches)
    assertFalse(viewModel.uiState.value.notFound)
  }

  /**
   * Breaks if a lookup still running when the code changes is not cancelled, or its result shows.
   */
  @Test
  fun changingTheCodeCancelsTheRunningLookupSoItsResultNeverShows() {
    val gate = CompletableDeferred<Unit>()
    var cancelled: CancellationException? = null
    var calls = 0
    val slow =
        object : EventsRepository by events {
          override suspend fun getEventsByJoinCode(code: String): List<Event> {
            if (calls++ == 0) {
              try {
                gate.await()
              } catch (e: CancellationException) {
                cancelled = e
                throw e
              }
            }
            return events.getEventsByJoinCode(code)
          }
        }
    val viewModel = viewModel(eventsRepository = slow)
    viewModel.setCode("FETE20")

    viewModel.setCode("NOEL12")
    gate.complete(Unit)

    assertNotNull(cancelled)
    assertEquals("NOEL12", viewModel.uiState.value.code)
    assertEquals(listOf("noel-12"), viewModel.uiState.value.matches.map { it.id })
  }

  /**
   * Breaks if opening the joined event does not clear it, or typing a new code does not work again.
   */
  @Test
  fun onceTheScreenOpenedTheJoinedEventTheJoinIsConsumedAndTypingWorksAgain() {
    val viewModel = viewModel()
    viewModel.setCode("FETE20")
    viewModel.join("fete2026")

    viewModel.onEventOpened()

    assertNull(viewModel.uiState.value.joinedEventId)
    viewModel.setCode("NOEL12")
    assertEquals("noel-12", viewModel.uiState.value.matches.single().id)
  }

  /** Breaks if typing the same code after a failed lookup does not look it up again. */
  @Test
  fun retypingTheSameCodeAfterAFailedLookupLooksTheEventUpAgain() {
    var lookups = 0
    val flaky =
        object : EventsRepository by events {
          override suspend fun getEventsByJoinCode(code: String): List<Event> {
            if (lookups++ == 0) throw IllegalStateException("offline")
            return events.getEventsByJoinCode(code)
          }
        }
    val viewModel = viewModel(eventsRepository = flaky)
    viewModel.setCode("FETE20")
    assertEquals(R.string.join_event_lookup_failed, viewModel.uiState.value.errorRes)

    viewModel.setCode("FETE20")

    assertEquals(2, lookups)
    assertNull(viewModel.uiState.value.errorRes)
    assertEquals("fete2026", viewModel.uiState.value.matches.single().id)
  }

  /** Breaks if a failed lookup shows the exception text instead of the lookup failed message. */
  @Test
  fun aLookupFailureShowsTheSameMessageWhetherOrNotTheExceptionCarriesText() {
    fun failingWith(error: Exception) =
        object : EventsRepository by events {
          override suspend fun getEventsByJoinCode(code: String): List<Event> = throw error
        }
    val withText = viewModel(eventsRepository = failingWith(IllegalStateException("raw text")))
    val withoutText = viewModel(eventsRepository = failingWith(RuntimeException()))

    withText.setCode("FETE20")
    withoutText.setCode("FETE20")

    assertEquals(R.string.join_event_lookup_failed, withText.uiState.value.errorRes)
    assertEquals(R.string.join_event_lookup_failed, withoutText.uiState.value.errorRes)
  }

  /** Breaks if typing after a join changes the code before the screen opened the event. */
  @Test
  fun typingAfterAJoinIsIgnoredUntilTheScreenConsumedTheId() {
    val viewModel = viewModel()
    viewModel.setCode("FETE20")
    viewModel.join("fete2026")
    assertEquals("fete2026", viewModel.uiState.value.joinedEventId)

    viewModel.setCode("X")

    assertEquals("FETE20", viewModel.uiState.value.code)
    viewModel.onEventOpened()
    viewModel.setCode("X")
    assertEquals("X", viewModel.uiState.value.code)
  }

  /** Breaks if events sharing a join code are not all listed, or joining one changes the other. */
  @Test
  fun twoEventsSharingACodeAreBothListedAndJoiningOneLeavesTheOtherAlone() {
    // fete2026 and fete2026-bis both give FETE20.
    val bis =
        fete.copy(
            eventId = "fete2026-bis",
            ownerId = "other-owner",
            title = "Fete bis",
            members = listOf(User("other-owner")),
            roles = mapOf("other-owner" to Role.OWNER),
        )
    val colliding = EventsRepositoryLocal(listOf(fete, bis, noel))
    val viewModel = viewModel(eventsRepository = colliding)

    viewModel.setCode("FETE20")

    assertEquals(
        listOf("fete2026", "fete2026-bis"),
        viewModel.uiState.value.matches.map { it.id },
    )
    assertFalse(viewModel.uiState.value.notFound)

    viewModel.join("fete2026-bis")

    assertEquals("fete2026-bis", viewModel.uiState.value.joinedEventId)
    assertEquals(
        listOf("other-owner", ada.uid),
        runBlocking { colliding.getEvent("fete2026-bis") }.members.map { it.uid },
    )
    assertEquals(
        listOf(sami.uid),
        runBlocking { colliding.getEvent("fete2026") }.members.map { it.uid },
    )
    assertEquals(listOf("fete2026-bis"), joinedEvents(ada.uid))
  }

  /** Breaks if joining an event the code did not match writes anything or reports a join. */
  @Test
  fun joiningAnEventTheCodeDidNotMatchWritesNothing() {
    val viewModel = viewModel()
    viewModel.setCode("FETE20")

    viewModel.join("noel-12")

    assertFalse(viewModel.uiState.value.isJoining)
    assertNull(viewModel.uiState.value.joinedEventId)
    assertEquals(0, events.writes)
    assertEquals(0, users.writes)
  }

  /**
   * Breaks if looking up again keeps the first result or ignores an unchanged code as `setCode`
   * does.
   */
  @Test
  fun lookingAnUnchangedCodeUpAgainFindsTheEventTheFirstLookupMissed() {
    val repository = EventsRepositoryLocal(listOf(fete))
    val viewModel = viewModel(eventsRepository = repository)
    viewModel.setCode("NOEL12")
    assertTrue(viewModel.uiState.value.notFound)

    runBlocking { repository.addEvent(noel) }
    viewModel.setCode("NOEL12")
    assertTrue(viewModel.uiState.value.notFound)

    viewModel.lookUpAgain()

    assertEquals("noel-12", viewModel.uiState.value.matches.single().id)
    assertFalse(viewModel.uiState.value.notFound)
  }
}
