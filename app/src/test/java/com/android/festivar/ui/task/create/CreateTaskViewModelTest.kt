// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
package com.android.festivar.ui.task.create

import android.os.Looper
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.R
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepository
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
import com.android.festivar.model.task.TasksRepository
import com.android.festivar.model.task.TasksRepositoryLocal
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepository
import com.android.festivar.model.user.UsersRepositoryLocal
import com.android.festivar.ui.components.datetime.DateTimeRange
import com.android.festivar.ui.components.forms.FieldError
import com.android.festivar.ui.components.map.LocationSearchState
import com.android.festivar.ui.task.MAX_ESTIMATED_MINUTES
import com.android.festivar.ui.task.MAX_MAX_ASSIGN
import com.android.festivar.ui.task.MIN_MAX_ASSIGN
import com.android.festivar.ui.task.TaskFormState
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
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

@RunWith(AndroidJUnit4::class)
class CreateTaskViewModelTest {
  // FAKE: a real, working repository that keeps the tasks in memory instead of Firebase. The tests
  // read the saved tasks back from it. There is no mock in this file: nothing checks that a method
  // was called, the tests check the state and what was stored.
  private val repository = TasksRepositoryLocal()
  private val zone = ZoneId.of("Europe/Zurich")
  // Tomorrow, so that no end is in the past (OUTDATED) when that is not what a test checks.
  private val day = LocalDate.now(zone).plusDays(1)

  // The data repository also adds the task to its event and to its owner, so both must exist.
  // Both owners can create a task: owner-1 owns the event and owner-2 is a team lead.
  private val owner1 = User("owner-1", joinedEvents = listOf("event-1"))
  private val owner2 = User("owner-2", joinedEvents = listOf("event-1"))
  private val event =
      Event(
          eventId = "event-1",
          ownerId = owner1.uid,
          title = "Summer festival",
          members = listOf(owner1, owner2),
          roles = mapOf(owner1.uid to Role.OWNER, owner2.uid to Role.TEAM_LEAD),
          startDate = day.atStartOfDay(zone),
          endDate = day.plusDays(2).atStartOfDay(zone),
      )
  private val eventsRepository = EventsRepositoryLocal(listOf(event))
  private val usersRepository = UsersRepositoryLocal(listOf(owner1, owner2))

  // A member of the event besides its owner, whose role the role tests choose.
  private val member = User("member-1", joinedEvents = listOf("event-1"))

  /**
   * A data repository where [member] has [role] in the event, and its own events and tasks, so that
   * each role starts from the same event.
   */
  private fun dataRepositoryWhereTheMemberIs(role: Role, tasks: TasksRepository): DataRepository =
      DataRepositoryLocal(
          authRepository = FakeAuthRepository(),
          tasksRepository = tasks,
          eventsRepository =
              EventsRepositoryLocal(
                  listOf(
                      event.copy(
                          members = event.members + member,
                          roles = event.roles + (member.uid to role),
                      )
                  )
              ),
          usersRepository = UsersRepositoryLocal(listOf(owner1, owner2, member)),
      )

  /** A data repository storing the tasks in [repository], whose events are [events]. */
  private fun dataRepositoryWithEvents(events: EventsRepository): DataRepository =
      DataRepositoryLocal(
          authRepository = FakeAuthRepository(),
          tasksRepository = repository,
          eventsRepository = events,
          usersRepository = usersRepository,
      )

  /** A data repository storing the tasks in [tasks], and the event and the owners above. */
  private fun dataRepository(tasks: TasksRepository): DataRepository =
      DataRepositoryLocal(
          authRepository = FakeAuthRepository(),
          tasksRepository = tasks,
          eventsRepository = eventsRepository,
          usersRepository = usersRepository,
      )

  private val viewModel =
      CreateTaskViewModel("event-1", "owner-1", dataRepository(repository), zone = zone)

  private fun savedTasks(): List<Task> = runBlocking { repository.getAllTasks("event-1") }

  /**
   * Breaks if a setter does not keep the typed value, or the dates and times are not read in the
   * form's zone.
   */
  @Test
  fun updates_areReflectedInState() {
    viewModel.updateTitle("Run power to stage")
    viewModel.updateDescription("Blue crate")
    viewModel.updateLocation("Stage")
    viewModel.updateRange(
        viewModel.uiState.value.form.range.copy(
            startDate = day,
            startTime = LocalTime.of(9, 30),
            endDate = day,
            endTime = LocalTime.of(9, 50),
        )
    )

    val state = viewModel.uiState.value
    assertEquals("Run power to stage", state.form.title)
    assertEquals("Blue crate", state.form.description)
    assertEquals("Stage", state.form.query)
    assertEquals(day.atTime(9, 30).atZone(zone), state.form.startDateTime)
    assertEquals(day.atTime(9, 50).atZone(zone), state.form.endDateTime)
  }

  /** Breaks if an untouched form counts as changed. */
  @Test
  fun hasChanges_isFalseForAnUntouchedForm() {
    assertFalse(viewModel.uiState.value.form.hasChanges)
  }

  /** Breaks if editing a field does not count as a change. */
  @Test
  fun hasChanges_isTrueOnceAFieldIsEdited() {
    viewModel.updateLocation("Stage")

    assertTrue(viewModel.uiState.value.form.hasChanges)
  }

  /** Breaks if a chosen day no longer counts as a change, so back would drop it unasked. */
  @Test
  fun hasChanges_isTrueOnceADayIsChosen() {
    viewModel.updateRange(DateTimeRange(startDate = day, endDate = day))

    assertTrue(viewModel.uiState.value.form.hasChanges)
    assertTrue(viewModel.uiState.value.needsDiscardConfirmation)
  }

  /** Breaks if choosing a priority does not count as a change. */
  @Test
  fun hasChanges_isTrueOnceANewFieldIsEdited() {
    viewModel.updatePriority(Priority.LOW)
    assertTrue(viewModel.uiState.value.form.hasChanges)
  }

  /** Breaks if setting the priority back to NONE still counts as a change. */
  @Test
  fun hasChanges_returnsToFalseWhenThePriorityIsRevertedToNone() {
    viewModel.updatePriority(Priority.HIGH)
    assertTrue(viewModel.uiState.value.form.hasChanges)
    assertTrue(viewModel.uiState.value.needsDiscardConfirmation)

    viewModel.updatePriority(Priority.NONE)

    assertFalse(viewModel.uiState.value.form.hasChanges)
    assertFalse(viewModel.uiState.value.needsDiscardConfirmation)
  }

