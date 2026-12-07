// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.authentication

import androidx.credentials.CredentialManager
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.android.festivar.model.datarepository.DataRepository
import com.android.festivar.navigation.AppScreens
import com.android.festivar.navigation.UNEXPECTED_SIGN_OUT_KEY
import com.android.festivar.ui.authentication.forgotpassword.ForgotPasswordScreen
import com.android.festivar.ui.authentication.forgotpassword.ForgotPasswordViewModel
import com.android.festivar.ui.authentication.login.LoginScreen
import com.android.festivar.ui.authentication.login.LoginViewModel
import com.android.festivar.ui.authentication.signup.SignUpScreen
import com.android.festivar.ui.authentication.signup.SignUpViewModel

/** The destinations of the authentication feature: login and sign up. */
fun NavGraphBuilder.authGraph(
    navController: NavHostController,
    credentialManager: CredentialManager,
    dataRepository: DataRepository,
) {
  composable(route = AppScreens.SignUp.name) {
    val navigator = SignUpNavigator(navController)
    SignUpScreen(
        viewModel = viewModel { SignUpViewModel(dataRepository) },
        onSignInClick = navigator.onSignInClick,
        onBackClick = navigator.onBackClick,
        onSignUpSuccess = navigator.onSignUpSuccess,
    )
  }
  composable(route = AppScreens.Login.name) { backStackEntry ->
    val navigator = LoginNavigator(navController)
    // Set by the signed-in gate after an unexpected sign-out. It lives in the saved state of this
    // entry, so it survives a rotation, and is cleared once shown so the message is shown once.
    val savedState = backStackEntry.savedStateHandle
    LoginScreen(
        credentialManager = credentialManager,
        viewModel = viewModel { LoginViewModel(dataRepository) },
        onSignUpClick = navigator.onSignUpClick,
        onForgotPasswordClick = navigator.onForgotPasswordClick,
        onSignedIn = navigator.onSignedIn,
        unexpectedSignOut = savedState.get<Boolean>(UNEXPECTED_SIGN_OUT_KEY) == true,
        onUnexpectedSignOutShown = { savedState[UNEXPECTED_SIGN_OUT_KEY] = false },
    )
  }
  composable(route = AppScreens.ForgotPassword.name) {
    val navigator = LoginNavigator(navController)
    ForgotPasswordScreen(
        viewModel = viewModel { ForgotPasswordViewModel(dataRepository) },
        onReturnToLogin = navigator.onReturnToLogin,
    )
  }
}
