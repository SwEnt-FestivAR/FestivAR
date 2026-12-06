// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.ui.components.actions

import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.android.festivar.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4

@RunWith(AndroidJUnit4::class)
class ActionGuardTest {
  @get:Rule val composeTestRule = createComposeRule()

  /** Breaks if repeated taps run an async action more than once while it is running. */
  @Test
  fun repeatedTapRunsActionOnce() {
    var isRunning by mutableStateOf(false)
    var count = 0

    composeTestRule.setContent {
      AppTheme {
        val guarded =
            rememberActionGuard(isRunning) {
              count++
            }
        Button(onClick = guarded) { Text("Act") }
        Button(onClick = { isRunning = true }) { Text("Run") }
        Button(onClick = { isRunning = false }) { Text("Stop") }
      }
    }

    composeTestRule.onNodeWithText("Act").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.runOnIdle { assertEquals(1, count) }

    composeTestRule.onNodeWithText("Run").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Act").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.runOnIdle { assertEquals(1, count) }

    composeTestRule.onNodeWithText("Stop").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Act").performClick()
    composeTestRule.runOnIdle { assertEquals(2, count) }
  }
}
