// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.authentication.signup

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.android.festivar.R
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.ui.components.forms.CREDENTIAL_MAX_LENGTH
import com.android.festivar.ui.components.offline.LocalIsOnline
import com.android.festivar.ui.components.offline.OfflineReason
import com.android.festivar.ui.components.offline.OfflineTestTags
import com.google.firebase.auth.FirebaseUser
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SignUpScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var viewModel: SignUpViewModel
  private lateinit var authRepository: FakeAuthRepository

  @Before
  fun setUp() {
    authRepository = FakeAuthRepository()
    viewModel = SignUpViewModel(DataRepositoryLocal(authRepository))
  }

  /** Breaks if the sign-up screen loses its title or one of its fields. */
  @Test
  fun signUpScreen_displaysTaggedTitleAndFields() {
    composeTestRule.setContent { SignUpScreen(viewModel = viewModel) }

    composeTestRule.onNodeWithTag(SignUpScreenTestTags.CREATE_ACC_TITLE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(SignUpScreenTestTags.EMAIL_FIELD).assertIsDisplayed()
    composeTestRule.onNodeWithTag(SignUpScreenTestTags.PASS_FIELD).assertIsDisplayed()
    composeTestRule.onNodeWithTag(SignUpScreenTestTags.PASS_CONFIRM_FIELD).assertIsDisplayed()
  }

  /** Breaks if Sign up is enabled while the required fields are blank. */
  @Test
  fun signUpButton_isDisabledWhenRequiredFieldsAreBlank() {
    composeTestRule.setContent { SignUpScreen(viewModel = viewModel) }

    composeTestRule.onNodeWithTag(SignUpScreenTestTags.SIGNUP_BUTTON).assertIsNotEnabled()
  }

  /**
   * Breaks if Sign up is not enabled once the form is filled, or does not send the typed email and
   * password.
   */
  @Test
  fun signUpButton_callsViewModelWithEnteredEmailAndPassword() {
    composeTestRule.setContent { SignUpScreen(viewModel = viewModel) }

    composeTestRule
        .onNodeWithTag(SignUpScreenTestTags.EMAIL_FIELD)
        .performTextInput("user@example.com")
    composeTestRule
        .onNodeWithTag(SignUpScreenTestTags.PASS_FIELD)
        .performTextInput("secure-password")
    composeTestRule
        .onNodeWithTag(SignUpScreenTestTags.PASS_CONFIRM_FIELD)
        .performTextInput("secure-password")
    composeTestRule.onNodeWithTag(SignUpScreenTestTags.SIGNUP_BUTTON).assertIsEnabled()
    composeTestRule.onNodeWithTag(SignUpScreenTestTags.SIGNUP_BUTTON).performClick()
    composeTestRule.waitForIdle()

    assertEquals(
        "user@example.com" to "secure-password",
        authRepository.lastSignUpCredentials,
    )
  }

  /** Breaks if a sign-up error is not shown in the snackbar, or OK does not clear it. */
  @Test
  fun signUpAuthError_isDisplayedInSnackbar() {
    val errorMessage =
        InstrumentationRegistry.getInstrumentation()
            .targetContext
            .getString(R.string.auth_signup_failed)
    composeTestRule.setContent { SignUpScreen(viewModel = viewModel) }

    composeTestRule
        .onNodeWithTag(SignUpScreenTestTags.EMAIL_FIELD)
        .performTextInput("user@example.com")
    composeTestRule.onNodeWithTag(SignUpScreenTestTags.PASS_FIELD).performTextInput("password123")
    composeTestRule
        .onNodeWithTag(SignUpScreenTestTags.PASS_CONFIRM_FIELD)
        .performTextInput("password123")
    composeTestRule.onNodeWithTag(SignUpScreenTestTags.SIGNUP_BUTTON).performClick()

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(SignUpScreenTestTags.ERROR_MESSAGE).assertIsDisplayed()
    composeTestRule.onNodeWithText(errorMessage).assertIsDisplayed()
    composeTestRule.onNodeWithText("OK").performClick()
    composeTestRule.waitForIdle()
    assertNull(viewModel.uiState.value.errorMsg)
  }

  /** Breaks if a successful sign-up does not call onSignUpSuccess. */
  @Test
  fun signUpSuccess_invokesSuccessCallback() {
    var callbackInvoked = false
    authRepository.signUpResult = Result.success(mockk())
    composeTestRule.setContent {
      SignUpScreen(
          onSignUpSuccess = { callbackInvoked = true },
          viewModel = viewModel,
      )
    }

    composeTestRule
        .onNodeWithTag(SignUpScreenTestTags.EMAIL_FIELD)
        .performTextInput("user@example.com")
    composeTestRule.onNodeWithTag(SignUpScreenTestTags.PASS_FIELD).performTextInput("password123")
    composeTestRule
        .onNodeWithTag(SignUpScreenTestTags.PASS_CONFIRM_FIELD)
        .performTextInput("password123")
    composeTestRule.onNodeWithTag(SignUpScreenTestTags.SIGNUP_BUTTON).performClick()

    composeTestRule.waitForIdle()
    assertTrue(callbackInvoked)
  }

  /** Breaks if passwords that do not match show no error. */
  @Test
  fun confirmPassword_mismatchShowsErrorMessage() {
    composeTestRule.setContent { SignUpScreen(viewModel = viewModel) }

    composeTestRule.onNodeWithTag(SignUpScreenTestTags.PASS_FIELD).performTextInput("password")
    composeTestRule
        .onNodeWithTag(SignUpScreenTestTags.PASS_CONFIRM_FIELD)
        .performTextInput("different")

    composeTestRule
        .onNodeWithTag(SignUpScreenTestTags.PASSWORD_MISMATCH_ERROR)
        .assertIsDisplayed()
        .assertTextEquals("Passwords do not match")
  }

  /** Breaks if the password hint is hidden while typing a password. */
  @Test
  fun passwordHint_isAlwaysDisplayed() {
    composeTestRule.setContent { SignUpScreen(viewModel = viewModel) }

    composeTestRule.onNodeWithTag(SignUpScreenTestTags.PASS_FIELD).performTextInput("short")

    composeTestRule.onNodeWithText("8 characters or more.").assertIsDisplayed()
  }

  /** Breaks if Sign up is enabled with a password shorter than eight characters. */
  @Test
  fun shortPassword_disablesSignUpButton() {
    composeTestRule.setContent { SignUpScreen(viewModel = viewModel) }

    composeTestRule
        .onNodeWithTag(SignUpScreenTestTags.EMAIL_FIELD)
        .performTextInput("user@example.com")
    composeTestRule.onNodeWithTag(SignUpScreenTestTags.PASS_FIELD).performTextInput("1234567")
    composeTestRule
        .onNodeWithTag(SignUpScreenTestTags.PASS_CONFIRM_FIELD)
        .performTextInput("1234567")

    composeTestRule.onNodeWithTag(SignUpScreenTestTags.SIGNUP_BUTTON).assertIsNotEnabled()
  }

  /** Breaks if Sign up is enabled while the passwords do not match. */
  @Test
  fun signUpButton_isDisabledWhenPasswordsDoNotMatch() {
    composeTestRule.setContent { SignUpScreen(viewModel = viewModel) }

    composeTestRule
        .onNodeWithTag(SignUpScreenTestTags.EMAIL_FIELD)
        .performTextInput("user@example.com")
    composeTestRule.onNodeWithTag(SignUpScreenTestTags.PASS_FIELD).performTextInput("password")
    composeTestRule
        .onNodeWithTag(SignUpScreenTestTags.PASS_CONFIRM_FIELD)
        .performTextInput("different")

    composeTestRule.onNodeWithTag(SignUpScreenTestTags.SIGNUP_BUTTON).assertIsNotEnabled()
  }

  /** Breaks if the visibility button does not switch between Show and Hide password. */
  @Test
  fun passwordVisibilityButton_togglesShowAndHideLabels() {
    composeTestRule.setContent { SignUpScreen(viewModel = viewModel) }

    composeTestRule.onNodeWithContentDescription("Show password").assertIsDisplayed().performClick()
    composeTestRule.onNodeWithContentDescription("Hide password").assertIsDisplayed().performClick()
    composeTestRule.onNodeWithContentDescription("Show password").assertIsDisplayed()
  }

  /** Breaks if the back button does not call onBackClick. */
  @Test
  fun backButton_invokesBackCallback() {
    var callbackInvoked = false
    composeTestRule.setContent {
      SignUpScreen(
          onBackClick = { callbackInvoked = true },
          viewModel = viewModel,
      )
    }

    composeTestRule.onNodeWithContentDescription("Back").performClick()

    assertTrue(callbackInvoked)
  }

  /** Breaks if Log in now is not shown or does not call onSignInClick. */
  @Test
  fun loginNowButton_invokesSignInCallback() {
    var callbackInvoked = false
    composeTestRule.setContent {
      SignUpScreen(
          onSignInClick = { callbackInvoked = true },
          viewModel = viewModel,
      )
    }

    composeTestRule
        .onNodeWithTag(SignUpScreenTestTags.LOGIN_NOW_BUTTON)
        .assertIsDisplayed()
        .performClick()

    composeTestRule.waitForIdle()
    assertTrue(callbackInvoked)
  }

  /**
   * Breaks if the email or password field keeps the default limit of 80 or loses its limit of
   * CREDENTIAL_MAX_LENGTH.
   */
  @Test
  fun emailAndPasswordTakeUpToTheCredentialLimit() {
    composeTestRule.setContent { SignUpScreen(viewModel = viewModel) }
    val tooLong = "a".repeat(CREDENTIAL_MAX_LENGTH + 1)

    composeTestRule.onNodeWithTag(SignUpScreenTestTags.EMAIL_FIELD).performTextInput(tooLong)
    composeTestRule.onNodeWithTag(SignUpScreenTestTags.PASS_FIELD).performTextInput(tooLong)

    composeTestRule.runOnIdle {
      assertEquals(CREDENTIAL_MAX_LENGTH, viewModel.uiState.value.email.length)
      assertEquals(CREDENTIAL_MAX_LENGTH, viewModel.uiState.value.password.length)
    }
  }

  /** Breaks if pressing Done on the keyboard submits an invalid sign-up form. */
  @Test
  fun keyboardDoneActionDoesNotSignUpWhenCanSubmitIsFalse() {
    composeTestRule.setContent { SignUpScreen(viewModel = viewModel) }

    composeTestRule
        .onNodeWithTag(SignUpScreenTestTags.EMAIL_FIELD)
        .performTextInput("user@example.com")
    composeTestRule.onNodeWithTag(SignUpScreenTestTags.PASS_FIELD).performTextInput("password123")
    composeTestRule
        .onNodeWithTag(SignUpScreenTestTags.PASS_CONFIRM_FIELD)
        .performTextInput("different")
    composeTestRule.onNodeWithTag(SignUpScreenTestTags.PASS_CONFIRM_FIELD).performImeAction()

    composeTestRule.runOnIdle { assertEquals(0, authRepository.signUpCallCount) }
  }

  /** Breaks if pressing Done on the keyboard does not submit a valid sign-up form. */
  @Test
  fun keyboardDoneActionSignsUpWhenCanSubmitIsTrue() {
    composeTestRule.setContent { SignUpScreen(viewModel = viewModel) }

    composeTestRule
        .onNodeWithTag(SignUpScreenTestTags.EMAIL_FIELD)
        .performTextInput("user@example.com")
    composeTestRule.onNodeWithTag(SignUpScreenTestTags.PASS_FIELD).performTextInput("password123")
    composeTestRule
        .onNodeWithTag(SignUpScreenTestTags.PASS_CONFIRM_FIELD)
        .performTextInput("password123")
    composeTestRule.onNodeWithTag(SignUpScreenTestTags.PASS_CONFIRM_FIELD).performImeAction()

    composeTestRule.runOnIdle {
      assertEquals("user@example.com" to "password123", authRepository.lastSignUpCredentials)
    }
  }

  /**
   * Breaks if, offline, the sign-up button can be tapped, the Done key signs up, the message is
   * missing, Log in now stops working or the typed text is lost, or if back online the button stays
   * disabled.
   */
  @Test
  fun offlineSignUpIsGreyedOutAndComesBackOnline() {
    val online = mutableStateOf(false)
    var signInClicks = 0
    composeTestRule.setContent {
      CompositionLocalProvider(LocalIsOnline provides online.value) {
        SignUpScreen(viewModel = viewModel, onSignInClick = { signInClicks++ })
      }
    }
    val message = OfflineTestTags.reason(OfflineReason.NEEDS_SERVER)

    composeTestRule
        .onNodeWithTag(SignUpScreenTestTags.EMAIL_FIELD)
        .performTextInput("user@example.com")
    composeTestRule.onNodeWithTag(SignUpScreenTestTags.PASS_FIELD).performTextInput("password123")
    composeTestRule
        .onNodeWithTag(SignUpScreenTestTags.PASS_CONFIRM_FIELD)
        .performTextInput("password123")
    composeTestRule.onNodeWithTag(SignUpScreenTestTags.PASS_CONFIRM_FIELD).performImeAction()
    Espresso.closeSoftKeyboard()
    composeTestRule.onNodeWithTag(SignUpScreenTestTags.SIGNUP_BUTTON).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(message).performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag(SignUpScreenTestTags.LOGIN_NOW_BUTTON).performClick()
    composeTestRule.runOnIdle {
      assertEquals(0, authRepository.signUpCallCount)
      assertEquals(1, signInClicks)
    }

    composeTestRule.runOnIdle { online.value = true }
    composeTestRule.onNodeWithTag(SignUpScreenTestTags.SIGNUP_BUTTON).assertIsEnabled()
    composeTestRule.onNodeWithTag(message).assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(SignUpScreenTestTags.EMAIL_FIELD)
        .assertTextContains("user@example.com")
    composeTestRule.onNodeWithTag(SignUpScreenTestTags.SIGNUP_BUTTON).performClick()
    composeTestRule.runOnIdle { assertEquals(1, authRepository.signUpCallCount) }
  }

  // STUB: the sign-up waits for this result, so it can be kept running.
  private val signUpGate = CompletableDeferred<Result<FirebaseUser>>()
  private var backCount = 0
  private lateinit var systemBack: OnBackPressedDispatcher

  private fun startASignUp() {
    authRepository.signUpBehavior = { _, _ -> signUpGate.await() }
    composeTestRule.setContent {
      systemBack = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher
      SignUpScreen(viewModel = viewModel, onBackClick = { backCount++ })
    }
    composeTestRule
        .onNodeWithTag(SignUpScreenTestTags.EMAIL_FIELD)
        .performTextInput("user@example.com")
    composeTestRule.onNodeWithTag(SignUpScreenTestTags.PASS_FIELD).performTextInput("password123")
    composeTestRule
        .onNodeWithTag(SignUpScreenTestTags.PASS_CONFIRM_FIELD)
        .performTextInput("password123")
    composeTestRule.onNodeWithTag(SignUpScreenTestTags.SIGNUP_BUTTON).performClick()
  }

  /** Every field and action of the form but Sign up, already checked on its own. */
  private fun formNodes(): List<SemanticsNodeInteraction> =
      listOf(
          composeTestRule.onNodeWithTag(SignUpScreenTestTags.EMAIL_FIELD),
          composeTestRule.onNodeWithTag(SignUpScreenTestTags.PASS_FIELD),
          composeTestRule.onNodeWithTag(SignUpScreenTestTags.PASS_CONFIRM_FIELD),
          composeTestRule.onNodeWithContentDescription("Show password"),
          composeTestRule.onNodeWithContentDescription("Show confirmation password"),
          composeTestRule.onNodeWithContentDescription("Back"),
          composeTestRule.onNodeWithTag(SignUpScreenTestTags.LOGIN_NOW_BUTTON),
      )

  /** Breaks if a field or an action of the form can be used while the sign-up runs. */
  @Test
  fun whileSigningUp_theFieldsAndActionsAreDisabled() {
    startASignUp()

    formNodes().forEach { it.assertIsNotEnabled() }
  }

  /** Breaks if system back leaves the screen while the sign-up is still running. */
  @Test
  fun whileSigningUp_backDoesNothing() {
    startASignUp()

    // runOnIdle: the running state must be on screen before back is pressed.
    composeTestRule.runOnIdle { systemBack.onBackPressed() }

    composeTestRule.runOnIdle { assertEquals(0, backCount) }
  }

  /** Breaks if the fields, the actions or back stay blocked once a sign-up has failed. */
  @Test
  fun afterAFailedSignUp_theFieldsAndBackWorkAgain() {
    startASignUp()

    signUpGate.complete(Result.failure(IllegalStateException("offline")))
    composeTestRule.waitUntil(5_000) {
      composeTestRule
          .onAllNodesWithTag(SignUpScreenTestTags.ERROR_MESSAGE)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }

    formNodes().forEach { it.assertIsEnabled() }
    composeTestRule.runOnUiThread { systemBack.onBackPressed() }
    composeTestRule.runOnIdle { assertEquals(1, backCount) }
  }
}
