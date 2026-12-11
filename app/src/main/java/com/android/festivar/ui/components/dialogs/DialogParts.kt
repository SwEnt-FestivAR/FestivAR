// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.dialogs

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.android.festivar.R

/** The corner radius of the dialog card. */
private val DialogCornerRadius = 20.dp

/** The padding of the dialog content on its start, top and bottom sides. */
private val DialogContentPadding = 20.dp

/** The padding of the dialog content on its end side, where the close button sits. */
private val DialogContentEndPadding = 12.dp

/** The size of the close button. */
private val CloseButtonSize = 40.dp

/** The rounded card of the custom dialogs, e.g. [MemberDialog] and [OptionPickerDialog]. */
@Composable
internal fun DialogSurface(modifier: Modifier, content: @Composable () -> Unit) {
  Surface(
      modifier = modifier.fillMaxWidth(),
      shape = RoundedCornerShape(DialogCornerRadius),
      color = MaterialTheme.colorScheme.surfaceContainerHigh,
  ) {
    Column(
        Modifier.padding(
            start = DialogContentPadding,
            top = DialogContentPadding,
            end = DialogContentEndPadding,
            bottom = DialogContentPadding,
        )
    ) {
      content()
    }
  }
}

/** The close button at the top right of the custom dialogs. */
@Composable
internal fun DialogCloseButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
  IconButton(onClick = onClick, modifier = modifier.size(CloseButtonSize)) {
    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_close))
  }
}

/**
 * Text button of the dialogs. The label is drawn in `primary` by default, for the button that does
 * the action; the button that steps back passes `onSurfaceVariant`, and a destructive confirm
 * passes `error`.
 *
 * @param text Label of the button.
 * @param onClick Called when the button is tapped.
 * @param modifier Modifier of the button.
 * @param enabled Whether the button can be tapped.
 * @param contentColor Color of the label: `primary` by default, `onSurfaceVariant` to step back,
 *   `error` to confirm something that cannot be undone.
 */
@Composable
internal fun DialogButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentColor: Color = MaterialTheme.colorScheme.primary,
) {
  TextButton(
      onClick = onClick,
      modifier = modifier,
      enabled = enabled,
      colors = ButtonDefaults.textButtonColors(contentColor = contentColor),
  ) {
    Text(text)
  }
}
