// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.map

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.festivar.R
import com.android.festivar.model.map.geometry.EPFL_LOCATION
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.ui.components.forms.FestivarTextField
import com.android.festivar.ui.components.layout.FestivarSheet
import com.android.festivar.ui.components.layout.FestivarSheetTestTags
import com.android.festivar.ui.theme.AppTheme

/**
 * Test tags of [PositionContent]. The back button, the sheet and the pin have those of
 * [FullScreenMapTestTags], [FestivarSheetTestTags] and [MapPinKind.testTag].
 */
object PositionContentTestTags {
  const val NAME_FIELD = "position_name_field"
}

/**
 * The content of the screens where a place is chosen on the map: a [FullScreenMap] that is tapped
 * to put the pin, and a [FestivarSheet] over it. Until a place is chosen, the sheet shows [title]
 * and [hint]. Then it shows [title], a field for the name of the place and the [action] slot.
 *
 * It keeps no choice of its own: the screen gives the [choice] and updates it from the callbacks.
 *
 * @param choice The place being chosen.
 * @param cameraCenter Where the camera starts. The camera moves back there when this changes, so it
 *   must not follow the [choice].
 * @param pinKind The kind of the pin of the place.
 * @param title What the screen asks, for example "Where is the event?".
 * @param hint How to choose, shown while there is no place.
 * @param onBack Called when the user taps the back button.
 * @param onMapClick Called with the tapped position.
 * @param onNameChange Called with the text of the name field.
 * @param action Shown under the name field, for example the button that saves the place.
 */
@Composable
fun PositionContent(
    choice: PositionChoice,
    cameraCenter: GeoPosition,
    pinKind: MapPinKind,
    title: String,
    hint: String,
    onBack: () -> Unit,
    onMapClick: (GeoPosition) -> Unit,
    onNameChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    action: @Composable ColumnScope.() -> Unit = {},
) {
  var sheetHeight by remember { mutableIntStateOf(0) }
  val covered = with(LocalDensity.current) { sheetHeight.toDp() }
  Box(modifier) {
    FullScreenMap(
        cameraCenter = cameraCenter,
        onBack = onBack,
        modifier = Modifier.fillMaxSize(),
        // The bottom keeps the Google credit above the sheet. The same on top keeps the center of
        // the camera in place, so the map does not move when the sheet grows.
        contentPadding = PaddingValues(vertical = covered),
        onMapClick = onMapClick,
    ) {
      choice.position?.let { MapPin(it, pinKind, centersOnTap = false) }
    }
    FestivarSheet(
        title = title,
        modifier = Modifier.align(Alignment.BottomCenter).onSizeChanged { sheetHeight = it.height },
        text = hint.takeIf { choice.position == null },
    ) {
      if (choice.position != null) {
        FestivarTextField(
            value = choice.name,
            onValueChange = onNameChange,
            label = stringResource(R.string.position_name_label),
            modifier = Modifier.testTag(PositionContentTestTags.NAME_FIELD),
            maxLength = PLACE_NAME_MAX_LENGTH,
        )
        action()
      }
    }
  }
}

/** Preview before a place is chosen: use "Run Preview on Device" to see the map. */
@Preview(showBackground = true)
@Composable
internal fun PositionContentEmptyPreview() {
  PreviewPositionContent(PositionChoice())
}

/** Preview with a chosen place: use "Run Preview on Device" to see the map and the pin. */
@Preview(showBackground = true)
@Composable
internal fun PositionContentChosenPreview() {
  PreviewPositionContent(PositionChoice(EPFL_LOCATION, "Parc de Vidy"))
}

/** Keeps the choice as a screen would, so the pin and the name can be tried on a device. */
@Composable
private fun PreviewPositionContent(initialChoice: PositionChoice) {
  var choice by remember { mutableStateOf(initialChoice) }
  AppTheme {
    PositionContent(
        choice = choice,
        cameraCenter = EPFL_LOCATION,
        pinKind = MapPinKind.EVENT,
        title = "Where is the event?",
        hint = "Tap the map to choose the place.",
        onBack = {},
        onMapClick = { choice = choice.placeAt(it) },
        onNameChange = { choice = choice.rename(it) },
    ) {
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
