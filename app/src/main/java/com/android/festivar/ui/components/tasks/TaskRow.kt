// Written with the help of an AI coding assistant and reviewed line by line by the author.
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.tasks

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private const val TASK_ROW_TEXT_MAX_LINES = 2

/** The vertical padding of a task row. */
private val RowVerticalPadding = 12.dp

/** The size of the pin at the start of a task row. */
private val RowPinSize = 20.dp

/** The top padding that lines the pin up with the title. */
private val RowPinTopPadding = 2.dp

/** The gap between the columns of a task row. */
private val RowColumnGap = 12.dp

/** The gap between the title and the subtitle. */
private val TitleSubtitleSpacing = 2.dp

/** The gap between the time and the trailing text. */
private val TimeTrailingSpacing = 4.dp

/**
 * One task in a list: the pin of the task as a bullet, title, where and what is needed, the time
 * first on the right, then a "1 of 2" progress. The caller decides every word; the pin's state is
 * also spoken, so a screen reader tells a done, mine or taken row from an open one.
 *
 * @param subtitle what the row says under the title; hidden when empty.
 * @param time the start, already formatted; hidden when empty.
 * @param trailing what sits under the time, such as "1 of 2".
 */
@Composable
fun TaskRow(
    title: String,
    subtitle: String,
    time: String,
    trailing: String,
    pinKind: PinKind,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
  Row(
      modifier =
          modifier
              .fillMaxWidth()
              .clickable(onClick = onClick)
              .padding(vertical = RowVerticalPadding),
      verticalAlignment = Alignment.Top,
  ) {
    TaskPin(
        kind = pinKind,
        size = RowPinSize,
        contentDescription = stringResource(pinKind.description),
        modifier = Modifier.padding(top = RowPinTopPadding),
    )
    Spacer(Modifier.width(RowColumnGap))
    Column(Modifier.weight(1f)) {
      Text(
          title,
          style = MaterialTheme.typography.titleSmall,
          maxLines = TASK_ROW_TEXT_MAX_LINES,
          overflow = TextOverflow.Ellipsis,
      )
      if (subtitle.isNotEmpty()) {
        Spacer(Modifier.height(TitleSubtitleSpacing))
        Text(
            subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = TASK_ROW_TEXT_MAX_LINES,
            overflow = TextOverflow.Ellipsis,
        )
      }
    }
    Spacer(Modifier.width(RowColumnGap))
    Column(horizontalAlignment = Alignment.End) {
      if (time.isNotEmpty()) {
        Text(time, style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"))
        Spacer(Modifier.height(TimeTrailingSpacing))
      }
      Text(
          trailing,
          style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
