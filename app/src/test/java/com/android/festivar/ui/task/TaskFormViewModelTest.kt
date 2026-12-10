// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.task

import com.android.festivar.model.map.Location
import com.android.festivar.model.map.LocationRepository
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.model.task.Priority
import com.android.festivar.ui.components.datetime.DateTimeRange
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Tests of [TaskFormViewModel], through a subclass that only holds the form. */
@OptIn(ExperimentalCoroutinesApi::class)
class TaskFormViewModelTest {
  private val state = MutableStateFlow(TaskFormState())
  private val vidy = Location("Parc de Vidy, Lausanne", GeoPosition(46.5137, 6.6012))

  // The searches wait before asking, on a scope that never runs them: no test here needs places.
  private val repository =
      object : LocationRepository {
        override suspend fun search(query: String) = emptyList<Location>()
      }

  private inner class FormOnlyViewModel : TaskFormViewModel(repository) {
    override fun edit(change: (TaskFormState) -> TaskFormState) = state.update(change)

    fun storedPlace(location: Location) = seedLocation(location)
  }

  // viewModelScope runs on Main. The searches wait before asking, on a dispatcher that is never
  // advanced: no test here needs places.
  private val editing by lazy { FormOnlyViewModel() }

  @Before fun setMain() = Dispatchers.setMain(StandardTestDispatcher())

  @After fun resetMain() = Dispatchers.resetMain()

  // Breaks if the title setter does not mark the title as edited, so a blank title shows no error.
  @Test
  fun theTitleSetterMarksTheTitleAsEdited() {
    editing.updateTitle("Run power to stage")

    assertEquals("Run power to stage", state.value.title)
    assertTrue(state.value.titleEdited)
  }

  // Breaks if decrementing goes below MIN_MAX_ASSIGN.
  @Test
  fun decrementStopsAtTheMinimum() {
    editing.incrementMaxAssign()
    repeat(3) { editing.decrementMaxAssign() }

    assertEquals(MIN_MAX_ASSIGN, state.value.maxAssign)
  }

  // Breaks if incrementing goes above MAX_MAX_ASSIGN: with no limit the number ends up wrapping to
  // a negative one, which Task refuses.
  @Test
  fun incrementStopsAtTheMaximum() {
    editing.updateMaxAssign(MAX_MAX_ASSIGN.toString())
    repeat(3) { editing.incrementMaxAssign() }

    assertEquals(MAX_MAX_ASSIGN, state.value.maxAssign)
  }

  // Breaks if an empty field, or a typed number below the minimum, above the maximum or too large
  // for an Int, keeps the number of before or is taken as it is: the form must hold NO_PEOPLE,
  // which it reports as an error.
  @Test
  fun aTypedNumberOutOfRangeLeavesNoPeople() {
    listOf("0", (MAX_MAX_ASSIGN + 1).toString(), Int.MAX_VALUE.toString(), "99999999999", "")
        .forEach { typed ->
          editing.updateMaxAssign("12")

          editing.updateMaxAssign(typed)

          assertEquals("after typing '$typed'", NO_PEOPLE, state.value.maxAssign)
        }
  }

  // Breaks if plus on an emptied field does not give the fewest people a task can need.
  @Test
  fun incrementFromNoPeopleGivesTheMinimum() {
    editing.updateMaxAssign("")

    editing.incrementMaxAssign()

    assertEquals(MIN_MAX_ASSIGN, state.value.maxAssign)
  }

  private val day = LocalDate.of(2026, 10, 17)
  private val nine = LocalTime.of(9, 0)

  // Applies one setter and checks that only the expected fields changed.
  private fun assertOnly(
      expected: (TaskFormState) -> TaskFormState,
      setter: () -> Unit,
  ) {
    val before = state.value
    setter()
    assertEquals(expected(before), state.value)
  }

  // Breaks if updateDescription writes another field or drops the text.
  @Test
  fun updateDescriptionChangesOnlyTheDescription() =
      assertOnly({ it.copy(description = "Blue crate") }) {
        editing.updateDescription("Blue crate")
      }

  // Breaks if updateLocation writes another field or drops the text.
  @Test
  fun updateLocationChangesOnlyTheLocation() =
      assertOnly({ it.copy(query = "Stage") }) { editing.updateLocation("Stage") }

  /** Breaks if the chosen place does not reach the state, with its name as the text. */
  @Test
  fun selectLocationSetsTheTextAndThePlace() =
      assertOnly({ it.copy(query = vidy.name, selectedPlace = vidy) }) {
        editing.selectLocation(vidy)
      }

  /** Breaks if typing over a chosen place keeps its position. */
  @Test
  fun typingForgetsThePlace() {
    editing.selectLocation(vidy)

    assertOnly({ it.copy(query = "Parc", selectedPlace = null) }) { editing.updateLocation("Parc") }
  }

  /** Breaks if leaving the field keeps a typed text that names no chosen place. */
  @Test
  fun leavingTheLocationBlanksATextWithoutPlace() {
    editing.updateLocation("Vid")

    editing.onLocationFocusLost()

    assertEquals("", state.value.query)
    assertNull(state.value.selectedPlace)
  }

  /** Breaks if the stored place is not restored when its name is typed back. */
  @Test
  fun typingTheStoredNameBackRestoresItsPlace() {
    editing.storedPlace(vidy)
    editing.updateLocation("Parc")

    editing.updateLocation(vidy.name)

    assertEquals(vidy, state.value.selectedPlace)
  }

  // Breaks if updatePriority writes another field or ignores the priority.
  @Test
  fun updatePriorityChangesOnlyThePriority() =
      assertOnly({ it.copy(priority = Priority.HIGH) }) { editing.updatePriority(Priority.HIGH) }

  // Breaks if incrementMaxAssign adds more than one or touches another field.
  @Test
  fun incrementMaxAssignAddsOneAndChangesNothingElse() =
      assertOnly({ it.copy(maxAssign = MIN_MAX_ASSIGN + 1) }) { editing.incrementMaxAssign() }

  // Breaks if typed digits are not parsed as the new number, or another field changes.
  @Test
  fun updateMaxAssignChangesOnlyTheMaximum() =
      assertOnly({ it.copy(maxAssign = 12) }) { editing.updateMaxAssign("12") }

  // Breaks if updateEstimatedMinutes keeps a non digit or more than MAX_ESTIMATED_DIGITS digits,
  // so the number no longer fits in an Int.
  @Test
  fun updateEstimatedMinutesKeepsOnlyDigitsUpToTheLimit() {
    assertOnly({ it.copy(estimatedMinutes = "60") }) { editing.updateEstimatedMinutes("6x0") }

    val tooLong = "1".repeat(MAX_ESTIMATED_DIGITS + 3)
    assertOnly({ it.copy(estimatedMinutes = "1".repeat(MAX_ESTIMATED_DIGITS)) }) {
      editing.updateEstimatedMinutes(tooLong)
    }
  }

  /** Breaks if updateRange writes another field than the range, or keeps part of the old range. */
  @Test
  fun updateRangeChangesOnlyTheRange() {
    val range = DateTimeRange(day, nine, day.plusDays(1), nine.plusHours(2))

    assertOnly({ it.copy(range = range) }) { editing.updateRange(range) }

    assertOnly({ it.copy(range = DateTimeRange()) }) { editing.updateRange(DateTimeRange()) }
  }
}
