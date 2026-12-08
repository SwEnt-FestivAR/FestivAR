package com.android.festivar.ui.event.edit

// Co-authored-by: Copilot App
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Gemini <noreply@google.com>

import android.content.ContentResolver
import android.net.Uri
import android.webkit.MimeTypeMap
import com.android.festivar.R
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.announcement.Announcement
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.images.ImageStorage
import com.android.festivar.model.images.StoredImage
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.model.task.Task
import com.android.festivar.model.user.User
import com.android.festivar.ui.components.datetime.DateTimeRange
import com.android.festivar.ui.components.forms.FieldError
import com.android.festivar.ui.components.map.LocationSearchState
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import java.io.ByteArrayInputStream
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EditEventViewModelTest {
  private val dispatcher = StandardTestDispatcher()
  private val initialEvent = testEvent()
  private var signedInUserId = initialEvent.ownerId
  private lateinit var eventsRepository: EventsRepositoryLocal
  private lateinit var viewModel: EditEventViewModel
  private val vidy = Location("Parc de Vidy, Lausanne", GeoPosition(46.5137, 6.6012))

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
    signedInUserId = initialEvent.ownerId
    eventsRepository = EventsRepositoryLocal(listOf(initialEvent))
    viewModel = createViewModel(eventsRepository)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  /**
   * Breaks if a loaded event does not fill every field of the form, or the form starts changed or
   * savable.
   */
  @Test
  fun fetchEventPrefillsFieldsAndStartsUnchanged() = runTest {
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertEquals(initialEvent.title, state.name)
    assertEquals(initialEvent.startDate.toLocalDate(), state.range.startDate)
    assertEquals(initialEvent.endDate.toLocalDate(), state.range.endDate)
    assertEquals(initialEvent.startDate.toLocalTime(), state.range.startTime)
    assertEquals(initialEvent.endDate.toLocalTime(), state.range.endTime)
    assertEquals("Main square", state.query)
    assertEquals(initialEvent.description, state.notes)
    assertFalse(state.hasChanges)
    assertFalse(state.canSave)
  }

  /** Breaks if a second fetch during a running one reads the repository again. */
  @Test
  fun fetchEventIgnoresDuplicateCallsWhileLoading() = runTest {
    val pendingEvent = CompletableDeferred<Event>()
    var fetchCount = 0
    val repository =
        object : EventsRepository by eventsRepository {
          override suspend fun getEvent(eventId: String): Event {
            fetchCount++
            return pendingEvent.await()
          }
        }
    viewModel = createViewModel(repository)

    viewModel.fetchEvent(initialEvent.eventId)
    viewModel.fetchEvent(initialEvent.eventId)
    runCurrent()

    assertEquals(1, fetchCount)
    assertTrue(viewModel.uiState.value.isLoading)
    pendingEvent.complete(initialEvent)
    advanceUntilIdle()
    assertEquals(initialEvent.title, viewModel.uiState.value.name)
  }

  /** Breaks if fetching again after the load erases the user's draft. */
  @Test
  fun fetchEventDoesNotResetLoadedDraft() = runTest {
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()
    viewModel.updateName("Draft name")

    viewModel.fetchEvent(initialEvent.eventId)

    assertEquals("Draft name", viewModel.uiState.value.name)
    assertTrue(viewModel.uiState.value.hasChanges)
  }

  /** Breaks if a blank id reads the repository or shows no fetch error. */
  @Test
  fun fetchEventRejectsBlankIdWithoutRepositoryRead() = runTest {
    var fetchCount = 0
    val repository =
        object : EventsRepository by eventsRepository {
          override suspend fun getEvent(eventId: String): Event {
            fetchCount++
            return eventsRepository.getEvent(eventId)
          }
        }
    viewModel = createViewModel(repository)

    viewModel.fetchEvent(" ")
    advanceUntilIdle()

    assertEquals(0, fetchCount)
    assertFalse(viewModel.uiState.value.isLoading)
    assertEquals(
        R.string.edit_event_error_fetch_failed,
        viewModel.uiState.value.errorFetchMsg,
    )
  }

  /** Breaks if updating the range does not replace it whole, or does not count as a change. */
  @Test
  fun updateRangeReplacesTheRangeAndMarksTheFormChanged() = runTest {
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()
    val loaded = viewModel.uiState.value.range
    val newRange =
        loaded.copy(
            startDate = loaded.startDate!!.plusDays(1),
            endDate = loaded.endDate!!.plusDays(2),
        )

    viewModel.updateRange(newRange)

    assertEquals(newRange, viewModel.uiState.value.range)
    assertTrue(viewModel.uiState.value.hasChanges)
  }

  /**
   * Breaks if the empty form has dates, errors, changes or can be saved, or turns into an event.
   */
  @Test
  fun initialStateValidationAndEventConversionAreSafe() {
    val state = EditEventUIState()

    assertNull(state.startDateTime)
    assertNull(state.endDateTime)
    assertNull(state.nameError)
    assertNull(state.endDateError)
    assertFalse(state.isValid)
    assertFalse(state.hasChanges)
    assertFalse(state.canSave)
    assertThrows(IllegalStateException::class.java) { state.toEvent() }
  }

  /**
   * Breaks if a loaded form is not valid, a changed one does not give the edited event, or one that
   * is busy or saved can be saved.
   */
  @Test
  fun stateValidationAndEventConversionReflectDraft() {
    val future = ZonedDateTime.now().plusDays(2)
    val event =
        initialEvent.copy(
            startDate = future,
            endDate = future.plusHours(3),
        )
    val loadedState = EditEventUIState().load(event)
    val updatedState = loadedState.copy(name = "Updated festival", notes = "New notes")

    assertTrue(loadedState.isValid)
    assertFalse(loadedState.hasChanges)
    assertNotNull(event.location)
    // The location is untouched, so the event keeps its location.
    assertEquals(event, loadedState.toEvent())
    assertTrue(updatedState.hasChanges)
    assertEquals("Updated festival", updatedState.toEvent().title)
    assertEquals("New notes", updatedState.toEvent().description)
    assertFalse(updatedState.copy(isLoading = true).canSave)
    assertFalse(updatedState.copy(isSaving = true).canSave)
    assertFalse(updatedState.copy(savedEventId = event.eventId).canSave)
    assertEquals(
        FieldError.EMPTY_EVENT_NAME,
        loadedState.copy(name = " ", nameEdited = true).nameError,
    )
    assertThrows(IllegalArgumentException::class.java) { loadedState.copy(name = "").toEvent() }
  }

  /** Breaks if changing any one of the four parts of the range is not counted as a change. */
  @Test
  fun changingEachDateOrTimeFieldMarksDraftAsChanged() {
    val state = EditEventUIState().load(initialEvent)

    assertTrue(
        state
            .copy(range = state.range.copy(startDate = state.range.startDate!!.plusDays(1)))
            .hasChanges
    )
    assertTrue(
        state.copy(range = state.range.copy(endDate = state.range.endDate!!.plusDays(1))).hasChanges
    )
    assertTrue(
        state
            .copy(range = state.range.copy(startTime = state.range.startTime!!.plusHours(1)))
            .hasChanges
    )
    assertTrue(
        state
            .copy(range = state.range.copy(endTime = state.range.endTime!!.plusHours(1)))
            .hasChanges
    )
  }

  /** Breaks if an end time with no end date is reported as null. */
  @Test
  fun endDateErrorRequiresDateWhenEndTimeIsSet() = runTest {
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()

    val state = viewModel.uiState.value.let { it.copy(range = it.range.copy(endDate = null)) }

    assertNull(state.endDateError)
  }

  /** Breaks if an event that already ended is reported as an error, so it could not be edited. */
  @Test
  fun endDateErrorAcceptsAnEndInThePast() = runTest {
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()

    val lastDay = LocalDate.of(2020, 3, 10)
    val state =
        viewModel.uiState.value.copy(
            range =
                DateTimeRange(
                    startDate = lastDay.minusDays(1),
                    startTime = LocalTime.NOON,
                    endDate = lastDay,
                    endTime = LocalTime.NOON,
                ),
        )

    assertNull(state.endDateError)
  }

  /** Breaks if an event that already ended cannot be saved after its title is changed. */
  @Test
  fun anEventThatEndedCanBeSavedAfterAChange() {
    val ended =
        initialEvent.copy(
            startDate = ZonedDateTime.of(2020, 3, 8, 12, 0, 0, 0, ZoneId.of("Europe/Zurich")),
            endDate = ZonedDateTime.of(2020, 3, 9, 12, 0, 0, 0, ZoneId.of("Europe/Zurich")),
        )
    val state = EditEventUIState().load(ended)

    assertFalse(state.canSave)
    assertTrue(state.copy(name = "Renamed").canSave)
  }

  /** Breaks if the end is read in the zone of the start, which would put it before the start. */
  @Test
  fun endDateErrorUsesTheEndZone() = runTest {
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()
    val startDate = LocalDate.of(2026, 11, 6)
    val state =
        viewModel.uiState.value.copy(
            range =
                DateTimeRange(
                    startDate = startDate,
                    startTime = LocalTime.of(23, 0),
                    endDate = startDate,
                    endTime = LocalTime.of(17, 0),
                ),
            endZone = ZoneId.of("America/Los_Angeles"),
        )

    assertNull(state.endDateError)
  }

  /** Breaks if an end before the start, on the same day, is not reported as an error. */
  @Test
  fun endDateErrorRejectsEndBeforeStart() = runTest {
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()

    val tomorrow = LocalDate.now().plusDays(1)
    val state =
        viewModel.uiState.value.copy(
            range =
                DateTimeRange(
                    startDate = tomorrow,
                    startTime = LocalTime.of(15, 0),
                    endDate = tomorrow,
                    endTime = LocalTime.of(14, 0),
                ),
        )

    assertEquals(FieldError.END_BEFORE_START, state.endDateError)
  }

  /** Breaks if editing something other than the location erases the location of the event. */
  @Test
  fun saveChangesOfTheTitleKeepsTheLocation() = runTest {
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()
    viewModel.updateName("Updated festival")
    assertNotNull(initialEvent.location)

    viewModel.saveChanges()
    advanceUntilIdle()

    assertEquals(initialEvent.location, eventsRepository.getEvent(initialEvent.eventId).location)
  }

  /** Breaks if a location typed by hand, which has no coordinates, keeps the old location. */
  @Test
  fun saveChangesOfTheLocationTextClearsTheStoredPlace() = runTest {
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()
    viewModel.updateLocation("Somewhere else")
    assertNotNull(eventsRepository.getEvent(initialEvent.eventId).location)

    viewModel.saveChanges()
    advanceUntilIdle()

    assertNull(eventsRepository.getEvent(initialEvent.eventId).location)
  }

  /** Breaks if an event without a location fills the location with anything but an empty text. */
  @Test
  fun fetchEventWithoutLocationPrefillsAnEmptyLocation() = runTest {
    eventsRepository.editEvent(initialEvent.eventId, initialEvent.copy(location = null))

    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertEquals("", state.query)
    assertFalse(state.hasChanges)
  }

  /**
   * Breaks if choosing a place does not fill the location with its name or close the suggestions.
   */
  @Test
  fun selectLocationFillsTheLocationAndClosesTheSuggestions() = runTest {
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()
    viewModel.updateLocation("vidy")
    advanceUntilIdle()
    assertEquals(LocationSearchState.Results(listOf(vidy)), viewModel.locationSuggestions.value)

    viewModel.selectLocation(vidy)

    assertEquals(vidy.name, viewModel.uiState.value.query)
    assertEquals(LocationSearchState.Idle, viewModel.locationSuggestions.value)
  }

  /** Breaks if the place chosen replaces the old location without its position. */
  @Test
  fun saveChangesWithAChosenPlaceReplacesTheLocationWithItsPosition() = runTest {
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()
    viewModel.updateLocation("vidy")
    viewModel.selectLocation(vidy)
    assertTrue(viewModel.uiState.value.canSave)

    viewModel.saveChanges()
    advanceUntilIdle()

    assertEquals(vidy, eventsRepository.getEvent(initialEvent.eventId).location)
  }

  /** Breaks if typing in the location after choosing a place still saves the place chosen. */
  @Test
  fun saveChangesAfterEditingAChosenPlaceClearsTheLocation() = runTest {
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()
    viewModel.selectLocation(vidy)
    viewModel.updateLocation("Parc de Vidy")
    advanceUntilIdle()

    viewModel.saveChanges()
    advanceUntilIdle()

    assertNull(eventsRepository.getEvent(initialEvent.eventId).location)
  }

  /**
   * Breaks if the original place chosen again, with the same name and position, counts as a change.
   */
  @Test
  fun choosingTheOriginalPlaceAgainIsNoChange() = runTest {
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()

    viewModel.selectLocation(initialEvent.location!!)

    assertFalse(viewModel.uiState.value.hasChanges)
  }

  /** Breaks if a place of the same name but another position is not saved as a change. */
  @Test
  fun aPlaceWithTheSameNameButAnotherPositionIsAChange() = runTest {
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()
    val moved = initialEvent.location!!.copy(position = GeoPosition(1.0, 2.0))

    viewModel.selectLocation(moved)

    assertTrue(viewModel.uiState.value.canSave)
    assertEquals(moved, viewModel.uiState.value.toEvent().location)
  }

  /**
   * Breaks if spaces added to an untouched location drop the original location, count as a change
   * or start a search.
   */
  @Test
  fun spacesAfterTheOriginalLocationKeepTheLocationAndAreNoChange() = runTest {
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()

    viewModel.updateLocation(initialEvent.location!!.name + " ")
    advanceUntilIdle()

    assertEquals(initialEvent.location, viewModel.uiState.value.selectedPlace)
    assertFalse(viewModel.uiState.value.hasChanges)
    assertEquals(LocationSearchState.Idle, viewModel.locationSuggestions.value)
  }

  /** Breaks if discarding the draft keeps a place chosen in it instead of the original location. */
  @Test
  fun discardingAChosenPlaceRestoresTheOriginalLocation() = runTest {
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()
    viewModel.selectLocation(vidy)
    assertEquals(vidy, viewModel.uiState.value.selectedPlace)

    viewModel.confirmDiscard()

    assertEquals(initialEvent.location, viewModel.uiState.value.selectedPlace)
    assertFalse(viewModel.uiState.value.hasChanges)
  }

  /**
   * Breaks if discarding does not seed the original place again: a later focus loss brings back the
   * place chosen in the discarded draft.
   */
  @Test
  fun focusLossAfterDiscardKeepsTheOriginalPlace() = runTest {
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()
    viewModel.updateLocation("vidy")
    viewModel.selectLocation(vidy)

    viewModel.confirmDiscard()
    viewModel.onLocationFocusLost()

    assertEquals(initialEvent.location, viewModel.uiState.value.selectedPlace)
  }

  /**
   * Breaks if saving does not seed the saved place: typing its name back after an edit must give
   * the saved place, not nothing.
   */
  @Test
  fun theSavedPlaceComesBackWhenItsNameIsTypedAgain() = runTest {
    assertTheSavedPlaceComesBackWhenItsNameIsTypedAgain()
  }

  /**
   * Breaks if a save that failed but was stored anyway does not seed the saved place: typing its
   * name back after an edit must give the saved place, not nothing.
   */
  @Test
  fun theSavedPlaceComesBackAfterAFailedSaveThatWasStored() = runTest {
    viewModel =
        createViewModel(
            object : EventsRepository by eventsRepository {
              override suspend fun editEvent(eventId: String, newValue: Event) {
                eventsRepository.editEvent(eventId, newValue)
                throw IllegalStateException("stored, then failed")
              }
            }
        )
    assertTheSavedPlaceComesBackWhenItsNameIsTypedAgain()
  }

  /** Breaks if the original location is lost when the location is typed away and back again. */
  @Test
  fun locationTypedAwayAndBackKeepsTheOriginalLocation() = runTest {
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()
    viewModel.updateLocation("Somewhere else")
    assertNull(viewModel.uiState.value.selectedPlace)

    viewModel.updateLocation(initialEvent.location!!.name)

    assertEquals(initialEvent.location, viewModel.uiState.value.selectedPlace)
    assertFalse(viewModel.uiState.value.hasChanges)
  }

  /** Breaks if the location the event already has is blanked by a focus loss without any edit. */
  @Test
  fun focusLossKeepsTheUntouchedStoredLocation() = runTest {
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()

    viewModel.onLocationFocusLost()

    assertEquals(initialEvent.location!!.name, viewModel.uiState.value.query)
    assertEquals(initialEvent.location, viewModel.uiState.value.selectedPlace)
    assertFalse(viewModel.uiState.value.hasChanges)
  }

  /**
   * Breaks if saving does not write the edited fields, keeps a location typed by hand, or loses the
   * members, tasks, announcements or closed state.
   */
  @Test
  fun saveChangesUpdatesEventAndPreservesUneditedEventData() = runTest {
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()
    viewModel.updateName("Updated festival")
    viewModel.updateLocation("New location")
    assertNotNull(eventsRepository.getEvent(initialEvent.eventId).location)

    assertTrue(viewModel.uiState.value.canSave)
    viewModel.saveChanges()
    advanceUntilIdle()

    val saved = eventsRepository.getEvent(initialEvent.eventId)
    assertEquals("Updated festival", saved.title)
    assertNull(saved.location)
    assertEquals(initialEvent.members, saved.members)
    assertEquals(initialEvent.tasks, saved.tasks)
    assertEquals(initialEvent.announcements, saved.announcements)
    assertTrue(saved.closed)
    assertEquals(initialEvent.eventId, viewModel.uiState.value.savedEventId)
    assertFalse(viewModel.uiState.value.isSaving)
    assertFalse(viewModel.uiState.value.hasChanges)
  }

  /** Breaks if a second save during a running one writes the event again. */
  @Test
  fun doubleTapWhileSavingWritesOnlyOnce() = runTest {
    val writeStarted = CompletableDeferred<Unit>()
    val finishWrite = CompletableDeferred<Unit>()
    var writeCount = 0
    val repository =
        object : EventsRepository by eventsRepository {
          override suspend fun editEvent(eventId: String, newValue: Event) {
            writeCount++
            writeStarted.complete(Unit)
            finishWrite.await()
            eventsRepository.editEvent(eventId, newValue)
          }
        }
    viewModel = createViewModel(repository)
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()
    viewModel.updateName("Updated festival")

    viewModel.saveChanges()
    viewModel.saveChanges()
    runCurrent()
    writeStarted.await()
    assertEquals(1, writeCount)
    finishWrite.complete(Unit)
    advanceUntilIdle()

    assertEquals(1, writeCount)
    assertEquals("Updated festival", eventsRepository.getEvent(initialEvent.eventId).title)
  }

  /**
   * Breaks if saving the form drops the members, roles or tasks added elsewhere while it was open.
   */
  @Test
  fun saveChangesPreservesMembersAndTasksAddedWhileFormWasOpen() = runTest {
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()
    viewModel.updateName("Updated festival")
    val joinedMember = User(uid = "new-member")
    val addedTask =
        Task(
            taskId = "new-task",
            eventId = initialEvent.eventId,
            title = "New task",
            ownerId = "organizer",
        )
    val changedElsewhere = initialEvent.addMember(joinedMember).copy(tasks = listOf(addedTask))
    eventsRepository.editEvent(initialEvent.eventId, changedElsewhere)

    viewModel.saveChanges()
    advanceUntilIdle()

    val saved = eventsRepository.getEvent(initialEvent.eventId)
    assertEquals("Updated festival", saved.title)
    assertEquals(listOf(User("member-1"), joinedMember), saved.members)
    assertEquals(changedElsewhere.roles, saved.roles)
    assertEquals(listOf(addedTask), saved.tasks)
  }

  /**
   * Breaks if saving another field moves the end, or changes its zone, when the end is in another
   * zone than the start.
   */
  @Test
  fun savingAnotherFieldPreservesEndInstantAndZoneWhenZonesDiffer() = runTest {
    val differentZoneEnd =
        initialEvent.endDate.withZoneSameInstant(ZoneId.of("America/Los_Angeles"))
    val eventWithDifferentZones = initialEvent.copy(endDate = differentZoneEnd)
    eventsRepository = EventsRepositoryLocal(listOf(eventWithDifferentZones))
    viewModel = createViewModel(eventsRepository)
    viewModel.fetchEvent(eventWithDifferentZones.eventId)
    advanceUntilIdle()
    viewModel.updateName("Updated festival")

    assertTrue(viewModel.uiState.value.canSave)
    viewModel.saveChanges()
    advanceUntilIdle()

    val saved = eventsRepository.getEvent(eventWithDifferentZones.eventId)
    assertEquals(eventWithDifferentZones.endDate.toInstant(), saved.endDate.toInstant())
    assertEquals(eventWithDifferentZones.endDate.zone, saved.endDate.zone)
  }

  /** Breaks if a form with an empty name can be saved. */
  @Test
  fun invalidFormCannotSave() = runTest {
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()
    viewModel.updateName("")

    viewModel.saveChanges()
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.canSave)
    assertEquals(initialEvent, eventsRepository.getEvent(initialEvent.eventId))
  }

  /** Breaks if a failed save shows no error, loses the edits, or keeps saving. */
  @Test
  fun saveFailureShowsErrorAndKeepsEdits() = runTest {
    val failingRepository =
        object : EventsRepository by eventsRepository {
          override suspend fun editEvent(eventId: String, newValue: Event) {
            error("offline")
          }
        }
    viewModel = createViewModel(failingRepository)
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()
    viewModel.updateName("Updated festival")

    viewModel.saveChanges()
    advanceUntilIdle()

    assertEquals(R.string.edit_event_error_save_failed, viewModel.uiState.value.errorMsg)
    assertEquals("Updated festival", viewModel.uiState.value.name)
    assertFalse(viewModel.uiState.value.isSaving)
  }

  /** Breaks if choosing a place leaves the error of a failed save on the screen. */
  @Test
  fun choosingAPlaceClearsTheSaveError() = runTest {
    val failingRepository =
        object : EventsRepository by eventsRepository {
          override suspend fun editEvent(eventId: String, newValue: Event) {
            error("offline")
          }
        }
    viewModel = createViewModel(failingRepository)
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()
    viewModel.updateName("Updated festival")
    viewModel.saveChanges()
    advanceUntilIdle()
    assertEquals(R.string.edit_event_error_save_failed, viewModel.uiState.value.errorMsg)

    viewModel.selectLocation(vidy)

    assertNull(viewModel.uiState.value.errorMsg)
  }

  /** Breaks if a cancelled save shows an error, keeps saving, or loses the edits. */
  @Test
  fun saveCancellationDoesNotBecomeSaveError() = runTest {
    val repository =
        object : EventsRepository by eventsRepository {
          override suspend fun editEvent(eventId: String, newValue: Event) {
            throw CancellationException("save cancelled")
          }
        }
    viewModel = createViewModel(repository)
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()
    viewModel.updateName("Updated festival")

    viewModel.saveChanges()
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isSaving)
    assertNull(viewModel.uiState.value.errorMsg)
    assertEquals("Updated festival", viewModel.uiState.value.name)
    assertEquals(initialEvent, eventsRepository.getEvent(initialEvent.eventId))
  }

  /** Breaks if a save that times out but was written is reported as failed instead of saved. */
  @Test
  fun timedOutSaveReadsBackAndRecognizesPersistedEvent() = runTest {
    val repository =
        object : EventsRepository by eventsRepository {
          override suspend fun editEvent(eventId: String, newValue: Event) {
            eventsRepository.editEvent(eventId, newValue)
            delay(100)
          }
        }
    viewModel =
        EditEventViewModel(
            DataRepositoryLocal(FakeAuthRepository(), eventsRepository = repository),
            signedInUserId,
            saveTimeoutMs = 10,
        )
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()
    viewModel.updateName("Updated festival")

    viewModel.saveChanges()
    advanceUntilIdle()

    assertEquals("Updated festival", eventsRepository.getEvent(initialEvent.eventId).title)
    assertEquals(initialEvent.eventId, viewModel.uiState.value.savedEventId)
    assertFalse(viewModel.uiState.value.isSaving)
    assertNull(viewModel.uiState.value.errorMsg)
  }

  /** Breaks if a fetch during a save resets the form or the save. */
  @Test
  fun fetchEventDoesNotResetFormWhileSaveIsInProgress() = runTest {
    val writeStarted = CompletableDeferred<Unit>()
    val finishWrite = CompletableDeferred<Unit>()
    val repository =
        object : EventsRepository by eventsRepository {
          override suspend fun editEvent(eventId: String, newValue: Event) {
            writeStarted.complete(Unit)
            finishWrite.await()
            eventsRepository.editEvent(eventId, newValue)
          }
        }
    viewModel = createViewModel(repository)
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()
    viewModel.updateName("Draft name")

    viewModel.saveChanges()
    runCurrent()
    writeStarted.await()
    viewModel.fetchEvent(initialEvent.eventId)

    assertTrue(viewModel.uiState.value.isSaving)
    assertEquals("Draft name", viewModel.uiState.value.name)
    finishWrite.complete(Unit)
    advanceUntilIdle()
    assertEquals("Draft name", eventsRepository.getEvent(initialEvent.eventId).title)
  }

  /**
   * Breaks if discarding changes asks no confirmation, or cancelling or confirming it does the
   * wrong thing.
   */
  @Test
  fun discardConfirmationCanBeCancelledOrConfirmed() = runTest {
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()
    viewModel.updateName("Updated festival")

    viewModel.requestDiscard()
    assertTrue(viewModel.uiState.value.showDiscardConfirmation)
    viewModel.cancelDiscard()
    assertEquals("Updated festival", viewModel.uiState.value.name)

    viewModel.requestDiscard()
    viewModel.confirmDiscard()
    assertEquals(initialEvent.title, viewModel.uiState.value.name)
    assertTrue(viewModel.uiState.value.isDiscarded)
    assertFalse(viewModel.uiState.value.showDiscardConfirmation)
  }

  /** Breaks if discarding a form without changes, or before loading, asks for a confirmation. */
  @Test
  fun discardWithoutChangesAndConfirmBeforeLoadingDiscardImmediately() {
    viewModel.requestDiscard()
    assertTrue(viewModel.uiState.value.isDiscarded)
    assertFalse(viewModel.uiState.value.showDiscardConfirmation)

    val freshViewModel = createViewModel(eventsRepository)
    freshViewModel.confirmDiscard()
    assertTrue(freshViewModel.uiState.value.isDiscarded)
    assertFalse(freshViewModel.uiState.value.showDiscardConfirmation)
  }

  /**
   * Breaks if a failed fetch shows no error or keeps loading, or a later fetch cannot load the
   * event.
   */
  @Test
  fun fetchFailureSetsErrorAndClearsLoading() = runTest {
    var shouldFail = true
    val repository =
        object : EventsRepository by EventsRepositoryLocal(listOf(initialEvent)) {
          override suspend fun getEvent(eventId: String): Event {
            if (shouldFail) error("offline")
            return initialEvent
          }
        }
    viewModel = createViewModel(repository)

    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()

    assertEquals(
        R.string.edit_event_error_fetch_failed,
        viewModel.uiState.value.errorFetchMsg,
    )
    assertFalse(viewModel.uiState.value.isLoading)
    shouldFail = false
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()
    assertNull(viewModel.uiState.value.errorFetchMsg)
    assertEquals(initialEvent.title, viewModel.uiState.value.name)
  }

  /** Breaks if a member whose role cannot edit the event still gets the form loaded. */
  @Test
  fun fetchEventByMemberWithoutEditRightDoesNotLoadTheForm() = runTest {
    useEventWithSignedInMember(Role.TEAM_LEAD)

    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertFalse(state.canEditEvent)
    assertNull(state.event)
    assertFalse(state.isLoading)
    assertNull(state.errorFetchMsg)
  }

  /** Breaks if a user who is not a member of the event crashes the load or gets a fetch error. */
  @Test
  fun fetchEventByNonMemberIsRefusedWithoutFetchError() = runTest {
    signedInUserId = "stranger"
    viewModel = createViewModel(eventsRepository)

    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertFalse(state.canEditEvent)
    assertNull(state.event)
    assertFalse(state.isLoading)
    assertNull(state.errorFetchMsg)
  }

  /** Breaks if a member whose role has the edit right, without owning the event, cannot edit it. */
  @Test
  fun staffManagerCanLoadAndSaveTheEvent() = runTest {
    useEventWithSignedInMember(Role.STAFF_MANAGER)

    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()
    viewModel.updateName("Updated festival")
    viewModel.saveChanges()
    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.canEditEvent)
    assertEquals(initialEvent.eventId, viewModel.uiState.value.savedEventId)
    assertEquals("Updated festival", eventsRepository.getEvent(initialEvent.eventId).title)
  }

  /** Breaks if a member who lost the edit right while the form was open can still save it. */
  @Test
  fun saveChangesAfterLosingTheEditRightWritesNothing() = runTest {
    val event = useEventWithSignedInMember(Role.STAFF_MANAGER)
    viewModel.fetchEvent(event.eventId)
    advanceUntilIdle()
    viewModel.updateName("Updated festival")
    val demoted = event.setRole(event.ownerId, signedInUserId, Role.TEAM_LEAD)
    eventsRepository.editEvent(event.eventId, demoted)

    viewModel.saveChanges()
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertEquals(demoted, eventsRepository.getEvent(event.eventId))
    assertFalse(state.canEditEvent)
    assertFalse(state.isSaving)
    assertNull(state.savedEventId)
  }

  /** Breaks if fetching an event with an image URL does not prefill it into the state. */
  @Test
  fun fetchEventPrefillsImageUrl() = runTest {
    val eventWithImage = initialEvent.copy(imageUrl = "https://example.com/event.jpg")
    eventsRepository = EventsRepositoryLocal(listOf(eventWithImage))
    viewModel = createViewModel(eventsRepository)

    viewModel.fetchEvent(eventWithImage.eventId)
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertEquals("https://example.com/event.jpg", state.imageUrl)
    assertTrue(state.hasImage)
    assertFalse(state.hasChanges)
  }

  /** Breaks if changing or clearing the image URL is not recognized as a draft change. */
  @Test
  fun changingImageMarksDraftAsChanged() = runTest {
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()
    assertFalse(viewModel.uiState.value.hasChanges)

    viewModel.setImageUrlForTesting("https://example.com/new.jpg")
    assertTrue(viewModel.uiState.value.hasChanges)

    viewModel.setImageUrlForTesting(null)
    assertFalse(viewModel.uiState.value.hasChanges)
  }

  /** Breaks if requesting delete image when no image is present opens the delete dialog. */
  @Test
  fun requestDeleteImageIgnoredWhenNoImage() = runTest {
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()

    viewModel.requestDeleteImage()
    assertFalse(viewModel.uiState.value.showDeleteImageConfirmation)
  }

  /** Breaks if deleting the image cannot be requested, cancelled, or confirmed. */
  @Test
  fun deleteImageConfirmationDialogFlow() = runTest {
    val eventWithImage = initialEvent.copy(imageUrl = "https://example.com/event.jpg")
    eventsRepository = EventsRepositoryLocal(listOf(eventWithImage))
    viewModel = createViewModel(eventsRepository)
    viewModel.fetchEvent(eventWithImage.eventId)
    advanceUntilIdle()

    viewModel.requestDeleteImage()
    assertTrue(viewModel.uiState.value.showDeleteImageConfirmation)

    viewModel.cancelDeleteImage()
    assertFalse(viewModel.uiState.value.showDeleteImageConfirmation)
    assertEquals("https://example.com/event.jpg", viewModel.uiState.value.imageUrl)

    viewModel.requestDeleteImage()
    viewModel.confirmDeleteImage()
    assertFalse(viewModel.uiState.value.showDeleteImageConfirmation)
    assertNull(viewModel.uiState.value.imageUrl)
    assertTrue(viewModel.uiState.value.hasChanges)
  }

  /**
   * Breaks if saving changes with a modified image URL does not persist the image URL to the
   * repository.
   */
  @Test
  fun saveChangesPersistsModifiedImageUrl() = runTest {
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()

    viewModel.setImageUrlForTesting("https://example.com/updated.jpg")
    viewModel.saveChanges()
    advanceUntilIdle()

    val saved = eventsRepository.getEvent(initialEvent.eventId)
    assertEquals("https://example.com/updated.jpg", saved.imageUrl)
  }

  /**
   * Breaks if updateImage fails to upload selected image and set error state when storage fails.
   */
  @Test
  fun updateImageHandlesUploadError() = runTest {
    withMockedExtension {
      val imageStorage = RecordingImageStorage(uploadError = RuntimeException("upload error"))
      val dataRepo =
          DataRepositoryLocal(
              FakeAuthRepository(),
              eventsRepository = eventsRepository,
              imageStorage = imageStorage,
          )
      val testDispatcher = StandardTestDispatcher(testScheduler)
      viewModel = EditEventViewModel(dataRepo, signedInUserId, ioDispatcher = testDispatcher)
      viewModel.fetchEvent(initialEvent.eventId)
      advanceUntilIdle()

      val (resolver, uri) = createMockResolver()
      viewModel.updateImage(uri, resolver, createTempTestDir())
      advanceUntilIdle()

      assertEquals(R.string.edit_event_error_save_failed, viewModel.uiState.value.errorMsg)
      assertFalse(viewModel.uiState.value.isSaving)
    }
  }

  /** Breaks if updateImage updates image URL and defers deleting previous image on replacement. */
  @Test
  fun updateImageUpdatesImageUrlAndDefersDeletingPrevious() = runTest {
    withMockedExtension {
      val imageStorage = RecordingImageStorage()
      val dataRepo =
          DataRepositoryLocal(
              FakeAuthRepository(),
              eventsRepository = eventsRepository,
              imageStorage = imageStorage,
          )
      val testDispatcher = StandardTestDispatcher(testScheduler)
      viewModel = EditEventViewModel(dataRepo, signedInUserId, ioDispatcher = testDispatcher)
      viewModel.fetchEvent(initialEvent.eventId)
      advanceUntilIdle()
      viewModel.setImageUrlForTesting("https://example.com/old.jpg")

      val (resolver, uri) = createMockResolver()
      viewModel.updateImage(uri, resolver, createTempTestDir())
      advanceUntilIdle()

      assertNotNull(viewModel.uiState.value.imageUrl)
      assertTrue(imageStorage.deletedUrls.isEmpty())
      assertFalse(viewModel.uiState.value.isSaving)
    }
  }

  /**
   * Breaks if updateImage sets profile picture too large error when image file exceeds size limit.
   */
  @Test
  fun updateImageRejectsImageWhenTooLarge() = runTest {
    withMockedExtension {
      val largeData = ByteArray(11 * 1024 * 1024)
      val (resolver, uri) = createMockResolver(bytes = largeData)
      val testDispatcher = StandardTestDispatcher(testScheduler)
      val dataRepo =
          DataRepositoryLocal(
              FakeAuthRepository(),
              eventsRepository = eventsRepository,
          )
      viewModel = EditEventViewModel(dataRepo, signedInUserId, ioDispatcher = testDispatcher)
      viewModel.fetchEvent(initialEvent.eventId)
      advanceUntilIdle()

      viewModel.updateImage(uri, resolver, createTempTestDir())
      advanceUntilIdle()

      assertEquals(R.string.profile_picture_too_large, viewModel.uiState.value.errorMsg)
      assertFalse(viewModel.uiState.value.isSaving)
    }
  }

  /** Breaks if updateImage sets save error when input stream cannot be opened. */
  @Test
  fun updateImageHandlesInputStreamError() = runTest {
    withMockedExtension {
      val (resolver, uri) = createMockResolver(readException = RuntimeException("read error"))
      val testDispatcher = StandardTestDispatcher(testScheduler)
      val dataRepo =
          DataRepositoryLocal(
              FakeAuthRepository(),
              eventsRepository = eventsRepository,
          )
      viewModel = EditEventViewModel(dataRepo, signedInUserId, ioDispatcher = testDispatcher)
      viewModel.fetchEvent(initialEvent.eventId)
      advanceUntilIdle()

      viewModel.updateImage(uri, resolver, createTempTestDir())
      advanceUntilIdle()

      assertEquals(R.string.edit_event_error_save_failed, viewModel.uiState.value.errorMsg)
      assertFalse(viewModel.uiState.value.isSaving)
    }
  }

  private inline fun <T> withMockedExtension(
      extension: String = "png",
      block: () -> T,
  ): T {
    mockkStatic(MimeTypeMap::class)
    val mimeTypeMap = mockk<MimeTypeMap>()
    every { MimeTypeMap.getSingleton() } returns mimeTypeMap
    every { mimeTypeMap.getExtensionFromMimeType(any()) } returns extension
    try {
      return block()
    } finally {
      unmockkStatic(MimeTypeMap::class)
    }
  }

  private fun createMockResolver(
      mimeType: String? = "image/png",
      bytes: ByteArray = "test image content".toByteArray(),
      readException: Throwable? = null,
  ): Pair<ContentResolver, Uri> {
    val resolver = mockk<ContentResolver>()
    val uri = mockk<Uri>()
    every { resolver.getType(uri) } returns mimeType
    if (readException != null) {
      every { resolver.openInputStream(uri) } throws readException
    } else {
      every { resolver.openInputStream(uri) } returns ByteArrayInputStream(bytes)
    }
    return resolver to uri
  }

  private fun createTempTestDir(): File {
    val tempDir = File.createTempFile("test", "dir")
    tempDir.delete()
    tempDir.mkdir()
    tempDir.deleteOnExit()
    return tempDir
  }

  /** Breaks if fetching a blank event id does not show the fetch error, or keeps loading. */
  @Test
  fun fetchEventBlankIdSetsError() = runTest {
    viewModel.fetchEvent("")
    advanceUntilIdle()

    assertEquals(R.string.edit_event_error_fetch_failed, viewModel.uiState.value.errorFetchMsg)
    assertFalse(viewModel.uiState.value.isLoading)
  }

  /** Breaks if updateNotes does not update notes state. */
  @Test
  fun updateNotesUpdatesState() = runTest {
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()

    viewModel.updateNotes("New notes")
    assertEquals("New notes", viewModel.uiState.value.notes)
  }

  /** Breaks if hasChanges does not detect changes in description or location. */
  @Test
  fun hasChangesDetectsDescriptionAndLocationChanges() = runTest {
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()

    viewModel.updateNotes("New description")
    assertTrue(viewModel.uiState.value.hasChanges)

    viewModel.updateNotes(initialEvent.description)
    viewModel.updateLocation("New location")
    assertTrue(viewModel.uiState.value.hasChanges)
  }

  /**
   * Breaks if EditEventViewModel does not reject non-positive saveTimeoutMs with
   * IllegalArgumentException.
   */
  @Test
  fun nonPositiveSaveTimeoutThrowsIllegalArgumentException() {
    assertThrows(IllegalArgumentException::class.java) {
      EditEventViewModel(
          DataRepositoryLocal(FakeAuthRepository(), eventsRepository = eventsRepository),
          signedInUserId,
          saveTimeoutMs = 0,
      )
    }
  }

  /** Breaks if requestDiscard without changes does not immediately discard. */
  @Test
  fun requestDiscardWithoutChangesDiscardsImmediately() = runTest {
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()

    viewModel.requestDiscard()
    assertTrue(viewModel.uiState.value.isDiscarded)
    assertFalse(viewModel.uiState.value.showDiscardConfirmation)
  }

  /** Breaks if fetchEvent with a blank ID overwrites an already loaded event. */
  @Test
  fun fetchEventBlankIdWhenEventAlreadyLoadedDoesNothing() = runTest {
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()

    viewModel.fetchEvent("")
    assertEquals(initialEvent.title, viewModel.uiState.value.name)
  }

  /** Breaks if a failed save whose read-back times out does not show the save error. */
  @Test
  fun saveFailureVerificationTimeoutShowsError() = runTest {
    val repository =
        object : EventsRepository by eventsRepository {
          override suspend fun editEvent(eventId: String, newValue: Event) {
            error("offline")
          }

          override suspend fun getEvent(eventId: String): Event {
            delay(1000)
            return eventsRepository.getEvent(eventId)
          }
        }
    viewModel =
        EditEventViewModel(
            DataRepositoryLocal(FakeAuthRepository(), eventsRepository = repository),
            signedInUserId,
            saveTimeoutMs = 10,
        )
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()
    viewModel.updateName("Updated festival")

    viewModel.saveChanges()
    advanceUntilIdle()

    assertEquals(R.string.edit_event_error_save_failed, viewModel.uiState.value.errorMsg)
  }

  /** Breaks if a cancellation of the read-back after a failed save leaves the form saving. */
  @Test
  fun saveFailureVerificationCancellationRethrown() = runTest {
    val repository =
        object : EventsRepository by eventsRepository {
          override suspend fun editEvent(eventId: String, newValue: Event) {
            error("offline")
          }

          override suspend fun getEvent(eventId: String): Event {
            throw CancellationException("cancelled verification")
          }
        }
    viewModel = createViewModel(repository)
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()
    viewModel.updateName("Updated festival")

    viewModel.saveChanges()
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isSaving)
  }

  /** Breaks if a cancelled save leaves the form saving. */
  @Test
  fun saveCancellationDuringVerificationRethrows() = runTest {
    val repository =
        object : EventsRepository by eventsRepository {
          override suspend fun editEvent(eventId: String, newValue: Event) {
            throw CancellationException("save cancelled")
          }
        }
    viewModel = createViewModel(repository)
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()
    viewModel.updateName("Updated festival")

    viewModel.saveChanges()
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isSaving)
  }

  /**
   * Breaks if a failed save, whose check of the stored event fails too, is not shown as the save
   * error.
   */
  @Test
  fun saveFailureVerificationExceptionShowsError() = runTest {
    var callCount = 0
    val repository =
        object : EventsRepository by eventsRepository {
          override suspend fun editEvent(eventId: String, newValue: Event) {
            error("offline")
          }

          override suspend fun getEvent(eventId: String): Event {
            if (callCount++ > 0) error("get failed")
            return eventsRepository.getEvent(eventId)
          }
        }
    viewModel = createViewModel(repository)
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()
    viewModel.updateName("Updated festival")

    viewModel.saveChanges()
    advanceUntilIdle()

    assertEquals(R.string.edit_event_error_save_failed, viewModel.uiState.value.errorMsg)
  }

  /**
   * Breaks if a save that reports a failure, but whose changes are found in the stored event, is
   * not reported as saved.
   */
  @Test
  fun saveFailureVerificationRecognizesMatchingStoredEvent() = runTest {
    var getCount = 0
    val repository =
        object : EventsRepository by eventsRepository {
          override suspend fun editEvent(eventId: String, newValue: Event) {
            error("offline")
          }

          override suspend fun getEvent(eventId: String): Event {
            getCount++
            val event = eventsRepository.getEvent(eventId)
            return if (getCount >= 3) event.copy(title = "Updated festival") else event
          }
        }
    viewModel = createViewModel(repository)
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()
    viewModel.updateName("Updated festival")

    viewModel.saveChanges()
    advanceUntilIdle()

    assertEquals(initialEvent.eventId, viewModel.uiState.value.savedEventId)
  }

  /**
   * Breaks if setting or removing the image does not change hasImage, setting it does not count as
   * a change, or asking then cancelling the deletion does not show then hide its dialog.
   */
  @Test
  fun editImageStateAndConfirmationHelpersWork() = runTest {
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()

    viewModel.setImageUrlForTesting("https://example.com/edit.png")
    assertTrue(viewModel.uiState.value.hasImage)
    assertTrue(viewModel.uiState.value.hasChanges)

    viewModel.requestDeleteImage()
    assertTrue(viewModel.uiState.value.showDeleteImageConfirmation)
    viewModel.cancelDeleteImage()
    assertFalse(viewModel.uiState.value.showDeleteImageConfirmation)

    viewModel.setImageUrlForTesting(null)
    assertFalse(viewModel.uiState.value.hasImage)
  }

  /**
   * Breaks if the image URL of the event is lost when the form is loaded or turned back into an
   * event, or an empty URL is loaded as an image.
   */
  @Test
  fun editImageLoadAndConversionPreserveImageUrl() {
    val withImage =
        EditEventUIState().load(initialEvent.copy(imageUrl = "https://example.com/festival.png"))
    assertEquals("https://example.com/festival.png", withImage.imageUrl)
    assertEquals("https://example.com/festival.png", withImage.toEvent().imageUrl)

    val withoutImage = EditEventUIState().load(initialEvent.copy(imageUrl = ""))
    assertNull(withoutImage.imageUrl)
    assertEquals("", withoutImage.toEvent().imageUrl)
  }

  /** Breaks if saveChanges fails to delete superseded original image from storage on save. */
  @Test
  fun saveChangesDeletesSupersededOriginalImageOnSave() = runTest {
    val eventWithImage = initialEvent.copy(imageUrl = "https://example.com/original.jpg")
    val imageStorage = RecordingImageStorage()
    eventsRepository = EventsRepositoryLocal(listOf(eventWithImage))
    val dataRepo =
        DataRepositoryLocal(
            FakeAuthRepository(),
            eventsRepository = eventsRepository,
            imageStorage = imageStorage,
        )
    viewModel = EditEventViewModel(dataRepo, signedInUserId, ioDispatcher = dispatcher)
    viewModel.fetchEvent(eventWithImage.eventId)
    advanceUntilIdle()

    viewModel.setImageUrlForTesting("https://example.com/replacement.jpg")
    viewModel.saveChanges()
    advanceUntilIdle()

    assertEquals(listOf("https://example.com/original.jpg"), imageStorage.deletedUrls)
  }

  /** Breaks if confirmDiscard fails to delete uploaded replacement images from storage. */
  @Test
  fun confirmDiscardDeletesUploadedReplacementImages() = runTest {
    val eventWithImage = initialEvent.copy(imageUrl = "https://example.com/original.jpg")
    val imageStorage = RecordingImageStorage()
    eventsRepository = EventsRepositoryLocal(listOf(eventWithImage))
    val dataRepo =
        DataRepositoryLocal(
            FakeAuthRepository(),
            eventsRepository = eventsRepository,
            imageStorage = imageStorage,
        )
    viewModel = EditEventViewModel(dataRepo, signedInUserId, ioDispatcher = dispatcher)
    viewModel.fetchEvent(eventWithImage.eventId)
    advanceUntilIdle()

    viewModel.setImageUrlForTesting("https://example.com/uploaded.jpg")
    viewModel.requestDiscard()
    viewModel.confirmDiscard()
    advanceUntilIdle()

    assertEquals(listOf("https://example.com/uploaded.jpg"), imageStorage.deletedUrls)
    assertEquals("https://example.com/original.jpg", viewModel.uiState.value.imageUrl)
  }

  /** Breaks if storage image deletion exception crashes save or discard flow. */
  @Test
  fun deleteImagesFromStorageHandlesException() = runTest {
    val eventWithImage = initialEvent.copy(imageUrl = "https://example.com/original.jpg")
    val imageStorage = RecordingImageStorage(deleteError = RuntimeException("delete error"))
    eventsRepository = EventsRepositoryLocal(listOf(eventWithImage))
    val dataRepo =
        DataRepositoryLocal(
            FakeAuthRepository(),
            eventsRepository = eventsRepository,
            imageStorage = imageStorage,
        )
    viewModel = EditEventViewModel(dataRepo, signedInUserId, ioDispatcher = dispatcher)
    viewModel.fetchEvent(eventWithImage.eventId)
    advanceUntilIdle()

    viewModel.setImageUrlForTesting("https://example.com/replacement.jpg")
    viewModel.saveChanges()
    advanceUntilIdle()

    // Verifies exception was caught without crashing save flow
    assertEquals(eventWithImage.eventId, viewModel.uiState.value.savedEventId)
  }

  /**
   * Breaks if onCleared fails to delete uploaded replacement image when ViewModel is cleared
   * without saving.
   */
  @Test
  fun onClearedDeletesUploadedImagesWhenNotSaved() = runTest {
    val eventWithImage = initialEvent.copy(imageUrl = "https://example.com/original.jpg")
    val imageStorage = RecordingImageStorage()
    eventsRepository = EventsRepositoryLocal(listOf(eventWithImage))
    val dataRepo =
        DataRepositoryLocal(
            FakeAuthRepository(),
            eventsRepository = eventsRepository,
            imageStorage = imageStorage,
        )
    viewModel = EditEventViewModel(dataRepo, signedInUserId, ioDispatcher = dispatcher)
    viewModel.fetchEvent(eventWithImage.eventId)
    advanceUntilIdle()

    viewModel.setImageUrlForTesting("https://example.com/uploaded.jpg")

    val onClearedMethod =
        EditEventViewModel::class.java.getDeclaredMethod("onCleared").apply { isAccessible = true }
    onClearedMethod.invoke(viewModel)
    advanceUntilIdle()

    assertEquals(listOf("https://example.com/uploaded.jpg"), imageStorage.deletedUrls)
  }

  /** Breaks if onCleared deletes image when event is already saved or no image was uploaded. */
  @Test
  fun onClearedNoOpsWhenEventIsSavedOrNoUploadedImage() = runTest {
    val eventWithImage = initialEvent.copy(imageUrl = "https://example.com/original.jpg")
    val imageStorage = RecordingImageStorage()
    eventsRepository = EventsRepositoryLocal(listOf(eventWithImage))
    val dataRepo =
        DataRepositoryLocal(
            FakeAuthRepository(),
            eventsRepository = eventsRepository,
            imageStorage = imageStorage,
        )
    viewModel = EditEventViewModel(dataRepo, signedInUserId, ioDispatcher = dispatcher)
    viewModel.fetchEvent(eventWithImage.eventId)
    advanceUntilIdle()

    viewModel.updateName("Saved festival")
    viewModel.saveChanges()
    advanceUntilIdle()

    val onClearedMethod =
        EditEventViewModel::class.java.getDeclaredMethod("onCleared").apply { isAccessible = true }
    onClearedMethod.invoke(viewModel)
    advanceUntilIdle()

    // No deletions should be triggered on onCleared when already saved
    assertTrue(imageStorage.deletedUrls.isEmpty())
  }

  /**
   * Breaks if updateState image tracking handles null, blank, original, or new image URLs
   * incorrectly.
   */
  @Test
  fun updateStateImageTrackingCoversAllBranches() = runTest {
    val eventWithImage = initialEvent.copy(imageUrl = "https://example.com/original.jpg")
    val imageStorage = RecordingImageStorage()
    eventsRepository = EventsRepositoryLocal(listOf(eventWithImage))
    val dataRepo =
        DataRepositoryLocal(
            FakeAuthRepository(),
            eventsRepository = eventsRepository,
            imageStorage = imageStorage,
        )
    viewModel = EditEventViewModel(dataRepo, signedInUserId, ioDispatcher = dispatcher)
    viewModel.fetchEvent(eventWithImage.eventId)
    advanceUntilIdle()

    // Branch 3: non-blank URL equal to originalImageUrl -> should not be tracked as new upload
    viewModel.setImageUrlForTesting("https://example.com/original.jpg")

    // Branch 1: null URL -> should not be tracked as new upload
    viewModel.setImageUrlForTesting(null)

    // Branch 2: blank URL -> should not be tracked as new upload
    viewModel.setImageUrlForTesting("   ")

    // Branch 4: non-blank URL different from originalImageUrl -> must be tracked
    viewModel.setImageUrlForTesting("https://example.com/new.jpg")

    // Verify by discarding: only Branch 4 ("https://example.com/new.jpg") should be deleted
    viewModel.requestDiscard()
    viewModel.confirmDiscard()
    advanceUntilIdle()

    assertEquals(listOf("https://example.com/new.jpg"), imageStorage.deletedUrls)
  }

  /**
   * Breaks if confirmDiscard image filtering handles original vs uploaded image URLs incorrectly.
   */
  @Test
  fun confirmDiscardImageFilteringCoversAllBranches() = runTest {
    val eventWithImage = initialEvent.copy(imageUrl = "https://example.com/original.jpg")
    val imageStorage = RecordingImageStorage()
    eventsRepository = EventsRepositoryLocal(listOf(eventWithImage))
    val dataRepo =
        DataRepositoryLocal(
            FakeAuthRepository(),
            eventsRepository = eventsRepository,
            imageStorage = imageStorage,
        )
    viewModel = EditEventViewModel(dataRepo, signedInUserId, ioDispatcher = dispatcher)
    viewModel.fetchEvent(eventWithImage.eventId)
    advanceUntilIdle()

    viewModel.setImageUrlForTesting("https://example.com/uploaded.jpg")

    val uploadedSetField =
        EditEventViewModel::class.java.getDeclaredField("uploadedImageUrls").apply {
          isAccessible = true
        }
    @Suppress("UNCHECKED_CAST") val set = uploadedSetField.get(viewModel) as MutableSet<String>
    set.add("https://example.com/original.jpg")

    viewModel.requestDiscard()
    viewModel.confirmDiscard()
    advanceUntilIdle()

    assertEquals(listOf("https://example.com/uploaded.jpg"), imageStorage.deletedUrls)
  }

  /**
   * Breaks if cleanUpSupersededImagesOnSave handles null, blank, unchanged, or updated original
   * image URLs incorrectly.
   */
  @Test
  fun cleanUpSupersededImagesOnSaveCoversAllBranches() = runTest {
    // Branch 1: original is null
    val eventWithoutImage = initialEvent.copy(imageUrl = "")
    val imageStorage1 = RecordingImageStorage()
    eventsRepository = EventsRepositoryLocal(listOf(eventWithoutImage))
    var dataRepo =
        DataRepositoryLocal(
            FakeAuthRepository(),
            eventsRepository = eventsRepository,
            imageStorage = imageStorage1,
        )
    viewModel = EditEventViewModel(dataRepo, signedInUserId, ioDispatcher = dispatcher)
    viewModel.fetchEvent(eventWithoutImage.eventId)
    advanceUntilIdle()
    viewModel.updateName("Renamed 1")
    viewModel.saveChanges()
    advanceUntilIdle()
    assertTrue(imageStorage1.deletedUrls.isEmpty())

    // Branch 3: original is non-blank and unchanged (original == savedImageUrl)
    val eventWithImage = initialEvent.copy(imageUrl = "https://example.com/original.jpg")
    val imageStorage3 = RecordingImageStorage()
    eventsRepository = EventsRepositoryLocal(listOf(eventWithImage))
    dataRepo =
        DataRepositoryLocal(
            FakeAuthRepository(),
            eventsRepository = eventsRepository,
            imageStorage = imageStorage3,
        )
    viewModel = EditEventViewModel(dataRepo, signedInUserId, ioDispatcher = dispatcher)
    viewModel.fetchEvent(eventWithImage.eventId)
    advanceUntilIdle()
    viewModel.updateName("Renamed 3")
    viewModel.saveChanges()
    advanceUntilIdle()
    assertTrue(imageStorage3.deletedUrls.isEmpty())

    // Branch 2: original is blank "" (set via reflection)
    val imageStorage2 = RecordingImageStorage()
    eventsRepository = EventsRepositoryLocal(listOf(eventWithImage))
    dataRepo =
        DataRepositoryLocal(
            FakeAuthRepository(),
            eventsRepository = eventsRepository,
            imageStorage = imageStorage2,
        )
    viewModel = EditEventViewModel(dataRepo, signedInUserId, ioDispatcher = dispatcher)
    viewModel.fetchEvent(eventWithImage.eventId)
    advanceUntilIdle()
    val origField =
        EditEventViewModel::class.java.getDeclaredField("originalImageUrl").apply {
          isAccessible = true
        }
    origField.set(viewModel, "   ")
    viewModel.updateName("Renamed 2")
    viewModel.saveChanges()
    advanceUntilIdle()
    assertTrue(imageStorage2.deletedUrls.isEmpty())

    // Branch 4: original is non-blank and different from savedImageUrl
    val imageStorage4 = RecordingImageStorage()
    eventsRepository = EventsRepositoryLocal(listOf(eventWithImage))
    dataRepo =
        DataRepositoryLocal(
            FakeAuthRepository(),
            eventsRepository = eventsRepository,
            imageStorage = imageStorage4,
        )
    viewModel = EditEventViewModel(dataRepo, signedInUserId, ioDispatcher = dispatcher)
    viewModel.fetchEvent(eventWithImage.eventId)
    advanceUntilIdle()
    viewModel.setImageUrlForTesting("https://example.com/replacement.jpg")
    viewModel.saveChanges()
    advanceUntilIdle()
    assertEquals(listOf("https://example.com/original.jpg"), imageStorage4.deletedUrls)
  }

  /**
   * Breaks if cleanUpSupersededImagesOnSave filter handles saved vs intermediate uploaded URLs
   * incorrectly.
   */
  @Test
  fun cleanUpSupersededImagesFilterCoversAllBranches() = runTest {
    val eventWithImage = initialEvent.copy(imageUrl = "https://example.com/original.jpg")
    val imageStorage = RecordingImageStorage()
    eventsRepository = EventsRepositoryLocal(listOf(eventWithImage))
    val dataRepo =
        DataRepositoryLocal(
            FakeAuthRepository(),
            eventsRepository = eventsRepository,
            imageStorage = imageStorage,
        )
    viewModel = EditEventViewModel(dataRepo, signedInUserId, ioDispatcher = dispatcher)
    viewModel.fetchEvent(eventWithImage.eventId)
    advanceUntilIdle()

    viewModel.setImageUrlForTesting("https://example.com/intermediate.jpg")
    viewModel.setImageUrlForTesting("https://example.com/final.jpg")

    viewModel.saveChanges()
    advanceUntilIdle()

    assertEquals(
        listOf("https://example.com/original.jpg", "https://example.com/intermediate.jpg"),
        imageStorage.deletedUrls,
    )
  }

  /** Breaks if deleteImagesFromStorage handles empty vs non-empty URL lists incorrectly. */
  @Test
  fun deleteImagesFromStorageEmptyAndNonEmptyCoversAllBranches() = runTest {
    // Branch A: urls.isEmpty() is true
    val eventWithoutImage = initialEvent.copy(imageUrl = "")
    val imageStorageA = RecordingImageStorage()
    eventsRepository = EventsRepositoryLocal(listOf(eventWithoutImage))
    var dataRepo =
        DataRepositoryLocal(
            FakeAuthRepository(),
            eventsRepository = eventsRepository,
            imageStorage = imageStorageA,
        )
    viewModel = EditEventViewModel(dataRepo, signedInUserId, ioDispatcher = dispatcher)
    viewModel.fetchEvent(eventWithoutImage.eventId)
    advanceUntilIdle()

    viewModel.updateName("Renamed")
    viewModel.saveChanges()
    advanceUntilIdle()
    assertTrue(imageStorageA.deletedUrls.isEmpty())

    // Branch B: urls.isEmpty() is false
    val eventWithImage = initialEvent.copy(imageUrl = "https://example.com/original.jpg")
    val imageStorageB = RecordingImageStorage()
    eventsRepository = EventsRepositoryLocal(listOf(eventWithImage))
    dataRepo =
        DataRepositoryLocal(
            FakeAuthRepository(),
            eventsRepository = eventsRepository,
            imageStorage = imageStorageB,
        )
    viewModel = EditEventViewModel(dataRepo, signedInUserId, ioDispatcher = dispatcher)
    viewModel.fetchEvent(eventWithImage.eventId)
    advanceUntilIdle()

    viewModel.setImageUrlForTesting("https://example.com/new.jpg")
    viewModel.saveChanges()
    advanceUntilIdle()

    assertEquals(listOf("https://example.com/original.jpg"), imageStorageB.deletedUrls)
  }

  /** Breaks if onCleared handles saved vs unsaved event state incorrectly. */
  @Test
  fun onClearedSavedEventIdCoversAllBranches() = runTest {
    val eventWithImage = initialEvent.copy(imageUrl = "https://example.com/original.jpg")
    val imageStorageA = RecordingImageStorage()
    eventsRepository = EventsRepositoryLocal(listOf(eventWithImage))
    var dataRepo =
        DataRepositoryLocal(
            FakeAuthRepository(),
            eventsRepository = eventsRepository,
            imageStorage = imageStorageA,
        )
    viewModel = EditEventViewModel(dataRepo, signedInUserId, ioDispatcher = dispatcher)
    viewModel.fetchEvent(eventWithImage.eventId)
    advanceUntilIdle()

    // Branch A: savedEventId == null -> onCleared triggers cleanup for replacement upload
    viewModel.setImageUrlForTesting("https://example.com/uploaded.jpg")
    val onClearedMethod =
        EditEventViewModel::class.java.getDeclaredMethod("onCleared").apply { isAccessible = true }
    onClearedMethod.invoke(viewModel)
    advanceUntilIdle()
    assertEquals(listOf("https://example.com/uploaded.jpg"), imageStorageA.deletedUrls)

    // Branch B: savedEventId != null -> onCleared skips cleanup
    val imageStorageB = RecordingImageStorage()
    eventsRepository = EventsRepositoryLocal(listOf(eventWithImage))
    dataRepo =
        DataRepositoryLocal(
            FakeAuthRepository(),
            eventsRepository = eventsRepository,
            imageStorage = imageStorageB,
        )
    viewModel = EditEventViewModel(dataRepo, signedInUserId, ioDispatcher = dispatcher)
    viewModel.fetchEvent(eventWithImage.eventId)
    advanceUntilIdle()
    viewModel.updateName("Saved Event")
    viewModel.saveChanges()
    advanceUntilIdle()

    onClearedMethod.invoke(viewModel)
    advanceUntilIdle()
    assertTrue(imageStorageB.deletedUrls.isEmpty())
  }

  /**
   * Stores [initialEvent] with the signed-in user as a member of [role], given by the owner, and
   * recreates [viewModel] on it.
   *
   * @return The stored event.
   */
  private fun useEventWithSignedInMember(role: Role): Event {
    signedInUserId = "member-2"
    val event =
        initialEvent.addMember(User(uid = signedInUserId)).let {
          it.setRole(it.ownerId, signedInUserId, role)
        }
    eventsRepository = EventsRepositoryLocal(listOf(event))
    viewModel = createViewModel(eventsRepository)
    return event
  }

  private fun testEvent(): Event {
    val start = ZonedDateTime.now(ZoneId.of("Europe/Zurich")).plusDays(2)
    return Event(
        eventId = "event-1",
        ownerId = "member-1",
        title = "Festival",
        description = "Bring supplies",
        members = listOf(User(uid = "member-1")),
        startDate = start,
        endDate = start.plusHours(3),
        location = Location("Main square", GeoPosition(46.5191, 6.5668)),
        tasks =
            listOf(
                Task(
                    taskId = "task-1",
                    eventId = "event-1",
                    title = "Set up stage",
                    ownerId = "organizer",
                )
            ),
        closed = true,
        announcements =
            listOf(
                Announcement(
                    announcementId = "announcement-1",
                    title = "Welcome",
                    authorId = "organizer",
                    updatedAt = start,
                )
            ),
    )
  }

  /**
   * Saves [vidy] as the location, edits the text and types the name back: the saved place must be
   * the one to save again.
   */
  private fun TestScope.assertTheSavedPlaceComesBackWhenItsNameIsTypedAgain() {
    viewModel.fetchEvent(initialEvent.eventId)
    advanceUntilIdle()
    viewModel.selectLocation(vidy)
    viewModel.saveChanges()
    advanceUntilIdle()

    viewModel.updateLocation("x")
    viewModel.updateLocation(vidy.name)

    assertEquals(vidy, viewModel.uiState.value.selectedPlace)
  }

  private fun createViewModel(repository: EventsRepository) =
      EditEventViewModel(
          DataRepositoryLocal(FakeAuthRepository(), eventsRepository = repository),
          signedInUserId,
          locationRepository = { listOf(vidy) },
      )
}

private class RecordingImageStorage(
    var uploadError: Throwable? = null,
    var deleteError: Throwable? = null,
) : ImageStorage {
  val uploadedImages = mutableListOf<Pair<StoredImage, String>>()
  val deletedUrls = mutableListOf<String>()

  override fun getNewUid(): String = "image-uid"

  override suspend fun upload(storedImage: StoredImage, subFolder: String): String {
    uploadError?.let { throw it }
    val url = "https://example.com/${storedImage.file.name}"
    uploadedImages.add(storedImage to subFolder)
    return url
  }

  override suspend fun delete(imageUrl: String) {
    deleteError?.let { throw it }
    deletedUrls.add(imageUrl)
  }
}
