// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.voicenote

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * How the waveform is drawn, at a density of 1 so that a dp is a pixel: the bar number i starts at
 * x = i * [STEP]. The sizes are read from [BAR_WIDTH], [BAR_GAP] and [MAX_BAR_HEIGHT], so that a
 * change of the look does not break the tests.
 */
@RunWith(AndroidJUnit4::class)
class VoiceWaveformTest {
  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var pixels: PixelMap

  /** The colour of the bars already played, and of the bars still to play. */
  private var played = Color.Unspecified
  private var remaining = Color.Unspecified

  /**
   * Draws [bars], [progress] of them played, on a white background in a waveform [width] pixels
   * wide, and captures it. The thumb is drawn if [showThumb], held if [isPressed].
   */
  private fun draw(
      bars: List<Float>,
      width: Int,
      progress: Float = 0f,
      showThumb: Boolean = false,
      isPressed: Boolean = false,
  ) {
    composeTestRule.setContent {
      CompositionLocalProvider(LocalDensity provides Density(1f)) {
        AppTheme {
          played = MaterialTheme.colorScheme.onSurface
          remaining = MaterialTheme.colorScheme.onSurfaceVariant
          Box(Modifier.background(Color.White)) {
            VoiceWaveform(
                bars,
                Modifier.width(width.dp).testTag(WAVEFORM),
                progress,
                showThumb = showThumb,
                isPressed = isPressed,
            )
          }
        }
      }
    }
    pixels = composeTestRule.onNodeWithTag(WAVEFORM).captureToImage().toPixelMap()
  }

  private fun isDrawn(x: Int, y: Int) = pixels[x, y] != Color.White

  /** The colour of the bar number [bar], read in its middle. */
  private fun colourOf(bar: Int) = pixels[middleOf(bar), pixels.height / 2]

  /** How many pixels high the bar number [bar] is, measured in its middle column. */
  private fun heightOf(bar: Int) = (0 until pixels.height).count { isDrawn(middleOf(bar), it) }

  /** The middle column of the bar number [bar]. */
  private fun middleOf(bar: Int) = bar * STEP + BAR_PX / 2

  /** How many bars are drawn: every bar, even a silent one, crosses the middle line. */
  private fun drawnBars() =
      (0 until pixels.width).count { it % STEP == BAR_PX / 2 && isDrawn(it, pixels.height / 2) }

  /** Breaks if the bars of the note are not drawn, each with its own height. */
  @Test
  fun noteWithBarsIsDrawnWithItsBars() {
    // Room for exactly 40 bars: loud and silent in turn.
    draw(List(40) { if (it % 2 == 0) 1f else 0f }, width = widthFor(40))

    assertTrue(heightOf(0) >= FULL_HEIGHT)
    assertTrue(heightOf(1) <= DOT_HEIGHT)
    assertTrue(heightOf(38) >= FULL_HEIGHT)
    assertTrue(heightOf(39) <= DOT_HEIGHT)
  }

  /** Breaks if a note without bars is not drawn as a flat line of dots. */
  @Test
  fun noteWithoutBarsIsFlat() {
    draw(emptyList(), width = widthFor(40))

    assertEquals(40, drawnBars())
    (0 until 40).forEach { assertTrue(heightOf(it) <= DOT_HEIGHT) }
  }

  /** Breaks if a narrow waveform does not group the bars to fit, keeping the loudest one. */
  @Test
  fun narrowWaveformGroupsTheBars() {
    // Room for 10 bars, so the last one sums up the last 4 bars of the note.
    draw(List(40) { if (it == 39) 1f else 0f }, width = widthFor(10))

    assertEquals(10, drawnBars())
    assertTrue(heightOf(9) >= FULL_HEIGHT)
    (0 until 9).forEach { assertTrue(heightOf(it) <= DOT_HEIGHT) }
  }

  /** Breaks if a wide waveform leaves empty room on the right instead of filling its width. */
  @Test
  fun wideWaveformFillsItsWidth() {
    // Room for 50 bars, so the bars of the note are repeated up to the last one.
    draw(List(40) { if (it == 39) 1f else 0f }, width = widthFor(50))

    assertEquals(50, drawnBars())
    assertTrue(heightOf(49) >= FULL_HEIGHT)
  }

