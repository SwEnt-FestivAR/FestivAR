// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.ar

import com.android.festivar.R
import com.android.festivar.model.map.geometry.LocalPosition
import com.android.festivar.model.map.placedobject.PlacedObject
import com.android.festivar.model.map.placedobject.PlacedObjectKind
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class ArLayoutOverlayFunctionsTest {

  private fun placed(id: String, kind: PlacedObjectKind) =
      PlacedObject(id, "e", id, kind, LocalPosition(0.0, 0.0), 1.0, 1.0, 1.0, 0.0)

  /** Breaks if a whole size is shown with a useless decimal, as "6.0". */
  @Test
  fun aWholeSizeHasNoDecimal() {
    assertEquals("6", formatMeters(6.0, Locale.ENGLISH))
  }

  /** Breaks if a size that is not whole loses its decimal. */
  @Test
  fun aSizeThatIsNotWholeKeepsOneDecimal() {
    assertEquals("1.8", formatMeters(1.8, Locale.ENGLISH))
  }

  /** Breaks if a size is not written the way the language of the phone writes numbers. */
  @Test
  fun aSizeFollowsTheLanguage() {
    assertEquals("1,8", formatMeters(1.8, Locale.FRENCH))
  }

  /** Breaks if a kind is named with the label of another. */
  @Test
  fun eachKindHasItsOwnLabel() {
    assertEquals(R.string.ar_kind_stage, PlacedObjectKind.STAGE.labelRes())
    assertEquals(R.string.ar_kind_tent, PlacedObjectKind.TENT.labelRes())
    assertEquals(R.string.ar_kind_table, PlacedObjectKind.TABLE.labelRes())
    assertEquals(R.string.ar_kind_bar, PlacedObjectKind.BAR.labelRes())
    assertEquals(R.string.ar_kind_barrier, PlacedObjectKind.BARRIER.labelRes())
    assertEquals(R.string.ar_kind_other, PlacedObjectKind.OTHER.labelRes())
  }

  /**
   * Breaks if a kind without objects gets a chip, if a kind is listed twice, or if the kinds leave
   * the order of [PlacedObjectKind].
   */
  @Test
  fun theKindsAreThoseOfTheObjectsInTheirOrder() {
    val objects =
        listOf(
            placed("t1", PlacedObjectKind.TENT),
            placed("s", PlacedObjectKind.STAGE),
            placed("t2", PlacedObjectKind.TENT),
        )

    assertEquals(listOf(PlacedObjectKind.STAGE, PlacedObjectKind.TENT), kindsWithObjects(objects))
  }
}
