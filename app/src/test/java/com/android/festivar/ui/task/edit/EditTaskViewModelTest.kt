// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Fable 5.1 <noreply@anthropic.com>
package com.android.festivar.ui.task.edit

import android.os.Looper
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.R
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.LocationRepository
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.model.task.Priority
import com.android.festivar.model.task.Task
import com.android.festivar.model.task.TaskSpot
import com.android.festivar.model.task.TasksRepository
import com.android.festivar.model.task.TasksRepositoryLocal
import com.android.festivar.model.user.User
import com.android.festivar.model.voicenote.VoiceNote
import com.android.festivar.ui.components.datetime.DateTimeRange
import com.android.festivar.ui.components.datetime.END_OF_DAY
import com.android.festivar.ui.components.datetime.START_OF_DAY
import com.android.festivar.ui.components.forms.FieldError
import com.android.festivar.ui.components.map.LocationSearchState
import com.android.festivar.ui.task.MAX_MAX_ASSIGN
import com.android.festivar.ui.task.TaskFormState
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/**
 * FAKE over [TasksRepositoryLocal]: it stores like the local one, counts the edits and reads, and
 * can make the edit fail or wait on a gate, after storing or before. A hand-written fake, not a
 * mock: the tests check the state and what was stored.
 */
private class ScriptedRepository(val local: TasksRepositoryLocal) : TasksRepository by local {
  var edits = 0
  var reads = 0

  /** Thrown by [editTask] when not null, after storing only if [landsFirst]. */
  var editFailure: Exception? = null

  /** While not null, [editTask] waits on it. */
  var editGate: CompletableDeferred<Unit>? = null

  /** When true, [editTask] stores the task before failing or waiting. */
  var landsFirst = false

  /** Thrown by [getTask] when not null. */
  var readFailure: Exception? = null

  /** While not null, [getTask] waits on it. */
  var readGate: CompletableDeferred<Unit>? = null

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

/**
 * FAKE over [EventsRepositoryLocal]: it stores like the local one and can make [getEvent] fail or
 * wait on a gate, so the role checks of the load and of the save can be driven.
 */
private class ScriptedEvents(val local: EventsRepositoryLocal) : EventsRepository by local {
  /** Thrown by [getEvent] when not null. */
  var readFailure: Exception? = null

  /** While not null, [getEvent] waits on it. */
  var readGate: CompletableDeferred<Unit>? = null

  override suspend fun getEvent(eventId: String): Event {
    readGate?.await()
    readFailure?.let { throw it }
    return local.getEvent(eventId)
  }
}

/**
 * Tests of [EditTaskViewModel] against fake repositories holding one task and its event, where
 * "owner-1" created the task as a team lead.
 */
@RunWith(AndroidJUnit4::class)
class EditTaskViewModelTest {
  private val zone = ZoneId.of("Europe/Zurich")
  // Tomorrow, so that the days are always ahead.
  private val day = LocalDate.now(zone).plusDays(1)
  private val voiceNote =
      VoiceNote(
          id = "note-1",
          audioUrl = "https://example.com/note-1.m4a",
          duration = Duration.ofSeconds(12),
          createdAt = ZonedDateTime.of(day, LocalTime.of(8, 0), zone),
          waveform = listOf(0.25f, 0.5f, 1f),
      )
  private val seeded =
      Task(
          taskId = "task-1",
          eventId = "event-1",
          title = "Run power to stage",
          description = "Blue crate",
          startTime = ZonedDateTime.of(day, LocalTime.of(9, 0), zone),
          endTime = ZonedDateTime.of(day, LocalTime.of(10, 30), zone),
          estimatedTime = Duration.ofMinutes(45),
          location = Location("Stage", GeoPosition(46.5191, 6.5668)),
          priority = Priority.HIGH,
          maxAssign = 3,
          assignees = listOf(User(uid = "me"), User(uid = "other")),
          voiceNote = voiceNote,
          ownerId = "owner-1",
      )
  // The event of the task: one member per role that matters, and "someone-else" is not a member.
  private val event =
      Event(
          eventId = "event-1",
          ownerId = "organizer",
          title = "Summer festival",
          members =
              listOf("organizer", "owner-1", "lead-2", "staff-1", "visitor-1").map {
                User(uid = it)
              },
          roles =
              mapOf(
                  "organizer" to Role.OWNER,
                  "owner-1" to Role.TEAM_LEAD,
                  "lead-2" to Role.TEAM_LEAD,
                  "staff-1" to Role.STAFF,
                  "visitor-1" to Role.VISITOR,
              ),
          startDate = ZonedDateTime.of(day, LocalTime.of(8, 0), zone),
          endDate = ZonedDateTime.of(day.plusDays(1), LocalTime.of(8, 0), zone),
      )
  private val local = TasksRepositoryLocal().also { runBlocking { it.addTask(seeded) } }
  private val repository = ScriptedRepository(local)
  private val events = ScriptedEvents(EventsRepositoryLocal(listOf(event)))
  // The ViewModel only reaches the tasks and the events through the DataRepository.
  private val dataRepository =
      DataRepositoryLocal(
          FakeAuthRepository(),
          tasksRepository = repository,
          eventsRepository = events,
      )

  /** Stores the event with [userId] given [role], as a role change by an organizer would. */
  private fun setRole(userId: String, role: Role) = runBlocking {
    events.local.editEvent(event.eventId, event.copy(roles = event.roles + (userId to role)))
  }

