// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.ar

import com.android.festivar.R
import com.android.festivar.model.map.geometry.LocalPosition
import com.android.festivar.model.map.placedobject.PLACED_OBJECT_NAME_MAX_LENGTH
import com.android.festivar.model.map.placedobject.PlacedObject
import com.android.festivar.model.map.placedobject.PlacedObjectKind
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

  /** Breaks if a name of only spaces is accepted, which the object would refuse when built. */
  @Test
  fun aBlankNameIsRefused() {
    assertNull(objectNameToAdd("   "))
  }

  /** Breaks if the spaces around a name are stored with it. */
  @Test
  fun aNameIsTrimmed() {
    assertEquals("Bar 2", objectNameToAdd("  Bar 2 "))
  }

  /** Breaks if a name longer than an object may have is accepted. */
  @Test
  fun aNameTooLongIsRefused() {
    assertNull(objectNameToAdd("a".repeat(PLACED_OBJECT_NAME_MAX_LENGTH + 1)))
  }

  /** Breaks if a name of exactly the longest length is refused. */
  @Test
  fun aNameOfTheLongestLengthIsAccepted() {
    val name = "a".repeat(PLACED_OBJECT_NAME_MAX_LENGTH)

    assertEquals(name, objectNameToAdd(name))
  }
}
