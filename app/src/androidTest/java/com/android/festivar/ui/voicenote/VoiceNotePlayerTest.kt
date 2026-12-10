// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.voicenote

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.percentOffset
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.R
import com.android.festivar.ui.theme.AppTheme
import com.android.festivar.ui.theme.voiceNoteThumb
import io.mockk.confirmVerified
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The layout of the player against the "Voice note row" of the design in Figma. */
@RunWith(AndroidJUnit4::class)
class VoiceNotePlayerTest {
  @get:Rule val composeTestRule = createComposeRule()

  // JUnit creates a new instance of the class for every test, so these mocks start every test
  // without any call
  private val onTogglePlay = mockk<() -> Unit>(relaxed = true)
  private val onDelete = mockk<() -> Unit>(relaxed = true)
  private val onSeek = mockk<(Duration) -> Unit>(relaxed = true)

  private fun text(id: Int) =
      ApplicationProvider.getApplicationContext<android.content.Context>().getString(id)

  @Composable
  private fun PlayerCard(
      cardTag: String,
      isPlaying: Boolean = false,
      position: Duration? = null,
      enabled: Boolean = true,
      trailing: (@Composable () -> Unit)? = null,
  ) {
    Box(Modifier.width(372.dp).testTag(cardTag)) {
      VoiceNotePlayer(
          Duration.ofSeconds(14),
          isPlaying = isPlaying,
          onTogglePlay = onTogglePlay,
          modifier = Modifier.fillMaxWidth(),
          enabled = enabled,
          position = position,
          onSeek = onSeek,
          trailing = trailing,
      )
    }
  }

  private fun show(
      isPlaying: Boolean = false,
      position: Duration? = null,
      enabled: Boolean = true,
      trailing: (@Composable () -> Unit)? = null,
  ) = composeTestRule.setContent {
    AppTheme {
      PlayerCard(
          CARD,
          isPlaying = isPlaying,
          position = position,
          enabled = enabled,
          trailing = trailing,
      )
    }
  }

  /** The time the card asked to move to: the argument of its only call to onSeek. */
  private fun seekedTo(): Duration {
    val position = slot<Duration>()
    verify(exactly = 1) { onSeek(capture(position)) }
    return position.captured
  }

  private fun waveform() = composeTestRule.waveform()

  private fun tag(tag: String) = composeTestRule.onNodeWithTag(tag)

  /**
   * Breaks if the play button or the duration is drawn outside the card, or the play button is not
   * left of the duration.
   */
  @Test
  fun playButtonAndDurationAreInsideTheCard() {
    show()

    val card = tag(CARD).getBoundsInRoot()
    val play = tag(VoiceNoteTestTags.VOICE_NOTE_PLAY).getBoundsInRoot()
    val duration = tag(VoiceNoteTestTags.VOICE_NOTE_DURATION).getBoundsInRoot()
    assertTrue(play.left >= card.left && play.right <= duration.left)
    assertTrue(duration.right <= card.right)
  }

  /** Breaks if the action of the owner is outside the card or not after the duration. */
  @Test
  fun trailingActionIsInsideTheCardAfterTheDuration() {
    show(trailing = { Box(Modifier.size(40.dp).testTag(TRAILING)) })

    val card = tag(CARD).getBoundsInRoot()
    val trailing = tag(TRAILING).getBoundsInRoot()
    val duration = tag(VoiceNoteTestTags.VOICE_NOTE_DURATION).getBoundsInRoot()
    assertTrue(trailing.left >= duration.right)
    assertTrue(trailing.right <= card.right)
  }

  /** Breaks if the card keeps the wide right padding when it has an action of the owner. */
  @Test
  fun cardIsTighterOnTheRightWhenThereIsAnAction() {
    composeTestRule.setContent {
      AppTheme {
        Column {
          PlayerCard(CARD)
          PlayerCard(CARD_WITH_ACTION) { Box(Modifier.size(40.dp).testTag(TRAILING)) }
        }
      }
    }

    val plain = tag(CARD).getBoundsInRoot()
    val duration =
        composeTestRule
            .onAllNodesWithTag(VoiceNoteTestTags.VOICE_NOTE_DURATION)[0]
            .getBoundsInRoot()
    val withAction = tag(CARD_WITH_ACTION).getBoundsInRoot()
    val trailing = tag(TRAILING).getBoundsInRoot()
    assertTrue(withAction.right - trailing.right < plain.right - duration.right)
  }

  /** Breaks if a player with nothing to play still lets the button be pressed. */
  @Test
  fun playButtonIsDisabledWhenThePlayerIsNotEnabled() {
    composeTestRule.setContent {
      AppTheme { VoiceNotePlayer(Duration.ofSeconds(7), false, {}, enabled = false) }
    }
    tag(VoiceNoteTestTags.VOICE_NOTE_PLAY).assertIsNotEnabled()
  }