  /** Stores the event without [userId], as kicking them out by an organizer would. */
  private fun kick(userId: String) = runBlocking {
    events.local.editEvent(
        event.eventId,
        event.copy(
            members = event.members.filterNot { it.uid == userId },
            roles = event.roles - userId,
        ),
    )
  }

  private val viewModel = EditTaskViewModel("task-1", "owner-1", dataRepository, zone = zone)

  private fun stored(): Task = runBlocking { local.getTask("task-1") }

  private fun idle() = shadowOf(Looper.getMainLooper()).idle()

  private fun loadedViewModel(saveTimeoutMs: Long = 15_000L): EditTaskViewModel =
      EditTaskViewModel("task-1", "owner-1", dataRepository, saveTimeoutMs, zone).apply { load() }

  /**
   * Breaks if the ViewModel loads at creation, reports loading before being asked, or accepts
   * typing before the load.
   */
  @Test
  fun aFreshViewModelHasNoTaskAndIsNotLoadingUntilLoadIsCalled() {
    viewModel.updateTitle("Typed too early")

    val state = viewModel.uiState.value
    assertEquals("", state.form.title)
    assertFalse(state.isLoading)
    assertNull(state.task)
    assertFalse(state.hasChanges)
    assertFalse(state.canSave)
    assertEquals(0, repository.reads)

    repository.readGate = CompletableDeferred()
    viewModel.load()

    assertTrue(viewModel.uiState.value.isLoading)
  }

  /**
   * Breaks if a task field is not mapped into the form, or the times are not converted to the zone.
   */
  @Test
  fun loadFillsTheFormFromTheTask() {
    viewModel.load()

    val state = viewModel.uiState.value
    val form = state.form
    assertFalse(state.isLoading)
    assertNull(state.errorMsg)
    assertEquals(seeded, state.task)
    assertTrue(state.canEdit)
    assertEquals("Run power to stage", form.title)
    assertEquals("Blue crate", form.description)
    assertEquals("Stage", form.query)
    assertEquals(day, form.range.startDate)
    assertEquals(LocalTime.of(9, 0), form.range.startTime)
    assertEquals(day, form.range.endDate)
    assertEquals(LocalTime.of(10, 30), form.range.endTime)
    assertEquals(Priority.HIGH, form.priority)
    assertEquals(3, form.maxAssign)
    assertEquals("45", form.estimatedMinutes)
    assertEquals(zone, form.zone)

    val elsewhere = EditTaskViewModel("task-1", "lead-2", dataRepository, zone = ZoneId.of("UTC"))
    elsewhere.load()

    val other = elsewhere.uiState.value
    assertEquals(seeded, other.task)
    // Zurich is one or two hours ahead of UTC depending on the season of tomorrow.
    val utc = ZoneId.of("UTC")
    assertEquals(
        seeded.startTime?.withZoneSameInstant(utc)?.toLocalTime(),
        other.form.range.startTime,
    )
    assertEquals(seeded.endTime?.withZoneSameInstant(utc)?.toLocalTime(), other.form.range.endTime)
  }

  /** Breaks if load reloads an already loaded task, losing the edits. */
  @Test
  fun loadingAgainKeepsTheEditsAndMakesNoRead() {
    viewModel.load()
    viewModel.updateTitle("Run power to the main stage")
    val readsAfterLoad = repository.reads

    viewModel.load()

    assertEquals("Run power to the main stage", viewModel.uiState.value.form.title)
    assertTrue(viewModel.uiState.value.hasChanges)
    assertEquals(readsAfterLoad, repository.reads)
  }

  /**
   * Breaks if the load guard only checks the task, so a second call during the first reads again.
   */
  @Test
  fun aSecondLoadWhileTheFirstRunsStartsNoSecondRead() {
    val gate = CompletableDeferred<Unit>()
    repository.readGate = gate

    viewModel.load()
    viewModel.load()
    gate.complete(Unit)
    idle()

    assertEquals(1, repository.reads)
    assertEquals(seeded, viewModel.uiState.value.task)
  }

  /** Breaks if the load guard or the error reset blocks a retry after a failed load. */
  @Test
  fun aFailedLoadCanBeRetried() {
    runBlocking { local.addTask(seeded.copy(taskId = "task-2")) }
    val vm = EditTaskViewModel("task-2", "owner-1", dataRepository, zone = zone)
    repository.readFailure = IllegalStateException("offline")
    vm.load()
    assertEquals(R.string.edit_task_error_load_failed, vm.uiState.value.errorMsg)

    repository.readFailure = null
    val gate = CompletableDeferred<Unit>()
    repository.readGate = gate
    vm.load()
    assertTrue(vm.uiState.value.isLoading)
    assertNull(vm.uiState.value.errorMsg)
    gate.complete(Unit)
    idle()

    val state = vm.uiState.value
    assertFalse(state.isLoading)
    assertNull(state.errorMsg)
    assertEquals("task-2", state.task?.taskId)
  }

  /** Breaks if the read-back is ignored, so a write that landed is reported as failed. */
  @Test
  fun aFailedWriteWhoseReadBackMatchesEndsAsSaved() {
    repository.editFailure = IllegalStateException("lost the answer")
    repository.landsFirst = true
    viewModel.load()
    viewModel.updateTitle("Run power to the main stage")

    viewModel.save()

    val state = viewModel.uiState.value
    assertTrue(state.isSaved)
    assertNull(state.errorMsg)
    assertEquals("Run power to the main stage", stored().title)
  }

