// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.task.details

import com.android.festivar.model.task.Task
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TaskDetailsScreenHelpersTest {
  private companion object {
    const val RANGE = "%1\$s to %2\$s"
  }

  private val start = ZonedDateTime.of(2026, 10, 17, 9, 30, 0, 0, ZoneId.of("Europe/Zurich"))

  private fun task(startTime: ZonedDateTime? = null, endTime: ZonedDateTime? = null) =
      Task("t", "e", "Title", startTime = startTime, endTime = endTime, ownerId = "owner-1")

  /**
   * Breaks if the when line of a task with a start and an end loses the date or one of the times.
   */
  @Test
  fun whenLine_showsDateAndTimes() {
    assertEquals("Sat 17 Oct, 09:30 to 09:50", whenLine(task(start, start.plusMinutes(20)), RANGE))
  }

  /** Breaks if the when line of a task without an end does not show only its start. */
  @Test
  fun whenLine_withoutEndShowsOnlyTheStart() {
    assertEquals("Sat 17 Oct, 09:30", whenLine(task(start), RANGE))
  }

  /** Breaks if a task without a start gets a when line. */
  @Test
  fun whenLine_isNullWithoutAStart() {
    assertNull(whenLine(task(), RANGE))
  }
}
