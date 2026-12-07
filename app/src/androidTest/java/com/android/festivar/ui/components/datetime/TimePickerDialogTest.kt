// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.datetime

import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.ui.hasPixelNear
import com.android.festivar.ui.textColor
import com.android.festivar.ui.theme.AppTheme
import com.android.festivar.ui.theme.onPrimaryContainerLight
import com.android.festivar.ui.theme.onPrimaryLight
import com.android.festivar.ui.theme.onSurfaceVariantLight
import com.android.festivar.ui.theme.primaryLight
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TimePickerDialogTest {
  @get:Rule val composeTestRule = createComposeRule()

  private var pickedTime: LocalTime? = null
  private var dismissals = 0

  private fun showTimeDialog(initial: LocalTime?) {
    composeTestRule.setContent {
      AppTheme {
        FestivarTimePickerDialog(
            initial = initial,
            onConfirm = { pickedTime = it },
            onDismiss = { dismissals++ },
        )
      }
    }
  }

  /** Breaks if OK does not confirm the 09:00 default when no initial time is given. */
  @Test
  fun timeDialog_withoutInitialTime_proposesNineOClock() {
    showTimeDialog(initial = null)
    composeTestRule.onNodeWithText("OK").performClick()
    assertEquals(LocalTime.of(9, 0), pickedTime)
  }

  /** Breaks if OK changes the initial time, minutes included. */
  @Test
  fun timeDialog_confirmsTheInitialTime() {
    showTimeDialog(initial = LocalTime.of(14, 35))
    composeTestRule.onNodeWithText("OK").performClick()
    assertEquals(LocalTime.of(14, 35), pickedTime)
  }

  /** Breaks if Cancel on the time dialog does not only dismiss it, or calls onConfirm. */
  @Test
  fun timeDialog_cancelOnlyDismisses() {
    showTimeDialog(initial = LocalTime.of(14, 35))
    composeTestRule.onNodeWithText("Cancel").performClick()
    assertEquals(1, dismissals)
    assertNull(pickedTime)
  }

  /**
   * Breaks if Cancel keeps the colour of OK instead of stepping back to onSurfaceVariant, or if OK
   * is not primary.
   */
  @Test
  fun timeDialog_okIsPrimary_andCancelStepsBack() {
    composeTestRule.setContent {
      AppTheme(darkTheme = false) {
        FestivarTimePickerDialog(initial = LocalTime.of(14, 35), onConfirm = {}, onDismiss = {})
      }
    }

    val label = { text: String -> composeTestRule.onNodeWithText(text, useUnmergedTree = true) }
    assertEquals(primaryLight, label("OK").textColor())
    assertEquals(onSurfaceVariantLight, label("Cancel").textColor())
  }

  /**
   * Breaks if the clock hand and selector go back to the dark green of the container instead of
   * primary, or if the selected number is not onPrimary on the selector.
   */
  @Test
  fun timeDialog_clockHandIsPrimary_withTheNumberInOnPrimary() {
    composeTestRule.setContent {
      AppTheme(darkTheme = false) {
        FestivarTimePickerDialog(initial = LocalTime.of(18, 0), onConfirm = {}, onDismiss = {})
      }
    }

    val dialog = composeTestRule.onNode(isDialog()).captureToImage().toPixelMap()
    val lowerHalf = dialog.height / 2 until dialog.height
    assertFalse(dialog.hasPixelNear(onPrimaryContainerLight, lowerHalf))
    assertTrue(dialog.hasPixelNear(onPrimaryLight, lowerHalf))
  }
}
