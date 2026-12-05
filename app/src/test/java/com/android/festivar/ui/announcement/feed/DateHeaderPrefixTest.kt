// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.announcement.feed

import com.android.festivar.R
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DateHeaderPrefixTest {
  private val today = LocalDate.of(2026, 10, 17)

  /**
   * Breaks if today or yesterday loses its prefix, they are swapped, or an older or future day gets
   * one.
   */
  @Test
  fun onlyTodayAndYesterdayHaveAPrefix() {
    assertEquals(R.string.announcement_feed_today, dateHeaderPrefixRes(today, today))
    assertEquals(
        R.string.announcement_feed_yesterday,
        dateHeaderPrefixRes(today.minusDays(1), today),
    )
    assertNull(dateHeaderPrefixRes(today.minusDays(2), today))
    assertNull(dateHeaderPrefixRes(today.plusDays(1), today))
  }
}
