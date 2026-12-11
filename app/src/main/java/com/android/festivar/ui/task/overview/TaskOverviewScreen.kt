// Written with the help of an AI coding assistant and reviewed line by line by the author.
// Co-authored-by: Claude Fable 5.1 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.task.overview

import android.text.format.DateFormat
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.festivar.R
import com.android.festivar.ui.components.layout.Hairline
import com.android.festivar.ui.components.layout.SectionLabel
import com.android.festivar.ui.components.layout.floatingShadow
import com.android.festivar.ui.components.states.FilterChip
import com.android.festivar.ui.components.states.FilterEmptyMessage
import com.android.festivar.ui.components.states.RefreshableStateList
import com.android.festivar.ui.components.states.TouchingRowsSpacing
import com.android.festivar.ui.components.tasks.PinKind
import com.android.festivar.ui.components.tasks.TaskRow
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** The space above the content, under the top bar. */
private val ContentTopPadding = 4.dp

/** The side padding of the search field and of the chip row. */
private val ZoneHorizontalPadding = 20.dp

/** The padding above and below the search field. */
private val SearchVerticalPadding = 4.dp

/** The space between the filter chips. */
private val ChipSpacing = 8.dp

/** The number of minutes in an hour, to split an estimate into hours and minutes. */
private const val MINUTES_PER_HOUR = 60

object TaskOverviewScreenTestTags {
  const val BACK = "overviewBack"
  const val TITLE = "overviewTitle"
  const val SEARCH = "overviewSearch"
  const val SEARCH_FIELD = "overviewSearchField"
  const val CHIP_OPEN = "overviewChipOpen"
  const val CHIP_MINE = "overviewChipMine"
  const val CHIP_DONE = "overviewChipDone"
  const val CHIP_ALL = "overviewChipAll"
  const val EMPTY = "overviewEmpty"
  const val NO_RESULTS = "overviewNoResults"
  const val ADD_TASK = "overviewAddTask"

  fun row(taskId: String) = "overviewRow$taskId"

  /** One tag per section: the same group can appear once per day. */
  fun section(group: OverviewGroup, day: LocalDate? = null) =
      "overviewSection${group.name}" + (day?.let { "_$it" } ?: "")
}

/**
 * The task overview of one event, where a member picks an open task or, when their role allows it,
 * adds one. The list reloads every time the screen comes back to the front, so a task created on
 * the next screen shows up on return, and when the user swipes it down. A user who may not see the
 * tasks, e.g. a visitor or a user kicked out of the event, is sent back with [onBack] as soon as a
 * load proves it.
 *
 * @param viewModel holds the event's tasks and the user's permissions in it; the nav graph builds
 *   it with the event and the user.
 * @param onBack Called when the back arrow is tapped, and when the user may not see the tasks.
 * @param onAddTask Called when the Add task button is tapped. The button is shown only to a user
 *   whose role may create tasks.
 */
@Composable
fun TaskOverviewScreen(
    viewModel: TaskOverviewViewModel,
    onBack: () -> Unit = {},
    onOpenTask: (taskId: String) -> Unit = {},
    onAddTask: () -> Unit = {},
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
  val canSeeTasks = state.permissions.canSeeTasks
  LaunchedEffect(canSeeTasks) { if (!canSeeTasks) onBack() }
  TaskOverviewContent(
      state = state,
      onBack = onBack,
      onSelectFilter = viewModel::selectFilter,
      onToggleSearch = viewModel::toggleSearch,
      onQueryChange = viewModel::setQuery,
      onRefresh = viewModel::refresh,
      onOpenTask = onOpenTask,
      onAddTask = onAddTask,
  )
}

