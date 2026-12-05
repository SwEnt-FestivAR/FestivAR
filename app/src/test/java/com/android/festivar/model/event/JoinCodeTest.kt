// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.model.event

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class JoinCodeTest {
  private val start = ZonedDateTime.of(2026, 10, 17, 10, 0, 0, 0, ZoneId.of("Europe/Zurich"))

  private fun eventWithId(id: String) =
      Event(
          eventId = id,
          ownerId = "owner",
          title = "Fete",
          startDate = start,
          endDate = start.plusHours(2),
      )

  /** Breaks if an id shorter than six characters is padded instead of giving a shorter code. */
  @Test
  fun anIdShorterThanSixCharactersGivesAShorterCode() {
    assertEquals("AB1", joinCodeOf(eventWithId("ab1")))
  }

  /** Breaks if the join code keeps punctuation of the id or skips it only after cutting to six. */
  @Test
  fun punctuationInTheIdIsSkippedBeforeTakingSixCharacters() {
    assertEquals("A1B2C3", joinCodeOf(eventWithId("a1-b2_c3-d4")))
  }

  /** Breaks if the join code is not the first six characters of the id in uppercase. */
  @Test
  fun aLowercaseIdGivesAnUppercaseCodeOfSixCharacters() {
    val code = joinCodeOf(eventWithId("fete2026xyz"))

    assertEquals("FETE20", code)
    assertEquals(JOIN_CODE_LENGTH, code.length)
  }
}
