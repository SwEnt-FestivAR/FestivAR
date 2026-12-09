// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.datetime

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The start and the end of a picked date range, as the forms read them. */
class DateTimeRangeTest {
  private val zone = ZoneId.of("Europe/Zurich")
  private val day = LocalDate.of(2026, 12, 1)
  private val time = LocalTime.of(12, 30)

  /** Breaks if the picked times are not used, or are read in another time zone. */
  @Test
  fun startAndEnd_withTimes_useThemInTheGivenZone() {
    val range = DateTimeRange(day, time, day, time.plusHours(2))

    assertEquals(ZonedDateTime.of(day, time, zone), range.startAt(zone))
    assertEquals(ZonedDateTime.of(day, time.plusHours(2), zone), range.endAt(zone))
  }

  /** Breaks if a date without a time does not cover the whole day. */
  @Test
  fun startAndEnd_withoutTimes_coverTheWholeDay() {
    val range = DateTimeRange(startDate = day, endDate = day)

    assertEquals(ZonedDateTime.of(day, START_OF_DAY, zone), range.startAt(zone))
    assertEquals(ZonedDateTime.of(day, END_OF_DAY, zone), range.endAt(zone))
  }

  /** Breaks if a missing date still gives a start or an end, even when a time is picked. */
  @Test
  fun startAndEnd_withoutDates_areNull() {
    val range = DateTimeRange(startTime = time, endTime = time)

    assertNull(range.startAt(zone))
    assertNull(range.endAt(zone))
  }
}
