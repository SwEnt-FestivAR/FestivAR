// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.task.details

import com.android.festivar.model.map.geometry.EPFL_LOCATION
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.ui.components.map.MapPinKind
import org.junit.Assert.assertEquals
import org.junit.Test

class TaskMapCardTest {
  /** Breaks if the task map draws a pin that is not a task pin. */
  @Test
  fun taskMapPin_isATaskPin() {
    assertEquals(MapPinKind.TASK, taskMapPin(EPFL_LOCATION).kind)
  }

  /** Breaks if the task pin is not on the location the card is given. */
  @Test
  fun taskMapPin_putsThePinOnTheLocation() {
    assertEquals(EPFL_LOCATION, taskMapPin(EPFL_LOCATION).position)
  }

  /** Breaks if the pin follows a hardcoded point and not the location the card is given. */
  @Test
  fun taskMapPin_followsAnotherLocation() {
    val elsewhere = GeoPosition(latitude = 46.2, longitude = 6.1)

    assertEquals(elsewhere, taskMapPin(elsewhere).position)
  }
}
