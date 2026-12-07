// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.forms

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StepperTest {
  @get:Rule val composeTestRule = createComposeRule()

  private var decreased = 0

  /** A stepper that keeps its own value, like a screen would, starting at [start]. */
  private fun setStepper(
      start: Int,
      min: Int = 1,
      max: Int = Int.MAX_VALUE,
      typeable: Boolean = false,
  ) {
    composeTestRule.setContent {
      AppTheme {
        var value by remember { mutableIntStateOf(start) }
        FestivarStepper(
            value = value,
            label = "People needed",
            onDecrease = {
              decreased++
              value--
            },
            onIncrease = { value++ },
            decreaseDescription = "Fewer",
            increaseDescription = "More",
            minValue = min,
            maxValue = max,
            typeable = typeable,
            // Like the task form: typed digits that are no number leave a value below the minimum.
            onValueChange = { value = it.toIntOrNull() ?: (min - 1) },
            modifier = Modifier.testTag(STEPPER),
            decreaseModifier = Modifier.testTag(MINUS),
            increaseModifier = Modifier.testTag(PLUS),
        )
      }
    }
  }

  private fun checkValueIs(value: Int) {
    composeTestRule
        .onNodeWithTag(STEPPER)
        .assert(
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, value.toString())
        )
    composeTestRule.onNodeWithText(value.toString()).assertIsDisplayed()
  }

  /** Breaks if the stepper loses its label or value. */
  @Test
  fun showsTheLabelAndTheValue() {
    setStepper(start = 3)

    composeTestRule.onNodeWithText("People needed").assertIsDisplayed()
    checkValueIs(3)
  }

  /** Breaks if plus does not add exactly one. */
  @Test
  fun plusAddsOneEachTime() {
    setStepper(start = 1)

    composeTestRule.onNodeWithTag(PLUS).performClick()
    checkValueIs(2)
    composeTestRule.onNodeWithTag(PLUS).performClick()
    checkValueIs(3)
  }

  /** Breaks if minus does not remove exactly one. */
  @Test
  fun minusRemovesOneEachTime() {
    setStepper(start = 3)

    composeTestRule.onNodeWithTag(MINUS).performClick()
    checkValueIs(2)
    composeTestRule.onNodeWithTag(MINUS).performClick()
    checkValueIs(1)
  }

  /**
   * Breaks if minus is enabled at the minimum or a tap on it changes the value, or plus is disabled
   * there.
   */
  @Test
  fun minusIsDisabledAtTheMinimumAndDoesNothing() {
    setStepper(start = 1)

    composeTestRule.onNodeWithTag(MINUS).assertIsNotEnabled().performClick()

    assertEquals(0, decreased)
    checkValueIs(1)
    composeTestRule.onNodeWithTag(PLUS).assertIsEnabled()
  }

  /** Breaks if minus is not enabled above the minimum, or not disabled again back at it. */
  @Test
  fun minusIsEnabledAboveTheMinimumAndDisabledAgainBackAtIt() {
    setStepper(start = 1)

    composeTestRule.onNodeWithTag(PLUS).performClick()
    composeTestRule.onNodeWithTag(MINUS).assertIsEnabled()

    composeTestRule.onNodeWithTag(MINUS).performClick()
    composeTestRule.onNodeWithTag(MINUS).assertIsNotEnabled()
  }

  /** Breaks if the stepper ignores the minimum it is given. */
  @Test
  fun theMinimumCanBeChosen() {
    setStepper(start = 5, min = 5)

    composeTestRule.onNodeWithTag(MINUS).assertIsNotEnabled()
  }

  /**
   * Breaks if plus is enabled at the maximum or a tap on it changes the value, or minus is disabled
   * there.
   */
  @Test
  fun plusIsDisabledAtTheMaximumAndDoesNothing() {
    setStepper(start = 9, max = 9)

    composeTestRule.onNodeWithTag(PLUS).assertIsNotEnabled().performClick()

    checkValueIs(9)
    composeTestRule.onNodeWithTag(MINUS).assertIsEnabled()
  }

  /** Breaks if plus is not disabled once the value reaches the maximum, or stays so below it. */
  @Test
  fun plusIsDisabledOnceTheMaximumIsReachedAndEnabledAgainBelowIt() {
    setStepper(start = 8, max = 9)

    composeTestRule.onNodeWithTag(PLUS).assertIsEnabled().performClick()
    composeTestRule.onNodeWithTag(PLUS).assertIsNotEnabled()

    composeTestRule.onNodeWithTag(MINUS).performClick()
    composeTestRule.onNodeWithTag(PLUS).assertIsEnabled()
  }

  /** Breaks if more digits can be typed than the maximum has. */
  @Test
  fun typedDigitsAreCutToTheLengthOfTheMaximum() {
    setStepper(start = 3, max = 999, typeable = true)

    composeTestRule.onNodeWithText("3").performTextReplacement("12345")

    checkValueIs(123)
  }

  /** Breaks if a typeable stepper does not take the typed digits as its value. */
  @Test
  fun typeableStepperAcceptsTypedDigits() {
    setStepper(start = 3, typeable = true)

    composeTestRule.onNodeWithText("3").performTextReplacement("8")

    checkValueIs(8)
  }

  /**
   * Breaks if a field emptied by the user is filled again with the value of its owner, so the next
   * digit lands beside a number nobody typed.
   */
  @Test
  fun anEmptiedFieldStaysEmptyWhileItsOwnerHoldsAValueBelowTheMinimum() {
    setStepper(start = 3, typeable = true)

    composeTestRule.onNodeWithText("3").performTextReplacement("")

    composeTestRule.onNode(hasSetTextAction()).assertTextEquals("")
    composeTestRule.onNodeWithTag(MINUS).assertIsNotEnabled()
  }

  /** Breaks if a value changed with a button does not replace what was typed before. */
  @Test
  fun aButtonReplacesWhatWasTyped() {
    setStepper(start = 3, typeable = true)
    composeTestRule.onNodeWithText("3").performTextReplacement("")

    composeTestRule.onNodeWithTag(PLUS).performClick()

    checkValueIs(1)
  }

  private companion object {
    const val STEPPER = "stepper"
    const val MINUS = "stepperMinus"
    const val PLUS = "stepperPlus"
  }
}
