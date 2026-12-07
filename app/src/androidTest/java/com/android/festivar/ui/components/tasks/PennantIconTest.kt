// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.tasks

import androidx.compose.foundation.layout.Box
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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PennantIconTest {

  @get:Rule val composeTestRule = createComposeRule()

  /**
   * Draws a 96dp "mine" pin and a 96dp structure pin side by side at density 1, so a dp is a pixel.
   * The chip fills its box and the glyph is its centred two thirds (pole at x 40, y 45), so (48, 6)
   * is above the glyph.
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
            Row {
              Box(Modifier.testTag("mine")) { PennantIcon(kind = PinKind.MINE, size = 96.dp) }
              Box(Modifier.testTag("structure")) {
                PennantIcon(kind = PinKind.STRUCTURE, size = 96.dp)
              }
            }
          }
        }
      }
    }

    val mine = composeTestRule.onNodeWithTag("mine").captureToImage().toPixelMap()
    val structure = composeTestRule.onNodeWithTag("structure").captureToImage().toPixelMap()

    assertTrue(mine[48, 6].isNear(primary))
    assertTrue(mine[40, 45].isNear(onPrimary))
    assertTrue(structure[48, 6].isNear(surface))
  }

  /**
   * Breaks if the 'mine' pin loses its primary chip or its onPrimary pennant: in the light theme a
   * bare primary pennant is the same ink as an open task's pin.
   */
  @Test fun minePin_isOnPrimaryOnAPrimaryChip_inLight() = checkPins(darkTheme = false)

  /**
   * Breaks if the 'mine' pin loses its primary chip or its onPrimary pennant, or if another pin
   * gets a chip: in the dark theme the pennant would sit straight on the surface.
   */
  @Test fun minePin_isOnPrimaryOnAPrimaryChip_inDark() = checkPins(darkTheme = true)
}
