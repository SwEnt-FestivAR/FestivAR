// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event.map

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.festivar.R
import com.android.festivar.model.task.Task
import com.android.festivar.model.user.UNKNOWN_NAME
import com.android.festivar.model.user.User
import com.android.festivar.ui.components.datetime.formatTime
import com.android.festivar.ui.components.layout.FestivarSheet
import com.android.festivar.ui.components.map.MapPinImage
import com.android.festivar.ui.components.map.MapPinKind
import com.android.festivar.ui.components.people.defaultUserListName
import com.android.festivar.ui.theme.AppTheme
import java.time.ZoneId
import java.time.ZonedDateTime

/** The list scrolls past this height, so that the map stays visible above the sheet. */
private val MaxListHeight = 280.dp

/** The vertical space inside a task row. */
private val RowVerticalPadding = 10.dp

/** The space between the pin, the text and the button of a task row. */
private val RowSpacing = 16.dp

/** The size of the circle behind the pin of a task row. */
private val PinCircleSize = 40.dp

/** The size of the pin of a task row. */
private val PinSize = 28.dp

/** The space between the title and the details of a task row. */
private val TextLinesSpacing = 2.dp

/** The most lines the title of a task row takes. */
private const val TITLE_MAX_LINES = 2

/** The corner radius of the button that opens a task. */
private val OpenButtonCornerRadius = 12.dp

/** The horizontal space inside the button that opens a task. */
private val OpenButtonHorizontalPadding = 20.dp

/** Test tags of [TaskSheet]. The sheet and its heading have the tags of [FestivarSheet]. */
object TaskSheetTestTags {
  const val ROW = "task_sheet_row"
  const val OPEN_TASK = "task_sheet_open_task"
}

/** Who is on a task, as a row of the sheet tells it. */
internal sealed interface TaskCrew {
  data object Nobody : TaskCrew

  data class With(val name: String) : TaskCrew

  data class Count(val assigned: Int, val needed: Int) : TaskCrew
}

/**
 * Says who is on [task]: nobody, the person of a task made for one, or how many of the people it
 * needs. A person without any name is counted instead.
 */
internal fun taskCrew(task: Task): TaskCrew {
  if (task.assignees.isEmpty()) return TaskCrew.Nobody
  val name = if (task.maxAssign == 1) shortName(task.assignees.single()) else ""
  return if (name.isEmpty()) TaskCrew.Count(task.assignees.size, task.maxAssign)
  else TaskCrew.With(name)
}

/**
 * "Sami K.", or the only part of the name that the user has. A missing part is stored as blank or
 * as [UNKNOWN_NAME].
 */
private fun shortName(user: User): String {
  val known =
      user.copy(
          name = user.name.takeUnless { it == UNKNOWN_NAME }.orEmpty(),
          surname = user.surname.takeUnless { it == UNKNOWN_NAME }.orEmpty(),
      )
  return if (known.name.isBlank() || known.surname.isBlank()) defaultUserListName(known)
  else "${known.name} ${known.surname.first()}."
}

/**
 * A [FestivarSheet] listing [tasks] under a [heading], each with its start time, who is on it and
 * an "Open" button. A long list scrolls inside the sheet. The screen places the sheet and decides
 * when to show it.
 *
 * @param heading What the list is, for example "3 tasks here".
 * @param tasks The tasks, shown in this order.
 * @param onTaskClick Called with the id of the task whose row was tapped outside "Open".
 * @param onOpenTask Called with the id of the task whose "Open" button was tapped.
 */
@Composable
fun TaskSheet(
    heading: String,
    tasks: List<Task>,
    onTaskClick: (taskId: String) -> Unit,
    onOpenTask: (taskId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
  // Other tasks (or another ordering of the same tasks) are another list, which starts at its top.
  // A reload of the same ones in the same order does not move.
  val listState = key(tasks.map { it.taskId }) { rememberLazyListState() }
  FestivarSheet(title = heading, modifier = modifier) {
    LazyColumn(Modifier.heightIn(max = MaxListHeight), state = listState) {
      items(tasks, key = { it.taskId }) { task ->
        TaskSheetRow(
            task,
            onClick = { onTaskClick(task.taskId) },
            onOpen = { onOpenTask(task.taskId) },
        )
      }
    }
  }
}

@Composable
private fun TaskSheetRow(task: Task, onClick: () -> Unit, onOpen: () -> Unit) {
  Row(
      modifier =
          Modifier.fillMaxWidth()
              .clickable(onClick = onClick)
              .testTag(TaskSheetTestTags.ROW)
              .padding(vertical = RowVerticalPadding),
      horizontalArrangement = Arrangement.spacedBy(RowSpacing),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
        modifier =
            Modifier.size(PinCircleSize)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
      MapPinImage(MapPinKind.TASK, Modifier.size(PinSize))
    }
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TextLinesSpacing)) {
      Text(
          text = task.title,
          style = MaterialTheme.typography.titleMedium,
          maxLines = TITLE_MAX_LINES,
          overflow = TextOverflow.Ellipsis,
      )
      Text(
          text = taskDetails(task),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Button(
        onClick = onOpen,
        shape = RoundedCornerShape(OpenButtonCornerRadius),
        contentPadding = PaddingValues(horizontal = OpenButtonHorizontalPadding),
        modifier = Modifier.testTag(TaskSheetTestTags.OPEN_TASK),
    ) {
      Text(stringResource(R.string.task_sheet_open))
    }
  }
}

/** The line under the title: the start time in the phone's time zone, if any, then the crew. */
@Composable
private fun taskDetails(task: Task): String {
  val crew =
      when (val crew = taskCrew(task)) {
        TaskCrew.Nobody -> stringResource(R.string.task_sheet_nobody)
        is TaskCrew.With -> stringResource(R.string.task_sheet_with, crew.name)
        is TaskCrew.Count ->
            pluralStringResource(
                R.plurals.task_sheet_people,
                crew.needed,
                crew.assigned,
                crew.needed,
            )
      }
  val start = task.startTime?.withZoneSameInstant(ZoneId.systemDefault()) ?: return crew
  return stringResource(R.string.task_sheet_time_crew, formatTime(start.toLocalTime()), crew)
}

private fun previewTask(
    id: String,
    title: String,
    hour: Int,
    minute: Int,
    maxAssign: Int,
    assignees: List<User> = emptyList(),
) =
    Task(
        taskId = id,
        eventId = "event",
        title = title,
        startTime = ZonedDateTime.of(2026, 10, 17, hour, minute, 0, 0, ZoneId.systemDefault()),
        maxAssign = maxAssign,
        assignees = assignees,
        ownerId = "owner",
    )

private val previewSami = User(uid = "sami", name = "Sami", surname = "Kabbaj")

private val previewPowerTask =
    previewTask("power", "Run power to stage", 9, 30, maxAssign = 1, listOf(previewSami))

@Preview
@Composable
internal fun TaskSheetOneTaskPreview() {
  AppTheme { TaskSheet("1 task here", listOf(previewPowerTask), onTaskClick = {}, onOpenTask = {}) }
}

@Preview
@Composable
internal fun TaskSheetSeveralTasksPreview() {
  val banners =
      previewTask(
          "banners",
          "Hang the banners at the gate",
          10,
          0,
          maxAssign = 3,
          listOf(previewSami, User(uid = "lea")),
      )
  val soundCheck = previewTask("sound", "Sound check", 11, 30, maxAssign = 2)
  AppTheme {
    TaskSheet(
        "3 tasks here",
        listOf(previewPowerTask, banners, soundCheck),
        onTaskClick = {},
        onOpenTask = {},
    )
  }
}
