// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.datetime

import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The choice of the time the End time picker opens on. */
class DateTimeRangeTest {
  private val day = LocalDate.of(2026, 10, 17)
  private val startTime = LocalTime.of(14, 35)

  /** Breaks if an end on another day starts the End time picker from the start time. */
  @Test
  fun endOnAnotherDayDoesNotUseTheStartTime() {
    val range = DateTimeRange(day, startTime, day.plusDays(1))
    assertNull(range.endTimePickerInitial())
  }

  /** Breaks if an end on the start day stops using the start time. */
  @Test
  fun endOnTheStartDayUsesTheStartTime() {
    val range = DateTimeRange(day, startTime, day)
    assertEquals(startTime, range.endTimePickerInitial())
  }

  /** Breaks if the start time is dropped while no end day is chosen yet. */
  @Test
  fun noEndDayUsesTheStartTime() {
    assertEquals(startTime, DateTimeRange(day, startTime).endTimePickerInitial())
  }

  /** Breaks if an existing end time is ignored, whatever the days are. */
  @Test
  fun anExistingEndTimeIsKept() {
    val endTime = LocalTime.of(2, 0)
    val range = DateTimeRange(day, startTime, day.plusDays(1), endTime)
    assertEquals(endTime, range.endTimePickerInitial())
  }
}
