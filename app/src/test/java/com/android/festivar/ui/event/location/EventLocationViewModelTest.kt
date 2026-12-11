// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event.location

import com.android.festivar.R
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.EPFL_LOCATION
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.model.user.User
import java.time.ZonedDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * An [EventsRepositoryLocal] which counts the reads and writes and can make a read or a write fail
 * or hang.
 */
private class ScriptedEvents(val local: EventsRepositoryLocal) : EventsRepository by local {
  var reads = 0
  var edits = 0

  /** Thrown by [getEvent] when not null. */
  var readFailure: Exception? = null

  /** While not null, [getEvent] waits on it. */
  var readGate: CompletableDeferred<Unit>? = null

  /** Thrown by [editEvent] when not null, after storing only if [landsFirst]. */
  var editFailure: Exception? = null

  /** While not null, [editEvent] waits on it. */
  var editGate: CompletableDeferred<Unit>? = null

  var landsFirst = false

  override suspend fun getEvent(eventId: String): Event {
    reads++
    readGate?.await()
    readFailure?.let { throw it }
    return local.getEvent(eventId)
  }

  override suspend fun editEvent(eventId: String, newValue: Event) {
    edits++
    if (landsFirst) local.editEvent(eventId, newValue)
    editFailure?.let { throw it }
    editGate?.await()
    if (!landsFirst) local.editEvent(eventId, newValue)
  }
}

@OptIn(ExperimentalCoroutinesApi::class)
class EventLocationViewModelTest {
  private val dispatcher = StandardTestDispatcher()
  private val tapped = GeoPosition(46.52, 6.56)
  private val start = ZonedDateTime.now().plusDays(1)
  private val seeded =
      Event(
          eventId = "event-1",
          ownerId = "owner",
          title = "Summer festival",
          members = listOf("owner", "manager", "lead").map { User(uid = it) },
          roles =
              mapOf(
                  "owner" to Role.OWNER,
                  "manager" to Role.STAFF_MANAGER,
                  "lead" to Role.TEAM_LEAD,
              ),
          location = Location("Vidy", GeoPosition(46.51, 6.59)),
          startDate = start,
          endDate = start.plusDays(1),
      )
  private val local = EventsRepositoryLocal(listOf(seeded))
  private val events = ScriptedEvents(local)

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private fun viewModel(userId: String = "manager") =
      EventLocationViewModel(
          "event-1",
          userId,
          DataRepositoryLocal(FakeAuthRepository(), eventsRepository = events),
      )

  private fun TestScope.loaded(userId: String = "manager"): EventLocationViewModel {
    val viewModel = viewModel(userId)
    viewModel.load()
    advanceUntilIdle()
    return viewModel
  }

  /** A loaded ViewModel with the pin on [tapped], named with spaces around "Stage". */
  private fun TestScope.chosen(userId: String = "manager"): EventLocationViewModel {
    val viewModel = loaded(userId)
    viewModel.placeAt(tapped)
    viewModel.rename("  Stage ")
    return viewModel
  }

  private fun stored(): Event = runBlocking { local.getEvent("event-1") }

  private fun editStored(change: (Event) -> Event) = runBlocking {
    local.editEvent("event-1", change(stored()))
  }

  private fun assertSaveError(viewModel: EventLocationViewModel) {
    assertEquals(R.string.event_location_save_failed, viewModel.uiState.value.errorMsg)
    assertFalse(viewModel.uiState.value.isSaving)
    assertFalse(viewModel.uiState.value.isSaved)
  }

  /** Breaks if the map does not start on EPFL, even for an event which already has a place. */
  @Test
  fun load_startsTheMapOnEpfl() = runTest {
    val viewModel = loaded()

    assertEquals(EPFL_LOCATION, viewModel.uiState.value.cameraCenter)
    assertFalse(viewModel.uiState.value.isLoading)
  }

  /** Breaks if a member without CAN_EDIT_EVENT gets the map, or the load never ends. */
  @Test
  fun load_withoutPermission_asksToLeave() = runTest {
    val viewModel = loaded("lead")

    assertFalse(viewModel.uiState.value.canEdit)
    assertFalse(viewModel.uiState.value.isLoading)
    assertNull(viewModel.uiState.value.cameraCenter)
  }

  /** Breaks if a user who is not a member crashes the load instead of leaving. */
  @Test
  fun load_whenNotAMember_asksToLeave() = runTest {
    val viewModel = loaded("stranger")

    assertFalse(viewModel.uiState.value.canEdit)
  }

