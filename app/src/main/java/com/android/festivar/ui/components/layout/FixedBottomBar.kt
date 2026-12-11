// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.layout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.festivar.ui.theme.AppTheme

/** The space on the left and on the right of the content of a [FixedBottomBar]. */
private val FixedBottomBarHorizontalPadding = 20.dp

/** The space above the content of a [FixedBottomBar]. */
private val FixedBottomBarTopPadding = 8.dp

/** The space below the content of a [FixedBottomBar]. */
private val FixedBottomBarBottomPadding = 24.dp

/** The gap between the items of the content of a [FixedBottomBar]. */
private val FixedBottomBarSpacing = 8.dp

/**
 * A bar fixed to the bottom of a screen, above the system navigation bar, holding [content]. The
 * space of [windowInsets] (the navigation bar by default) is kept free below the content. It keeps
 * the colour of the page, as the "composer (fixed)" frames of the S4 design do: 20dp on the sides,
 * 8dp above and 24dp below the content, which is stacked with 8dp between its items (for example
 * the record bar and the notices above it).
 */
@Composable
fun FixedBottomBar(
    modifier: Modifier = Modifier,
    windowInsets: WindowInsets = WindowInsets.navigationBars,
    content: @Composable ColumnScope.() -> Unit,
) {
  Surface(modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.background) {
    Column(
        Modifier.windowInsetsPadding(windowInsets)
            .padding(
                start = FixedBottomBarHorizontalPadding,
                top = FixedBottomBarTopPadding,
                end = FixedBottomBarHorizontalPadding,
                bottom = FixedBottomBarBottomPadding,
            ),
        verticalArrangement = Arrangement.spacedBy(FixedBottomBarSpacing),
        content = content,
    )
  }
}

/** A bar with two lines of placeholder content under a page, to see its padding and its colour. */
@Preview(showBackground = true, showSystemUi = true)
@Composable
internal fun FixedBottomBarPreview() {
  AppTheme {
    Scaffold(
        bottomBar = {
          FixedBottomBar {
            Text("First line of the bar", style = MaterialTheme.typography.bodySmall)
            Text("Second line of the bar", style = MaterialTheme.typography.bodyLarge)
          }
        }
    ) { padding ->
      Text("Run power to stage", Modifier.padding(padding).padding(20.dp))
    }
  }
}
