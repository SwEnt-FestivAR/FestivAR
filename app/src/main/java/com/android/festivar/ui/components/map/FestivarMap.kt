// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.map

import android.content.Context
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import com.android.festivar.R
import com.android.festivar.model.map.geometry.EPFL_LOCATION
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.ui.theme.AppTheme
import com.android.festivar.ui.theme.isDark
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.maps.android.compose.CameraPositionState
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberUpdatedMarkerState

/** Test tags of [FestivarMap]. */
object FestivarMapTestTags {
  const val MAP = "festivar_map"
}

/** Zoom level that shows the grounds of an event, not the whole city. */
private const val MAP_ZOOM = 16f

/**
 * The dark style on a dark theme, and the default style of Google Maps otherwise.
 *
 * The dark style (`res/raw/map_style_dark.json`) is the night mode sample of the Google Maps
 * documentation, https://developers.google.com/maps/documentation/android-sdk/styling, taken from
 * `tutorials/java/StyledMap/app/src/main/res/raw/style_json.json` of
 * https://github.com/googlemaps-samples/android-samples, which is licensed under the Apache License
 * 2.0 (https://www.apache.org/licenses/LICENSE-2.0).
 */
internal fun mapPropertiesFor(darkTheme: Boolean, context: Context): MapProperties =
    MapProperties(
        mapStyleOptions =
            if (darkTheme) MapStyleOptions.loadRawResourceStyle(context, R.raw.map_style_dark)
            else null
    )

/** The map shows no control of its own, and moves only when [gesturesEnabled]. */
internal fun mapUiSettingsFor(gesturesEnabled: Boolean): MapUiSettings =
    MapUiSettings(
        compassEnabled = false,
        mapToolbarEnabled = false,
        myLocationButtonEnabled = false,
        zoomControlsEnabled = false,
        scrollGesturesEnabled = gesturesEnabled,
        zoomGesturesEnabled = gesturesEnabled,
        rotationGesturesEnabled = gesturesEnabled,
        tiltGesturesEnabled = gesturesEnabled,
    )

/**
 * The camera state of the shared map, centred on [cameraCenter]. The state is built once, so the
 * camera is put back on the new center when [cameraCenter] changes, for example when an event is
 * loaded after its screen is shown. With the same center, a screen that comes back, for example
 * after a screen opened from it, finds the camera where it left it.
 */
@Composable
internal fun rememberFestivarCameraState(cameraCenter: GeoPosition): CameraPositionState {
  val target =
      CameraPosition.fromLatLngZoom(
          LatLng(cameraCenter.latitude, cameraCenter.longitude),
          MAP_ZOOM,
      )
  val cameraPositionState = rememberCameraPositionState { position = target }
  // Saved with the camera: the effect runs again when the map comes back, which is not a change
  var centredOn by rememberSaveable { mutableStateOf(target) }
  LaunchedEffect(target) {
    if (target != centredOn) {
      cameraPositionState.position = target
      centredOn = target
    }
  }
  return cameraPositionState
}

/**
 * A Google map centred on [cameraCenter], with nothing drawn on it: no marker, no polygon and no
 * user location. What goes on the map is passed as [content]. The map does not ask for the location
 * permission.
 *
 * It follows the light and dark theme of [MaterialTheme]. It takes the size of its [modifier], so a
 * screen can put it in a card or give it the whole screen.
 *
 * @param cameraCenter Where the camera looks, for example the location of the event.
 * @param gesturesEnabled Whether the user can move, zoom, rotate and tilt the map.
 * @param contentPadding Part of each side of the map that is covered, so that the Google credit is
 *   drawn inside it. The camera center is in the middle of what is left.
 * @param onMapClick Called with the position the user taps, or with the position of the place of
 *   Google Maps (a shop, a park) when its name is tapped.
 * @param content Markers and polygons, drawn on the map.
 */
@Composable
fun FestivarMap(
    cameraCenter: GeoPosition,
    modifier: Modifier = Modifier,
    gesturesEnabled: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(),
    onMapClick: (GeoPosition) -> Unit = {},
    content: @Composable () -> Unit = {},
) {
  val context = LocalContext.current
  val cameraPositionState = rememberFestivarCameraState(cameraCenter)
  val darkTheme = MaterialTheme.colorScheme.isDark()
  val properties = remember(darkTheme) { mapPropertiesFor(darkTheme, context) }
  val uiSettings = remember(gesturesEnabled) { mapUiSettingsFor(gesturesEnabled) }
  GoogleMap(
      modifier = modifier.testTag(FestivarMapTestTags.MAP),
      cameraPositionState = cameraPositionState,
      properties = properties,
      uiSettings = uiSettings,
      contentPadding = contentPadding,
      onMapClick = { onMapClick(it.toGeoPosition()) },
      // Google Maps does not report a tap on the name of a place as a tap on the map.
      onPOIClick = { onMapClick(it.latLng.toGeoPosition()) },
      content = content,
  )
}

/** Preview of the map: use "Run Preview on Device", the preview panel cannot draw Google Maps. */
@Preview(showBackground = true)
@Composable
internal fun FestivarMapPreview() {
  AppTheme {
    FestivarMap(EPFL_LOCATION, Modifier.fillMaxSize(), gesturesEnabled = true) {
      Marker(
          state =
              rememberUpdatedMarkerState(
                  position = LatLng(EPFL_LOCATION.latitude, EPFL_LOCATION.longitude)
              )
      )
    }
  }
}
