// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot App
package com.android.festivar.ui.components.datetime

import com.android.festivar.model.event.Event
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class DateTimeFormattersTest {
  private val join = "%1\$s to %2\$s"

  /** Breaks if formatDate does not give the short weekday, the day and the short month. */
  @Test
  fun formatDate_usesShortWeekdayDayAndMonth() {
    assertEquals("Sat 17 Oct", formatDate(LocalDate.of(2026, 10, 17)))
  }

  /** Breaks if formatWeekday gives more than the short weekday. */
  @Test
  fun formatWeekday_usesOnlyTheShortWeekday() {
    assertEquals("Sat", formatWeekday(LocalDate.of(2026, 10, 17)))
  }

  /** Breaks if formatDay does not give the short weekday and the day, or adds the month. */
  @Test
  fun formatDay_usesShortWeekdayAndDayWithoutMonth() {
    assertEquals("Fri 16", formatDay(LocalDate.of(2026, 10, 16)))
  }

  /** Breaks if a range repeats the month or the year its two days share. */
  @Test
  fun formatDateRange_omitsWhatTheTwoDaysShare() {
    val day = LocalDate.of(2026, 11, 27)

    assertEquals("Fri 27 Nov", formatDateRange(day, day, join))
    assertEquals("Fri 27 to Sun 29 Nov", formatDateRange(day, LocalDate.of(2026, 11, 29), join))
    assertEquals("Fri 27 Nov to Wed 2 Dec", formatDateRange(day, LocalDate.of(2026, 12, 2), join))
    assertEquals(
        "Fri 27 Nov 2026 to Sat 2 Jan 2027",
        formatDateRange(day, LocalDate.of(2027, 1, 2), join),
    )
  }

  /**
   * Breaks if the date of an event repeats the month or year its start and end share, or drops one
   * they do not share.
   */
  @Test
  fun formatEventDate_accountsForMonthAndYearBoundaries() {
    val start = ZonedDateTime.of(2026, 10, 16, 10, 0, 0, 0, ZoneId.of("Europe/Zurich"))
    val sameDayEnd = start.plusHours(8)
    val sameMonthEnd = start.plusDays(2)
    val sameYearDifferentMonthEnd = start.plusMonths(1)
    val differentYearEnd = start.plusYears(1)

    assertEquals(
        "Fri 16 Oct",
        formatEventDate(
            Event(
                eventId = "same-day",
                ownerId = "owner",
                title = "Event",
                startDate = start,
                endDate = sameDayEnd,
            ),
            join,
        ),
    )
    assertEquals(
        "Fri 16 to Sun 18 Oct",
        formatEventDate(
            Event(
                eventId = "same-month",
                ownerId = "owner",
                title = "Event",
                startDate = start,
                endDate = sameMonthEnd,
            ),
            join,
        ),
    )
    assertEquals(
        "Fri 16 Oct to Mon 16 Nov",
        formatEventDate(
            Event(
                eventId = "same-year-different-month",
                ownerId = "owner",
                title = "Event",
                startDate = start,
                endDate = sameYearDifferentMonthEnd,
            ),
            join,
        ),
    )
    assertEquals(
        "Fri 16 Oct 2026 to Sat 16 Oct 2027",
        formatEventDate(
            Event(
                eventId = "different-year",
                ownerId = "owner",
                title = "Event",
                startDate = start,
                endDate = differentYearEnd,
            ),
            join,
        ),
    )
  }

  /** Breaks if formatTime does not use a 24-hour clock with two digits for hours and minutes. */
  @Test
  fun formatTime_usesTwentyFourHourClockWithPadding() {
    assertEquals("09:30", formatTime(LocalTime.of(9, 30)))
    assertEquals("00:05", formatTime(LocalTime.of(0, 5)))
    assertEquals("21:00", formatTime(LocalTime.of(21, 0)))
  }

  /** Breaks if formatEventDateTime does not include start and end times with the event days. */
  @Test
  fun formatEventDateTime_includesTimesWithDays() {
    val start = ZonedDateTime.of(2026, 10, 16, 10, 0, 0, 0, ZoneId.of("Europe/Zurich"))
    val sameDayEnd = start.plusHours(8)
    val sameMonthEnd = start.plusDays(2)
    val differentYearEnd = start.plusYears(1)
    val rangeFormat = "%1\$s to %2\$s"

    assertEquals(
        "Fri 16 Oct, 10:00 to 18:00",
        formatEventDateTime(
            Event(
                eventId = "same-day",
                ownerId = "owner",
                title = "Event",
                startDate = start,
                endDate = sameDayEnd,
            ),
            join,
            rangeFormat,
        ),
    )
    assertEquals(
        "Fri 16 Oct, 10:00 to Sun 18 Oct, 18:00",
        formatEventDateTime(
            Event(
                eventId = "same-month",
                ownerId = "owner",
                title = "Event",
                startDate = start,
                endDate = sameMonthEnd.plusHours(8),
            ),
            join,
            rangeFormat,
        ),
    )
    assertEquals(
        "Fri 16 Oct 2026, 10:00 to Sat 16 Oct 2027, 18:00",
        formatEventDateTime(
            Event(
                eventId = "different-year",
                ownerId = "owner",
                title = "Event",
                startDate = start,
                endDate = differentYearEnd.plusHours(8),
            ),
            join,
            rangeFormat,
        ),
    )
  }
}
