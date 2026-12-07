// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.tasks

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.ui.isNear
import com.android.festivar.ui.theme.AppTheme
import com.android.festivar.ui.theme.onPinContainer
import com.android.festivar.ui.theme.pinDoneContainerDark
import com.android.festivar.ui.theme.pinDoneContainerLight
import com.android.festivar.ui.theme.pinTakenContainerDark
import com.android.festivar.ui.theme.pinTakenContainerLight
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PennantIconTest {

  @get:Rule val composeTestRule = createComposeRule()

  /**
   * Draws a 96dp pin of each kind in two rows of two at density 1, so a dp is a pixel. The chip
   * fills its box and the mark is its centred two thirds: (48, 6) is above the mark, (40, 45) is on
   * the pole of the pennant and (54, 48) on the long arm of the check.
   */
  private fun checkPins(darkTheme: Boolean) {
    var primary = Color.Unspecified
    var onPrimary = Color.Unspecified
    var surface = Color.Unspecified
    composeTestRule.setContent {
      AppTheme(darkTheme = darkTheme) {
        primary = MaterialTheme.colorScheme.primary
        onPrimary = MaterialTheme.colorScheme.onPrimary
        surface = MaterialTheme.colorScheme.surface
        CompositionLocalProvider(LocalDensity provides Density(1f)) {
          Surface(color = MaterialTheme.colorScheme.surface) {
            Column {
              Row {
                Box(Modifier.testTag("mine")) { PennantIcon(kind = PinKind.MINE, size = 96.dp) }
                Box(Modifier.testTag("structure")) {
                  PennantIcon(kind = PinKind.STRUCTURE, size = 96.dp)
                }
              }
              Row {
                Box(Modifier.testTag("taken")) { PennantIcon(kind = PinKind.TAKEN, size = 96.dp) }
                Box(Modifier.testTag("done")) { PennantIcon(kind = PinKind.DONE, size = 96.dp) }
              }
            }
          }
        }
      }
    }
    val takenChip = if (darkTheme) pinTakenContainerDark else pinTakenContainerLight
    val doneChip = if (darkTheme) pinDoneContainerDark else pinDoneContainerLight

    fun pixels(tag: String) = composeTestRule.onNodeWithTag(tag).captureToImage().toPixelMap()
    val mine = pixels("mine")
    val structure = pixels("structure")
    val taken = pixels("taken")
    val done = pixels("done")

    assertTrue(mine[48, 6].isNear(primary))
    assertTrue(mine[40, 45].isNear(onPrimary))
    assertTrue(structure[48, 6].isNear(surface))
    assertTrue(taken[48, 6].isNear(takenChip))
    assertTrue(taken[40, 45].isNear(onPinContainer))
    assertTrue(done[48, 6].isNear(doneChip))
    assertTrue(done[54, 48].isNear(onPinContainer))
    assertTrue(done[40, 45].isNear(doneChip))
  }

  /**
   * Breaks if the mine, taken or done pin loses its chip or the colour of its mark, if the done pin
   * draws the pennant instead of the check, or if the open pin gets a chip: bare, the three
   * pennants are near-black marks nobody can tell apart.
   */
  @Test fun pins_areDrawnOnTheirChips_inLight() = checkPins(darkTheme = false)

  /**
   * Breaks if a chip or its mark takes the light theme's colour in the dark theme, such as the
   * light amber for a taken pin or a mark in onSurface, off-white on a bright chip.
   */
  @Test fun pins_areDrawnOnTheirChips_inDark() = checkPins(darkTheme = true)
}
