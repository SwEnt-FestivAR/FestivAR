// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.authentication

import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.credentials.CredentialManager
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.navigation.AppScreens
import com.android.festivar.navigation.RequireSignedIn
import com.android.festivar.navigation.UNEXPECTED_SIGN_OUT_KEY
import com.android.festivar.ui.authentication.login.LoginScreenTestTags
import com.android.festivar.ui.theme.AppTheme
import com.google.firebase.auth.FirebaseUser
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AuthNavGraphTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val startRoute = "start"
  private val routeThatNeedsAUser = "needsAUser"
  private lateinit var navController: NavHostController
  private lateinit var authRepository: FakeAuthRepository

  /**
   * Shows the authentication graph next to a route behind the signed-in gate, starting on
   * [startDestination], with [user] signed in.
   */
  private fun show(user: FirebaseUser?, startDestination: String = startRoute) {
    authRepository = FakeAuthRepository(currentUser = user)
    val dataRepository = DataRepositoryLocal(authRepository = authRepository)
    composeTestRule.setContent {
      AppTheme {
        navController = rememberNavController()
        NavHost(navController, startDestination = startDestination) {
          composable(startRoute) {}
          composable(routeThatNeedsAUser) {
            RequireSignedIn(navController, dataRepository) { Text(it.uid) }
          }
          authGraph(navController, mockk<CredentialManager>(relaxed = true), dataRepository)
        }
      }
    }
  }

  /** Opens the gated route, then signs the user out while it is open. */
  private fun signOutOnTheGatedRoute() {
    show(mockk<FirebaseUser> { every { uid } returns "user-1" })
    composeTestRule.runOnIdle { navController.navigate(routeThatNeedsAUser) }
    composeTestRule.waitForIdle()
    composeTestRule.runOnUiThread { authRepository.setCurrentUser(null) }
  }

  private fun waitForTheMessage() {
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule
          .onAllNodesWithText(UNEXPECTED_SIGN_OUT_MESSAGE)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
  }

  /**
   * Breaks if the login reached after an unexpected sign-out does not read the gate's flag, so the
   * user is not told why they are back on the login.
   */
  @Test
  fun anUnexpectedSignOutShowsTheMessageOnTheLogin() {
    signOutOnTheGatedRoute()

    waitForTheMessage()
    assertEquals(AppScreens.Login.name, navController.currentDestination?.route)
    composeTestRule.onNodeWithTag(LoginScreenTestTags.ERROR_MESSAGE).assertExists()
  }

  /** Breaks if the login does not clear the gate's flag once the message is shown. */
  @Test
  fun theFlagIsClearedOnceTheMessageIsShown() {
    signOutOnTheGatedRoute()

    waitForTheMessage()
    composeTestRule.runOnIdle {
      assertEquals(
          false,
          navController.currentBackStackEntry
              ?.savedStateHandle
              ?.get<Boolean>(UNEXPECTED_SIGN_OUT_KEY),
      )
    }
  }

  /**
   * Breaks if the message comes back when the user returns to the login later, after leaving it for
   * the sign-up screen.
   */
  @Test
  fun returningToTheLoginLaterDoesNotShowTheMessageAgain() {
    signOutOnTheGatedRoute()
    waitForTheMessage()

    composeTestRule.runOnIdle { navController.navigate(AppScreens.SignUp.name) }
    composeTestRule.waitForIdle()
    composeTestRule.runOnIdle { navController.popBackStack(AppScreens.Login.name, false) }
    composeTestRule.waitForIdle()

    assertEquals(AppScreens.Login.name, navController.currentDestination?.route)
    composeTestRule.onNodeWithText(UNEXPECTED_SIGN_OUT_MESSAGE).assertDoesNotExist()
  }

  /** Breaks if the login shows the message when the app starts on it with nobody signed in. */
  @Test
  fun theLoginOpenedWithoutTheFlagShowsNoMessage() {
    show(user = null, startDestination = AppScreens.Login.name)
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(LoginScreenTestTags.TITLE).assertExists()
    composeTestRule.onNodeWithText(UNEXPECTED_SIGN_OUT_MESSAGE).assertDoesNotExist()
  }

  private companion object {
    const val UNEXPECTED_SIGN_OUT_MESSAGE =
        "An unexpected error happened and you have been signed out. Please sign in again."
  }
}
