// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.forms

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** The height of the save button. */
private val SaveButtonHeight = 52.dp

/** The radius of the corners of the save button. */
private val SaveButtonCornerRadius = 12.dp

/** The space between the save button and the edges of the screen. */
private val SaveButtonHorizontalPadding = 16.dp

/** The space above and below the save button. */
private val SaveButtonVerticalPadding = 12.dp

/** The size of the spinner shown in the save button while the form is saved. */
private val SavingSpinnerSize = 16.dp

/** The width of the line of that spinner. */
private val SavingSpinnerStroke = 2.dp

/**
 * The test tags of the bars of a form.
 *
 * @property title The title of the top bar.
 * @property backButton The back button of the top bar.
 * @property submitButton The save button.
 * @property saveError The error line above the save button.
 * @property savingIndicator The spinner in the save button, or null for a form that shows none.
 */
data class FormBarTags(
    val title: String,
    val backButton: String,
    val submitButton: String,
    val saveError: String,
    val savingIndicator: String? = null,
)

/** The top bar of a form: the back button, with its description, and the title. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormTopBar(
    @StringRes title: Int,
    @StringRes backDescription: Int,
    tags: FormBarTags,
    onBack: () -> Unit,
) {
  TopAppBar(
      title = {
        Text(
            text = stringResource(title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.testTag(tags.title),
        )
      },
      navigationIcon = {
        IconButton(onClick = onBack, modifier = Modifier.testTag(tags.backButton)) {
          Icon(
              imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
              contentDescription = stringResource(backDescription),
          )
        }
      },
      colors =
          TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
  )
}

/**
 * The bottom bar of a form: the error line of a failed save above the save button, which shows a
 * spinner while saving when [FormBarTags.savingIndicator] is set.
 *
 * @param submit The text of the button.
 * @param canSubmit Whether the button can be pressed.
 * @param errorMsg The string resource of the error shown above the button, or null for none.
 * @param buttonPadding The space around the button. A parent with margins of its own passes none.
 */
@Composable
fun FormSaveBar(
    @StringRes submit: Int,
    canSubmit: Boolean,
    @StringRes errorMsg: Int?,
    tags: FormBarTags,
    onSubmit: () -> Unit,
    isSaving: Boolean = false,
    buttonPadding: PaddingValues =
        PaddingValues(
            horizontal = SaveButtonHorizontalPadding,
            vertical = SaveButtonVerticalPadding,
        ),
) {
  Column {
    errorMsg?.let {
      FestivarFieldError(
          message = stringResource(it),
          modifier = Modifier.testTag(tags.saveError),
      )
    }
    Button(
        onClick = onSubmit,
        enabled = canSubmit,
        modifier =
            Modifier.fillMaxWidth()
                .padding(buttonPadding)
                .height(SaveButtonHeight)
                .testTag(tags.submitButton),
        shape = RoundedCornerShape(SaveButtonCornerRadius),
        // As in Figma, the disabled button is the beige of the hairlines with dark text; Material
        // would draw it grey with faded text.
        colors =
            ButtonDefaults.buttonColors(
                disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                disabledContentColor = MaterialTheme.colorScheme.onSurface,
            ),
    ) {
      if (isSaving && tags.savingIndicator != null) {
        CircularProgressIndicator(
            modifier = Modifier.size(SavingSpinnerSize).testTag(tags.savingIndicator),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            strokeWidth = SavingSpinnerStroke,
        )
      } else {
        Text(text = stringResource(submit), style = MaterialTheme.typography.labelLarge)
      }
    }
  }
}

/**
 * The modifier of the column that holds the fields of a form, below its top bar: it fills the
 * screen, scrolls, and keeps the fields [fieldsPadding] away from the edges.
 *
 * @param padding The padding of the scaffold, so the column stays between its bars.
 */
@Composable
fun Modifier.formColumn(padding: PaddingValues, fieldsPadding: PaddingValues): Modifier =
    fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(fieldsPadding)