  /**
   * Breaks if changing the people needed or the estimated time does not count as a change, or going
   * back to the default does.
   */
  @Test
  fun hasChanges_isTrueOnceThePeopleNeededOrTheEstimatedTimeChange() {
    viewModel.incrementMaxAssign()
    assertTrue(viewModel.uiState.value.form.hasChanges)

    viewModel.decrementMaxAssign() // Back to the default.
    assertFalse(viewModel.uiState.value.form.hasChanges)

    viewModel.updateEstimatedMinutes("30")
    assertTrue(viewModel.uiState.value.form.hasChanges)
  }

  /**
   * Breaks if a discard asks for confirmation on an untouched or created form, or not on an edited
   * one.
   */
  @Test
  fun needsDiscardConfirmation_isTrueOnlyWhileAnEditedFormIsNotCreated() {
    assertFalse(viewModel.uiState.value.needsDiscardConfirmation)

    viewModel.updateTitle("Run power to stage")
    assertTrue(viewModel.uiState.value.needsDiscardConfirmation)

    viewModel.createTask()
    assertTrue(viewModel.uiState.value.isCreated)
    assertFalse(viewModel.uiState.value.needsDiscardConfirmation)
  }

  /**
   * Breaks if creating does not store the task in its event, or turns the typed location into one.
   */
  @Test
  fun createTask_savesTaskInTheEvent() {
    viewModel.updateTitle("Run power to stage")
    viewModel.updateLocation("Stage, north corner")

    viewModel.createTask()

    val saved = savedTasks().single()
    assertEquals("Run power to stage", saved.title)
    assertNull(saved.location)
    assertEquals("event-1", saved.eventId)
    assertTrue(viewModel.uiState.value.isCreated)
    assertFalse(viewModel.uiState.value.isSaving)
    assertNull(viewModel.uiState.value.errorMsg)
  }

  /**
   * Breaks if the created state carries no id, or an id other than the stored task's, so the
   * details would open on a task that does not exist.
   */
  @Test
  fun createTask_reportsTheIdOfTheStoredTask() {
    viewModel.updateTitle("Run power to stage")
    assertNull(viewModel.uiState.value.createdTaskId)

    viewModel.createTask()

    assertEquals(savedTasks().single().taskId, viewModel.uiState.value.createdTaskId)
  }

  private val vidy = Location("Parc de Vidy, Lausanne", GeoPosition(46.5137, 6.6012))

  /** A view model whose place search is a fake that only finds [vidy]. */
  private fun viewModelFindingVidy() =
      CreateTaskViewModel(
          "event-1",
          "owner-1",
          dataRepository(repository),
          zone = zone,
          locationRepository = LocationRepository { listOf(vidy) },
      )

  /** Breaks if a suggested place that is chosen is not saved with its name and position. */
  @Test
  fun createTask_savesTheChosenPlaceWithItsPosition() {
    val viewModel = viewModelFindingVidy()
    viewModel.updateTitle("Run power to stage")
    viewModel.updateLocation("Vidy")
    // Much longer than the debounce of the search.
    shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(5))
    val suggestions = viewModel.locationSuggestions.value as LocationSearchState.Results

    viewModel.selectLocation(suggestions.locations.single())
    viewModel.createTask()

