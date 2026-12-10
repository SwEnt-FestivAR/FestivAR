// Co-authored-by: Gemini <noreply@google.com>
package com.android.festivar.ui.authentication.login

import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/**
 * Unit tests for [LoginScreen] running on Robolectric to ensure code coverage and verify error
 * clearing.
 */
@RunWith(AndroidJUnit4::class)
class LoginScreenRobolectricTest {
  @get:Rule val composeTestRule = createComposeRule()

  /**
   * Breaks if showing the error snackbar and dismissing it does not invoke clearError to remove the
   * error message in the ViewModel.
   */
  @Test
  fun errorSnackbarDismissalClearsErrorInViewModel() {
    val viewModel = LoginViewModel(DataRepositoryLocal(FakeAuthRepository()))
    composeTestRule.setContent {
      AppTheme {
        LoginScreen(
            viewModel = viewModel,
            onSignUpClick = {},
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule
        .onNodeWithTag(LoginScreenTestTags.EMAIL_INPUT)
        .performTextInput("user@example.com")
    composeTestRule.onNodeWithTag(LoginScreenTestTags.PASSWORD_INPUT).performTextInput("secret")
    composeTestRule.onNodeWithTag(LoginScreenTestTags.LOGIN_BUTTON).performClick()

    composeTestRule.onNodeWithTag(LoginScreenTestTags.ERROR_MESSAGE).assertIsDisplayed()
    composeTestRule.onNodeWithText("OK").performClick()

    shadowOf(Looper.getMainLooper()).idle()
    composeTestRule.waitForIdle()

    composeTestRule.runOnIdle { assertEquals(null, viewModel.uiState.value.errorMsg) }
  }
}
