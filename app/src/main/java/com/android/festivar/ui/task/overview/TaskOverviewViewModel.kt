// Written with the help of an AI coding assistant and reviewed line by line by the author.
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.task.overview

import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.festivar.R
import com.android.festivar.model.datarepository.DataRepository
import com.android.festivar.model.event.role.Permission
import com.android.festivar.model.task.Task
import com.android.festivar.ui.task.isAssignedTo
import com.android.festivar.ui.task.isFull
import com.android.festivar.ui.task.isOpen
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** The hour at which the morning ends and the afternoon starts. */
private const val AFTERNOON_START_HOUR = 12

/** The hour at which the afternoon ends and the evening starts. */
private const val EVENING_START_HOUR = 18

/** The overview's single-select filter chips. */
enum class OverviewFilter {
  OPEN,
  MINE,
  DONE,
  ALL,
}

/** The part of the day a task falls in; the screen turns it into its section label. */
enum class OverviewGroup {
  NOW,
  MORNING,
  AFTERNOON,
  EVENING,
  ANYTIME,
}

/**
 * What the signed-in user may do on the task overview, decided by their role in the event. A user
 * who is not a member of the event, e.g. one kicked out since the overview was opened, may do
 * nothing.
 *
 * @property canSeeTasks Whether the user may see the tasks of the event. `true` until a load proves
 *   otherwise, so that the screen does not leave before the event is loaded or after a failed load.
 * @property canCreateTask Whether the user may create a task, which shows the Add task button.
 *   `false` until the event is loaded.
 */
data class TaskOverviewPermissions(
    val canSeeTasks: Boolean = true,
    val canCreateTask: Boolean = false,
)

/**
 * One overview row as data; the screen turns it into words. [peopleNeeded] is the task's
 * [Task.maxAssign], and [isFull] means no place is left on it.
 */
data class OverviewRowUi(
    val task: Task,
    val location: String,
    val peopleNeeded: Int,
    val estimatedMinutes: Int?,
    val startTime: LocalTime?,
    val assigned: Int,
    val isMine: Boolean,
    val isFull: Boolean,
)

/**
 * The rows of one part of one day. [day] is null only for [OverviewGroup.ANYTIME], whose tasks have
 * no start; a [OverviewGroup.NOW] section always belongs to today.
 */
data class OverviewSectionUi(
    val group: OverviewGroup,
    val rows: List<OverviewRowUi>,
    val day: LocalDate? = null,
)

/**
 * UI state of the task overview.
 *
 * @property counts how many tasks each chip holds, before the search applies.
 * @property sections the visible rows, day by day and then by part of the day, in start order.
 * @property isLoading true until the first load lands, and again while every
 *   [TaskOverviewViewModel.refresh] runs.
 * @property errorMsg the sentence to show after a failed load or a failed delete, or null for none.
 *   It is one of ours: the text of the exception is only logged.
 * @property noResultsFor the trimmed query when it is not blank and no task matches it, so the
 *   screen names the search instead of the empty line; null otherwise.
 * @property permissions what the signed-in user may do on the overview, updated by each successful
 *   load. A failed load keeps the previous ones.
 */
data class TaskOverviewUiState(
    val filter: OverviewFilter = OverviewFilter.OPEN,
    val searchOpen: Boolean = false,
    val query: String = "",
    val counts: Map<OverviewFilter, Int> = emptyMap(),
    val sections: List<OverviewSectionUi> = emptyList(),
    val isLoading: Boolean = true,
    @StringRes val errorMsg: Int? = null,
    val noResultsFor: String? = null,
    val permissions: TaskOverviewPermissions = TaskOverviewPermissions(),
) {
  /** Whether the event has no task at all, whatever the chip and the search. */
  val hasNoTasks: Boolean
    get() = (counts[OverviewFilter.ALL] ?: 0) == 0
}

/**
 * The task overview of one event: every task, filtered by chip and search, grouped by day and time
 * of day.
 *
 * A task is NOW while it is unfinished and either starts within the hour or is under way: started,
 * and not yet past its [Task.endTime], or past midnight of its start day when it has no end. The
 * NOW group follows the clock on its own while something collects [uiState], and only at the
 * instants a task changes group, never on a fixed timer.
 *
 * Nothing loads until [refresh] is called: the screen calls it on every resume, the first one
 * included, so a load at construction would fetch the tasks twice on open.
 *
 * Each load also computes the [TaskOverviewPermissions] of the signed-in user from their role in
 * the loaded event. A user who may not see the tasks, e.g. a visitor or a user no longer a member
 * of the event, gets none of them, without error, and the tasks are not fetched.
 *
 * @param userId the signed-in user, whose tasks MINE holds and whose role in the event decides the
 *   [TaskOverviewPermissions]; the nav graph sends a signed-out user to the login before building
 *   this ViewModel.
 * @param dataRepository the app's data; the event is read from its
 *   [DataRepository.eventsRepository] and its tasks from its [DataRepository.tasksRepository].
 * @param clock decides what "now" is, so the NOW group can be tested.
 */