  /** Breaks if the read-back is ignored, so a write that did not land is reported as saved. */
  @Test
  fun aFailedWriteWhoseReadBackDiffersShowsTheError() {
    repository.editFailure = IllegalStateException("offline")
    viewModel.load()
    viewModel.updateTitle("Run power to the main stage")

    viewModel.save()

    val state = viewModel.uiState.value
    assertFalse(state.isSaved)
    assertEquals(R.string.edit_task_error_save_failed, state.errorMsg)
    assertEquals("Run power to the main stage", state.form.title)
    assertEquals(seeded, stored())
  }

  /**
   * Breaks if times on the day boundaries are dropped as no time, so the untouched form differs
   * from the task.
   */
  @Test
  fun timesOnTheDayBoundariesRoundTrip() {
    val wholeDay =
        seeded.copy(
            taskId = "task-3",
            startTime = ZonedDateTime.of(day, START_OF_DAY, zone),
            endTime = ZonedDateTime.of(day, END_OF_DAY, zone),
        )
    runBlocking { local.addTask(wholeDay) }
    val vm = EditTaskViewModel("task-3", "owner-1", dataRepository, zone = zone)

    vm.load()

    val form = vm.uiState.value.form
    assertEquals(START_OF_DAY, form.range.startTime)
    assertEquals(END_OF_DAY, form.range.endTime)
    assertFalse(vm.uiState.value.hasChanges)
  }

  /**
   * Breaks if a time in the repeated hour of a clock change is not mapped to the earlier offset, or
   * that mapping alone counts as a change.
   */
  @Test
  fun aTimeInTheSecondRepeatedHourMapsToTheEarlierOffset() {
    // The one fixed date: Zurich leaves summer time on 25 October 2037, so 02:00 to 03:00 happens
    // twice. Far ahead, since the form refuses an end in the past.
    val repeated = LocalDateTime.of(2037, 10, 25, 2, 30)
    val secondOccurrence = ZonedDateTime.ofLocal(repeated, zone, ZoneOffset.ofHours(1))
    val firstOccurrence = ZonedDateTime.ofLocal(repeated, zone, ZoneOffset.ofHours(2))
    assertEquals(ZoneOffset.ofHours(1), secondOccurrence.offset)
    runBlocking {
      local.addTask(
          seeded.copy(
              taskId = "task-4",
              startTime = secondOccurrence,
              endTime = secondOccurrence.plusHours(1),
          )
      )
    }
    val vm = EditTaskViewModel("task-4", "owner-1", dataRepository, zone = zone)

    vm.load()

    val form = vm.uiState.value.form
    assertEquals(repeated.toLocalDate(), form.range.startDate)
    assertEquals(repeated.toLocalTime(), form.range.startTime)
    assertEquals(firstOccurrence, form.startDateTime)
    assertEquals(secondOccurrence.minusHours(1).toInstant(), form.startDateTime?.toInstant())
    assertFalse(vm.uiState.value.hasChanges)

    vm.updateTitle("Run power to the main stage")
    vm.save()

    assertEquals(
        firstOccurrence.toInstant(),
        runBlocking { local.getTask("task-4") }.startTime?.toInstant(),
    )
  }

  /** Breaks if hasChanges does not trim the texts, so a trailing space counts as a change. */
  @Test
  fun aTrailingSpaceIsNotAChange() {
    viewModel.load()

    viewModel.updateTitle("Run power to stage ")

    assertFalse(viewModel.uiState.value.hasChanges)
  }

  /**
   * Breaks if loading a task that is not stored leaves the screen loading, shows the load error
   * with its retry, or reads it again when load is called once more.
   */
  @Test
  fun aMissingTaskIsGoneAndIsNotReadAgain() {
    val vm = EditTaskViewModel("missing", "owner-1", dataRepository, zone = zone)

    vm.load()

    val state = vm.uiState.value
    assertTrue(state.isGone)
    assertFalse(state.isLoading)
    assertNull(state.task)
    assertNull(state.errorMsg)
    assertFalse(state.canSave)
    val readsAfterLoad = repository.reads
    vm.load()
    assertEquals(readsAfterLoad, repository.reads)
  }

  /** Breaks if a task whose event is deleted shows the load error with a retry, or the form. */
  @Test
  fun aTaskWhoseEventIsDeletedIsGone() {
    runBlocking { events.local.deleteEvent(event.eventId) }

    viewModel.load()

    val state = viewModel.uiState.value
    assertTrue(state.isGone)
    assertFalse(state.isLoading)
    assertNull(state.task)
    assertNull(state.errorMsg)
  }

  /**
   * Breaks if saving a task deleted meanwhile shows the save error and lets the user try again for
   * ever, stays saving, or still asks before leaving.
   */
  @Test
  fun aTaskDeletedBeforeSavingIsGoneWithNoSaveError() {
    viewModel.load()
    viewModel.updateTitle("Run power to the main stage")
    runBlocking { local.deleteTask("task-1") }

    viewModel.save()

    val state = viewModel.uiState.value
    assertTrue(state.isGone)
    assertNull(state.errorMsg)
    assertFalse(state.isSaving)
    assertFalse(state.isSaved)
    assertFalse(state.canSave)
    assertFalse(state.needsDiscardConfirmation)
  }