  /** Breaks if bars are drawn as played before anything of the note was played. */
  @Test
  fun nothingPlayedDrawsNoBarAsPlayed() {
    draw(LOUD_BARS, width = widthFor(40))

    (0 until 40).forEach { assertEquals(remaining, colourOf(it)) }
  }

  /**
   * Breaks if the bars played are not darker, if the limit is not at the position, or if a hidden
   * thumb is drawn.
   */
  @Test
  fun halfPlayedWithoutThumbDrawsTheFirstHalfDarker() {
    draw(LOUD_BARS, width = widthFor(40), progress = 0.5f)

    assertTrue(played.luminance() < remaining.luminance())
    (0 until 20).forEach { assertEquals(played, colourOf(it)) }
    (20 until 40).forEach { assertEquals(remaining, colourOf(it)) }
    assertFalse(isThumb(MIDDLE))
  }

  /** Breaks if the last bars stay light when the whole note was played. */
  @Test
  fun fullyPlayedDrawsEveryBarAsPlayed() {
    draw(LOUD_BARS, width = widthFor(40), progress = 1f)

    (0 until 40).forEach { assertEquals(played, colourOf(it)) }
  }

  /** Whether the pixel at ([x], the middle line) is the blue of the thumb. */
  private fun isThumb(x: Int) = pixels[x, pixels.height / 2].let { it.blue > 0.8f && it.red < 0.5f }

  /** Breaks if the thumb is not drawn where the note is, or is already big while not held. */
  @Test
  fun shownThumbIsDrawnSmallAtTheProgress() {
    draw(emptyList(), width = widthFor(40), progress = 0.5f, showThumb = true)

    assertTrue(isThumb(MIDDLE))
    assertFalse(isThumb(10))
    assertFalse(isThumb(widthFor(40) - 10))
    assertFalse(isThumb(JUST_OUTSIDE_THE_THUMB))
  }

  /** Breaks if accessibility services cannot read how much of the note was played. */
  @Test
  fun progressIsGivenToAccessibilityServices() {
    draw(LOUD_BARS, width = widthFor(40), progress = 0.5f)

    composeTestRule.onNodeWithTag(WAVEFORM).assert(hasProgress(0.5f))
  }

  /** Breaks if the thumb does not grow while it is held. */
  @Test
  fun heldThumbIsBigger() {
    draw(emptyList(), width = widthFor(40), progress = 0.5f, showThumb = true, isPressed = true)

    // Outside the thumb when it is not held, but inside it once it is held.
    assertTrue(JUST_OUTSIDE_THE_THUMB - MIDDLE < PRESSED_THUMB_RADIUS.value)
    assertTrue(isThumb(JUST_OUTSIDE_THE_THUMB))
  }

  private companion object {
    const val WAVEFORM = "waveform"
    /** 40 loud bars, so that the colour of every bar can be read in its middle. */
    val LOUD_BARS = List(40) { 1f }
    /** The width of a bar, in pixels. */
    val BAR_PX = BAR_WIDTH.value.toInt()
    /** The room of a bar: the bar and the gap after it. */
    val STEP = (BAR_WIDTH + BAR_GAP).value.toInt()
    /**
     * A loud bar is as high as the waveform; one pixel is left for the antialiasing of its ends.
     */
    val FULL_HEIGHT = MAX_BAR_HEIGHT.value.toInt() - 1
    /** A silent bar is a dot as high as a bar is wide; two pixels are left for the antialiasing. */
    val DOT_HEIGHT = BAR_PX + 2

    /** The width that holds exactly [bars] bars: the last bar has no gap after it. */
    fun widthFor(bars: Int) = bars * STEP - BAR_GAP.value.toInt()

    /** The middle column of a waveform of 40 bars, where the thumb is at half of the note. */
    val MIDDLE = widthFor(40) / 2
    /** The first column right of the middle that a thumb not held does not cover. */
    val JUST_OUTSIDE_THE_THUMB = MIDDLE + THUMB_RADIUS.value.toInt() + 1
  }
}
