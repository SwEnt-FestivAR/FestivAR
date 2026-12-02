// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event.create

import com.android.festivar.R
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.LocationRepository
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepositoryLocal
import com.android.festivar.ui.components.datetime.DateTimeRange
import com.android.festivar.ui.components.map.LocationSearchState
import io.mockk.mockk
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/**
 * Tests of how [CreateEventViewModel] wires the venue to the shared venue search and saves the place
 * chosen. The rules of the search itself are tested in `FormLocationSearchTest`.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CreateEventViewModelLocationTest {
  private val creator = User(uid = "creator-123", name = "Alice", surname = "Wonderland")
  private val vidy = Location("Parc de Vidy, Lausanne", GeoPosition(46.5137, 6.6012))
  private val epfl = Location("EPFL, Ecublens", GeoPosition(46.5222, 6.5662))

  private val queries = mutableListOf<String>()
  private val places = LocationRepository { query ->
    queries += query
    listOf(vidy, epfl)
  }
  private lateinit var eventsRepository: EventsRepositoryLocal
  private lateinit var viewModel: CreateEventViewModel
  private val scheduler = TestCoroutineScheduler()

  @Before
  fun setUp() {
    Dispatchers.setMain(UnconfinedTestDispatcher(scheduler))
    eventsRepository = EventsRepositoryLocal()
    viewModel = newViewModel(places).apply { fillValidForm() }
  }

  private fun CreateEventViewModel.fillValidForm() {
    updateName("Summer festival")
    updateRange(
        DateTimeRange(
            startDate = LocalDate.of(2030, 6, 1),
            endDate = LocalDate.of(2030, 6, 2),
        )
    )
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private fun newViewModel(
      repository: LocationRepository,
      events: EventsRepository = eventsRepository,
  ) =
      CreateEventViewModel(
          DataRepositoryLocal(
              authRepository = mockk(),
              eventsRepository = events,
              usersRepository = UsersRepositoryLocal(listOf(creator)),
          ),
          creator.uid,
          locationRepository = repository,
          ioDispatcher = UnconfinedTestDispatcher(scheduler),
      )

  private fun test(body: suspend TestScope.() -> Unit) = runTest(scheduler) { body() }

  private suspend fun TestScope.createAndWait(): Event {
    viewModel.createEvent()
    advanceUntilIdle()
    return eventsRepository.getAllEvents().single()
  }

  /** Breaks if typing in the venue does not search places for the typed text. */
  @Test
  fun typingTheVenue_suggestsPlaces() = test {
    viewModel.changeVenue("vidy")
    advanceUntilIdle()

    assertEquals(listOf("vidy"), queries)
    assertEquals(LocationSearchState.Results(listOf(vidy, epfl)), viewModel.venueSuggestions.value)
    assertEquals("vidy", viewModel.uiState.value.venue)
  }

  /** Breaks if choosing a place does not put its name in the venue and close the list. */
  @Test
  fun choosingAPlace_fillsTheVenueAndClosesTheList() = test {
    viewModel.changeVenue("vidy")
    advanceUntilIdle()

    viewModel.selectVenue(vidy)

    assertEquals(vidy.name, viewModel.uiState.value.venue)
    assertEquals(LocationSearchState.Idle, viewModel.venueSuggestions.value)
  }

  /** Breaks if the event does not keep the name and the position of the chosen place. */
  @Test
  fun chosenPlace_isSavedWithItsPosition() = test {
    viewModel.changeVenue("vidy")
    advanceUntilIdle()
    viewModel.selectVenue(vidy)

    assertEquals(vidy, createAndWait().location)
  }

  /** Breaks if a venue typed but not chosen from the list is saved as a place. */
  @Test
  fun typedVenue_isSavedWithoutLocation() = test {
    viewModel.changeVenue("Somewhere")
    advanceUntilIdle()

    assertNull(createAndWait().location)
  }

  /** Breaks if editing the text after choosing a place still saves the place that was chosen. */
  @Test
  fun editingAfterChoosing_savesNoLocation() = test {
    viewModel.changeVenue("vidy")
    advanceUntilIdle()
    viewModel.selectVenue(vidy)
    viewModel.changeVenue(vidy.name + " parking")
    advanceUntilIdle()

    assertNull(createAndWait().location)
  }

  /** Breaks if an event cannot be created without any venue. */
  @Test
  fun noVenue_stillCreatesTheEvent() = test {
    val event = createAndWait()

    assertNull(event.location)
    assertNotNull(viewModel.uiState.value.createdEventId)
  }

  private fun viewModelWithFailingSave(): CreateEventViewModel {
    val failing =
        object : EventsRepository by EventsRepositoryLocal() {
          override suspend fun addEvent(event: Event) {
            error("offline")
          }
        }
    return newViewModel(places, events = failing).apply {
      fillValidForm()
      createEvent()
    }
  }

  /** Breaks if choosing a place leaves the "save failed" message under the button. */
  @Test
  fun choosingAPlace_clearsTheSaveError() = test {
    val failing = viewModelWithFailingSave()
    advanceUntilIdle()
    assertEquals(R.string.create_event_error_save_failed, failing.uiState.value.errorMsg)

    failing.selectVenue(vidy)

    assertNull(failing.uiState.value.errorMsg)
  }

  /** Breaks if typing in the venue leaves the "save failed" message under the button. */
  @Test
  fun typingTheVenue_clearsTheSaveError() = test {
    val failing = viewModelWithFailingSave()
    advanceUntilIdle()
    assertEquals(R.string.create_event_error_save_failed, failing.uiState.value.errorMsg)

    failing.changeVenue("vidy")

    assertNull(failing.uiState.value.errorMsg)
  }

  /** Breaks if a venue text that names no chosen place survives the loss of the focus. */
  @Test
  fun focusLost_blanksAVenueWithoutAChosenPlace() = test {
    viewModel.changeVenue("vidy")
    advanceUntilIdle()

    viewModel.onVenueFocusLost()

    assertEquals("", viewModel.uiState.value.venue)
    assertEquals(LocationSearchState.Idle, viewModel.venueSuggestions.value)
    assertNull(createAndWait().location)
  }

  /** Breaks if the loss of the focus forgets the place the user chose. */
  @Test
  fun focusLost_keepsTheChosenPlace() = test {
    viewModel.changeVenue("vidy")
    advanceUntilIdle()
    viewModel.selectVenue(vidy)

    viewModel.onVenueFocusLost()

    assertEquals(vidy.name, viewModel.uiState.value.venue)
    assertEquals(vidy, createAndWait().location)
  }
}