/**
 * The stateless overview: everything it shows comes from [state].
 *
 * @param onRefresh Called when the user swipes the list down or taps "Retry" after a failed load.
 * @param onAddTask Called when the Add task button is tapped. The button is shown only when
 *   [TaskOverviewPermissions.canCreateTask] of [state] is `true`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskOverviewContent(
    state: TaskOverviewUiState,
    onBack: () -> Unit = {},
    onSelectFilter: (OverviewFilter) -> Unit = {},
    onToggleSearch: () -> Unit = {},
    onQueryChange: (String) -> Unit = {},
    onRefresh: () -> Unit = {},
    onOpenTask: (String) -> Unit = {},
    onAddTask: () -> Unit = {},
) {
  Scaffold(
      floatingActionButton = { if (state.permissions.canCreateTask) AddTaskButton(onAddTask) },
      topBar = {
        TopAppBar(
            title = {
              Text(
                  stringResource(R.string.overview_title),
                  style = MaterialTheme.typography.titleLarge,
                  modifier = Modifier.testTag(TaskOverviewScreenTestTags.TITLE),
              )
            },
            navigationIcon = {
              IconButton(onClick = onBack, Modifier.testTag(TaskOverviewScreenTestTags.BACK)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.tasks_back))
              }
            },
            actions = {
              IconButton(
                  onClick = onToggleSearch,
                  Modifier.testTag(TaskOverviewScreenTestTags.SEARCH),
              ) {
                Icon(Icons.Filled.Search, stringResource(R.string.tasks_search))
              }
            },
        )
      },
  ) { padding ->
    Column(Modifier.fillMaxSize().padding(padding).padding(top = ContentTopPadding)) {
      if (state.searchOpen) {
        OutlinedTextField(
            value = state.query,
            onValueChange = onQueryChange,
            placeholder = { Text(stringResource(R.string.tasks_search_hint)) },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            modifier =
                Modifier.fillMaxWidth()
                    .padding(horizontal = ZoneHorizontalPadding, vertical = SearchVerticalPadding)
                    .testTag(TaskOverviewScreenTestTags.SEARCH_FIELD),
        )
      }
      Row(
          Modifier.fillMaxWidth()
              .horizontalScroll(rememberScrollState())
              .padding(horizontal = ZoneHorizontalPadding),
          horizontalArrangement = Arrangement.spacedBy(ChipSpacing),
      ) {
        CHIPS.forEach { (filter, label, tag) ->
          FilterChip(
              label = stringResource(label),
              count = state.counts[filter] ?: 0,
              selected = state.filter == filter,
              onClick = { onSelectFilter(filter) },
              modifier = Modifier.testTag(tag),
          )
        }
      }
      // A search that finds nothing names the query. Else an event with no task says so, since
      // no filter could show one
      val (emptyMessage, emptyTag) =
          when {
            state.noResultsFor != null ->
                stringResource(R.string.overview_no_results, state.noResultsFor) to
                    TaskOverviewScreenTestTags.NO_RESULTS
            state.hasNoTasks ->
                stringResource(R.string.overview_no_tasks) to TaskOverviewScreenTestTags.EMPTY
            else -> stringResource(R.string.overview_empty) to TaskOverviewScreenTestTags.EMPTY
          }
      val timeFormat = rememberTimeFormat()
      RefreshableStateList(
          isLoading = state.isLoading,
          hasNoItems = state.hasNoTasks,
          errorMessage = state.errorMsg?.let { stringResource(it) },
          onRefresh = onRefresh,
          filterEmptyState =
              if (state.sections.isEmpty()) {
                { FilterEmptyMessage(emptyMessage) }
              } else null,
          emptyState = { EmptyLine(emptyMessage, Modifier.testTag(emptyTag)) },
          modifier = Modifier.weight(1f),
          // A new list state for each chip, so that switching chip starts back at the top
          listKey = state.filter,
          itemSpacing = TouchingRowsSpacing,
      ) {
        state.sections.forEach { section ->
          val sectionTag = TaskOverviewScreenTestTags.section(section.group, section.day)
          item(key = sectionTag) { SectionLabel(section.label(), Modifier.testTag(sectionTag)) }
          section.rows.forEach { row ->
            item(key = row.task.taskId) {
              TaskRow(
                  title = row.task.title,
                  subtitle = row.subtitle(),
                  time = row.startTime?.format(timeFormat) ?: "",
                  trailing =
                      stringResource(R.string.overview_people, row.assigned, row.peopleNeeded),
                  pinKind = row.pinKind(),
                  onClick = { onOpenTask(row.task.taskId) },
                  modifier = Modifier.testTag(TaskOverviewScreenTestTags.row(row.task.taskId)),
              )
              Hairline()
            }
          }
        }
      }
    }
  }
}

/** The line shown when the event has no task to show at all. */
@Composable
private fun EmptyLine(message: String, modifier: Modifier = Modifier) {
  Text(
      message,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
      modifier = modifier,
  )
}

