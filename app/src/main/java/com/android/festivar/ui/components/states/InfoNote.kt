// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.states

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.festivar.R
import com.android.festivar.ui.theme.AppTheme

/** The gap between the note and its action. */
private val NoteActionSpacing = 8.dp

/** The horizontal padding of the note card. */
private val NoteHorizontalPadding = 14.dp

/** The vertical padding of the note card. */
private val NoteVerticalPadding = 12.dp

/** The gap between the icon and the message of the note. */
private val NoteContentSpacing = 12.dp

/** The size of the info icon. */
private val InfoIconSize = 20.dp

/** The height of the button under a note. */
private val NoteButtonHeight = 52.dp

/** The border width of the button under a note. */
private val NoteButtonBorderWidth = 1.dp

/**
 * An information note: [message] on a muted card with an info icon, and an optional [action] under
 * it. The caller decides what the action looks like (the design uses a full width button).
 */
@Composable
fun InfoNote(
    message: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
  Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(NoteActionSpacing)) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
      Row(
          Modifier.padding(horizontal = NoteHorizontalPadding, vertical = NoteVerticalPadding),
          horizontalArrangement = Arrangement.spacedBy(NoteContentSpacing),
          verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
            Icons.Outlined.Info,
            contentDescription = null,
            Modifier.size(InfoIconSize),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            message,
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    action?.invoke()
  }
}

/** The full width button that the design puts under an [InfoNote], to be passed as its action. */
@Composable
fun InfoNoteButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
  OutlinedButton(
      onClick = onClick,
      modifier = modifier.fillMaxWidth().height(NoteButtonHeight),
      shape = MaterialTheme.shapes.medium,
      colors =
          ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
      border = BorderStroke(NoteButtonBorderWidth, MaterialTheme.colorScheme.outline),
  ) {
    Text(text)
  }
}

@Preview(showBackground = true)
@Composable
internal fun InfoNotePreview() {
  AppTheme {
    InfoNote(
        stringResource(R.string.info_note_sample_message),
        action = { InfoNoteButton(stringResource(R.string.action_open_settings), onClick = {}) },
    )
  }
}