  /** Breaks if tapping the play button does not call onTogglePlay exactly once. */
  @Test
  fun playButtonCallsOnTogglePlay() {
    show()
    tag(VoiceNoteTestTags.VOICE_NOTE_PLAY).performClick()
    verify(exactly = 1) { onTogglePlay() }
    confirmVerified(onTogglePlay)
  }

  /** Breaks if tapping the pause button of a playing note does not call onTogglePlay once. */
  @Test
  fun pauseButtonCallsOnTogglePlay() {
    show(isPlaying = true)
    tag(VoiceNoteTestTags.VOICE_NOTE_PLAY).performClick()
    verify(exactly = 1) { onTogglePlay() }
    confirmVerified(onTogglePlay)
  }

  /** Breaks if the button does not offer to play the note when nothing plays. */
  @Test
  fun idleButtonOffersToPlay() {
    show()
    composeTestRule.onNodeWithContentDescription(text(R.string.voice_note_play)).assertIsDisplayed()
  }

  /** Breaks if the button does not offer to pause the note while it plays. */
  @Test
  fun playingButtonOffersToPause() {
    show(isPlaying = true)
    composeTestRule
        .onNodeWithContentDescription(text(R.string.voice_note_pause))
        .assertIsDisplayed()
  }

  /** Breaks if tapping the trash does not call its onClick exactly once. */
  @Test
  fun deleteButtonCallsOnClick() {
    composeTestRule.setContent { AppTheme { VoiceNoteDeleteButton(onClick = onDelete) } }
    tag(VoiceNoteTestTags.VOICE_NOTE_DELETE).performClick()
    verify(exactly = 1) { onDelete() }
    confirmVerified(onDelete)
  }

  /** Breaks if the trash loses its localized content description. */
  @Test
  fun deleteButtonHasAContentDescription() {
    composeTestRule.setContent { AppTheme { VoiceNoteDeleteButton(onClick = onDelete) } }
    composeTestRule
        .onNodeWithContentDescription(text(R.string.voice_note_delete))
        .assertIsDisplayed()
  }

  /** Breaks if a note that is not played shows another time than its whole length. */
  @Test
  fun idleNoteShowsItsDuration() {
    show()

    tag(VoiceNoteTestTags.VOICE_NOTE_DURATION).assertTextEquals("0:14")
    waveform().assert(hasProgress(0f))
  }

  /** Breaks if a playing note does not show the time elapsed and the part played. */
  @Test
  fun playingNoteShowsTheTimeElapsed() {
    show(isPlaying = true, position = Duration.ofSeconds(7))

    tag(VoiceNoteTestTags.VOICE_NOTE_DURATION).assertTextEquals("0:07")
    waveform().assert(hasProgress(0.5f))
  }

  /** Breaks if a paused note goes back to its whole length instead of where it was paused. */
  @Test
  fun pausedNoteShowsTheTimeElapsed() {
    show(isPlaying = false, position = Duration.ofSeconds(7))

    tag(VoiceNoteTestTags.VOICE_NOTE_DURATION).assertTextEquals("0:07")
    waveform().assert(hasProgress(0.5f))
  }

  /** Breaks if the end of the note does not show the whole note as played. */
  @Test
  fun endOfTheNoteShowsTheWholeNotePlayed() {
    show(isPlaying = true, position = Duration.ofSeconds(14))

    tag(VoiceNoteTestTags.VOICE_NOTE_DURATION).assertTextEquals("0:14")
    waveform().assert(hasProgress(1f))
  }

  /**
   * Breaks if a tap at the start, middle or end of the waveform does not move the note there, or
   * pauses a note that plays.
   */
  @Test
  fun tapsAtTheStartMiddleAndEndMoveThePlayingNoteThereWithoutPausingIt() {
    show(isPlaying = true)
    val positions = mutableListOf<Duration>()

    waveform().performTouchInput { click(centerLeft) }
    waveform().performTouchInput { click(center) }
    waveform().performTouchInput { click(centerRight) }

    verify(exactly = 3) { onSeek(capture(positions)) }
    assertEquals(Duration.ZERO, positions[0])
    assertEquals(Duration.ofSeconds(7), positions[1])
    // The last pixel is a little before the very end of the note.
    assertTrue(positions[2] >= Duration.ofMillis(13_900))
    verify(exactly = 0) { onTogglePlay() }
  }

  /**
   * Breaks if a finger held still on the waveform, as when holding a chat message to delete it,
   * moves the note once it is lifted.
   */
  @Test
  fun longPressOnTheWaveformDoesNotMoveTheNote() {
    show(isPlaying = true)

    waveform().performTouchInput { longClick(center) }

    verify(exactly = 0) { onSeek(any()) }
    verify(exactly = 0) { onTogglePlay() }
  }