    assertEquals(vidy, savedTasks().single().location)
  }

  /** Breaks if a text typed without choosing a suggested place is given a position. */
  @Test
  fun createTask_withATypedTextWithoutAChosenPlace_savesNoPlace() {
    val viewModel = viewModelFindingVidy()
    viewModel.updateTitle("Run power to stage")
    viewModel.updateLocation(vidy.name)
    shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(5))

    viewModel.createTask()

    assertNull(savedTasks().single().location)
  }

  /** Breaks if a location is required to create a task. */
  @Test
  fun createTask_withoutLocation_stillCreatesTheTask() {
    viewModel.updateTitle("Run power to stage")

    viewModel.createTask()

    assertNull(savedTasks().single().location)
    assertTrue(viewModel.uiState.value.isCreated)
  }

  /** Breaks if the created task is not owned by the signed-in user. */
  @Test
  fun createTask_makesTheSignedInUserTheOwner() {
    viewModel.updateTitle("Run power to stage")

    viewModel.createTask()

    assertEquals("owner-1", savedTasks().single().ownerId)
    assertTrue(viewModel.uiState.value.isCreated)
  }

  /**
   * Breaks if the created task is not linked to its event and its owner, or is given to another
   * member.
   */
  @Test
  fun createTask_addsTheTaskToTheEventAndToTheOwner() {
    viewModel.updateTitle("Run power to stage")

    viewModel.createTask()

    val taskId = savedTasks().single().taskId
    val event = runBlocking { eventsRepository.getEvent("event-1") }
    assertEquals(listOf(taskId), event.tasks.map { it.taskId })
    assertEquals(listOf(taskId), runBlocking { usersRepository.getUser("owner-1") }.tasksAssigned)
    // Only the owner gets the task: the other member of the event is not touched.
    assertTrue(runBlocking { usersRepository.getUser("owner-2") }.tasksAssigned.isEmpty())
  }

  /** Breaks if a task is saved in an event that does not exist, or no save error is shown. */
  @Test
  fun createTask_inAnEventThatDoesNotExist_savesNothingAndShowsTheSaveError() {
    val vm = CreateTaskViewModel("unknown-event", "owner-1", dataRepository(repository))
    vm.updateTitle("Run power to stage")

    vm.createTask()

    assertTrue(runBlocking { repository.getAllTasks("unknown-event") }.isEmpty())
    assertFalse(vm.uiState.value.isCreated)
    assertEquals(R.string.create_task_error_save_failed, vm.uiState.value.errorMsg)
  }

  /** Breaks if toTask does not set the given owner. */
  @Test
  fun toTask_carriesTheOwner() {
    val form = TaskFormState(title = "Run power to stage")

    assertEquals("owner-1", form.toTask("t1", "e1", "owner-1").ownerId)
  }

  /** Breaks if toTask accepts a blank owner. */
  @Test
  fun toTask_refusesABlankOwner() {
    val form = TaskFormState(title = "Run power to stage")

    assertThrows(IllegalArgumentException::class.java) { form.toTask("t1", "e1", " ") }
  }

  /** Breaks if a retry after a failed save loses the owner of the task. */
  @Test
  fun createTask_retryAfterAFailedSave_keepsTheOwner() {
    val repo = StoredThenFailed()
    val vm = CreateTaskViewModel("event-1", "owner-1", dataRepository(repo))
    vm.updateTitle("Run power to stage")

    vm.createTask()
    vm.createTask()

    assertEquals("owner-1", runBlocking { repo.local.getAllTasks("event-1") }.single().ownerId)
  }

  /** Breaks if a task with a blank title is saved. */
  @Test
  fun createTask_withBlankTitle_savesNothing() {
    viewModel.createTask()

    assertTrue(savedTasks().isEmpty())
    assertFalse(viewModel.uiState.value.isCreated)
  }

  /** Breaks if a task ending before its start is saved, or no error is shown. */
  @Test
  fun createTask_withEndBeforeStart_savesNothing() {
    viewModel.updateTitle("Run power to stage")
    viewModel.updateRange(
        viewModel.uiState.value.form.range.copy(startDate = day, endDate = day.minusDays(1))
    )

    viewModel.createTask()

    assertTrue(savedTasks().isEmpty())
    assertEquals(FieldError.END_BEFORE_START, viewModel.uiState.value.form.endDateError)
  }

  /**
   * Breaks if the title error shows before the title is edited, or stays once it is filled again.
   */
  @Test
  fun titleError_appearsOnlyAfterTheTitleIsEditedToBlank() {
    assertNull(viewModel.uiState.value.form.titleError)

    viewModel.updateTitle("Run power to stage")
    assertNull(viewModel.uiState.value.form.titleError)

    viewModel.updateTitle("")
    assertEquals(FieldError.EMPTY_TITLE, viewModel.uiState.value.form.titleError)

    viewModel.updateTitle("Run")
    assertNull(viewModel.uiState.value.form.titleError)
  }

  /** Breaks if updateRange does not store the whole range in the form. */
  @Test
  fun updateRange_storesTheWholeRange() {
    val range = DateTimeRange(day, LocalTime.of(9, 30), day, LocalTime.of(9, 50))

    viewModel.updateRange(range)

    assertEquals(range, viewModel.uiState.value.form.range)
  }

  /** Breaks if a failed save shows no error, keeps saving, or cannot be retried. */
  @Test
  fun createTask_whenRepositoryFails_exposesErrorAndAllowsRetry() {
    // STUB: a fake whose addTask always fails with a fixed error, to test how the ViewModel reacts.
    val failing =
        object : TasksRepository by TasksRepositoryLocal() {
          override suspend fun addTask(task: Task) = throw IllegalStateException("offline")
        }
    val vm = CreateTaskViewModel("event-1", "owner-1", dataRepository(failing))
    vm.updateTitle("Run power to stage")

    vm.createTask()

    val state = vm.uiState.value
    assertEquals(R.string.create_task_error_save_failed, state.errorMsg)
    assertFalse(state.isCreated)
    assertFalse(state.isSaving)
    assertTrue(state.canCreate)
  }

  /** Breaks if a second tap during a save saves the task twice. */
  @Test
  fun createTask_whileASaveIsRunning_isIgnored() {
    val gate = CompletableDeferred<Unit>()
    val local = TasksRepositoryLocal()
    var addCalls = 0
    // FAKE with a gate: it saves like TasksRepositoryLocal, but only once the test opens the gate,
    // so the ViewModel stays "saving". It also counts the calls to addTask (a hand-written spy).
    val slow =
        object : TasksRepository by local {
          override suspend fun addTask(task: Task) {
            addCalls++
            gate.await()
            local.addTask(task)
          }
        }
    val vm = CreateTaskViewModel("event-1", "owner-1", dataRepository(slow))
    vm.updateTitle("Run power to stage")

    vm.createTask()
    assertTrue(vm.uiState.value.isSaving)
    vm.createTask()
    gate.complete(Unit)
    shadowOf(Looper.getMainLooper()).idle()

    assertEquals(1, addCalls)
    assertEquals(1, runBlocking { local.getAllTasks("event-1") }.size)
    assertTrue(vm.uiState.value.isCreated)
    assertFalse(vm.uiState.value.isSaving)
  }

  /** Breaks if typing during a save changes the task that is saved. */
  @Test
  fun createTask_editsDuringTheSave_doNotChangeTheSavedTask() {
    val gate = CompletableDeferred<Unit>()
    val local = TasksRepositoryLocal()
    // FAKE with a gate: it saves like TasksRepositoryLocal, but only once the test opens the gate.
    val slow =
        object : TasksRepository by local {
          override suspend fun addTask(task: Task) {
            gate.await()
            local.addTask(task)
          }
        }
    val vm = CreateTaskViewModel("event-1", "owner-1", dataRepository(slow))
    vm.updateTitle("Run power to stage")

    vm.createTask()
    vm.updateTitle("Something else")
    gate.complete(Unit)
    shadowOf(Looper.getMainLooper()).idle()

    assertEquals("Run power to stage", runBlocking { local.getAllTasks("event-1") }.single().title)
  }

  /**
   * Breaks if a failed save reports a created task, which would open the details of nothing, or if
   * the retry does not save the task once, clear the error and report the id of the stored task.
   */
  @Test
  fun createTask_afterAFailure_succeedsOnRetryAndClearsTheError() {
    val local = TasksRepositoryLocal()
    var failing = true
    // FAKE that can fail on demand: it works like TasksRepositoryLocal, but fails while `failing`
    // is true. The test turns it off to simulate a retry that works.
    val flaky =
        object : TasksRepository by local {
          override suspend fun addTask(task: Task) {
            if (failing) throw IllegalStateException("offline")
            local.addTask(task)
          }
        }
    val vm = CreateTaskViewModel("event-1", "owner-1", dataRepository(flaky))
    vm.updateTitle("Run power to stage")

    vm.createTask()
    assertEquals(R.string.create_task_error_save_failed, vm.uiState.value.errorMsg)
    assertNull(vm.uiState.value.createdTaskId)

    failing = false
    vm.createTask()

    val state = vm.uiState.value
    // single() also fails if the retry stored the task twice
    val storedId = runBlocking { local.getAllTasks("event-1") }.single().taskId
    assertNull(state.errorMsg)
    assertEquals(storedId, state.createdTaskId)
    assertFalse(state.isSaving)
  }

  /** Breaks if a cancelled save shows an error or keeps saving. */
  @Test
  fun createTask_whenTheSaveIsCancelled_doesNotReportAnError() {
    // STUB: its addTask always throws a CancellationException, as when the coroutine is cancelled.
    val cancelled =
        object : TasksRepository by TasksRepositoryLocal() {
          override suspend fun addTask(task: Task) = throw CancellationException("cancelled")
        }
    val vm = CreateTaskViewModel("event-1", "owner-1", dataRepository(cancelled))
    vm.updateTitle("Run power to stage")

    vm.createTask()

    assertNull(vm.uiState.value.errorMsg)
    assertFalse(vm.uiState.value.isCreated)
    assertFalse(vm.uiState.value.isSaving)
  }

  // A repository whose first save is stored but reported as failed, and whose first read fails
  // too (the app is offline). The retry must reuse the task id: the stored task is found, and
  // nothing is saved twice.
  private class StoredThenFailed(val local: TasksRepositoryLocal = TasksRepositoryLocal()) :
      TasksRepository by local {
    var firstAdd = true
    var firstGet = true

    override suspend fun addTask(task: Task) {
      local.addTask(task)
      if (firstAdd) {
        firstAdd = false
        throw IllegalStateException("lost the answer")
      }
    }

    override suspend fun getTask(taskId: String): Task {
      if (firstGet) {
        firstGet = false
        throw IllegalStateException("offline")
      }
      return local.getTask(taskId)
    }
  }

  // FAKE whose every save stores the task, then reports a failure, as when the answer is lost.
  // Unlike StoredThenFailed, its reads work, so the check right after the failure finds the task.
  private class AnswerLost(val local: TasksRepositoryLocal = TasksRepositoryLocal()) :
      TasksRepository by local {
    override suspend fun addTask(task: Task) {
      local.addTask(task)
      throw IllegalStateException("lost the answer")
    }
  }

  /** Breaks if a retry after a save that was stored but reported failed saves the task twice. */
  @Test
  fun createTask_retryAfterAStoredButFailedSave_reusesTheTaskId() {
    val repo = StoredThenFailed()
    val vm = CreateTaskViewModel("event-1", "owner-1", dataRepository(repo))
    vm.updateTitle("Run power to stage")

    vm.createTask()
    assertEquals(R.string.create_task_error_save_failed, vm.uiState.value.errorMsg)
    vm.createTask()

    assertEquals(1, runBlocking { repo.local.getAllTasks("event-1") }.size)
    assertTrue(vm.uiState.value.isCreated)
    assertNull(vm.uiState.value.errorMsg)
  }

  /** Breaks if a retry after editing the form does not update the task already stored. */
  @Test
  fun createTask_retryAfterEditingTheForm_updatesTheStoredTask() {
    val repo = StoredThenFailed()
    val vm = CreateTaskViewModel("event-1", "owner-1", dataRepository(repo))
    vm.updateTitle("Run power to stage")
    vm.createTask()

    vm.updateTitle("Run power to the main stage")
    vm.createTask()

    val saved = runBlocking { repo.local.getAllTasks("event-1") }.single()
    assertEquals("Run power to the main stage", saved.title)
    assertTrue(vm.uiState.value.isCreated)
  }

  /** Breaks if a retry finding the task already stored does not link it to its event and owner. */
  @Test
  fun createTask_retryAfterAStoredButFailedSave_linksTheTaskToTheEventAndTheOwner() {
    val repo = StoredThenFailed()
    val vm = CreateTaskViewModel("event-1", "owner-1", dataRepository(repo))
    vm.updateTitle("Run power to stage")
    vm.createTask()
    val taskId = runBlocking { repo.local.getAllTasks("event-1") }.single().taskId
    // The failed save stopped after the task: neither the event nor the owner list it yet.
    assertTrue(runBlocking { eventsRepository.getEvent("event-1") }.tasks.isEmpty())

    vm.createTask()

    val event = runBlocking { eventsRepository.getEvent("event-1") }
    assertEquals(listOf(taskId), event.tasks.map { it.taskId })
    assertEquals(listOf(taskId), runBlocking { usersRepository.getUser("owner-1") }.tasksAssigned)
    assertTrue(vm.uiState.value.isCreated)
    assertNull(vm.uiState.value.errorMsg)
  }

  /**
   * Breaks if a save stored but reported failed is not completed at once when the check finds the
   * task.
   */
  @Test
  fun createTask_storedButFailedSave_linksTheTaskWithoutARetry() {
    val repo = AnswerLost()
    val vm = CreateTaskViewModel("event-1", "owner-1", dataRepository(repo))
    vm.updateTitle("Run power to stage")

    vm.createTask()

    val taskId = runBlocking { repo.local.getAllTasks("event-1") }.single().taskId
    val event = runBlocking { eventsRepository.getEvent("event-1") }
    assertEquals(listOf(taskId), event.tasks.map { it.taskId })
    assertEquals(listOf(taskId), runBlocking { usersRepository.getUser("owner-1") }.tasksAssigned)
    assertTrue(vm.uiState.value.isCreated)
  }

  /**
   * Breaks if the "stored despite the failure" branch finishes without the id of the task, so that
   * save would open no details.
   */
  @Test
  fun createTask_storedButFailedSave_reportsTheIdOfTheStoredTask() {
    val repo = AnswerLost()
    val vm = CreateTaskViewModel("event-1", "owner-1", dataRepository(repo))
    vm.updateTitle("Run power to stage")

    vm.createTask()

    val taskId = runBlocking { repo.local.getAllTasks("event-1") }.single().taskId
    assertEquals(taskId, vm.uiState.value.createdTaskId)
  }

  /**
   * Breaks if a repair failing halfway shows no error, or the retry links the task to its owner
   * twice or not at all.
   */
  @Test
  fun createTask_whenTheRepairFailsHalfway_showsTheErrorAndTheRetryCompletesIt() {
    val repo = AnswerLost()
    var userWriteFails = true
    // FAKE whose user writes fail while userWriteFails is true, as when the app goes offline.
    val flakyUsers =
        object : UsersRepository by usersRepository {
          override suspend fun editUser(uId: String, newValue: User) {
            if (userWriteFails) throw IllegalStateException("offline")
            usersRepository.editUser(uId, newValue)
          }
        }
    val data =
        DataRepositoryLocal(
            authRepository = FakeAuthRepository(),
            tasksRepository = repo,
            eventsRepository = eventsRepository,
            usersRepository = flakyUsers,
        )
    val vm = CreateTaskViewModel("event-1", "owner-1", data)
    vm.updateTitle("Run power to stage")

    vm.createTask()

    val taskId = runBlocking { repo.local.getAllTasks("event-1") }.single().taskId
    assertEquals(R.string.create_task_error_save_failed, vm.uiState.value.errorMsg)
    assertFalse(vm.uiState.value.isCreated)
    // The repair linked the event before the owner's write failed.
    val event = runBlocking { eventsRepository.getEvent("event-1") }
    assertEquals(listOf(taskId), event.tasks.map { it.taskId })
    assertTrue(runBlocking { usersRepository.getUser("owner-1") }.tasksAssigned.isEmpty())

    userWriteFails = false
    vm.createTask()

    assertTrue(vm.uiState.value.isCreated)
    assertNull(vm.uiState.value.errorMsg)
    val eventAfter = runBlocking { eventsRepository.getEvent("event-1") }
    assertEquals(listOf(taskId), eventAfter.tasks.map { it.taskId })
    assertEquals(listOf(taskId), runBlocking { usersRepository.getUser("owner-1") }.tasksAssigned)
  }

  /** Breaks if the ViewModel accepts a blank event id. */
  @Test
  fun blankEventId_isRefused() {
    assertThrows(IllegalArgumentException::class.java) {
      CreateTaskViewModel(" ", "owner-1", dataRepository(repository))
    }
  }

  /** Breaks if the priority, the people needed or the estimated time are not saved. */
  @Test
  fun createTask_savesTheOptionalFields() {
    viewModel.updateTitle("Run power to stage")
    viewModel.updatePriority(Priority.URGENT)
    repeat(2) { viewModel.incrementMaxAssign() }
    viewModel.updateEstimatedMinutes("90")

    viewModel.createTask()

    val saved = savedTasks().single()
    assertEquals(Priority.URGENT, saved.priority)
    assertEquals(3, saved.maxAssign)
    assertEquals(Duration.ofMinutes(90), saved.estimatedTime)
  }

  /**
   * Breaks if a task without optional fields does not get the default priority, people needed and
   * estimate.
   */
  @Test
  fun createTask_withoutOptionalFields_usesTheDefaults() {
    viewModel.updateTitle("Run power to stage")

    viewModel.createTask()

    val saved = savedTasks().single()
    assertEquals(Priority.NONE, saved.priority)
    assertEquals(1, saved.maxAssign)
    assertNull(saved.estimatedTime)
  }

  /** Breaks if incrementMaxAssign does not add exactly one. */
  @Test
  fun incrementMaxAssign_addsOneEachTime() {
    viewModel.incrementMaxAssign()
    assertEquals(2, viewModel.uiState.value.form.maxAssign)

    viewModel.incrementMaxAssign()
    assertEquals(3, viewModel.uiState.value.form.maxAssign)
  }

  /**
   * Breaks if a huge number of people crashes the creation (#1124): the largest Int typed, then a
   * tap on plus, used to wrap to a negative number that Task refuses outside any try.
   */
  @Test
  fun createTask_survivesTheLargestNumberOfPeopleTypedThenPlus() {
    viewModel.updateTitle("Run power to stage")
    viewModel.updateMaxAssign(Int.MAX_VALUE.toString())
    viewModel.incrementMaxAssign()

    viewModel.createTask()

    assertTrue(viewModel.uiState.value.isCreated)
    assertEquals(MIN_MAX_ASSIGN, savedTasks().single().maxAssign)
  }

  /**
   * Breaks if emptying the people needed, or typing 0, keeps the number of before in the form: the
   * task was then created with a number the field no longer showed.
   */
  @Test
  fun createTask_isRefusedOnceThePeopleNeededAreEmptiedOrZero() {
    listOf("", "0").forEach { typed ->
      viewModel.updateTitle("Run power to stage")
      viewModel.updateMaxAssign("5")

      viewModel.updateMaxAssign(typed)

      val state = viewModel.uiState.value
      assertEquals(
          "after typing '$typed'",
          FieldError.PEOPLE_OUT_OF_RANGE,
          state.form.maxAssignError,
      )
      assertFalse("after typing '$typed'", state.canCreate)
      viewModel.createTask()
      assertTrue("after typing '$typed'", savedTasks().isEmpty())
    }
  }

  /** Breaks if plus at the maximum goes past it, or a task with the maximum cannot be created. */
  @Test
  fun createTask_savesTheMaximumNumberOfPeopleAfterPlusAtTheMaximum() {
    viewModel.updateTitle("Run power to stage")
    viewModel.updateMaxAssign(MAX_MAX_ASSIGN.toString())
    viewModel.incrementMaxAssign()

    viewModel.createTask()

    assertEquals(MAX_MAX_ASSIGN, savedTasks().single().maxAssign)
  }

  /**
   * Breaks if a form holding a number of people out of range is valid, shows no error, or lets
   * toTask reach Task with it.
   */
  @Test
  fun aNumberOfPeopleOutOfRangeIsAnErrorAndMakesTheFormInvalid() {
    val valid = TaskFormState(title = "Run power to stage", maxAssign = MAX_MAX_ASSIGN)
    assertNull(valid.maxAssignError)
    assertTrue(valid.isValid)

    listOf(MAX_MAX_ASSIGN + 1, Int.MAX_VALUE, 0, Int.MIN_VALUE).forEach { people ->
      val form = valid.copy(maxAssign = people)

      assertEquals("with $people", FieldError.PEOPLE_OUT_OF_RANGE, form.maxAssignError)
      assertFalse("with $people", form.isValid)
      assertFalse("with $people", CreateTaskUiState(form).canCreate)
    }
  }

  /** Breaks if decrementMaxAssign does not remove exactly one. */
  @Test
  fun decrementMaxAssign_removesOneEachTime() {
    repeat(3) { viewModel.incrementMaxAssign() }

    viewModel.decrementMaxAssign()
    assertEquals(3, viewModel.uiState.value.form.maxAssign)

    viewModel.decrementMaxAssign()
    assertEquals(2, viewModel.uiState.value.form.maxAssign)
  }

  /** Breaks if decrementMaxAssign goes below MIN_MAX_ASSIGN, or makes the form invalid. */
  @Test
  fun decrementMaxAssign_stopsAtTheMinimum() {
    viewModel.updateTitle("Run power to stage")

    repeat(3) { viewModel.decrementMaxAssign() }

    assertEquals(MIN_MAX_ASSIGN, viewModel.uiState.value.form.maxAssign)
    assertTrue(viewModel.uiState.value.canCreate) // Never invalid: nothing to fix.
  }

  /** Breaks if the people needed can change once the task is created. */
  @Test
  fun maxAssign_isIgnoredOnceTheTaskIsCreated() {
    viewModel.updateTitle("Run power to stage")
    viewModel.incrementMaxAssign()
    viewModel.createTask()
    assertTrue(viewModel.uiState.value.isCreated)

    viewModel.incrementMaxAssign()
    viewModel.decrementMaxAssign()

    assertEquals(2, viewModel.uiState.value.form.maxAssign)
  }

  /** Breaks if the estimated minutes keep a character that is not a digit. */
  @Test
  fun estimatedMinutes_dropsAnythingButDigits() {
    viewModel.updateEstimatedMinutes("-5.5")

    assertEquals("55", viewModel.uiState.value.form.estimatedMinutes)
  }

  /** Breaks if an estimate of zero minutes is accepted, or an empty one is an error. */
  @Test
  fun estimatedTime_ofZeroMinutes_isAnError() {
    viewModel.updateTitle("Run power to stage")
    viewModel.updateEstimatedMinutes("0")

    assertEquals(FieldError.INVALID_ESTIMATED_TIME, viewModel.uiState.value.form.estimatedTimeError)
    assertFalse(viewModel.uiState.value.canCreate)

    viewModel.updateEstimatedMinutes("")

    assertNull(viewModel.uiState.value.form.estimatedTimeError)
    assertTrue(viewModel.uiState.value.canCreate)
  }

  /**
   * Breaks if the estimated minutes keep more digits than fit in an Int, or if a time that long is
   * accepted: stored in nanoseconds it leaves the range of a Long.
   */
  @Test
  fun estimatedMinutes_keepsOnlyTheFirstDigitsAndRefusesATimeThatLong() {
    viewModel.updateTitle("Run power to stage")
    viewModel.updateEstimatedMinutes("99999999999")

    assertEquals("999999999", viewModel.uiState.value.form.estimatedMinutes)
    assertEquals(
        FieldError.TOO_LONG_ESTIMATED_TIME,
        viewModel.uiState.value.form.estimatedTimeError,
    )
    assertFalse(viewModel.uiState.value.canCreate)
    viewModel.createTask()
    assertTrue(savedTasks().isEmpty())
  }

  /**
   * Breaks if the longest estimated time is refused or cannot be stored in nanoseconds, or if one
   * minute more is accepted.
   */
  @Test
  fun estimatedTime_isAcceptedUpToTheMaximumAndRefusedAbove() {
    viewModel.updateTitle("Run power to stage")
    viewModel.updateEstimatedMinutes((MAX_ESTIMATED_MINUTES + 1).toString())

    assertEquals(
        FieldError.TOO_LONG_ESTIMATED_TIME,
        viewModel.uiState.value.form.estimatedTimeError,
    )
    assertFalse(viewModel.uiState.value.canCreate)

    viewModel.updateEstimatedMinutes(MAX_ESTIMATED_MINUTES.toString())

    assertNull(viewModel.uiState.value.form.estimatedTimeError)
    viewModel.createTask()
    val saved = savedTasks().single().estimatedTime
    assertEquals(Duration.ofMinutes(MAX_ESTIMATED_MINUTES.toLong()), saved)
    assertEquals(MAX_ESTIMATED_MINUTES * 60_000_000_000L, saved?.toNanos())
  }

  /** Breaks if a save that never ends does not time out with an error and allow a retry. */
  @Test
  fun createTask_whenTheSaveNeverEnds_timesOutAndAllowsRetry() {
    val never = CompletableDeferred<Unit>()
    val hanging =
        object : TasksRepository by TasksRepositoryLocal() {
          override suspend fun addTask(task: Task) = never.await()
        }
    val vm =
        CreateTaskViewModel(
            "event-1",
            "owner-1",
            dataRepository(hanging),
            saveTimeoutMs = 1_000,
        )
    vm.updateTitle("Run power to stage")

    vm.createTask()
    assertTrue(vm.uiState.value.isSaving)
    shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(5))

    assertEquals(R.string.create_task_error_save_failed, vm.uiState.value.errorMsg)
    assertFalse(vm.uiState.value.isSaving)
    assertTrue(vm.uiState.value.canCreate)
  }

  /** Breaks if the form can be edited once the task is created. */
  @Test
  fun updates_afterTheTaskIsCreated_areIgnored() {
    viewModel.updateTitle("Run power to stage")
    viewModel.createTask()

    viewModel.updateTitle("Something else")

    assertEquals("Run power to stage", viewModel.uiState.value.form.title)
  }

  /** Breaks if creating again after a success saves a second task. */
  @Test
  fun createTask_afterASuccess_isIgnored() {
    viewModel.updateTitle("Run power to stage")

    viewModel.createTask()
    viewModel.createTask()

    assertEquals(1, savedTasks().size)
  }

  /** Breaks if the range can still change once the task is created. */
  @Test
  fun updateRange_afterTheTaskIsCreated_isIgnored() {
    viewModel.updateTitle("Run power to stage")
    viewModel.createTask()
    assertTrue(viewModel.uiState.value.isCreated)

    viewModel.updateRange(DateTimeRange(startDate = day))
    assertEquals(DateTimeRange(), viewModel.uiState.value.form.range)
  }

  /**
   * Breaks if a role without CAN_CREATE_TASK can create a task or is not refused as soon as the
   * screen opens, or a role with it cannot.
   */
  @Test
  fun eachRole_canCreateATaskOnlyWithThePermission() {
    val expectedCanCreate =
        mapOf(
            Role.VISITOR to false,
            Role.STAFF to false,
            Role.TEAM_LEAD to true,
            Role.STAFF_MANAGER to true,
            Role.ADMIN to true,
        )

    expectedCanCreate.forEach { (role, canCreate) ->
      val tasks = TasksRepositoryLocal()
      val vm =
          CreateTaskViewModel(
              "event-1",
              member.uid,
              dataRepositoryWhereTheMemberIs(role, tasks),
          )
      vm.updateTitle("Run power to stage")
      // The check at the opening alone must send a refused role back, before any tap.
      assertEquals("canActTask at the opening of $role", canCreate, vm.uiState.value.canActTask)

      vm.createTask()

      val state = vm.uiState.value
      assertEquals("canActTask of $role", canCreate, state.canActTask)
      assertEquals("tasks saved by $role", if (canCreate) 1 else 0, tasksOf(tasks).size)
      assertEquals("isCreated of $role", canCreate, state.isCreated)
      // A refused role leaves the screen: it gets no message.
      assertNull("errorMsg of $role", state.errorMsg)
    }
  }

  /**
   * Breaks if a user who is not a member of the event can create a task, or if the check throws or
   * shows an error for them instead of sending them back.
   */
  @Test
  fun aUserWhoIsNotAMember_cannotCreateATaskAndGetsNoError() {
    val vm = CreateTaskViewModel("event-1", "stranger", dataRepository(repository))
    vm.updateTitle("Run power to stage")

    vm.createTask()

    assertFalse(vm.uiState.value.canActTask)
    assertFalse(vm.uiState.value.canCreate)
    assertTrue(savedTasks().isEmpty())
    assertNull(vm.uiState.value.errorMsg)
  }

  /**
   * Breaks if a failed read of the event sends the user back, as a refused role would, instead of
   * showing the check error on the screen.
   */
  @Test
  fun aFailedRoleCheck_showsTheErrorAndKeepsTheUserOnTheScreen() {
    // STUB: every read of the event fails, as when the app is offline.
    val offline =
        object : EventsRepository by eventsRepository {
          override suspend fun getEvent(eventId: String) = throw IllegalStateException("offline")
        }

    val vm = CreateTaskViewModel("event-1", "owner-1", dataRepositoryWithEvents(offline))

    assertTrue(vm.uiState.value.canActTask)
    assertEquals(R.string.create_task_error_permission_check_failed, vm.uiState.value.errorMsg)
  }

  /** Breaks if a role check that never answers keeps the screen waiting with no error. */
  @Test
  fun aRoleCheckThatNeverEnds_timesOutAndShowsTheError() {
    val never = CompletableDeferred<Event>()
    // STUB: the read of the event never answers.
    val hanging =
        object : EventsRepository by eventsRepository {
          override suspend fun getEvent(eventId: String) = never.await()
        }

    val vm =
        CreateTaskViewModel(
            "event-1",
            "owner-1",
            dataRepositoryWithEvents(hanging),
            saveTimeoutMs = 1_000,
        )
    assertNull(vm.uiState.value.errorMsg)
    shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(5))

    assertTrue(vm.uiState.value.canActTask)
    assertEquals(R.string.create_task_error_permission_check_failed, vm.uiState.value.errorMsg)
  }

  /**
   * Breaks if a member whose role is lowered after the screen opened can still create a task at the
   * tap, or is not sent back.
   */
  @Test
  fun createTask_afterTheRoleIsLowered_savesNothingAndSendsTheUserBack() {
    val vm = CreateTaskViewModel("event-1", "owner-2", dataRepository(repository))
    vm.updateTitle("Run power to stage")
    assertTrue(vm.uiState.value.canActTask)

    runBlocking {
      val current = eventsRepository.getEvent("event-1")
      eventsRepository.editEvent("event-1", current.setRole("owner-1", "owner-2", Role.STAFF))
    }
    vm.createTask()

    assertTrue(savedTasks().isEmpty())
    assertFalse(vm.uiState.value.canActTask)
    assertFalse(vm.uiState.value.isCreated)
    assertFalse(vm.uiState.value.isSaving)
    assertNull(vm.uiState.value.errorMsg)
  }

  /** Breaks if a member kicked out after the screen opened can still create a task at the tap. */
  @Test
  fun createTask_afterTheUserIsKicked_savesNothingAndSendsTheUserBack() {
    val vm = CreateTaskViewModel("event-1", "owner-2", dataRepository(repository))
    vm.updateTitle("Run power to stage")

    runBlocking {
      val current = eventsRepository.getEvent("event-1")
      eventsRepository.editEvent("event-1", current.removeMember("owner-2"))
    }
    vm.createTask()

    assertTrue(savedTasks().isEmpty())
    assertFalse(vm.uiState.value.canActTask)
    assertNull(vm.uiState.value.errorMsg)
  }

  private fun tasksOf(tasks: TasksRepository): List<Task> = runBlocking {
    tasks.getAllTasks("event-1")
  }
}

