// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.festivar.R

object WordmarkTestTags {
  /** The rounded box behind "AR". Inside the wordmark, so tests find it in the unmerged tree. */
  const val AR_BOX = "wordmarkArBox"
}

/** The "FestivAR" wordmark: "Festiv", then "AR" on a rounded box. */
@Composable
fun Wordmark(modifier: Modifier = Modifier) {
  val colors = MaterialTheme.colorScheme
  val style = MaterialTheme.typography.displayMedium.copy(fontSize = 24.sp, lineHeight = 27.sp)
  val name = stringResource(R.string.app_name)
  Row(
      modifier = modifier.semantics { contentDescription = name },
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Text(
        text = stringResource(R.string.wordmark_festiv),
        color = colors.onSurface,
        style = style,
        maxLines = 1,
        modifier = Modifier.clearAndSetSemantics {},
    )
    Box(
        modifier =
            Modifier.testTag(WordmarkTestTags.AR_BOX)
                .background(colors.primary, RoundedCornerShape(7.dp))
                .padding(horizontal = 5.dp)
    ) {
      Text(
          text = stringResource(R.string.wordmark_ar),
          color = colors.onPrimary,
          style = style,
          maxLines = 1,
          modifier = Modifier.clearAndSetSemantics {},
      )
    }
  }
}
