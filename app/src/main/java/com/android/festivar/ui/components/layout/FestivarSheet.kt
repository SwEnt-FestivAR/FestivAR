// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.layout

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.festivar.ui.components.map.MapPinImage
import com.android.festivar.ui.components.map.MapPinKind
import com.android.festivar.ui.theme.AppTheme

/** The radius of the rounded top corners of the sheet. */
private val SheetCornerRadius = 20.dp

/** The padding of the sheet content on its start and end sides. */
private val SheetHorizontalPadding = 20.dp

/** The padding of the sheet content above the handle. */
private val SheetTopPadding = 8.dp

/** The padding of the sheet content below its last item. */
private val SheetBottomPadding = 24.dp

/** The gap between the items of the sheet. */
private val SheetSpacing = 12.dp

/** The extra gap below the drag handle. */
private val HandleBottomPadding = 4.dp

/** The width of the drag handle. */
private val HandleWidth = 32.dp

/** The height of the drag handle. */
private val HandleHeight = 4.dp

/** Test tags of [FestivarSheet]. */
object FestivarSheetTestTags {
  const val SHEET = "festivar_sheet"
  const val TITLE = "festivar_sheet_title"
  const val TEXT = "festivar_sheet_text"
}

/**
 * The app's bottom sheet that leaves the screen visible, used on the map screens and to confirm a
 * deletion in a chat: a drag handle, a [title], an optional [text] and a [content] slot, one under
 * the other.
 *
 * It is not a modal sheet: it draws no scrim, so the screen stays usable around it, and a touch on
 * the sheet itself does not reach what is under it. The screen places it with its [modifier],
 * usually at the bottom, and decides when to show it: the handle is only drawn and does not drag.
 *
 * @param title What the sheet is about, for example "Where is the event?".
 * @param text A line under the title. With none (`null`), no line is shown.
 * @param content Shown under the title and the line, for example a button or a list.
 */
@Composable
fun FestivarSheet(
    title: String,
    modifier: Modifier = Modifier,
    text: String? = null,
    content: @Composable ColumnScope.() -> Unit = {},
) {
  val shape = RoundedCornerShape(topStart = SheetCornerRadius, topEnd = SheetCornerRadius)
  Surface(
      modifier =
          modifier
              .fillMaxWidth()
              .floatingShadow(MaterialTheme.colorScheme.onSurface, shape)
              .testTag(FestivarSheetTestTags.SHEET),
      shape = shape,
      color = MaterialTheme.colorScheme.surfaceContainerLowest,
      contentColor = MaterialTheme.colorScheme.onSurface,
  ) {
    Column(
        modifier =
            Modifier.padding(
                start = SheetHorizontalPadding,
                top = SheetTopPadding,
                end = SheetHorizontalPadding,
                bottom = SheetBottomPadding,
            ),
        verticalArrangement = Arrangement.spacedBy(SheetSpacing),
    ) {
      Box(
          Modifier.align(Alignment.CenterHorizontally)
              .padding(bottom = HandleBottomPadding)
              .size(width = HandleWidth, height = HandleHeight)
              .background(MaterialTheme.colorScheme.outlineVariant, CircleShape)
      )
      Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          modifier = Modifier.testTag(FestivarSheetTestTags.TITLE),
      )
      if (text != null) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag(FestivarSheetTestTags.TEXT),
        )
      }
      content()
    }
  }
}

@Preview
@Composable
internal fun FestivarSheetTitlePreview() {
  AppTheme { FestivarSheet(title = "Parc de Vidy, Lausanne, Vaud, Switzerland") }
}

@Preview
@Composable
internal fun FestivarSheetTextPreview() {
  AppTheme {
    FestivarSheet(
        title = "Where is the event?",
        text = "Type the name or the address of the place.",
    )
  }
}

@Preview
@Composable
internal fun FestivarSheetContentPreview() {
  AppTheme {
    FestivarSheet(title = "Parc de Vidy", text = "Lausanne, Vaud, Switzerland") {
      Button(
          onClick = {},
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().height(52.dp),
      ) {
        Text("Save position")
      }
    }
  }
}

/** The sheet of the Figma frame "Event map, tasks of one place". */
@Preview
@Composable
internal fun FestivarSheetTaskListPreview() {
  AppTheme {
    FestivarSheet(title = "3 tasks here") {
      // One child of the sheet, so that its spacing does not separate the rows
      Column {
        PreviewTaskRow("Run power to stage", "09:30 · with Sami K.")
        PreviewTaskRow("Hang the banners at the gate", "10:00 · 2 of 3 people")
        PreviewTaskRow("Sound check", "11:30 · nobody yet")
      }
    }
  }
}

/** A stand-in for a task row, only to fill the slot in [FestivarSheetTaskListPreview]. */
@Composable
private fun PreviewTaskRow(title: String, details: String) {
  Row(
      modifier = Modifier.padding(vertical = 10.dp),
      horizontalArrangement = Arrangement.spacedBy(16.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
        modifier =
            Modifier.size(40.dp)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
      MapPinImage(MapPinKind.TASK, Modifier.size(28.dp))
    }
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(title, style = MaterialTheme.typography.titleMedium)
      Text(
          text = details,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Button(onClick = {}, shape = RoundedCornerShape(12.dp)) { Text("Open") }
  }
}