class CreateTaskUiStateTest {
  /** The state of the Create task screen showing this form. */
  private fun TaskFormState.onCreateScreen() = CreateTaskUiState(this)

  private val zone = ZoneId.of("Europe/Zurich")
  // Tomorrow, so that no end is in the past (OUTDATED) when that is not what a test checks.
  private val day = LocalDate.now(zone).plusDays(1)
  private val valid = TaskFormState(title = "Run power to stage", zone = zone)

  /** Breaks if an empty form can be submitted. */
  @Test
  fun emptyForm_cannotBeCreated() {
    assertFalse(CreateTaskUiState().canCreate)
  }

  /** Breaks if a form with a blank title can be submitted. */
  @Test
  fun blankTitle_cannotBeCreated() {
    assertFalse(valid.copy(title = "   ").onCreateScreen().canCreate)
  }

  /** Breaks if a form with only a title cannot be submitted, or shows an error. */
  @Test
  fun titleOnly_canBeCreated() {
    assertTrue(valid.onCreateScreen().canCreate)
    assertNull(valid.titleError)
    assertNull(valid.endDateError)
  }

  /** Breaks if a form can be submitted while it is saving. */
  @Test
  fun whileSaving_cannotBeCreatedAgain() {
    assertFalse(valid.onCreateScreen().copy(isSaving = true).canCreate)
  }

