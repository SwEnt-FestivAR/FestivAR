// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.map

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.android.festivar.R
import com.android.festivar.model.map.geometry.EPFL_LOCATION
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.ui.theme.AppTheme
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.MarkerComposable
import com.google.maps.android.compose.rememberUpdatedMarkerState

/** Test tags of the pins of the map. */
object MapPinTestTags {
  const val EVENT = "map_pin_event"
  const val TASK = "map_pin_task"
  const val TITLE = "map_pin_title"
}

/**
 * What a pin on the map stands for, as in the `Pin` component of the Figma. The event pin is larger
 * than the task pin, so an event stays visible among its tasks.
 *
 * @property drawable The pennant of the design: a pole, a flag and a ring on the ground.
 * @property size Width and height of the pin.
 * @property testTag Test tag of the pin.
 */
enum class MapPinKind(@DrawableRes val drawable: Int, val size: Dp, val testTag: String) {
  /** The location of an event: a red flag. */
  EVENT(R.drawable.ic_map_pin_event, size = EventPinSize, testTag = MapPinTestTags.EVENT),
  /** The location of a task: a lime flag with an ink outline. */
  TASK(R.drawable.ic_map_pin_task, size = TaskPinSize, testTag = MapPinTestTags.TASK),
}

/** Side of the square in which the pins are drawn, in the units of the drawables. */
private const val DRAWABLE_SIDE = 32f

/**
 * Centre of the ring at the foot of the pole, in the units of the drawables. It follows the ring
 * drawn in `ic_map_pin_event.xml` and `ic_map_pin_task.xml`: change them together.
 */
private val RING_CENTER = Offset(13.3333f, 26.6667f)

/**
 * Where the ring is in a pin, as a fraction of its width and of its height. A marker is anchored on
 * it, so the ring is on the location and the pin does not hang below it.
 */
internal val MapPinAnchor = Offset(RING_CENTER.x / DRAWABLE_SIDE, RING_CENTER.y / DRAWABLE_SIDE)

/**
 * What the drawables cover, their shadows included, in their units. It follows the drawings of
 * `ic_map_pin_event.xml` and `ic_map_pin_task.xml`: change them together.
 */
private val DRAWING = Rect(left = 6.8f, top = 3f, right = 26.6f, bottom = 31.1f)

/**
 * The room that the drawing of a pin takes on the screen, in dp. A pin keeps this size at every
 * zoom.
 */
internal data class PinFootprint(val width: Double, val height: Double)

/** The size of the drawing of a pin of this kind. */
internal val MapPinKind.footprint: PinFootprint
  get() {
    val scale = size.value / DRAWABLE_SIDE
    return PinFootprint(
        width = (DRAWING.width * scale).toDouble(),
        height = (DRAWING.height * scale).toDouble(),
    )
  }

/**
 * How far the title starts before the end of the square of its pin: the pennant leaves the right of
 * the square empty, so the title would otherwise look detached.
 */
private val TitleOverlap = 8.dp

/** Widest a title pill can be, as in Figma: a longer title is cut with an ellipsis. */
private val TitleMaxWidth = 120.dp

/** Space between the sides of the title pill and its text. */
private val TitleHorizontalPadding = 8.dp

/** Width and height of the event pin. */
private val EventPinSize = 56.dp

/** Width and height of the task pin. */
private val TaskPinSize = 40.dp

/** Space between the top and bottom of the title pill and its text. */
private val TitleVerticalPadding = 2.dp

/**
 * The anchor of a marker whose pin, [pinWidth] wide, is at the left of an image [totalWidth] wide:
 * the ring stays on the location whatever is drawn at the right of the pin.
 */
internal fun mapPinAnchor(pinWidth: Float, totalWidth: Float): Offset =
    Offset(MapPinAnchor.x * pinWidth / totalWidth, MapPinAnchor.y)

/** The anchor of the marker of [TitledMapPinImage], which keeps the ring on the location. */
@Composable
internal fun titledMapPinAnchor(kind: MapPinKind, title: String): Offset {
  val totalWidth = kind.size - TitleOverlap + titlePillWidth(title)
  return mapPinAnchor(kind.size.value, totalWidth.value)
}

/** The image of the pin of this [kind], as designed in Figma. It is not placed on a map. */
@Composable
fun MapPinImage(kind: MapPinKind, modifier: Modifier = Modifier) {
  Image(
      painter = painterResource(kind.drawable),
      contentDescription = null,
      modifier = modifier.size(kind.size).testTag(kind.testTag),
  )
}

/**
 * The pin of this [kind] with its [title] at its right, on one line. It is as high as the pin, and
 * is not placed on a map.
 */
@Composable
internal fun TitledMapPinImage(kind: MapPinKind, title: String, modifier: Modifier = Modifier) {
  // Left to right in every language: the anchor of the marker expects the pin on the left
  CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    Row(
        modifier = modifier.height(kind.size),
        horizontalArrangement = Arrangement.spacedBy(-TitleOverlap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      MapPinImage(kind)
      Text(
          text = title,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          color = MaterialTheme.colorScheme.onSurface,
          style = MaterialTheme.typography.labelMedium,
          modifier =
              Modifier.width(titlePillWidth(title))
                  .background(MaterialTheme.colorScheme.surfaceContainerLowest, CircleShape)
                  .padding(horizontal = TitleHorizontalPadding, vertical = TitleVerticalPadding)
                  .testTag(MapPinTestTags.TITLE),
      )
    }
  }
}

