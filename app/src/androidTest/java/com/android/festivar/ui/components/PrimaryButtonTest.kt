// Co-authored-by: Gemini <noreply@google.com>
package com.android.festivar.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PrimaryButtonTest {
  @get:Rule val composeTestRule = createComposeRule()

  /** Breaks if the primary button fails to display the provided text. */
  @Test
  fun textIsDisplayedCorrectly() {
    composeTestRule.setContent {
      AppTheme {
        FestivarPrimaryButton(
            text = "Click Me",
            onClick = {},
        )
      }
    }

    composeTestRule.onNodeWithText("Click Me").assertIsDisplayed()
  }

  /** Breaks if clicking the enabled primary button does not invoke the onClick callback. */
  @Test
  fun clickTriggersOnClickCallback() {
    var clicked = false
    composeTestRule.setContent {
      AppTheme {
        FestivarPrimaryButton(
            text = "Click Me",
            onClick = { clicked = true },
            modifier = Modifier.testTag("primaryButton"),
        )
      }
    }

    composeTestRule.onNodeWithTag("primaryButton").performClick()
    assertEquals(true, clicked)
  }

  /** Breaks if the disabled primary button allows clicks or is not marked disabled. */
  @Test
  fun disabledStateDoesNotTriggerClick() {
    var clicked = false
    composeTestRule.setContent {
      AppTheme {
        FestivarPrimaryButton(
            text = "Click Me",
            onClick = { clicked = true },
            enabled = false,
            modifier = Modifier.testTag("primaryButton"),
        )
      }
    }

    composeTestRule.onNodeWithTag("primaryButton").assertIsNotEnabled().performClick()
    assertEquals(false, clicked)
  }

  /** Breaks if loading state fails to show the loading indicator or incorrectly displays text. */
  @Test
  fun loadingStateShowsIndicatorInsteadOfText() {
    composeTestRule.setContent {
      AppTheme {
        FestivarPrimaryButton(
            text = "Click Me",
            onClick = {},
            isLoading = true,
            loadingIndicatorModifier = Modifier.testTag("loadingIndicator"),
        )
      }
    }

    composeTestRule.onNodeWithTag("loadingIndicator").assertIsDisplayed()
    composeTestRule.onNodeWithText("Click Me").assertDoesNotExist()
  }

  /** Breaks if custom modifiers or loading indicator modifiers are ignored. */
  @Test
  fun modifiersAreAppliedCorrectly() {
    composeTestRule.setContent {
      AppTheme {
        FestivarPrimaryButton(
            text = "Click Me",
            onClick = {},
            modifier = Modifier.testTag("customPrimaryButton"),
            isLoading = true,
            loadingIndicatorModifier = Modifier.testTag("customLoadingIndicator"),
        )
      }
    }

    composeTestRule.onNodeWithTag("customPrimaryButton").assertIsDisplayed()
    composeTestRule.onNodeWithTag("customLoadingIndicator").assertIsDisplayed()
  }
}
