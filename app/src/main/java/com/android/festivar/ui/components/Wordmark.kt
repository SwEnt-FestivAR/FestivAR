// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.festivar.R
import com.android.festivar.ui.theme.AppTheme

/** The font size of the wordmark. */
private val WordmarkFontSize = 24.sp

/** The line height of the wordmark. */
private val WordmarkLineHeight = 27.sp

/** The gap between "Festiv" and the "AR" box. */
private val WordmarkSpacing = 4.dp

/** The corner radius of the "AR" box. */
private val ArBoxCornerRadius = 7.dp

/** The horizontal padding of the "AR" box. */
private val ArBoxHorizontalPadding = 5.dp

/** The "FestivAR" wordmark: "Festiv", then "AR" on a rounded box. */
@Composable
fun Wordmark(modifier: Modifier = Modifier) {
  val colors = MaterialTheme.colorScheme
  val style =
      MaterialTheme.typography.displayMedium.copy(
          fontSize = WordmarkFontSize,
          lineHeight = WordmarkLineHeight,
      )
  val name = stringResource(R.string.app_name)
  Row(
      modifier = modifier.semantics { contentDescription = name },
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(WordmarkSpacing),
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
            Modifier.background(colors.primary, RoundedCornerShape(ArBoxCornerRadius))
                .padding(horizontal = ArBoxHorizontalPadding)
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

/** The wordmark in the light and in the dark theme: the box and its letters swap colours. */
@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
internal fun WordmarkPreview() {
  AppTheme { Surface { Wordmark(Modifier.padding(16.dp)) } }
}
