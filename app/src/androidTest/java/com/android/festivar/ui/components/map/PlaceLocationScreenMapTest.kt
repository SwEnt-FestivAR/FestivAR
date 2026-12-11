// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.map

import android.os.SystemClock
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.map.geometry.EPFL_LOCATION
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.ui.task.location.TaskLocationKind
import com.android.festivar.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The taps on the map of [PlaceLocationScreen], which only a device can make. */
@RunWith(AndroidJUnit4::class)
class PlaceLocationScreenMapTest {
  @get:Rule val composeTestRule = createComposeRule()

  /**
   * Breaks if a tap on the map is not reported to the screen, or if the sheet moves the camera away
   * from the middle of the map.
   */
  @Test
  fun map_whenTappedInTheMiddle_reportsTheCameraCenter() {
    var tapped: GeoPosition? = null
    composeTestRule.setContent {
      AppTheme {
        PlaceLocationScreen(
            state = LocationUiState(isLoading = false),
            cameraCenter = EPFL_LOCATION,
            kind = TaskLocationKind,
            onBack = {},
            onMapClick = { tapped = it },
            onNameChange = {},
            onSave = {},
            modifier = Modifier.fillMaxSize(),
        )
      }
    }

    // The map does not tell when it is ready: tap its middle, again and again, until it answers.
    // The taps are spaced so that two of them are not read as a double tap, which zooms.
    var lastTap = 0L
    composeTestRule.waitUntil(timeoutMillis = 20_000) {
      if (tapped == null && SystemClock.uptimeMillis() - lastTap > 1_000) {
        lastTap = SystemClock.uptimeMillis()
        composeTestRule.onNodeWithTag(FestivarMapTestTags.MAP).performTouchInput { click() }
      }
      tapped != null
    }

    assertEquals(EPFL_LOCATION.latitude, tapped!!.latitude, 0.001)
    assertEquals(EPFL_LOCATION.longitude, tapped!!.longitude, 0.001)
  }
}
