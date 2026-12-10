// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.task.mytasks

import com.android.festivar.R
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.firestore.NotCachedException
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.model.task.Priority
import com.android.festivar.model.task.Task
import com.android.festivar.model.task.TasksRepositoryLocal
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepository
import com.android.festivar.model.user.UsersRepositoryLocal
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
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

@OptIn(ExperimentalCoroutinesApi::class)
class MyTasksViewModelTest {
  private val clock = Clock.fixed(at(10, 0).toInstant(), ZONE)
  private val me = User("me")

  private val power =
      task(
          "power",
          FETE,
          "Run power to stage",
          at(10, 30),
          Priority.URGENT,
          location = Location("Main stage", GeoPosition(46.5195, 6.5672)),
      )
  private val amps = task("amps", FETE, "Carry the amps", at(10, 30), done = true)
  private val bar = task("bar", FETE, "Clean the bar", at(9, 0), Priority.URGENT, done = true)
  private val tables = task("tables", NOEL, "Set up tables", at(8, 0), Priority.HIGH)
  private val tents = task("tents", FETE, "Fold the tents", at(9, 0).plusDays(1), Priority.LOW)
  private val litter = task("litter", GONE, "Pick up litter", start = null)

  /** In [me]'s tasksAssigned because they created it, but they did not take it. */
  private val created = Task("created", FETE, "Draw the map", ownerId = me.uid)

  private val tasks = TasksRepositoryLocal()
  private val events = EventsRepositoryLocal()
  private val users = UsersRepositoryLocal()