  /** Breaks if a failed load stays loading, or cannot be run again. */
  @Test
  fun load_afterAFailure_canBeRetried() = runTest {
    events.readFailure = IllegalStateException("offline")
    val viewModel = loaded()
    assertFalse(viewModel.uiState.value.isLoading)
    assertNull(viewModel.uiState.value.cameraCenter)

    events.readFailure = null
    viewModel.load()
    advanceUntilIdle()

    assertEquals(EPFL_LOCATION, viewModel.uiState.value.cameraCenter)
  }

  /** Breaks if a resume reads the event again while it loads or once it is loaded. */
  @Test
  fun load_whileLoadingOrLoaded_doesNotReadAgain() = runTest {
    val gate = CompletableDeferred<Unit>()
    events.readGate = gate
    val viewModel = viewModel()
    viewModel.load()
    runCurrent()
    viewModel.load()
    gate.complete(Unit)
    advanceUntilIdle()

    viewModel.load()
    advanceUntilIdle()

    assertEquals(1, events.reads)
  }

  /** Breaks if a cancelled load is handled as a failed one. */
  @Test
  fun load_whenCancelled_isNotHandledAsAFailure() = runTest {
    events.readFailure = CancellationException("left")
    val viewModel = loaded()

    assertTrue(viewModel.uiState.value.isLoading)
  }

  /** Breaks if the place can be saved without a pin or with a blank name. */
  @Test
  fun save_needsAPinAndAName() = runTest {
    val viewModel = loaded()
    viewModel.rename("Stage")
    viewModel.save()
    assertFalse(viewModel.uiState.value.canSave)

    viewModel.placeAt(tapped)
    assertTrue(viewModel.uiState.value.canSave)

    viewModel.rename("   ")
    assertFalse(viewModel.uiState.value.canSave)
    viewModel.save()
    advanceUntilIdle()
    assertEquals(0, events.edits)
  }

  /** Breaks if a member who cannot edit the event can still save a place for it. */
  @Test
  fun save_whenLoadedWithoutPermission_writesNothing() = runTest {
    val viewModel = chosen("lead")
    assertFalse(viewModel.uiState.value.canSave)

    viewModel.save()
    advanceUntilIdle()

    assertEquals(0, events.edits)
  }

  /** Breaks if saving does not store the trimmed name and the pin, or changes anything else. */
  @Test
  fun save_storesTheLocationOnTheLatestEvent() = runTest {
    val viewModel = chosen()
    // Someone else renames the event after the screen loaded it.
    editStored { it.copy(title = "Winter festival") }

    viewModel.save()
    advanceUntilIdle()

    assertEquals(
        seeded.copy(title = "Winter festival", location = Location("Stage", tapped)),
        stored(),
    )
    assertTrue(viewModel.uiState.value.isSaved)
    assertFalse(viewModel.uiState.value.isSaving)
  }

  /** Breaks if a second tap writes twice, or the place can change while it is being saved. */
  @Test
  fun save_whileSaving_ignoresTapsAndTyping() = runTest {
    val gate = CompletableDeferred<Unit>()
    events.editGate = gate
    val viewModel = chosen()
    viewModel.save()
    runCurrent()

    viewModel.save()
    viewModel.placeAt(EPFL_LOCATION)
    viewModel.rename("Other")
    runCurrent()

    assertTrue(viewModel.uiState.value.isSaving)
    assertEquals(tapped, viewModel.uiState.value.choice.position)
    assertEquals("  Stage ", viewModel.uiState.value.choice.name)
    gate.complete(Unit)
    advanceUntilIdle()
    assertEquals(1, events.edits)
  }

  /** Breaks if a stored place can still be changed or written again before the screen leaves. */
  @Test
  fun save_onceSaved_ignoresTapsTypingAndASecondSave() = runTest {
    val viewModel = chosen()
    viewModel.save()
    advanceUntilIdle()

    viewModel.placeAt(EPFL_LOCATION)
    viewModel.rename("Elsewhere")
    viewModel.save()
    advanceUntilIdle()

    assertEquals(tapped, viewModel.uiState.value.choice.position)
    assertEquals("  Stage ", viewModel.uiState.value.choice.name)
    assertEquals(1, events.edits)
  }

  /** Breaks if a user who lost the permission after loading still moves the event. */
  @Test
  fun save_afterTheRoleWasLost_writesNothingAndAsksToLeave() = runTest {
    val viewModel = chosen()
    editStored { it.copy(roles = it.roles + ("manager" to Role.TEAM_LEAD)) }

    viewModel.save()
    advanceUntilIdle()

    assertEquals(0, events.edits)
    assertFalse(viewModel.uiState.value.canEdit)
    assertFalse(viewModel.uiState.value.isSaving)
  }

