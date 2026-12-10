// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.voicenote

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.R
import com.android.festivar.model.audio.PendingRecording
import com.android.festivar.model.audio.PlayerState
import com.android.festivar.model.voicenote.VoiceNote
import com.android.festivar.ui.components.datetime.formatDate
import com.android.festivar.ui.components.datetime.formatDateWithYear
import com.android.festivar.ui.theme.AppTheme
import io.mockk.confirmVerified
import io.mockk.mockk
import io.mockk.verify
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.ZonedDateTime
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The voice note section for every state, with no ViewModel. */
@RunWith(AndroidJUnit4::class)
class VoiceNoteSectionTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val note =
      VoiceNote(
          "n1",
          "https://x/n1.m4a",
          Duration.ofSeconds(14),
          ZonedDateTime.of(2026, 10, 17, 9, 12, 0, 0, ZoneOffset.UTC),
          listOf(0.25f, 0.5f, 1f),
      )

  private fun text(id: Int, vararg args: Any) =
      ApplicationProvider.getApplicationContext<android.content.Context>().getString(id, *args)

  // JUnit creates a new instance of the class for every test, so these mocks start every test
  // without any call
  private val onTogglePlay = mockk<() -> Unit>(relaxed = true)
  private val onSeek = mockk<(Duration) -> Unit>(relaxed = true)
  private val onDelete = mockk<() -> Unit>(relaxed = true)
  private val onConfirmDelete = mockk<() -> Unit>(relaxed = true)
  private val onDismissDelete = mockk<() -> Unit>(relaxed = true)
  private val onConfirmSend = mockk<() -> Unit>(relaxed = true)
  private val onCancelSend = mockk<() -> Unit>(relaxed = true)

  private val callbacks =
      VoiceNoteCallbacks.NoOp.let {
        VoiceNoteCallbacks(
            onTogglePlay = onTogglePlay,
            onSeek = onSeek,
            onDelete = onDelete,
            onConfirmDelete = onConfirmDelete,
            onDismissDelete = onDismissDelete,
            onRecordStart = it.onRecordStart,
            onRecordRelease = it.onRecordRelease,
            onConfirmSend = onConfirmSend,
            onCancelSend = onCancelSend,
            onDismissRecordingFailed = it.onDismissRecordingFailed,
            onRetry = it.onRetry,
            onOpenSettings = it.onOpenSettings,
        )
      }

  /** Fails if a callback was called that the test did not verify, so a stray call is caught. */
  private fun assertNoOtherCall() =
      confirmVerified(
          onTogglePlay,
          onSeek,
          onDelete,
          onConfirmDelete,
          onDismissDelete,
          onConfirmSend,
          onCancelSend,
      )

  /** The fixed current day of the tests: 07/11/2026, the same year as the note. */
  private fun clockOn(date: LocalDate) =
      Clock.fixed(Instant.parse("${date}T12:00:00Z"), ZoneOffset.UTC)

  private val thisYear = clockOn(LocalDate.of(2026, 11, 7))

  private fun show(state: VoiceNoteUiState, clock: Clock = thisYear) = composeTestRule.setContent {
    AppTheme {
      VoiceNoteSection(state, callbacks, text(R.string.voice_note_organizer), clock = clock)
    }
  }

  private fun tag(tag: String) = composeTestRule.onNodeWithTag(tag)

  private fun waveform() = composeTestRule.waveform()

  /** The label is drawn in capitals by `SectionLabel`, so it is matched without the case. */
  private fun label() =
      composeTestRule.onNodeWithText(text(R.string.voice_note_label), ignoreCase = true)

  /** The date and the time of the note as the author line shows them, in the year of the note. */
  private val recordedAt = "${formatDate(note.createdAt.toLocalDate())}, 09:12"

  /**
   * Breaks if the owner no longer sees the label, the author line with the date and the time, the
   * duration, the play button and the trash.
   */
  @Test
  fun ownerSeesTheNoteWithTrash() {
    show(VoiceNoteUiState(note = note, canManage = true))
    label().assertIsDisplayed()
    tag(VoiceNoteTestTags.VOICE_NOTE_AUTHOR)
        .assertTextContains(text(R.string.voice_note_author_you, recordedAt))
    tag(VoiceNoteTestTags.VOICE_NOTE_DURATION).assertTextContains("0:14")
    tag(VoiceNoteTestTags.VOICE_NOTE_PLAY).assertIsDisplayed()
    tag(VoiceNoteTestTags.VOICE_NOTE_DELETE).assertIsDisplayed()
  }

  /** Breaks if a volunteer sees the trash, or the note is not credited to the default organizer. */
  @Test
  fun volunteerSeesTheNoteWithoutTrash() {
    show(VoiceNoteUiState(note = note, canManage = false))
    label().assertIsDisplayed()
    tag(VoiceNoteTestTags.VOICE_NOTE_AUTHOR)
        .assertTextContains(
            text(R.string.voice_note_author_other, text(R.string.voice_note_organizer), recordedAt)
        )
    tag(VoiceNoteTestTags.VOICE_NOTE_PLAY).assertIsDisplayed()
    tag(VoiceNoteTestTags.VOICE_NOTE_DELETE).assertDoesNotExist()
  }

  /** Breaks if the note is credited to the organizer even though its owner is somebody else. */
  @Test
  fun volunteerSeesTheNameOfTheOwner() {
    composeTestRule.setContent {
      AppTheme {
        VoiceNoteSection(
            VoiceNoteUiState(note = note),
            callbacks,
            "Alice",
            clock = thisYear,
        )
      }
    }
    tag(VoiceNoteTestTags.VOICE_NOTE_AUTHOR)
        .assertTextContains(text(R.string.voice_note_author_other, "Alice", recordedAt))
  }

  /** Breaks if the year of a note recorded in another year is not shown in the author line. */
  @Test
  fun authorLineShowsTheYearOfAnOlderNote() {
    show(VoiceNoteUiState(note = note, canManage = true), clockOn(LocalDate.of(2027, 1, 5)))
    tag(VoiceNoteTestTags.VOICE_NOTE_AUTHOR)
        .assertTextContains(
            text(
                R.string.voice_note_author_you,
                "${formatDateWithYear(note.createdAt.toLocalDate())}, 09:12",
            )
        )
  }

  /** Breaks if a note recorded today shows its date instead of "Today". */
  @Test
  fun authorLineSaysTodayForANoteOfToday() {
    show(VoiceNoteUiState(note = note, canManage = true), clockOn(LocalDate.of(2026, 10, 17)))
    tag(VoiceNoteTestTags.VOICE_NOTE_AUTHOR)
        .assertTextContains(
            text(R.string.voice_note_author_you, "${text(R.string.voice_note_today)}, 09:12")
        )
  }

  /**
   * Breaks if a volunteer sees the label, the empty state or a player for a task with no note: the
   * whole section must be hidden.
   */
  @Test
  fun volunteerSeesNothingWithoutNote() {
    show(VoiceNoteUiState())
    label().assertDoesNotExist()
    tag(VoiceNoteTestTags.VOICE_NOTE_EMPTY).assertDoesNotExist()
    tag(VoiceNoteTestTags.VOICE_NOTE_PLAY).assertDoesNotExist()
  }

  /** Breaks if the owner of a task without a note no longer sees the empty state and its texts. */
  @Test
  fun ownerSeesTheEmptyStateWithoutNote() {
    show(VoiceNoteUiState(canManage = true))
    label().assertIsDisplayed()
    tag(VoiceNoteTestTags.VOICE_NOTE_EMPTY).assertIsDisplayed()
    composeTestRule.onNodeWithText(text(R.string.voice_note_empty_title)).assertIsDisplayed()
    composeTestRule.onNodeWithText(text(R.string.voice_note_empty_body)).assertIsDisplayed()
  }

  /** Breaks if the empty state stays on screen next to an existing note. */
  @Test
  fun emptyStateIsHiddenWhenANoteExists() {
    show(VoiceNoteUiState(note = note, canManage = true))
    tag(VoiceNoteTestTags.VOICE_NOTE_EMPTY).assertDoesNotExist()
  }

  /** Breaks if tapping the play button does not call onTogglePlay exactly once. */
  @Test
  fun playTogglesThroughTheCallback() {
    show(VoiceNoteUiState(note = note, canManage = true))
    tag(VoiceNoteTestTags.VOICE_NOTE_PLAY).performClick()
    verify(exactly = 1) { onTogglePlay() }
    assertNoOtherCall()
  }

  /** Breaks if tapping the waveform of a task does not ask to move the note there. */
  @Test
  fun tappingTheWaveformAsksToMoveTheNoteThere() {
    show(VoiceNoteUiState(note = note))

    waveform().performTouchInput { click(center) }

    // The middle of a note of 14 s.
    verify(exactly = 1) { onSeek(Duration.ofSeconds(7)) }
    assertNoOtherCall()
  }

  /** Breaks if the button does not offer to stop the note while it plays. */
  @Test
  fun playButtonChangesWhilePlaying() {
    show(VoiceNoteUiState(note = note, player = PlayerState.Playing(note.audioUrl)))
    composeTestRule
        .onNodeWithContentDescription(text(R.string.voice_note_pause))
        .assertIsDisplayed()
  }

  /** Breaks if tapping the pause button of a playing note does not call onTogglePlay once. */
  @Test
  fun pauseTogglesThroughTheCallback() {
    show(VoiceNoteUiState(note = note, player = PlayerState.Playing(note.audioUrl)))
    composeTestRule.onNodeWithContentDescription(text(R.string.voice_note_pause)).performClick()
    verify(exactly = 1) { onTogglePlay() }
    assertNoOtherCall()
  }

  /** Breaks if the button does not offer to play the note when nothing plays. */
  @Test
  fun idlePlayButtonOffersToPlay() {
    show(VoiceNoteUiState(note = note))
    composeTestRule.onNodeWithContentDescription(text(R.string.voice_note_play)).assertIsDisplayed()
  }

  /** Breaks if the trash of the owner loses its localized content description. */
  @Test
  fun trashHasAContentDescription() {
    show(VoiceNoteUiState(note = note, canManage = true))
    composeTestRule
        .onNodeWithContentDescription(text(R.string.voice_note_delete))
        .assertIsDisplayed()
  }

  /** Breaks if the trash deletes right away instead of only asking to confirm. */
  @Test
  fun trashAsksToConfirm() {
    show(VoiceNoteUiState(note = note, canManage = true))
    tag(VoiceNoteTestTags.VOICE_NOTE_DELETE).performClick()
    verify(exactly = 1) { onDelete() }
    assertNoOtherCall()
  }

  /** Breaks if the dialog loses its texts or its two buttons. */
  @Test
  fun deleteDialogShowsItsTextsAndButtons() {
    show(VoiceNoteUiState(note = note, canManage = true, showDeleteConfirm = true))
    tag(VoiceNoteTestTags.CONFIRM_DELETE).assertIsDisplayed()
    composeTestRule.onNodeWithText(text(R.string.voice_note_delete_title)).assertIsDisplayed()
    composeTestRule.onNodeWithText(text(R.string.voice_note_delete_body)).assertIsDisplayed()
    tag(VoiceNoteTestTags.KEEP_BUTTON).assertIsDisplayed()
    tag(VoiceNoteTestTags.CONFIRM_DELETE_BUTTON).assertIsDisplayed()
  }

  /** Breaks if "Keep it" does not call onDismissDelete once, or also confirms the deletion. */
  @Test
  fun keepButtonDismissesTheDialog() {
    show(VoiceNoteUiState(note = note, canManage = true, showDeleteConfirm = true))
    tag(VoiceNoteTestTags.KEEP_BUTTON).performClick()
    verify(exactly = 1) { onDismissDelete() }
    assertNoOtherCall()
  }

  /** Breaks if "Delete" does not call onConfirmDelete once, or also dismisses the dialog. */
  @Test
  fun deleteButtonConfirmsTheDeletion() {
    show(VoiceNoteUiState(note = note, canManage = true, showDeleteConfirm = true))
    tag(VoiceNoteTestTags.CONFIRM_DELETE_BUTTON).performClick()
    verify(exactly = 1) { onConfirmDelete() }
    assertNoOtherCall()
  }

  /**
   * Breaks if leaving the dialog without choosing does not call onDismissDelete. The back button of
   * the device goes through the same `onDismissRequest` as a tap outside of the dialog.
   */
  @Test
  fun leavingTheDialogDismissesIt() {
    show(VoiceNoteUiState(note = note, canManage = true, showDeleteConfirm = true))
    tag(VoiceNoteTestTags.CONFIRM_DELETE).assertIsDisplayed()
    Espresso.pressBack()
    composeTestRule.waitForIdle()
    verify(exactly = 1) { onDismissDelete() }
    assertNoOtherCall()
  }

  private val waiting = PendingRecording.Waiting(Duration.ofSeconds(7))

  /** Breaks if the send dialog loses its texts, or its buttons call the wrong callback. */
  @Test
  fun sendDialogOffersCancelAndSend() {
    show(VoiceNoteUiState(canManage = true, pending = waiting))
    tag(VoiceNoteTestTags.CONFIRM_SEND).assertIsDisplayed()
    composeTestRule.onNodeWithText(text(R.string.voice_note_send_title)).assertIsDisplayed()
    composeTestRule.onNodeWithText(text(R.string.voice_note_send_body)).assertIsDisplayed()
    tag(VoiceNoteTestTags.CANCEL_SEND_BUTTON).performClick()
    verify(exactly = 1) { onCancelSend() }
    tag(VoiceNoteTestTags.CONFIRM_SEND_BUTTON).performClick()
    verify(exactly = 1) { onConfirmSend() }
    assertNoOtherCall()
  }

  /** Breaks if the send dialog opens without a recording to send. */
  @Test
  fun noSendDialogWithoutARecording() {
    show(VoiceNoteUiState(canManage = true))
    tag(VoiceNoteTestTags.CONFIRM_SEND).assertDoesNotExist()
  }

  /** Breaks if the send dialog stays open once the owner confirmed and the upload runs. */
  @Test
  fun noSendDialogWhileSending() {
    show(VoiceNoteUiState(canManage = true, pending = PendingRecording.Sending(waiting.duration)))
    tag(VoiceNoteTestTags.CONFIRM_SEND).assertDoesNotExist()
  }

  /** Breaks if the delete dialog is shown without being asked for. */
  @Test
  fun noDialogByDefault() {
    show(VoiceNoteUiState(note = note, canManage = true))
    tag(VoiceNoteTestTags.CONFIRM_DELETE).assertDoesNotExist()
  }

  /** Breaks if a volunteer can get the delete dialog, even if the state asks to confirm. */
  @Test
  fun volunteerNeverSeesTheDeleteDialog() {
    show(VoiceNoteUiState(note = note, canManage = false, showDeleteConfirm = true))
    tag(VoiceNoteTestTags.CONFIRM_DELETE).assertDoesNotExist()
  }

  /** Breaks if the section does not give the position of a playing note to its player. */
  @Test
  fun sectionGivesThePositionToThePlayer() {
    show(
        VoiceNoteUiState(
            note = note,
            player = PlayerState.Playing(note.audioUrl),
            position = Duration.ofSeconds(7),
        )
    )

    tag(VoiceNoteTestTags.VOICE_NOTE_DURATION).assertTextEquals("0:07")
    waveform().assert(hasProgress(0.5f))
  }

  /** Breaks if the section does not give the position of a paused note to its player. */
  @Test
  fun sectionGivesThePausedPositionToThePlayer() {
    show(
        VoiceNoteUiState(
            note = note,
            player = PlayerState.Paused(note.audioUrl),
            position = Duration.ofSeconds(7),
        )
    )

    tag(VoiceNoteTestTags.VOICE_NOTE_DURATION).assertTextEquals("0:07")
    waveform().assert(hasProgress(0.5f))
  }

  /** Breaks if a stopped note still shows a part played, or not its whole length. */
  @Test
  fun stoppedNoteShowsNothingPlayed() {
    show(VoiceNoteUiState(note = note, position = Duration.ofSeconds(7)))

    tag(VoiceNoteTestTags.VOICE_NOTE_DURATION).assertTextEquals("0:14")
    waveform().assert(hasProgress(0f))
  }

  /** Breaks if the section does not give the bars of the note to its player, which is then flat. */
  @Test
  fun playerDrawsTheBarsOfTheNote() {
    composeTestRule.setContent {
      AppTheme {
        Column {
          listOf(List(40) { 1f }, emptyList()).forEach { bars ->
            VoiceNoteSection(
                VoiceNoteUiState(note = note.copy(waveform = bars)),
                callbacks,
                text(R.string.voice_note_organizer),
                clock = thisYear,
            )
          }
        }
      }
    }

    val (loud, flat) =
        composeTestRule
            .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
            .let { listOf(it[0], it[1]) }
            .map { it.captureToImage().toPixelMap() }
    // The corner of the flat waveform shows the card: everything else is drawn by the bars.
    val card = flat[0, 0]
    assertTrue(drawnPixels(loud, card) > drawnPixels(flat, card))
  }

  // The same check, with 40 loud bars next to a note without bars, is in
  // ChatMessageRowRobolectricTest (test): the two test source sets cannot share it.
  /** How many pixels of [pixels] are not the [card] behind the waveform. */
  private fun drawnPixels(pixels: PixelMap, card: Color) =
      (0 until pixels.width).sumOf { x -> (0 until pixels.height).count { pixels[x, it] != card } }

  /**
   * Breaks if the owner of a task with no note gets a dialog to delete a note that is not there.
   */
  @Test
  fun ownerWithoutNoteNeverSeesTheDeleteDialog() {
    show(VoiceNoteUiState(canManage = true, showDeleteConfirm = true))
    tag(VoiceNoteTestTags.VOICE_NOTE_EMPTY).assertIsDisplayed()
    tag(VoiceNoteTestTags.CONFIRM_DELETE).assertDoesNotExist()
  }
}
