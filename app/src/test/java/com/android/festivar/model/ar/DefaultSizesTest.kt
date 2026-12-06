// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.ar

import com.android.festivar.model.map.placedobject.PlacedObjectKind
import org.junit.Assert.assertEquals
import org.junit.Test

class DefaultSizesTest {

  /** Breaks if a kind gets the size of another, or none. */
  @Test
  fun eachKindHasItsOwnSize() {
    assertEquals(ObjectSize(6.0, 4.0, 1.0), PlacedObjectKind.STAGE.defaultSize())
    assertEquals(ObjectSize(3.0, 3.0, 2.5), PlacedObjectKind.TENT.defaultSize())
    assertEquals(ObjectSize(1.8, 0.8, 0.75), PlacedObjectKind.TABLE.defaultSize())
    assertEquals(ObjectSize(2.0, 0.6, 1.1), PlacedObjectKind.BAR.defaultSize())
    assertEquals(ObjectSize(2.5, 0.1, 1.1), PlacedObjectKind.BARRIER.defaultSize())
    assertEquals(ObjectSize(1.0, 1.0, 1.0), PlacedObjectKind.OTHER.defaultSize())
  }
}
