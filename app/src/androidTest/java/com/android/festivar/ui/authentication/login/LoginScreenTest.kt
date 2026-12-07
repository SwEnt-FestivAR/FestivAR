// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Gemini <noreply@google.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.authentication.login

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.style.TextDecoration
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.ui.components.forms.CREDENTIAL_MAX_LENGTH
import com.android.festivar.ui.textColor
import com.android.festivar.ui.textDecoration
import com.android.festivar.ui.theme.AppTheme
import com.android.festivar.ui.theme.primaryLight
import com.google.firebase.auth.FirebaseUser
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LoginScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val viewModel = LoginViewModel(DataRepositoryLocal(FakeAuthRepository()))

  /**
   * Breaks if the login screen loses its title, logo, texts, fields or sign-in buttons, or shows
   * the password.
   */
  @Test
  fun displaysLoginFieldsAndMasksPassword() {
    composeTestRule.setContent {
      LoginScreen(
          viewModel = viewModel,
          onSignUpClick = {},
      )
    }

    composeTestRule.onNodeWithTag(LoginScreenTestTags.TITLE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(LoginScreenTestTags.LOGO).assertIsDisplayed()
    composeTestRule.onNodeWithTag(LoginScreenTestTags.CATCHPHRASE).assertIsDisplayed()
    composeTestRule.onNodeWithText("Every table in the right place.").assertIsDisplayed()
    composeTestRule
        .onNodeWithText("Create events and tasks, and keep everything in one place.")
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(LoginScreenTestTags.EMAIL_INPUT).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(LoginScreenTestTags.PASSWORD_INPUT)
        .assertIsDisplayed()
        .assert(SemanticsMatcher.expectValue(SemanticsProperties.Password, Unit))
    composeTestRule.onNodeWithTag(LoginScreenTestTags.LOGIN_BUTTON).assertIsDisplayed()
    composeTestRule.onNodeWithTag(LoginScreenTestTags.GOOGLE_BUTTON).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(LoginScreenTestTags.ANONYMOUS_BUTTON)
        .performScrollTo()
        .assertIsDisplayed()
  }

  /** Breaks if typing does not reach the ViewModel, or a refused sign-in shows no error. */
  @Test
  fun textInputUpdatesViewModelAndRejectedSignInShowsError() {
    composeTestRule.setContent {
      LoginScreen(
          viewModel = viewModel,
          onSignUpClick = {},
      )
    }

    composeTestRule
        .onNodeWithTag(LoginScreenTestTags.EMAIL_INPUT)
        .performTextInput("user@example.com")
    composeTestRule.onNodeWithTag(LoginScreenTestTags.PASSWORD_INPUT).performTextInput("secret")
    composeTestRule.runOnIdle {
      assertEquals("user@example.com", viewModel.uiState.value.email)
      assertEquals("secret", viewModel.uiState.value.password)
    }

    composeTestRule.onNodeWithTag(LoginScreenTestTags.LOGIN_BUTTON).performClick()

    composeTestRule.onNodeWithTag(LoginScreenTestTags.ERROR_MESSAGE).assertIsDisplayed()
    composeTestRule
        .onNodeWithText("Unable to sign in. Check your details and try again.")
        .assertIsDisplayed()
  }

  /** Breaks if the Done key on the password field does not try to sign in. */
  @Test
  fun passwordDoneImeActionSignsIn() {
    val loginViewModel = LoginViewModel(DataRepositoryLocal(FakeAuthRepository()))
    composeTestRule.setContent {
      LoginScreen(
          viewModel = loginViewModel,
          onSignUpClick = {},
      )
    }

    composeTestRule
        .onNodeWithTag(LoginScreenTestTags.EMAIL_INPUT)
        .performTextInput("user@example.com")
    composeTestRule.onNodeWithTag(LoginScreenTestTags.PASSWORD_INPUT).performTextInput("secret")
    composeTestRule.onNodeWithTag(LoginScreenTestTags.PASSWORD_INPUT).performImeAction()

    composeTestRule
        .onNodeWithText("Unable to sign in. Check your details and try again.")
        .assertIsDisplayed()
  }

  /** Breaks if Create account is not a button or does not call onSignUpClick. */
  @Test
  fun createAccountFooterUsesButtonAndNavigatesOnClick() {
    var signUpClicked = false
    val loginViewModel = LoginViewModel(DataRepositoryLocal(FakeAuthRepository()))
    composeTestRule.setContent {
      LoginScreen(
          viewModel = loginViewModel,
          onSignUpClick = { signUpClicked = true },
      )
    }

    composeTestRule
        .onNodeWithTag(LoginScreenTestTags.CREATE_ACC_BUTTON)
        .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        .performScrollTo()
        .performClick()

    composeTestRule.runOnIdle { assertTrue(signUpClicked) }
  }

  /** Breaks if Forgot password does not call onForgotPasswordClick. */
  @Test
  fun forgotPasswordButtonInvokesCallback() {
    var forgotPasswordClicked = false
    val loginViewModel = LoginViewModel(DataRepositoryLocal(FakeAuthRepository()))
    composeTestRule.setContent {
      LoginScreen(
          viewModel = loginViewModel,
          onSignUpClick = {},
          onForgotPasswordClick = { forgotPasswordClicked = true },
      )
    }

    composeTestRule.onNodeWithText("Forgot password?").performClick()

    composeTestRule.runOnIdle { assertTrue(forgotPasswordClicked) }
  }

  /** Breaks if the Google button can be tapped while another sign-in is running. */
  @Test
  fun googleSignInButtonIsDisabledWhileAnotherSignInIsLoading() {
    val authRepository = FakeAuthRepository(signInDeferred = CompletableDeferred())
    val loadingViewModel = LoginViewModel(DataRepositoryLocal(authRepository))
    composeTestRule.setContent {
      LoginScreen(
          viewModel = loadingViewModel,
          onSignUpClick = {},
      )
    }

    composeTestRule
        .onNodeWithTag(LoginScreenTestTags.EMAIL_INPUT)
        .performTextInput("user@example.com")
    composeTestRule.onNodeWithTag(LoginScreenTestTags.PASSWORD_INPUT).performTextInput("secret")
    composeTestRule.onNodeWithTag(LoginScreenTestTags.LOGIN_BUTTON).performClick()

    composeTestRule.onNodeWithTag(LoginScreenTestTags.GOOGLE_BUTTON).assertIsNotEnabled()
    authRepository.signInDeferred?.complete(
        Result.failure(UnsupportedOperationException("Not used in this UI test"))
    )
  }

  /**
   * Breaks if cancelling the anonymous warning signs in, or continuing does not sign in and call
   * onSignedIn.
   */
  @Test
  fun anonymousSignInButtonSignsIn() {
    val user = mockk<FirebaseUser>()
    val authRepository = FakeAuthRepository(signInAnonymousResult = Result.success(user))
    val loginViewModel = LoginViewModel(DataRepositoryLocal(authRepository))
    var signedIn = false

    composeTestRule.setContent {
      LoginScreen(
          viewModel = loginViewModel,
          onSignUpClick = {},
          onSignedIn = { signedIn = true },
      )
    }

    composeTestRule
        .onNodeWithTag(LoginScreenTestTags.ANONYMOUS_BUTTON)
        .performScrollTo()
        .performClick()
    composeTestRule.onNodeWithText("Cancel").performClick()
    composeTestRule.runOnIdle { assertTrue(!loginViewModel.uiState.value.isSignedIn) }

    composeTestRule
        .onNodeWithTag(LoginScreenTestTags.ANONYMOUS_BUTTON)
        .performScrollTo()
        .performClick()
    composeTestRule.onNodeWithText("Continue anyway").performClick()

    composeTestRule.runOnIdle {
      assertTrue(signedIn)
      assertTrue(loginViewModel.uiState.value.isSignedIn)
    }
  }

  /**
   * Breaks if the email or password field keeps the default limit of 80 or loses its limit of
   * CREDENTIAL_MAX_LENGTH.
   */
  @Test
  fun emailAndPasswordTakeUpToTheCredentialLimit() {
    composeTestRule.setContent { LoginScreen(viewModel = viewModel, onSignUpClick = {}) }
    val tooLong = "a".repeat(CREDENTIAL_MAX_LENGTH + 1)

    composeTestRule.onNodeWithTag(LoginScreenTestTags.EMAIL_INPUT).performTextInput(tooLong)
    composeTestRule.onNodeWithTag(LoginScreenTestTags.PASSWORD_INPUT).performTextInput(tooLong)

    composeTestRule.runOnIdle {
      assertEquals(CREDENTIAL_MAX_LENGTH, viewModel.uiState.value.email.length)
      assertEquals(CREDENTIAL_MAX_LENGTH, viewModel.uiState.value.password.length)
    }
  }

  /**
   * Breaks if the login sent here by an unexpected sign-out does not explain it in a snackbar, does
   * not tell the caller once to forget it, or hides the snackbar when the caller forgets it.
   */
  @Test
  fun anUnexpectedSignOutShowsTheMessageAndIsForgottenOnce() {
    // Plays the caller: the flag is forgotten as soon as the login says it was shown.
    var unexpectedSignOut by mutableStateOf(true)
    var shown = 0
    composeTestRule.setContent {
      LoginScreen(
          viewModel = viewModel,
          onSignUpClick = {},
          unexpectedSignOut = unexpectedSignOut,
          onUnexpectedSignOutShown = {
            shown++
            unexpectedSignOut = false
          },
      )
    }

    composeTestRule.onNodeWithTag(LoginScreenTestTags.ERROR_MESSAGE).assertIsDisplayed()
    composeTestRule.onNodeWithText(UNEXPECTED_SIGN_OUT_MESSAGE).assertIsDisplayed()
    composeTestRule.runOnIdle {
      assertEquals(1, shown)
      assertFalse(unexpectedSignOut)
    }
  }

  /** Breaks if the login shows the unexpected sign-out message when nobody asked for it. */
  @Test
  fun withoutAnUnexpectedSignOutNoMessageIsShown() {
    var shown = 0
    composeTestRule.setContent {
      LoginScreen(
          viewModel = viewModel,
          onSignUpClick = {},
          onUnexpectedSignOutShown = { shown++ },
      )
    }

    composeTestRule.onNodeWithText(UNEXPECTED_SIGN_OUT_MESSAGE).assertDoesNotExist()
    composeTestRule.runOnIdle { assertEquals(0, shown) }
  }

  /**
   * Breaks if the unexpected sign-out message comes back when the login is recreated (a rotation)
   * after it was shown.
   */
  @Test
  fun theMessageDoesNotComeBackAfterARecreation() {
    var unexpectedSignOut by mutableStateOf(true)
    var shown = 0
    val restorationTester = StateRestorationTester(composeTestRule)
    restorationTester.setContent {
      LoginScreen(
          viewModel = viewModel,
          onSignUpClick = {},
          unexpectedSignOut = unexpectedSignOut,
          onUnexpectedSignOutShown = {
            shown++
            unexpectedSignOut = false
          },
      )
    }
    composeTestRule.onNodeWithText(UNEXPECTED_SIGN_OUT_MESSAGE).assertIsDisplayed()

    restorationTester.emulateSavedInstanceStateRestore()

    composeTestRule.onNodeWithText(UNEXPECTED_SIGN_OUT_MESSAGE).assertDoesNotExist()
    composeTestRule.runOnIdle { assertEquals(1, shown) }
  }

  private companion object {
    const val UNEXPECTED_SIGN_OUT_MESSAGE =
        "An unexpected error happened and you have been signed out. Please sign in again."
  }

  /**
   * Breaks if a text link of Sign in goes back to the dark green of the container instead of the
   * primary of a text button, or if Create an account, next to the grey New here?, loses its
   * underline.
   */
  @Test
  fun textLinks_arePrimary_createAccountUnderlined() {
    composeTestRule.setContent {
      AppTheme(darkTheme = false) { LoginScreen(viewModel = viewModel, onSignUpClick = {}) }
    }

    val createAccount =
        hasText("Create an account") and
            hasAnyAncestor(hasTestTag(LoginScreenTestTags.CREATE_ACC_BUTTON))
    val forgot = composeTestRule.onNodeWithText("Forgot password?", useUnmergedTree = true)
    assertEquals(primaryLight, forgot.textColor())
    val create = composeTestRule.onNode(createAccount, useUnmergedTree = true)
    assertEquals(primaryLight, create.textColor())
    assertEquals(TextDecoration.Underline, create.textDecoration())
  }
}