  /** Breaks if saving a task whose event was deleted meanwhile shows the save error or writes. */
  @Test
  fun anEventDeletedBeforeSavingIsGoneAndWritesNothing() {
    viewModel.load()
    viewModel.updateTitle("Run power to the main stage")
    runBlocking { events.local.deleteEvent(event.eventId) }

    viewModel.save()

    val state = viewModel.uiState.value
    assertTrue(state.isGone)
    assertNull(state.errorMsg)
    assertFalse(state.isSaving)
    assertEquals(0, repository.edits)
  }

  /** Breaks if a loaded form that was not touched counts as changed. */
  @Test
  fun anUntouchedLoadedFormHasNoChangesAndCannotSave() {
    viewModel.load()

    val state = viewModel.uiState.value
    assertFalse(state.hasChanges)
    assertFalse(state.needsDiscardConfirmation)
    assertFalse(state.canSave)
  }

  /**
   * Breaks if a setter writes the wrong field, or hasChanges ignores a field or keeps a stale flag.
   */
  @Test
  fun editingAFieldThenRevertingItLeavesNoChanges() {
    viewModel.load()
    fun changed() = viewModel.uiState.value.hasChanges

    fun changeRange(change: (DateTimeRange) -> DateTimeRange) =
        viewModel.updateRange(change(viewModel.uiState.value.form.range))

    viewModel.updateTitle("Something else")
    assertTrue(changed())
    assertTrue(viewModel.uiState.value.needsDiscardConfirmation)
    viewModel.updateTitle("Run power to stage")
    assertFalse(changed())

    viewModel.updateDescription("Red crate")
    assertTrue(changed())
    viewModel.updateDescription("Blue crate")
    assertFalse(changed())

    viewModel.updateLocation("Bar")
    assertTrue(changed())
    viewModel.updateLocation("Stage")
    assertFalse(changed())

    viewModel.updatePriority(Priority.LOW)
    assertTrue(changed())
    viewModel.updatePriority(Priority.HIGH)
    assertFalse(changed())

    viewModel.incrementMaxAssign()
    assertTrue(changed())
    viewModel.decrementMaxAssign()
    assertFalse(changed())

    viewModel.updateEstimatedMinutes("6x0")
    assertEquals("60", viewModel.uiState.value.form.estimatedMinutes)
    assertTrue(changed())
    viewModel.updateEstimatedMinutes("45")
    assertFalse(changed())

    changeRange { it.copy(startDate = day.minusDays(1)) }
    assertEquals(day.minusDays(1), viewModel.uiState.value.form.range.startDate)
    assertTrue(changed())
    changeRange { it.copy(startDate = day) }
    assertFalse(changed())

    changeRange { it.copy(startTime = LocalTime.of(8, 0)) }
    assertTrue(changed())
    changeRange { it.copy(startTime = LocalTime.of(9, 0)) }
    assertFalse(changed())

    changeRange { it.copy(endDate = day.plusDays(1)) }
    assertTrue(changed())
    changeRange { it.copy(endDate = day) }
    assertFalse(changed())

    changeRange { it.copy(endTime = LocalTime.of(11, 0)) }
    assertTrue(changed())
    changeRange { it.copy(endTime = LocalTime.of(10, 30)) }
    assertFalse(changed())
  }

  /** Breaks if a task that already ended is reported as an error, so it could not be edited. */
  @Test
  fun aTaskThatEndedCanBeSavedAfterAChange() {
    val ended = ZonedDateTime.of(2020, 3, 10, 9, 0, 0, 0, zone)
    runBlocking {
      local.editTask(seeded.taskId, seeded.copy(startTime = ended, endTime = ended.plusHours(1)))
    }
    viewModel.load()
    assertNull(viewModel.uiState.value.form.endDateError)
    assertFalse(viewModel.uiState.value.canSave)

    viewModel.updateTitle("Run power to the main stage")

    assertTrue(viewModel.uiState.value.canSave)
  }

  /**
   * Breaks if a stored task with more people than the form allows can be saved as it is, shows no
   * error, or cannot be repaired by typing a number within the range.
   */
  @Test
  fun aStoredNumberOfPeopleAboveTheMaximumIsAnErrorUntilItIsCorrected() {
    runBlocking { local.editTask(seeded.taskId, seeded.copy(maxAssign = MAX_MAX_ASSIGN + 1)) }
    viewModel.load()
    viewModel.updateTitle("Run power to the main stage")

    assertEquals(FieldError.PEOPLE_OUT_OF_RANGE, viewModel.uiState.value.maxAssignError)
    assertFalse(viewModel.uiState.value.canSave)
    viewModel.save()
    assertEquals(0, repository.edits)

    viewModel.updateMaxAssign("10")

    assertNull(viewModel.uiState.value.maxAssignError)
    assertTrue(viewModel.uiState.value.canSave)
  }

  /**
   * Breaks if a maximum below the number of assignees shows no TOO_FEW_SLOTS error or can be saved.
   */
  @Test
  fun maxAssignBelowTheAssigneesShowsTooFewSlotsAndBlocksSave() {
    viewModel.load()

    viewModel.decrementMaxAssign()
    assertEquals(2, viewModel.uiState.value.form.maxAssign)
    assertNull(viewModel.uiState.value.maxAssignError)
    assertTrue(viewModel.uiState.value.canSave)

    viewModel.decrementMaxAssign()
    assertEquals(1, viewModel.uiState.value.form.maxAssign)
    assertEquals(FieldError.TOO_FEW_SLOTS, viewModel.uiState.value.maxAssignError)
    assertFalse(viewModel.uiState.value.canSave)

    viewModel.save()
    assertEquals(0, repository.edits)
    assertEquals(3, stored().maxAssign)
  }

