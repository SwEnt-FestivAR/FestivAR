// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.chat.overview

import com.android.festivar.model.user.User
import com.android.festivar.ui.components.datetime.formatDate
import com.android.festivar.ui.components.datetime.formatTime
import com.android.festivar.ui.components.datetime.formatWeekday
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChatsOverviewLabelsTest {
  private val today = LocalDate.of(2026, 10, 19)

  private fun labelOf(date: LocalDate, time: LocalTime = LocalTime.of(14, 2)): String =
      lastMessageTimeLabel(date.atTime(time).atZone(ZoneId.of("Europe/Zurich")), today)

  // Breaks if a message of today does not show its time, if the weekday window loses yesterday or
  // its sixth day, or reaches the seventh (which has today's weekday), or if a message dated after
  // today (e.g. a clock set back) shows a weekday instead of its date.
  @Test
  fun todayShowsTheTimeTheSixDaysBeforeTheWeekdayAndOtherDaysTheDate() {
    assertEquals(formatTime(LocalTime.of(14, 2)), labelOf(today))
    listOf(1L, 6L).forEach {
      val date = today.minusDays(it)
      assertEquals(formatWeekday(date), labelOf(date))
    }
    listOf(today.minusDays(7), today.plusDays(1)).forEach {
      assertEquals(formatDate(it), labelOf(it))
    }
  }

  // Breaks if the user's own message is not labelled with ownLabel, if another author is not named,
  // or if a blank name or a deleted author still gives a sender instead of none.
  @Test
  fun senderIsOwnLabelThenTheAuthorsNameOrNone() {
    val item = ChatsOverviewItem("bar", "Bar team", lastMessageAuthor = User("u1", "Andi"))

    assertEquals("You", lastMessageSender(item.copy(isLastMessageOwn = true), "You"))
    assertEquals("Andi", lastMessageSender(item, "You"))
    assertNull(lastMessageSender(item.copy(lastMessageAuthor = User("u1", "  ")), "You"))
    assertNull(lastMessageSender(item.copy(lastMessageAuthor = null), "You"))
  }
}
