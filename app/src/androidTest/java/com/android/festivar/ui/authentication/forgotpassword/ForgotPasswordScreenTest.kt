// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.authentication.forgotpassword

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.ui.components.forms.CREDENTIAL_MAX_LENGTH
import com.android.festivar.ui.textColor
import com.android.festivar.ui.theme.AppTheme
import com.android.festivar.ui.theme.primaryDark
import com.android.festivar.ui.theme.primaryLight
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ForgotPasswordScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var authRepository: FakeAuthRepository
  private lateinit var viewModel: ForgotPasswordViewModel

  @Before
  fun setUp() {
    authRepository = FakeAuthRepository()
    viewModel = ForgotPasswordViewModel(DataRepositoryLocal(authRepository))
  }

  /**
   * Breaks if the screen loses its prompt, email field or return button, or Send starts enabled.
   */
  @Test
  fun screenDisplaysPromptInputAndReturnButton() {
    composeTestRule.setContent { ForgotPasswordScreen(viewModel = viewModel, onReturnToLogin = {}) }

    composeTestRule
        .onNodeWithText("Enter your email address to reset your password")
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(ForgotPasswordScreenTestTags.EMAIL_INPUT).assertIsDisplayed()
    composeTestRule.onNodeWithTag(ForgotPasswordScreenTestTags.SEND_BUTTON).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(ForgotPasswordScreenTestTags.RETURN_BUTTON).assertIsDisplayed()
  }

  /**
   * Breaks if typing an email does not enable Send, the email is sent untrimmed, or the success is
   * not shown with Send disabled.
   */
  @Test
  fun enteringEmailEnablesButtonAndShowsSuccessAfterRequest() {
    composeTestRule.setContent { ForgotPasswordScreen(viewModel = viewModel, onReturnToLogin = {}) }

    composeTestRule
        .onNodeWithTag(ForgotPasswordScreenTestTags.EMAIL_INPUT)
        .performTextInput("  user@example.com  ")
    composeTestRule.onNodeWithTag(ForgotPasswordScreenTestTags.SEND_BUTTON).assertIsEnabled()
    composeTestRule.onNodeWithTag(ForgotPasswordScreenTestTags.SEND_BUTTON).performClick()
    composeTestRule.waitForIdle()

    assertEquals("user@example.com", authRepository.lastResetEmail)
    composeTestRule.onNodeWithTag(ForgotPasswordScreenTestTags.SUCCESS_MESSAGE).assertIsDisplayed()
    composeTestRule
        .onNodeWithText(
            "If an account exists for this email, you’ll receive a password reset email."
        )
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(ForgotPasswordScreenTestTags.SEND_BUTTON).assertIsNotEnabled()
  }

  /** Breaks if a failed request does not show its error. */
  @Test
  fun failedRequestDisplaysError() {
    authRepository.resetResult = Result.failure(IllegalArgumentException("Request failed"))
    composeTestRule.setContent { ForgotPasswordScreen(viewModel = viewModel, onReturnToLogin = {}) }
    composeTestRule
        .onNodeWithTag(ForgotPasswordScreenTestTags.EMAIL_INPUT)
        .performTextInput("user@example.com")

    composeTestRule.onNodeWithTag(ForgotPasswordScreenTestTags.SEND_BUTTON).performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(ForgotPasswordScreenTestTags.ERROR_MESSAGE).assertIsDisplayed()
    composeTestRule
        .onNodeWithText("Unable to send password reset email. Please try again.")
        .assertIsDisplayed()
  }

  /**
   * Breaks if Send can be tapped while a request is running, or the success is not shown once it
   * ends.
   */
  @Test
  fun pendingRequestDisablesButtonUntilRequestCompletes() {
    val result = CompletableDeferred<Result<Unit>>()
    authRepository.pendingResetResult = result
    composeTestRule.setContent { ForgotPasswordScreen(viewModel = viewModel, onReturnToLogin = {}) }
    composeTestRule
        .onNodeWithTag(ForgotPasswordScreenTestTags.EMAIL_INPUT)
        .performTextInput("user@example.com")

    composeTestRule.onNodeWithTag(ForgotPasswordScreenTestTags.SEND_BUTTON).performClick()
    composeTestRule.onNodeWithTag(ForgotPasswordScreenTestTags.SEND_BUTTON).assertIsNotEnabled()

    result.complete(Result.success(Unit))
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(ForgotPasswordScreenTestTags.SUCCESS_MESSAGE).assertIsDisplayed()
  }

  /** Breaks if the return button does not call onReturnToLogin. */
  @Test
  fun returnButtonInvokesCallback() {
    var returnedToLogin = false
    composeTestRule.setContent {
      ForgotPasswordScreen(viewModel = viewModel, onReturnToLogin = { returnedToLogin = true })
    }

    composeTestRule.onNodeWithTag(ForgotPasswordScreenTestTags.RETURN_BUTTON).performClick()

    assertTrue(returnedToLogin)
  }

  /**
   * Breaks if the email field keeps the default limit of 80 or loses its limit of
   * CREDENTIAL_MAX_LENGTH.
   */
  @Test
  fun emailTakesUpToTheCredentialLimit() {
    composeTestRule.setContent { ForgotPasswordScreen(viewModel = viewModel, onReturnToLogin = {}) }

    composeTestRule
        .onNodeWithTag(ForgotPasswordScreenTestTags.EMAIL_INPUT)
        .performTextInput("a".repeat(CREDENTIAL_MAX_LENGTH + 1))

    composeTestRule.runOnIdle {
      assertEquals(CREDENTIAL_MAX_LENGTH, viewModel.uiState.value.email.length)
    }
  }

  /**
   * Breaks if the Return to login link goes back to the dark green of the container instead of
   * primary.
   */
  @Test
  fun returnToLoginLink_isPrimary() {
    composeTestRule.setContent {
      AppTheme(darkTheme = false) {
        ForgotPasswordScreen(viewModel = viewModel, onReturnToLogin = {})
      }
    }

    val link = composeTestRule.onNodeWithText("Return to login", useUnmergedTree = true)
    assertEquals(primaryLight, link.textColor())
  }

  /** The success message's colour in the given theme, after a successful request. */
  private fun successMessageColour(darkTheme: Boolean): Color {
    composeTestRule.setContent {
      AppTheme(darkTheme = darkTheme) {
        ForgotPasswordScreen(viewModel = viewModel, onReturnToLogin = {})
      }
    }
    composeTestRule
        .onNodeWithTag(ForgotPasswordScreenTestTags.EMAIL_INPUT)
        .performTextInput("user@example.com")
    composeTestRule.onNodeWithTag(ForgotPasswordScreenTestTags.SEND_BUTTON).performClick()
    composeTestRule.waitForIdle()
    return composeTestRule
        .onNodeWithTag(ForgotPasswordScreenTestTags.SUCCESS_MESSAGE, useUnmergedTree = true)
        .textColor()
  }

  /**
   * Breaks if the success message is drawn again in the dark green of the container instead of the
   * theme's primary.
   */
  @Test
  fun successMessage_isPrimary_inLight() = assertEquals(primaryLight, successMessageColour(false))

  /**
   * Breaks if the success message loses its colour role and falls back to the text colour,
   * off-white instead of lime in the dark theme.
   */
  @Test
  fun successMessage_isPrimary_inDark() = assertEquals(primaryDark, successMessageColour(true))
}