/** The pill of the design: a primary extended button with its own floating shadow, no elevation. */
@Composable
private fun AddTaskButton(onClick: () -> Unit) {
  ExtendedFloatingActionButton(
      onClick = onClick,
      shape = CircleShape,
      containerColor = MaterialTheme.colorScheme.primary,
      contentColor = MaterialTheme.colorScheme.onPrimary,
      elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
      icon = { Icon(Icons.Filled.Add, contentDescription = null) },
      text = { Text(stringResource(R.string.overview_add_task)) },
      modifier =
          Modifier.floatingShadow(MaterialTheme.colorScheme.onSurface)
              .testTag(TaskOverviewScreenTestTags.ADD_TASK),
  )
}

private data class Chip(val filter: OverviewFilter, val label: Int, val tag: String)

// The chips in order, each with its count.
private val CHIPS =
    listOf(
        Chip(
            OverviewFilter.OPEN,
            R.string.overview_chip_open,
            TaskOverviewScreenTestTags.CHIP_OPEN,
        ),
        Chip(
            OverviewFilter.MINE,
            R.string.overview_chip_mine,
            TaskOverviewScreenTestTags.CHIP_MINE,
        ),
        Chip(
            OverviewFilter.DONE,
            R.string.overview_chip_done,
            TaskOverviewScreenTestTags.CHIP_DONE,
        ),
        Chip(OverviewFilter.ALL, R.string.overview_chip_all, TaskOverviewScreenTestTags.CHIP_ALL),
    )

/** "14:05" or "2:05 PM", following the device's time format setting. */
@Composable
private fun rememberTimeFormat(): DateTimeFormatter {
  val context = LocalContext.current
  val locale = LocalLocale.current.platformLocale
  return remember(locale) {
    val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"
    DateTimeFormatter.ofPattern(pattern, locale)
  }
}

private val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM")

/** The part of the day, then the date when the section has one: "Morning · Sun 11 Oct". */
@Composable
private fun OverviewSectionUi.label(): String {
  val part = stringResource(group.label())
  val locale = LocalLocale.current.platformLocale
  return day?.let { "$part · ${it.format(DAY.withLocale(locale))}" } ?: part
}

/**
 * Where, how many people (only when more than one) and how long (only when known and more than
 * zero), joined with a middle dot.
 */
@Composable
private fun OverviewRowUi.subtitle(): String {
  val people =
      if (peopleNeeded > 1) {
        pluralStringResource(R.plurals.overview_people_needed, peopleNeeded, peopleNeeded)
      } else null
  val length =
      estimatedMinutes
          ?.takeIf { it > 0 }
          ?.let { total ->
            val hours = total / MINUTES_PER_HOUR
            val minutes = total % MINUTES_PER_HOUR
            when {
              hours == 0 -> stringResource(R.string.overview_minutes, minutes)
              minutes == 0 -> stringResource(R.string.overview_hours, hours)
              else -> stringResource(R.string.overview_hours_minutes, hours, minutes)
            }
          }
  return listOfNotNull(location.ifBlank { null }, people, length).joinToString(" · ")
}

private fun OverviewGroup.label(): Int =
    when (this) {
      OverviewGroup.NOW -> R.string.overview_group_now
      OverviewGroup.MORNING -> R.string.overview_group_morning
      OverviewGroup.AFTERNOON -> R.string.overview_group_afternoon
      OverviewGroup.EVENING -> R.string.overview_group_evening
      OverviewGroup.ANYTIME -> R.string.overview_group_anytime
    }

/** Done wins, then mine, then full (taken by others), else an open structure pin. */
private fun OverviewRowUi.pinKind(): PinKind =
    when {
      task.completed -> PinKind.DONE
      isMine -> PinKind.MINE
      isFull -> PinKind.TAKEN
      else -> PinKind.STRUCTURE
    }
