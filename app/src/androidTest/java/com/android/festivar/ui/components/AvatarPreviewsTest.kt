// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.ui.components

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.ui.components.people.AvatarPreview
import com.android.festivar.ui.components.people.AvatarProfilePicturePreview
import com.android.festivar.ui.components.people.AvatarTestTags
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AvatarPreviewsTest {

  @get:Rule val composeTestRule = createComposeRule()

  // Breaks if the fallback preview loses initials or the person icon.
  @Test
  fun avatarPreview_showsAllAvatarFallbacks() {
    composeTestRule.setContent { AvatarPreview() }

    composeTestRule.onNodeWithText("AK").assertIsDisplayed()
    composeTestRule.onNodeWithText("SA").assertIsDisplayed()
    composeTestRule
        .onNodeWithContentDescription("User avatar", useUnmergedTree = true)
        .assertIsDisplayed()
  }

  // Breaks if the profile-picture preview stops composing the Glide image.
  @Test
  fun profilePicturePreview_showsProfilePicture() {
    composeTestRule.setContent { AvatarProfilePicturePreview() }

    composeTestRule.onAllNodesWithTag(AvatarTestTags.PROFILE_PICTURE).assertCountEquals(1)
  }
}
