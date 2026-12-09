// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar

import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScreenNameTest {
  @get:Rule val composeTestRule = createComposeRule()

  /** Breaks if the screen name does not greet the given name, or drops its modifier. */
  @Test
  fun screenName_greetsTheName() {
    composeTestRule.setContent { ScreenName("FestivAR", Modifier.testTag("name")) }

    composeTestRule.onNodeWithTag("name").assertTextEquals("Hello FestivAR!")
  }

  /** Breaks if the screen name needs a modifier to greet the given name. */
  @Test
  fun screenName_greetsTheNameWithoutAModifier() {
    composeTestRule.setContent { ScreenName("FestivAR") }

    composeTestRule.onNodeWithText("Hello FestivAR!").assertIsDisplayed()
  }
}
