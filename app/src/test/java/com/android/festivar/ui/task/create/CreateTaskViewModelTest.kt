// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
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
import com.android.festivar.model.task.Priority
import com.android.festivar.model.task.Task
import com.android.festivar.model.task.TasksRepository
import com.android.festivar.model.task.TasksRepositoryLocal
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepository
import com.android.festivar.model.user.UsersRepositoryLocal
import com.android.festivar.ui.components.FieldError
import com.android.festivar.ui.components.datetime.DateTimeRange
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
      CreateTaskViewModel("event-1", { "owner-1" }, dataRepository(repository), zone = zone)

  private fun savedTasks(): List<Task> = runBlocking { repository.getAllTasks("event-1") }

  @Test
  fun updates_areReflectedInState() {
    viewModel.updateTitle("Run power to stage")
    viewModel.updateDescription("Blue crate")
    viewModel.updateLocation("Stage")
    viewModel.updateRange(
        viewModel.uiState.value.range.copy(
            startDate = day,
            startTime = LocalTime.of(9, 30),
            endDate = day,
            endTime = LocalTime.of(9, 50),
        )
    )

    val state = viewModel.uiState.value
    assertEquals("Run power to stage", state.title)
    assertEquals("Blue crate", state.description)
    assertEquals("Stage", state.location)
    assertEquals(day.atTime(9, 30).atZone(zone), state.startDateTime)
    assertEquals(day.atTime(9, 50).atZone(zone), state.endDateTime)
  }

  @Test
  fun hasChanges_isFalseForAnUntouchedForm() {
    assertFalse(viewModel.uiState.value.hasChanges)
  }

  @Test
  fun hasChanges_isTrueOnceAFieldIsEdited() {
    viewModel.updateLocation("Stage")

    assertTrue(viewModel.uiState.value.hasChanges)
  }

  /** Breaks if a chosen day no longer counts as a change, so back would drop it unasked. */
  @Test
  fun hasChanges_isTrueOnceADayIsChosen() {
    viewModel.updateRange(DateTimeRange(startDate = day, endDate = day))

    assertTrue(viewModel.uiState.value.hasChanges)
    assertTrue(viewModel.uiState.value.needsDiscardConfirmation)
  }

  @Test
  fun hasChanges_isTrueOnceANewFieldIsEdited() {
    viewModel.updatePriority(Priority.LOW)
    assertTrue(viewModel.uiState.value.hasChanges)
  }

  @Test
  fun hasChanges_returnsToFalseWhenThePriorityIsRevertedToNone() {
    viewModel.updatePriority(Priority.HIGH)
    assertTrue(viewModel.uiState.value.hasChanges)
    assertTrue(viewModel.uiState.value.needsDiscardConfirmation)

    viewModel.updatePriority(Priority.NONE)

    assertFalse(viewModel.uiState.value.hasChanges)
    assertFalse(viewModel.uiState.value.needsDiscardConfirmation)
  }

  @Test
  fun hasChanges_isTrueOnceThePeopleNeededOrTheEstimatedTimeChange() {
    viewModel.incrementMaxAssign()
    assertTrue(viewModel.uiState.value.hasChanges)

    viewModel.decrementMaxAssign() // Back to the default.
    assertFalse(viewModel.uiState.value.hasChanges)

    viewModel.updateEstimatedMinutes("30")
    assertTrue(viewModel.uiState.value.hasChanges)
  }

  @Test
  fun needsDiscardConfirmation_isTrueOnlyWhileAnEditedFormIsNotCreated() {
    assertFalse(viewModel.uiState.value.needsDiscardConfirmation)

    viewModel.updateTitle("Run power to stage")
    assertTrue(viewModel.uiState.value.needsDiscardConfirmation)

    viewModel.createTask()
    assertTrue(viewModel.uiState.value.isCreated)
    assertFalse(viewModel.uiState.value.needsDiscardConfirmation)
  }

  @Test
  fun createTask_savesTaskInTheEvent() {
    viewModel.updateTitle("Run power to stage")
    viewModel.updateLocation("Stage, north corner")

    viewModel.createTask()

    val saved = savedTasks().single()
    assertEquals("Run power to stage", saved.title)
    assertEquals("Stage, north corner", saved.location)
    assertEquals("event-1", saved.eventId)
    assertTrue(viewModel.uiState.value.isCreated)
    assertFalse(viewModel.uiState.value.isSaving)
    assertNull(viewModel.uiState.value.errorMsg)
  }

  @Test
  fun createTask_makesTheSignedInUserTheOwner() {
    viewModel.updateTitle("Run power to stage")

    viewModel.createTask()

    assertEquals("owner-1", savedTasks().single().ownerId)
    assertTrue(viewModel.uiState.value.isCreated)
  }

  // The task goes through the data repository, so its event and its owner list it too.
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

  // The data repository needs the event: without it nothing is saved and the error is shown.
  @Test
  fun createTask_inAnEventThatDoesNotExist_savesNothingAndShowsTheSaveError() {
    val vm = CreateTaskViewModel("unknown-event", { "owner-1" }, dataRepository(repository))
    vm.updateTitle("Run power to stage")

    vm.createTask()

    assertTrue(runBlocking { repository.getAllTasks("unknown-event") }.isEmpty())
    assertFalse(vm.uiState.value.isCreated)
    assertEquals(R.string.create_task_error_save_failed, vm.uiState.value.errorMsg)
  }

  @Test
  fun createTask_makesTheUserAtTheTimeOfTheTapTheOwner() {
    var user = "owner-1"
    val vm = CreateTaskViewModel("event-1", { user }, dataRepository(repository))
    vm.updateTitle("Run power to stage")
    user = "owner-2"

    vm.createTask()

    assertEquals("owner-2", savedTasks().single().ownerId)
  }

  /**
   * Breaks if a user who signs out after the screen opened can still save a task, which would have
   * no owner.
   */
  @Test
  fun createTask_withBlankOwner_savesNothingAndShowsTheSaveError() {
    // The user signs out once the screen is open: a blank user at the opening is refused already.
    var user = "owner-1"
    val vm = CreateTaskViewModel("event-1", { user }, dataRepository(repository))
    vm.updateTitle("Run power to stage")
    user = "  "

    vm.createTask()

    assertTrue(savedTasks().isEmpty())
    assertFalse(vm.uiState.value.isCreated)
    assertEquals(R.string.create_task_error_save_failed, vm.uiState.value.errorMsg)
  }

  /** Breaks if a tap without a signed-in user blocks the next tap once the user is back. */
  @Test
  fun createTask_afterABlankOwner_worksOnceTheOwnerIsGiven() {
    var user = "owner-1"
    val vm = CreateTaskViewModel("event-1", { user }, dataRepository(repository))
    vm.updateTitle("Run power to stage")
    user = ""
    vm.createTask()

    user = "owner-1"
    vm.createTask()

    assertEquals("owner-1", savedTasks().single().ownerId)
    assertNull(vm.uiState.value.errorMsg)
  }

  @Test
  fun toTask_carriesTheOwner() {
    val form = CreateTaskUiState(title = "Run power to stage")

    assertEquals("owner-1", form.toTask("t1", "e1", "owner-1").ownerId)
  }

  @Test
  fun toTask_refusesABlankOwner() {
    val form = CreateTaskUiState(title = "Run power to stage")

    assertThrows(IllegalArgumentException::class.java) { form.toTask("t1", "e1", " ") }
  }

  @Test
  fun createTask_retryAfterAFailedSave_keepsTheOwner() {
    val repo = StoredThenFailed()
    val vm = CreateTaskViewModel("event-1", { "owner-1" }, dataRepository(repo))
    vm.updateTitle("Run power to stage")

    vm.createTask()
    vm.createTask()

    assertEquals("owner-1", runBlocking { repo.local.getAllTasks("event-1") }.single().ownerId)
  }

  @Test
  fun createTask_withBlankTitle_savesNothing() {
    viewModel.createTask()

    assertTrue(savedTasks().isEmpty())
    assertFalse(viewModel.uiState.value.isCreated)
  }

  @Test
  fun createTask_withEndBeforeStart_savesNothing() {
    viewModel.updateTitle("Run power to stage")
    viewModel.updateRange(
        viewModel.uiState.value.range.copy(startDate = day, endDate = day.minusDays(1))
    )

    viewModel.createTask()

    assertTrue(savedTasks().isEmpty())
    assertEquals(FieldError.END_BEFORE_START, viewModel.uiState.value.endDateError)
  }

  @Test
  fun titleError_appearsOnlyAfterTheTitleIsEditedToBlank() {
    assertNull(viewModel.uiState.value.titleError)

    viewModel.updateTitle("Run power to stage")
    assertNull(viewModel.uiState.value.titleError)

    viewModel.updateTitle("")
    assertEquals(FieldError.EMPTY_TITLE, viewModel.uiState.value.titleError)

    viewModel.updateTitle("Run")
    assertNull(viewModel.uiState.value.titleError)
  }

  /**
   * Breaks if an end time without its end date does not report the missing date under the times.
   */
  @Test
  fun endTimeWithoutDate_putsTheErrorUnderTheTimes() {
    viewModel.updateRange(viewModel.uiState.value.range.copy(endTime = LocalTime.of(9, 50)))

    assertEquals(FieldError.MISSING_DATE, viewModel.uiState.value.endDateError)
  }

  /** Breaks if updateRange does not store the whole range in the form. */
  @Test
  fun updateRange_storesTheWholeRange() {
    val range = DateTimeRange(day, LocalTime.of(9, 30), day, LocalTime.of(9, 50))

    viewModel.updateRange(range)

    assertEquals(range, viewModel.uiState.value.range)
  }

  @Test
  fun createTask_whenRepositoryFails_exposesErrorAndAllowsRetry() {
    // STUB: a fake whose addTask always fails with a fixed error, to test how the ViewModel reacts.
    val failing =
        object : TasksRepository by TasksRepositoryLocal() {
          override suspend fun addTask(task: Task) = throw IllegalStateException("offline")
        }
    val vm = CreateTaskViewModel("event-1", { "owner-1" }, dataRepository(failing))
    vm.updateTitle("Run power to stage")

    vm.createTask()

    val state = vm.uiState.value
    assertEquals(R.string.create_task_error_save_failed, state.errorMsg)
    assertFalse(state.isCreated)
    assertFalse(state.isSaving)
    assertTrue(state.canCreate)
  }

  // A second tap while the first save is still running must not save the task twice. The fake
  // repository waits on a gate, so the ViewModel stays in the saving state in between.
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
    val vm = CreateTaskViewModel("event-1", { "owner-1" }, dataRepository(slow))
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

  // Typing while the save is running must not change the task that is saved: it is built from the
  // form as it was when "Create task" was pressed.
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
    val vm = CreateTaskViewModel("event-1", { "owner-1" }, dataRepository(slow))
    vm.updateTitle("Run power to stage")

    vm.createTask()
    vm.updateTitle("Something else")
    gate.complete(Unit)
    shadowOf(Looper.getMainLooper()).idle()

    assertEquals("Run power to stage", runBlocking { local.getAllTasks("event-1") }.single().title)
  }

  // After a failure the user can press "Create task" again: the repository now works, so the task
  // is saved once and the old error is gone.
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
    val vm = CreateTaskViewModel("event-1", { "owner-1" }, dataRepository(flaky))
    vm.updateTitle("Run power to stage")

    vm.createTask()
    assertEquals(R.string.create_task_error_save_failed, vm.uiState.value.errorMsg)

    failing = false
    vm.createTask()

    val state = vm.uiState.value
    assertNull(state.errorMsg)
    assertTrue(state.isCreated)
    assertFalse(state.isSaving)
    assertEquals(1, runBlocking { local.getAllTasks("event-1") }.size)
  }

  // A cancelled save (for example when the ViewModel is cleared) is not a failure of the user's
  // task, so no error message is shown for it.
  @Test
  fun createTask_whenTheSaveIsCancelled_doesNotReportAnError() {
    // STUB: its addTask always throws a CancellationException, as when the coroutine is cancelled.
    val cancelled =
        object : TasksRepository by TasksRepositoryLocal() {
          override suspend fun addTask(task: Task) = throw CancellationException("cancelled")
        }
    val vm = CreateTaskViewModel("event-1", { "owner-1" }, dataRepository(cancelled))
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

  @Test
  fun createTask_retryAfterAStoredButFailedSave_reusesTheTaskId() {
    val repo = StoredThenFailed()
    val vm = CreateTaskViewModel("event-1", { "owner-1" }, dataRepository(repo))
    vm.updateTitle("Run power to stage")

    vm.createTask()
    assertEquals(R.string.create_task_error_save_failed, vm.uiState.value.errorMsg)
    vm.createTask()

    assertEquals(1, runBlocking { repo.local.getAllTasks("event-1") }.size)
    assertTrue(vm.uiState.value.isCreated)
    assertNull(vm.uiState.value.errorMsg)
  }

  @Test
  fun createTask_retryAfterEditingTheForm_updatesTheStoredTask() {
    val repo = StoredThenFailed()
    val vm = CreateTaskViewModel("event-1", { "owner-1" }, dataRepository(repo))
    vm.updateTitle("Run power to stage")
    vm.createTask()

    vm.updateTitle("Run power to the main stage")
    vm.createTask()

    val saved = runBlocking { repo.local.getAllTasks("event-1") }.single()
    assertEquals("Run power to the main stage", saved.title)
    assertTrue(vm.uiState.value.isCreated)
  }

  // The first save stored the task then failed, before the event and the owner were written. The
  // retry finds the task and must complete them, so that the event and the owner list it.
  @Test
  fun createTask_retryAfterAStoredButFailedSave_linksTheTaskToTheEventAndTheOwner() {
    val repo = StoredThenFailed()
    val vm = CreateTaskViewModel("event-1", { "owner-1" }, dataRepository(repo))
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

  // Same, but the check right after the failure works: the task is completed at once, no retry.
  @Test
  fun createTask_storedButFailedSave_linksTheTaskWithoutARetry() {
    val repo = AnswerLost()
    val vm = CreateTaskViewModel("event-1", { "owner-1" }, dataRepository(repo))
    vm.updateTitle("Run power to stage")

    vm.createTask()

    val taskId = runBlocking { repo.local.getAllTasks("event-1") }.single().taskId
    val event = runBlocking { eventsRepository.getEvent("event-1") }
    assertEquals(listOf(taskId), event.tasks.map { it.taskId })
    assertEquals(listOf(taskId), runBlocking { usersRepository.getUser("owner-1") }.tasksAssigned)
    assertTrue(vm.uiState.value.isCreated)
  }

  // The repair itself fails halfway: the event is linked, but the owner's write fails. The error is
  // shown, and the retry completes only what is missing, so the owner lists the task once.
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
    val vm = CreateTaskViewModel("event-1", { "owner-1" }, data)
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

  @Test
  fun blankEventId_isRefused() {
    assertThrows(IllegalArgumentException::class.java) {
      CreateTaskViewModel(" ", { "owner-1" }, dataRepository(repository))
    }
  }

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

  @Test
  fun createTask_withoutOptionalFields_usesTheDefaults() {
    viewModel.updateTitle("Run power to stage")

    viewModel.createTask()

    val saved = savedTasks().single()
    assertEquals(Priority.NONE, saved.priority)
    assertEquals(1, saved.maxAssign)
    assertNull(saved.estimatedTime)
  }

  @Test
  fun incrementMaxAssign_addsOneEachTime() {
    viewModel.incrementMaxAssign()
    assertEquals(2, viewModel.uiState.value.maxAssign)

    viewModel.incrementMaxAssign()
    assertEquals(3, viewModel.uiState.value.maxAssign)
  }

  @Test
  fun decrementMaxAssign_removesOneEachTime() {
    repeat(3) { viewModel.incrementMaxAssign() }

    viewModel.decrementMaxAssign()
    assertEquals(3, viewModel.uiState.value.maxAssign)

    viewModel.decrementMaxAssign()
    assertEquals(2, viewModel.uiState.value.maxAssign)
  }

  @Test
  fun decrementMaxAssign_stopsAtTheMinimum() {
    viewModel.updateTitle("Run power to stage")

    repeat(3) { viewModel.decrementMaxAssign() }

    assertEquals(MIN_MAX_ASSIGN, viewModel.uiState.value.maxAssign)
    assertTrue(viewModel.uiState.value.canCreate) // Never invalid: nothing to fix.
  }

  @Test
  fun maxAssign_isIgnoredOnceTheTaskIsCreated() {
    viewModel.updateTitle("Run power to stage")
    viewModel.incrementMaxAssign()
    viewModel.createTask()
    assertTrue(viewModel.uiState.value.isCreated)

    viewModel.incrementMaxAssign()
    viewModel.decrementMaxAssign()

    assertEquals(2, viewModel.uiState.value.maxAssign)
  }

  @Test
  fun estimatedMinutes_dropsAnythingButDigits() {
    viewModel.updateEstimatedMinutes("-5.5")

    assertEquals("55", viewModel.uiState.value.estimatedMinutes)
  }

  @Test
  fun estimatedTime_ofZeroMinutes_isAnError() {
    viewModel.updateTitle("Run power to stage")
    viewModel.updateEstimatedMinutes("0")

    assertEquals(FieldError.INVALID_ESTIMATED_TIME, viewModel.uiState.value.estimatedTimeError)
    assertFalse(viewModel.uiState.value.canCreate)

    viewModel.updateEstimatedMinutes("")

    assertNull(viewModel.uiState.value.estimatedTimeError)
    assertTrue(viewModel.uiState.value.canCreate)
  }

  @Test
  fun estimatedMinutes_keepsOnlyTheFirstDigitsSoItAlwaysFitsInAnInt() {
    viewModel.updateTitle("Run power to stage")
    viewModel.updateEstimatedMinutes("99999999999")

    assertEquals("999999999", viewModel.uiState.value.estimatedMinutes)
    assertNull(viewModel.uiState.value.estimatedTimeError)
    assertTrue(viewModel.uiState.value.canCreate)
  }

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
            { "owner-1" },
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

  @Test
  fun updates_afterTheTaskIsCreated_areIgnored() {
    viewModel.updateTitle("Run power to stage")
    viewModel.createTask()

    viewModel.updateTitle("Something else")

    assertEquals("Run power to stage", viewModel.uiState.value.title)
  }

  @Test
  fun createTask_afterASuccess_isIgnored() {
    viewModel.updateTitle("Run power to stage")

    viewModel.createTask()
    viewModel.createTask()

    assertEquals(1, savedTasks().size)
  }

  /** Breaks if the range setter bypasses the created guard. */
  @Test
  fun updateRange_afterTheTaskIsCreated_isIgnored() {
    viewModel.updateTitle("Run power to stage")
    viewModel.createTask()
    assertTrue(viewModel.uiState.value.isCreated)

    viewModel.updateRange(DateTimeRange(startDate = day))
    assertEquals(DateTimeRange(), viewModel.uiState.value.range)
  }

  /** Breaks if a role without CAN_CREATE_TASK can create a task, or a role with it cannot. */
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
              { member.uid },
              dataRepositoryWhereTheMemberIs(role, tasks),
          )
      vm.updateTitle("Run power to stage")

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
    val vm = CreateTaskViewModel("event-1", { "stranger" }, dataRepository(repository))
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

    val vm = CreateTaskViewModel("event-1", { "owner-1" }, dataRepositoryWithEvents(offline))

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
            { "owner-1" },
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
    val vm = CreateTaskViewModel("event-1", { "owner-2" }, dataRepository(repository))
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
    val vm = CreateTaskViewModel("event-1", { "owner-2" }, dataRepository(repository))
    vm.updateTitle("Run power to stage")

    runBlocking {
      val current = eventsRepository.getEvent("event-1")
      eventsRepository.editEvent("event-1", current.kickMember("owner-1", "owner-2"))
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
  private val zone = ZoneId.of("Europe/Zurich")
  // Tomorrow, so that no end is in the past (OUTDATED) when that is not what a test checks.
  private val day = LocalDate.now(zone).plusDays(1)
  private val valid = CreateTaskUiState(title = "Run power to stage", zone = zone)

  @Test
  fun emptyForm_cannotBeCreated() {
    assertFalse(CreateTaskUiState().canCreate)
  }

  @Test
  fun blankTitle_cannotBeCreated() {
    assertFalse(valid.copy(title = "   ").canCreate)
  }

  @Test
  fun titleOnly_canBeCreated() {
    assertTrue(valid.canCreate)
    assertNull(valid.titleError)
    assertNull(valid.endDateError)
  }

  @Test
  fun whileSaving_cannotBeCreatedAgain() {
    assertFalse(valid.copy(isSaving = true).canCreate)
  }

  @Test
  fun dateWithoutTime_startsAtMidnight() {
    assertEquals(
        day.atTime(0, 0).atZone(zone),
        valid.copy(range = valid.range.copy(startDate = day)).startDateTime,
    )
  }

  /** Breaks if a form with an end time but no end date can be created. */
  @Test
  fun endTimeWithoutDate_isAnError() {
    val state = valid.copy(range = valid.range.copy(endTime = LocalTime.of(9, 50)))

    assertEquals(FieldError.MISSING_DATE, state.endDateError)
    assertFalse(state.canCreate)
  }

  /** Breaks if an end before the start is not reported under the times. */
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
    assertFalse(state.canCreate)
  }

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
    assertFalse(state.canCreate)
  }

  /** Breaks if allowPast does not stop the past end from being an error, as on the edit form. */
  @Test
  fun endInThePast_isNotAnErrorWhenThePastIsAllowed() {
    val state =
        valid.copy(range = valid.range.copy(endDate = LocalDate.of(2000, 1, 1)), allowPast = true)

    assertNull(state.endDateError)
  }

  // An end date without a time covers that whole day, so picking the start day as the end date
  // is not "before" a start at 09:00: the user has not picked an end time yet.
  @Test
  fun endDateWithoutTime_onTheStartDay_isValid() {
    val state =
        valid.copy(
            range = valid.range.copy(startDate = day, startTime = LocalTime.of(9, 0), endDate = day)
        )
    assertNull(state.endDateError)
    assertTrue(state.canCreate)
  }

  @Test
  fun endDateWithoutTime_endsAtTheLastMinuteOfTheDay() {
    assertEquals(
        day.atTime(23, 59).atZone(zone),
        valid.copy(range = valid.range.copy(endDate = day)).endDateTime,
    )
  }

  // The day before the start, even as a whole day, ends before the start.
  @Test
  fun endDateWithoutTime_onTheDayBeforeTheStart_isAnError() {
    val state = valid.copy(range = valid.range.copy(startDate = day, endDate = day.minusDays(1)))
    assertEquals(FieldError.END_BEFORE_START, state.endDateError)
  }

  // Both dates without a time: the task covers the whole day, and is saved that way.
  @Test
  fun toTask_withDatesOnly_coversTheWholeDay() {
    val task =
        valid
            .copy(range = valid.range.copy(startDate = day, endDate = day))
            .toTask("t1", "e1", "owner-1")
    assertEquals(day.atTime(0, 0).atZone(zone), task.startTime)
    assertEquals(day.atTime(23, 59).atZone(zone), task.endTime)
  }

  // A state only: the Dates field always sets both days, but a form holding just an end is valid.
  @Test
  fun onlyOneBoundSet_isValid() {
    assertNull(valid.copy(range = valid.range.copy(endDate = day)).endDateError)
  }

  @Test
  fun untouchedTitle_hasNoError() {
    assertNull(CreateTaskUiState().titleError)
  }

  @Test
  fun editedBlankTitle_hasAnError() {
    val state = CreateTaskUiState(title = "  ", titleEdited = true)
    assertEquals(FieldError.EMPTY_TITLE, state.titleError)
    assertFalse(state.canCreate)
  }

  @Test
  fun editedFilledTitle_hasNoError() {
    assertNull(CreateTaskUiState(title = "Run power", titleEdited = true).titleError)
  }

  @Test
  fun toTask_copiesAndTrimsFields() {
    val task =
        valid
            .copy(
                title = "  Run power to stage ",
                description = " Extension reel is in the blue crate. ",
                location = " Stage, north corner ",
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
    assertEquals("Stage, north corner", task.location)
    assertEquals(day.atTime(9, 30).atZone(zone), task.startTime)
    assertEquals(day.atTime(9, 50).atZone(zone), task.endTime)
  }

  @Test
  fun toTask_withoutSchedule_leavesTimesNull() {
    val task = valid.toTask("t1", "e1", "owner-1")
    assertNull(task.startTime)
    assertNull(task.endTime)
  }

  @Test
  fun toTask_withBlankTitle_isRejected() {
    assertThrows(IllegalArgumentException::class.java) {
      CreateTaskUiState().toTask("t1", "e1", "owner-1")
    }
  }

  /** Breaks if a time without its day is saved, which would drop the time. */
  @Test
  fun toTask_withTimeWithoutDate_isRejected() {
    val form = valid.copy(range = valid.range.copy(endTime = LocalTime.of(9, 50)))

    assertThrows(IllegalArgumentException::class.java) { form.toTask("t1", "e1", "owner-1") }
  }

  /**
   * Breaks if a form whose user cannot create a task can still be submitted, or if the role makes
   * the form itself invalid, which would also block the Edit task form that shares it.
   */
  @Test
  fun withoutThePermission_cannotBeCreatedButStaysValid() {
    val refused = valid.copy(canActTask = false)

    assertFalse(refused.canCreate)
    assertTrue(refused.isValid)
  }

  @Test
  fun createdForm_cannotBeCreatedAgain() {
    assertFalse(valid.copy(isCreated = true).canCreate)
  }

  // The form refuses an end before the start, so the conversion is rejected too.
  @Test
  fun toTask_withEndBeforeStart_isRejected() {
    val form = valid.copy(range = valid.range.copy(startDate = day, endDate = day.minusDays(1)))

    assertThrows(IllegalArgumentException::class.java) { form.toTask("t1", "e1", "owner-1") }
  }
}
