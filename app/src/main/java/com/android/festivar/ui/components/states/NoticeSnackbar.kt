// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.states

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.festivar.R
import com.android.festivar.ui.theme.AppTheme

/** The start padding of the notice. */
private val NoticeStartPadding = 16.dp

/** The top and bottom padding of the notice. */
private val NoticeVerticalPadding = 12.dp

/** The end padding of the notice, next to its action button. */
private val NoticeEndPadding = 8.dp

/** The gap between the icon, the message and the action of the notice. */
private val NoticeSpacing = 12.dp

/** The size of the icon of the notice. */
private val NoticeIconSize = 20.dp

/**
 * A dark snackbar-like notice showing [message] with one action [actionLabel]. It is placed by the
 * caller instead of going through a snackbar host, so it stays visible until the state changes, and
 * can sit in a stack of other content. It looks like the error snackbar of the sign up screen. It
 * is a polite live region, so a screen reader announces it when it appears.
 *
 * @param message The text of the notice.
 * @param actionLabel The text of the action button.
 * @param onAction Called when the user taps the action button.
 * @param modifier Applied to the notice itself.
 * @param actionModifier Applied to the action button only, so a screen or a test can tag it.
 * @param actionEnabled Whether the action button can be tapped; it is greyed out otherwise.
 */
@Composable
fun NoticeSnackbar(
    message: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    actionModifier: Modifier = Modifier,
    actionEnabled: Boolean = true,
) {
  Surface(
      modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
      shape = MaterialTheme.shapes.medium,
      color = MaterialTheme.colorScheme.inverseSurface,
      contentColor = MaterialTheme.colorScheme.inverseOnSurface,
  ) {
    Row(
        Modifier.padding(
            start = NoticeStartPadding,
            top = NoticeVerticalPadding,
            end = NoticeEndPadding,
            bottom = NoticeVerticalPadding,
        ),
        horizontalArrangement = Arrangement.spacedBy(NoticeSpacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
          painterResource(R.drawable.ic_pennant),
          contentDescription = null,
          Modifier.size(NoticeIconSize),
      )
      Text(message, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
      TextButton(onClick = onAction, modifier = actionModifier, enabled = actionEnabled) {
        Text(
            actionLabel,
            color =
                if (actionEnabled) MaterialTheme.colorScheme.inversePrimary
                else MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = DISABLED_ACTION_ALPHA),
        )
      }
    }
  }
}

/** The opacity of a greyed-out action, as Material greys out a disabled button's text. */
private const val DISABLED_ACTION_ALPHA = 0.38f

@Preview(showBackground = true)
@Composable
internal fun NoticeSnackbarPreview() {
  AppTheme {
    NoticeSnackbar(
        stringResource(R.string.notice_snackbar_sample_message),
        stringResource(R.string.action_retry),
        onAction = {},
    )
  }
}
