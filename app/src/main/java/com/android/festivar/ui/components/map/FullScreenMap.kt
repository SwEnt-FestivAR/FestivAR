// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.map

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.festivar.R
import com.android.festivar.model.map.geometry.EPFL_LOCATION
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.ui.theme.AppTheme

/** Size of the back button, as in Figma. The Material default is a smaller 40dp circle. */
private val BackButtonSize = 48.dp

/** Test tags of [FullScreenMap]. */
object FullScreenMapTestTags {
  const val BACK_BUTTON = "full_screen_map_back_button"
}

/**
 * A [FestivarMap] that fills its [modifier], with a back button over its top left corner and
 * nothing else: no search bar, no chips and no sheet. The user can move, zoom, rotate and tilt the
 * map. The Google credit that the map draws in its bottom left corner stays uncovered.
 *
 * It does not know what it shows: the screen that opens it gives the [locations] to look at and
 * draws the pins as [content], so the event and the task screens share it, and a later screen can
 * add more pins without changing it. It takes the size of its [modifier] and adds no padding for
 * the system bars: the app is not drawn edge to edge, so the map already sits between them.
 *
 * @param locations Where the camera looks, at their barycenter. With none, it looks at EPFL.
 * @param onBack Called when the user taps the back button.
 * @param content Pins, markers and polygons, drawn on the map.
 */
@Composable
fun FullScreenMap(
    locations: List<GeoPosition>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit = {},
) {
  Box(modifier) {
    FestivarMap(
        locations = locations,
        modifier = Modifier.fillMaxSize(),
        gesturesEnabled = true,
        content = content,
    )
    MapBackButton(onBack, Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = 8.dp))
  }
}

/**
 * The round button over the map, as in the full-screen map frames of Figma. It has an outline and a
 * light fill so it can be read over any tile.
 */
@Composable
private fun MapBackButton(onBack: () -> Unit, modifier: Modifier = Modifier) {
  OutlinedIconButton(
      onClick = onBack,
      modifier = modifier.size(BackButtonSize).testTag(FullScreenMapTestTags.BACK_BUTTON),
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      colors =
          IconButtonDefaults.outlinedIconButtonColors(
              containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
              contentColor = MaterialTheme.colorScheme.onSurface,
          ),
  ) {
    Icon(
        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
        contentDescription = stringResource(R.string.full_screen_map_back),
    )
  }
}

/**
 * Preview of the full-screen map with the pin of an event: use "Run Preview on Device", the preview
 * panel cannot draw Google Maps.
 */
@Preview(showBackground = true)
@Composable
internal fun FullScreenMapPreview() {
  AppTheme {
    FullScreenMap(listOf(EPFL_LOCATION), onBack = {}) { MapPin(EPFL_LOCATION, MapPinKind.EVENT) }
  }
}
