// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.festivar.R
import com.android.festivar.ui.components.layout.FestivarSheet
import com.android.festivar.ui.components.offline.OfflineReason
import com.android.festivar.ui.components.offline.OnlineOnly
import com.android.festivar.ui.theme.AppTheme

private val BUTTON_GAP = 12.dp

object ChatDeleteSheetTestTags {
  const val CONFIRM = "chatDeleteSheetConfirm"
  const val KEEP = "chatDeleteSheetKeep"
}

/**
 * Asks whether to delete the held message, which stays highlighted in the list above the sheet.
 *
 * @param deleteEnabled Whether "Delete" can be tapped; false while offline, since deleting needs
 *   the server. Long press and "Keep" are never greyed.
 * @param onConfirm Called when the user deletes the message.
 * @param onKeep Called when the user keeps it.
 */
@Composable
internal fun ChatDeleteSheet(deleteEnabled: Boolean, onConfirm: () -> Unit, onKeep: () -> Unit) {
  val colors = MaterialTheme.colorScheme
  val title = stringResource(R.string.chat_delete_confirm_title)
  FestivarSheet(
      title = title,
      // A screen reader announces the sheet when it appears.
      modifier = Modifier.semantics { paneTitle = title },
      text = stringResource(R.string.chat_delete_confirm_body),
  ) {
    Row(
        modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
        horizontalArrangement = Arrangement.spacedBy(BUTTON_GAP, Alignment.End),
    ) {
      TextButton(
          onClick = onKeep,
          colors = ButtonDefaults.textButtonColors(contentColor = colors.onSurface),
          modifier = Modifier.testTag(ChatDeleteSheetTestTags.KEEP),
      ) {
        Text(stringResource(R.string.chat_delete_keep))
      }
      OnlineOnly(reason = OfflineReason.NEEDS_SERVER, isOnline = deleteEnabled) { enabled ->
        OutlinedButton(
            onClick = onConfirm,
            enabled = enabled,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.error),
            modifier = Modifier.testTag(ChatDeleteSheetTestTags.CONFIRM),
        ) {
          Text(stringResource(R.string.chat_delete_confirm))
        }
      }
    }
  }
}

@Preview
@Composable
internal fun ChatDeleteSheetPreview() {
  AppTheme { ChatDeleteSheet(deleteEnabled = true, onConfirm = {}, onKeep = {}) }
}
