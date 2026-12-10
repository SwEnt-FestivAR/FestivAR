// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Gemini <noreply@google.com>
package com.android.festivar.ui.task.details

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.R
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
import com.android.festivar.model.user.UsersRepositoryLocal
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import java.io.IOException
import java.time.ZonedDateTime
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A [TasksRepositoryLocal] whose calls can be made to fail or to wait, to test how the view model
 * behaves while an action is saving or when it fails.
 */
private class ControlledRepository(val local: TasksRepositoryLocal = TasksRepositoryLocal()) :
    TasksRepository by local {
  /** Thrown by [getTask] when not null. */
  var getFailure: Exception? = null

  /** How many more reads succeed before [getFailure] is thrown. */
  var getReadsBeforeFailure = 0

  /** Thrown by [editTask] when not null. */
  var editFailure: Exception? = null

  /** While not null, [getTask] waits for it to complete. */
  var getGate: CompletableDeferred<Unit>? = null

  /** While not null, [editTask] waits for it to complete. */
  var editGate: CompletableDeferred<Unit>? = null

  /** How many times [editTask] was called. */
  var editCalls = 0

  /** How many times [getTask] was called. */
  var getCalls = 0

  override suspend fun getTask(taskId: String): Task {
    getCalls++
    getGate?.await()
    getFailure?.let { if (getReadsBeforeFailure-- <= 0) throw it }
    return local.getTask(taskId)
  }

  override suspend fun editTask(taskId: String, newValue: Task) {
    editCalls++
    editGate?.await()
    editFailure?.let { throw it }
    local.editTask(taskId, newValue)
  }
}

/** An [EventsRepositoryLocal] whose reads can be made to fail, to test the permissions. */
private class ControlledEvents(val local: EventsRepositoryLocal) : EventsRepository by local {
  /** Thrown by [getEvent] when not null, once [readsBeforeFailure] reads have succeeded. */
  var getFailure: Exception? = null

  /**
   * How many more reads succeed before [getFailure] is thrown, e.g. 1 to let the read at the tap of
   * an action succeed and fail the one after its save.
   */
  var readsBeforeFailure = 0

  var onGetEvent: (() -> Unit)? = null

