// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.R
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.ui.authentication.forgotpassword.ForgotPasswordScreen
import com.android.festivar.ui.authentication.forgotpassword.ForgotPasswordScreenTestTags
import com.android.festivar.ui.authentication.forgotpassword.ForgotPasswordViewModel
import com.android.festivar.ui.authentication.login.EmailLoginForm
import com.android.festivar.ui.authentication.login.LoginScreenTestTags
import com.android.festivar.ui.chat.ChatFormContent
import com.android.festivar.ui.chat.ChatFormLabels
import com.android.festivar.ui.chat.ChatFormState
import com.android.festivar.ui.chat.ChatFormTestTags
import com.android.festivar.ui.hasPixelNear
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** In the light theme lime is onPrimary: it may only land on a primary surface. */
@RunWith(AndroidJUnit4::class)
class OnPrimaryPlacementTest {

  @get:Rule val composeTestRule = createComposeRule()

  /** Draws [content] in the light theme and asserts that no pixel of [tag] is lime. */
  private fun assertNoLimeOn(tag: String, content: @Composable () -> Unit) {
    // A spinner never becomes idle
    composeTestRule.mainClock.autoAdvance = false
    composeTestRule.setContent {
      AppTheme(darkTheme = false) {
        Surface(color = MaterialTheme.colorScheme.surface) { content() }
      }
    }
    composeTestRule.mainClock.advanceTimeBy(500)

    val pixels = composeTestRule.onNodeWithTag(tag).captureToImage().toPixelMap()

    assertFalse(pixels.hasPixelNear(onPrimaryLight))
  }

  /**
   * Breaks if the label of the disabled Send button keeps onPrimary, lime on the pale disabled
   * button.
   */
  @Test
  fun forgotPassword_disabledSendButton_hasNoLime() {
    val viewModel = ForgotPasswordViewModel(DataRepositoryLocal(FakeAuthRepository()))

    assertNoLimeOn(ForgotPasswordScreenTestTags.SEND_BUTTON) {
      ForgotPasswordScreen(viewModel = viewModel, onReturnToLogin = {})
    }
  }

  /**
   * Breaks if the Sign in spinner is onPrimary instead of the button's content colour, lime on the
   * disabled button.
   */
  @Test
  fun login_loadingButton_hasNoLime() {
    assertNoLimeOn(LoginScreenTestTags.LOGIN_BUTTON) {
      EmailLoginForm(
          email = "user@example.com",
          password = "secret",
          isLoading = true,
          isPasswordVisible = false,
          onEmailChange = {},
          onPasswordChange = {},
          onLoginClick = {},
          onTogglePasswordVisibility = {},
      )
    }
  }

  /**
   * Breaks if the saving spinner of the chat form is onPrimary instead of the button's content
   * colour.
   */
  @Test
  fun chatForm_savingButton_hasNoLime() {
    assertNoLimeOn(ChatFormTestTags.SUBMIT) {
      ChatFormContent(
          form = ChatFormState(name = "Bar crew"),
          event = null,
          members = emptyList(),
          selectedMemberIds = emptySet(),
          pinnedMemberIds = emptySet(),
          isLoading = false,
          isEditable = true,
          isSaving = true,
          canSubmit = false,
          errorMessage = null,
          showRetry = false,
          labels =
              ChatFormLabels(
                  title = R.string.create_chat_title,
                  submit = R.string.create_chat_button,
                  description = R.string.create_chat_description,
                  memberHint = R.string.create_chat_member_hint,
              ),
          onBack = {},
          onNameChange = {},
          onToggleMember = {},
          onRetryLoad = {},
          onSubmit = {},
      )
    }
  }
}