  /** Breaks if a start date without a time does not start at midnight. */
  @Test
  fun dateWithoutTime_startsAtMidnight() {
    assertEquals(
        day.atTime(0, 0).atZone(zone),
        valid.copy(range = valid.range.copy(startDate = day)).startDateTime,
    )
  }

  /**
   * Breaks if an end one minute before the start on the same day gets no END_BEFORE_START error, or
   * the task can still be created.
   */
  @Test
  fun endBeforeStart_isAnError() {
    val state =
        valid.copy(
            range =
                valid.range.copy(
                    startDate = day,
                    startTime = LocalTime.of(9, 30),
                    endDate = day,
                    endTime = LocalTime.of(9, 29),
                )
        )
    assertEquals(FieldError.END_BEFORE_START, state.endDateError)
    assertFalse(state.onCreateScreen().canCreate)
  }

  /** Breaks if an end at the same time as the start is accepted. */
  @Test
  fun endEqualToStart_isAnError() {
    val state =
        valid.copy(
            range =
                valid.range.copy(
                    startDate = day,
                    startTime = LocalTime.of(9, 30),
                    endDate = day,
                    endTime = LocalTime.of(9, 30),
                )
        )
    assertEquals(FieldError.END_BEFORE_START, state.endDateError)
  }

  /** Breaks if an end in the past is accepted on the create form. */
  @Test
  fun endInThePast_isAnError() {
    val state = valid.copy(range = valid.range.copy(endDate = LocalDate.of(2000, 1, 1)))
    assertEquals(FieldError.OUTDATED, state.endDateError)
    assertFalse(state.onCreateScreen().canCreate)
  }

