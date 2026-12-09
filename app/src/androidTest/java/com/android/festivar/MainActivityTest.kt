// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar

import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.credentials.CredentialManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.connectivity.ConnectivityRepositoryLocal
import com.android.festivar.model.datarepository.DataRepositoryFirebase
import com.android.festivar.model.offline.PendingChangesSyncProvider
import com.android.festivar.ui.authentication.login.LoginScreenTestTags
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import io.mockk.mockk
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<MainActivity>()

  /** Breaks if the main activity does not show the login screen to a signed-out user. */
  @Test
  fun rendersLoginScreen() {
    val authRepository = FakeAuthRepository(currentUser = null)

    composeTestRule.activity.setContent {
      FestivAR(
          credentialManager = mockk<CredentialManager>(relaxed = true),
          dataRepository = DataRepositoryFirebase(authRepository = authRepository),
      )
    }

    composeTestRule.onNodeWithTag(LoginScreenTestTags.TITLE).assertIsDisplayed()
  }

  /** Breaks if the app does not show the login screen when it is given every service it uses. */
  @Test
  fun rendersLoginScreen_withEveryServiceGiven() {
    composeTestRule.activity.setContent {
      FestivAR(
          context = composeTestRule.activity,
          credentialManager = mockk<CredentialManager>(relaxed = true),
          dataRepository =
              DataRepositoryFirebase(authRepository = FakeAuthRepository(currentUser = null)),
          startDestinationOverride = null,
          voiceNoteServices = { null },
          connectivity = ConnectivityRepositoryLocal(online = false),
      )
    }

    composeTestRule.onNodeWithTag(LoginScreenTestTags.TITLE).assertIsDisplayed()
  }

  /** Breaks if the app starts without the sync, so that the changes made offline are never sent. */
  @Test
  fun startsTheSyncOfTheChangesMadeOffline() {
    composeTestRule.waitForIdle()

    assertNotNull(PendingChangesSyncProvider.sync)
  }

  @After
  fun tearDown() {
    Firebase.auth.signOut()
  }

  companion object {
    @BeforeClass
    @JvmStatic
    fun signOut() {
      Firebase.auth.signOut()
    }
  }
}
