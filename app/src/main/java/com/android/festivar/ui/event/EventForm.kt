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

/** The test tags of the event forms, the same on the create and the edit screen. */
object EventFormTestTags {
  const val TITLE = "eventFormTitle"
  const val BACK_BUTTON = "eventFormBackButton"
  const val NAME_FIELD = "eventFormNameField"
  const val NAME_ERROR = "eventFormNameError"
  const val DATES_FIELD = "eventFormDatesField"
  const val START_TIME_FIELD = "eventFormStartTimeField"
  const val END_TIME_FIELD = "eventFormEndTimeField"
  const val END_DATE_ERROR = "eventFormEndDateError"
  const val LOCATION_FIELD = "eventFormLocationField"
  const val LOCATION_RESULT = "eventFormLocationResult"
  const val LOCATION_ATTRIBUTION = "eventFormLocationAttribution"
  const val LOCATION_NO_RESULT = "eventFormLocationNoResult"
  const val LOCATION_ERROR = "eventFormLocationError"
  const val DESCRIPTION_FIELD = "eventFormDescriptionField"
  const val IMAGE_SELECT_BUTTON = "eventFormImageSelectButton"
  const val IMAGE_PREVIEW = "eventFormImagePreview"
  const val IMAGE_LOADING = "eventFormImageLoading"
  const val DELETE_IMAGE_BUTTON = "eventFormDeleteImageButton"
  const val DELETE_IMAGE_CONFIRM_DIALOG = "eventFormDeleteImageConfirmDialog"
  const val DELETE_IMAGE_CONFIRM_BUTTON = "eventFormDeleteImageConfirmButton"
  const val DELETE_IMAGE_DISMISS_BUTTON = "eventFormDeleteImageDismissButton"
  const val SUBMIT_BUTTON = "eventFormSubmitButton"
  const val SAVING_INDICATOR = "eventFormSaving"
  const val SAVE_ERROR = "eventFormSaveError"
  const val DISCARD_DIALOG = "eventFormDiscardDialog"
  const val DISCARD_BUTTON = "eventFormDiscardButton"
  const val KEEP_EDITING_BUTTON = "eventFormKeepEditingButton"
}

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
internal fun EventFormTopBar(labels: EventFormLabels, onBack: () -> Unit) {
  TopAppBar(
      title = {
        Text(
            text = stringResource(labels.title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.testTag(EventFormTestTags.TITLE),
        )
      },
      navigationIcon = {
        IconButton(onClick = onBack, modifier = Modifier.testTag(EventFormTestTags.BACK_BUTTON)) {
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
    canSubmit: Boolean,
    isSaving: Boolean,
    @StringRes errorMsg: Int?,
    onSubmit: () -> Unit,
) {
  Column {
    errorMsg?.let {
      FestivarFieldError(
          message = stringResource(it),
          modifier = Modifier.testTag(EventFormTestTags.SAVE_ERROR),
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
                .testTag(EventFormTestTags.SUBMIT_BUTTON),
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
            modifier =
                Modifier.size(EventFormSavingSpinnerSize)
                    .testTag(EventFormTestTags.SAVING_INDICATOR),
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
