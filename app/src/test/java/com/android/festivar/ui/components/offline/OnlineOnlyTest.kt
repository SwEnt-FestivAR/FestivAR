// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.offline

import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val ACTION = "action"

@RunWith(AndroidJUnit4::class)
class OnlineOnlyTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val online = mutableStateOf(true)
  private var clicks = 0

  private fun setAction(reason: OfflineReason? = OfflineReason.NEEDS_SERVER) {
    composeTestRule.setContent {
      CompositionLocalProvider(LocalIsOnline provides online.value) {
        OnlineOnly(reason = reason) { enabled ->
          Button(onClick = { clicks++ }, enabled = enabled, modifier = Modifier.testTag(ACTION)) {
            Text("Sign in")
          }
        }
      }
    }
  }

  /** Breaks if an action that needs the server can still be clicked offline. */
  @Test
  fun offlineTheActionIsGreyedOutAndDoesNothing() {
    online.value = false
    setAction()

    composeTestRule.onNodeWithTag(ACTION).assertIsNotEnabled().performClick()

    assertEquals(0, clicks)
  }

  /** Breaks if a greyed out action does not say why. */
  @Test
  fun offlineTheReasonIsShown() {
    online.value = false
    setAction(OfflineReason.DELETE)

    composeTestRule.onNodeWithTag(OfflineTestTags.reason(OfflineReason.DELETE)).assertIsDisplayed()
  }

  /** Breaks if an action is greyed out or shows a reason while the app is online. */
  @Test
  fun onlineTheActionWorksWithoutReason() {
    setAction()

    composeTestRule.onNodeWithTag(ACTION).assertIsEnabled().performClick()

    assertEquals(1, clicks)
    composeTestRule
        .onNodeWithTag(OfflineTestTags.reason(OfflineReason.NEEDS_SERVER))
        .assertDoesNotExist()
  }

  /** Breaks if the action stays greyed out once the connection comes back. */
  @Test
  fun theActionIsEnabledAgainWhenTheConnectionComesBack() {
    online.value = false
    setAction()

    online.value = true
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(ACTION).assertIsEnabled()
    composeTestRule
        .onNodeWithTag(OfflineTestTags.reason(OfflineReason.NEEDS_SERVER))
        .assertDoesNotExist()
  }

  /** Breaks if an action greyed out without a reason shows a message, or can still be tapped. */
  @Test
  fun offlineWithoutReasonTheActionIsOnlyGreyedOut() {
    online.value = false
    setAction(reason = null)

    composeTestRule.onNodeWithTag(ACTION).assertIsNotEnabled().performClick()

    assertEquals(0, clicks)
    OfflineReason.entries.forEach {
      composeTestRule.onNodeWithTag(OfflineTestTags.reason(it)).assertDoesNotExist()
    }
  }

  /** Breaks if an action inside a part of the screen that is not redrawn misses a reconnection. */
  @Test
  fun theActionFollowsTheConnectionWhenOnlyItIsRedrawn() {
    online.value = false
    composeTestRule.setContent {
      CompositionLocalProvider(LocalIsOnline provides online.value) { ActionWithoutParameters() }
    }

    online.value = true
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(ACTION).assertIsEnabled()
  }

  /**
   * Breaks if the message does not follow a reason or a connection that changes, or a redraw loses
   * the action.
   */
  @Test
  fun theMessageFollowsTheReasonAndTheConnection() {
    var reason by mutableStateOf<OfflineReason?>(OfflineReason.DELETE)
    var isOnline by mutableStateOf(false)
    var redraws by mutableIntStateOf(0)
    composeTestRule.setContent {
      redraws.let {}
      OnlineOnly(Modifier.testTag("row"), reason, isOnline) { enabled ->
        Button(onClick = {}, enabled = enabled, modifier = Modifier.testTag(ACTION)) {
          Text(reason?.name.orEmpty())
        }
      }
    }
    val tag = { r: OfflineReason -> OfflineTestTags.reason(r) }
    composeTestRule.onNodeWithTag(tag(OfflineReason.DELETE)).assertIsDisplayed()

    redraws++
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(tag(OfflineReason.DELETE)).assertIsDisplayed()

    reason = null
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(tag(OfflineReason.DELETE)).assertDoesNotExist()

    reason = OfflineReason.NEEDS_SERVER
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(tag(OfflineReason.NEEDS_SERVER)).assertIsDisplayed()
    composeTestRule.onNodeWithTag(ACTION).assertIsNotEnabled()

    isOnline = true
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(tag(OfflineReason.NEEDS_SERVER)).assertDoesNotExist()
    composeTestRule.onNodeWithTag(ACTION).assertIsEnabled()
  }

  /** Breaks if a given [isOnline] does not win over the connection of [LocalIsOnline]. */
  @Test
  fun aGivenConnectionWinsOverTheSharedOne() {
    composeTestRule.setContent {
      CompositionLocalProvider(LocalIsOnline provides false) {
        OnlineOnly(reason = OfflineReason.NEEDS_SERVER, isOnline = true) { enabled ->
          Button(onClick = {}, enabled = enabled, modifier = Modifier.testTag(ACTION)) {}
        }
      }
    }

    composeTestRule.onNodeWithTag(ACTION).assertIsEnabled()
    composeTestRule
        .onNodeWithTag(OfflineTestTags.reason(OfflineReason.NEEDS_SERVER))
        .assertDoesNotExist()
  }
}

/** An action whose caller has no parameter, so it is not redrawn when the connection changes. */
@Composable
private fun ActionWithoutParameters() {
  OnlineOnly { enabled ->
    Button(onClick = {}, enabled = enabled, modifier = Modifier.testTag(ACTION)) {}
  }
}
