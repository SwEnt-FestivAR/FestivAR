// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.ui.components.offline.LocalIsOnline
import com.android.festivar.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The image area of the event forms while the app is offline, running on Robolectric. */
@RunWith(AndroidJUnit4::class)
class EventFormImageOfflineTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val isOnline = mutableStateOf(false)

  private fun setImage(imageUrl: String?) {
    composeTestRule.setContent {
      CompositionLocalProvider(LocalIsOnline provides isOnline.value) {
        AppTheme {
          EventFormImage(
              imageUrl = imageUrl,
              isSaving = false,
              onPickImage = {},
              onDeleteImage = {},
          )
        }
      }
    }
  }

  /** Breaks if an image can be chosen for an event offline, or not once back online. */
  @Test
  fun addingAnImageIsGreyedOfflineAndEnabledBackOnline() {
    setImage(imageUrl = null)
    val add = composeTestRule.onNodeWithTag(EventFormTestTags.IMAGE_SELECT_BUTTON)

    add.assertIsNotEnabled()
    isOnline.value = true
    add.assertIsEnabled()
  }

  /** Breaks if the image of an event can be removed offline, or not once back online. */
  @Test
  fun removingTheImageIsGreyedOfflineAndEnabledBackOnline() {
    setImage(imageUrl = "https://example.com/event.png")
    val delete = composeTestRule.onNodeWithTag(EventFormTestTags.DELETE_IMAGE_BUTTON)

    delete.assertIsNotEnabled()
    isOnline.value = true
    delete.assertIsEnabled()
  }
}
