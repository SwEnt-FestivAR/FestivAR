// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.profile

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.user.User
import com.android.festivar.ui.components.offline.LocalIsOnline
import com.android.festivar.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The profile screen while the app is offline, running on Robolectric. */
@RunWith(AndroidJUnit4::class)
class ProfileScreenOfflineTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val user = User(uid = "me", name = "Ameur", surname = "Yasser")

  /** A loaded profile whose name was changed, so that it can be saved. */
  private val editedProfile = ProfileUIState(user = user, name = "Amine", surname = user.surname)

  private val isOnline = mutableStateOf(false)

  private fun setProfile() {
    composeTestRule.setContent {
      CompositionLocalProvider(LocalIsOnline provides isOnline.value) {
        AppTheme {
          ProfileScreenContent(
              uiState = editedProfile,
              onSurnameChange = {},
              onNameChange = {},
              onSaveClick = {},
              onEditProfilePictureClick = {},
              onSignOutClick = {},
              onRetryClick = {},
              onUpgradeClick = {},
          )
        }
      }
    }
  }

  /** Breaks if the profile picture can be changed offline, or stays greyed back online. */
  @Test
  fun pictureCannotBeChangedOfflineButCanBackOnline() {
    setProfile()
    val picture = composeTestRule.onNodeWithTag(ProfileScreenTestTags.EDIT_PROFILE_PICTURE_BUTTON)

    picture.assertIsNotEnabled()
    isOnline.value = true
    picture.assertIsEnabled()
  }

  /** Breaks if greying the picture offline also stops the names from being changed and saved. */
  @Test
  fun namesCanStillBeChangedAndSavedOffline() {
    setProfile()

    composeTestRule.onNodeWithTag(ProfileScreenTestTags.NAME_FIELD).assertIsEnabled()
    composeTestRule.onNodeWithTag(ProfileScreenTestTags.SURNAME_FIELD).assertIsEnabled()
    composeTestRule.onNodeWithTag(ProfileScreenTestTags.SAVE_BUTTON).assertIsEnabled()
  }
}
