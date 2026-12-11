// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.credentials.CredentialManager
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.connectivity.ConnectivityRepositoryLocal
import com.android.festivar.model.datarepository.DataRepositoryFirebase
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.ui.authentication.login.LoginScreenTestTags
import com.android.festivar.ui.authentication.signup.SignUpScreenTestTags
import com.android.festivar.ui.event.overview.EventsOverviewScreenTestTags
import com.google.firebase.auth.FirebaseUser
import io.mockk.every
import io.mockk.mockk
import org.junit.Rule
import org.junit.Test

class FestivARTest {
  @get:Rule val composeTestRule = createComposeRule()

  /**
   * Breaks if the app does not start on the login screen for a signed-out user, or Create account
   * does not open the sign-up screen.
   */
  @Test
  fun createsFestivARWithInitialDestination() {
    val authRepository = FakeAuthRepository(currentUser = null)

    composeTestRule.setContent {
      FestivAR(
          credentialManager = mockk(relaxed = true),
          dataRepository = DataRepositoryFirebase(authRepository = authRepository),
      )
    }
    composeTestRule.onNodeWithTag(LoginScreenTestTags.TITLE).assertIsDisplayed()

    composeTestRule
        .onNodeWithTag(LoginScreenTestTags.CREATE_ACC_BUTTON)
        .performScrollTo()
        .performClick()
    composeTestRule.onNodeWithTag(SignUpScreenTestTags.CREATE_ACC_TITLE).assertIsDisplayed()
  }

  /**
   * Breaks if losing the connection, or a redraw of the app root, takes the user away from the
   * screen they are on.
   */
  @Test
  fun theUserStaysOnTheirScreenWhenTheConnectionOrTheRootChanges() {
    val connectivity = ConnectivityRepositoryLocal()
    val credentialManager = mockk<CredentialManager>(relaxed = true)
    val dataRepository =
        DataRepositoryFirebase(authRepository = FakeAuthRepository(currentUser = null))
    var redraws by mutableIntStateOf(0)
    composeTestRule.setContent {
      redraws.let {}
      FestivAR(
          credentialManager = credentialManager,
          dataRepository = dataRepository,
          voiceNoteServices = { null },
          connectivity = connectivity,
      )
    }
    composeTestRule
        .onNodeWithTag(LoginScreenTestTags.CREATE_ACC_BUTTON)
        .performScrollTo()
        .performClick()

    // One at a time: the connection redraws FestivAR alone, the root redraws its caller.
    connectivity.setOnline(false)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(SignUpScreenTestTags.CREATE_ACC_TITLE).assertIsDisplayed()

    redraws++
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(SignUpScreenTestTags.CREATE_ACC_TITLE).assertIsDisplayed()
  }

  /** Breaks if the app sends a signed-in user to the login when it starts offline. */
  @Test
  fun aSignedInUserStartingOfflineReachesTheEventsOverview() {
    val user = mockk<FirebaseUser>(relaxed = true)
    every { user.uid } returns "offline-user"
    val dataRepository = DataRepositoryLocal(FakeAuthRepository(currentUser = user))

    composeTestRule.setContent {
      FestivAR(
          credentialManager = mockk(relaxed = true),
          dataRepository = dataRepository,
          voiceNoteServices = { null },
          connectivity = ConnectivityRepositoryLocal(online = false),
      )
    }

    composeTestRule.waitUntil(5_000) {
      composeTestRule
          .onAllNodesWithTag(EventsOverviewScreenTestTags.TITLE)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.TITLE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(LoginScreenTestTags.TITLE).assertDoesNotExist()
  }
}
