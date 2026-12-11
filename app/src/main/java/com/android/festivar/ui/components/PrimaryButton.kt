// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** The corner radius of the button. */
private val ButtonCornerRadius = 12.dp

/** The vertical padding of the button content. */
private val ButtonVerticalPadding = 12.dp

/** The height of the button. */
private val ButtonHeight = 52.dp

/** The size of the loading spinner. */
private val LoadingIndicatorSize = 16.dp

/** The stroke width of the loading spinner. */
private val LoadingIndicatorStrokeWidth = 2.dp

/** Shared primary action button with loading and disabled states. */
@Composable
fun FestivarPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    loadingIndicatorModifier: Modifier = Modifier,
) {
  Button(
      onClick = onClick,
      enabled = enabled,
      shape = RoundedCornerShape(ButtonCornerRadius),
      contentPadding = PaddingValues(vertical = ButtonVerticalPadding),
      modifier = modifier.fillMaxWidth().height(ButtonHeight),
  ) {
    if (isLoading) {
      CircularProgressIndicator(
          modifier = Modifier.size(LoadingIndicatorSize).then(loadingIndicatorModifier),
          color = MaterialTheme.colorScheme.onPrimary,
          strokeWidth = LoadingIndicatorStrokeWidth,
      )
    } else {
      Text(
          text = text,
          textAlign = TextAlign.Center,
          style = MaterialTheme.typography.labelLarge,
      )
    }
  }
}
