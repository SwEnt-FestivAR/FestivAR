// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.states

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown

private const val RELOAD_TIMEOUT_MILLIS = 5_000L

/**
 * Swipes the screen down while its reload fails, and checks that the content stays shown under the
 * error, which its Retry then clears.
 *
 * @param contentTag the test tag of something loaded, which must stay on screen.
 * @param loads how many loads the screen has made so far.
 * @param setFails makes the next loads fail or succeed.
 */
fun ComposeTestRule.assertFailedReloadKeeps(
    contentTag: String,
    loads: () -> Int,
    setFails: (Boolean) -> Unit,
) {
  waitForIdle()
  val loadsBefore = loads()
  setFails(true)

  onNodeWithTag(RefreshableListTestTags.PULL_TO_REFRESH).performTouchInput { swipeDown() }
  waitUntil(RELOAD_TIMEOUT_MILLIS) { loads() == loadsBefore + 1 }

  onNodeWithTag(RefreshableListTestTags.INLINE_ERROR).assertIsDisplayed()
  onNodeWithTag(contentTag).assertIsDisplayed()

  setFails(false)
  onNodeWithTag(RefreshableListTestTags.RETRY).performClick()

  onNodeWithTag(RefreshableListTestTags.INLINE_ERROR).assertDoesNotExist()
}