  /**
   * Breaks if load fills the form for a user whose role cannot edit the task, or crashes on a user
   * who is not a member of the event.
   */
  @Test
  fun aUserWhoCannotEditGetsNoFormAndCannotSave() {
    listOf("staff-1", "visitor-1", "someone-else").forEach { user ->
      val vm = EditTaskViewModel("task-1", user, dataRepository, zone = zone)
      vm.load()
      vm.updateTitle("Hijacked")

      val state = vm.uiState.value
      assertFalse(user, state.canEdit)
      assertFalse(user, state.isLoading)
      assertNull(user, state.task)
      assertNull(user, state.errorMsg)
      assertEquals(user, "", state.form.title)
      assertFalse(user, state.canSave)

      vm.save()
      assertEquals(user, 0, repository.edits)
    }
    assertEquals(seeded, stored())
  }

  /** Breaks if a member whose role has CAN_EDIT_TASK cannot edit a task they do not own. */
  @Test
  fun aTeamLeadWhoDoesNotOwnTheTaskCanEditAndSave() {
    val vm = EditTaskViewModel("task-1", "lead-2", dataRepository, zone = zone)
    vm.load()
    vm.updateTitle("Run power to the main stage")

    assertTrue(vm.uiState.value.canEdit)
    assertTrue(vm.uiState.value.canSave)
    vm.save()

    assertTrue(vm.uiState.value.isSaved)
    assertEquals("Run power to the main stage", stored().title)
    assertEquals("owner-1", stored().ownerId)
  }

  /** Breaks if owning the task is enough to edit it, without a role that allows it. */
  @Test
  fun theOwnerOfTheTaskCannotEditItOnceTheirRoleNoLongerAllowsIt() {
    setRole("owner-1", Role.STAFF)

    viewModel.load()

    assertFalse(viewModel.uiState.value.canEdit)
    assertNull(viewModel.uiState.value.task)
  }

  /**
   * Breaks if a failed read of the event is not reported as a load error, sends the user away, or
   * blocks a retry.
   */
  @Test
  fun aFailedReadOfTheEventReportsTheLoadErrorAndCanBeRetried() {
    events.readFailure = IllegalStateException("offline")

    viewModel.load()

    val failed = viewModel.uiState.value
    assertEquals(R.string.edit_task_error_load_failed, failed.errorMsg)
    assertFalse(failed.isLoading)
    assertNull(failed.task)
    assertTrue(failed.canEdit)

    events.readFailure = null
    viewModel.load()

    assertEquals(seeded, viewModel.uiState.value.task)
    assertNull(viewModel.uiState.value.errorMsg)
  }

  /** Breaks if the role is only checked at load, so a user demoted since then can still save. */
  @Test
  fun aUserDemotedBeforeSavingWritesNothingAndMustLeave() {
    val vm = EditTaskViewModel("task-1", "lead-2", dataRepository, zone = zone)
    vm.load()
    vm.updateTitle("Run power to the main stage")
    setRole("lead-2", Role.STAFF)

    vm.save()

    val state = vm.uiState.value
    assertEquals(0, repository.edits)
    assertEquals(seeded, stored())
    assertFalse(state.canEdit)
    assertFalse(state.isSaving)
    assertFalse(state.isSaved)
    assertNull(state.errorMsg)
  }

  /**
   * Breaks if save() does not check that the user is still a member before reading their role, so a
   * user kicked out since the load gets the save error instead of leaving, or can still save.
   */
  @Test
  fun aUserKickedBeforeSavingWritesNothingAndMustLeave() {
    val vm = EditTaskViewModel("task-1", "lead-2", dataRepository, zone = zone)
    vm.load()
    vm.updateTitle("Run power to the main stage")
    kick("lead-2")

    vm.save()

    val state = vm.uiState.value
    assertEquals(0, repository.edits)
    assertEquals(seeded, stored())
    assertFalse(state.canEdit)
    assertFalse(state.isSaving)
    assertFalse(state.isSaved)
    assertNull(state.errorMsg)
  }

  /**
   * Breaks if a save goes on when the event cannot be read, or does not show the save error then.
   */
  @Test
  fun anEventThatCannotBeReadAtSaveTimeShowsTheSaveErrorAndWritesNothing() {
    viewModel.load()
    viewModel.updateTitle("Run power to the main stage")
    events.readFailure = IllegalStateException("offline")

    viewModel.save()

    val state = viewModel.uiState.value
    assertEquals(R.string.edit_task_error_save_failed, state.errorMsg)
    assertEquals(0, repository.edits)
    assertTrue(state.canEdit)
    assertFalse(state.isSaving)
    assertTrue(state.canSave)
  }

  /** Breaks if the read of the event before a save is not bounded by saveTimeoutMs. */
  @Test
  fun aReadOfTheEventThatHangsAtSaveTimeTimesOut() {
    val vm = loadedViewModel(saveTimeoutMs = 1_000)
    vm.updateTitle("Run power to the main stage")
    events.readGate = CompletableDeferred()

    vm.save()
    assertTrue(vm.uiState.value.isSaving)
    shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(5))

