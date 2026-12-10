// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.authentication.forgotpassword

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.ui.components.forms.CREDENTIAL_MAX_LENGTH
import com.android.festivar.ui.components.offline.LocalIsOnline
import com.android.festivar.ui.components.offline.OfflineReason
import com.android.festivar.ui.components.offline.OfflineTestTags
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

  /** Breaks if the forgot-password back arrow is missing or does not return to login. */
  @Test
  fun backButtonInvokesReturnCallback() {
    var returnedToLogin = false
    composeTestRule.setContent {
      ForgotPasswordScreen(viewModel = viewModel, onReturnToLogin = { returnedToLogin = true })
    }

    composeTestRule
        .onNodeWithTag(ForgotPasswordScreenTestTags.BACK_BUTTON)
        .assertIsDisplayed()
        .performClick()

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
   * Breaks if, offline, Send can be tapped, the message is missing, back or return stop working or
   * the typed email is lost, or if back online Send stays disabled.
   */
  @Test
  fun offlineSendIsGreyedOutAndComesBackOnline() {
    val online = mutableStateOf(false)
    var returns = 0
    composeTestRule.setContent {
      CompositionLocalProvider(LocalIsOnline provides online.value) {
        ForgotPasswordScreen(viewModel = viewModel, onReturnToLogin = { returns++ })
      }
    }
    val message = OfflineTestTags.reason(OfflineReason.NEEDS_SERVER)

    composeTestRule
        .onNodeWithTag(ForgotPasswordScreenTestTags.EMAIL_INPUT)
        .performTextInput("user@example.com")
    composeTestRule.onNodeWithTag(ForgotPasswordScreenTestTags.SEND_BUTTON).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(message).assertIsDisplayed()
    composeTestRule.onNodeWithTag(ForgotPasswordScreenTestTags.BACK_BUTTON).performClick()
    composeTestRule.onNodeWithTag(ForgotPasswordScreenTestTags.RETURN_BUTTON).performClick()
    composeTestRule.runOnIdle { assertEquals(2, returns) }

    composeTestRule.runOnIdle { online.value = true }
    composeTestRule.onNodeWithTag(message).assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(ForgotPasswordScreenTestTags.EMAIL_INPUT)
        .assertTextContains("user@example.com")
    composeTestRule.onNodeWithTag(ForgotPasswordScreenTestTags.SEND_BUTTON).assertIsEnabled()
    composeTestRule.onNodeWithTag(ForgotPasswordScreenTestTags.SEND_BUTTON).performClick()
    composeTestRule.runOnIdle { assertEquals("user@example.com", authRepository.lastResetEmail) }
  }

  // STUB: the request waits for this result, so it can be kept running.
  private val requestGate = CompletableDeferred<Result<Unit>>()
  private var backCount = 0
  private lateinit var systemBack: OnBackPressedDispatcher

  private fun startARequest() {
    authRepository.pendingResetResult = requestGate
    composeTestRule.setContent {
      systemBack = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher
      ForgotPasswordScreen(viewModel = viewModel, onReturnToLogin = { backCount++ })
    }
    composeTestRule
        .onNodeWithTag(ForgotPasswordScreenTestTags.EMAIL_INPUT)
        .performTextInput("user@example.com")
    composeTestRule.onNodeWithTag(ForgotPasswordScreenTestTags.SEND_BUTTON).performClick()
  }

  private val formTags =
      listOf(ForgotPasswordScreenTestTags.EMAIL_INPUT, ForgotPasswordScreenTestTags.RETURN_BUTTON)

  /** Breaks if the email or Return to login can be used while the request runs. */
  @Test
  fun whileSending_theFieldAndReturnAreDisabled() {
    startARequest()

    formTags.forEach { composeTestRule.onNodeWithTag(it).assertIsNotEnabled() }
  }

  /** Breaks if system back leaves the screen while the request is still running. */
  @Test
  fun whileSending_backDoesNothing() {
    startARequest()

    // runOnIdle: the running state must be on screen before back is pressed.
    composeTestRule.runOnIdle { systemBack.onBackPressed() }

    composeTestRule.runOnIdle { assertEquals(0, backCount) }
  }

  /** Breaks if the field, Return to login or back stay blocked once a request has failed. */
  @Test
  fun afterAFailedRequest_theFieldAndBackWorkAgain() {
    startARequest()

    requestGate.complete(Result.failure(IllegalStateException("offline")))

    composeTestRule.onNodeWithTag(ForgotPasswordScreenTestTags.ERROR_MESSAGE).assertIsDisplayed()
    formTags.forEach { composeTestRule.onNodeWithTag(it).assertIsEnabled() }
    composeTestRule.runOnUiThread { systemBack.onBackPressed() }
    composeTestRule.runOnIdle { assertEquals(1, backCount) }
  }
}