  /** Breaks if allowPast does not stop the past end from being an error, as on the edit form. */
  @Test
  fun endInThePast_isNotAnErrorWhenThePastIsAllowed() {
    val state =
        valid.copy(range = valid.range.copy(endDate = LocalDate.of(2000, 1, 1)), allowPast = true)

    assertNull(state.endDateError)
  }

  /** Breaks if an end date without a time on the start day is taken as before a start at 09:00. */
  @Test
  fun endDateWithoutTime_onTheStartDay_isValid() {
    val state =
        valid.copy(
            range = valid.range.copy(startDate = day, startTime = LocalTime.of(9, 0), endDate = day)
        )
    assertNull(state.endDateError)
    assertTrue(state.onCreateScreen().canCreate)
  }

  /** Breaks if an end date without a time does not end at the last minute of the day. */
  @Test
  fun endDateWithoutTime_endsAtTheLastMinuteOfTheDay() {
    assertEquals(
        day.atTime(23, 59).atZone(zone),
        valid.copy(range = valid.range.copy(endDate = day)).endDateTime,
    )
  }

  /** Breaks if an end date without a time on the day before the start is accepted. */
  @Test
  fun endDateWithoutTime_onTheDayBeforeTheStart_isAnError() {
    val state = valid.copy(range = valid.range.copy(startDate = day, endDate = day.minusDays(1)))
    assertEquals(FieldError.END_BEFORE_START, state.endDateError)
  }

