// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.people

import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.user.User
import com.android.festivar.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AvatarTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val avatarTag = "avatar"

  private val sara = User("u1", name = "Sara", surname = "Keller")

  private fun setContent(
      user: User,
      modifier: Modifier = Modifier,
      onClick: (() -> Unit)? = null,
  ) {
    composeTestRule.setContent {
      AppTheme { Avatar(user = user, modifier = modifier, onClick = onClick) }
    }
  }

  /** Breaks if the avatar does not show the first letters of the name and the surname. */
  @Test
  fun showsInitialsOfNameAndSurname() {
    setContent(User("u1", name = "Sara", surname = "Keller"))
    composeTestRule.onNodeWithText("SK").assertIsDisplayed()
  }

  /** Breaks if a user without a surname does not get the first two letters of the name. */
  @Test
  fun showsFirstTwoLettersOfNameWithoutSurname() {
    setContent(User("u1", name = "Sara"))
    composeTestRule.onNodeWithText("SA").assertIsDisplayed()
  }

  /** Breaks if a user without a name does not get the first two letters of the surname. */
  @Test
  fun showsFirstTwoLettersOfSurnameWithoutName() {
    setContent(User("u1", surname = "Keller"))
    composeTestRule.onNodeWithText("KE").assertIsDisplayed()
  }

  /** Breaks if a user without a name and surname does not get the person icon. */
  @Test
  fun showsPersonIconWithoutNameAndSurname() {
    setContent(User("u1", name = " ", surname = ""))
    composeTestRule
        .onNodeWithTag(AvatarTestTags.PERSON_ICON, useUnmergedTree = true)
        .assertIsDisplayed()
  }

  /** Breaks if clicking the avatar does not call onClick once. */
  @Test
  fun clickingCallsOnClick() {
    var clicks = 0
    setContent(User("u1", name = "Sara", surname = "Keller"), onClick = { clicks++ })

    composeTestRule.onNodeWithText("SK").performClick()

    assertEquals(1, clicks)
  }

  /** Breaks if the avatar ignores the modifier it is given. */
  @Test
  fun appliesModifier() {
    setContent(sara, modifier = Modifier.testTag(avatarTag))
    composeTestRule.onNodeWithTag(avatarTag).assertIsDisplayed()
  }

  /** Breaks if the avatar is not 32.dp large when the modifier sets no size. */
  @Test
  fun hasDefaultSizeWithoutSizeInModifier() {
    setContent(sara, modifier = Modifier.testTag(avatarTag))
    composeTestRule
        .onNodeWithTag(avatarTag)
        .assertWidthIsEqualTo(32.dp)
        .assertHeightIsEqualTo(32.dp)
  }

  /** Breaks if a size in the modifier does not replace the default size. */
  @Test
  fun sizeInModifierReplacesDefaultSize() {
    setContent(sara, modifier = Modifier.testTag(avatarTag).size(80.dp))
    composeTestRule
        .onNodeWithTag(avatarTag)
        .assertWidthIsEqualTo(80.dp)
        .assertHeightIsEqualTo(80.dp)
  }

  /** Breaks if the avatar is no longer clickable when a modifier is given. */
  @Test
  fun clickingWithModifierCallsOnClick() {
    var clicks = 0
    setContent(sara, modifier = Modifier.testTag(avatarTag), onClick = { clicks++ })

    composeTestRule.onNodeWithTag(avatarTag).performClick()

    assertEquals(1, clicks)
  }
}
