// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import com.android.festivar.ui.components.forms.FestivarFieldError

/** The space between the edges of the screen and the fields or the button of an event form. */
private val EventFormEdgePadding = 12.dp

/** The space above and below the button of an event form. */
private val EventFormButtonVerticalPadding = 12.dp

/** The height of the button of an event form. */
private val EventFormButtonHeight = 48.dp

/** The corner radius of the button of an event form. */
private val EventFormButtonCornerRadius = 8.dp

/** The size of the spinner shown in the button while the form is saved. */
private val EventFormSavingSpinnerSize = 16.dp

/** The width of the line of that spinner. */
private val EventFormSavingSpinnerStroke = 2.dp

/**
 * The test tags of the parts of an event form around its fields, which each screen sets for itself.
 *
 * @property title The title in the top bar.
 * @property back The back button of the top bar.
 * @property submit The button at the bottom.
 * @property saving The spinner of the button while the form is saved.
 * @property saveError The error shown above the button after a failed save.
 */
data class EventFormTags(
    val title: String,
    val back: String,
    val submit: String,
    val saving: String,
    val saveError: String,
)

/**
 * The texts that differ between the event forms.
 *
 * @property title The title in the top bar.
 * @property back The description of the back button.
 * @property submit The text of the button at the bottom.
 */
data class EventFormLabels(
    @param:StringRes val title: Int,
    @param:StringRes val back: Int,
    @param:StringRes val submit: Int,
)

/** The top bar of the event forms: the back button and the title of [labels]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EventFormTopBar(labels: EventFormLabels, tags: EventFormTags, onBack: () -> Unit) {
  TopAppBar(
      title = {
        Text(
            text = stringResource(labels.title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.testTag(tags.title),
        )
      },
      navigationIcon = {
        IconButton(onClick = onBack, modifier = Modifier.testTag(tags.back)) {
          Icon(
              imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
              contentDescription = stringResource(labels.back),
          )
        }
      },
      colors =
          TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
  )
}

/**
 * The bottom bar of the event forms: the error line of a failed save above the button, which shows
 * a spinner while saving.
 *
 * @param labels The text of the button.
 * @param canSubmit Whether the button can be pressed.
 * @param errorMsg The string resource of the error shown above the button, or null for none.
 */
@Composable
internal fun EventFormSaveBar(
    labels: EventFormLabels,
    tags: EventFormTags,
    canSubmit: Boolean,
    isSaving: Boolean,
    @StringRes errorMsg: Int?,
    onSubmit: () -> Unit,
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
                .padding(
                    horizontal = EventFormEdgePadding,
                    vertical = EventFormButtonVerticalPadding,
                )
                .height(EventFormButtonHeight)
                .testTag(tags.submit),
        shape = RoundedCornerShape(EventFormButtonCornerRadius),
        colors =
            ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
    ) {
      if (isSaving) {
        CircularProgressIndicator(
            modifier = Modifier.size(EventFormSavingSpinnerSize).testTag(tags.saving),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            strokeWidth = EventFormSavingSpinnerStroke,
        )
      } else {
        Text(text = stringResource(labels.submit), style = MaterialTheme.typography.labelLarge)
      }
    }
  }
}

/** The scrolling column that holds the fields of the event forms, below their top bar. */
@Composable
internal fun EventFormColumn(padding: PaddingValues, content: @Composable ColumnScope.() -> Unit) {
  Column(
      modifier =
          Modifier.fillMaxSize()
              .padding(padding)
              .verticalScroll(rememberScrollState())
              .padding(horizontal = EventFormEdgePadding),
      content = content,
  )
}
