// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.android.festivar.R
import com.android.festivar.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WordmarkTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val wordmarkTag = "wordmark"

  private val appName =
      InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.app_name)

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

    composeTestRule.onNodeWithTag(wordmarkTag).assertContentDescriptionEquals(appName)
    composeTestRule.onAllNodesWithText("Festiv").assertCountEquals(0)
    composeTestRule.onAllNodesWithText("AR").assertCountEquals(0)
  }

  /** Breaks if the wordmark preview fails to compose, or no longer draws the wordmark. */
  @Test
  fun wordmarkPreview_showsTheWordmark() {
    composeTestRule.setContent { WordmarkPreview() }

    composeTestRule.onNodeWithContentDescription(appName).assertIsDisplayed()
  }
}
