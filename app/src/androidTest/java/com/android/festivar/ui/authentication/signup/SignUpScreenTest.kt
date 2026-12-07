// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.authentication.signup

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.ui.components.forms.CREDENTIAL_MAX_LENGTH
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

  /** Breaks if an invalid email disables Sign up without explaining what needs correction. */
  @Test
  fun invalidEmail_showsValidationMessage() {
    composeTestRule.setContent { SignUpScreen(viewModel = viewModel) }

    composeTestRule.onNodeWithTag(SignUpScreenTestTags.EMAIL_FIELD).performTextInput("not-an-email")

    composeTestRule.onNodeWithTag(SignUpScreenTestTags.EMAIL_ERROR).assertIsDisplayed()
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

  /** Breaks if keyboard-added email whitespace disables Sign up or reaches the repository. */
  @Test
  fun signUpButton_acceptsAndTrimsKeyboardAddedEmailWhitespace() {
    composeTestRule.setContent { SignUpScreen(viewModel = viewModel) }

    composeTestRule
        .onNodeWithTag(SignUpScreenTestTags.EMAIL_FIELD)
        .performTextInput("user@example.com ")
    composeTestRule
        .onNodeWithTag(SignUpScreenTestTags.PASS_FIELD)
        .performTextInput("secure-password")
    composeTestRule
        .onNodeWithTag(SignUpScreenTestTags.PASS_CONFIRM_FIELD)
        .performTextInput("secure-password")

    composeTestRule
        .onNodeWithTag(SignUpScreenTestTags.SIGNUP_BUTTON)
        .assertIsEnabled()
        .performClick()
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
        "Unable to sign up. Check your connection or sign in if you already have an account."
    authRepository.signUpErrorMessage = "The email address is already in use."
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

  /** Breaks if leaving with an entered draft silently discards it. */
  @Test
  fun backButton_confirmsBeforeDiscardingDraft() {
    var callbackInvoked = false
    composeTestRule.setContent {
      SignUpScreen(
          onBackClick = { callbackInvoked = true },
          viewModel = viewModel,
      )
    }

    composeTestRule
        .onNodeWithTag(SignUpScreenTestTags.EMAIL_FIELD)
        .performTextInput("user@example.com")
    composeTestRule.onNodeWithContentDescription("Back").performClick()
    composeTestRule.onNodeWithText("Discard sign-up details?").assertIsDisplayed()
    composeTestRule.onNodeWithTag(SignUpScreenTestTags.DISCARD_CANCEL_BUTTON).performClick()

    assertFalse(callbackInvoked)
    assertEquals("user@example.com", viewModel.uiState.value.email)

    composeTestRule.onNodeWithContentDescription("Back").performClick()
    composeTestRule.onNodeWithTag(SignUpScreenTestTags.DISCARD_CONFIRM_BUTTON).performClick()

    assertTrue(callbackInvoked)
  }

  /** Breaks if a confirmation-password-only draft can be discarded without warning. */
  @Test
  fun backButton_confirmsWhenOnlyConfirmationPasswordIsDrafted() {
    composeTestRule.setContent { SignUpScreen(viewModel = viewModel) }

    composeTestRule
        .onNodeWithTag(SignUpScreenTestTags.PASS_CONFIRM_FIELD)
        .performTextInput("draft-password")
    composeTestRule.onNodeWithContentDescription("Back").performClick()

    composeTestRule.onNodeWithText("Discard sign-up details?").assertIsDisplayed()
    composeTestRule.onNodeWithTag(SignUpScreenTestTags.DISCARD_CANCEL_BUTTON).performClick()
    assertEquals("draft-password", viewModel.uiState.value.confirmPassword)
  }

  /** Breaks if system Back cannot dismiss discard confirmation while keeping the draft. */
  @Test
  fun discardConfirmation_systemBackKeepsDraft() {
    var callbackInvoked = false
    composeTestRule.setContent {
      SignUpScreen(onBackClick = { callbackInvoked = true }, viewModel = viewModel)
    }

    composeTestRule
        .onNodeWithTag(SignUpScreenTestTags.EMAIL_FIELD)
        .performTextInput("user@example.com")
    composeTestRule.onNodeWithContentDescription("Back").performClick()
    composeTestRule.onNodeWithText("Discard sign-up details?").assertIsDisplayed()

    Espresso.pressBack()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText("Discard sign-up details?").assertDoesNotExist()
    assertFalse(callbackInvoked)
    assertEquals("user@example.com", viewModel.uiState.value.email)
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

  /** Breaks if Log in now discards a password draft or confirms the wrong exit action. */
  @Test
  fun loginNowButton_confirmsBeforeDiscardingDraft() {
    var callbackInvoked = false
    composeTestRule.setContent {
      SignUpScreen(
          onSignInClick = { callbackInvoked = true },
          viewModel = viewModel,
      )
    }

    composeTestRule
        .onNodeWithTag(SignUpScreenTestTags.PASS_FIELD)
        .performTextInput("draft-password")
    composeTestRule.onNodeWithTag(SignUpScreenTestTags.LOGIN_NOW_BUTTON).performClick()
    composeTestRule.onNodeWithText("Discard sign-up details?").assertIsDisplayed()
    composeTestRule.onNodeWithTag(SignUpScreenTestTags.DISCARD_CANCEL_BUTTON).performClick()
    assertFalse(callbackInvoked)

    composeTestRule.onNodeWithTag(SignUpScreenTestTags.LOGIN_NOW_BUTTON).performClick()
    composeTestRule.onNodeWithTag(SignUpScreenTestTags.DISCARD_CONFIRM_BUTTON).performClick()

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
}
