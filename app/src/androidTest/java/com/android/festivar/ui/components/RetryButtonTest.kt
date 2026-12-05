// Co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
package com.android.festivar.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.android.festivar.R
import com.android.festivar.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RetryButtonTest {
  @get:Rule val composeTestRule = createComposeRule()

  /**
   * Breaks if the button loses its tag or its "Retry" text, or if a tap does not call onClick
   * exactly once.
   */
  @Test
  fun showsRetryAndATapCallsOnClickOnce() {
    var clicks = 0
    composeTestRule.setContent { AppTheme { RetryButton(onClick = { clicks++ }) } }

    composeTestRule
        .onNodeWithTag(RetryButtonTestTags.BUTTON)
        .assertIsDisplayed()
        .assertTextEquals(
            InstrumentationRegistry.getInstrumentation()
                .targetContext
                .getString(R.string.action_retry)
        )
        .performClick()

    assertEquals(1, clicks)
  }

  private fun buttonIn(boxTag: String): SemanticsNodeInteraction =
      composeTestRule.onNode(
          hasTestTag(RetryButtonTestTags.BUTTON) and hasAnyAncestor(hasTestTag(boxTag))
      )

  /**
   * Breaks if the compact RetryButton is not lower and narrower than the default one, loses its
   * "Retry" text, or does not call its own onClick once.
   */
  @Test
  fun compactIsSmallerThanDefaultAndStillRetriesOnce() {
    var defaultClicks = 0
    var compactClicks = 0
    composeTestRule.setContent {
      AppTheme {
        Box(Modifier.testTag("defaultBox")) { RetryButton(onClick = { defaultClicks++ }) }
        Box(Modifier.testTag("compactBox")) {
          RetryButton(onClick = { compactClicks++ }, compact = true)
        }
      }
    }

    val default = buttonIn("defaultBox").getUnclippedBoundsInRoot()
    val compact = buttonIn("compactBox").getUnclippedBoundsInRoot()
    assertTrue("compact ${compact.height} vs ${default.height}", compact.height < default.height)
    assertTrue("compact ${compact.width} vs ${default.width}", compact.width < default.width)

    buttonIn("compactBox")
        .assertTextEquals(
            InstrumentationRegistry.getInstrumentation()
                .targetContext
                .getString(R.string.action_retry)
        )
        .performClick()

    assertEquals(1, compactClicks)
    assertEquals(0, defaultClicks)
  }
}
