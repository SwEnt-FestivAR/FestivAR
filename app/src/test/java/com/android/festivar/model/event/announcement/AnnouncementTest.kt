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
  private val authorIdMessage = "The authorId cannot be empty."
  private val blankLinkMessage = "A link cannot be empty."
  private val duplicateLinkMessage = "A link is duplicated."

  // Messages of the functions of Announcement.
  private val editTimeMessage = "The modification cannot be before the previous one."
  private val linkAlreadyExistsMessage = "The link already exists."
  private val linkNotPresentMessage = "This link is not present in this Announcement."
  private val titleLimitMessage = "The title cannot exceed 80 characters."
  private val contentLimitMessage = "The content cannot exceed 500 characters."

  private val updatedAt = ZonedDateTime.of(2026, 7, 1, 14, 0, 0, 0, ZoneId.of("Europe/Zurich"))

  /** A valid time for a modification, after [updatedAt]. */
  private val later = updatedAt.plusHours(1)

  /** An invalid time for a modification, just before [updatedAt]. */
  private val tooEarly = updatedAt.minusNanos(1)

  private val link1 = "https://example.com/1"
  private val link2 = "https://example.com/2"
  private val link3 = "https://example.com/3"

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

  /** The six edit functions, called on [announcementWith] with valid values at a given time. */
  private val edits: List<(ZonedDateTime) -> Announcement> =
      listOf(
          { at -> announcementWith().editTitle("New title", at) },
          { at -> announcementWith().editContent("New", at) },
          { at -> announcementWith().editPriority(AnnouncementPriority.INFO, at) },
          { at -> announcementWith().addLink(link3, at) },
          { at -> announcementWith().removeLink(link1, at) },
          { at -> announcementWith().editLinks(listOf(link3), at) },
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
  // editTitle, editContent, editPriority and editLinks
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
   * Breaks if the limits move into the constructor, so one stored over-long announcement makes its
   * event unreadable, or if the check accepts a text over its limit or refuses one exactly at it.
   */
  @Test
  fun anAnnouncementOverALimitIsStillBuiltAndReadButFailsTheLimitCheck() {
    val longTitle = announcement(title = "t".repeat(ANNOUNCEMENT_TITLE_MAX_LENGTH + 1))
    val longContent = announcement().copy(content = "c".repeat(ANNOUNCEMENT_CONTENT_MAX_LENGTH + 1))

    listOf(longTitle, longContent).forEach { assertEquals(it, Announcement.fromMap(it.toMap())) }
    assertInvalid(titleLimitMessage) { longTitle.requireTextLimits() }
    assertInvalid(contentLimitMessage) { longContent.requireTextLimits() }
    announcement(title = "t".repeat(ANNOUNCEMENT_TITLE_MAX_LENGTH))
        .copy(content = "c".repeat(ANNOUNCEMENT_CONTENT_MAX_LENGTH))
        .requireTextLimits()
  }

  /**
   * Breaks if an edit can store a title or a content over its limit, or if editing one text of an
   * over-long stored announcement is refused because of the other.
   */
  @Test
  fun editTitleAndEditContentRefuseOnlyTheirOwnTextOverItsLimit() {
    val announcement = announcementWith()
    val overContent = "c".repeat(ANNOUNCEMENT_CONTENT_MAX_LENGTH + 1)

    assertInvalid(titleLimitMessage) {
      announcement.editTitle("t".repeat(ANNOUNCEMENT_TITLE_MAX_LENGTH + 1), later)
    }
    assertInvalid(contentLimitMessage) { announcement.editContent(overContent, later) }

    val storedOverLong = announcement.copy(content = overContent)
    assertEquals("Gates open", storedOverLong.editTitle("Gates open", later).title)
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

  /**
   * Breaks if editLinks changes another field than the links and updatedAt, or refuses an empty
   * list.
   */
  @Test
  fun editLinksReplacesOnlyTheLinksAndUpdatedAt() {
    val announcement = announcementWith()

    assertEquals(
        announcement.copy(links = listOf(link3), updatedAt = later),
        announcement.editLinks(listOf(link3), later),
    )
    assertTrue(announcement.editLinks(emptyList(), later).links.isEmpty())
  }

  /** Breaks if editLinks accepts a list with a blank or a duplicated link. */
  @Test
  fun editLinksRefusesABlankOrDuplicatedLink() {
    val announcement = announcementWith()

    assertInvalid(blankLinkMessage) { announcement.editLinks(listOf(link1, ""), later) }
    assertInvalid(duplicateLinkMessage) { announcement.editLinks(listOf(link1, link1), later) }
  }

  // ---------------------------------------------------------------------------------------- //
  // addLink and removeLink
  // ---------------------------------------------------------------------------------------- //

  /**
   * Breaks if addLink does not add the link at the end and update updatedAt, or changes the
   * original.
   */
  @Test
  fun addLinkAddsTheLinkAtTheEnd() {
    val announcement = announcementWith(links = listOf(link1, link2))

    val result = announcement.addLink(link3, later)

    assertEquals(announcement.copy(links = listOf(link1, link2, link3), updatedAt = later), result)
    assertEquals(listOf(link1, link2), announcement.links)
  }

  /** Breaks if addLink fails on an announcement without any link. */
  @Test
  fun addLinkWorksOnAnAnnouncementWithoutAnyLink() {
    assertEquals(listOf(link1), announcementWith(links = emptyList()).addLink(link1, later).links)
  }

  /** Breaks if addLink accepts a blank link. */
  @Test
  fun addLinkRefusesABlankLink() {
    assertInvalid(blankLinkMessage) { announcementWith().addLink(" ", later) }
  }

  /** Breaks if addLink accepts a link already in the announcement. */
  @Test
  fun addLinkRefusesALinkAlreadyInTheAnnouncement() {
    assertInvalid(linkAlreadyExistsMessage) {
      announcementWith(links = listOf(link1)).addLink(link1, later)
    }
  }

  /** Breaks if removeLink removes another link, changes the order of the others or the original. */
  @Test
  fun removeLinkRemovesOnlyTheGivenLink() {
    val announcement = announcementWith(links = listOf(link1, link2, link3))

    val result = announcement.removeLink(link2, later)

    assertEquals(announcement.copy(links = listOf(link1, link3), updatedAt = later), result)
    assertEquals(listOf(link1, link2, link3), announcement.links)
  }

  /** Breaks if removing the last link does not leave the announcement without any link. */
  @Test
  fun removingTheLastLinkGivesAnAnnouncementWithoutAnyLink() {
    assertTrue(announcementWith(links = listOf(link1)).removeLink(link1, later).links.isEmpty())
  }

  /** Breaks if removeLink accepts a link that is not in the announcement. */
  @Test
  fun removeLinkRefusesALinkNotInTheAnnouncement() {
    assertInvalid(linkNotPresentMessage) {
      announcementWith(links = listOf(link1)).removeLink(link2, later)
    }
  }

  // ---------------------------------------------------------------------------------------- //
  // togglePin
  // ---------------------------------------------------------------------------------------- //

  /** Breaks if togglePin does not pin then unpin, or changes another field such as updatedAt. */
  @Test
  fun togglePinPinsThenUnpinsAndKeepsUpdatedAt() {
    val announcement = announcementWith()

    val pinned = announcement.togglePin()

    assertEquals(announcement.copy(pinned = true), pinned)
    assertEquals(announcement, pinned.togglePin())
    assertFalse(announcement.pinned)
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
    val full = announcementWith().togglePin()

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
    val stored = announcementWith().togglePin().toMap()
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
