// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.ui.task

import com.android.festivar.model.task.Priority
import com.android.festivar.model.task.Task
import com.android.festivar.ui.components.datetime.DateTimeRange
import com.android.festivar.ui.components.datetime.END_OF_DAY
import com.android.festivar.ui.components.datetime.START_OF_DAY
import com.android.festivar.ui.components.datetime.endAt
import com.android.festivar.ui.components.datetime.endDateError
import com.android.festivar.ui.components.datetime.startAt
import com.android.festivar.ui.components.forms.FieldError
import java.time.Duration
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Everything the user typed in a task form, plus the rules that decide whether it can be turned
 * into a [Task]. It is a plain immutable value, so these rules are testable without any UI.
 *
 * A date picked without a time covers the whole day: the start is at [START_OF_DAY] and the end at
 * [END_OF_DAY]. So a start on Saturday at 09:30 and an end date of Saturday is a valid task.
 */
data class TaskFormState(
    val title: String = "",
    val description: String = "",
    val location: String = "",
    val range: DateTimeRange = DateTimeRange(),
    val priority: Priority = Priority.NONE,
    // How many people the task needs. A stepper changes it, so it is never below MIN_MAX_ASSIGN.
    val maxAssign: Int = MIN_MAX_ASSIGN,
    // The estimated time is kept as typed (digits only) so that an empty field stays empty.
    val estimatedMinutes: String = "",
    val titleEdited: Boolean = false,
    // The time zone of the picked dates and times; the device's one by default.
    val zone: ZoneId = ZoneId.systemDefault(),
    // Whether days that are over can be picked and an end in the past is accepted, as when editing
    // a task that may have ended. A new task is refused both.
    val allowPast: Boolean = false,
) {
  val startDateTime: ZonedDateTime?
    get() = range.startAt(zone)

  val endDateTime: ZonedDateTime?
    get() = range.endAt(zone)

  /**
   * The title error. It only appears once the title has been edited, so that an untouched form does
   * not start with an error.
   */
  val titleError: FieldError?
    get() = if (titleEdited && title.isBlank()) FieldError.EMPTY_TITLE else null

  /** The error shown under the times, or `null`. See [endDateError]. */
  val endDateError: FieldError?
    get() = endDateError(range, zone, allowPast = allowPast)

  /**
   * The error shown under the estimated time field, or `null`. It is optional, so empty is fine,
   * but a duration of zero minutes is not, and neither is one above [MAX_ESTIMATED_MINUTES].
   */
  val estimatedTimeError: FieldError?
    get() {
      if (estimatedMinutes.isEmpty()) return null
      val minutes = estimatedMinutes.toIntOrNull() ?: 0
      return when {
        minutes < 1 -> FieldError.INVALID_ESTIMATED_TIME
        minutes > MAX_ESTIMATED_MINUTES -> FieldError.TOO_LONG_ESTIMATED_TIME
        else -> null
      }
    }

  /**
   * The error shown under the people needed, or `null`. The form itself keeps the number within
   * [MIN_MAX_ASSIGN] and [MAX_MAX_ASSIGN]; a task loaded for editing may hold another one.
   */
  val maxAssignError: FieldError?
    get() =
        if (maxAssign in MIN_MAX_ASSIGN..MAX_MAX_ASSIGN) null else FieldError.PEOPLE_OUT_OF_RANGE

  /**
   * Whether the user changed anything in the form, so that leaving it would lose something. Keep it
   * in sync with the form fields: a field missing here is lost without asking.
   */
  val hasChanges: Boolean
    get() =
        title.isNotEmpty() ||
            description.isNotEmpty() ||
            location.isNotEmpty() ||
            range != DateTimeRange() ||
            priority != Priority.NONE ||
            maxAssign != MIN_MAX_ASSIGN ||
            estimatedMinutes.isNotEmpty()

  /** Whether it has a title and no field error; each screen adds its own conditions. */
  internal val isValid: Boolean
    get() =
        title.isNotBlank() &&
            endDateError == null &&
            estimatedTimeError == null &&
            maxAssignError == null

  /**
   * Builds the [Task] described by this form.
   *
   * @param ownerId The uid of the user creating the task, who becomes its owner.
   * @throws IllegalArgumentException if the form is not valid: blank title, a time error (an end
   *   before the start, or already in the past), a wrong estimated time or a number of people out
   *   of range. It is thrown by this function. The `init` block of [Task] throws the same exception
   *   if [ownerId] is blank, once the form is known to be valid.
   */
  fun toTask(taskId: String, eventId: String, ownerId: String): Task {
    require(isValid) { "The form is not valid." }
    return Task(
        taskId = taskId,
        eventId = eventId,
        title = title.trim(),
        description = description.trim(),
        // A location typed by hand has no coordinates: the search of the place (#708) sets them.
        location = null,
        startTime = startDateTime,
        endTime = endDateTime,
        estimatedTime = estimatedMinutes.toIntOrNull()?.let { Duration.ofMinutes(it.toLong()) },
        priority = priority,
        maxAssign = maxAssign,
        ownerId = ownerId,
    )
  }
}

