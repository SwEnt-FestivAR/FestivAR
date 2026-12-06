// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.forms

import com.android.festivar.R
import org.junit.Assert.assertEquals
import org.junit.Test

/** Unit tests of the field error messages of the forms. */
class FormFieldsTest {
  /** Breaks if EMPTY_ANNOUNCEMENT_TITLE is mapped to another message. */
  @Test
  fun emptyAnnouncementTitleMapsToItsString() {
    assertEquals(
        R.string.field_error_empty_announcement_title,
        fieldErrorMessageRes(FieldError.EMPTY_ANNOUNCEMENT_TITLE),
    )
  }

  /** Breaks if EMPTY_ANNOUNCEMENT_CONTENT is mapped to another message. */
  @Test
  fun emptyAnnouncementContentMapsToItsString() {
    assertEquals(
        R.string.field_error_empty_announcement_content,
        fieldErrorMessageRes(FieldError.EMPTY_ANNOUNCEMENT_CONTENT),
    )
  }

  /** Breaks if TOO_FEW_SLOTS is mapped to another message. */
  @Test
  fun tooFewSlotsMapsToItsString() {
    assertEquals(
        R.string.field_error_too_few_slots,
        fieldErrorMessageRes(FieldError.TOO_FEW_SLOTS),
    )
  }

  /** Breaks if PEOPLE_OUT_OF_RANGE is mapped to another message. */
  @Test
  fun peopleOutOfRangeMapsToItsString() {
    assertEquals(
        R.string.field_error_people_out_of_range,
        fieldErrorMessageRes(FieldError.PEOPLE_OUT_OF_RANGE),
    )
  }

  /** Breaks if EMPTY_TITLE is mapped to another message. */
  @Test
  fun emptyTitleMapsToItsString() {
    assertEquals(
        R.string.field_error_empty_title,
        fieldErrorMessageRes(FieldError.EMPTY_TITLE),
    )
  }

  /** Breaks if EMPTY_EVENT_NAME is mapped to another message. */
  @Test
  fun emptyEventNameMapsToItsString() {
    assertEquals(
        R.string.field_error_empty_event_name,
        fieldErrorMessageRes(FieldError.EMPTY_EVENT_NAME),
    )
  }

  /** Breaks if EMPTY_CHAT_NAME is mapped to another message. */
  @Test
  fun emptyChatNameMapsToItsString() {
    assertEquals(
        R.string.field_error_empty_chat_name,
        fieldErrorMessageRes(FieldError.EMPTY_CHAT_NAME),
    )
  }

  /** Breaks if TOO_LONG_CHAT_NAME is mapped to another message. */
  @Test
  fun tooLongChatNameMapsToItsString() {
    assertEquals(
        R.string.field_error_too_long_chat_name,
        fieldErrorMessageRes(FieldError.TOO_LONG_CHAT_NAME),
    )
  }

  /** Breaks if END_BEFORE_START is mapped to another message. */
  @Test
  fun endBeforeStartMapsToItsString() {
    assertEquals(
        R.string.field_error_end_before_start,
        fieldErrorMessageRes(FieldError.END_BEFORE_START),
    )
  }

  /** Breaks if INVALID_ESTIMATED_TIME is mapped to another message. */
  @Test
  fun invalidEstimatedTimeMapsToItsString() {
    assertEquals(
        R.string.field_error_invalid_estimated_time,
        fieldErrorMessageRes(FieldError.INVALID_ESTIMATED_TIME),
    )
  }

  /** Breaks if TOO_LONG_ESTIMATED_TIME is mapped to another message. */
  @Test
  fun tooLongEstimatedTimeMapsToItsString() {
    assertEquals(
        R.string.field_error_too_long_estimated_time,
        fieldErrorMessageRes(FieldError.TOO_LONG_ESTIMATED_TIME),
    )
  }

  /** Breaks if OUTDATED is mapped to another message. */
  @Test
  fun outdatedMapsToItsString() {
    assertEquals(
        R.string.field_error_outdated,
        fieldErrorMessageRes(FieldError.OUTDATED),
    )
  }

  /** Breaks if a text saved before the limit is cut back to maxLength when it is edited down. */
  @Test
  fun limitEdit_keepsALongerSavedTextThatIsEditedDown() {
    assertEquals("abcdef", limitEdit(old = "abcdefg", new = "abcdef", maxLength = 5))
  }

  /** Breaks if typing at the end of a text already longer than maxLength is accepted. */
  @Test
  fun limitEdit_doesNotLetALongerSavedTextGrow() {
    assertEquals("abcdefg", limitEdit(old = "abcdefg", new = "abcdefgh", maxLength = 5))
  }

  /**
   * Breaks if a paste in the middle cuts the end of the text, or is dropped whole, instead of
   * keeping what fits of it.
   */
  @Test
  fun limitEdit_pastedInTheMiddle_keepsOnlyWhatFitsOfThePaste() {
    assertEquals("aXYbc", limitEdit(old = "abc", new = "aXYZbc", maxLength = 5))
  }

  /** Breaks if a paste over a selection is dropped instead of cut to maxLength. */
  @Test
  fun limitEdit_pastedOverASelection_cutsThePaste() {
    assertEquals("01234", limitEdit(old = "abc", new = "0123456789", maxLength = 5))
  }

  /**
   * Breaks if the shared start and end of repeated letters are counted twice, cutting a negative
   * range.
   */
  @Test
  fun limitEdit_repeatedLetterAtTheLimit_isDropped() {
    assertEquals("aaa", limitEdit(old = "aaa", new = "aaaa", maxLength = 3))
  }

  /**
   * Breaks if the first half of an emoji is kept when only one char is left, leaving a broken
   * character.
   */
  @Test
  fun limitEdit_emojiWithRoomForHalfOfIt_isDroppedWhole() {
    assertEquals("ab", limitEdit(old = "ab", new = "ab😀", maxLength = 3))
  }

  /** Breaks if an emoji that fits is dropped when the cut falls right after it. */
  @Test
  fun limitEdit_emojiThatFits_isKept() {
    assertEquals("a😀", limitEdit(old = "a", new = "a😀b", maxLength = 3))
  }

  /** Breaks if a field without a limit cuts the text typed, however long it is. */
  @Test
  fun limitEdit_noMaxLength_keepsALongText() {
    val long = "a".repeat(DEFAULT_MAX_LENGTH * 2)

    assertEquals(long, limitEdit(old = "", new = long, maxLength = NO_MAX_LENGTH))
  }
}
