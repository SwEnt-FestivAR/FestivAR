// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.datetime

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The choice of the time the End time picker opens on, and the start and end of a range. */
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

  private val zone = ZoneId.of("Europe/Zurich")
  private val pickedDay = LocalDate.of(2026, 12, 1)
  private val pickedTime = LocalTime.of(12, 30)

  /** Breaks if the picked times are not used, or are read in another time zone. */
  @Test
  fun startAndEnd_withTimes_useThemInTheGivenZone() {
    val range = DateTimeRange(pickedDay, pickedTime, pickedDay, pickedTime.plusHours(2))

    assertEquals(ZonedDateTime.of(pickedDay, pickedTime, zone), range.startAt(zone))
    assertEquals(ZonedDateTime.of(pickedDay, pickedTime.plusHours(2), zone), range.endAt(zone))
  }

  /** Breaks if a date without a time does not cover the whole day. */
  @Test
  fun startAndEnd_withoutTimes_coverTheWholeDay() {
    val range = DateTimeRange(startDate = pickedDay, endDate = pickedDay)

    assertEquals(ZonedDateTime.of(pickedDay, START_OF_DAY, zone), range.startAt(zone))
    assertEquals(ZonedDateTime.of(pickedDay, END_OF_DAY, zone), range.endAt(zone))
  }

  /** Breaks if a missing date still gives a start or an end, even when a time is picked. */
  @Test
  fun startAndEnd_withoutDates_areNull() {
    val range = DateTimeRange(startTime = pickedTime, endTime = pickedTime)

    assertNull(range.startAt(zone))
    assertNull(range.endAt(zone))
  }
}