class TaskOverviewViewModel(
    private val eventId: String,
    private val userId: String,
    private val dataRepository: DataRepository,
    private val clock: Clock = Clock.systemDefaultZone(),
) : ViewModel() {
  private val _uiState = MutableStateFlow(TaskOverviewUiState())
  val uiState: StateFlow<TaskOverviewUiState> = _uiState.asStateFlow()

  private var tasks: List<Task> = emptyList()
  private var load: Job? = null
  private val deletingTaskIds = mutableSetOf<String>()

  /** Pinged after every load, so a waiting regroup recomputes its next boundary. */
  private val tasksChanged = Channel<Unit>(Channel.CONFLATED)

  init {
    viewModelScope.launch {
      _uiState.subscriptionCount
          .map { it > 0 }
          .distinctUntilChanged()
          .collectLatest { watched -> if (watched) followTheClock() }
    }
  }

  /**
   * Reloads this event, the user's permissions in it and its tasks; on failure the last sections
   * and permissions stay and [errorMsg] is set. A user who may not see the tasks gets none of them,
   * without error. A load still running is cancelled first, so the newest call is the only one that
   * can touch the state.
   */
  fun refresh() {
    load?.cancel()
    load = viewModelScope.launch {
      _uiState.update { it.copy(isLoading = true) }
      try {
        val event = dataRepository.eventsRepository.getEvent(eventId)
        val isMember = userId in event.roles
        val permissions =
            TaskOverviewPermissions(
                canSeeTasks = isMember && event.canAct(userId, Permission.CAN_SEE_TASK),
                canCreateTask = isMember && event.canAct(userId, Permission.CAN_CREATE_TASK),
            )
        tasks =
            if (permissions.canSeeTasks) {
              dataRepository.tasksRepository
                  .getAllTasks(eventId)
                  .sortedWith(
                      compareBy(nullsLast()) { it: Task -> it.startTime }.thenBy { it.title }
                  )
            } else {
              emptyList()
            }
        _uiState.update {
          derive(it.copy(isLoading = false, errorMsg = null, permissions = permissions))
        }
        tasksChanged.trySend(Unit)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Could not load the tasks of the event $eventId", e)
        _uiState.update { it.copy(isLoading = false, errorMsg = R.string.overview_load_failed) }
      }
    }
  }

  /** Switches the chip; the sections follow at once, the counts do not change. */
  fun selectFilter(filter: OverviewFilter) {
    _uiState.update { derive(it.copy(filter = filter)) }
  }

  /** Opens or closes the search field; closing it clears the query. */
  fun toggleSearch() {
    _uiState.update { derive(it.copy(searchOpen = !it.searchOpen, query = "")) }
  }

  /** Replaces the search text; a blank query shows every task of the current chip. */
  fun setQuery(query: String) {
    _uiState.update { derive(it.copy(query = query)) }
  }

  /** Deletes [taskId] and removes it from the overview only after the repository succeeds. */
  fun deleteTask(taskId: String) {
    if (!deletingTaskIds.add(taskId)) return
    viewModelScope.launch {
      try {
        dataRepository.deleteTask(taskId)
        tasks = tasks.filterNot { it.taskId == taskId }
        _uiState.update { derive(it.copy(errorMsg = null)) }
        tasksChanged.trySend(Unit)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Could not delete the task $taskId", e)
        _uiState.update { it.copy(errorMsg = R.string.overview_delete_failed) }
      } finally {
        deletingTaskIds.remove(taskId)
      }
    }
  }

  /**
   * Regroups once on arrival, since the groups may have gone stale while nobody watched, then
   * sleeps until the next instant a task changes group and regroups again. A load that lands in
   * between wakes it so the boundary is recomputed. Cancelled with the last collector.
   */
  private suspend fun followTheClock() {
    _uiState.update { derive(it) }
    while (true) {
      val now = ZonedDateTime.now(clock)
      val boundary = nextBoundary(now)
      if (boundary == null) {
        tasksChanged.receive()
        continue
      }
      val wait = Duration.between(now, boundary).toMillis().coerceAtLeast(1)
      val reloaded = withTimeoutOrNull(wait) { tasksChanged.receive() }
      if (reloaded == null) _uiState.update { derive(it) }
    }
  }

  /**
   * The next instant after [now] at which some task changes group: it comes within the hour, it
   * ends, or the day turns. Null when no unfinished task has a start, so nothing ever moves.
   */
  private fun nextBoundary(now: ZonedDateTime): ZonedDateTime? {
    val timed = tasks.filter { !it.completed && it.startTime != null }
    if (timed.isEmpty()) return null
    val midnight = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
    return timed
        .flatMap { listOf(it.startTime!!.minusHours(1), endOf(it)) }
        .filter { it.isAfter(now) }
        .plus(midnight)
        .minBy { it.toInstant() }
  }

  /** Whether [task] belongs under the [filter] chip, before the search applies. */
  private fun matches(task: Task, filter: OverviewFilter): Boolean =
      when (filter) {
        OverviewFilter.OPEN -> task.isOpen
        OverviewFilter.MINE -> task.isAssignedTo(userId)
        OverviewFilter.DONE -> task.completed
        OverviewFilter.ALL -> true
      }

  /**
   * Rebuilds what the screen shows from [tasks] and the chip, query and clock in [state]: the
   * matching tasks grouped by day and part of day, in load order, plus the chip counts. Everything
   * else in [state] is kept as is.
   */
  private fun derive(state: TaskOverviewUiState): TaskOverviewUiState {
    val query = state.query.trim()
    val now = ZonedDateTime.now(clock)
    val sections =
        tasks
            .filter {
              matches(it, state.filter) &&
                  (query.isEmpty() ||
                      it.title.contains(query, ignoreCase = true) ||
                      it.location?.name.orEmpty().contains(query, ignoreCase = true))
            }
            .groupBy { sectionOf(it, now) }
            .toSortedMap(
                compareBy<Section, LocalDate?>(nullsLast()) { it.first }.thenBy { it.second }
            )
            .map { (section, rows) ->
              OverviewSectionUi(section.second, rows.map { row(it) }, section.first)
            }
    val noResultsFor = query.takeIf { it.isNotEmpty() && sections.isEmpty() }
    return state.copy(sections = sections, counts = counts(), noResultsFor = noResultsFor)
  }

  /** Every chip's count in one pass over the tasks. */
  private fun counts(): Map<OverviewFilter, Int> {
    var open = 0
    var mine = 0
    var done = 0
    for (task in tasks) {
      if (task.completed) done++
      if (task.isOpen) open++
      if (task.isAssignedTo(userId)) mine++
    }
    return mapOf(
        OverviewFilter.OPEN to open,
        OverviewFilter.MINE to mine,
        OverviewFilter.DONE to done,
        OverviewFilter.ALL to tasks.size,
    )
  }

  /** When a started task stops being under way: its end, or midnight of its start day. */
  private fun endOf(task: Task): ZonedDateTime {
    val start = task.startTime!!.withZoneSameInstant(clock.zone)
    return task.endTime ?: start.toLocalDate().plusDays(1).atStartOfDay(start.zone)
  }

  /** Which day a task's section sits under, then which part of that day. */
  private fun sectionOf(task: Task, now: ZonedDateTime): Section {
    val start =
        task.startTime?.withZoneSameInstant(now.zone) ?: return null to OverviewGroup.ANYTIME
    val startsWithinTheHour = !start.isBefore(now) && !start.isAfter(now.plusHours(1))
    val underWay = !start.isAfter(now) && now.isBefore(endOf(task))
    return when {
      !task.completed && (startsWithinTheHour || underWay) -> now.toLocalDate() to OverviewGroup.NOW
      start.hour < AFTERNOON_START_HOUR -> start.toLocalDate() to OverviewGroup.MORNING
      start.hour < EVENING_START_HOUR -> start.toLocalDate() to OverviewGroup.AFTERNOON
      else -> start.toLocalDate() to OverviewGroup.EVENING
    }
  }

  /** Flattens [task] into the data one row shows, with the user-dependent flags resolved. */
  private fun row(task: Task) =
      OverviewRowUi(
          task = task,
          location = task.location?.name.orEmpty(),
          peopleNeeded = task.maxAssign,
          estimatedMinutes = task.estimatedTime?.toMinutes()?.toInt(),
          startTime = task.startTime?.withZoneSameInstant(clock.zone)?.toLocalTime(),
          assigned = task.assignees.size,
          isMine = task.isAssignedTo(userId),
          isFull = task.isFull,
      )
}

private typealias Section = Pair<LocalDate?, OverviewGroup>

private const val TAG = "TaskOverviewViewModel"