  override suspend fun getEvent(eventId: String): Event {
    getFailure?.let { if (readsBeforeFailure-- <= 0) throw it }
    onGetEvent?.invoke()
    return local.getEvent(eventId)
  }
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class TaskDetailsViewModelTest {
  private val repository = ControlledRepository()
  private val events = EventsRepositoryLocal()
  private val controlledEvents = ControlledEvents(events)
  private val users = UsersRepositoryLocal()
  private val dataRepository =
      DataRepositoryLocal(
          authRepository = mockk(),
          tasksRepository = repository,
          eventsRepository = events,
          usersRepository = users,
      )
  private val mockDataRepository =
      mockk<DataRepository>(relaxed = true) {
        every { tasksRepository } returns repository
        every { eventsRepository } returns controlledEvents
        coEvery { joinTask(any(), any()) } coAnswers
            {
              dataRepository.joinTask(firstArg(), secondArg())
            }
        coEvery { quitTask(any(), any()) } coAnswers
            {
              dataRepository.quitTask(firstArg(), secondArg())
            }
        coEvery { deleteTask(any()) } coAnswers { dataRepository.deleteTask(firstArg()) }
      }
  private val me = User(uid = "me")
  private val other = User(uid = "other")
  private val eventOwner = User(uid = "owner")
  private val start = ZonedDateTime.parse("2026-07-01T14:00:00+02:00")

  @Before
  fun setUp() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  /**
   * Stores [task], its event and [user], consistent with each other: the user lists the task when
   * they are one of its assignees, and is a member of the event with [role], or not a member when
   * [role] is null. Then creates the view model and loads the task.
   */
  private fun viewModel(
      task: Task,
      user: User = me,
      repo: DataRepository = dataRepository,
      role: Role? = Role.STAFF,
  ): TaskDetailsViewModel {
    runBlocking {
      repository.local.addTask(task)
      events.addEvent(event(task, user, role))
      val assigned = task.assignees.any { it.uid == user.uid }
      users.addUser(if (assigned) user.copy(tasksAssigned = listOf(task.taskId)) else user)
    }
    return TaskDetailsViewModel(task.taskId, user, repo).also { it.load() }
  }

  /** The event of [task], owned by [eventOwner], where [user] has [role], or is not a member. */
  private fun event(task: Task, user: User, role: Role?): Event {
    val members = listOf(eventOwner) + listOfNotNull(user.takeIf { role != null })
    return Event(
        eventId = task.eventId,
        ownerId = eventOwner.uid,
        title = "Summer festival",
        members = members,
        roles = mapOf(eventOwner.uid to Role.OWNER) + listOfNotNull(role?.let { user.uid to it }),
        tasks = listOf(task),
        startDate = start,
        endDate = start.plusHours(10),
    )
  }

  /** Gives [user] the [role] in the stored event, as if their role changed meanwhile. */
  private fun setRole(user: User, role: Role) = runBlocking {
    val event = events.getEvent("e1")
    events.editEvent("e1", event.copy(roles = event.roles + (user.uid to role)))
  }

  private fun task(
      assignees: List<User> = emptyList(),
      maxAssign: Int = 1,
      completed: Boolean = false,
  ) =
      Task(
          ownerId = "owner-1",
          taskId = "t1",
          eventId = "e1",
          title = "Run power to stage",
          maxAssign = maxAssign,
          assignees = assignees,
          completed = completed,
      )

  private fun stored(): Task = runBlocking { repository.local.getTask("t1") }

  private fun storedUser(): User = runBlocking { users.getUser(me.uid) }

  private fun taskInEvent(): Task = runBlocking { events.getEvent("e1").tasks.single() }

  // State of the screen

  /** Breaks if a free task is not OPEN with only the take action. */
  @Test
  fun freeTask_isOpenWithTakeAction() {
    val state = viewModel(task()).uiState.value
    assertEquals(TaskStatus.OPEN, state.status)
    assertTrue(state.canTake)
    assertFalse(state.canGiveBack)
    assertFalse(state.canMarkDone)
    assertTrue(state.hasActions)
    assertFalse(state.isLoading)
  }

  /** Breaks if a task filled by others is not TAKEN, or offers an action. */
  @Test
  fun taskFullOfOthers_isTakenWithoutActions() {
    val state = viewModel(task(assignees = listOf(other))).uiState.value
    assertEquals(TaskStatus.TAKEN, state.status)
    assertFalse(state.canTake)
    assertFalse(state.hasActions)
  }

  /** Breaks if a task with a place left is not OPEN once someone joined it. */
  @Test
  fun taskWithAPlaceLeft_staysOpenEvenIfSomeoneJoined() {
    val state = viewModel(task(assignees = listOf(other), maxAssign = 2)).uiState.value
    assertEquals(TaskStatus.OPEN, state.status)
  }

  /** Breaks if a task the user took is not YOURS with give back and mark done. */
  @Test
  fun ownTask_isYoursWithGiveBackAndMarkDone() {
    val state = viewModel(task(assignees = listOf(me))).uiState.value
    assertEquals(TaskStatus.YOURS, state.status)
    assertTrue(state.canGiveBack)
    assertTrue(state.canMarkDone)
    assertFalse(state.canTake)
  }

  /** Breaks if the user is matched to the assignees by name instead of uid. */
  @Test
  fun yoursStatus_matchesTheUserByUidNotByName() {
    val sameUidOtherName = me.copy(name = "Renamed", surname = "Person")
    val state = viewModel(task(assignees = listOf(sameUidOtherName))).uiState.value
    assertEquals(TaskStatus.YOURS, state.status)
  }

  /** Breaks if a completed task is not DONE, or offers an action. */
  @Test
  fun completedTask_isDoneWithoutActions() {
    val state = viewModel(task(assignees = listOf(me), completed = true)).uiState.value
    assertEquals(TaskStatus.DONE, state.status)
    assertFalse(state.hasActions)
  }

  // Loading

  /** Breaks if a task or status is shown, or an action runs, while the task loads. */
  @Test
  fun whileLoading_nothingIsShownAndNothingCanBeDone() {
    repository.getGate = CompletableDeferred()
    val vm = viewModel(task())
    assertTrue(vm.uiState.value.isLoading)
    assertNull(vm.uiState.value.task)
    assertNull(vm.uiState.value.status)

    vm.take()
    assertEquals(0, repository.editCalls)

    repository.getGate!!.complete(Unit)
    assertFalse(vm.uiState.value.isLoading)
    assertEquals(TaskStatus.OPEN, vm.uiState.value.status)
  }

  /** Breaks if a missing task is not reported as a load error, or dismissing clears it. */
  @Test
  fun missingTask_setsTheLoadErrorThatClearErrorKeeps() {
    val vm = TaskDetailsViewModel("missing", me, dataRepository).also { it.load() }
    assertNull(vm.uiState.value.task)
    assertTrue(vm.uiState.value.hasLoadError)
    assertFalse(vm.uiState.value.isLoading)
    vm.clearError()
    assertTrue(vm.uiState.value.hasLoadError)
  }

  /** Breaks if a reload after a failed load does not show the task and clear the error. */
  @Test
  fun reloadAfterFailure_showsTheTaskAndClearsTheError() {
    repository.getFailure = IOException("offline")
    val vm = viewModel(task())
    assertTrue(vm.uiState.value.hasLoadError)
    assertNull(vm.uiState.value.task)

    repository.getFailure = null
    vm.load()

    assertFalse(vm.uiState.value.hasLoadError)
    assertEquals(TaskStatus.OPEN, vm.uiState.value.status)
  }

  /** Breaks if the ViewModel reads the task at creation, so opening the screen reads it twice. */
  @Test
  fun nothingIsReadBeforeLoad() {
    runBlocking { repository.local.addTask(task()) }
    val vm = TaskDetailsViewModel("t1", me, dataRepository)

    assertEquals(0, repository.getCalls)
    assertNull(vm.uiState.value.task)

    vm.load()

    assertEquals(1, repository.getCalls)
  }

  /** Breaks if a reload on resume clears a save error the user has not dismissed yet. */
  @Test
  fun reloadAfterAFailedSave_keepsTheSaveError() {
    val vm = viewModel(task())
    repository.editFailure = IOException("no network")
    vm.take()

    vm.load()

    assertEquals(R.string.task_details_save_failed, vm.uiState.value.errorMsg)
    assertEquals(TaskStatus.OPEN, vm.uiState.value.status)
  }

  /** Breaks if a failed reload hides the task shown, keeps loading, or shows no error. */
  @Test
  fun failedReload_keepsTheTaskShownAndSetsTheError() {
    val vm = viewModel(task())
    repository.getFailure = IOException("offline")

    vm.load()

    assertTrue(vm.uiState.value.hasLoadError)
    assertFalse(vm.uiState.value.isLoading)
    assertEquals(TaskStatus.OPEN, vm.uiState.value.status)
    assertEquals("Run power to stage", vm.uiState.value.task?.title)
  }

  /** Breaks if a failed reload replaces the save error the user has not dismissed yet. */
  @Test
  fun failedReloadAfterAFailedSave_keepsBothErrors() {
    val vm = viewModel(task())
    repository.editFailure = IOException("no network")
    vm.take()
    repository.getFailure = IOException("offline")

    vm.load()

    assertTrue(vm.uiState.value.hasLoadError)
    assertEquals(R.string.task_details_save_failed, vm.uiState.value.errorMsg)
  }

  /** Breaks if a reload does not report that it is loading, or drops the task shown meanwhile. */
  @Test
  fun whileReloading_theTaskStaysShown() {
    val vm = viewModel(task())
    repository.getGate = CompletableDeferred()

    vm.load()

    assertTrue(vm.uiState.value.isLoading)
    assertEquals("Run power to stage", vm.uiState.value.task?.title)
  }

  /** Breaks if a reload during a save runs, shows its error, or loading. */
  @Test
  fun reloadWhileSaving_isIgnored() {
    repository.editGate = CompletableDeferred()
    val vm = viewModel(task())
    vm.take()
    repository.getFailure = IOException("offline")

    vm.load()

    assertNull(vm.uiState.value.errorMsg)
    assertFalse(vm.uiState.value.isLoading)

    // The save reads the task again once stored, so the network is back by then.
    repository.getFailure = null
    repository.editGate!!.complete(Unit)

    assertEquals(TaskStatus.YOURS, vm.uiState.value.status)
  }

  /** Breaks if a reload during a load reads the task again. */
  @Test
  fun reloadWhileLoading_isIgnored() {
    repository.getGate = CompletableDeferred()
    val vm = viewModel(task())

    vm.load()
    repository.getGate!!.complete(Unit)

    assertEquals(1, repository.getCalls)
    assertNull(vm.uiState.value.errorMsg)
    assertEquals(TaskStatus.OPEN, vm.uiState.value.status)
  }

  /** Breaks if an action can run while the task reloads. */
  @Test
  fun actionsWhileReloading_doNothing() {
    val vm = viewModel(task(assignees = listOf(me), maxAssign = 2))
    repository.getGate = CompletableDeferred()
    vm.load()

    assertTrue(vm.uiState.value.isLoading)
    assertFalse(vm.uiState.value.canGiveBack)
    vm.giveBack()
    vm.markDone()
    assertEquals(0, repository.editCalls)

    repository.getGate!!.complete(Unit)

    assertFalse(vm.uiState.value.isLoading)
    assertTrue(vm.uiState.value.canGiveBack)
  }

  // Actions

  /** Breaks if take does not add the user after the other assignees, or keeps updating. */
  @Test
  fun take_assignsTheCurrentUserAndKeepsTheOthers() {
    val vm = viewModel(task(assignees = listOf(other), maxAssign = 2))
    vm.take()
    assertEquals(listOf(other, me), stored().assignees)
    assertEquals(TaskStatus.YOURS, vm.uiState.value.status)
    assertFalse(vm.uiState.value.isUpdating)
  }

  /** Breaks if give back removes another assignee than the user. */
  @Test
  fun giveBack_removesOnlyTheCurrentUser() {
    val vm = viewModel(task(assignees = listOf(other, me), maxAssign = 2))
    vm.giveBack()
    assertEquals(listOf(other), stored().assignees)
    assertEquals(TaskStatus.OPEN, vm.uiState.value.status)
  }

  /** Breaks if mark done does not complete the task. */
  @Test
  fun markDone_completesTheTask() {
    val vm = viewModel(task(assignees = listOf(me)))
    vm.markDone()
    assertTrue(stored().completed)
    assertEquals(TaskStatus.DONE, vm.uiState.value.status)
  }

  /**
   * Breaks if asking to mark done does not show the confirmation, or completes the task at once.
   */
  @Test
  fun requestMarkDone_showsTheMarkDoneConfirmation() {
    val vm = viewModel(task(assignees = listOf(me)))
    vm.requestMarkDone()
    assertTrue(vm.uiState.value.showMarkDoneConfirmation)
    assertFalse(stored().completed)
  }

  /** Breaks if dismissing the confirmation keeps it shown or completes the task. */
  @Test
  fun dismissMarkDoneConfirmation_hidesTheConfirmationWithoutCompleting() {
    val vm = viewModel(task(assignees = listOf(me)))
    vm.requestMarkDone()
    assertTrue(vm.uiState.value.showMarkDoneConfirmation)
    vm.dismissMarkDoneConfirmation()
    assertFalse(vm.uiState.value.showMarkDoneConfirmation)
    assertFalse(stored().completed)
  }

  /** Breaks if confirming mark done keeps the confirmation or does not complete the task. */
  @Test
  fun markDone_clearsConfirmationAndCompletesTheTask() {
    val vm = viewModel(task(assignees = listOf(me)))
    vm.requestMarkDone()
    assertTrue(vm.uiState.value.showMarkDoneConfirmation)
    vm.markDone()
    assertFalse(vm.uiState.value.showMarkDoneConfirmation)
    assertTrue(stored().completed)
    assertEquals(TaskStatus.DONE, vm.uiState.value.status)
  }

  /** Breaks if a user who may not mark the task done gets the confirmation. */
  @Test
  fun requestMarkDone_whenNotAllowed_doesNothing() {
    val vm = viewModel(task())
    vm.requestMarkDone()
    assertFalse(vm.uiState.value.showMarkDoneConfirmation)
  }

  /**
   * Breaks if take edits only the task instead of also adding it to the user and updating its
   * event.
   */
  @Test
  fun take_addsTheTaskToTheUserAndUpdatesItInItsEvent() {
    val vm = viewModel(task())
    vm.take()
    assertEquals(listOf("t1"), storedUser().tasksAssigned)
    assertEquals(listOf(me.uid), taskInEvent().assignees.map { it.uid })
    assertEquals(stored(), vm.uiState.value.task)
  }

  /**
   * Breaks if give back edits only the task instead of also removing it from the user and updating
   * its event.
   */
  @Test
  fun giveBack_removesTheTaskFromTheUserAndUpdatesItInItsEvent() {
    val vm = viewModel(task(assignees = listOf(other, me), maxAssign = 2))
    vm.giveBack()
    assertTrue(storedUser().tasksAssigned.isEmpty())
    assertEquals(listOf(other.uid), taskInEvent().assignees.map { it.uid })
    assertEquals(stored(), vm.uiState.value.task)
  }

  /** Breaks if an action runs on a task taken by others. */
  @Test
  fun actionsNotAllowedForTheStatus_doNothing() {
    val taken = viewModel(task(assignees = listOf(other)))
    taken.take()
    taken.giveBack()
    taken.markDone()
    assertEquals(TaskStatus.TAKEN, taken.uiState.value.status)
    assertEquals(0, repository.editCalls)
  }

  /** Breaks if an open task can be given back or marked done. */
  @Test
  fun openTask_cannotBeGivenBackOrMarkedDone() {
    val vm = viewModel(task())
    vm.giveBack()
    vm.markDone()
    assertEquals(0, repository.editCalls)
    assertNull(vm.uiState.value.errorMsg)
  }

  /** Breaks if a done task can still be taken, given back or marked done. */
  @Test
  fun doneTask_cannotBeChangedAnymore() {
    val vm = viewModel(task(assignees = listOf(me), completed = true))
    vm.take()
    vm.giveBack()
    vm.markDone()
    assertEquals(0, repository.editCalls)
  }

  // While an action is saving

  /** Breaks if a save does not show updating, or changes the shown task before it is saved. */
  @Test
  fun whileSaving_isUpdatingAndTheOldTaskStaysShownUntilSaved() {
    repository.editGate = CompletableDeferred()
    val vm = viewModel(task())
    vm.take()

    assertTrue(vm.uiState.value.isUpdating)
    assertEquals(TaskStatus.OPEN, vm.uiState.value.status)
    assertFalse(vm.uiState.value.canTake)

    repository.editGate!!.complete(Unit)

    assertFalse(vm.uiState.value.isUpdating)
    assertEquals(TaskStatus.YOURS, vm.uiState.value.status)
  }

  /** Breaks if a second tap during a save writes again. */
  @Test
  fun whileSaving_aSecondTapDoesNothing() {
    repository.editGate = CompletableDeferred()
    val vm = viewModel(task(assignees = listOf(me)))
    vm.markDone()
    vm.markDone()
    vm.giveBack()
    assertEquals(1, repository.editCalls)

    repository.editGate!!.complete(Unit)

    assertEquals(1, repository.editCalls)
    assertEquals(TaskStatus.DONE, vm.uiState.value.status)
  }

  // Failures

  /** Breaks if a failed take changes the task, shows no error, or cannot be retried. */
  @Test
  fun failedSave_keepsTheOldTaskShowsTheErrorAndCanBeRetried() {
    val vm = viewModel(task())
    repository.editFailure = IOException("no network")
    vm.take()

    assertEquals(R.string.task_details_save_failed, vm.uiState.value.errorMsg)
    assertFalse(vm.uiState.value.isUpdating)
    assertEquals(TaskStatus.OPEN, vm.uiState.value.status)
    assertTrue(stored().assignees.isEmpty())

    repository.editFailure = null
    vm.take()

    assertNull(vm.uiState.value.errorMsg)
    assertEquals(TaskStatus.YOURS, vm.uiState.value.status)
    assertEquals(listOf(me), stored().assignees)
  }

  /** Breaks if a failed give back changes the task or shows no error. */
  @Test
  fun failedGiveBack_keepsTheTaskAndShowsTheError() {
    val vm = viewModel(task(assignees = listOf(me)))
    repository.editFailure = IOException("no network")
    vm.giveBack()

    assertEquals(R.string.task_details_save_failed, vm.uiState.value.errorMsg)
    assertFalse(vm.uiState.value.isUpdating)
    assertEquals(TaskStatus.YOURS, vm.uiState.value.status)
    assertEquals(listOf(me), stored().assignees)
  }

  /** Breaks if a failed mark done changes the task or shows no error. */
  @Test
  fun failedMarkDone_keepsTheTaskAndShowsTheError() {
    val vm = viewModel(task(assignees = listOf(me)))
    repository.editFailure = IOException("no network")
    vm.markDone()

    assertEquals(R.string.task_details_save_failed, vm.uiState.value.errorMsg)
    assertFalse(vm.uiState.value.isUpdating)
    assertEquals(TaskStatus.YOURS, vm.uiState.value.status)
    assertFalse(stored().completed)
  }

  /** Breaks if a cancelled save keeps updating or shows an error. */
  @Test
  fun cancelledSave_resetsIsUpdatingWithoutShowingAnError() {
    val vm = viewModel(task())
    repository.editFailure = CancellationException("cancelled")
    vm.take()

    assertFalse(vm.uiState.value.isUpdating)
    assertNull(vm.uiState.value.errorMsg)
    assertEquals(TaskStatus.OPEN, vm.uiState.value.status)
  }

  /**
   * Breaks if a CancellationException while reading the latest task during a save error converts
   * into a save error instead of propagating cancellation.
   */
  @Test
  fun saveError_whenLatestTaskReadIsCancelled_propagatesCancellation() {
    val vm = viewModel(task(assignees = listOf(me)), repo = mockDataRepository)
    coEvery { mockDataRepository.markTaskDone(any(), any()) } throws IOException("failed")
    repository.getFailure = CancellationException("cancelled")
    repository.getReadsBeforeFailure = 1

    vm.markDone()

    assertFalse(vm.uiState.value.isUpdating)
    assertNull(vm.uiState.value.errorMsg)
  }

  /**
   * Breaks if a CancellationException while reading the event during a save error converts into a
   * save error instead of propagating cancellation.
   */
  @Test
  fun saveError_whenEventReadIsCancelled_propagatesCancellation() {
    val vm = viewModel(task(assignees = listOf(me)), repo = mockDataRepository)
    coEvery { mockDataRepository.markTaskDone(any(), any()) } throws IOException("failed")
    controlledEvents.getFailure = CancellationException("cancelled")
    controlledEvents.readsBeforeFailure = 1

    vm.markDone()

    assertFalse(vm.uiState.value.isUpdating)
    assertNull(vm.uiState.value.errorMsg)
  }

  /**
   * Breaks if handleSaveError fails to correctly evaluate seeTaskPermission on the latest
   * permissions when updating a failed save.
   */
  @Test
  fun handleSaveError_evaluatesSeeTaskPermissionCorrectly() {
    val vm = viewModel(task(assignees = listOf(me)))
    repository.editFailure = IOException("failed")

    vm.markDone()

    assertFalse(vm.uiState.value.isUpdating)
    assertEquals(R.string.task_details_save_failed, vm.uiState.value.errorMsg)
    assertTrue(vm.uiState.value.task != null)
  }

  /**
   * Breaks if handleSaveError shows a task that the user no longer has permission to see when a
   * save fails.
   */
  @Test
  fun handleSaveError_whenSeeTaskPermissionIsFalse_clearsTaskAndShowsSaveError() {
    val t = task(assignees = listOf(me))
    val vm = viewModel(t, repo = mockDataRepository)
    coEvery { mockDataRepository.markTaskDone(any(), any()) } throws IOException("failed")

    var reads = 0
    controlledEvents.onGetEvent = {
      if (reads++ == 1) {
        runBlocking { events.editEvent("e1", event(t, me, role = null)) }
      }
    }

    vm.markDone()

    assertFalse(vm.uiState.value.isUpdating)
    assertEquals(R.string.task_details_save_failed, vm.uiState.value.errorMsg)
    assertNull(vm.uiState.value.task)
  }

  /**
   * Breaks if handleSaveError fails to handle a non-cancellation read exception when fetching the
   * latest task state.
   */
  @Test
  fun handleSaveError_whenLatestReadFailsWithException_clearsUpdatedAndShowsSaveError() {
    val vm = viewModel(task(assignees = listOf(me)), repo = mockDataRepository)
    coEvery { mockDataRepository.markTaskDone(any(), any()) } throws IOException("save failed")
    repository.getFailure = IOException("read failed")
    repository.getReadsBeforeFailure = 1

    vm.markDone()

    assertFalse(vm.uiState.value.isUpdating)
    assertEquals(R.string.task_details_save_failed, vm.uiState.value.errorMsg)
  }

  /** Breaks if the task can be deleted while it loads. */
  @Test
  fun deleteTask_whileLoadingDoesNothing() {
    repository.getGate = CompletableDeferred()
    val vm = TaskDetailsViewModel("t1", User(uid = "owner-1"), mockDataRepository)

    vm.load()
    vm.deleteTask()

    coVerify(exactly = 0) { mockDataRepository.deleteTask(any()) }
    assertTrue(vm.uiState.value.isLoading)
    assertFalse(vm.uiState.value.isUpdating)
  }

  /** Breaks if the task can be deleted while an action is saving. */
  @Test
  fun deleteTask_whileSavingDoesNothing() {
    repository.editGate = CompletableDeferred()
    val vm = viewModel(task(), User(uid = "owner-1"), mockDataRepository, Role.TEAM_LEAD)
    vm.take()

    vm.deleteTask()

    coVerify(exactly = 0) { mockDataRepository.deleteTask(any()) }
    assertTrue(vm.uiState.value.isUpdating)
  }

  /**
   * Breaks if deleting does not go through the DataRepository, or does not call the callback once.
   */
  @Test
  fun deleteTask_deletesThroughDataRepository() {
    val vm = viewModel(task(), User(uid = "owner-1"), mockDataRepository, Role.TEAM_LEAD)
    var deletionCount = 0

    vm.deleteTask { deletionCount++ }

    coVerify(exactly = 1) { mockDataRepository.deleteTask("t1") }
    assertFalse(vm.uiState.value.isUpdating)
    assertNull(vm.uiState.value.errorMsg)
    assertEquals(1, deletionCount)
  }

  /** Breaks if a failed delete shows no error or still calls the callback. */
  @Test
  fun deleteTask_failureShowsError() {
    val vm = viewModel(task(), User(uid = "owner-1"), mockDataRepository, Role.TEAM_LEAD)
    var deletionCount = 0
    coEvery { mockDataRepository.deleteTask("t1") } throws IOException("offline")

    vm.deleteTask { deletionCount++ }

    assertEquals(R.string.task_details_save_failed, vm.uiState.value.errorMsg)
    assertFalse(vm.uiState.value.isUpdating)
    assertEquals(0, deletionCount)
  }

  /** Breaks if a cancelled delete keeps updating or shows an error. */
  @Test
  fun deleteTask_cancelledResetStateWithoutError() {
    val vm = viewModel(task(), User(uid = "owner-1"), mockDataRepository, Role.TEAM_LEAD)
    coEvery { mockDataRepository.deleteTask("t1") } throws CancellationException("cancelled")

    vm.deleteTask()

    assertFalse(vm.uiState.value.isUpdating)
    assertNull(vm.uiState.value.errorMsg)
  }

  /**
   * Breaks if deleteTask() deletes for a user whose role does not allow deleting the task, or
   * leaves the screen saving with every button disabled.
   */
  @Test
  fun deleteTask_withoutTheDeletePermissionDoesNothing() {
    // A staff member may not delete tasks, not even one they own.
    val vm = viewModel(task(), User(uid = "owner-1"), mockDataRepository, Role.STAFF)

    vm.deleteTask()

    coVerify(exactly = 0) { mockDataRepository.deleteTask(any()) }
    assertFalse(vm.uiState.value.isUpdating)
  }

  /** Breaks if deleteTask() deletes while a reload is running, even for a role that may delete. */
  @Test
  fun deleteTask_whileReloadingDoesNothing() {
    val vm = viewModel(task(), User(uid = "owner-1"), mockDataRepository, Role.TEAM_LEAD)
    assertTrue(vm.uiState.value.canDelete)
    repository.getGate = CompletableDeferred()
    vm.load()

    vm.deleteTask()

    coVerify(exactly = 0) { mockDataRepository.deleteTask(any()) }
    assertTrue(vm.uiState.value.isLoading)
    assertFalse(vm.uiState.value.isUpdating)
    repository.getGate!!.complete(Unit)
  }

  // Permissions

  /** Breaks if the screen is told to leave, or offers an action, before the task is loaded. */
  @Test
  fun permissions_beforeTheFirstLoad_letTheUserSeeTheTaskButDoNothing() {
    val permissions = TaskDetailsUiState(currentUserId = me.uid).permissions

    assertEquals(TaskDetailsPermissions(), permissions)
    assertTrue(permissions.seeTaskPermission)
    assertFalse(permissions.takePermission)
    assertFalse(permissions.editPermission)
  }

  /** Breaks if a staff member is not allowed to take a task, or is allowed to edit or delete it. */
  @Test
  fun staff_canTakeTheTaskButNeitherEditNorDeleteIt() {
    val state = viewModel(task(), role = Role.STAFF).uiState.value

    assertTrue(state.permissions.takePermission)
    assertTrue(state.canTake)
    assertFalse(state.canEdit)
    assertFalse(state.canDelete)
    assertFalse(state.permissions.manageVoiceNotePermission)
  }

  /** Breaks if a team lead cannot edit, delete or manage the voice note of another's task. */
  @Test
  fun teamLead_canEditAndDeleteTheTaskOfSomeoneElse() {
    val state = viewModel(task(), role = Role.TEAM_LEAD).uiState.value

    assertTrue(state.canEdit)
    assertTrue(state.canDelete)
    assertTrue(state.permissions.manageVoiceNotePermission)
  }

  /** Breaks if owning a task is enough to edit it, whatever the role of the owner. */
  @Test
  fun taskOwnerWhoseRoleCannotEdit_cannotEditIt() {
    val state = viewModel(task(), User(uid = "owner-1"), role = Role.STAFF).uiState.value

    assertFalse(state.canEdit)
    assertFalse(state.canDelete)
    assertFalse(state.permissions.manageVoiceNotePermission)
  }

  /** Breaks if a visitor of the event is given the task instead of being sent back. */
  @Test
  fun visitor_isNotGivenTheTaskAndIsSentBack() {
    val state = viewModel(task(), role = Role.VISITOR).uiState.value

    assertFalse(state.permissions.seeTaskPermission)
    assertNull(state.task)
    assertNull(state.errorMsg)
    assertFalse(state.isLoading)
  }

  /** Breaks if a user who is not a member of the event crashes the load or gets a permission. */
  @Test
  fun nonMember_getsNoPermissionAndIsNotGivenTheTask() {
    val state = viewModel(task(), role = null).uiState.value

    assertEquals(TaskDetailsPermissions(seeTaskPermission = false), state.permissions)
    assertNull(state.task)
    assertNull(state.errorMsg)
  }

  /** Breaks if a failed load sends the user back instead of showing the error with Retry. */
  @Test
  fun failedLoad_keepsLettingTheUserSeeTheTask() {
    repository.getFailure = IOException("offline")
    val state = viewModel(task()).uiState.value

    assertTrue(state.permissions.seeTaskPermission)
    assertTrue(state.hasLoadError)
  }

  /** Breaks if the event cannot be read and the load still shows the task with no permission. */
  @Test
  fun failedEventRead_failsTheLoad() {
    controlledEvents.getFailure = IOException("offline")
    val state = viewModel(task(), repo = mockDataRepository).uiState.value

    assertNull(state.task)
    assertTrue(state.permissions.seeTaskPermission)
    assertTrue(state.hasLoadError)
  }

  /** Breaks if a role changed since the screen was opened is not applied by the next load. */
  @Test
  fun userDemotedToVisitor_losesTheTaskOnReload() {
    val vm = viewModel(task())
    assertTrue(vm.uiState.value.permissions.seeTaskPermission)

    setRole(me, Role.VISITOR)
    vm.load()

    assertFalse(vm.uiState.value.permissions.seeTaskPermission)
    assertNull(vm.uiState.value.task)
  }

  /** Breaks if an open task can be taken by a user whose role does not allow taking tasks. */
  @Test
  fun openTask_cannotBeTakenWithoutTheTakePermission() {
    val state = TaskDetailsUiState(currentUserId = me.uid, task = task(), isLoading = false)

    assertEquals(TaskStatus.OPEN, state.status)
    assertFalse(state.canTake)
    assertFalse(state.hasActions)
    assertTrue(state.copy(permissions = TaskDetailsPermissions(takePermission = true)).canTake)
  }

  /**
   * Breaks if a user can mark their task done without the mark done permission, or cannot give it
   * back.
   */
  @Test
  fun ownTask_cannotBeMarkedDoneWithoutTheMarkDonePermission() {
    val state =
        TaskDetailsUiState(
            currentUserId = me.uid,
            task = task(assignees = listOf(me)),
            isLoading = false,
        )

    assertEquals(TaskStatus.YOURS, state.status)
    assertFalse(state.canMarkDone)
    assertTrue(state.canGiveBack)
    assertTrue(state.hasActions)
  }

  /** Breaks if "Mark done" stays disabled right after the user takes the task. */
  @Test
  fun take_letsTheUserMarkTheTaskDone() {
    val vm = viewModel(task())
    assertFalse(vm.uiState.value.permissions.markDonePermission)

    vm.take()

    assertTrue(vm.uiState.value.permissions.markDonePermission)
    assertTrue(vm.uiState.value.canMarkDone)
  }

  /** Breaks if the user can still mark the task done once they gave it back. */
  @Test
  fun giveBack_takesAwayMarkingTheTaskDone() {
    val vm = viewModel(task(assignees = listOf(me)))
    assertTrue(vm.uiState.value.permissions.markDonePermission)

    vm.giveBack()

    assertFalse(vm.uiState.value.permissions.markDonePermission)
  }

  /** Breaks if load() does not populate eventTitle from the task's event. */
  @Test
  fun load_populatesEventTitleFromTheEvent() {
    val vm = viewModel(task())
    assertEquals("Summer festival", vm.uiState.value.eventTitle)
  }

  /** Breaks if a reload after the priority was changed in Edit task still shows the old one. */
  @Test
  fun reloadAfterAnEdit_showsTheNewPriority() {
    val vm = viewModel(task().copy(priority = Priority.LOW))
    assertEquals(Priority.LOW, vm.uiState.value.task?.priority)

    runBlocking { repository.local.editTask("t1", stored().copy(priority = Priority.HIGH)) }
    vm.load()

    assertEquals(Priority.HIGH, vm.uiState.value.task?.priority)
  }

  /** Breaks if a role changed meanwhile is not applied once an action is saved. */
  @Test
  fun save_appliesTheLatestRoleOfTheUser() {
    val vm = viewModel(task(), role = Role.STAFF)
    setRole(me, Role.TEAM_LEAD)

    vm.take()

    assertTrue(vm.uiState.value.canEdit)
  }

  /** Breaks if an event that cannot be read after a save hides the saved task or shows an error. */
  @Test
  fun eventThatCannotBeReadAfterASave_keepsThePermissionsAndShowsTheSavedTask() {
    val vm = viewModel(task(), repo = mockDataRepository)
    val before = vm.uiState.value.permissions
    // The read at the tap succeeds, the one after the save fails.
    controlledEvents.getFailure = IOException("offline")
    controlledEvents.readsBeforeFailure = 1

    vm.take()

    assertEquals(TaskStatus.YOURS, vm.uiState.value.status)
    assertNull(vm.uiState.value.errorMsg)
    assertEquals(before, vm.uiState.value.permissions)
  }

  /** Breaks if an event read cancelled after a save leaves the screen saving or shows an error. */
  @Test
  fun eventReadCancelledAfterASave_finishesSavingWithoutAnError() {
    val vm = viewModel(task(), repo = mockDataRepository)
    // The read at the tap succeeds, the one after the save is cancelled.
    controlledEvents.getFailure = CancellationException("cancelled")
    controlledEvents.readsBeforeFailure = 1

    vm.take()

    assertFalse(vm.uiState.value.isUpdating)
    assertNull(vm.uiState.value.errorMsg)
    assertEquals(listOf(me.uid), stored().assignees.map { it.uid })
  }

  // The task changed while the screen is open

  /**
   * Breaks if taking a task filled meanwhile writes, or does not show the stored task and say it
   * changed.
   */
  @Test
  fun take_onATaskFilledMeanwhile_savesNothingAndShowsTheLatestTask() {
    val vm = viewModel(task())
    runBlocking { repository.local.editTask("t1", task(assignees = listOf(other))) }

    vm.take()

    assertEquals(listOf(other), stored().assignees)
    assertEquals(stored(), vm.uiState.value.task)
    assertEquals(TaskStatus.TAKEN, vm.uiState.value.status)
    assertEquals(R.string.task_details_task_changed, vm.uiState.value.errorMsg)
    assertFalse(vm.uiState.value.isUpdating)
  }

  /**
   * Breaks if a task completed meanwhile can still be taken, or its stored version is not shown
   * with the message that it changed.
   */
  @Test
  fun take_onATaskDoneMeanwhile_savesNothingAndShowsTheLatestTask() {
    val vm = viewModel(task(maxAssign = 2))
    runBlocking { repository.local.editTask("t1", task(maxAssign = 2, completed = true)) }

    vm.take()

    assertTrue(stored().assignees.isEmpty())
    assertTrue(storedUser().tasksAssigned.isEmpty())
    assertEquals(TaskStatus.DONE, vm.uiState.value.status)
    assertEquals(R.string.task_details_task_changed, vm.uiState.value.errorMsg)
    assertFalse(vm.uiState.value.isUpdating)
  }

  /**
   * Breaks if giving back a task the user was removed from meanwhile writes, or keeps showing it as
   * theirs with the right to mark it done.
   */
  @Test
  fun giveBack_onATaskRemovedFromMeanwhile_savesNothingAndShowsTheLatestTask() {
    val vm = viewModel(task(assignees = listOf(me), maxAssign = 2))
    runBlocking { repository.local.editTask("t1", task(assignees = listOf(other), maxAssign = 2)) }

    vm.giveBack()

    assertEquals(listOf(other), stored().assignees)
    assertEquals(TaskStatus.OPEN, vm.uiState.value.status)
    assertFalse(vm.uiState.value.permissions.markDonePermission)
    assertEquals(R.string.task_details_task_changed, vm.uiState.value.errorMsg)
    assertFalse(vm.uiState.value.isUpdating)
  }

  /**
   * Breaks if a task that changed meanwhile is shown to a user whose latest role may no longer see
   * it, instead of the screen leaving, or if anything is written.
   */
  @Test
  fun take_onATaskFilledMeanwhileByAUserNowVisitor_leavesTheScreen() {
    val vm = viewModel(task())
    runBlocking { repository.local.editTask("t1", task(assignees = listOf(other))) }
    setRole(me, Role.VISITOR)

    vm.take()

    assertNull(vm.uiState.value.task)
    assertFalse(vm.uiState.value.permissions.seeTaskPermission)
    assertFalse(vm.uiState.value.isUpdating)
    assertEquals(listOf(other), stored().assignees)
  }

  /**
   * Breaks if a task that changed meanwhile is not shown when its event cannot be read: the
   * permissions already shown are kept instead.
   */
  @Test
  fun take_onATaskFilledMeanwhile_showsItEvenIfTheEventCannotBeRead() {
    val vm = viewModel(task(), repo = mockDataRepository)
    val before = vm.uiState.value.permissions
    runBlocking { repository.local.editTask("t1", task(assignees = listOf(other))) }
    controlledEvents.getFailure = IOException("offline")

    vm.take()

    assertEquals(TaskStatus.TAKEN, vm.uiState.value.status)
    assertEquals(before, vm.uiState.value.permissions)
    assertEquals(R.string.task_details_task_changed, vm.uiState.value.errorMsg)
  }

  /** Breaks if taking a task deleted meanwhile keeps the screen open or shows an error. */
  @Test
  fun take_onATaskDeletedMeanwhile_leavesTheScreen() {
    val vm = viewModel(task())
    runBlocking { repository.local.deleteTask("t1") }

    vm.take()

    assertNull(vm.uiState.value.task)
    assertFalse(vm.uiState.value.permissions.seeTaskPermission)
    assertNull(vm.uiState.value.errorMsg)
    assertFalse(vm.uiState.value.isUpdating)
    assertEquals(0, repository.editCalls)
  }

  /** Breaks if finishSaving when both updated and state.task are null fails to keep task null. */
  @Test
  fun finishSaving_whenTaskIsNullAndUpdatedIsNull_keepsTaskNull() {
    val vm = viewModel(task())
    runBlocking { repository.local.deleteTask("t1") }

    vm.take()

    assertNull(vm.uiState.value.task)
  }

  /**
   * Breaks if finishSaving when updated is non-null but seeTaskPermission is false keeps the task
   * visible instead of clearing it.
   */
  @Test
  fun finishSaving_whenUpdatedIsNotNullButSeeTaskPermissionIsFalse_clearsTask() {
    val t = task(assignees = listOf(me))
    val vm = viewModel(t, repo = mockDataRepository)

    runBlocking {
      repository.local.editTask("t1", t.copy(title = "Changed Title"))
      events.editEvent("e1", event(t, me, role = null))
    }

    vm.markDone()

    assertNull(vm.uiState.value.task)
    assertFalse(vm.uiState.value.permissions.seeTaskPermission)
  }

  /**
   * Breaks if a task that cannot be read at the tap, e.g. offline, is taken for a deleted one and
   * closes the screen, instead of keeping it open with the save error and writing nothing.
   */
  @Test
  fun take_whenTheTaskCannotBeReadAtTheTap_staysAndShowsTheSaveError() {
    val vm = viewModel(task())
    repository.getFailure = IOException("offline")

    vm.take()

    assertTrue(vm.uiState.value.permissions.seeTaskPermission)
    assertEquals(TaskStatus.OPEN, vm.uiState.value.status)
    assertEquals(R.string.task_details_save_failed, vm.uiState.value.errorMsg)
    assertFalse(vm.uiState.value.isUpdating)
    assertEquals(0, repository.editCalls)
  }

  /** Breaks if giving back a task deleted meanwhile keeps the screen open or shows an error. */
  @Test
  fun giveBack_onATaskDeletedMeanwhile_leavesTheScreen() {
    val vm = viewModel(task(assignees = listOf(me)))
    runBlocking { repository.local.deleteTask("t1") }

    vm.giveBack()

    assertNull(vm.uiState.value.task)
    assertFalse(vm.uiState.value.permissions.seeTaskPermission)
    assertNull(vm.uiState.value.errorMsg)
    assertFalse(vm.uiState.value.isUpdating)
    assertEquals(0, repository.editCalls)
  }

  /** Breaks if marking done a task deleted meanwhile keeps the screen open or shows no error. */
  @Test
  fun markDone_onATaskDeletedMeanwhile_leavesTheScreen() {
    val vm = viewModel(task(assignees = listOf(me)))
    runBlocking { repository.local.deleteTask("t1") }

    vm.markDone()

    assertNull(vm.uiState.value.task)
    assertFalse(vm.uiState.value.permissions.seeTaskPermission)
    assertEquals(R.string.task_details_save_failed, vm.uiState.value.errorMsg)
    assertFalse(vm.uiState.value.isUpdating)
    assertEquals(0, repository.editCalls)
  }

  // A role changed while the screen is open

  /** Breaks if deleteTask() deletes with the role of the last load instead of the latest one. */
  @Test
  fun deleteTask_afterTheRoleWasLowered_deletesNothingAndShowsTheNewPermissions() {
    val lead = User(uid = "owner-1")
    val vm = viewModel(task(), lead, mockDataRepository, Role.TEAM_LEAD)
    assertTrue(vm.uiState.value.canDelete)
    setRole(lead, Role.STAFF)

    vm.deleteTask()

    coVerify(exactly = 0) { mockDataRepository.deleteTask(any()) }
    assertFalse(vm.uiState.value.isUpdating)
    assertFalse(vm.uiState.value.canDelete)
    assertNull(vm.uiState.value.errorMsg)
  }

  /**
   * Breaks if take() saves for a user whose latest role no longer lets them take the task, or keeps
   * the task shown once that role may no longer see it.
   */
  @Test
  fun take_afterTheRoleWasLowered_savesNothingAndShowsTheNewPermissions() {
    val vm = viewModel(task())
    assertTrue(vm.uiState.value.canTake)
    setRole(me, Role.VISITOR)

    vm.take()

    assertTrue(stored().assignees.isEmpty())
    assertFalse(vm.uiState.value.isUpdating)
    assertFalse(vm.uiState.value.permissions.takePermission)
    assertFalse(vm.uiState.value.permissions.seeTaskPermission)
    assertNull(vm.uiState.value.task)
    assertNull(vm.uiState.value.errorMsg)
  }

  /**
   * Breaks if markDone() completes for a user whose latest role no longer lets them, or keeps the
   * task shown once that role may no longer see it.
   */
  @Test
  fun markDone_afterTheRoleWasLowered_savesNothingAndShowsTheNewPermissions() {
    val vm = viewModel(task(assignees = listOf(me)))
    assertTrue(vm.uiState.value.canMarkDone)
    setRole(me, Role.VISITOR)

    vm.markDone()

    assertFalse(stored().completed)
    assertFalse(vm.uiState.value.isUpdating)
    assertFalse(vm.uiState.value.permissions.markDonePermission)
    assertNull(vm.uiState.value.task)
    assertNull(vm.uiState.value.errorMsg)
  }

  /**
   * Breaks if markDone() with a null stillAllowed check fails to execute the checkStale path
   * without a stillAllowed filter.
   */
  @Test
  fun markDone_withNullStillAllowed_succeeds() {
    val vm = viewModel(task(assignees = listOf(me)))
    assertTrue(vm.uiState.value.canMarkDone)

    vm.markDone(stillAllowed = null)

    assertTrue(stored().completed)
    assertFalse(vm.uiState.value.isUpdating)
    assertNull(vm.uiState.value.errorMsg)
  }

  /** Breaks if giveBack() is refused or reads the role again: giving a task back loses nothing. */
  @Test
  fun giveBack_doesNotReadTheRoleAgain() {
    val vm = viewModel(task(assignees = listOf(me)), repo = mockDataRepository)
    controlledEvents.getFailure = IOException("offline")
    controlledEvents.readsBeforeFailure = 0

    vm.giveBack()

    assertTrue(stored().assignees.isEmpty())
    assertNull(vm.uiState.value.errorMsg)
  }

  /** Breaks if deleteTask() deletes, or hides the failure, when the role cannot be read again. */
  @Test
  fun deleteTask_whenTheEventCannotBeReadAtTheTap_deletesNothingAndShowsTheSaveError() {
    val vm = viewModel(task(), User(uid = "owner-1"), mockDataRepository, Role.TEAM_LEAD)
    controlledEvents.getFailure = IOException("offline")

    vm.deleteTask()

    coVerify(exactly = 0) { mockDataRepository.deleteTask(any()) }
    assertFalse(vm.uiState.value.isUpdating)
    assertEquals(R.string.task_details_save_failed, vm.uiState.value.errorMsg)
  }

  /** Breaks if take() saves, or hides the failure, when the role cannot be read again. */
  @Test
  fun take_whenTheEventCannotBeReadAtTheTap_savesNothingAndShowsTheSaveError() {
    val vm = viewModel(task(), repo = mockDataRepository)
    controlledEvents.getFailure = IOException("offline")

    vm.take()

    assertTrue(stored().assignees.isEmpty())
    assertFalse(vm.uiState.value.isUpdating)
    assertEquals(R.string.task_details_save_failed, vm.uiState.value.errorMsg)
  }

  /** Breaks if a cancelled load shows the load error, or the task cannot be loaded after it. */
  @Test
  fun cancelledLoad_showsNoErrorAndCanLoadAgain() {
    repository.getFailure = CancellationException("cancelled")
    val vm = viewModel(task())

    assertNull(vm.uiState.value.errorMsg)
    assertNull(vm.uiState.value.task)

    repository.getFailure = null
    vm.load()

    assertEquals(TaskStatus.OPEN, vm.uiState.value.status)
  }

  /** Breaks if "Take" can be tapped while a load or a save runs, or without the permission. */
  @Test
  fun canTake_needsAnOpenTaskThePermissionAndAnIdleScreen() {
    val idle =
        TaskDetailsUiState(
            currentUserId = me.uid,
            task = task(),
            isLoading = false,
            permissions = TaskDetailsPermissions(takePermission = true),
        )

    assertTrue(idle.canTake)
    assertFalse(idle.copy(isLoading = true).canTake)
    assertFalse(idle.copy(isUpdating = true).canTake)
    assertFalse(idle.copy(permissions = TaskDetailsPermissions()).canTake)
    assertFalse(idle.copy(task = task(assignees = listOf(other))).canTake)
  }

  /**
   * Breaks if markDone() completes or hides the error when the task changed in Firestore since it
   * was loaded.
   */
  @Test
  fun markDone_onATaskChangedSinceLoad_savesNothingShowsTheNewTaskAndAnError() {
    val initialTask = task(assignees = listOf(me))
    val vm = viewModel(initialTask)
    assertTrue(vm.uiState.value.canMarkDone)

    val changedTask = initialTask.copy(title = "Changed title")
    runBlocking { repository.local.editTask("t1", changedTask) }

    vm.markDone()

    assertFalse(stored().completed)
    assertFalse(vm.uiState.value.isUpdating)
    assertEquals("Changed title", vm.uiState.value.task?.title)
    assertEquals(R.string.task_details_task_changed, vm.uiState.value.errorMsg)
  }

  /**
   * Breaks if markDone() on a task deleted in Firestore since load saves or stays on the screen.
   */
  @Test
  fun markDone_onATaskDeletedSinceLoad_savesNothingLeavesTheScreenAndShowsAnError() {
    val initialTask = task(assignees = listOf(me))
    val vm = viewModel(initialTask)
    assertTrue(vm.uiState.value.canMarkDone)

    runBlocking { repository.local.deleteTask("t1") }

    vm.markDone()

    assertFalse(vm.uiState.value.isUpdating)
    assertFalse(vm.uiState.value.permissions.seeTaskPermission)
    assertEquals(R.string.task_details_save_failed, vm.uiState.value.errorMsg)
  }

  /**
   * Breaks if markDone() on a task changed in Firestore leaves the task shown when the user can no
   * longer see it.
   */
  @Test
  fun markDone_onATaskChangedSinceLoad_whenUserLostSeeTaskPermission_savesNothingAndLeavesScreen() {
    val initialTask = task(assignees = listOf(me))
    val vm = viewModel(initialTask)
    assertTrue(vm.uiState.value.canMarkDone)

    val changedTask = initialTask.copy(title = "Changed title")
    runBlocking {
      repository.local.editTask("t1", changedTask)
      val event = events.getEvent("e1")
      events.editEvent(
          "e1",
          event.copy(members = listOf(eventOwner), roles = mapOf(eventOwner.uid to Role.OWNER)),
      )
    }

    vm.markDone()

    assertFalse(stored().completed)
    assertFalse(vm.uiState.value.isUpdating)
    assertNull(vm.uiState.value.task)
    assertFalse(vm.uiState.value.permissions.seeTaskPermission)
    assertEquals(R.string.task_details_task_changed, vm.uiState.value.errorMsg)
  }

  /**
   * Breaks if markDone() on a task where the user was removed from assignees leaves the user as
   * assignee or sets no error.
   */
  @Test
  fun markDone_whenUserRemovedFromAssignees_showsTaskChangedErrorAndUpdatesTask() {
    val vm = viewModel(task(assignees = listOf(me)))
    assertTrue(vm.uiState.value.canMarkDone)

    runBlocking { repository.local.editTask("t1", task(assignees = emptyList())) }

    vm.markDone()

    assertFalse(stored().completed)
    assertFalse(vm.uiState.value.canMarkDone)
    assertEquals(R.string.task_details_task_changed, vm.uiState.value.errorMsg)
  }

  /**
   * Breaks if markDone() rejects an unchanged task when a co-assignee's profile or tasksAssigned
   * changes.
   */
  @Test
  fun markDone_whenCoAssigneeTakesAnotherTask_succeeds() {
    val user2 = User(uid = "u2", name = "Other", surname = "User", tasksAssigned = listOf("t2"))
    val initialTask = task(assignees = listOf(me, user2), maxAssign = 2)
    val vm = viewModel(initialTask)
    assertTrue(vm.uiState.value.canMarkDone)

    val updatedUser2 = user2.addAssignedTask("t3")
    val storedTask = initialTask.copy(assignees = listOf(me, updatedUser2))
    runBlocking { repository.local.editTask("t1", storedTask) }

    vm.markDone()

    assertTrue(stored().completed)
    assertFalse(vm.uiState.value.isUpdating)
    assertNull(vm.uiState.value.errorMsg)
  }

  /** Breaks if markDone() fails when a co-assignee updates their profile name. */
  @Test
  fun markDone_whenCoAssigneeRenamesThemselves_succeeds() {
    val initialTask = task(assignees = listOf(me, other), maxAssign = 2)
    val vm = viewModel(initialTask)
    assertTrue(vm.uiState.value.canMarkDone)

    val updatedOther = other.copy(name = "New Name")
    val storedTask = initialTask.copy(assignees = listOf(me, updatedOther))
    runBlocking { repository.local.editTask("t1", storedTask) }

    vm.markDone()

    assertTrue(stored().completed)
    assertFalse(vm.uiState.value.isUpdating)
    assertNull(vm.uiState.value.errorMsg)
  }

  /**
   * Breaks if a failed markDone() when the user loses seeTaskPermission fails to clear the task and
   * leave the screen.
   */
  @Test
  fun failedMarkDone_whenUserLostSeeTaskPermission_clearsTaskAndLeavesScreen() {
    val vm = viewModel(task(assignees = listOf(me)), repo = mockDataRepository)
    repository.editFailure = IOException("no network")

    var reads = 0
    controlledEvents.onGetEvent = {
      if (reads++ > 0) {
        runBlocking {
          val event = events.getEvent("e1")
          events.editEvent(
              "e1",
              event.copy(
                  members = listOf(eventOwner),
                  roles = mapOf(eventOwner.uid to Role.OWNER),
              ),
          )
        }
      }
    }

    vm.markDone()

    assertFalse(vm.uiState.value.isUpdating)
    assertNull(vm.uiState.value.task)
    assertFalse(vm.uiState.value.permissions.seeTaskPermission)
    assertNull(vm.uiState.value.errorMsg)
  }

  /**
   * Breaks if a failed save whose re-read also fails closes the screen instead of showing the
   * error.
   */
  @Test
  fun failedMarkDone_whenTheTaskCannotBeReadEither_staysAndShowsTheSaveError() {
    val vm = viewModel(task(assignees = listOf(me)))
    repository.getFailure = IOException("offline")

    vm.markDone()

    assertTrue(vm.uiState.value.permissions.seeTaskPermission)
    assertEquals(R.string.task_details_save_failed, vm.uiState.value.errorMsg)
  }
}