    val state = vm.uiState.value
    assertEquals(R.string.edit_task_error_save_failed, state.errorMsg)
    assertEquals(0, repository.edits)
    assertFalse(state.isSaving)
    assertTrue(state.canEdit)
  }

  /**
   * Breaks if a cancellation while reading the event is caught as a failure or leaves the form
   * saving.
   */
  @Test
  fun aCancelledReadOfTheEventAtSaveTimeClearsSavingAndShowsNoError() {
    viewModel.load()
    viewModel.updateTitle("Run power to the main stage")
    events.readFailure = CancellationException("cancelled")

    viewModel.save()

    val state = viewModel.uiState.value
    assertFalse(state.isSaving)
    assertFalse(state.isSaved)
    assertNull(state.errorMsg)
    assertEquals(0, repository.edits)
  }

  /**
   * Breaks if saving drops a field the form does not own, such as the assignees, completion or
   * voice note, or writes an edited field with its old value.
   */
  @Test
  fun savingWritesTheEditedTaskAndKeepsAssigneesCompletionAndVoiceNote() {
    runBlocking { local.editTask("task-1", seeded.complete()) }
    viewModel.load()
    viewModel.updateTitle("Run power to the main stage")
    viewModel.updateLocation("Main stage")
    viewModel.updatePriority(Priority.URGENT)
    viewModel.updateEstimatedMinutes("90")
    viewModel.updateRange(viewModel.uiState.value.form.range.copy(endTime = LocalTime.of(11, 0)))

    viewModel.save()

    val saved = stored()
    assertEquals("Run power to the main stage", saved.title)
    assertNull(saved.location)
    assertEquals(Priority.URGENT, saved.priority)
    assertEquals(Duration.ofMinutes(90), saved.estimatedTime)
    assertEquals(ZonedDateTime.of(day, LocalTime.of(11, 0), zone), saved.endTime)
    assertEquals(seeded.startTime, saved.startTime)
    assertEquals(seeded.assignees, saved.assignees)
    assertTrue(saved.completed)
    assertEquals(voiceNote, saved.voiceNote)
    assertEquals("owner-1", saved.ownerId)
    assertEquals("event-1", saved.eventId)
    val state = viewModel.uiState.value
    assertTrue(state.isSaved)
    assertFalse(state.isSaving)
    assertEquals(saved, state.task)
    assertFalse(state.needsDiscardConfirmation)
  }

  /** Breaks if saving a task whose place was not edited drops the coordinates of its location. */
  @Test
  fun savingWithoutEditingThePlaceKeepsItsLocation() {
    viewModel.load()
    viewModel.updateTitle("Run power to the main stage")

    viewModel.save()

    assertEquals(seeded.location, stored().location)
  }

  /** Breaks if the form of a task with a location does not show the name of that location. */
  @Test
  fun theFormShowsTheNameOfTheLocation() {
    viewModel.load()

    assertEquals("Stage", viewModel.uiState.value.form.query)
  }

  private val pier = Location("Pier", GeoPosition(46.51, 6.62))

  /** Breaks if the place chosen replaces the old location without its position. */
  @Test
  fun savingAChosenPlaceReplacesTheLocationWithItsPosition() {
    viewModel.load()
    viewModel.selectLocation(pier)
    assertTrue(viewModel.uiState.value.canSave)

    viewModel.save()

    assertEquals(pier, stored().location)
  }

  /** Breaks if typing in the location after choosing a place still saves the place chosen. */
  @Test
  fun savingAfterEditingAChosenPlaceClearsTheLocation() {
    viewModel.load()
    viewModel.selectLocation(pier)
    viewModel.updateLocation("Pier 2")

    viewModel.save()

    assertNull(stored().location)
  }

  /**
   * Breaks if the original place chosen again, with the same name and position, counts as a change.
   */
  @Test
  fun choosingTheOriginalPlaceAgainIsNoChange() {
    viewModel.load()
    viewModel.selectLocation(Location("Stage", GeoPosition(1.0, 2.0)))
    assertTrue(viewModel.uiState.value.hasChanges)

    viewModel.selectLocation(seeded.location!!)

    assertFalse(viewModel.uiState.value.hasChanges)
  }

  /** Breaks if a place of the same name but another position is not saved as a change. */
  @Test
  fun aPlaceWithTheSameNameButAnotherPositionIsAChange() {
    viewModel.load()
    val moved = seeded.location!!.copy(position = GeoPosition(1.0, 2.0))

    viewModel.selectLocation(moved)

    assertTrue(viewModel.uiState.value.canSave)
    assertEquals(moved, viewModel.uiState.value.toTask().location)
  }

  /** Breaks if spaces added to an untouched location drop the stored place or count as a change. */
  @Test
  fun spacesAfterTheStoredLocationKeepThePlaceAndAreNoChange() {
    viewModel.load()

    viewModel.updateLocation("Stage ")

    assertEquals(seeded.location, viewModel.uiState.value.form.selectedPlace)
    assertFalse(viewModel.uiState.value.hasChanges)
  }

