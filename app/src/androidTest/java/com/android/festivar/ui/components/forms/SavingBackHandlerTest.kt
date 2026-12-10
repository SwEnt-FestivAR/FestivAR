// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.forms

import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * The back blocker of the screens with no back of their own, above a callback that stands for the
 * normal system back: registered first, so a handler added by [SavingBackHandler] wins over it.
 */
class SavingBackHandlerTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private val saving = mutableStateOf(false)
  private var normalBackCount = 0

  @Before
  fun setUp() {
    composeTestRule.runOnUiThread {
      composeTestRule.activity.onBackPressedDispatcher.addCallback(
          object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
              normalBackCount++
            }
          }
      )
    }
    composeTestRule.setContent { SavingBackHandler(isSaving = saving.value) }
  }

  private fun pressSystemBack() {
    composeTestRule.runOnUiThread {
      composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
    }
    composeTestRule.waitForIdle()
  }

  /** Breaks if system back is taken over when no save runs. */
  @Test
  fun withoutASaveBackIsNormal() {
    pressSystemBack()

    assertEquals(1, normalBackCount)
  }

  /** Breaks if system back goes through during a save, or stays blocked once the save ends. */
  @Test
  fun duringASaveBackIsBlockedUntilItEnds() {
    saving.value = true
    composeTestRule.waitForIdle()
    pressSystemBack()
    assertEquals(0, normalBackCount)

    saving.value = false
    composeTestRule.waitForIdle()
    pressSystemBack()
    assertEquals(1, normalBackCount)
  }
}
