// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.authentication

import androidx.navigation.NavHostController
import androidx.navigation.NavOptionsBuilder
import androidx.navigation.navOptions
import com.android.festivar.navigation.AppScreens
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LoginNavigatorTest {
  private val navController = mockk<NavHostController>(relaxed = true)
  private val navigator = LoginNavigator(navController)

  /** Breaks if Create account does not open the sign-up route. */
  @Test
  fun signUpClickNavigatesToSignUp() {
    navigator.onSignUpClick()

    verify { navController.navigate(AppScreens.SignUp.name) }
  }

  /** Breaks if Forgot password does not open its route. */
  @Test
  fun forgotPasswordClickNavigatesToForgotPassword() {
    navigator.onForgotPasswordClick()

    verify { navController.navigate(AppScreens.ForgotPassword.name) }
  }

  /** Breaks if returning to login does not pop back to the login route. */
  @Test
  fun returnToLoginPopsBackToLogin() {
    navigator.onReturnToLogin()

    verify { navController.popBackStack(AppScreens.Login.name, inclusive = false) }
  }

  /**
   * Breaks if signing in does not open the events overview with the whole graph popped, so back
   * could return to login.
   */
  @Test
  fun signedInNavigatesToEventsOverview() {
    val options = slot<NavOptionsBuilder.() -> Unit>()

    navigator.onSignedIn()

    verify { navController.navigate(AppScreens.EventsOverview.name, capture(options)) }
    val navOptions = navOptions(options.captured)
    assertEquals(navController.graph.id, navOptions.popUpToId)
    assertTrue(navOptions.isPopUpToInclusive())
  }
}
