// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.model.event.announcement

import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeParseException
import junit.framework.TestCase.assertEquals
import junit.framework.TestCase.assertFalse
import junit.framework.TestCase.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class AnnouncementTest {

  // Messages of the `init` block of Announcement, in the order in which the rules are checked.
  private val announcementIdMessage = "The announcementId cannot be empty."
  private val titleMessage = "The title cannot be empty."
  private val titleLimitMessage = "The title cannot exceed 80 characters."
  private val authorIdMessage = "The authorId cannot be empty."
  private val contentLimitMessage = "The content cannot exceed 500 characters."
  private val blankLinkMessage = "A link cannot be empty."
  private val duplicateLinkMessage = "A link is duplicated."

  // Messages of the functions of Announcement.
  private val editTimeMessage = "The modification cannot be before the previous one."

  private val updatedAt = ZonedDateTime.of(2026, 7, 1, 14, 0, 0, 0, ZoneId.of("Europe/Zurich"))

  /** A valid time for a modification, after [updatedAt]. */
  private val later = updatedAt.plusHours(1)

  /** An invalid time for a modification, just before [updatedAt]. */
  private val tooEarly = updatedAt.minusNanos(1)

  private val link1 = "https://example.com/1"
  private val link2 = "https://example.com/2"

  /** Builds an announcement with valid default values, so that only the given fields matter. */
  private fun announcement(
      announcementId: String = "a1",
      title: String = "Announcement",
      authorId: String = "author-1",
      links: List<String> = emptyList(),
  ): Announcement =
      Announcement(
          announcementId = announcementId,
          title = title,
          authorId = authorId,
          updatedAt = updatedAt,
          links = links,
      )

  /** Builds a valid announcement with every field set, to check that the functions keep them. */
  private fun announcementWith(links: List<String> = listOf(link1, link2)): Announcement =
      Announcement(
          announcementId = "a1",
          title = "Announcement",
          authorId = "author-1",
          content = "Content",
          priority = AnnouncementPriority.URGENT,
          updatedAt = updatedAt,
          links = links,
      )

  /** Checks that [block] throws an [IllegalArgumentException] with [expectedMessage]. */
  private fun assertInvalid(expectedMessage: String, block: () -> Unit) {
    val exception = assertThrows(IllegalArgumentException::class.java) { block() }
    assertEquals(expectedMessage, exception.message)
  }

  // ---------------------------------------------------------------------------------------- //
  // init rules
  // ---------------------------------------------------------------------------------------- //

  /**
   * Breaks if an announcement with only the required fields does not get an empty content, INFO
   * priority, no links and no pin.
   */
  @Test
  fun anAnnouncementWithOnlyTheRequiredFieldsGetsTheDefaultValues() {
    val announcement =
        Announcement(
            announcementId = "a1",
            title = "Announcement",
            authorId = "author-1",
            updatedAt = updatedAt,
        )

    assertEquals("", announcement.content)
    assertEquals(AnnouncementPriority.INFO, announcement.priority)
    assertTrue(announcement.links.isEmpty())
    assertFalse(announcement.pinned)
  }

  /** Breaks if an announcement with an empty or blank announcementId is accepted. */
  @Test
  fun aBlankAnnouncementIdIsRefused() {
    assertInvalid(announcementIdMessage) { announcement(announcementId = "") }
    assertInvalid(announcementIdMessage) { announcement(announcementId = " \t\n") }
  }

  /** Breaks if an announcement with an empty or blank title is accepted. */
  @Test
  fun aBlankTitleIsRefused() {
    assertInvalid(titleMessage) { announcement(title = "") }
    assertInvalid(titleMessage) { announcement(title = " \t\n") }
  }

  /**
   * Breaks if a title over 80 or a content over 500 characters can be built, read from storage or
   * set by an edit, or if a text exactly at its limit is refused.
   */
  @Test
  fun aTextOverItsLimitIsRefusedHoweverItArrivesAndOneAtTheLimitIsAccepted() {
    val maxTitle = "t".repeat(ANNOUNCEMENT_TITLE_MAX_LENGTH)
    val maxContent = "c".repeat(ANNOUNCEMENT_CONTENT_MAX_LENGTH)
    val overTitle = maxTitle + "t"
    val overContent = maxContent + "c"
    val valid = announcementWith()

    val atTheLimit = announcement(title = maxTitle).copy(content = maxContent)
    assertEquals(atTheLimit, Announcement.fromMap(atTheLimit.toMap()))
    assertEquals(maxTitle, valid.editTitle(maxTitle, later).title)
    assertEquals(maxContent, valid.editContent(maxContent, later).content)

    assertInvalid(titleLimitMessage) { announcement(title = overTitle) }
    assertInvalid(contentLimitMessage) { valid.copy(content = overContent) }
    assertInvalid(titleLimitMessage) {
      Announcement.fromMap(valid.toMap() + ("title" to overTitle))
    }
    assertInvalid(contentLimitMessage) {
      Announcement.fromMap(valid.toMap() + ("content" to overContent))
    }
    assertInvalid(titleLimitMessage) { valid.editTitle(overTitle, later) }
    assertInvalid(contentLimitMessage) { valid.editContent(overContent, later) }
  }

  /** Breaks if an announcement with an empty or blank authorId is accepted. */
  @Test
  fun aBlankAuthorIdIsRefused() {
    assertInvalid(authorIdMessage) { announcement(authorId = "") }
    assertInvalid(authorIdMessage) { announcement(authorId = " \t\n") }
  }

  /** Breaks if an announcement with a blank link is accepted. */
  @Test
  fun aBlankLinkIsRefused() {
    assertInvalid(blankLinkMessage) { announcement(links = listOf(link1, " ")) }
  }

  /** Breaks if an announcement with the same link twice, not next to each other, is accepted. */
  @Test
  fun aLinkPresentTwiceIsRefused() {
    assertInvalid(duplicateLinkMessage) { announcement(links = listOf(link1, link2, link1)) }
  }

  // ---------------------------------------------------------------------------------------- //
  // Time of the modification, the same rule for every edit function
  // ---------------------------------------------------------------------------------------- //

  /** The three edit functions, called on [announcementWith] with valid values at a given time. */
  private val edits: List<(ZonedDateTime) -> Announcement> =
      listOf(
          { at -> announcementWith().editTitle("New title", at) },
          { at -> announcementWith().editContent("New", at) },
          { at -> announcementWith().editPriority(AnnouncementPriority.INFO, at) },
      )

  /** Breaks if an edit function accepts a time before updatedAt, even by one nanosecond. */
  @Test
  fun everyEditFunctionRefusesATimeBeforeUpdatedAt() {
    for (edit in edits) {
      assertInvalid(editTimeMessage) { edit(tooEarly) }
    }
  }

  /**
   * Breaks if an edit function refuses the same instant as updatedAt, even in another time zone.
   */
  @Test
  fun everyEditFunctionAcceptsTheSameInstantAsUpdatedAt() {
    val sameInstantInLondon = updatedAt.withZoneSameInstant(ZoneId.of("Europe/London"))

    for (edit in edits) {
      assertEquals(updatedAt, edit(updatedAt).updatedAt)
      assertEquals(sameInstantInLondon, edit(sameInstantInLondon).updatedAt)
    }
  }

  // ---------------------------------------------------------------------------------------- //
  // editTitle, editContent and editPriority
  // ---------------------------------------------------------------------------------------- //

  /** Breaks if editTitle changes another field than the title and updatedAt, or the original. */
  @Test
  fun editTitleReplacesOnlyTheTitleAndUpdatedAt() {
    val announcement = announcementWith()

    val result = announcement.editTitle("New title", later)

    assertEquals(announcement.copy(title = "New title", updatedAt = later), result)
    assertEquals("Announcement", announcement.title)
    assertEquals(updatedAt, announcement.updatedAt)
  }

  /** Breaks if editTitle accepts a blank title. */
  @Test
  fun editTitleRefusesABlankTitle() {
    assertInvalid(titleMessage) { announcementWith().editTitle(" ", later) }
  }

  /**
   * Breaks if editContent changes another field than the content and updatedAt, or refuses an empty
   * one.
   */
  @Test
  fun editContentReplacesOnlyTheContentAndUpdatedAt() {
    val announcement = announcementWith()

    assertEquals(
        announcement.copy(content = "", updatedAt = later),
        announcement.editContent("", later),
    )
  }

  /**
   * Breaks if editPriority changes another field than the priority and updatedAt, or the original.
   */
  @Test
  fun editPriorityReplacesOnlyThePriorityAndUpdatedAt() {
    val announcement = announcementWith()

    for (priority in AnnouncementPriority.entries) {
      assertEquals(
          announcement.copy(priority = priority, updatedAt = later),
          announcement.editPriority(priority, later),
      )
    }
    assertEquals(AnnouncementPriority.URGENT, announcement.priority)
  }

  // ---------------------------------------------------------------------------------------- //
  // toMap / fromMap, the format stored in Firestore
  // ---------------------------------------------------------------------------------------- //

  /**
   * Breaks if a stored field is renamed or changes type, or if reading back loses a field or the
   * zone.
   */
  @Test
  fun toMapKeepsEveryFieldAndFromMapReadsItBack() {
    val full = announcementWith().copy(pinned = true)

    assertEquals(
        mapOf(
            "announcementId" to "a1",
            "title" to "Announcement",
            "authorId" to "author-1",
            "content" to "Content",
            "priority" to "URGENT",
            "updatedAt" to "2026-07-01T14:00+02:00[Europe/Zurich]",
            "links" to listOf(link1, link2),
            "pinned" to true,
        ),
        full.toMap(),
    )
    listOf(full, announcement()).forEach { assertEquals(it, Announcement.fromMap(it.toMap())) }
  }

  /** Breaks if an announcement stored without content, links or pin state can no longer be read. */
  @Test
  fun fromMapGivesTheDefaultsToAnAbsentOrNullOptionalField() {
    val optional = listOf("content", "links", "pinned")
    val stored = announcementWith().copy(pinned = true).toMap()
    val expected = announcementWith(links = emptyList()).copy(content = "")

    assertEquals(expected, Announcement.fromMap(stored - optional.toSet()))
    assertEquals(expected, Announcement.fromMap(stored + optional.associateWith { null }))
  }

  /**
   * Breaks if invalid stored data is read with a made-up value instead of refused with a clear
   * message.
   */
  @Test
  fun fromMapRefusesInvalidData() {
    val stored = announcementWith().toMap()
    fun missing(name: String) = "Invalid announcement data: '$name' is missing or invalid."
    val required = listOf("announcementId", "title", "authorId", "priority", "updatedAt")
    // A number is the wrong type for every field: they are strings, a list or a boolean.
    val wrongType = (required + listOf("content", "links", "pinned")).map { it to 42 }
    val cases: List<Pair<Map<String, Any?>, String>> =
        required.flatMap {
          listOf(stored - it to missing(it), stored + (it to null) to missing(it))
        } +
            wrongType.map { stored + it to missing(it.first) } +
            listOf(
                stored + ("links" to listOf(link1, 3)) to missing("links"),
                // Priorities are stored by their exact enum name, so another case is unknown too.
                stored + ("priority" to "LOW") to "Invalid announcement data: bad priority 'LOW'.",
                stored + ("priority" to "urgent") to
                    "Invalid announcement data: bad priority 'urgent'.",
                stored + ("updatedAt" to "yesterday") to
                    "Invalid announcement data: bad updatedAt 'yesterday'.",
                // Values that break the rules of an announcement.
                stored + ("title" to " ") to titleMessage,
                stored + ("links" to listOf(link1, link1)) to duplicateLinkMessage,
            )

    cases.forEach { (map, message) -> assertInvalid(message) { Announcement.fromMap(map) } }
    // The parse errors are kept as the cause.
    fun causeOf(map: Map<String, Any>) =
        assertThrows(IllegalArgumentException::class.java) { Announcement.fromMap(map) }.cause
    assertTrue(causeOf(stored + ("priority" to "LOW")) is IllegalArgumentException)
    assertTrue(causeOf(stored + ("updatedAt" to "yesterday")) is DateTimeParseException)
  }
}