  /** Breaks if a task with dates only is not saved covering the whole day. */
  @Test
  fun toTask_withDatesOnly_coversTheWholeDay() {
    val task =
        valid
            .copy(range = valid.range.copy(startDate = day, endDate = day))
            .toTask("t1", "e1", "owner-1")
    assertEquals(day.atTime(0, 0).atZone(zone), task.startTime)
    assertEquals(day.atTime(23, 59).atZone(zone), task.endTime)
  }

  /** Breaks if a form with only an end date is reported as an error. */
  @Test
  fun onlyOneBoundSet_isValid() {
    assertNull(valid.copy(range = valid.range.copy(endDate = day)).endDateError)
  }

  /** Breaks if an untouched title shows an error. */
  @Test
  fun untouchedTitle_hasNoError() {
    assertNull(TaskFormState().titleError)
  }

  /** Breaks if a title edited to blank shows no error or can be submitted. */
  @Test
  fun editedBlankTitle_hasAnError() {
    val state = TaskFormState(title = "  ", titleEdited = true)
    assertEquals(FieldError.EMPTY_TITLE, state.titleError)
    assertFalse(state.onCreateScreen().canCreate)
  }

  /** Breaks if an edited title that is filled shows an error. */
  @Test
  fun editedFilledTitle_hasNoError() {
    assertNull(TaskFormState(title = "Run power", titleEdited = true).titleError)
  }