  /** Breaks if the location the task already has is blanked by a focus loss without any edit. */
  @Test
  fun focusLossKeepsTheUntouchedStoredLocation() {
    viewModel.load()

    viewModel.onLocationFocusLost()

    assertEquals("Stage", viewModel.uiState.value.form.query)
    assertEquals(seeded.location, viewModel.uiState.value.form.selectedPlace)
    assertFalse(viewModel.uiState.value.hasChanges)
  }

  private val vidy = Location("Parc de Vidy, Lausanne", GeoPosition(46.5137, 6.6012))

  /** A loaded ViewModel whose place search is a fake that always finds [vidy]. */
  private fun searchingViewModel(): EditTaskViewModel =
      EditTaskViewModel(
              "task-1",
              "owner-1",
              dataRepository,
              zone = zone,
              locationRepository = LocationRepository { listOf(vidy) },
          )
          .apply { load() }

  /** Breaks if a chosen place is not saved with its position in place of the stored one. */
  @Test
  fun aChosenPlaceReplacesTheStoredPosition() {
    val vm = searchingViewModel()
    vm.updateLocation("Vidy")
    shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
    assertEquals(LocationSearchState.Results(listOf(vidy)), vm.locationSuggestions.value)

    vm.selectLocation(vidy)
    vm.onLocationFocusLost()
    vm.save()

    assertEquals(vidy, stored().location)
  }

  /** Breaks if a typed text that names no chosen place is kept or saved with a position. */
  @Test
  fun aTypedTextWithoutAChosenPlaceSavesNoLocation() {
    val vm = searchingViewModel()
    vm.updateLocation("Main stage")

    vm.onLocationFocusLost()
    assertEquals("", vm.uiState.value.form.query)
    vm.save()

    assertTrue(vm.uiState.value.isSaved)
    assertNull(stored().location)
  }

  /** Breaks if save does not set isSaving before the write, so a second tap writes twice. */
  @Test
  fun aSecondTapWhileSavingIsIgnored() {
    val gate = CompletableDeferred<Unit>()
    repository.editGate = gate
    viewModel.load()
    viewModel.updateTitle("Run power to the main stage")

    viewModel.save()
    assertTrue(viewModel.uiState.value.isSaving)
    assertFalse(viewModel.uiState.value.canSave)
    viewModel.save()
    gate.complete(Unit)
    idle()

    assertEquals(1, repository.edits)
    assertTrue(viewModel.uiState.value.isSaved)
    assertEquals("Run power to the main stage", stored().title)
  }

  /**
   * Breaks if a failed write is shown as saved, shows no error, resets the form, or is not checked
   * by reading the task back.
   */
  @Test
  fun aFailingRepositoryReportsTheSaveErrorAndKeepsTheForm() {
    repository.editFailure = IllegalStateException("offline")
    viewModel.load()
    val readsAfterLoad = repository.reads
    repository.readFailure = IllegalStateException("still offline")
    viewModel.updateTitle("Run power to the main stage")

    viewModel.save()

    val state = viewModel.uiState.value
    assertEquals(R.string.edit_task_error_save_failed, state.errorMsg)
    assertFalse(state.isSaving)
    assertFalse(state.isSaved)
    assertEquals("Run power to the main stage", state.form.title)
    assertTrue(state.canSave)
    assertEquals(1, repository.reads - readsAfterLoad)
    assertEquals(seeded, stored())
  }

  /**
   * Breaks if the write or the read-back is not bounded by saveTimeoutMs, so a hanging save stays
   * saving forever.
   */
  @Test
  fun aSaveThatHangsTimesOutAndKeepsTheForm() {
    repository.editGate = CompletableDeferred()
    val vm = loadedViewModel(saveTimeoutMs = 1_000)
    repository.readGate = CompletableDeferred()
    vm.updateTitle("Run power to the main stage")

    vm.save()
    assertTrue(vm.uiState.value.isSaving)
    shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(5))

