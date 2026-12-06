// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PriorityColorsTest {
  private companion object {
    // The minimum contrast of normal text for WCAG AA.
    const val MIN_CONTRAST = 4.5f
  }

  /** Each light priority pill as its name, background and text. */
  private val lightPills =
      listOf(
          Triple("low", priorityLowContainerLight, onPriorityLowContainerLight),
          Triple("medium", priorityMediumContainerLight, onPriorityMediumContainerLight),
          Triple("high", priorityHighContainerLight, onPriorityHighContainerLight),
          Triple("urgent", priorityUrgentContainerLight, onPriorityUrgentContainerLight),
      )

  /** Each dark priority pill as its name, background and text. */
  private val darkPills =
      listOf(
          Triple("low", priorityLowContainerDark, onPriorityLowContainerDark),
          Triple("medium", priorityMediumContainerDark, onPriorityMediumContainerDark),
          Triple("high", priorityHighContainerDark, onPriorityHighContainerDark),
          Triple("urgent", priorityUrgentContainerDark, onPriorityUrgentContainerDark),
      )

  /** The WCAG contrast ratio between [a] and [b], from 1 to 21. */
  private fun contrast(a: Color, b: Color): Float {
    val lighter = maxOf(a.luminance(), b.luminance())
    val darker = minOf(a.luminance(), b.luminance())
    return (lighter + 0.05f) / (darker + 0.05f)
  }

  private fun assertReadable(pills: List<Triple<String, Color, Color>>) =
      pills.forEach { (name, container, content) ->
        val ratio = contrast(container, content)
        assertTrue("$name: contrast $ratio is under $MIN_CONTRAST", ratio >= MIN_CONTRAST)
      }

  /** Breaks if the text of a light priority pill gets under 4.5:1 contrast on its background. */
  @Test
  fun lightPills_haveReadableText() = assertReadable(lightPills)

  /** Breaks if the text of a dark priority pill gets under 4.5:1 contrast on its background. */
  @Test
  fun darkPills_haveReadableText() = assertReadable(darkPills)

  /** Breaks if two priorities share the same pill background, light or dark. */
  @Test
  fun pills_haveDistinctBackgrounds() {
    assertEquals(4, lightPills.map { it.second }.distinct().size)
    assertEquals(4, darkPills.map { it.second }.distinct().size)
  }
}