  /** Breaks if toTask loses or does not trim a field, or turns the typed location into one. */
  @Test
  fun toTask_copiesAndTrimsFields() {
    val task =
        valid
            .copy(
                title = "  Run power to stage ",
                description = " Extension reel is in the blue crate. ",
                query = " Stage, north corner ",
                range =
                    valid.range.copy(
                        startDate = day,
                        startTime = LocalTime.of(9, 30),
                        endDate = day,
                        endTime = LocalTime.of(9, 50),
                    ),
            )
            .toTask(taskId = "t1", eventId = "e1", ownerId = "owner-1")

    assertEquals("t1", task.taskId)
    assertEquals("e1", task.eventId)
    assertEquals("Run power to stage", task.title)
    assertEquals("Extension reel is in the blue crate.", task.description)
    assertNull(task.location)
    assertEquals(day.atTime(9, 30).atZone(zone), task.startTime)
    assertEquals(day.atTime(9, 50).atZone(zone), task.endTime)
  }

  /** Breaks if a task without a schedule gets made-up times. */
  @Test
  fun toTask_withoutSchedule_leavesTimesNull() {
    val task = valid.toTask("t1", "e1", "owner-1")
    assertNull(task.startTime)
    assertNull(task.endTime)
  }

  /** Breaks if a form with a blank title turns into a task. */
  @Test
  fun toTask_withBlankTitle_isRejected() {
    assertThrows(IllegalArgumentException::class.java) {
      TaskFormState().toTask("t1", "e1", "owner-1")
    }
  }

  /**
   * Breaks if a form whose user cannot create a task can still be submitted, or if the role makes
   * the form itself invalid, which would also block the Edit task form that shares it.
   */
  @Test
  fun withoutThePermission_cannotBeCreatedButStaysValid() {
    val refused = valid.onCreateScreen().copy(canActTask = false)

    assertFalse(refused.canCreate)
    assertTrue(refused.form.isValid)
  }

  /** Breaks if a form already created can be submitted again. */
  @Test
  fun createdForm_cannotBeCreatedAgain() {
    assertFalse(valid.onCreateScreen().copy(createdTaskId = "task-1").canCreate)
  }

  /** Breaks if a form ending before its start turns into a task. */
  @Test
  fun toTask_withEndBeforeStart_isRejected() {
    val form = valid.copy(range = valid.range.copy(startDate = day, endDate = day.minusDays(1)))

    assertThrows(IllegalArgumentException::class.java) { form.toTask("t1", "e1", "owner-1") }
  }
}
