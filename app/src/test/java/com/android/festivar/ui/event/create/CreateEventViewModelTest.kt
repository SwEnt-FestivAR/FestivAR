@file:OptIn(ExperimentalCoroutinesApi::class)

package com.android.festivar.ui.event.create

// Co-authored-by: Copilot App
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Gemini <noreply@google.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>

import android.content.ContentResolver
import android.net.Uri
import android.webkit.MimeTypeMap
import com.android.festivar.R
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.images.ImageStorage
import com.android.festivar.model.images.StoredImage
import com.android.festivar.model.map.LocationRepository
import com.android.festivar.model.map.LocationRepositoryProvider
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepository
import com.android.festivar.model.user.UsersRepositoryLocal
import com.android.festivar.ui.components.datetime.DateTimeRange
import com.android.festivar.ui.components.datetime.END_OF_DAY
import com.android.festivar.ui.components.datetime.START_OF_DAY
import com.android.festivar.ui.components.forms.FieldError
import com.android.festivar.ui.event.EventFormViewModel
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import java.io.ByteArrayInputStream
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CreateEventViewModelTest {
  private lateinit var eventsRepository: EventsRepositoryLocal
  private lateinit var usersRepository: UsersRepositoryLocal
  private lateinit var dataRepository: DataRepositoryLocal
  private val creator = User(uid = "creator-123", name = "Alice", surname = "AliceInWonderland")

  private lateinit var viewModel: CreateEventViewModel

  // Far in the future: the form refuses an end date in the past, so a fixed date must stay ahead.
  private val startDate = LocalDate.of(2099, 3, 28)
  private val endDate = startDate.plusDays(1)
  private val startTime = LocalTime.MIDNIGHT
  private val endTime = LocalTime.of(23, 0)

  @Before
  fun setUp() {
    // The tests type in the location: no real search, which would need the network
    LocationRepositoryProvider.repository = LocationRepository { emptyList() }
    eventsRepository = EventsRepositoryLocal()
    usersRepository = UsersRepositoryLocal(listOf(creator))
    dataRepository =
        DataRepositoryLocal(
            authRepository = mockk(),
            eventsRepository = eventsRepository,
            usersRepository = usersRepository,
        )
    viewModel = CreateEventViewModel(dataRepository, creator.uid)
  }

  @After
  fun restorePlaceSearch() {
    LocationRepositoryProvider.reset()
  }

  /** Breaks if updating a field of the form does not keep the entered value. */
  @Test
  fun updateFieldsWorks() {
    fillAllFields()

    val state = viewModel.uiState.value
    assertEquals("Summer festival", state.name)
    assertEquals(startDate, state.range.startDate)
    assertEquals(endDate, state.range.endDate)
    assertEquals(startTime, state.range.startTime)
    assertEquals(endTime, state.range.endTime)
    assertEquals("Main square", state.query)
    assertEquals("Bring the stage equipment", state.notes)
  }

  /** Breaks if updating the range does not store the whole range in the form. */
  @Test
  fun updateRangeStoresTheWholeRange() {
    val range = DateTimeRange(startDate, startTime, endDate, endTime)

    viewModel.updateRange(range)

    assertEquals(range, viewModel.uiState.value.range)
  }

  /** Breaks if the empty form is considered valid. */
  @Test
  fun initialStateIsInvalid() {
    assertFalse(viewModel.uiState.value.isValid)
  }

  /** Breaks if the empty form can be submitted. */
  @Test
  fun initialStateCannotCreateEvent() {
    assertFalse(viewModel.uiState.value.canCreate)
  }

  /** Breaks if an anonymous account is allowed on the create event form. */
  @Test
  fun anonymousAccountCannotCreateEvent() {
    viewModel = CreateEventViewModel(dataRepository, creator.uid, isAnonymous = { true })

    assertFalse(viewModel.uiState.value.canCreateEvent)
  }

  /** Breaks if a signed-up account is sent away from the create event form. */
  @Test
  fun signedUpAccountCanCreateEvent() {
    assertTrue(viewModel.uiState.value.canCreateEvent)
  }

  /** Breaks if Back leaves the create form without asking after any one detail was entered. */
  @Test
  fun eachEnteredDetailMakesBackAskToDiscard() {
    val edits: List<(CreateEventViewModel) -> Unit> =
        listOf(
            { it.updateName("Festival") },
            { it.updateRange(DateTimeRange(startDate = startDate)) },
            { it.updateRange(DateTimeRange(endDate = endDate)) },
            { it.updateRange(DateTimeRange(startTime = startTime)) },
            { it.updateRange(DateTimeRange(endTime = endTime)) },
            { it.updateLocation("Main square") },
            { it.updateNotes("Bring equipment") },
        )
    edits.forEach { edit ->
      val editedViewModel = CreateEventViewModel(dataRepository, creator.uid)
      edit(editedViewModel)
      editedViewModel.requestDiscard()
      assertTrue(editedViewModel.uiState.value.showDiscardConfirmation)
      assertFalse(editedViewModel.uiState.value.isDiscarded)
    }
  }

  /**
   * Breaks if an untouched form asks to confirm a discard, or cancelling or confirming it does the
   * wrong thing.
   */
  @Test
  fun discardRequestCanBeCancelledOrConfirmed() {
    val untouchedViewModel = CreateEventViewModel(dataRepository, creator.uid)
    untouchedViewModel.requestDiscard()
    assertTrue(untouchedViewModel.uiState.value.isDiscarded)
    assertFalse(untouchedViewModel.uiState.value.showDiscardConfirmation)

    viewModel.updateName("Festival")

    viewModel.requestDiscard()
    assertTrue(viewModel.uiState.value.showDiscardConfirmation)
    assertFalse(viewModel.uiState.value.isDiscarded)

    viewModel.cancelDiscard()
    assertFalse(viewModel.uiState.value.showDiscardConfirmation)
    assertFalse(viewModel.uiState.value.isDiscarded)
    assertEquals("Festival", viewModel.uiState.value.name)

    viewModel.requestDiscard()
    viewModel.confirmDiscard()
    assertFalse(viewModel.uiState.value.showDiscardConfirmation)
    assertTrue(viewModel.uiState.value.isDiscarded)
  }

  /** Breaks if submitting an invalid form starts saving, shows an error or writes an event. */
  @Test
  fun createEventDoesNothingWhenFormIsInvalid() = runBlocking {
    viewModel.createEvent()

    delay(10.milliseconds)

    assertFalse(viewModel.uiState.value.isSaving)
    assertNull(viewModel.uiState.value.errorMsg)
    assertTrue(eventsRepository.getAllEvents().isEmpty())
  }

  /** Breaks if a form with its required fields filled is considered invalid. */
  @Test
  fun validFormIsValid() {
    fillRequiredFields()
    assertTrue(viewModel.uiState.value.isValid)
  }

  /** Breaks if a form with its required fields filled cannot be submitted. */
  @Test
  fun validFormCanCreateEvent() {
    fillRequiredFields()
    assertTrue(viewModel.uiState.value.canCreate)
  }

  /** Breaks if an invalid form turns into an event instead of throwing. */
  @Test
  fun toEventThrowsWhenFormIsInvalid() {
    assertThrows(IllegalArgumentException::class.java) {
      viewModel.uiState.value.toEvent("event-123", creator)
    }
  }

  /**
   * Breaks if the event built from the form loses a field, keeps the spaces typed around the name
   * or the notes, or turns the typed location text into a location.
   */
  @Test
  fun toEventCreatesEventFromFields() {
    fillAllFields()
    viewModel.updateName("  Summer festival ")
    viewModel.updateNotes(" Bring the stage equipment\n")

    val event = viewModel.uiState.value.toEvent("event-123", creator)

    assertEquals("event-123", event.eventId)
    assertEquals(creator.uid, event.ownerId)
    assertEquals("Summer festival", event.title)
    assertEquals("Bring the stage equipment", event.description)
    assertEquals(listOf(creator), event.members)
    assertEquals(viewModel.uiState.value.startDateTime, event.startDate)
    assertEquals(viewModel.uiState.value.endDateTime, event.endDate)
    // A location typed but not chosen from the list has no position, so the event gets no location.
    assertEquals("Main square", viewModel.uiState.value.query)
    assertNull(event.location)
  }

  /** Breaks if the untouched form shows a field error. */
  @Test
  fun initialScreenStateDoesNotShowFieldErrors() {
    val state = viewModel.uiState.value

    assertNull(state.nameError)
    assertNull(state.endDateError)
  }

  /** Breaks if missing times do not default to the start and end of their days. */
  @Test
  fun dateTimesUseDefaultTimesWhenTimesAreNotSet() {
    viewModel.updateRange(DateTimeRange(startDate = startDate, endDate = endDate))

    val state = viewModel.uiState.value
    assertEquals(START_OF_DAY, state.startDateTime?.toLocalTime())
    assertEquals(END_OF_DAY, state.endDateTime?.toLocalTime())
  }

  /** Breaks if the selected start and end times are ignored. */
  @Test
  fun dateTimesUseSelectedTimesWhenTimesAreSet() {
    val selectedStartTime = LocalTime.of(14, 30)
    val selectedEndTime = LocalTime.of(18, 0)
    viewModel.updateRange(
        DateTimeRange(
            startDate = startDate,
            endDate = endDate,
            startTime = selectedStartTime,
            endTime = selectedEndTime,
        )
    )

    val state = viewModel.uiState.value
    assertEquals(selectedStartTime, state.startDateTime?.toLocalTime())
    assertEquals(selectedEndTime, state.endDateTime?.toLocalTime())
  }

  /** Breaks if an invalid, saving or already created form can be submitted. */
  @Test
  fun canCreateIsFalse_withInvalidForm_orSavingEventOrAlreadyCreated() {
    val validState =
        viewModel.uiState.value.copy(
            name = "Summer festival",
            range =
                DateTimeRange(
                    startDate = startDate,
                    endDate = endDate,
                ),
        )

    assertFalse(validState.copy(name = "").canCreate)
    assertFalse(validState.copy(isSaving = true).canCreate)
    assertFalse(validState.copy(createdEventId = "event-123").canCreate)
  }

  /** Breaks if clearing an edited name does not report an empty name. */
  @Test
  fun blankNameIsReportedAfterEditing() {
    viewModel.updateName("")
    assertEquals(FieldError.EMPTY_EVENT_NAME, viewModel.uiState.value.nameError)
  }

  /** Breaks if an end date before the start date is not reported as an error. */
  @Test
  fun invalidDateRangeIsReported() {
    viewModel.updateName("Summer festival")
    viewModel.updateRange(DateTimeRange(startDate = endDate, endDate = startDate))

    assertEquals(FieldError.END_BEFORE_START, viewModel.uiState.value.endDateError)
    assertFalse(viewModel.uiState.value.isValid)
  }

  /** Breaks if an end date in the past is accepted. */
  @Test
  fun outdatedEndDateIsReported() {
    val oldStartDate = LocalDate.of(2020, 3, 27)
    val oldEndDate = LocalDate.of(2020, 3, 28)
    val state =
        CreateEventUIState(
            name = "Summer festival",
            range =
                DateTimeRange(
                    startDate = oldStartDate,
                    endDate = oldEndDate,
                ),
        )

    assertEquals(FieldError.OUTDATED, state.endDateError)
    assertFalse(state.isValid)
  }

  /** Breaks if creating a valid event does not store it with the form's values, or keeps saving. */
  @Test
  fun createEventAddsTheFormEventToTheRepository() = runBlocking {
    fillRequiredFields()
    viewModel.createEvent()

    waitForCreatedEventId()
    val events = eventsRepository.getAllEvents()
    assertEquals(1, events.size)
    assertEquals("Summer festival", events.single().title)
    assertEquals(startDate, events.single().startDate.toLocalDate())
    assertEquals(endDate, events.single().endDate.toLocalDate())
    assertFalse(viewModel.uiState.value.isSaving)
    assertTrue(viewModel.uiState.value.createdEventId != null)
  }

  /**
   * Breaks if a second createEvent starts a save once the event is created: the guard is read from
   * isSaving, which createEvent sets before it launches anything, only when it lets the call
   * through.
   */
  @Test
  fun createEventDoesNotCreateAnotherEventAfterSuccess() = runBlocking {
    fillRequiredFields()

    viewModel.createEvent()
    waitForCreatedEventId()

    viewModel.createEvent()
    assertFalse(viewModel.uiState.value.isSaving)

    assertEquals(1, eventsRepository.getAllEvents().size)
  }

  /**
   * Breaks if a second save starts, or Back or a confirmed discard leaves the form, while the first
   * save is still running.
   */
  @Test
  fun createEventDoesNotStartAnotherSaveWhileSaving() = runBlocking {
    val gate = CompletableDeferred<Unit>()
    val localRepository = EventsRepositoryLocal()
    val gatedRepository =
        object : EventsRepository by localRepository {
          override suspend fun addEvent(event: Event) {
            gate.await()
            localRepository.addEvent(event)
          }
        }
    dataRepository =
        DataRepositoryLocal(
            mockk(),
            eventsRepository = gatedRepository,
            usersRepository = usersRepository,
        )
    val gatedViewModel = CreateEventViewModel(dataRepository, creator.uid)
    gatedViewModel.updateName("Summer festival")
    gatedViewModel.updateRange(DateTimeRange(startDate = startDate, endDate = endDate))

    gatedViewModel.createEvent()
    withTimeout(5_000.milliseconds) {
      while (!gatedViewModel.uiState.value.isSaving) delay(10.milliseconds)
    }
    gatedViewModel.createEvent()
    gatedViewModel.requestDiscard()
    assertFalse(gatedViewModel.uiState.value.showDiscardConfirmation)
    gatedViewModel.confirmDiscard()
    assertFalse(gatedViewModel.uiState.value.isDiscarded)
    gate.complete(Unit)

    withTimeout(5_000.milliseconds) {
      while (gatedViewModel.uiState.value.createdEventId == null) delay(10.milliseconds)
    }

    assertEquals(1, localRepository.getAllEvents().size)
  }

  /** Breaks if a save that timed out but was stored lets a retry create a duplicate. */
  @Test
  fun timedOutSaveChecksWhetherEventWasStoredBeforeAllowingRetry() = runBlocking {
    val localRepository = EventsRepositoryLocal()
    val slowRepository =
        object : EventsRepository by localRepository {
          override suspend fun addEvent(event: Event) {
            withContext(NonCancellable) {
              localRepository.addEvent(event)
              delay(50)
            }
          }
        }
    dataRepository =
        DataRepositoryLocal(
            mockk(),
            eventsRepository = slowRepository,
            usersRepository = usersRepository,
        )
    viewModel = CreateEventViewModel(dataRepository, creator.uid, saveTimeoutMs = 10)
    fillRequiredFields()

    viewModel.createEvent()
    withTimeout(5_000.milliseconds) {
      while (viewModel.uiState.value.createdEventId == null) delay(10.milliseconds)
    }
    viewModel.createEvent()
    delay(10.milliseconds)

    assertEquals(1, localRepository.getAllEvents().size)
  }

  /** Breaks if a lookup that times out after a failed save leaves it saving or without an error. */
  @Test
  fun timedOutEventLookupShowsSaveError() = runBlocking {
    val checkingRepository =
        object : EventsRepository by eventsRepository {
          override suspend fun addEvent(event: Event) {
            error("offline")
          }

          override suspend fun getEvent(eventId: String): Event {
            withContext(NonCancellable) { delay(100) }
            error("not found")
          }
        }
    dataRepository =
        DataRepositoryLocal(
            mockk(),
            eventsRepository = checkingRepository,
            usersRepository = usersRepository,
        )
    viewModel = CreateEventViewModel(dataRepository, creator.uid, saveTimeoutMs = 10)
    fillRequiredFields()

    viewModel.createEvent()
    withTimeout(5_000.milliseconds) {
      while (viewModel.uiState.value.errorMsg == null) delay(10.milliseconds)
    }

    assertFalse(viewModel.uiState.value.isSaving)
    assertEquals(R.string.create_event_error_save_failed, viewModel.uiState.value.errorMsg)
  }

  /** Breaks if a cancellation while checking a failed save is shown as a save error. */
  @Test
  fun cancelledEventLookupIsPropagated() = runBlocking {
    val cancelledCheckingRepository =
        object : EventsRepository by eventsRepository {
          override suspend fun addEvent(event: Event) {
            error("offline")
          }

          override suspend fun getEvent(eventId: String): Event {
            throw CancellationException("Cancelled")
          }
        }
    dataRepository =
        DataRepositoryLocal(
            mockk(),
            eventsRepository = cancelledCheckingRepository,
            usersRepository = usersRepository,
        )
    viewModel = CreateEventViewModel(dataRepository, creator.uid)
    fillRequiredFields()

    viewModel.createEvent()
    delay(100.milliseconds)

    assertTrue(viewModel.uiState.value.isSaving)
    assertNull(viewModel.uiState.value.errorMsg)
  }

  /**
   * Breaks if the creator is not the owner and only member with the OWNER role, or the event is not
   * in their joined events.
   */
  @Test
  fun createEventAddsTheCreatorToMembersAndJoinedEvents() = runBlocking {
    fillAllFields()

    viewModel.createEvent()

    waitForCreatedEventId()
    val event = eventsRepository.getAllEvents().single()
    assertEquals(creator.uid, event.ownerId)
    assertEquals(listOf(creator), event.members)
    assertEquals(Role.OWNER, event.roles[creator.uid])
    assertTrue(usersRepository.getUser(creator.uid).joinedEvents.contains(event.eventId))
  }

  /** Breaks if a failed save shows no error, keeps saving, or loses a field of the form. */
  @Test
  fun createEventFailureShowsAnErrorAndKeepsTheForm() = runBlocking {
    val failingRepository =
        object : EventsRepository by EventsRepositoryLocal() {
          override suspend fun addEvent(event: Event) {
            error("offline")
          }
        }
    dataRepository =
        DataRepositoryLocal(
            mockk(),
            eventsRepository = failingRepository,
            usersRepository = usersRepository,
        )
    val failingViewModel = CreateEventViewModel(dataRepository, creator.uid)
    viewModel = failingViewModel

    fillAllFields()

    failingViewModel.createEvent()
    withTimeout(5_000.milliseconds) {
      while (failingViewModel.uiState.value.errorMsg == null) delay(10.milliseconds)
    }

    assertEquals(R.string.create_event_error_save_failed, failingViewModel.uiState.value.errorMsg)
    assertFalse(failingViewModel.uiState.value.isSaving)
    assertEquals("Summer festival", failingViewModel.uiState.value.name)
    assertEquals(startDate, failingViewModel.uiState.value.range.startDate)
    assertEquals(endDate, failingViewModel.uiState.value.range.endDate)
    assertEquals(startTime, failingViewModel.uiState.value.range.startTime)
    assertEquals(endTime, failingViewModel.uiState.value.range.endTime)
    assertEquals("Main square", failingViewModel.uiState.value.query)
    assertEquals("Bring the stage equipment", failingViewModel.uiState.value.notes)
  }

  /** Breaks if a save without a user id writes an event or shows no error. */
  @Test
  fun createEventWithBlankUserIdShowsAnErrorAndDoesNotAddAnEvent() = runBlocking {
    viewModel = CreateEventViewModel(dataRepository, userId = "")
    fillRequiredFields()

    viewModel.createEvent()
    withTimeout(5_000.milliseconds) {
      while (viewModel.uiState.value.errorMsg == null) delay(10.milliseconds)
    }

    assertEquals(
        R.string.create_event_error_save_failed,
        viewModel.uiState.value.errorMsg,
    )
    assertFalse(viewModel.uiState.value.isSaving)
    assertTrue(eventsRepository.getAllEvents().isEmpty())
  }

  /** Breaks if an anonymous account can write an event by calling createEvent. */
  @Test
  fun createEventWithAnonymousAccountShowsAnErrorAndDoesNotAddAnEvent() = runBlocking {
    viewModel = CreateEventViewModel(dataRepository, creator.uid, isAnonymous = { true })
    fillRequiredFields()

    viewModel.createEvent()
    withTimeout(5_000.milliseconds) {
      while (viewModel.uiState.value.errorMsg == null) delay(10.milliseconds)
    }

    assertEquals(
        R.string.create_event_error_save_failed,
        viewModel.uiState.value.errorMsg,
    )
    assertFalse(viewModel.uiState.value.isSaving)
    assertTrue(eventsRepository.getAllEvents().isEmpty())
    assertTrue(usersRepository.getUser(creator.uid).joinedEvents.isEmpty())
  }

  /** Breaks if save trusts the state computed at creation instead of checking the account. */
  @Test
  fun createEventChecksTheAccountAtSaveTime() = runBlocking {
    var anonymous = false
    viewModel = CreateEventViewModel(dataRepository, creator.uid, isAnonymous = { anonymous })
    assertTrue(viewModel.uiState.value.canCreateEvent)
    fillRequiredFields()

    anonymous = true
    viewModel.createEvent()
    withTimeout(5_000.milliseconds) {
      while (viewModel.uiState.value.errorMsg == null) delay(10.milliseconds)
    }

    assertEquals(
        R.string.create_event_error_save_failed,
        viewModel.uiState.value.errorMsg,
    )
    assertNull(viewModel.uiState.value.createdEventId)
    assertTrue(eventsRepository.getAllEvents().isEmpty())
  }

  /** Breaks if editing the form keeps the error of the failed save. */
  @Test
  fun editingTheFormClearsTheSaveError() = runBlocking {
    val failingRepository =
        object : EventsRepository by EventsRepositoryLocal() {
          override suspend fun addEvent(event: Event) {
            error("offline")
          }
        }
    dataRepository =
        DataRepositoryLocal(
            mockk(),
            eventsRepository = failingRepository,
            usersRepository = usersRepository,
        )
    val failingViewModel = CreateEventViewModel(dataRepository, creator.uid)
    failingViewModel.updateName("Summer festival")
    failingViewModel.updateRange(DateTimeRange(startDate = startDate, endDate = endDate))

    failingViewModel.createEvent()
    withTimeout(5_000.milliseconds) {
      while (failingViewModel.uiState.value.errorMsg == null) delay(10.milliseconds)
    }

    failingViewModel.updateName("Updated festival")

    assertNull(failingViewModel.uiState.value.errorMsg)
  }

  /**
   * Breaks if a cancellation while adding the event is shown as a save error or leaves an event.
   */
  @Test
  fun createEventPropagatesCancellationExceptionFromAddEvent() = runBlocking {
    val cancelledAddEventRepository =
        object : EventsRepository by eventsRepository {
          override suspend fun addEvent(event: Event) {
            throw CancellationException("Cancelled")
          }
        }
    testCancellationException(cancelledAddEventRepository, usersRepository)
  }

  /**
   * Breaks if a cancellation while reading the creator is shown as a save error or leaves an event.
   */
  @Test
  fun createEventPropagatesCancellationExceptionFromGetUser() = runBlocking {
    val cancelledGetUser =
        object : UsersRepository by usersRepository {
          override suspend fun getUser(uId: String): User {
            throw CancellationException("Cancelled")
          }
        }
    testCancellationException(eventsRepository, cancelledGetUser)
  }

  /**
   * Breaks if a cancellation while updating the creator is shown as a save error or leaves an
   * event.
   */
  @Test
  fun createEventPropagatesCancellationExceptionFromEditUser() = runBlocking {
    val cancelledEditUser =
        object : UsersRepository by usersRepository {
          override suspend fun editUser(uId: String, newValue: User) {
            throw CancellationException("Cancelled")
          }
        }
    testCancellationException(eventsRepository, cancelledEditUser)
  }

  /** Breaks if a failure to read the creator shows no error or keeps saving. */
  @Test
  fun getUserExceptionIsReportedToUser() = runBlocking {
    val failingGetUser =
        object : UsersRepository by usersRepository {
          override suspend fun getUser(uId: String): User {
            error("offline")
          }
        }
    testNonCancellationException(eventsRepository, failingGetUser)
  }

  /** Breaks if a failure to update the creator shows no error or keeps saving. */
  @Test
  fun editUserExceptionIsReportedToUser() = runBlocking {
    val failingEditUser =
        object : UsersRepository by usersRepository {
          override suspend fun editUser(uId: String, newValue: User) {
            error("offline")
          }
        }
    testNonCancellationException(eventsRepository, failingEditUser)
  }

  /** Breaks if a failure to update the creator leaves the event that was added. */
  @Test
  fun failureFromEditUserDeletesEventFromRepository() = runBlocking {
    val started = CompletableDeferred<Unit>()
    val failingEditUser =
        object : UsersRepository by usersRepository {
          override suspend fun editUser(uId: String, newValue: User) {
            started.await()
            error("offline")
          }
        }

    fillFormAndCreateEvent(eventsRepository, failingEditUser)
    withTimeout(5_000.milliseconds) {
      // The event should have been created
      while (eventsRepository.getAllEvents().isEmpty()) delay(10.milliseconds)
    }
    started.complete(Unit)
    withTimeout(5_000.milliseconds) {
      // The event should have been deleted
      while (eventsRepository.getAllEvents().isNotEmpty()) delay(10.milliseconds)
    }
  }

  /**
   * Breaks if hasImage is true without an image URL or false with one, toEvent drops the image URL,
   * or setImageUrlForTesting does not set it in the state.
   */
  @Test
  fun uiStateAndViewModelImageHelpersWork() {
    assertFalse(CreateEventUIState(imageUrl = null).hasImage)
    assertFalse(CreateEventUIState(imageUrl = "").hasImage)
    assertTrue(CreateEventUIState(imageUrl = "https://example.com/image.png").hasImage)

    fillAllFields()
    val event =
        viewModel.uiState.value
            .copy(imageUrl = "https://example.com/image.png")
            .toEvent("event-1", creator)
    assertEquals("https://example.com/image.png", event.imageUrl)

    viewModel.setImageUrlForTesting("https://example.com/custom.jpg")
    assertEquals("https://example.com/custom.jpg", viewModel.uiState.value.imageUrl)
  }

  /**
   * Breaks if deleting a temporary image crashes on a missing or undeletable file, or does not
   * delete an existing one.
   */
  @Test
  fun deleteTemporaryImageHandlesFileStatus() {
    val nonExistentFile = File("non_existent_file_12345.tmp")
    viewModel.deleteTemporaryImageForTesting(nonExistentFile)
    assertFalse(nonExistentFile.exists())

    val tempFile = File.createTempFile("temp", ".tmp")
    assertTrue(tempFile.exists())
    viewModel.deleteTemporaryImageForTesting(tempFile)
    assertFalse(tempFile.exists())

    val mockFile = mockk<File>()
    every { mockFile.exists() } returns true
    every { mockFile.delete() } returns false
    every { mockFile.path } returns "mock/path"
    viewModel.deleteTemporaryImageForTesting(mockFile)
    verify { mockFile.delete() }
  }

  /**
   * Breaks if an uploaded image does not make leaving ask to discard, is not deleted once the
   * discard is confirmed, or a failed delete stops the discard.
   */
  @Test
  fun uploadedImageRequiresDiscardConfirmationAndDeletesOnConfirm() {
    runBlocking {
      withMimeTypeMap {
        val imageStorage = RecordingImageStorage()
        dataRepository =
            DataRepositoryLocal(
                mockk(),
                eventsRepository = eventsRepository,
                usersRepository = usersRepository,
                imageStorage = imageStorage,
            )
        viewModel =
            CreateEventViewModel(
                dataRepository,
                creator.uid,
                ioDispatcher = Dispatchers.Unconfined,
            )
        val (resolver, uri) = createMockResolver()

        viewModel.updateImage(uri, resolver, createTempTestDir())
        withTimeout(5_000.milliseconds) {
          while (viewModel.uiState.value.imageUrl == null) delay(10.milliseconds)
        }

        val uploadedUrl = viewModel.uiState.value.imageUrl
        assertNotNull(uploadedUrl)
        viewModel.requestDiscard()
        assertTrue(viewModel.uiState.value.showDiscardConfirmation)

        viewModel.confirmDiscard()
        withTimeout(5_000.milliseconds) {
          while (imageStorage.deletedUrls.isEmpty()) delay(10.milliseconds)
        }
        assertEquals(listOf(uploadedUrl), imageStorage.deletedUrls)

        imageStorage.deleteError = RuntimeException("delete error")
        viewModel.confirmDiscard()
        assertTrue(viewModel.uiState.value.isDiscarded)
      }
    }
  }

  /**
   * Breaks if confirming the discard tries to delete an image when there is none, its URL is blank,
   * or the event was already created with it.
   */
  @Test
  fun confirmDiscardNoOpsImageDeletionWhenNotNeeded() {
    runBlocking {
      val imageStorage = RecordingImageStorage()
      dataRepository =
          DataRepositoryLocal(
              mockk(),
              eventsRepository = eventsRepository,
              usersRepository = usersRepository,
              imageStorage = imageStorage,
          )
      viewModel =
          CreateEventViewModel(
              dataRepository,
              creator.uid,
              ioDispatcher = Dispatchers.Unconfined,
          )

      viewModel.setImageUrlForTesting(null)
      viewModel.confirmDiscard()
      viewModel.setImageUrlForTesting("   ")
      viewModel.confirmDiscard()

      viewModel.setImageUrlForTesting("https://example.com/image.png")
      val stateField =
          EventFormViewModel::class.java.getDeclaredField("_uiState").apply { isAccessible = true }
      @Suppress("UNCHECKED_CAST")
      val stateFlow = stateField.get(viewModel) as MutableStateFlow<CreateEventUIState>
      stateFlow.value = stateFlow.value.copy(createdEventId = "event-123")
      viewModel.confirmDiscard()

      assertTrue(imageStorage.deletedUrls.isEmpty())
    }
  }

  /**
   * Breaks if clearing the ViewModel of an event never created does not delete its uploaded image,
   * or crashes when that delete fails.
   */
  @Test
  fun onClearedDeletesUploadedImageForUncreatedEvent() {
    runBlocking {
      withMimeTypeMap {
        val imageStorage = RecordingImageStorage()
        dataRepository =
            DataRepositoryLocal(
                mockk(),
                eventsRepository = eventsRepository,
                usersRepository = usersRepository,
                imageStorage = imageStorage,
            )
        viewModel =
            CreateEventViewModel(
                dataRepository,
                creator.uid,
                ioDispatcher = Dispatchers.Unconfined,
            )
        val (resolver, uri) = createMockResolver()

        viewModel.updateImage(uri, resolver, createTempTestDir())
        withTimeout(5_000.milliseconds) {
          while (viewModel.uiState.value.imageUrl == null) delay(10.milliseconds)
        }
        val uploadedUrl = viewModel.uiState.value.imageUrl!!

        val method =
            viewModel.javaClass.getDeclaredMethod("onCleared").apply { isAccessible = true }
        method.invoke(viewModel)

        withTimeout(5_000.milliseconds) {
          while (imageStorage.deletedUrls.isEmpty()) delay(10.milliseconds)
        }
        assertEquals(listOf(uploadedUrl), imageStorage.deletedUrls)

        imageStorage.deleteError = RuntimeException("delete error")
        method.invoke(viewModel)
      }
    }
  }

  /**
   * Breaks if clearing the ViewModel tries to delete an image when there is none, its URL is blank,
   * or the event was created with it.
   */
  @Test
  fun onClearedNoOpsImageDeletionWhenNotNeeded() {
    runBlocking {
      val imageStorage = RecordingImageStorage()
      dataRepository =
          DataRepositoryLocal(
              mockk(),
              eventsRepository = eventsRepository,
              usersRepository = usersRepository,
              imageStorage = imageStorage,
          )
      viewModel =
          CreateEventViewModel(
              dataRepository,
              creator.uid,
              ioDispatcher = Dispatchers.Unconfined,
          )
      val method = viewModel.javaClass.getDeclaredMethod("onCleared").apply { isAccessible = true }

      viewModel.setImageUrlForTesting(null)
      method.invoke(viewModel)
      viewModel.setImageUrlForTesting("   ")
      method.invoke(viewModel)

      viewModel.setImageUrlForTesting("https://example.com/image.png")
      val stateField =
          EventFormViewModel::class.java.getDeclaredField("_uiState").apply { isAccessible = true }
      @Suppress("UNCHECKED_CAST")
      val stateFlow = stateField.get(viewModel) as MutableStateFlow<CreateEventUIState>
      stateFlow.value = stateFlow.value.copy(createdEventId = "event-123")
      method.invoke(viewModel)

      assertTrue(imageStorage.deletedUrls.isEmpty())
    }
  }

  /**
   * Breaks if asking to delete the image does not show the dialog, cancelling does not hide it, or
   * confirming does not remove the image from the form and the storage, even when the storage
   * delete fails.
   */
  @Test
  fun deleteImageDialogAndConfirmationFlow() {
    runBlocking {
      withMimeTypeMap {
        val imageStorage = RecordingImageStorage()
        dataRepository =
            DataRepositoryLocal(
                mockk(),
                eventsRepository = eventsRepository,
                usersRepository = usersRepository,
                imageStorage = imageStorage,
            )
        viewModel =
            CreateEventViewModel(
                dataRepository,
                creator.uid,
                ioDispatcher = Dispatchers.Unconfined,
            )
        val (resolver, uri) = createMockResolver()

        viewModel.updateImage(uri, resolver, createTempTestDir())
        withTimeout(5_000.milliseconds) {
          while (viewModel.uiState.value.imageUrl == null) delay(10.milliseconds)
        }

        val uploadedUrl = viewModel.uiState.value.imageUrl!!
        viewModel.requestDeleteImage()
        assertTrue(viewModel.uiState.value.showDeleteImageConfirmation)
        viewModel.cancelDeleteImage()
        assertFalse(viewModel.uiState.value.showDeleteImageConfirmation)

        viewModel.requestDeleteImage()
        viewModel.confirmDeleteImage()
        assertNull(viewModel.uiState.value.imageUrl)
        assertFalse(viewModel.uiState.value.showDeleteImageConfirmation)

        withTimeout(5_000.milliseconds) {
          while (imageStorage.deletedUrls.isEmpty()) delay(10.milliseconds)
        }
        assertEquals(listOf(uploadedUrl), imageStorage.deletedUrls)

        viewModel.setImageUrlForTesting("https://example.com/test.png")
        imageStorage.deleteError = RuntimeException("delete error")
        viewModel.requestDeleteImage()
        viewModel.confirmDeleteImage()
        assertNull(viewModel.uiState.value.imageUrl)
      }
    }
  }

  /**
   * Breaks if asking or confirming the deletion of a missing or blank image shows the dialog or
   * deletes from the storage.
   */
  @Test
  fun deleteImageNoOpsWhenImageMissing() {
    runBlocking {
      val imageStorage = RecordingImageStorage()
      dataRepository =
          DataRepositoryLocal(
              mockk(),
              eventsRepository = eventsRepository,
              usersRepository = usersRepository,
              imageStorage = imageStorage,
          )
      viewModel =
          CreateEventViewModel(
              dataRepository,
              creator.uid,
              ioDispatcher = Dispatchers.Unconfined,
          )

      viewModel.requestDeleteImage()
      assertFalse(viewModel.uiState.value.showDeleteImageConfirmation)

      viewModel.setImageUrlForTesting(null)
      viewModel.confirmDeleteImage()
      viewModel.setImageUrlForTesting("")
      viewModel.confirmDeleteImage()

      assertTrue(imageStorage.deletedUrls.isEmpty())
    }
  }

  /**
   * Breaks if an image over 10 MB is accepted without the too large error, or an image without mime
   * type is not stored as a jpg.
   */
  @Test
  fun updateImageFileValidationAndExtensionFallback() {
    runBlocking {
      withMimeTypeMap {
        val largeData = ByteArray(11 * 1024 * 1024)
        val (resolver, uri) = createMockResolver(bytes = largeData)
        viewModel =
            CreateEventViewModel(
                dataRepository,
                creator.uid,
                ioDispatcher = Dispatchers.Unconfined,
            )
        viewModel.updateImage(uri, resolver, createTempTestDir())
        withTimeout(5_000.milliseconds) {
          while (viewModel.uiState.value.errorMsg == null) delay(10.milliseconds)
        }
        assertEquals(R.string.profile_picture_too_large, viewModel.uiState.value.errorMsg)
        assertNull(viewModel.uiState.value.imageUrl)
      }

      withMimeTypeMap(extension = null) {
        val imageStorage = RecordingImageStorage()
        dataRepository =
            DataRepositoryLocal(
                mockk(),
                eventsRepository = eventsRepository,
                usersRepository = usersRepository,
                imageStorage = imageStorage,
            )
        viewModel =
            CreateEventViewModel(
                dataRepository,
                creator.uid,
                ioDispatcher = Dispatchers.Unconfined,
            )
        val (resolver, uri) = createMockResolver(mimeType = null)
        viewModel.updateImage(uri, resolver, createTempTestDir())
        withTimeout(5_000.milliseconds) {
          while (viewModel.uiState.value.imageUrl == null) delay(10.milliseconds)
        }
        assertTrue(viewModel.uiState.value.imageUrl!!.endsWith(".jpg"))
      }
    }
  }

  /**
   * Breaks if a new image does not delete the one it replaces, or deletes it although the new
   * upload has the same URL.
   */
  @Test
  fun updateImageHandlesImageReplacement() {
    runBlocking {
      withMimeTypeMap {
        val imageStorage = RecordingImageStorage()
        dataRepository =
            DataRepositoryLocal(
                mockk(),
                eventsRepository = eventsRepository,
                usersRepository = usersRepository,
                imageStorage = imageStorage,
            )
        viewModel =
            CreateEventViewModel(
                dataRepository,
                creator.uid,
                ioDispatcher = Dispatchers.Unconfined,
            )
        val (resolver, uri) = createMockResolver()

        viewModel.updateImage(uri, resolver, createTempTestDir())
        withTimeout(5_000.milliseconds) {
          while (viewModel.uiState.value.imageUrl == null) delay(10.milliseconds)
        }
        val firstUrl = viewModel.uiState.value.imageUrl!!

        viewModel.updateImage(uri, resolver, createTempTestDir())
        withTimeout(5_000.milliseconds) {
          while (imageStorage.deletedUrls.isEmpty()) delay(10.milliseconds)
        }
        assertTrue(imageStorage.deletedUrls.contains(firstUrl))

        val sameStorage =
            object : ImageStorage {
              val deleted = mutableListOf<String>()

              override fun getNewUid() = "uid"

              override suspend fun upload(storedImage: StoredImage, subFolder: String) =
                  "https://example.com/same.png"

              override suspend fun delete(imageUrl: String) {
                deleted.add(imageUrl)
              }
            }
        dataRepository =
            DataRepositoryLocal(
                mockk(),
                eventsRepository = eventsRepository,
                usersRepository = usersRepository,
                imageStorage = sameStorage,
            )
        viewModel =
            CreateEventViewModel(
                dataRepository,
                creator.uid,
                ioDispatcher = Dispatchers.Unconfined,
            )
        viewModel.setImageUrlForTesting("https://example.com/same.png")
        viewModel.updateImage(uri, resolver, createTempTestDir())
        withTimeout(5_000.milliseconds) {
          while (viewModel.uiState.value.isSaving) delay(10.milliseconds)
        }
        assertTrue(sameStorage.deleted.isEmpty())
      }
    }
  }

  /**
   * Breaks if an image that cannot be read, or cannot be uploaded, does not show the image error.
   */
  @Test
  fun updateImageHandlesReadAndUploadExceptions() {
    runBlocking {
      withMimeTypeMap {
        val (failingResolver, failingUri) =
            createMockResolver(readException = RuntimeException("read error"))
        viewModel =
            CreateEventViewModel(
                dataRepository,
                creator.uid,
                ioDispatcher = Dispatchers.Unconfined,
            )
        viewModel.updateImage(failingUri, failingResolver, createTempTestDir())
        withTimeout(5_000.milliseconds) {
          while (viewModel.uiState.value.errorMsg == null) delay(10.milliseconds)
        }
        assertEquals(R.string.create_event_error_image_failed, viewModel.uiState.value.errorMsg)

        val imageStorage = RecordingImageStorage(uploadError = RuntimeException("upload error"))
        dataRepository =
            DataRepositoryLocal(
                mockk(),
                eventsRepository = eventsRepository,
                usersRepository = usersRepository,
                imageStorage = imageStorage,
            )
        viewModel =
            CreateEventViewModel(
                dataRepository,
                creator.uid,
                ioDispatcher = Dispatchers.Unconfined,
            )
        val (resolver, uri) = createMockResolver()
        viewModel.updateImage(uri, resolver, createTempTestDir())
        withTimeout(5_000.milliseconds) {
          while (viewModel.uiState.value.errorMsg == null) delay(10.milliseconds)
        }
        assertEquals(R.string.create_event_error_image_failed, viewModel.uiState.value.errorMsg)
      }
    }
  }

  /**
   * Breaks if a failed delete of the replaced image, or a failure once the new image is uploaded,
   * does not show the image error, or leaves the new upload in the storage.
   */
  @Test
  fun updateImageHandlesPostUploadErrors() {
    runBlocking {
      withMimeTypeMap {
        val imageStorage = RecordingImageStorage()
        dataRepository =
            DataRepositoryLocal(
                mockk(),
                eventsRepository = eventsRepository,
                usersRepository = usersRepository,
                imageStorage = imageStorage,
            )
        viewModel =
            CreateEventViewModel(
                dataRepository,
                creator.uid,
                ioDispatcher = Dispatchers.Unconfined,
            )
        val (resolver, uri) = createMockResolver()

        viewModel.updateImage(uri, resolver, createTempTestDir())
        withTimeout(5_000.milliseconds) {
          while (viewModel.uiState.value.imageUrl == null) delay(10.milliseconds)
        }
        imageStorage.deleteError = RuntimeException("delete error")
        viewModel.updateImage(uri, resolver, createTempTestDir())
        withTimeout(5_000.milliseconds) {
          while (viewModel.uiState.value.errorMsg == null) delay(10.milliseconds)
        }
        assertEquals(R.string.create_event_error_image_failed, viewModel.uiState.value.errorMsg)

        val cleanupStorage = RecordingImageStorage()
        dataRepository =
            DataRepositoryLocal(
                mockk(),
                eventsRepository = eventsRepository,
                usersRepository = usersRepository,
                imageStorage = cleanupStorage,
            )
        viewModel =
            CreateEventViewModel(
                dataRepository,
                creator.uid,
                ioDispatcher = Dispatchers.Unconfined,
            )
        val field =
            EventFormViewModel::class.java.getDeclaredField("_uiState").apply {
              isAccessible = true
            }
        @Suppress("UNCHECKED_CAST")
        val originalStateFlow = field.get(viewModel) as MutableStateFlow<CreateEventUIState>
        var updateCount = 0
        @Suppress("OPT_IN_USAGE")
        val failingStateFlow =
            object : MutableStateFlow<CreateEventUIState> by originalStateFlow {
              override fun compareAndSet(
                  expect: CreateEventUIState,
                  update: CreateEventUIState,
              ): Boolean {
                updateCount++
                if (updateCount == 2) throw RuntimeException("Simulated updateState failure")
                return originalStateFlow.compareAndSet(expect, update)
              }
            }
        field.set(viewModel, failingStateFlow)
        viewModel.updateImage(uri, resolver, createTempTestDir())
        withTimeout(5_000.milliseconds) {
          while (cleanupStorage.deletedUrls.isEmpty()) delay(10.milliseconds)
        }
        assertTrue(cleanupStorage.deletedUrls.isNotEmpty())
        assertEquals(R.string.create_event_error_image_failed, viewModel.uiState.value.errorMsg)

        val failingStorage2 =
            RecordingImageStorage().apply { deleteError = RuntimeException("cleanup fail") }
        dataRepository =
            DataRepositoryLocal(
                mockk(),
                eventsRepository = eventsRepository,
                usersRepository = usersRepository,
                imageStorage = failingStorage2,
            )
        viewModel =
            CreateEventViewModel(
                dataRepository,
                creator.uid,
                ioDispatcher = Dispatchers.Unconfined,
            )
        @Suppress("UNCHECKED_CAST")
        val stateFlow2 = field.get(viewModel) as MutableStateFlow<CreateEventUIState>
        var updateCount2 = 0
        @Suppress("OPT_IN_USAGE")
        val failingStateFlow2 =
            object : MutableStateFlow<CreateEventUIState> by stateFlow2 {
              override fun compareAndSet(
                  expect: CreateEventUIState,
                  update: CreateEventUIState,
              ): Boolean {
                updateCount2++
                if (updateCount2 == 2) throw RuntimeException("Simulated updateState failure")
                return stateFlow2.compareAndSet(expect, update)
              }
            }
        field.set(viewModel, failingStateFlow2)
        viewModel.updateImage(uri, resolver, createTempTestDir())
        withTimeout(5_000.milliseconds) {
          while (viewModel.uiState.value.errorMsg == null) delay(10.milliseconds)
        }
        assertEquals(R.string.create_event_error_image_failed, viewModel.uiState.value.errorMsg)
      }
    }
  }

  /**
   * Breaks if a cancellation while reading or uploading the image, or deleting the old one, is
   * shown as an image error.
   */
  @Test
  fun updateImagePropagatesCancellationExceptions() {
    runBlocking {
      withMimeTypeMap {
        val (readCancelResolver, readCancelUri) =
            createMockResolver(readException = CancellationException("cancelled"))
        viewModel =
            CreateEventViewModel(
                dataRepository,
                creator.uid,
                ioDispatcher = Dispatchers.Unconfined,
            )
        viewModel.updateImage(readCancelUri, readCancelResolver, createTempTestDir())
        assertNull(viewModel.uiState.value.errorMsg)

        val cancelUploadStorage =
            RecordingImageStorage(uploadError = CancellationException("cancelled"))
        dataRepository =
            DataRepositoryLocal(
                mockk(),
                eventsRepository = eventsRepository,
                usersRepository = usersRepository,
                imageStorage = cancelUploadStorage,
            )
        viewModel =
            CreateEventViewModel(
                dataRepository,
                creator.uid,
                ioDispatcher = Dispatchers.Unconfined,
            )
        val (resolver, uri) = createMockResolver()
        viewModel.updateImage(uri, resolver, createTempTestDir())
        assertNull(viewModel.uiState.value.errorMsg)

        val cancelDeleteStorage = RecordingImageStorage()
        dataRepository =
            DataRepositoryLocal(
                mockk(),
                eventsRepository = eventsRepository,
                usersRepository = usersRepository,
                imageStorage = cancelDeleteStorage,
            )
        viewModel =
            CreateEventViewModel(
                dataRepository,
                creator.uid,
                ioDispatcher = Dispatchers.Unconfined,
            )
        viewModel.updateImage(uri, resolver, createTempTestDir())
        withTimeout(5_000.milliseconds) {
          while (viewModel.uiState.value.imageUrl == null) delay(10.milliseconds)
        }
        cancelDeleteStorage.deleteError = CancellationException("cancel delete")
        viewModel.updateImage(uri, resolver, createTempTestDir())
        assertNull(viewModel.uiState.value.errorMsg)
      }
    }
  }

  /**
   * Breaks if the create form sets no time limit on the image upload, so an upload that never ends
   * keeps the form locked, or reports it as a failed creation of the event.
   */
  @Test
  fun imageUploadGivesUpAfterItsTimeLimit() {
    runBlocking {
      withMimeTypeMap {
        val (resolver, uri) = createMockResolver()
        val repo = repositoryWithPendingUpload(CompletableDeferred())
        viewModel =
            CreateEventViewModel(
                repo,
                creator.uid,
                imageUploadTimeoutMs = 10,
                ioDispatcher = Dispatchers.Unconfined,
            )
        viewModel.updateImage(uri, resolver, createTempTestDir())
        withTimeout(5_000.milliseconds) {
          while (viewModel.uiState.value.isSaving) delay(10.milliseconds)
        }
        assertNull(viewModel.uiState.value.imageUrl)
        assertEquals(R.string.create_event_error_image_failed, viewModel.uiState.value.errorMsg)
      }
    }
  }

  /**
   * Breaks if choosing a second image while the first one uploads replaces the URL of the first, or
   * Back is ignored, leaves without asking or cannot be confirmed while an image uploads.
   */
  @Test
  fun whileAnImageUploads_aSecondPickIsIgnoredAndBackAsksToDiscard() {
    runBlocking {
      withMimeTypeMap {
        val (resolver, uri) = createMockResolver()
        val deferredUpload = CompletableDeferred<String>()
        val repo = repositoryWithPendingUpload(deferredUpload)
        viewModel = CreateEventViewModel(repo, creator.uid, ioDispatcher = Dispatchers.Unconfined)
        viewModel.updateImage(uri, resolver, createTempTestDir())
        assertTrue(viewModel.uiState.value.isSaving)

        viewModel.requestDiscard()
        assertTrue(viewModel.uiState.value.showDiscardConfirmation)
        assertFalse(viewModel.uiState.value.isDiscarded)
        viewModel.confirmDiscard()
        assertTrue(viewModel.uiState.value.isDiscarded)

        viewModel.updateImage(uri, resolver, createTempTestDir())
        deferredUpload.complete("https://example.com/image.jpg")
        withTimeout(5_000.milliseconds) {
          while (viewModel.uiState.value.isSaving) delay(10.milliseconds)
        }
        assertEquals("https://example.com/image.jpg", viewModel.uiState.value.imageUrl)
      }
    }
  }

  /** A repository whose image upload waits for [pendingUpload], to hold it or never let it end. */
  private fun repositoryWithPendingUpload(pendingUpload: CompletableDeferred<String>) =
      DataRepositoryLocal(
          authRepository = mockk(),
          eventsRepository = eventsRepository,
          usersRepository = usersRepository,
          imageStorage =
              object : ImageStorage {
                override fun getNewUid(): String = "id"

                override suspend fun upload(storedImage: StoredImage, subFolder: String): String =
                    pendingUpload.await()

                override suspend fun delete(imageUrl: String) {}
              },
      )

  private fun fillFormAndCreateEvent(
      eventsRepository: EventsRepository,
      usersRepository: UsersRepository,
  ) {
    dataRepository =
        DataRepositoryLocal(
            mockk(),
            eventsRepository = eventsRepository,
            usersRepository = usersRepository,
        )
    viewModel = CreateEventViewModel(dataRepository, creator.uid)
    fillRequiredFields()
    viewModel.createEvent()
  }

  private suspend fun testCancellationException(
      eventsRepository: EventsRepository,
      usersRepository: UsersRepository,
  ) {
    fillFormAndCreateEvent(eventsRepository, usersRepository)
    delay(10.milliseconds)
    assertNull(viewModel.uiState.value.errorMsg)
    assertTrue(eventsRepository.getAllEvents().isEmpty())
  }

  private suspend fun testNonCancellationException(
      eventsRepository: EventsRepository,
      usersRepository: UsersRepository,
  ) {
    fillFormAndCreateEvent(eventsRepository, usersRepository)
    withTimeout(5_000.milliseconds) {
      while (viewModel.uiState.value.errorMsg == null) delay(10.milliseconds)
    }
    assertNotNull(viewModel.uiState.value.errorMsg)
    assertFalse(viewModel.uiState.value.isSaving)
  }

  private fun fillRequiredFields() {
    viewModel.updateName("Summer festival")
    viewModel.updateRange(DateTimeRange(startDate = startDate, endDate = endDate))
  }

  private fun fillAllFields() {
    viewModel.updateName("Summer festival")
    viewModel.updateRange(
        DateTimeRange(
            startDate = startDate,
            endDate = endDate,
            startTime = startTime,
            endTime = endTime,
        )
    )
    viewModel.updateLocation("Main square")
    viewModel.updateNotes("Bring the stage equipment")
  }

  /**
   * Waits until the save is over. The event reaches the repository before the state is updated, so
   * checking the repository first can read the state in between.
   */
  private suspend fun waitForCreatedEventId() {
    withTimeout(5_000.milliseconds) {
      while (viewModel.uiState.value.createdEventId == null) delay(10.milliseconds)
    }
  }

  private inline fun <T> withMimeTypeMap(extension: String? = "png", block: () -> T): T {
    val mimeTypeMap = mockk<MimeTypeMap>()
    mockkStatic(MimeTypeMap::class)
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
    uploadedImages += storedImage to subFolder
    return "https://example.com/${subFolder}/${storedImage.file.name}"
  }

  override suspend fun delete(imageUrl: String) {
    deleteError?.let { throw it }
    deletedUrls += imageUrl
  }
}
