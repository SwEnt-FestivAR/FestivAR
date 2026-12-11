// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.ar

import com.android.festivar.model.ar.ArAvailability
import com.android.festivar.model.ar.ArSupport
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** The role check of the way into AR: only a member whose role has CAN_SEE_AR gets in. */
@OptIn(ExperimentalCoroutinesApi::class)
class ArEntryRoleViewModelTest {

  @Before
  fun setUp() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private val supported = ArSupport { ArAvailability.SUPPORTED }

  /** A repository whose reads fail while [failing] is true, and read [events] otherwise. */
  private class FlakyEvents(val events: EventsRepositoryLocal, var failing: Boolean) :
      EventsRepository by events {
    override suspend fun getEvent(eventId: String): Event {
      check(!failing) { "offline" }
      return events.getEvent(eventId)
    }
  }

  /**
   * Breaks if a visitor gets into AR, or is first shown a step of the way in (the install of the AR
   * services, the camera, a phone without AR) that only a member allowed in should see.
   */
  @Test
  fun aVisitorIsRefusedWhateverThePhone() {
    for (availability in ArAvailability.entries) {
      val vm = arEntry(ArSupport { availability }, Role.VISITOR)
      vm.onCameraChecked(granted = true)

      assertEquals("$availability", ArEntryUiState.Refused, vm.uiState.value)
    }
  }

  /** Breaks if a staff member or any higher role is kept out of AR. */
  @Test
  fun staffAndEveryHigherRoleGetIn() {
    for (role in Role.entries.filter { it != Role.VISITOR && it != Role.OWNER }) {
      val vm = arEntry(supported, role)
      vm.onCameraChecked(granted = true)

      assertEquals("$role", ArEntryUiState.Ready, vm.uiState.value)
    }
  }

  /**
   * Breaks if a signed-in user who is not a member of the event gets into AR, or if the check
   * throws for them instead of refusing them.
   */
  @Test
  fun aUserWhoIsNotAMemberIsRefused() {
    val vm = arEntry(supported, role = null)
    vm.onCameraChecked(granted = true)

    assertEquals(ArEntryUiState.Refused, vm.uiState.value)
  }

  /** Breaks if the AR view of an event that exists no more is opened, or offers a retry. */
  @Test
  fun anEventThatIsGoneIsRefused() {
    val vm = arEntry(supported, EventsRepositoryLocal())
    vm.onCameraChecked(granted = true)

    assertEquals(ArEntryUiState.Refused, vm.uiState.value)
  }

  /**
   * Breaks if the AR view starts before the role is known: a visitor would see it until the read
   * answers.
   */
  @Test
  fun theStateIsCheckingUntilTheRoleIsKnown() {
    val gate = CompletableDeferred<Unit>()
    val local = EventsRepositoryLocal(listOf(arEvent(Role.STAFF)))
    val events =
        object : EventsRepository by local {
          override suspend fun getEvent(eventId: String): Event {
            gate.await()
            return local.getEvent(eventId)
          }
        }
    val vm = arEntry(supported, events)
    vm.onCameraChecked(granted = true)

    assertEquals(ArEntryUiState.Checking, vm.uiState.value)

    gate.complete(Unit)
    assertEquals(ArEntryUiState.Ready, vm.uiState.value)
  }

  /**
   * Breaks if a role that could not be read lets the user in, leaves the screen loading for good,
   * or cannot be read again with "Try again".
   */
  @Test
  fun aRoleThatCannotBeReadOffersARetry() {
    val events = FlakyEvents(EventsRepositoryLocal(listOf(arEvent(Role.STAFF))), failing = true)
    val vm = arEntry(supported, events)
    vm.onCameraChecked(granted = true)

    assertEquals(ArEntryUiState.Unavailable(canRetry = true), vm.uiState.value)

    events.failing = false
    vm.retry()

    assertEquals(ArEntryUiState.Ready, vm.uiState.value)
  }

  /**
   * Breaks if a role lowered to visitor while the AR view is open is not found when it is read
   * again, so that the AR view stays.
   */
  @Test
  fun aRoleLoweredMeanwhileIsRefusedAtTheNextCheck() {
    val events = EventsRepositoryLocal(listOf(arEvent(Role.STAFF)))
    val vm = arEntry(supported, events)
    vm.onCameraChecked(granted = true)
    assertEquals(ArEntryUiState.Ready, vm.uiState.value)

    runBlocking { events.editEvent(AR_EVENT, arEvent(Role.VISITOR)) }
    vm.checkRole()

    assertEquals(ArEntryUiState.Refused, vm.uiState.value)
  }

  /**
   * Breaks if a read that fails once the user is in closes the AR view they are using, for instance
   * when the phone goes offline for a moment.
   */
  @Test
  fun aFailedReadKeepsAnAllowedUserIn() {
    val events = FlakyEvents(EventsRepositoryLocal(listOf(arEvent(Role.STAFF))), failing = false)
    val vm = arEntry(supported, events)
    vm.onCameraChecked(granted = true)

    events.failing = true
    vm.checkRole()

    assertEquals(ArEntryUiState.Ready, vm.uiState.value)
  }
}