  /**
   * Routes viewModelScope to the test dispatcher and stores the tasks above, [me] listing all of
   * them, and the events [FETE] and [NOEL]; [GONE] is left out, as an event that was deleted.
   */
  @Before
  fun setUp() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
    runBlocking {
      val all = listOf(power, amps, bar, tables, tents, litter, created)
      all.forEach { tasks.addTask(it) }
      users.addUser(me.copy(tasksAssigned = all.map { it.taskId }))
      events.addEvent(event(FETE, "Summer fest"))
      events.addEvent(event(NOEL, "Christmas market"))
    }
  }

  /** Gives Dispatchers.Main back, so the next test class starts clean. */
  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  /**
   * A ViewModel signed in as [me] on the fixed clock, with one [MyTasksViewModel.refresh] called
   * the way the screen's first resume does.
   */
  private fun myTasks(
      usersRepo: UsersRepository = users,
      eventsRepo: EventsRepository = events,
      viewerClock: Clock = clock,
      userId: String = me.uid,
  ) =
      MyTasksViewModel(
              userId,
              DataRepositoryLocal(FakeAuthRepository(), tasks, eventsRepo, usersRepo),
              viewerClock,
          )
          .also { it.refresh() }

  /** Every visible row, in section then row order. */
  private fun MyTasksUiState.rows() = sections.flatMap { it.rows }

  /** The ids of every visible row, in section then row order. */
  private fun MyTasksUiState.visibleIds() = rows().map { it.task.taskId }

  /** Breaks if a task the user created without taking it is shown, or the load reports an error. */
  @Test
  fun onlyTheTasksTheUserTookAreShown() {
    val state = myTasks().uiState.value

    assertFalse(state.isLoading)
    assertNull(state.errorMsg)
    assertEquals(6, state.totalTasks)
    assertFalse("created" in state.visibleIds())
  }

  /**
   * Breaks if the days are out of order, tasks without a start are not last, or a day's rows are
   * not sorted by start then title.
   */
  @Test
  fun tasksAreGroupedByDayAndSortedByStartThenTitle() {
    val sections = myTasks().uiState.value.sections

    assertEquals(listOf(DAY, DAY.plusDays(1), null), sections.map { it.day })
    assertEquals(
        listOf(listOf("tables", "bar", "amps", "power"), listOf("tents"), listOf("litter")),
        sections.map { section -> section.rows.map { it.task.taskId } },
    )
  }

  /**
   * Breaks if a row loses its event title or start, or counts down to a task done, started or over
   * an hour away.
   */
  @Test
  fun aRowCarriesItsEventStartAndCountdown() {
    val rows = myTasks().uiState.value.rows().associateBy { it.task.taskId }

    val powerRow = rows.getValue("power")
    assertEquals("Summer fest", powerRow.eventTitle)
    assertEquals(LocalTime.of(10, 30), powerRow.startTime)
    assertEquals(30, powerRow.minutesUntilStart)
    assertNull(rows.getValue("amps").minutesUntilStart)
    assertNull(rows.getValue("tables").minutesUntilStart)
    assertNull(rows.getValue("tents").minutesUntilStart)
    assertNull(rows.getValue("litter").eventTitle)
    assertNull(rows.getValue("litter").startTime)
  }

  /**
   * Breaks if the countdown does not start exactly one hour before the task, its last minute
   * included.
   */
  @Test
  fun theCountdownStartsExactlyOneHourBefore() {
    fun powerCountdownAt(hour: Int, minute: Int) =
        myTasks(viewerClock = Clock.fixed(at(hour, minute).toInstant(), ZONE))
            .uiState
            .value
            .rows()
            .single { it.task.taskId == "power" }
            .minutesUntilStart

    assertEquals(60, powerCountdownAt(9, 30))
    assertNull(powerCountdownAt(9, 29))
  }

  /** Breaks if a task is grouped or shown in the zone it was saved in instead of the viewer's. */
  @Test
  fun tasksAreGroupedAndShownInTheViewersZone() {
    // 08:00 in Zurich is 23:00 the day before in Los Angeles, where the viewer is.
    val viewModel = myTasks(viewerClock = clock.withZone(ZoneId.of("America/Los_Angeles")))

    val first = viewModel.uiState.value.sections.first()
    assertEquals(DAY.minusDays(1), first.day)
    assertEquals(LocalTime.of(23, 0), first.rows.single().startTime)
  }

  /**
   * Breaks if the values of a group do not add up, the groups do not narrow each other, or a second
   * toggle does not unselect.
   */
  @Test
  fun filtersAreOrWithinAGroupAndAndAcrossGroups() {
    val viewModel = myTasks()

    viewModel.togglePriority(Priority.URGENT)
    viewModel.togglePriority(Priority.HIGH)
    assertEquals(listOf("tables", "bar", "power"), viewModel.uiState.value.visibleIds())

    viewModel.toggleEvent(FETE)
    viewModel.toggleStatus(MyTaskStatus.TODO)
    assertEquals(listOf("power"), viewModel.uiState.value.visibleIds())
    assertEquals(3, viewModel.uiState.value.activeFilterCount)

    viewModel.toggleStatus(MyTaskStatus.TODO)
    assertEquals(listOf("bar", "power"), viewModel.uiState.value.visibleIds())
  }

  /**
   * Breaks if a chip's count depends on its own group, or the events filter loses its order,
   * missing event last, a count or a check.
   */
  @Test
  fun eachCountFollowsTheOtherGroupsButNotItsOwn() {
    val viewModel = myTasks()

    viewModel.togglePriority(Priority.URGENT)
    viewModel.toggleEvent(FETE)

    val state = viewModel.uiState.value
    assertEquals(mapOf(MyTaskStatus.TODO to 1, MyTaskStatus.DONE to 1), state.statusCounts)
    assertEquals(
        mapOf(
            Priority.NONE to 1,
            Priority.LOW to 1,
            Priority.MEDIUM to 0,
            Priority.HIGH to 0,
            Priority.URGENT to 2,
        ),
        state.priorityCounts,
    )
    assertEquals(
        listOf(
            EventFilterOption(NOEL, "Christmas market", 0, selected = false),
            EventFilterOption(FETE, "Summer fest", 2, selected = true),
            EventFilterOption(GONE, null, 0, selected = false),
        ),
        state.events,
    )
  }

  /** Breaks if the search does not narrow the rows and the counts, or survives closing it. */
  @Test
  fun theSearchNarrowsRowsAndCountsAndClosingItClearsIt() {
    val viewModel = myTasks()
    viewModel.toggleSearch()

    viewModel.setQuery("stage")
    assertEquals(listOf("power"), viewModel.uiState.value.visibleIds())
    assertEquals(
        mapOf(MyTaskStatus.TODO to 1, MyTaskStatus.DONE to 0),
        viewModel.uiState.value.statusCounts,
    )

    viewModel.toggleSearch()
    assertFalse(viewModel.uiState.value.searchOpen)
    assertEquals("", viewModel.uiState.value.query)
    assertEquals(6, viewModel.uiState.value.visibleIds().size)
  }

  /**
   * Breaks if clearing the events or the chips touches the other filters, or clearing all misses
   * one.
   */
  @Test
  fun eachClearDropsOnlyWhatItNames() {
    val viewModel = myTasks()
    viewModel.togglePriority(Priority.URGENT)
    viewModel.toggleStatus(MyTaskStatus.DONE)
    viewModel.toggleEvent(NOEL)
    viewModel.toggleSearch()
    viewModel.setQuery("bar")

    viewModel.clearEvents()
    var state = viewModel.uiState.value
    assertTrue(state.eventIdsSelected.isEmpty())
    assertEquals(setOf(Priority.URGENT), state.prioritiesSelected)
    assertEquals(listOf("bar"), state.visibleIds())

    viewModel.toggleEvent(FETE)
    viewModel.clearChips()
    state = viewModel.uiState.value
    assertTrue(state.statusesSelected.isEmpty())
    assertTrue(state.prioritiesSelected.isEmpty())
    assertEquals(setOf(FETE), state.eventIdsSelected)
    assertEquals("bar", state.query)
    assertEquals(0, state.activeFilterCount)

    viewModel.toggleStatus(MyTaskStatus.TODO)
    viewModel.clearFilters()
    state = viewModel.uiState.value
    assertTrue(state.statusesSelected.isEmpty())
    assertTrue(state.prioritiesSelected.isEmpty())
    assertEquals("", state.query)
    assertEquals(6, state.visibleIds().size)
  }

  /**
   * Breaks if no tasks yet and nothing matches are mixed up, or a failed refresh after an empty
   * load stops saying no tasks yet.
   */
  @Test
  fun noTasksAtAllAndNothingMatchingAreTwoStates() {
    runBlocking { users.addUser(User("newcomer")) }
    val flaky = FlakyUsers()
    val newcomerViewModel = myTasks(usersRepo = flaky, userId = "newcomer")
    val newcomer = newcomerViewModel.uiState.value
    assertTrue(newcomer.hasNoTasks)
    assertFalse(newcomer.nothingMatches)

    flaky.failing = true
    newcomerViewModel.refresh()
    assertTrue(newcomerViewModel.uiState.value.hasNoTasks)
    assertEquals(R.string.mytasks_refresh_failed, newcomerViewModel.uiState.value.errorMsg)

    val viewModel = myTasks()
    viewModel.togglePriority(Priority.MEDIUM)
    assertFalse(viewModel.uiState.value.hasNoTasks)
    assertTrue(viewModel.uiState.value.nothingMatches)
  }

  /**
   * Breaks if a refresh resets the filters, or keeps checked an event the user has no task in
   * anymore.
   */
  @Test
  fun aRefreshKeepsTheFiltersButUnchecksTheEventsThatAreGone() {
    val viewModel = myTasks()
    viewModel.togglePriority(Priority.URGENT)
    viewModel.toggleEvent(FETE)
    viewModel.toggleEvent(NOEL)
    runBlocking {
      val withoutTables = users.getUser(me.uid).tasksAssigned - tables.taskId
      users.editUser(me.uid, me.copy(tasksAssigned = withoutTables))
    }

    viewModel.refresh()

    val state = viewModel.uiState.value
    assertEquals(setOf(Priority.URGENT), state.prioritiesSelected)
    assertEquals(setOf(FETE), state.eventIdsSelected)
    assertEquals(listOf("bar", "power"), state.visibleIds())
  }

  /**
   * Breaks if a failed load keeps loading, shows the wrong message, drops the last rows, or the
   * error survives a dismiss or a success.
   */
  @Test
  fun aFailedLoadSetsTheErrorAndKeepsTheLastRows() {
    val flaky = FlakyUsers()
    flaky.failing = true
    val viewModel = myTasks(usersRepo = flaky)
    var state = viewModel.uiState.value
    assertFalse(state.isLoading)
    assertEquals(R.string.mytasks_load_failed, state.errorMsg)

    viewModel.dismissError()
    state = viewModel.uiState.value
    assertNull(state.errorMsg)
    assertFalse(state.hasNoTasks)

    flaky.failing = false
    viewModel.refresh()
    val loaded = viewModel.uiState.value.sections
    assertNull(viewModel.uiState.value.errorMsg)

    flaky.failing = true
    viewModel.refresh()
    state = viewModel.uiState.value
    assertEquals(R.string.mytasks_refresh_failed, state.errorMsg)
    assertEquals(loaded, state.sections)
  }

  /**
   * Breaks if an event that cannot be read is taken for a missing event instead of failing the
   * load.
   */
  @Test
  fun anEventThatCannotBeReadFailsTheLoad() {
    val broken =
        object : EventsRepository by events {
          override suspend fun getEvent(eventId: String): Event =
              throw NotCachedException("Offline")
        }

    assertEquals(R.string.mytasks_load_failed, myTasks(eventsRepo = broken).uiState.value.errorMsg)
  }

  /**
   * Breaks if a damaged event fails the load, hides its tasks or takes the titles of other events.
   */
  @Test
  fun aDamagedEventLeavesItsTasksWithoutATitle() {
    val damaged =
        object : EventsRepository by events {
          override suspend fun getEvent(eventId: String): Event =
              if (eventId == FETE) throw IllegalStateException("Lists a task that does not exist")
              else events.getEvent(eventId)
        }

    val state = myTasks(eventsRepo = damaged).uiState.value

    assertNull(state.errorMsg)
    assertEquals(6, state.totalTasks)
    val titles = state.rows().associate { it.task.taskId to it.eventTitle }
    assertNull(titles.getValue("power"))
    assertEquals("Christmas market", titles.getValue("tables"))
  }

  /** Breaks if a cancelled event read is taken for a damaged event and the load succeeds. */
  @Test
  fun aCancelledEventReadIsNotTakenForADamagedEvent() {
    val cancelling =
        object : EventsRepository by events {
          override suspend fun getEvent(eventId: String): Event =
              throw CancellationException("Left the screen")
        }

    assertFalse(myTasks(eventsRepo = cancelling).uiState.value.hasLoaded)
  }

  /**
   * Breaks if a deleted task still listed in tasksAssigned fails the load instead of being skipped.
   */
  @Test
  fun aTaskThatNoLongerExistsIsSkipped() {
    runBlocking {
      val assigned = users.getUser(me.uid).tasksAssigned + "deleted"
      users.editUser(me.uid, me.copy(tasksAssigned = assigned))
    }

    val state = myTasks().uiState.value

    assertNull(state.errorMsg)
    assertEquals(6, state.totalTasks)
  }

  /**
   * Breaks if the next refresh keeps a row that changed on another phone: a task marked done there
   * stays to do, a task given back there or handed to someone else stays listed, or the tasks of a
   * deleted event stay listed with their event in the filter.
   */
  @Test
  fun whatChangedOnAnotherPhoneShowsOnTheNextRefresh() {
    val viewModel = myTasks()
    val otherPhone = DataRepositoryLocal(FakeAuthRepository(), tasks, events, users)
    runBlocking {
      users.addUser(User(OWNER, joinedEvents = listOf(NOEL)))
      otherPhone.joinEvent(NOEL, me.uid)
      otherPhone.markTaskDone(power.taskId, "colleague")
      otherPhone.quitTask(tents.taskId, me.uid)
      tasks.editTask(amps.taskId, amps.copy(assignees = listOf(User("colleague"))))
      otherPhone.deleteEvent(NOEL)
    }

    viewModel.refresh()

    val state = viewModel.uiState.value
    assertNull(state.errorMsg)
    assertEquals(listOf("bar", "power", "litter"), state.visibleIds())
    assertTrue(state.rows().single { it.task.taskId == "power" }.task.completed)
    assertEquals(listOf(FETE, GONE), state.events.map { it.eventId })
  }

  /**
   * Breaks if a member kicked from an event, or given a role that cannot hold tasks, still sees the
   * tasks of that event or its title after the next refresh.
   */
  @Test
  fun aMemberKickedOrMadeVisitorNoLongerSeesThoseTasks() {
    val viewModel = myTasks()
    val organiser = DataRepositoryLocal(FakeAuthRepository(), tasks, events, users)
    runBlocking {
      organiser.joinEvent(NOEL, me.uid)
      organiser.joinEvent(FETE, me.uid)
      organiser.kickMember(NOEL, OWNER, me.uid)
      organiser.changeRole(FETE, OWNER, me.uid, Role.VISITOR)
    }

    viewModel.refresh()

    val state = viewModel.uiState.value
    assertNull(state.errorMsg)
    assertEquals(listOf("litter"), state.visibleIds())
    assertEquals(listOf(GONE), state.events.map { it.eventId })
  }

  /** Breaks if a cancelled load is reported as an error. */
  @Test
  fun aCancelledLoadIsNotReportedAsAnError() {
    val cancelling =
        object : UsersRepository by users {
          override suspend fun getUser(uId: String): User =
              throw CancellationException("Left the screen")
        }

    assertNull(myTasks(usersRepo = cancelling).uiState.value.errorMsg)
  }

  /**
   * Breaks if the ViewModel loads at creation, a refresh does not show loading, or an older load
   * answering late overwrites a newer one.
   */
  @Test
  fun theNewestRefreshWinsOverAnOlderLoadThatAnswersLate() {
    val slow = SlowUsers()
    val viewModel =
        MyTasksViewModel(
            me.uid,
            DataRepositoryLocal(FakeAuthRepository(), tasks, events, slow),
            clock,
        )
    assertTrue(slow.calls.isEmpty())

    viewModel.refresh()
    viewModel.refresh()
    assertTrue(viewModel.uiState.value.isLoading)

    slow.calls[1].complete(runBlocking { users.getUser(me.uid) })
    slow.calls[0].complete(me.copy(tasksAssigned = listOf(bar.taskId)))

    val state = viewModel.uiState.value
    assertFalse(state.isLoading)
    assertNull(state.errorMsg)
    assertEquals(6, state.totalTasks)
  }

  /** Reads through [users] until [failing] is set, then every user read throws. */
  private inner class FlakyUsers : UsersRepository by users {
    var failing = false

    override suspend fun getUser(uId: String): User =
        if (failing) throw IllegalStateException("Network down") else users.getUser(uId)
  }

  /** Answers each user read only when the test completes that call's entry in [calls]. */
  private inner class SlowUsers : UsersRepository by users {
    val calls = mutableListOf<CompletableDeferred<User>>()

    override suspend fun getUser(uId: String): User =
        CompletableDeferred<User>().also { calls += it }.await()
  }

  /** A task [me] has taken. */
  private fun task(
      id: String,
      eventId: String,
      title: String,
      start: ZonedDateTime?,
      priority: Priority = Priority.NONE,
      done: Boolean = false,
      location: Location? = null,
  ) =
      Task(
          taskId = id,
          eventId = eventId,
          title = title,
          startTime = start,
          location = location,
          priority = priority,
          assignees = listOf(me),
          completed = done,
          ownerId = "owner-1",
      )

  private fun event(id: String, title: String) =
      Event(
          eventId = id,
          ownerId = OWNER,
          title = title,
          startDate = at(0, 0),
          endDate = at(0, 0).plusDays(3),
      )

  private companion object {
    const val FETE = "fete"
    const val NOEL = "noel"
    const val GONE = "gone"
    const val OWNER = "owner"
    val DAY: LocalDate = LocalDate.of(2026, 7, 1)
    val ZONE: ZoneId = ZoneId.of("Europe/Zurich")

    /** A time on [DAY] in [ZONE]. */
    fun at(hour: Int, minute: Int): ZonedDateTime =
        ZonedDateTime.of(DAY, LocalTime.of(hour, minute), ZONE)
  }
}
