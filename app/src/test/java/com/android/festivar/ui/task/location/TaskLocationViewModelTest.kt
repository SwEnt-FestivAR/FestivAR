// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.task.location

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
import com.android.festivar.model.task.Task
import com.android.festivar.model.task.TasksRepository
import com.android.festivar.model.task.TasksRepositoryLocal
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
 * A [TasksRepositoryLocal] which counts the reads and writes and can make a read or a write fail or
 * hang.
 */
private class ScriptedTasks(val local: TasksRepositoryLocal) : TasksRepository by local {
  var edits = 0
  var reads = 0

  /** Thrown by [getTask] when not null. */
  var readFailure: Exception? = null

  /** While not null, [getTask] waits on it. */
  var readGate: CompletableDeferred<Unit>? = null

  /** Thrown by [editTask] when not null, after storing only if [landsFirst]. */
  var editFailure: Exception? = null

  /** While not null, [editTask] waits on it. */
  var editGate: CompletableDeferred<Unit>? = null

  var landsFirst = false

  override suspend fun getTask(taskId: String): Task {
    reads++
    readGate?.await()
    readFailure?.let { throw it }
    return local.getTask(taskId)
  }

  override suspend fun editTask(taskId: String, newValue: Task) {
    edits++
    if (landsFirst) local.editTask(taskId, newValue)
    editFailure?.let { throw it }
    editGate?.await()
    if (!landsFirst) local.editTask(taskId, newValue)
  }
}

@OptIn(ExperimentalCoroutinesApi::class)
class TaskLocationViewModelTest {
  private val dispatcher = StandardTestDispatcher()
  private val venue = GeoPosition(46.51, 6.59)
  private val tapped = GeoPosition(46.52, 6.56)
  private val seeded =
      Task(taskId = "task-1", eventId = "event-1", title = "Run power", ownerId = "lead")
  private val start = ZonedDateTime.now().plusDays(1)
  private val event =
      Event(
          eventId = "event-1",
          ownerId = "organizer",
          title = "Summer festival",
          members = listOf("organizer", "lead", "staff").map { User(uid = it) },
          roles = mapOf("organizer" to Role.OWNER, "lead" to Role.TEAM_LEAD, "staff" to Role.STAFF),
          location = Location("Vidy", venue),
          startDate = start,
          endDate = start.plusDays(1),
      )
  private val local = TasksRepositoryLocal().also { runBlocking { it.addTask(seeded) } }
  private val tasks = ScriptedTasks(local)
  private val events = EventsRepositoryLocal(listOf(event))
  private var eventFailure: Exception? = null
  private var eventGate: CompletableDeferred<Unit>? = null
  private val dataRepository =
      DataRepositoryLocal(
          FakeAuthRepository(),
          tasksRepository = tasks,
          eventsRepository =
              object : EventsRepository by events {
                override suspend fun getEvent(eventId: String): Event {
                  eventGate?.await()
                  eventFailure?.let { throw it }
                  return events.getEvent(eventId)
                }
              },
      )

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private fun viewModel(userId: String = "lead") =
      TaskLocationViewModel("task-1", userId, dataRepository)

  /** A loaded ViewModel with the pin on [tapped], named with spaces around "Stage". */
  private fun TestScope.chosen(userId: String = "lead"): TaskLocationViewModel {
    val viewModel = viewModel(userId)
    viewModel.load()
    advanceUntilIdle()
    viewModel.placeAt(tapped)
    viewModel.rename("  Stage ")
    return viewModel
  }

  private fun stored(): Task = runBlocking { local.getTask("task-1") }

  private fun editEvent(change: (Event) -> Event) = runBlocking {
    events.editEvent(event.eventId, change(event))
  }

  /** Breaks if the map does not start on the location of the event of the task. */
  @Test
  fun load_startsTheMapOnTheLocationOfTheEvent() = runTest {
    val viewModel = viewModel()

    viewModel.load()
    advanceUntilIdle()

    assertEquals(venue, viewModel.uiState.value.cameraCenter)
    assertFalse(viewModel.uiState.value.isLoading)
  }