  /** Breaks if a user removed from the event crashes the save instead of leaving. */
  @Test
  fun save_afterBeingRemoved_writesNothingAndAsksToLeave() = runTest {
    val viewModel = chosen()
    editStored {
      it.copy(
          members = it.members.filterNot { member -> member.uid == "manager" },
          roles = it.roles - "manager",
      )
    }

    viewModel.save()
    advanceUntilIdle()

    assertEquals(0, events.edits)
    assertFalse(viewModel.uiState.value.canEdit)
  }

  /** Breaks if a failed write shows no error, loses the place, or cannot be tried again. */
  @Test
  fun save_whenTheWriteFails_keepsThePlaceAndCanRetry() = runTest {
    events.editFailure = IllegalStateException("denied")
    val viewModel = chosen()
    viewModel.save()
    advanceUntilIdle()
    assertSaveError(viewModel)
    assertEquals(tapped, viewModel.uiState.value.choice.position)
    assertTrue(viewModel.uiState.value.canSave)

    events.editFailure = null
    viewModel.save()
    advanceUntilIdle()

    assertNull(viewModel.uiState.value.errorMsg)
    assertTrue(viewModel.uiState.value.isSaved)
  }

  /** Breaks if a write which gets no answer keeps the spinner for ever. */
  @Test
  fun save_whenTheWriteTakesTooLong_showsTheError() = runTest {
    events.editGate = CompletableDeferred()
    val viewModel = chosen()

    viewModel.save()
    advanceUntilIdle()

    assertSaveError(viewModel)
  }

  /** Breaks if a write which reached the server before failing is reported as failed. */
  @Test
  fun save_whenAFailedWriteWasStored_isSaved() = runTest {
    events.landsFirst = true
    events.editFailure = IllegalStateException("connection lost")
    val viewModel = chosen()

    viewModel.save()
    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.isSaved)
    assertNull(viewModel.uiState.value.errorMsg)
  }

  /** Breaks if a write which was stored but never answered is reported as failed. */
  @Test
  fun save_whenAnUnansweredWriteWasStored_isSaved() = runTest {
    events.landsFirst = true
    events.editGate = CompletableDeferred()
    val viewModel = chosen()

    viewModel.save()
    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.isSaved)
    assertNull(viewModel.uiState.value.errorMsg)
  }

  /** Breaks if the screen writes, or crashes, when the event cannot be read before saving. */
  @Test
  fun save_whenTheReadFails_writesNothing() = runTest {
    val viewModel = chosen()
    events.readFailure = IllegalStateException("offline")

    viewModel.save()
    advanceUntilIdle()

    assertEquals(0, events.edits)
    assertSaveError(viewModel)
  }

  /** Breaks if a read which gets no answer before saving keeps the spinner for ever. */
  @Test
  fun save_whenTheReadTakesTooLong_showsTheError() = runTest {
    val viewModel = chosen()
    events.readGate = CompletableDeferred()

    viewModel.save()
    advanceUntilIdle()

    assertEquals(0, events.edits)
    assertSaveError(viewModel)
  }

  /** Breaks if a write which cannot be checked is reported as saved. */
  @Test
  fun save_whenTheWriteCannotBeChecked_showsTheError() = runTest {
    val viewModel = chosen()
    events.editGate = CompletableDeferred()
    viewModel.save()
    runCurrent()
    events.readFailure = IllegalStateException("offline")

    advanceUntilIdle()

    assertSaveError(viewModel)
  }

  /** Breaks if a check of a write which gets no answer keeps the spinner for ever. */
  @Test
  fun save_whenTheCheckTakesTooLong_showsTheError() = runTest {
    val viewModel = chosen()
    events.editGate = CompletableDeferred()
    viewModel.save()
    runCurrent()
    events.readGate = CompletableDeferred()

    advanceUntilIdle()

    assertSaveError(viewModel)
  }

  /** Breaks if a save cancelled while reading is handled as a failed one. */
  @Test
  fun save_whenTheReadIsCancelled_showsNoError() = runTest {
    val viewModel = chosen()
    events.readFailure = CancellationException("left")

    viewModel.save()
    advanceUntilIdle()

    // One read to load and one to save: a failed save would read the event a third time.
    assertEquals(2, events.reads)
    assertEquals(0, events.edits)
    assertNull(viewModel.uiState.value.errorMsg)
  }

  /** Breaks if a cancelled write is read back and handled as a failed one. */
  @Test
  fun save_whenTheWriteIsCancelled_doesNotCheckIt() = runTest {
    events.landsFirst = true
    events.editFailure = CancellationException("left")
    val viewModel = chosen()

    viewModel.save()
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isSaved)
    assertNull(viewModel.uiState.value.errorMsg)
  }
}
