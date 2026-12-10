package com.android.festivar.ui.event.details

// Co-authored-by: Copilot App
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>

import com.android.festivar.R
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.task.Task
import com.android.festivar.model.task.TasksRepositoryLocal
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepositoryLocal
import com.android.festivar.ui.event.MembersFixture
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EventDetailsViewModelTest {

  private val dispatcher = StandardTestDispatcher()

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  /** Breaks if fetchEvent does not load the event of the id given to the ViewModel. */
  @Test
  fun fetchEventLoadsEvent() = runTest {
    val event = testEvent("event-1")
    val viewModel =
        EventDetailsViewModel(
            dataRepositoryWith(EventsRepositoryLocal(listOf(event))),
            event.eventId,
            "owner",
        )
    viewModel.fetchEvent()

    advanceUntilIdle()

    assertEquals(event, viewModel.uiState.value.event)
  }

  /** Breaks if a repository failure does not report a load error, or keeps loading. */
  @Test
  fun fetchEventReportsErrorWhenRepositoryFails() = runTest {
    val viewModel =
        EventDetailsViewModel(
            dataRepositoryWith(
                object : EventsRepository by EventsRepositoryLocal() {
                  override suspend fun getEvent(eventId: String): Event {
                    throw IllegalStateException("fetch failed")
                  }
                }
            ),
            eventId = "missing",
            currentUserId = "owner",
        )

    viewModel.fetchEvent()
    advanceUntilIdle()

    assertNull(viewModel.uiState.value.event)
    assertTrue(viewModel.uiState.value.hasLoadError)
    assertFalse(viewModel.uiState.value.isLoading)
  }

  /** Breaks if a failed reload drops the event shown, or reports no load error. */
  @Test
  fun failedRefetchKeepsTheEventAndReportsTheError() = runTest {
    var shouldFail = false
    val event = testEvent("event-1")
    val repository =
        object : EventsRepository by EventsRepositoryLocal(listOf(event)) {
          override suspend fun getEvent(eventId: String): Event {
            if (shouldFail) throw IllegalStateException("fetch failed")
            return event
          }
        }
    val viewModel = EventDetailsViewModel(dataRepositoryWith(repository), event.eventId, "owner")

    viewModel.fetchEvent()
    advanceUntilIdle()
    shouldFail = true
    viewModel.fetchEvent()
    advanceUntilIdle()

    assertEquals(event, viewModel.uiState.value.event)
    assertTrue(viewModel.uiState.value.hasLoadError)
  }

  /** Breaks if a successful reload keeps the error of the failed one. */
  @Test
  fun successfulRefetchClearsPreviousError() = runTest {
    var shouldFail = true
    val event = testEvent("event-1")
    val repository =
        object : EventsRepository by EventsRepositoryLocal(listOf(event)) {
          override suspend fun getEvent(eventId: String): Event {
            if (shouldFail) throw IllegalStateException("fetch failed")
            return event
          }
        }
    val viewModel = EventDetailsViewModel(dataRepositoryWith(repository), event.eventId, "owner")
    viewModel.fetchEvent()

    advanceUntilIdle()
    assertTrue(viewModel.uiState.value.hasLoadError)

    shouldFail = false
    viewModel.fetchEvent()
    advanceUntilIdle()

    assertEquals(event, viewModel.uiState.value.event)
    assertFalse(viewModel.uiState.value.hasLoadError)
  }

  /** Breaks if a cancelled fetch shows the fetch error. */
  @Test
  fun fetchEventDoesNotConvertCancellationExceptionIntoFetchError() = runTest {
    val viewModel =
        EventDetailsViewModel(
            dataRepositoryWith(
                object : EventsRepository by EventsRepositoryLocal() {
                  override suspend fun getEvent(eventId: String): Event {
                    throw CancellationException("fetch cancelled")
                  }
                }
            ),
            eventId = "event-1",
            currentUserId = "owner",
        )
    viewModel.fetchEvent()
    advanceUntilIdle()

    assertNull(viewModel.uiState.value.event)
    assertFalse(viewModel.uiState.value.hasLoadError)
  }

  /** Breaks if the owner of the event cannot edit it, so they never get the menu. */
  @Test
  fun ownerOfTheEventCanEditIt() = runTest {
    val event = testEvent("event-1")
    val viewModel =
        EventDetailsViewModel(
            dataRepositoryWith(EventsRepositoryLocal(listOf(event))),
            event.eventId,
            event.ownerId,
        )
    viewModel.fetchEvent()
    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.permissions.canEditEvent)
  }

  /**
   * Breaks if a user who is not a member of the event gets the event, permissions or a loading
   * error on the first load instead of only [EventDetailsUIState.isKicked].
   */
  @Test
  fun aUserWhoIsNotAMemberOnlyGetsIsKickedOnTheFirstLoad() = runTest {
    val event = testEvent("event-1")
    val viewModel =
        EventDetailsViewModel(
            dataRepositoryWith(EventsRepositoryLocal(listOf(event))),
            event.eventId,
            "stranger",
        )
    viewModel.fetchEvent()
    advanceUntilIdle()

    assertEquals(EventDetailsUIState(isKicked = true), viewModel.uiState.value)
  }

  /** Breaks if a failed reload takes the owner's rights away from the event still shown. */
  @Test
  fun failedRefetchKeepsThePermissions() = runTest {
    var shouldFail = false
    val event = testEvent("event-1")
    val repository =
        object : EventsRepository by EventsRepositoryLocal(listOf(event)) {
          override suspend fun getEvent(eventId: String): Event {
            if (shouldFail) throw IllegalStateException("fetch failed")
            return event
          }
        }
    val viewModel = EventDetailsViewModel(dataRepositoryWith(repository), event.eventId, "owner")
    viewModel.fetchEvent()
    advanceUntilIdle()
    shouldFail = true
    viewModel.fetchEvent()
    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.permissions.canEditEvent)
  }

  // ******************************* Roles and members ******************************* //

  private val owner = MembersFixture.organizer
  private val manager = MembersFixture.lea
  private val staff = MembersFixture.tom
  private val visitor = MembersFixture.sara
  private val rolesEvent =
      MembersFixture.eventWithRoles(
          manager to Role.STAFF_MANAGER,
          staff to Role.STAFF,
          visitor to Role.VISITOR,
      )

  /**
   * Breaks if the owner cannot delete the event, a staff manager can delete it or cannot edit it or
   * manage roles, a staff member can edit or manage roles or cannot see the AR view, or a visitor
   * gets any right.
   */
  @Test
  fun theScreenPermissionsFollowTheRoleOfTheCurrentUser() = runTest {
    val staffView =
        EventDetailsPermissions(
            canSeeMembers = true,
            canSeeTasks = true,
            canSeeChats = true,
            canSeeAr = true,
            canLeaveEvent = true,
        )
    val managerView = staffView.copy(canEditEvent = true, canManageRoles = true)
    mapOf(
            owner to managerView.copy(canDeleteEvent = true, canLeaveEvent = false),
            manager to managerView,
            staff to staffView,
            visitor to EventDetailsPermissions(canLeaveEvent = true),
        )
        .forEach { (user, expected) ->
          val permissions = loadedViewModel(user.uid).uiState.value.permissions
          assertEquals(user.name, expected, permissions.copy(members = emptyMap()))
        }
  }

  /**
   * Breaks if the roles a member can be given are not listed from the highest, or if someone not
   * strictly above them can manage them, e.g. a staff manager acting on the owner or kicking.
   */
  @Test
  fun aMemberCanOnlyBeManagedByTheRolesAboveTheirsFromTheHighest() = runTest {
    val ofOwner = loadedViewModel(owner.uid).uiState.value.permissions
    val ofManager = loadedViewModel(manager.uid).uiState.value.permissions
    val belowManager = listOf(Role.TEAM_LEAD, Role.STAFF, Role.VISITOR)

    assertEquals(
        MemberPermissions(listOf(Role.ADMIN, Role.STAFF_MANAGER) + belowManager, canKick = true),
        ofOwner.onMember(visitor.uid),
    )
    assertEquals(MemberPermissions(belowManager), ofManager.onMember(visitor.uid))
    assertEquals(MemberPermissions(), ofManager.onMember(owner.uid))
    assertEquals(MemberPermissions(), ofManager.onMember(manager.uid))
  }

  /** Breaks if a new role is not saved and shown, or drops a change saved since the load. */
  @Test
  fun changeRoleSavesTheNewRoleOnTheLatestEvent() = runTest {
    val repository = EventsRepositoryLocal(listOf(rolesEvent))
    val viewModel = loadedViewModel(owner.uid, repository)
    repository.editEvent(rolesEvent.eventId, rolesEvent.copy(title = "Renamed"))

    viewModel.changeRole(visitor.uid, Role.TEAM_LEAD)
    advanceUntilIdle()

    val saved = repository.getEvent(rolesEvent.eventId)
    assertEquals("Renamed", saved.title)
    assertEquals(Role.TEAM_LEAD, saved.roleOf(visitor.uid))
    assertEquals(saved, viewModel.uiState.value.event)
  }

  /**
   * Breaks if a saved change of role keeps the error of a failed reload above the event it saved.
   */
  @Test
  fun aSavedChangeOfRoleClearsTheErrorOfAFailedReload() = runTest {
    val stored = EventsRepositoryLocal(listOf(rolesEvent))
    var shouldFail = false
    val repository =
        object : EventsRepository by stored {
          override suspend fun getEvent(eventId: String): Event {
            if (shouldFail) throw IllegalStateException("fetch failed")
            return stored.getEvent(eventId)
          }
        }
    val viewModel = loadedViewModel(owner.uid, repository)
    shouldFail = true
    viewModel.fetchEvent()
    advanceUntilIdle()
    assertTrue(viewModel.uiState.value.hasLoadError)
    shouldFail = false

    viewModel.changeRole(visitor.uid, Role.TEAM_LEAD)
    advanceUntilIdle()

    assertEquals(Role.TEAM_LEAD, viewModel.uiState.value.event?.roleOf(visitor.uid))
    assertFalse(viewModel.uiState.value.hasLoadError)
  }

  /** Breaks if a kicked member stays in the event, or the screen still offers actions on them. */
  @Test
  fun kickMemberRemovesThemAndTheActionsOnThem() = runTest {
    val repository = EventsRepositoryLocal(listOf(rolesEvent))
    val viewModel = loadedViewModel(owner.uid, repository)

    viewModel.kickMember(visitor.uid)
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertEquals(repository.getEvent(rolesEvent.eventId), state.event)
    assertFalse(visitor in state.event!!.members)
    assertFalse(visitor.uid in state.permissions.members)
  }

  /**
   * Breaks if a staff member demoted to visitor stays assigned to the tasks of the event, or the
   * screen does not show the event reloaded with the new role and the task without them.
   */
  @Test
  fun changeRoleToVisitorUnassignsTheMemberAndShowsTheReloadedEvent() = runTest {
    val task =
        Task(
            taskId = "task-1",
            eventId = rolesEvent.eventId,
            title = "Set up the stage",
            assignees = listOf(staff),
            ownerId = owner.uid,
        )
    val event = rolesEvent.copy(tasks = listOf(task))
    val events = EventsRepositoryLocal(listOf(event))
    val tasks = TasksRepositoryLocal().apply { addTask(task) }
    val users =
        UsersRepositoryLocal(
            event.members.map {
              val listed = if (it == owner || it == staff) listOf(task.taskId) else emptyList()
              it.copy(joinedEvents = listOf(event.eventId), tasksAssigned = listed)
            }
        )
    val dataRepository =
        DataRepositoryLocal(
            authRepository = FakeAuthRepository(),
            tasksRepository = tasks,
            eventsRepository = events,
            usersRepository = users,
        )
    val viewModel = EventDetailsViewModel(dataRepository, event.eventId, owner.uid)
    viewModel.fetchEvent()
    advanceUntilIdle()

    viewModel.changeRole(staff.uid, Role.VISITOR)
    advanceUntilIdle()

    val shown = viewModel.uiState.value.event!!
    assertEquals(events.getEvent(event.eventId), shown)
    assertEquals(Role.VISITOR, shown.roleOf(staff.uid))
    assertTrue(shown.tasks.single().assignees.isEmpty())
    assertTrue(tasks.getTask(task.taskId).assignees.isEmpty())
    assertTrue(users.getUser(staff.uid).tasksAssigned.isEmpty())
    assertFalse(viewModel.uiState.value.isUpdating)
  }

  /**
   * Breaks if the ViewModel changes a role without DataRepository.changeRole, or not with the
   * current user as the actor, so the tasks of a demoted member are not cleaned up.
   */
  @Test
  fun changeRoleGoesThroughTheDataRepositoryWithTheCurrentUserAsActor() = runTest {
    val base = MembersFixture.dataRepositoryWith(rolesEvent)
    val calls = mutableListOf<List<Any>>()
    val dataRepository =
        object : DataRepository by base {
          override suspend fun changeRole(
              eventId: String,
              actorId: String,
              userId: String,
              newRole: Role,
          ) {
            calls += listOf(eventId, actorId, userId, newRole)
            base.changeRole(eventId, actorId, userId, newRole)
          }
        }
    val viewModel = EventDetailsViewModel(dataRepository, rolesEvent.eventId, manager.uid)
    viewModel.fetchEvent()
    advanceUntilIdle()

    viewModel.changeRole(visitor.uid, Role.STAFF)
    advanceUntilIdle()

    assertEquals(listOf(listOf(rolesEvent.eventId, manager.uid, visitor.uid, Role.STAFF)), calls)
    assertEquals(base.eventsRepository.getEvent(rolesEvent.eventId), viewModel.uiState.value.event)
  }

  /**
   * Breaks if a role the current user may not give is saved, or the refusal shows no error or
   * changes the event shown.
   */
  @Test
  fun aChangeOfRoleTheUserMayNotMakeWritesNothingAndShowsTheError() = runTest {
    val repository = EventsRepositoryLocal(listOf(rolesEvent))
    val viewModel = loadedViewModel(staff.uid, repository)

    viewModel.changeRole(visitor.uid, Role.STAFF)
    advanceUntilIdle()

    assertEquals(rolesEvent, repository.getEvent(rolesEvent.eventId))
    assertEquals(rolesEvent, viewModel.uiState.value.event)
    assertEquals(R.string.event_details_change_role_failed, viewModel.uiState.value.errorMsg)
  }

  /**
   * Breaks if a failed save does not show its own message until it is cleared, changes the event
   * shown, or stays in progress.
   */
  @Test
  fun aFailedChangeOfRoleOrKickShowsItsErrorUntilCleared() = runTest {
    val viewModel = loadedViewModel(owner.uid, MembersFixture.failingToSave(rolesEvent))
    val saves: List<Pair<() -> Unit, Int>> =
        listOf(
            {
              viewModel.changeRole(visitor.uid, Role.STAFF)
            } to R.string.event_details_change_role_failed,
            { viewModel.kickMember(visitor.uid) } to R.string.event_details_kick_failed,
        )

    saves.forEach { (save, message) ->
      save()
      advanceUntilIdle()
      val state = viewModel.uiState.value
      assertEquals(EventDetailsUIState(rolesEvent, state.permissions, errorMsg = message), state)

      viewModel.clearError()
      assertNull(viewModel.uiState.value.errorMsg)
    }
  }

  /**
   * Breaks if a second change, a deletion or a reload runs while a change is saved, e.g. on a
   * double tap.
   */
  @Test
  fun nothingElseRunsWhileAChangeIsBeingSaved() = runTest {
    val stored = EventsRepositoryLocal(listOf(rolesEvent))
    val release = CompletableDeferred<Unit>()
    var saves = 0
    val repository =
        object : EventsRepository by stored {
          override suspend fun editEvent(eventId: String, newValue: Event) {
            saves++
            release.await()
            stored.editEvent(eventId, newValue)
          }
        }
    val viewModel = loadedViewModel(owner.uid, repository)
    viewModel.changeRole(visitor.uid, Role.STAFF)

    viewModel.changeRole(visitor.uid, Role.TEAM_LEAD)
    viewModel.kickMember(visitor.uid)
    viewModel.deleteEvent()
    viewModel.fetchEvent()
    advanceUntilIdle()

    assertEquals(1, saves)
    assertFalse(viewModel.uiState.value.isDeleted)
    assertTrue(viewModel.uiState.value.isUpdating)
    assertEquals(rolesEvent, viewModel.uiState.value.event)
    release.complete(Unit)
    advanceUntilIdle()
    assertEquals(Role.STAFF, viewModel.uiState.value.event?.roleOf(visitor.uid))
    assertFalse(viewModel.uiState.value.isUpdating)
  }

  /**
   * Breaks if a reload blanks the event shown before its result, or if a member kicked meanwhile
   * keeps the event, its permissions or gets a fetch error instead of only
   * [EventDetailsUIState.isKicked], which makes the screen leave.
   */
  @Test
  fun aReloadKeepsTheEventUntilItFindsTheUserWasKicked() = runTest {
    val stored = EventsRepositoryLocal(listOf(rolesEvent))
    var gate: CompletableDeferred<Unit>? = null
    val repository =
        object : EventsRepository by stored {
          override suspend fun getEvent(eventId: String): Event {
            gate?.await()
            return stored.getEvent(eventId)
          }
        }
    val viewModel = loadedViewModel(staff.uid, repository)
    stored.editEvent(rolesEvent.eventId, rolesEvent.removeMember(staff.uid))
    gate = CompletableDeferred()

    viewModel.fetchEvent()
    advanceUntilIdle()
    assertEquals(rolesEvent, viewModel.uiState.value.event)
    assertTrue(viewModel.uiState.value.isLoading)
    gate.complete(Unit)
    advanceUntilIdle()

    assertEquals(EventDetailsUIState(isKicked = true), viewModel.uiState.value)
  }

  /**
   * Breaks if a reload still running when a change of role, the deletion or a newer reload starts
   * is not cancelled, still writes its late event or its loading error over their result, or keeps
   * the loading indicator on after a change of role or a deletion stopped it.
   */
  @Test
  fun aReloadOvertakenByAChangeADeletionOrANewerReloadNeverReachesTheState() = runTest {
    val staleEvent = Result.success(rolesEvent.copy(title = "Stale"))
    val staleFailure = Result.failure<Event>(IllegalStateException("stale failure"))

    val (roleBefore, roleAfter) =
        statesAroundALateReload(staleEvent) { viewModel, _ ->
          viewModel.changeRole(visitor.uid, Role.TEAM_LEAD)
        }
    assertEquals(Role.TEAM_LEAD, roleBefore.event?.roleOf(visitor.uid))
    assertEquals("change of role", roleBefore, roleAfter)
    assertFalse("change of role", roleAfter.isLoading)

    val (deleteBefore, deleteAfter) =
        statesAroundALateReload(staleFailure) { viewModel, _ -> viewModel.deleteEvent() }
    assertTrue(deleteBefore.isDeleted)
    assertEquals("deletion", deleteBefore, deleteAfter)
    assertFalse("deletion", deleteAfter.isLoading)

    val (reloadBefore, reloadAfter) =
        statesAroundALateReload(staleEvent) { viewModel, stored ->
          stored.editEvent(rolesEvent.eventId, rolesEvent.copy(title = "Renamed"))
          viewModel.fetchEvent()
        }
    assertEquals("Renamed", reloadBefore.event?.title)
    assertEquals("newer reload", reloadBefore, reloadAfter)
  }

  /**
   * Holds a reload of [rolesEvent] in a repository that ignores cancellation, runs [overtake], then
   * ends the reload with [late]. Returns the state before and after that late end.
   */
  private suspend fun TestScope.statesAroundALateReload(
      late: Result<Event>,
      overtake: suspend (EventDetailsViewModel, EventsRepositoryLocal) -> Unit,
  ): Pair<EventDetailsUIState, EventDetailsUIState> {
    val stored = EventsRepositoryLocal(listOf(rolesEvent))
    var held: CompletableDeferred<Event>? = null
    val repository =
        object : EventsRepository by stored {
          override suspend fun getEvent(eventId: String): Event =
              held?.let { withContext(NonCancellable) { it.await() } } ?: stored.getEvent(eventId)
        }
    val viewModel = loadedViewModel(owner.uid, repository)
    val reload = CompletableDeferred<Event>().also { held = it }
    viewModel.fetchEvent()
    advanceUntilIdle()
    held = null
    overtake(viewModel, stored)
    advanceUntilIdle()
    val before = viewModel.uiState.value
    late.fold(reload::complete, reload::completeExceptionally)
    advanceUntilIdle()
    return before to viewModel.uiState.value
  }

  /**
   * Breaks if an event that cannot be found is reported as a load to retry, or keeps the event, its
   * permissions or an error, so the screen does not leave.
   */
  @Test
  fun anEventThatCannotBeFoundOnlyGetsIsGone() = runTest {
    val repository = EventsRepositoryLocal(listOf(rolesEvent))
    val viewModel = loadedViewModel(staff.uid, repository)
    repository.deleteEvent(rolesEvent.eventId)

    viewModel.fetchEvent()
    advanceUntilIdle()

    assertEquals(EventDetailsUIState(isGone = true), viewModel.uiState.value)
  }

  /** Breaks if a leave by the owner reaches the repository or changes what the screen shows. */
  @Test
  fun theOwnerCannotLeave() = runTest {
    var quits = 0
    val viewModel = loadedViewModel(owner.uid, quittingWith { _, _ -> quits++ })
    val before = viewModel.uiState.value

    viewModel.leaveEvent()
    advanceUntilIdle()

    assertEquals(0, quits)
    assertEquals(before, viewModel.uiState.value)
  }

  /**
   * Breaks if a second tap leaves twice, a failed leave leaves the screen, hides the event or its
   * actions or says nothing, or a leave removes somebody else or does not make the screen leave.
   */
  @Test
  fun aLeaveRunsOnceFailsVisiblyThenLeavesOnTheNextTry() = runTest {
    val gate = CompletableDeferred<Unit>()
    val quits = mutableListOf<Pair<String, String>>()
    val viewModel =
        loadedViewModel(
            staff.uid,
            quittingWith { eventId, userId ->
              quits += eventId to userId
              if (quits.size == 1) {
                gate.await()
                throw IllegalStateException("leave failed")
              }
            },
        )
    val loaded = viewModel.uiState.value
    assertTrue(loaded.canLeave)

    viewModel.leaveEvent()
    advanceUntilIdle()
    viewModel.leaveEvent()
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.canLeave)
    assertEquals(1, quits.size)
    gate.complete(Unit)
    advanceUntilIdle()

    assertEquals(
        loaded.copy(errorMsg = R.string.event_details_leave_failed),
        viewModel.uiState.value,
    )
    viewModel.leaveEvent()
    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.hasLeft)
    assertEquals(List(2) { rolesEvent.eventId to staff.uid }, quits)
  }

  /** A [DataRepository] of [rolesEvent] whose `quitEvent` runs [onQuit] instead. */
  private fun quittingWith(onQuit: suspend (String, String) -> Unit): DataRepository {
    val base = MembersFixture.dataRepositoryWith(rolesEvent)
    return object : DataRepository by base {
      override suspend fun quitEvent(eventId: String, userId: String) = onQuit(eventId, userId)
    }
  }

  /** An [EventDetailsViewModel] of [rolesEvent], stored in [repository], loaded for [userId]. */
  private fun TestScope.loadedViewModel(
      userId: String,
      repository: EventsRepository = EventsRepositoryLocal(listOf(rolesEvent)),
  ): EventDetailsViewModel =
      loadedViewModel(userId, MembersFixture.dataRepositoryWith(rolesEvent, repository))

  private fun TestScope.loadedViewModel(
      userId: String,
      dataRepository: DataRepository,
  ): EventDetailsViewModel {
    val viewModel = EventDetailsViewModel(dataRepository, rolesEvent.eventId, userId)
    viewModel.fetchEvent()
    advanceUntilIdle()
    return viewModel
  }

  /**
   * Breaks if the organizer's deletion does not delete event-1, does not mark it deleted, or turns
   * isDeleting back off afterwards.
   */
  @Test
  fun ownerDeletesTheEventThenLeaves() = runTest {
    val deleted = mutableListOf<String>()
    val viewModel = loadedViewModel("owner") { deleted += it }

    viewModel.deleteEvent()
    advanceUntilIdle()

    assertEquals(listOf("event-1"), deleted)
    assertTrue(viewModel.uiState.value.isDeleted)
    assertTrue(viewModel.uiState.value.isDeleting)
  }

  /** Breaks if a volunteer can delete the event of its organizer. */
  @Test
  fun volunteerCannotDeleteTheEvent() = runTest {
    val deleted = mutableListOf<String>()
    val viewModel = loadedViewModel("volunteer") { deleted += it }

    viewModel.deleteEvent()
    advanceUntilIdle()

    assertTrue(deleted.isEmpty())
    assertFalse(viewModel.uiState.value.isDeleted)
  }

  /** Breaks if a failed deletion leaves the screen, hides the event or shows no error. */
  @Test
  fun failedDeletionKeepsTheEventAndShowsAnError() = runTest {
    val viewModel = loadedViewModel("owner") { throw IllegalStateException("delete failed") }

    viewModel.deleteEvent()
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertFalse(state.isDeleted)
    assertEquals("event-1", state.event?.eventId)
    assertEquals(R.string.event_details_delete_error, state.errorMsg)
    assertFalse(state.isDeleting)
  }

  /**
   * Breaks if a second tap deletes the event twice, if a change of role runs during the deletion,
   * or if a reload during the deletion resets the screen, so the organizer could tap Delete again.
   */
  @Test
  fun deletionRunsOnceAndIsNotResetByAReload() = runTest {
    val gate = CompletableDeferred<Unit>()
    var deletions = 0
    val viewModel =
        loadedViewModel("owner") {
          deletions++
          gate.await()
        }

    viewModel.deleteEvent()
    advanceUntilIdle()
    viewModel.deleteEvent()
    viewModel.changeRole("volunteer", Role.TEAM_LEAD)
    viewModel.fetchEvent()
    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.isDeleting)
    assertFalse(viewModel.uiState.value.isDeleted)
    assertEquals(testEvent("event-1"), viewModel.uiState.value.event)
    gate.complete(Unit)
    advanceUntilIdle()
    assertEquals(1, deletions)
    assertTrue(viewModel.uiState.value.isDeleted)
  }

  /**
   * Breaks if a cancelled deletion stays in progress, so the event can never be deleted again, or
   * is taken for a success, so the screen leaves.
   */
  @Test
  fun cancelledDeletionCanBeRetried() = runTest {
    val viewModel = loadedViewModel("owner") { throw CancellationException("cancelled") }

    viewModel.deleteEvent()
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isDeleting)
    assertFalse(viewModel.uiState.value.isDeleted)
    assertNull(viewModel.uiState.value.errorMsg)
  }

  /**
   * A view model of `event-1`, loaded for [currentUserId], whose repository runs [onDelete] instead
   * of deleting the event.
   */
  private fun TestScope.loadedViewModel(
      currentUserId: String,
      onDelete: suspend (String) -> Unit,
  ): EventDetailsViewModel {
    val base = dataRepositoryWith(EventsRepositoryLocal(listOf(testEvent("event-1"))))
    val dataRepository =
        object : DataRepository by base {
          override suspend fun deleteEvent(eventId: String) = onDelete(eventId)
        }
    val viewModel = EventDetailsViewModel(dataRepository, "event-1", currentUserId)
    viewModel.fetchEvent()
    advanceUntilIdle()
    return viewModel
  }

  private fun dataRepositoryWith(eventsRepository: EventsRepository) =
      DataRepositoryLocal(
          authRepository = FakeAuthRepository(),
          eventsRepository = eventsRepository,
      )

  private fun testEvent(eventId: String): Event {
    val start = ZonedDateTime.of(2026, 10, 16, 10, 0, 0, 0, ZoneId.of("Europe/Zurich"))
    return Event(
        eventId = eventId,
        ownerId = "owner",
        title = "Test event",
        startDate = start,
        endDate = start.plusHours(2),
        members = listOf(User(uid = "owner"), User(uid = "volunteer")),
    )
  }
}
