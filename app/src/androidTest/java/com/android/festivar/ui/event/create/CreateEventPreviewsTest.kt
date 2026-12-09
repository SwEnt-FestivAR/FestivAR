package com.android.festivar.ui.event.create

// Co-authored-by: Copilot App
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.ui.event.EventFormTestTags
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Renders the Event Details previews so that preview regressions are caught by instrumented tests.
 */
@RunWith(AndroidJUnit4::class)
class CreateEventPreviewsTest {
  @get:Rule val composeTestRule = createComposeRule()

  /**
   * Breaks if the preview of the Create event screen stops showing one of its fields or buttons.
   */
  @Test
  fun createEventScreenPreview_ShowsAllContent() {
    composeTestRule.setContent { CreateEventScreenPreview() }
    composeTestRule.waitForIdle()

    listOf(
            EventFormTestTags.BACK_BUTTON,
            EventFormTestTags.TITLE,
            EventFormTestTags.NAME_FIELD,
            EventFormTestTags.DATES_FIELD,
            EventFormTestTags.START_TIME_FIELD,
            EventFormTestTags.END_TIME_FIELD,
            EventFormTestTags.LOCATION_FIELD,
            EventFormTestTags.DESCRIPTION_FIELD,
            EventFormTestTags.SUBMIT_BUTTON,
        )
        .forEach { tag -> composeTestRule.onNodeWithTag(tag).assertIsDisplayed() }
  }
}
