// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog

/** The gap between the title and the options. */
private val OptionsTopPadding = 12.dp

/** The end padding of the options column. */
private val OptionsEndPadding = 8.dp

/** The gap between two options. */
private val OptionsSpacing = 6.dp

/** The corner radius of an option. */
private val OptionCornerRadius = 12.dp

/** The border width of the current option. */
private val CurrentOptionBorderWidth = 1.dp

/** The start padding inside an option. */
private val OptionStartPadding = 14.dp

/** The top and bottom padding inside an option. */
private val OptionVerticalPadding = 10.dp

/** The end padding inside an option. */
private val OptionEndPadding = 8.dp

/** The gap above the footer. */
private val FooterTopPadding = 8.dp

/** Test tags of [OptionPickerDialog]. */
object OptionPickerDialogTestTags {
  const val DIALOG = "optionPickerDialog"
  const val CLOSE_BUTTON = "optionPickerCloseButton"

  fun option(index: Int) = "optionPickerOption_$index"
}

/**
 * A dialog to pick one of [options], as in the "Change role" frames of the design: a [title] with a
 * close button, then one row per option, drawn by [option]. Tapping a row calls [onPick], except
 * for the [current] one, marked with [currentLabel], and except while not [enabled].
 *
 * @param onDismiss Called by the close button or a tap outside the dialog.
 * @param footer Drawn centered below the options, e.g. a link; nothing when null.
 */
@Composable
fun <T> OptionPickerDialog(
    title: String,
    options: List<T>,
    onPick: (T) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    current: T? = null,
    currentLabel: String = "",
    enabled: Boolean = true,
    footer: (@Composable () -> Unit)? = null,
    option: @Composable (T) -> Unit,
) {
  Dialog(onDismissRequest = onDismiss) {
    DialogSurface(modifier.testTag(OptionPickerDialogTestTags.DIALOG)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleLarge,
        )
        DialogCloseButton(onDismiss, Modifier.testTag(OptionPickerDialogTestTags.CLOSE_BUTTON))
      }
      Column(
          modifier = Modifier.padding(top = OptionsTopPadding, end = OptionsEndPadding),
          verticalArrangement = Arrangement.spacedBy(OptionsSpacing),
      ) {
        options.forEachIndexed { index, value ->
          val isCurrent = value == current
          val shape = RoundedCornerShape(OptionCornerRadius)
          Row(
              modifier =
                  Modifier.fillMaxWidth()
                      .clip(shape)
                      .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                      .then(
                          if (isCurrent)
                              Modifier.border(
                                  CurrentOptionBorderWidth,
                                  MaterialTheme.colorScheme.outlineVariant,
                                  shape,
                              )
                          else Modifier.clickable(enabled = enabled) { onPick(value) }
                      )
                      .padding(
                          start = OptionStartPadding,
                          top = OptionVerticalPadding,
                          end = OptionEndPadding,
                          bottom = OptionVerticalPadding,
                      )
                      .testTag(OptionPickerDialogTestTags.option(index)),
              verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(modifier = Modifier.weight(1f)) { option(value) }
            if (isCurrent) {
              Text(currentLabel, style = MaterialTheme.typography.labelMedium)
            } else {
              Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
            }
          }
        }
      }
      if (footer != null) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = FooterTopPadding),
            horizontalArrangement = Arrangement.Center,
        ) {
          footer()
        }
      }
    }
  }
}
