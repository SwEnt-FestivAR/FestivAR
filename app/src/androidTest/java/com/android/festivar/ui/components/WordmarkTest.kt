// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.android.festivar.R
import com.android.festivar.ui.hasPixelNear
import com.android.festivar.ui.isNear
import com.android.festivar.ui.theme.AppTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WordmarkTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val wordmarkTag = "wordmark"

  /** Breaks if the wordmark is read in two pieces, or loses its name, for a screen reader. */
  @Test
  fun wordmark_isAnnouncedAsTheAppName() {
    composeTestRule.setContent {
      AppTheme(darkTheme = false) {
        Surface(color = MaterialTheme.colorScheme.surface) {
          Wordmark(Modifier.testTag(wordmarkTag))
        }
      }
    }

    val appName =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.app_name)
    composeTestRule.onNodeWithTag(wordmarkTag).assertContentDescriptionEquals(appName)
    composeTestRule.onAllNodesWithText("Festiv").assertCountEquals(0)
    composeTestRule.onAllNodesWithText("AR").assertCountEquals(0)
  }

  /**
   * Draws the wordmark in the given theme and checks the box of "AR" against the theme colours it
   * reads inside the content.
   */
  private fun checkArBox(darkTheme: Boolean) {
    var primary = Color.Unspecified
    var onPrimary = Color.Unspecified
    composeTestRule.setContent {
      AppTheme(darkTheme = darkTheme) {
        primary = MaterialTheme.colorScheme.primary
        onPrimary = MaterialTheme.colorScheme.onPrimary
        CompositionLocalProvider(LocalDensity provides Density(1f)) {
          Surface(color = MaterialTheme.colorScheme.surface) { Box { Wordmark() } }
        }
      }
    }

    val pixels =
        composeTestRule
            .onNodeWithTag(WordmarkTestTags.AR_BOX, useUnmergedTree = true)
            .captureToImage()
            .toPixelMap()

    // Just inside the left edge, at mid-height: the padding, so the box colour and no letter
    assertTrue(pixels[2, pixels.height / 2].isNear(primary))
    // Letters only, in the rows without the antialiased corners (7px radius), which blend into the
    // surface
    assertTrue(pixels.hasPixelNear(onPrimary, rows = 7 until pixels.height - 7))
  }

  /**
   * Breaks if 'AR' is not drawn in onPrimary on a primary box, which puts lime letters straight on
   * the light surface.
   */
  @Test fun arBox_isPrimaryWithOnPrimaryLetters_inLight() = checkArBox(darkTheme = false)

  /**
   * Breaks if 'AR' is not drawn in onPrimary on a primary box, which puts ink letters straight on
   * the dark surface.
   */
  @Test fun arBox_isPrimaryWithOnPrimaryLetters_inDark() = checkArBox(darkTheme = true)
}
