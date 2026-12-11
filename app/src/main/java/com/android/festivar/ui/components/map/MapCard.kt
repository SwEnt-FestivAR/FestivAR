// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.map

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.festivar.R
import com.android.festivar.model.map.geometry.EPFL_LOCATION
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.ui.theme.AppTheme
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.rememberUpdatedMarkerState

/** Size of the expand button over the map card, as in Figma. */
private val ExpandIconSize = 40.dp

/** Height of the map card of the detail screens of an event and of a task, as in Figma. */
internal val DetailMapCardHeight = 156.dp

/** The gap between the expand button and the corner of the card. */
private val ExpandIconMargin = 12.dp

/** The border width of the expand button. */
private val ExpandIconBorderWidth = 1.dp

/** The padding between the edge of the expand button and its icon. */
private val ExpandIconPadding = 10.dp

/** Test tags of [MapCard]. */
object MapCardTestTags {
  const val CARD = "map_card"
  const val TOUCH_BLOCKER = "map_card_touch_blocker"
  /** The expand icon. The clickable card merges it into itself: find it in the unmerged tree. */
  const val OPEN_MAP = "map_card_open_map"
}

/**
 * A [FestivarMap] in a rounded card, shared by the event and the task screens so that both look the
 * same. The map does not move inside it, not even when a marker of [content] is tapped. By default
 * the card does not react to touches; with an [onClick], the whole card is clickable and an expand
 * icon in its top right corner says that it opens the full map. The map keeps its Google credit
 * visible in the bottom corner.
 *
 * It takes the size of its [modifier], so the screen decides how tall the card is.
 *
 * @param cameraCenter Where the map looks, for example the location of the event.
 * @param shape The outline of the card. With none (`null`), the card takes the usual rounded
 *   corners of the theme (`MaterialTheme.shapes.large`), on all four corners. A screen that puts
 *   the card inside a larger one passes a shape that rounds only the corners that show.
 * @param onClick Called when the card is tapped. With none (`null`), the card is not clickable and
 *   shows no expand icon.
 * @param content Markers and polygons, drawn on the map.
 */
@Composable
fun MapCard(
    cameraCenter: GeoPosition,
    modifier: Modifier = Modifier,
    shape: Shape? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit = {},
) {
  // null and not MaterialTheme.shapes.large in the signature: a default that reads the theme adds
  // compiler-generated branches that no test can reach.
  val cardShape = shape ?: MaterialTheme.shapes.large
  val clickable =
      if (onClick == null) Modifier
      else
          Modifier.clickable(
              onClickLabel = stringResource(R.string.map_card_open),
              onClick = onClick,
          )
  Box(
      modifier = modifier.clip(cardShape).then(clickable).testTag(MapCardTestTags.CARD),
  ) {
    FestivarMap(
        cameraCenter = cameraCenter,
        modifier = Modifier.matchParentSize(),
        gesturesEnabled = false,
        content = content,
    )
    // The map's gestures are off, but a tap on a marker still moves its camera and opens its info
    // window. This layer sits above the map so that no touch reaches it.
    TouchBlocker(Modifier.matchParentSize().testTag(MapCardTestTags.TOUCH_BLOCKER))
    if (onClick != null) {
      // Not a button of its own: the card is the click target, and this only tells so
      Icon(
          imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurface,
          modifier =
              Modifier.align(Alignment.TopEnd)
                  .padding(ExpandIconMargin)
                  .size(ExpandIconSize)
                  .background(MaterialTheme.colorScheme.surfaceContainerLowest, CircleShape)
                  .border(
                      ExpandIconBorderWidth,
                      MaterialTheme.colorScheme.outlineVariant,
                      CircleShape,
                  )
                  .padding(ExpandIconPadding)
                  .testTag(MapCardTestTags.OPEN_MAP),
      )
    }
  }
}

/**
 * A transparent layer that keeps the touches from reaching what is drawn under it. It leaves the
 * touches unconsumed, so a screen can still make the whole card clickable.
 */
@Composable
internal fun TouchBlocker(modifier: Modifier) {
  Box(modifier.pointerInput(Unit) {})
}

/** Preview of the card: use "Run Preview on Device", the preview panel cannot draw Google Maps. */
@Preview(showBackground = true)
@Composable
internal fun MapCardPreview() {
  // Two titled markers, one on the center of the card and one beside it: tapping one is how to
  // check by hand that the card neither moves its camera nor opens an info window.
  val locations =
      listOf(
          EPFL_LOCATION,
          GeoPosition(EPFL_LOCATION.latitude - 0.0004, EPFL_LOCATION.longitude - 0.0008),
      )
  AppTheme {
    MapCard(
        EPFL_LOCATION,
        Modifier.fillMaxWidth().padding(20.dp).height(DetailMapCardHeight),
        onClick = {},
    ) {
      locations.forEachIndexed { index, location ->
        Marker(
            state =
                rememberUpdatedMarkerState(
                    position = LatLng(location.latitude, location.longitude)
                ),
            title = "Marker ${index + 1}",
        )
      }
    }
  }
}