/** The most digits of the estimated time: 9 digits is always below `Int.MAX_VALUE`. */
internal const val MAX_ESTIMATED_DIGITS = 9

/**
 * The longest estimated time, in minutes: about 69 days. Without a limit the time could leave the
 * range of the nanoseconds it is stored in, and the save failed with no reason given.
 *
 * The number is also written in the text `field_error_too_long_estimated_time`, in English and in
 * French: change the three together.
 */
const val MAX_ESTIMATED_MINUTES = 99_999

/** The fewest people a task can need, and the number of people a new task starts with. */
const val MIN_MAX_ASSIGN = 1

/**
 * The number of people of a form whose field is empty or holds a number out of range. It is below
 * [MIN_MAX_ASSIGN], so the form reports it as an error and cannot be saved.
 */
const val NO_PEOPLE = MIN_MAX_ASSIGN - 1

/**
 * The most people a task can need. Without a limit the number could leave the range of `Int`.
 *
 * The number is also written in the text `field_error_people_out_of_range`, in English and in
 * French: change the three together.
 */
const val MAX_MAX_ASSIGN = 999

/** The setters a task form screen needs, shared by the create and edit ViewModels. */
interface TaskFormEditor {
  /** Sets the title and marks it as edited, so that an empty title is reported. */
  fun updateTitle(title: String)

  /** Sets the description. */
  fun updateDescription(description: String)

  /** Sets the location. */
  fun updateLocation(location: String)

  /** Sets the priority. */
  fun updatePriority(priority: Priority)

  /** Adds one to the number of people the task needs, up to [MAX_MAX_ASSIGN]. */
  fun incrementMaxAssign()

  /** Removes one from the number of people the task needs, down to [MIN_MAX_ASSIGN]. */
  fun decrementMaxAssign()

  /**
   * Sets the number of people the task needs from typed digits. An empty text, or a number outside
   * [MIN_MAX_ASSIGN] to [MAX_MAX_ASSIGN], sets [NO_PEOPLE], which the form reports as an error: the
   * number of before does not stay behind a field that shows something else.
   */
  fun updateMaxAssign(text: String)

  /**
   * Sets the estimated time, in minutes. Anything but digits is dropped, and at most
   * [MAX_ESTIMATED_DIGITS] digits are kept, so that the number always fits in an `Int`.
   */
  fun updateEstimatedMinutes(text: String)

  /** Sets the days and times the task starts and ends, all at once. */
  fun updateRange(range: DateTimeRange)
}

/**
 * The one implementation of [TaskFormEditor], over a form it does not own: the owning ViewModel
 * decides how a change reaches its state, and when it is ignored.
 */
internal class TaskFormEditing : TaskFormEditor {
  /**
   * Applies a change of a form field. Set by the owning ViewModel in its init, before any setter
   * runs.
   */
  lateinit var applyEdit: ((TaskFormState) -> TaskFormState) -> Unit

  override fun updateTitle(title: String) = applyEdit { it.copy(title = title, titleEdited = true) }

  override fun updateDescription(description: String) = applyEdit {
    it.copy(description = description)
  }

  override fun updateLocation(location: String) = applyEdit { it.copy(location = location) }

  override fun updatePriority(priority: Priority) = applyEdit { it.copy(priority = priority) }

  override fun incrementMaxAssign() = applyEdit {
    it.copy(maxAssign = (it.maxAssign + 1).coerceAtMost(MAX_MAX_ASSIGN))
  }

  override fun decrementMaxAssign() = applyEdit {
    it.copy(maxAssign = (it.maxAssign - 1).coerceAtLeast(MIN_MAX_ASSIGN))
  }

  override fun updateMaxAssign(text: String) {
    val people = text.toIntOrNull()?.takeIf { it in MIN_MAX_ASSIGN..MAX_MAX_ASSIGN } ?: NO_PEOPLE
    applyEdit { it.copy(maxAssign = people) }
  }

  override fun updateEstimatedMinutes(text: String) = applyEdit {
    it.copy(estimatedMinutes = text.filter(Char::isDigit).take(MAX_ESTIMATED_DIGITS))
  }

  override fun updateRange(range: DateTimeRange) = applyEdit { it.copy(range = range) }
}