  /**
   * Breaks if dragging pauses the playing note, does not show the new position at once, moves the
   * note before the finger is lifted, or keeps showing the dragged position once it is lifted.
   */
  @Test
  fun dragKeepsTheNotePlayingShowsThePositionAtOnceThenMovesTheNoteOnRelease() {
    show(isPlaying = true, position = Duration.ZERO)

    waveform().performTouchInput {
      down(centerLeft)
      moveTo(center)
    }
    tag(VoiceNoteTestTags.VOICE_NOTE_DURATION).assertTextEquals("0:07")
    waveform().assert(hasProgress(0.5f))
    verify(exactly = 0) { onTogglePlay() }
    verify(exactly = 0) { onSeek(any()) }
    waveform().performTouchInput { up() }

    assertEquals(Duration.ofSeconds(7), seekedTo())
    // The card does not move the note itself: it shows the position it is given again.
    tag(VoiceNoteTestTags.VOICE_NOTE_DURATION).assertTextEquals("0:00")
  }

  /**
   * Breaks if the time does not follow the finger all along the drag, if dragging a note that is
   * not playing starts or pauses it, or if the note is not moved where the finger is lifted.
   */
  @Test
  fun dragOnAStoppedNoteFollowsTheFingerThenMovesTheNoteWhereItIsLifted() {
    show()

    waveform().performTouchInput {
      down(centerLeft)
      moveTo(center)
      // A second move, after the drag has started, so that the finger is followed while it slides.
      moveTo(percentOffset(0.75f, 0.5f))
    }
    tag(VoiceNoteTestTags.VOICE_NOTE_DURATION).assertTextEquals("0:10")
    waveform().performTouchInput { up() }

    verify(exactly = 0) { onTogglePlay() }
    // 3/4 of a note of 14 s, give or take a pixel.
    val movedTo = seekedTo().toMillis()
    assertTrue(movedTo in 10_400..10_600)
  }

  /**
   * Breaks if scrolling the page from the waveform moves the note, or leaves the time on the place
   * the finger touched.
   */
  @Test
  fun scrollingThePageFromTheWaveformDoesNotMoveTheNote() {
    composeTestRule.setContent {
      AppTheme {
        Column(Modifier.height(200.dp).verticalScroll(rememberScrollState())) {
          PlayerCard(CARD, isPlaying = true)
          Spacer(Modifier.height(1000.dp))
        }
      }
    }

    waveform().performTouchInput { swipeUp(startY = centerY, endY = centerY - 300f) }

    verify(exactly = 0) { onSeek(any()) }
    verify(exactly = 0) { onTogglePlay() }
    tag(VoiceNoteTestTags.VOICE_NOTE_DURATION).assertTextEquals("0:14")
  }

  /** Breaks if a card that has nothing to play draws the blue circle. */
  @Test
  fun disabledCardHidesTheThumb() {
    var enabled by mutableStateOf(true)
    composeTestRule.setContent { AppTheme { PlayerCard(CARD, enabled = enabled) } }
    // A note not played yet has its circle at the very start of the waveform.
    fun startPixel() = waveform().captureToImage().toPixelMap().let { it[1, it.height / 2] }

    // The circle is seen first, so that the test reads the right pixel and can fail.
    assertEquals(voiceNoteThumb, startPixel())

    enabled = false

    assertNotEquals(voiceNoteThumb, startPixel())
  }

  /** Breaks if a card that has nothing to play can be moved in. */
  @Test
  fun disabledCardCannotBeMovedIn() {
    show(enabled = false)

    waveform().performTouchInput {
      click(center)
      swipeRight()
    }

    verify(exactly = 0) { onSeek(any()) }
    waveform().assert(hasProgress(0f))
  }

  /**
   * Breaks if a player that reads the file a bit past the recorded duration shows a time after the
   * end of the note.
   */
  @Test
  fun positionPastTheEndStaysAtTheEndOfTheNote() {
    show(isPlaying = true, position = Duration.ofSeconds(15))

    tag(VoiceNoteTestTags.VOICE_NOTE_DURATION).assertTextEquals("0:14")
    waveform().assert(hasProgress(1f))
  }

  /**
   * Breaks if the waveform grows or shrinks while the time counts, because the digits of the time
   * are not all as wide (a 1 is narrower than a 0).
   */
  @Test
  fun waveformKeepsItsWidthWhileTheTimeCounts() {
    var position by mutableStateOf(Duration.ZERO)
    composeTestRule.setContent {
      AppTheme { PlayerCard(CARD, isPlaying = true, position = position) }
    }
    val width = waveform().getBoundsInRoot().let { it.right - it.left }.value

    position = Duration.ofSeconds(11)

    tag(VoiceNoteTestTags.VOICE_NOTE_DURATION).assertTextEquals("0:11")
    assertEquals(width, waveform().getBoundsInRoot().let { it.right - it.left }.value, 0f)
  }

  private companion object {
    const val CARD = "card"
    const val CARD_WITH_ACTION = "cardWithAction"
    const val TRAILING = "trailing"
  }
}
