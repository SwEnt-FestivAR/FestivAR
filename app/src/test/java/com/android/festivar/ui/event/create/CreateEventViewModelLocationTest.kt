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
 * Tests of how [CreateEventViewModel] wires the location to the shared location search and saves
 * the place chosen. The rules of the search itself are tested in `FormLocationSearchTest`.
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
    return eventsRepository.getEventsForUser(creator.uid).single()
  }

  /** Breaks if typing in the location does not search places for the typed text. */
  @Test
  fun typingTheLocation_suggestsPlaces() = test {
    viewModel.updateLocation("vidy")
    advanceUntilIdle()

    assertEquals(listOf("vidy"), queries)
    assertEquals(
        LocationSearchState.Results(listOf(vidy, epfl)),
        viewModel.locationSuggestions.value,
    )
    assertEquals("vidy", viewModel.uiState.value.query)
  }

  /** Breaks if choosing a place does not put its name in the location and close the list. */
  @Test
  fun choosingAPlace_fillsTheLocationAndClosesTheList() = test {
    viewModel.updateLocation("vidy")
    advanceUntilIdle()

    viewModel.selectLocation(vidy)

    assertEquals(vidy.name, viewModel.uiState.value.query)
    assertEquals(LocationSearchState.Idle, viewModel.locationSuggestions.value)
  }

  /** Breaks if the event does not keep the name and the position of the chosen place. */
  @Test
  fun chosenPlace_isSavedWithItsPosition() = test {
    viewModel.updateLocation("vidy")
    advanceUntilIdle()
    viewModel.selectLocation(vidy)

    assertEquals(vidy, createAndWait().location)
  }

  /** Breaks if a location typed but not chosen from the list is saved as a place. */
  @Test
  fun typedLocation_isSavedWithoutLocation() = test {
    viewModel.updateLocation("Somewhere")
    advanceUntilIdle()

    assertNull(createAndWait().location)
  }

  /** Breaks if editing the text after choosing a place still saves the place that was chosen. */
  @Test
  fun editingAfterChoosing_savesNoLocation() = test {
    viewModel.updateLocation("vidy")
    advanceUntilIdle()
    viewModel.selectLocation(vidy)
    viewModel.updateLocation(vidy.name + " parking")
    advanceUntilIdle()

    assertNull(createAndWait().location)
  }

  /** Breaks if an event cannot be created without any location. */
  @Test
  fun noLocation_stillCreatesTheEvent() = test {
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

    failing.selectLocation(vidy)

    assertNull(failing.uiState.value.errorMsg)
  }

  /** Breaks if typing in the location leaves the "save failed" message under the button. */
  @Test
  fun typingTheLocation_clearsTheSaveError() = test {
    val failing = viewModelWithFailingSave()
    advanceUntilIdle()
    assertEquals(R.string.create_event_error_save_failed, failing.uiState.value.errorMsg)

    failing.updateLocation("vidy")

    assertNull(failing.uiState.value.errorMsg)
  }

  /** Breaks if a location text that names no chosen place survives the loss of the focus. */
  @Test
  fun focusLost_blanksALocationWithoutAChosenPlace() = test {
    viewModel.updateLocation("vidy")
    advanceUntilIdle()

    viewModel.onLocationFocusLost()

    assertEquals("", viewModel.uiState.value.query)
    assertEquals(LocationSearchState.Idle, viewModel.locationSuggestions.value)
    assertNull(createAndWait().location)
  }

  /** Breaks if the loss of the focus forgets the place the user chose. */
  @Test
  fun focusLost_keepsTheChosenPlace() = test {
    viewModel.updateLocation("vidy")
    advanceUntilIdle()
    viewModel.selectLocation(vidy)

    viewModel.onLocationFocusLost()

    assertEquals(vidy.name, viewModel.uiState.value.query)
    assertEquals(vidy, createAndWait().location)
  }
}
