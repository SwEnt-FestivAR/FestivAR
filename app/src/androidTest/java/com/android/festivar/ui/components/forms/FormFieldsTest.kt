// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.forms

import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.ui.hasPixelNear
import com.android.festivar.ui.isNear
import com.android.festivar.ui.textColor
import com.android.festivar.ui.theme.AppTheme
import com.android.festivar.ui.theme.primaryLight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FormFieldsTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val fieldTag = "field"

  /** Breaks if the text field does not show the value it is given or its label. */
  @Test
  fun textField_showsItsLabelAndValue() {
    composeTestRule.setContent {
      AppTheme {
        FestivarTextField(
            value = "Run power to stage",
            onValueChange = {},
            label = "Title",
            modifier = Modifier.testTag(fieldTag),
        )
      }
    }

    composeTestRule.onNodeWithTag(fieldTag).assertIsDisplayed()
    composeTestRule.onNodeWithTag(fieldTag).assertTextContains("Run power to stage")
    composeTestRule.onNodeWithText("Title").assertIsDisplayed()
  }

  /**
   * Breaks if typing does not call onValueChange with the new text, or the field does not show it.
   */
  @Test
  fun textField_reportsTypedTextAndShowsIt() {
    var typed = ""
    composeTestRule.setContent {
      AppTheme {
        var value by remember { mutableStateOf("") }
        FestivarTextField(
            value = value,
            onValueChange = {
              value = it
              typed = it
            },
            label = "Title",
            modifier = Modifier.testTag(fieldTag),
        )
      }
    }

    composeTestRule.onNodeWithTag(fieldTag).performTextInput("abc")

    assertEquals("abc", typed)
    composeTestRule.onNodeWithTag(fieldTag).assertTextContains("abc")
  }

  /**
   * Breaks if a field with a PasswordVisualTransformation is not a password field, exposing its
   * text.
   */
  @Test
  fun textField_withAPasswordTransformation_isMarkedAsAPasswordField() {
    composeTestRule.setContent {
      AppTheme {
        FestivarTextField(
            value = "secret",
            onValueChange = {},
            label = "Password",
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.testTag(fieldTag),
        )
      }
    }

    composeTestRule
        .onNodeWithTag(fieldTag)
        .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password))
  }

  /** Breaks if a regular field is treated as a password field. */
  @Test
  fun textField_withoutATransformation_isNotAPasswordField() {
    composeTestRule.setContent {
      AppTheme {
        FestivarTextField(
            value = "visible",
            onValueChange = {},
            label = "Title",
            modifier = Modifier.testTag(fieldTag),
        )
      }
    }

    composeTestRule
        .onNodeWithTag(fieldTag)
        .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Password))
  }

  /** Breaks if the trailing icon of the field can no longer be clicked. */
  @Test
  fun textField_trailingIconIsInteractive() {
    var clicks = 0
    composeTestRule.setContent {
      AppTheme {
        FestivarTextField(
            value = "",
            onValueChange = {},
            label = "Password",
            trailingIcon = {
              IconButton(onClick = { clicks++ }, modifier = Modifier.testTag("trailing")) {
                Text("show")
              }
            },
        )
      }
    }

    composeTestRule.onNodeWithTag("trailing").performClick()
    composeTestRule.waitForIdle()

    assertEquals(1, clicks)
  }

  /** Breaks if typing past maxLength reports or shows more than the first maxLength characters. */
  @Test
  fun textField_cutsTypedTextAtMaxLength() {
    var typed = ""
    composeTestRule.setContent {
      AppTheme {
        var value by remember { mutableStateOf("") }
        FestivarTextField(
            value = value,
            onValueChange = {
              value = it
              typed = it
            },
            label = "Title",
            maxLength = 5,
            modifier = Modifier.testTag(fieldTag),
        )
      }
    }

    composeTestRule.onNodeWithTag(fieldTag).performTextInput("abcdefgh")

    assertEquals("abcde", typed)
    composeTestRule.onNodeWithTag(fieldTag).assertTextContains("abcde")
  }

  /**
   * Breaks if typing in the middle of a full field is accepted and cuts the end of the text
   * instead.
   */
  @Test
  fun textField_whenFull_refusesTextAddedInTheMiddle() {
    var typed = "abcde"
    composeTestRule.setContent {
      AppTheme {
        var value by remember { mutableStateOf(typed) }
        FestivarTextField(
            value = value,
            onValueChange = {
              value = it
              typed = it
            },
            label = "Title",
            maxLength = 5,
            modifier = Modifier.testTag(fieldTag),
        )
      }
    }

    composeTestRule.onNodeWithTag(fieldTag).performTextInputSelection(TextRange(2))
    composeTestRule.onNodeWithTag(fieldTag).performTextInput("X")

    assertEquals("abcde", typed)
    composeTestRule.onNodeWithTag(fieldTag).assertTextContains("abcde")
  }

  /** Breaks if a field without maxLength does not stop at DEFAULT_MAX_LENGTH. */
  @Test
  fun textField_byDefault_stopsAtTheDefaultMaxLength() {
    var typed = ""
    composeTestRule.setContent {
      AppTheme {
        var value by remember { mutableStateOf("") }
        FestivarTextField(
            value = value,
            onValueChange = {
              value = it
              typed = it
            },
            label = "Title",
            modifier = Modifier.testTag(fieldTag),
        )
      }
    }

    composeTestRule.onNodeWithTag(fieldTag).performTextInput("a".repeat(DEFAULT_MAX_LENGTH + 5))

    assertEquals(DEFAULT_MAX_LENGTH, typed.length)
  }

  /** Breaks if the counter does not show length/maxLength or does not follow what is typed. */
  @Test
  fun textField_withACounter_showsTheLengthAndUpdatesWhileTyping() {
    composeTestRule.setContent {
      AppTheme {
        var value by remember { mutableStateOf("abc") }
        FestivarTextField(
            value = value,
            onValueChange = { value = it },
            label = "Description",
            showCounter = true,
            modifier = Modifier.testTag(fieldTag),
        )
      }
    }
    val counter =
        composeTestRule.onNodeWithTag(FestivarTextFieldTestTags.COUNTER, useUnmergedTree = true)

    counter.assertIsDisplayed().assertTextEquals("3/${DEFAULT_MAX_LENGTH}")

    composeTestRule.onNodeWithTag(fieldTag).performTextInput("de")

    counter.assertTextEquals("5/${DEFAULT_MAX_LENGTH}")
  }

  /** Breaks if a field without showCounter shows a counter. */
  @Test
  fun textField_byDefault_hasNoCounter() {
    composeTestRule.setContent {
      AppTheme {
        FestivarTextField(
            value = "abc",
            onValueChange = {},
            label = "Title",
            modifier = Modifier.testTag(fieldTag),
        )
      }
    }

    composeTestRule
        .onNodeWithTag(FestivarTextFieldTestTags.COUNTER, useUnmergedTree = true)
        .assertDoesNotExist()
  }

  /** Breaks if the picker field does not show the value it is given. */
  @Test
  fun pickerField_showsItsValue() {
    composeTestRule.setContent {
      AppTheme {
        FestivarPickerField(
            value = "Sat 17 Oct",
            label = "Start date",
            onClick = {},
            modifier = Modifier.testTag(fieldTag),
        )
      }
    }

    composeTestRule.onNodeWithTag(fieldTag).assertTextContains("Sat 17 Oct")
  }

  /** Breaks if tapping the picker field does not call onClick exactly once. */
  @Test
  fun pickerField_callsOnClickWhenTapped() {
    var clicks = 0
    composeTestRule.setContent {
      AppTheme {
        FestivarPickerField(
            value = "",
            label = "Start date",
            onClick = { clicks++ },
            modifier = Modifier.testTag(fieldTag),
        )
      }
    }

    composeTestRule.onNodeWithTag(fieldTag).performClick()
    composeTestRule.waitForIdle()

    assertEquals(1, clicks)
  }

  /** Breaks if a picker field in error is not marked invalid for accessibility services. */
  @Test
  fun pickerField_withAnError_isMarkedAsInvalid() {
    composeTestRule.setContent {
      AppTheme {
        FestivarPickerField(
            value = "",
            label = "Start date",
            onClick = {},
            isError = true,
            modifier = Modifier.testTag(fieldTag),
        )
      }
    }

    composeTestRule
        .onNodeWithTag(fieldTag)
        .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Error))
  }

  /** Breaks if a picker field without an error is marked invalid. */
  @Test
  fun pickerField_withoutAnError_isNotMarkedAsInvalid() {
    composeTestRule.setContent {
      AppTheme {
        FestivarPickerField(
            value = "",
            label = "Start date",
            onClick = {},
            modifier = Modifier.testTag(fieldTag),
        )
      }
    }

    composeTestRule
        .onNodeWithTag(fieldTag)
        .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Error))
  }

  /** Breaks if a field holding more than maxLength is not marked invalid on its own. */
  @Test
  fun textField_holdingMoreThanMaxLength_isMarkedAsInvalid() {
    composeTestRule.setContent {
      AppTheme {
        FestivarTextField(
            value = "abcdef",
            onValueChange = {},
            label = "Title",
            maxLength = 5,
            modifier = Modifier.testTag(fieldTag),
        )
      }
    }

    composeTestRule
        .onNodeWithTag(fieldTag)
        .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Error))
  }

  /** Breaks if a field holding exactly maxLength characters is marked invalid. */
  @Test
  fun textField_atMaxLength_isNotMarkedAsInvalid() {
    composeTestRule.setContent {
      AppTheme {
        FestivarTextField(
            value = "abcde",
            onValueChange = {},
            label = "Title",
            maxLength = 5,
            modifier = Modifier.testTag(fieldTag),
        )
      }
    }

    composeTestRule
        .onNodeWithTag(fieldTag)
        .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Error))
  }

  /** Breaks if the error line does not show exactly the message it is given. */
  @Test
  fun fieldError_showsItsMessage() {
    composeTestRule.setContent {
      AppTheme {
        FestivarFieldError(
            message = "Title cannot be empty",
            modifier = Modifier.testTag("error"),
        )
      }
    }

    composeTestRule.onNodeWithTag("error").assertIsDisplayed()
    composeTestRule.onNodeWithTag("error").assertTextEquals("Title cannot be empty")
  }

  /**
   * Breaks if a focused field takes an accent of its own again for its border or its label, such as
   * the dark green of the container, instead of the theme's primary.
   */
  @Test
  fun focusedField_isOutlinedAndLabelledInPrimary() {
    composeTestRule.setContent {
      AppTheme(darkTheme = false) {
        FestivarTextField(
            value = "",
            onValueChange = {},
            label = "Title",
            modifier = Modifier.testTag(fieldTag),
        )
      }
    }

    composeTestRule.onNodeWithTag(fieldTag).performClick()
    composeTestRule.waitForIdle()

    val label = composeTestRule.onNodeWithText("Title", useUnmergedTree = true)
    assertTrue(label.textColor().isNear(primaryLight))
    val image = composeTestRule.onNodeWithTag(fieldTag).captureToImage().toPixelMap()
    assertTrue(image.hasPixelNear(primaryLight, rows = image.height - 2 until image.height))
  }
}