/**
 * Width of the pill of [title]: the width of its text and of its padding, up to [TitleMaxWidth]. It
 * is measured before the pill is drawn, because the anchor of a marker needs it.
 */
@Composable
private fun titlePillWidth(title: String): Dp {
  val measurer = rememberTextMeasurer()
  val style = MaterialTheme.typography.labelMedium
  return with(LocalDensity.current) {
    val padding = TitleHorizontalPadding * 2
    val maxTextWidth = (TitleMaxWidth - padding).roundToPx()
    val text =
        measurer.measure(
            text = title,
            style = style,
            overflow = TextOverflow.Ellipsis,
            maxLines = 1,
            constraints = Constraints(maxWidth = maxTextWidth),
        )
    // One more pixel, so that rounding never cuts a title that fits
    (text.size.width + 1).toDp() + padding
  }
}

/**
 * The image that [MapPin] puts on the map: the pin of this [kind], with its [title] at its right
 * when there is one. It is not placed on a map.
 */
@Composable
internal fun MapPinContent(kind: MapPinKind, title: String?, modifier: Modifier = Modifier) {
  // The modifier gets a node of its own so that a group of pins can have its test tag: the image
  // already has the tag of its kind, and a node keeps only one test tag
  Box(modifier) { if (title == null) MapPinImage(kind) else TitledMapPinImage(kind, title) }
}

/** The position of this location on the map, with the latitude first. */
internal fun GeoPosition.toLatLng(): LatLng = LatLng(latitude, longitude)

/** The position on the map as a [GeoPosition]. */
internal fun LatLng.toGeoPosition(): GeoPosition = GeoPosition(latitude, longitude)

/**
 * Handles a tap on a [MapPin]: calls [onClick] when there is one.
 *
 * @return whether the tap is consumed. A consumed tap does not move the camera.
 */
internal fun handlePinTap(centersOnTap: Boolean, onClick: (() -> Unit)?): Boolean {
  onClick?.invoke()
  return onClick != null || !centersOnTap
}

/**
 * A marker with the pin of the given [kind] on [location], to be put in the content of a
 * `FestivarMap`. The ring at the foot of the pin is on the location. With a [title], the title is
 * shown at the right of the pin.
 *
 * The [kind] of a pin must not change: the marker draws it once, and draws it again only when the
 * [title] changes.
 *
 * @param location Where the pin stands on the map, in latitude and longitude.
 * @param kind What the pin marks, an event or a task, which gives its drawing and its size.
 * @param modifier Applied around the image of the marker, to tag it. Changing it alone does not
 *   draw the marker again.
 * @param title Text shown at the right of the pin, also read by screen readers, or null for a pin
 *   alone.
 * @param centersOnTap Whether a tap on the pin moves the camera to it, as Google Maps does.
 * @param onClick Called when the pin is tapped. A pin with one handles its tap itself: the camera
 *   does not move, whatever [centersOnTap] says.
 */
@Composable
fun MapPin(
    location: GeoPosition,
    kind: MapPinKind,
    modifier: Modifier = Modifier,
    title: String? = null,
    centersOnTap: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
  val anchor = if (title == null) MapPinAnchor else titledMapPinAnchor(kind, title)
  MarkerComposable(
      title.orEmpty(),
      state = rememberUpdatedMarkerState(location.toLatLng()),
      anchor = anchor,
      // The title is only pixels in the image of the marker: screen readers get it from here
      contentDescription = title.orEmpty(),
      // The task pins and their titles stay above the event pin, which would hide them
      zIndex = if (kind == MapPinKind.TASK) 1f else 0f,
      onClick = { handlePinTap(centersOnTap, onClick) },
  ) {
    MapPinContent(kind, title, modifier)
  }
}

/** Preview of the two pins, side by side, and of a task pin with its title. */
@Preview(showBackground = true)
@Composable
internal fun MapPinImagePreview() {
  AppTheme {
    Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
      MapPinImage(MapPinKind.EVENT)
      MapPinImage(MapPinKind.TASK)
      TitledMapPinImage(MapPinKind.TASK, "Set up the bar by the main stage")
    }
  }
}

/**
 * Preview of a map with both pins: the camera is on the event, and the tasks of the event are drawn
 * around it. Use "Run Preview on Device", the panel cannot draw Google Maps.
 */
@Preview(showBackground = true)
@Composable
internal fun MapPinPreview() {
  val event = EPFL_LOCATION
  val task = GeoPosition(event.latitude + 0.002, event.longitude + 0.003)
  AppTheme {
    FestivarMap(event, Modifier.fillMaxSize()) {
      MapPin(event, MapPinKind.EVENT)
      MapPin(task, MapPinKind.TASK, title = "Run power to stage")
    }
  }
}
