// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.profile

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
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

  private val user =
      User(uid = "user-1", email = "user@example.com", name = "Lea", surname = "Roux")
  private val firebaseUser = mockk<FirebaseUser>(relaxed = true) { every { uid } returns user.uid }

  /**
   * Breaks if signing out with the profile's Sign out button is taken by the signed-in gate as an
   * unexpected sign-out, so the login would show the error message after a sign-out the user asked
   * for.
   */
  @Test
  fun theSignOutButtonEndsOnTheLoginWithoutTheUnexpectedSignOutFlag() {
    val dataRepository =
        DataRepositoryLocal(
            authRepository = FakeAuthRepository(currentUser = firebaseUser),
            usersRepository = UsersRepositoryLocal(listOf(user)),
        )
    lateinit var navController: NavHostController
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

    composeTestRule.onNodeWithTag(ProfileScreenTestTags.SIGN_OUT_BUTTON).performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      navController.currentDestination?.route == AppScreens.Login.name
    }

    assertEquals(AppScreens.Login.name, navController.currentDestination?.route)
    assertNull(
        navController.currentBackStackEntry?.savedStateHandle?.get<Boolean>(UNEXPECTED_SIGN_OUT_KEY)
    )
  }
}