  /** Breaks if an event without a location leaves the map without a place to start from. */
  @Test
  fun load_withoutEventLocation_startsTheMapOnEpfl() = runTest {
    editEvent { it.copy(location = null) }
    val viewModel = viewModel()

    viewModel.load()
    advanceUntilIdle()

    assertEquals(EPFL_LOCATION, viewModel.uiState.value.cameraCenter)
  }

  /** Breaks if a member who cannot edit the task gets its map. */
  @Test
  fun load_withoutPermission_asksToLeave() = runTest {
    val viewModel = viewModel("staff")

    viewModel.load()
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.canEdit)
    assertNull(viewModel.uiState.value.cameraCenter)
  }

  /** Breaks if a load refused for lack of permission never ends. */
  @Test
  fun load_withoutPermission_stopsLoading() = runTest {
    val viewModel = viewModel("staff")

    viewModel.load()
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isLoading)
  }

  /** Breaks if a failed load stays loading, or cannot be run again. */
  @Test
  fun load_afterAFailure_canBeRetried() = runTest {
    tasks.readFailure = IllegalStateException("offline")
    val viewModel = viewModel()
    viewModel.load()
    advanceUntilIdle()
    assertFalse(viewModel.uiState.value.isLoading)
    assertNull(viewModel.uiState.value.cameraCenter)

    tasks.readFailure = null
    viewModel.load()
    advanceUntilIdle()

    assertEquals(venue, viewModel.uiState.value.cameraCenter)
  }

  /** Breaks if a resume reloads a shown map, which would move its camera. */
  @Test
  fun load_onceLoaded_doesNotMoveTheMap() = runTest {
    val viewModel = viewModel()
    viewModel.load()
    advanceUntilIdle()
    editEvent { it.copy(location = Location("Elsewhere", tapped)) }

    viewModel.load()
    advanceUntilIdle()

    assertEquals(venue, viewModel.uiState.value.cameraCenter)
  }

  /** Breaks if a second resume starts another load while one runs. */
  @Test
  fun load_whileLoading_doesNotStartAgain() = runTest {
    val gate = CompletableDeferred<Unit>()
    tasks.readGate = gate
    val viewModel = viewModel()
    viewModel.load()
    runCurrent()

    viewModel.load()
    runCurrent()
    gate.complete(Unit)
    advanceUntilIdle()

    assertEquals(1, tasks.reads)
  }

  /** Breaks if a cancelled load is handled as a failed one. */
  @Test
  fun load_whenCancelled_isNotHandledAsAFailure() = runTest {
    tasks.readFailure = CancellationException("left")
    val viewModel = viewModel()

    viewModel.load()
    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.isLoading)
  }

  /** Breaks if a place can be saved without a pin. */
  @Test
  fun save_withoutAPin_writesNothing() = runTest {
    val viewModel = viewModel()
    viewModel.load()
    advanceUntilIdle()
    viewModel.rename("Stage")

    viewModel.save()
    advanceUntilIdle()

    assertEquals(0, tasks.edits)
    assertFalse(viewModel.uiState.value.isSaving)
  }

  /** Breaks if a member who cannot edit the task can still save a place for it. */
  @Test
  fun save_whenLoadedWithoutPermission_writesNothing() = runTest {
    val viewModel = chosen("staff")
    assertFalse(viewModel.uiState.value.canSave)

    viewModel.save()
    advanceUntilIdle()

    assertEquals(0, tasks.edits)
  }

  /** Breaks if the place can be saved without a pin or with a blank name. */
  @Test
  fun canSave_needsAPinAndAName() = runTest {
    val viewModel = viewModel()
    viewModel.load()
    advanceUntilIdle()
    viewModel.rename("Stage")
    assertFalse(viewModel.uiState.value.canSave)

    viewModel.placeAt(tapped)
    assertTrue(viewModel.uiState.value.canSave)

    viewModel.rename("   ")
    assertFalse(viewModel.uiState.value.canSave)
    viewModel.save()
    advanceUntilIdle()
    assertEquals(0, tasks.edits)
  }

  /** Breaks if saving does not store the trimmed name and the pin, or changes anything else. */
  @Test
  fun save_storesTheLocationOnTheLatestTask() = runTest {
    val viewModel = chosen()
    // Someone else renames the task after the screen loaded it.
    local.editTask("task-1", seeded.copy(title = "Run power to stage"))

    viewModel.save()
    advanceUntilIdle()

    assertEquals(
        seeded.copy(title = "Run power to stage", location = Location("Stage", tapped)),
        stored(),
    )
    assertTrue(viewModel.uiState.value.isSaved)
    assertFalse(viewModel.uiState.value.isSaving)
  }

  /** Breaks if a second tap writes twice, or the place can change while it is being saved. */
  @Test
  fun save_whileSaving_ignoresTapsAndTyping() = runTest {
    val gate = CompletableDeferred<Unit>()
    tasks.editGate = gate
    val viewModel = chosen()
    viewModel.save()
    runCurrent()

    viewModel.save()
    viewModel.placeAt(venue)
    viewModel.rename("Other")
    runCurrent()

    assertTrue(viewModel.uiState.value.isSaving)
    assertEquals(tapped, viewModel.uiState.value.choice.position)
    assertEquals("  Stage ", viewModel.uiState.value.choice.name)
    gate.complete(Unit)
    advanceUntilIdle()
    assertEquals(1, tasks.edits)
  }

  /** Breaks if a stored place can still be changed or written again before the screen leaves. */
  @Test
  fun save_onceSaved_ignoresTapsTypingAndASecondSave() = runTest {
    val viewModel = chosen()
    viewModel.save()
    advanceUntilIdle()

    viewModel.placeAt(venue)
    viewModel.rename("Elsewhere")
    viewModel.save()
    advanceUntilIdle()

    assertEquals(tapped, viewModel.uiState.value.choice.position)
    assertEquals("  Stage ", viewModel.uiState.value.choice.name)
    assertEquals(1, tasks.edits)
  }

  /** Breaks if a user who lost the permission after loading still moves the task. */
  @Test
  fun save_afterTheRoleWasLost_writesNothingAndAsksToLeave() = runTest {
    val viewModel = chosen()
    editEvent { it.copy(roles = it.roles + ("lead" to Role.STAFF)) }

    viewModel.save()
    advanceUntilIdle()

    assertEquals(0, tasks.edits)
    assertFalse(viewModel.uiState.value.canEdit)
    assertFalse(viewModel.uiState.value.isSaving)
  }

  /** Breaks if a user removed from the event crashes the save instead of leaving. */
  @Test
  fun save_afterBeingRemoved_writesNothingAndAsksToLeave() = runTest {
    val viewModel = chosen()
    editEvent {
      it.copy(members = it.members.filterNot { m -> m.uid == "lead" }, roles = it.roles - "lead")
    }

    viewModel.save()
    advanceUntilIdle()

    assertEquals(0, tasks.edits)
    assertFalse(viewModel.uiState.value.canEdit)
  }

  /** Breaks if a failed write shows no error, loses the place, or cannot be tried again. */
  @Test
  fun save_whenTheWriteFails_keepsThePlaceAndCanRetry() = runTest {
    tasks.editFailure = IllegalStateException("denied")
    val viewModel = chosen()
    viewModel.save()
    advanceUntilIdle()
    assertEquals(R.string.task_location_save_failed, viewModel.uiState.value.errorMsg)
    assertEquals(tapped, viewModel.uiState.value.choice.position)
    assertTrue(viewModel.uiState.value.canSave)

    tasks.editFailure = null
    viewModel.save()
    advanceUntilIdle()

    assertNull(viewModel.uiState.value.errorMsg)
    assertTrue(viewModel.uiState.value.isSaved)
  }

  /** Breaks if a write which gets no answer keeps the spinner for ever. */
  @Test
  fun save_whenTheWriteTakesTooLong_showsTheError() = runTest {
    tasks.editGate = CompletableDeferred()
    val viewModel = chosen()

    viewModel.save()
    advanceUntilIdle()

    assertEquals(R.string.task_location_save_failed, viewModel.uiState.value.errorMsg)
    assertFalse(viewModel.uiState.value.isSaving)
  }

  /** Breaks if a write which reached the server before failing is reported as failed. */
  @Test
  fun save_whenAFailedWriteWasStored_isSaved() = runTest {
    tasks.landsFirst = true
    tasks.editFailure = IllegalStateException("connection lost")
    val viewModel = chosen()

    viewModel.save()
    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.isSaved)
    assertNull(viewModel.uiState.value.errorMsg)
  }

  /** Breaks if a write which was stored but never answered is reported as failed. */
  @Test
  fun save_whenAnUnansweredWriteWasStored_isSaved() = runTest {
    tasks.landsFirst = true
    tasks.editGate = CompletableDeferred()
    val viewModel = chosen()

    viewModel.save()
    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.isSaved)
    assertNull(viewModel.uiState.value.errorMsg)
  }

  /** Breaks if the screen writes, or crashes, when the event cannot be read before saving. */
  @Test
  fun save_whenTheEventCannotBeRead_writesNothing() = runTest {
    val viewModel = chosen()
    eventFailure = IllegalStateException("offline")

    viewModel.save()
    advanceUntilIdle()

    assertEquals(0, tasks.edits)
    assertEquals(R.string.task_location_save_failed, viewModel.uiState.value.errorMsg)
  }

  /** Breaks if a read which gets no answer before saving keeps the spinner for ever. */
  @Test
  fun save_whenTheReadTakesTooLong_showsTheError() = runTest {
    val viewModel = chosen()
    tasks.readGate = CompletableDeferred()

    viewModel.save()
    advanceUntilIdle()

    assertEquals(0, tasks.edits)
    assertEquals(R.string.task_location_save_failed, viewModel.uiState.value.errorMsg)
    assertFalse(viewModel.uiState.value.isSaving)
  }

  /** Breaks if an event which is never answered before saving keeps the spinner for ever. */
  @Test
  fun save_whenTheEventReadTakesTooLong_showsTheError() = runTest {
    val viewModel = chosen()
    eventGate = CompletableDeferred()

    viewModel.save()
    advanceUntilIdle()

    assertEquals(0, tasks.edits)
    assertEquals(R.string.task_location_save_failed, viewModel.uiState.value.errorMsg)
    assertFalse(viewModel.uiState.value.isSaving)
  }

  /** Breaks if an unverifiable write is reported as saved. */
  @Test
  fun save_whenTheWriteCannotBeChecked_showsTheError() = runTest {
    val viewModel = chosen()
    tasks.editGate = CompletableDeferred()
    viewModel.save()
    runCurrent()
    tasks.readFailure = IllegalStateException("offline")

    advanceUntilIdle()

    assertEquals(R.string.task_location_save_failed, viewModel.uiState.value.errorMsg)
    assertFalse(viewModel.uiState.value.isSaved)
  }

  /** Breaks if a save cancelled while reading shows an error. */
  @Test
  fun save_whenTheReadIsCancelled_showsNoError() = runTest {
    val viewModel = chosen()
    tasks.readFailure = CancellationException("left")

    viewModel.save()
    advanceUntilIdle()

    assertEquals(0, tasks.edits)
    assertNull(viewModel.uiState.value.errorMsg)
  }

  /** Breaks if a cancelled write is read back and handled as a failed one. */
  @Test
  fun save_whenTheWriteIsCancelled_doesNotCheckIt() = runTest {
    tasks.landsFirst = true
    tasks.editFailure = CancellationException("left")
    val viewModel = chosen()

    viewModel.save()
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isSaved)
    assertNull(viewModel.uiState.value.errorMsg)
  }

  /** Breaks if a check of a write which gets no answer keeps the spinner for ever. */
  @Test
  fun save_whenTheCheckTakesTooLong_showsTheError() = runTest {
    val viewModel = chosen()
    tasks.editGate = CompletableDeferred()
    viewModel.save()
    runCurrent()
    tasks.readGate = CompletableDeferred()

    advanceUntilIdle()

    assertEquals(R.string.task_location_save_failed, viewModel.uiState.value.errorMsg)
    assertFalse(viewModel.uiState.value.isSaving)
  }

  /** Breaks if a cancelled check of a write shows an error. */
  @Test
  fun save_whenTheCheckIsCancelled_showsNoError() = runTest {
    val viewModel = chosen()
    tasks.editGate = CompletableDeferred()
    viewModel.save()
    runCurrent()
    tasks.readFailure = CancellationException("left")

    advanceUntilIdle()

    assertNull(viewModel.uiState.value.errorMsg)
    assertFalse(viewModel.uiState.value.isSaved)
  }
}
