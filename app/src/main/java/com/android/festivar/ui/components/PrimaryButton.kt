// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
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
      shape = RoundedCornerShape(12.dp),
      contentPadding = PaddingValues(vertical = 12.dp),
      modifier = modifier.fillMaxWidth().height(52.dp),
  ) {
    if (isLoading) {
      CircularProgressIndicator(
          modifier = Modifier.size(16.dp).then(loadingIndicatorModifier),
          color = MaterialTheme.colorScheme.onPrimary,
          strokeWidth = 2.dp,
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
