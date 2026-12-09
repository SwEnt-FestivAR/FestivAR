// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.ui.components.datetime

import java.time.LocalDate
import java.time.LocalTime

/** The start and end picked in a form. Any part may still be unset. */
data class DateTimeRange(
    val startDate: LocalDate? = null,
    val startTime: LocalTime? = null,
    val endDate: LocalDate? = null,
    val endTime: LocalTime? = null,
)

/** Default start time when a date is selected without an explicit time. */
val START_OF_DAY: LocalTime = LocalTime.MIDNIGHT

/** Default end time when a date is selected without an explicit time. */
val END_OF_DAY: LocalTime = LocalTime.of(23, 59)

/**
 * The time the End time picker opens on: the end time when there is one. Without it, the start time
 * when the end is on the start day (or no end day is chosen yet), since the end is then close to
 * it. When the end is on another day the start time says nothing about it, so the result is `null`
 * and the picker opens on its own default.
 */
fun DateTimeRange.endTimePickerInitial(): LocalTime? {
  val endsOnAnotherDay = startDate != null && endDate != null && endDate != startDate
  return endTime ?: startTime.takeUnless { endsOnAnotherDay }
}
