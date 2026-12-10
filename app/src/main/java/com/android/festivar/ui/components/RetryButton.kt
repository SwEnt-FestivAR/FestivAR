// Co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.android.festivar.R

/** The corner radius of the button. */
private val RetryButtonCornerRadius = 12.dp

/** The horizontal padding of the compact button. */
private val CompactHorizontalPadding = 12.dp

/** The height of the compact button. */
private val CompactHeight = 32.dp

object RetryButtonTestTags {
  const val BUTTON = "retryButton"
}

/**
 * The button that runs a failed action again, for example under the error of a load that failed: a
 * filled button with the text "Retry". It is shared so that Retry looks the same on every screen.
 *
 * Use [compact] when Retry sits beside an error message on one line, where the full button would be
 * too heavy. Keep the default under a message.
 *
 * @param onClick Called when the user taps the button.
 * @param modifier Applied to the button.
 * @param compact Whether to draw the smaller button (32dp high, less padding). It keeps the minimum
 *   touch target, so it stays easy to tap.
 * @param enabled Whether the button can be tapped; it is greyed out otherwise.
 */
@Composable
fun RetryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    enabled: Boolean = true,
) {
  Button(
      onClick = onClick,
      enabled = enabled,
      shape = RoundedCornerShape(RetryButtonCornerRadius),
      contentPadding =
          if (compact) PaddingValues(horizontal = CompactHorizontalPadding, vertical = 0.dp)
          else ButtonDefaults.ContentPadding,
      modifier =
          (if (compact) modifier.height(CompactHeight) else modifier).testTag(
              RetryButtonTestTags.BUTTON
          ),
  ) {
    Text(stringResource(R.string.action_retry))
  }
}
