// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.authentication.login

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.R
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Unit tests for the [LoginScreen] previews running on Robolectric. */
@RunWith(AndroidJUnit4::class)
class LoginScreenPreviewTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val context = ApplicationProvider.getApplicationContext<Context>()

  /**
   * Breaks if the unexpected sign-out preview no longer shows the login form under the sign-out
   * message.
   */
  @Test
  fun unexpectedSignOutPreview_showsTheLoginFormAndTheSignOutMessage() {
    composeTestRule.setContent { LoginScreenUnexpectedSignOutPreview() }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(LoginScreenTestTags.LOGIN_BUTTON).assertIsDisplayed()
    composeTestRule
        .onNodeWithText(context.getString(R.string.login_unexpected_sign_out))
        .assertIsDisplayed()
  }
}