    val state = vm.uiState.value
    assertEquals(R.string.edit_task_error_save_failed, state.errorMsg)
    assertFalse(state.isSaving)
    assertEquals("Run power to the main stage", state.form.title)
    assertTrue(state.canSave)
  }

  /** Breaks if the read-back after a timeout is skipped or compares the wrong value. */
  @Test
  fun aTimeoutAfterTheWriteLandedEndsAsSaved() {
    repository.editGate = CompletableDeferred()
    repository.landsFirst = true
    val vm = loadedViewModel(saveTimeoutMs = 1_000)
    vm.updateTitle("Run power to the main stage")

    vm.save()
    shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(5))

    val state = vm.uiState.value
    assertTrue(state.isSaved)
    assertFalse(state.isSaving)
    assertNull(state.errorMsg)
    assertEquals("Run power to the main stage", state.task?.title)
  }

  /** Breaks if a cancelled save shows an error or leaves the form saving. */
  @Test
  fun aCancelledSaveClearsSavingAndShowsNoError() {
    repository.editFailure = CancellationException("cancelled")
    viewModel.load()
    viewModel.updateTitle("Run power to the main stage")

    viewModel.save()

    val state = viewModel.uiState.value
    assertFalse(state.isSaving)
    assertFalse(state.isSaved)
    assertNull(state.errorMsg)
  }

  /** Breaks if edits are accepted after a save, or the form can be saved again. */
  @Test
  fun editsAfterASaveAreIgnoredAndTheFormCannotSaveAgain() {
    viewModel.load()
    viewModel.updateTitle("Run power to the main stage")
    viewModel.save()

    viewModel.updateTitle("Something else")
    viewModel.save()

    assertEquals("Run power to the main stage", viewModel.uiState.value.form.title)
    assertFalse(viewModel.uiState.value.canSave)
    assertEquals(1, repository.edits)
  }

  /** Breaks if clearError keeps the message the snackbar shows. */
  @Test
  fun clearErrorRemovesTheMessage() {
    repository.readFailure = IllegalStateException("offline")
    viewModel.load()
    assertEquals(R.string.edit_task_error_load_failed, viewModel.uiState.value.errorMsg)

    viewModel.clearError()

    assertNull(viewModel.uiState.value.errorMsg)
  }

  /** Breaks if the ViewModel accepts a blank task id. */
  @Test
  fun aBlankTaskIdFailsFast() {
    assertThrows(IllegalArgumentException::class.java) {
      EditTaskViewModel(" ", "owner-1", dataRepository)
    }
  }

  /** Breaks if the range can change before the task is loaded or once it is saved. */
  @Test
  fun updateRangeDoesNothingBeforeLoadOrAfterSave() {
    viewModel.updateRange(DateTimeRange(startDate = day))
    assertEquals(DateTimeRange(), viewModel.uiState.value.form.range)

    viewModel.load()
    viewModel.updateTitle("Run power to the main stage")
    viewModel.save()
    assertTrue(viewModel.uiState.value.isSaved)

    val saved = viewModel.uiState.value.form.range
    viewModel.updateRange(saved.copy(startDate = saved.startDate!!.plusDays(1)))
    assertEquals(saved, viewModel.uiState.value.form.range)
  }

  /** Breaks if saving an edit drops when each assignee took the task. */
  @Test
  fun savingKeepsWhenEachAssigneeTookTheTask() {
    val takenAt = mapOf("me" to ZonedDateTime.of(day, LocalTime.of(7, 0), zone))
    runBlocking { local.editTask("task-1", seeded.copy(takenAt = takenAt)) }
    viewModel.load()
    viewModel.updateTitle("Run power to the main stage")

    viewModel.save()

    assertEquals(takenAt, stored().takenAt)
  }

  /** Breaks if saving an edit drops the pin of the task on the site plan. */
  @Test
  fun savingKeepsTheSpot() {
    val pinned = seeded.copy(spot = TaskSpot.at(2.5, -7.0))
    runBlocking { local.editTask("task-1", pinned) }
    viewModel.load()
    viewModel.updateTitle("Run power to the main stage")

    viewModel.save()

    assertEquals(TaskSpot.at(2.5, -7.0), stored().spot)
  }
}

/** Tests of the rules of [EditTaskUiState], without a ViewModel. */
class EditTaskUiStateTest {
  private val zone = ZoneId.of("Europe/Zurich")
  // Tomorrow, so that the days are always ahead.
  private val day = LocalDate.now(zone).plusDays(1)
  private val bare =
      Task(taskId = "task-1", eventId = "event-1", title = "Run", ownerId = "owner-1")
  private val untouched =
      EditTaskUiState(
          task = bare,
          form = TaskFormState(title = "Run", zone = zone),
          isLoading = false,
      )
  private val edited = untouched.copy(form = untouched.form.copy(query = "Stage"))

  /** Breaks if a fresh state cannot edit, so the screen leaves before the task is loaded. */
  @Test
  fun aFreshStateCanEdit() {
    assertTrue(EditTaskUiState().canEdit)
  }

  /** Breaks if canSave ignores canEdit, so a user who may not edit can still press "Save". */
  @Test
  fun aStateThatCannotEditCannotSave() {
    assertTrue(edited.canSave)
    assertFalse(edited.copy(canEdit = false).canSave)
  }

  /** Breaks if a task without times or estimate does not match an empty form. */
  @Test
  fun aTaskWithoutTimesOrEstimateMatchesAnEmptyForm() {
    assertFalse(untouched.hasChanges)
    assertTrue(edited.hasChanges)
    assertTrue(edited.canSave)
  }

  /** Breaks if a state without a task reports changes, can be saved, or builds a task. */
  @Test
  fun aStateWithoutATaskHasNoChangesAndBuildsNoTask() {
    val empty = EditTaskUiState()

    assertFalse(empty.hasChanges)
    assertNull(empty.maxAssignError)
    assertFalse(empty.canSave)
    assertThrows(IllegalArgumentException::class.java) { empty.toTask() }
  }

  /** Breaks if a field that breaks a rule of the Create task form can still be saved. */
  @Test
  fun eachInvalidFieldBlocksSave() {
    val invalid =
        listOf(
            edited.form.copy(title = " ", titleEdited = true),
            edited.form.copy(
                range = edited.form.range.copy(startDate = day, endDate = day.minusDays(1))
            ),
            edited.form.copy(estimatedMinutes = "0"),
        )

    invalid.forEach { form ->
      val state = edited.copy(form = form)
      assertFalse(state.canSave)
      assertThrows(IllegalArgumentException::class.java) { state.toTask() }
    }
  }

  /**
   * Breaks if a running or finished save can start again, or a saved form asks to confirm a
   * discard.
   */
  @Test
  fun aSavingOrSavedStateCannotSave() {
    assertFalse(edited.copy(isSaving = true).canSave)
    assertFalse(edited.copy(isSaved = true).canSave)
    assertFalse(edited.copy(isSaved = true).needsDiscardConfirmation)
  }
}
