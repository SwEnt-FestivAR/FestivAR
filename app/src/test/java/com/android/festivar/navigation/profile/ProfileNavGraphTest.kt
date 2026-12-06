// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.profile

import android.content.Context
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.R
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepositoryLocal
import com.android.festivar.navigation.AppScreens
import com.android.festivar.navigation.UNEXPECTED_SIGN_OUT_KEY
import com.android.festivar.ui.profile.ProfileScreenTestTags
import com.android.festivar.ui.theme.AppTheme
import com.google.firebase.auth.FirebaseUser
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProfileNavGraphTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val context = ApplicationProvider.getApplicationContext<Context>()

  private val user =
      User(uid = "user-1", email = "user@example.com", name = "Lea", surname = "Roux")

  private lateinit var navController: NavHostController
  private lateinit var authRepository: FakeAuthRepository

  /** Opens the profile route for [user], signed in as anonymous when [anonymous] is true. */
  private fun openProfile(anonymous: Boolean = false) {
    val firebaseUser =
        mockk<FirebaseUser>(relaxed = true) {
          every { uid } returns user.uid
          every { isAnonymous } returns anonymous
        }
    authRepository = FakeAuthRepository(currentUser = firebaseUser)
    val dataRepository =
        DataRepositoryLocal(
            authRepository = authRepository,
            usersRepository = UsersRepositoryLocal(listOf(user)),
        )
    composeTestRule.setContent {
      AppTheme {
        navController = rememberNavController()
        NavHost(navController, startDestination = AppScreens.Profile.name) {
          profileGraph(navController, dataRepository)
          composable(AppScreens.Login.name) {}
        }
      }
    }
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule
          .onAllNodesWithTag(ProfileScreenTestTags.SIGN_OUT_BUTTON)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
  }

  /** Waits until the route reaches the login screen. */
  private fun waitForTheLogin() {
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      navController.currentDestination?.route == AppScreens.Login.name
    }
  }

  /** The unexpected sign-out flag left on the current entry, or null when there is none. */
  private fun unexpectedSignOutFlag(): Boolean? =
      navController.currentBackStackEntry?.savedStateHandle?.get<Boolean>(UNEXPECTED_SIGN_OUT_KEY)

  /**
   * Breaks if signing out with the profile's Sign out button is taken by the signed-in gate as an
   * unexpected sign-out, so the login would show the error message after a sign-out the user asked
   * for.
   */
  @Test
  fun theSignOutButtonEndsOnTheLoginWithoutTheUnexpectedSignOutFlag() {
    openProfile()

    composeTestRule.onNodeWithTag(ProfileScreenTestTags.SIGN_OUT_BUTTON).performClick()
    waitForTheLogin()

    assertEquals(AppScreens.Login.name, navController.currentDestination?.route)
    assertNull(unexpectedSignOutFlag())
  }

  /**
   * Breaks if an anonymous user's confirmed sign-out is taken by the signed-in gate as an
   * unexpected sign-out, so the login would show the error message after a sign-out they asked for.
   */
  @Test
  fun aConfirmedAnonymousSignOutEndsOnTheLoginWithoutTheUnexpectedSignOutFlag() {
    openProfile(anonymous = true)

    composeTestRule.onNodeWithTag(ProfileScreenTestTags.SIGN_OUT_BUTTON).performClick()
    composeTestRule
        .onNodeWithText(context.getString(R.string.action_continue_anyway))
        .performClick()
    waitForTheLogin()

    assertNull(unexpectedSignOutFlag())
  }

  /**
   * Breaks if the profile route takes every sign-out as expected, so a sign-out the user did not
   * ask for while the profile is open (an account disabled, a session that expires) reaches the
   * login without the message.
   */
  @Test
  fun aSignOutWithoutTheButtonWhileTheProfileIsOpenTellsTheLoginItWasUnexpected() {
    openProfile()

    composeTestRule.runOnUiThread { authRepository.setCurrentUser(null) }
    waitForTheLogin()

    assertEquals(true, unexpectedSignOutFlag())
  }

  /**
   * Breaks if cancelling the anonymous sign-out warning already marks the sign-out as expected, so
   * a later sign-out the user did not ask for reaches the login without the message.
   */
  @Test
  fun aCancelledAnonymousSignOutDoesNotMakeALaterSignOutExpected() {
    openProfile(anonymous = true)

    composeTestRule.onNodeWithTag(ProfileScreenTestTags.SIGN_OUT_BUTTON).performClick()
    composeTestRule.onNodeWithText(context.getString(R.string.action_cancel)).performClick()
    composeTestRule.runOnUiThread { authRepository.setCurrentUser(null) }
    waitForTheLogin()

    assertEquals(true, unexpectedSignOutFlag())
  }
}
