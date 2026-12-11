// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.ar

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.android.festivar.R

/** The space between the parts of the message. */
private val MessageSpacing = 24.dp

/** Test tags of the message of an event that is gone. */
object ArGoneTestTags {
  const val TITLE = "arGoneTitle"
  const val CLOSE = "arGoneClose"
}

/**
 * The message that covers the camera when the event exists no more, on a plain background, with the
 * one thing left to do: [onClose] leaves the AR view.
 */
@Composable
fun ArGoneMessage(onClose: () -> Unit) {
  Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(MessageSpacing, Alignment.CenterVertically),
      modifier =
          Modifier.fillMaxSize()
              .background(MaterialTheme.colorScheme.background)
              // A tap on the message stops here, and does not go on to the camera under it.
              .pointerInput(Unit) { detectTapGestures {} }
              .safeDrawingPadding(),
  ) {
    ArEntryMessage(
        icon = Icons.Outlined.EventBusy,
        title = stringResource(R.string.ar_gone_title),
        body = stringResource(R.string.ar_gone_body),
        titleTag = ArGoneTestTags.TITLE,
    )
    Button(
        onClick = onClose,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.testTag(ArGoneTestTags.CLOSE),
    ) {
      Text(stringResource(R.string.action_close))
    }
  }
}
