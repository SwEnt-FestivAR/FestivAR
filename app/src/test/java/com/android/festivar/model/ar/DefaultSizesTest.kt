// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.ar

import com.android.festivar.model.map.placedobject.PlacedObjectKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultSizesTest {

  /**
   * Breaks if a kind gets a width, a depth or a height that is zero, negative or not finite: its
   * object would be invisible or turned inside out in AR.
   */
  @Test
  fun everyKindHasASizeThatCanBeDrawn() {
    PlacedObjectKind.entries.forEach { kind ->
      val size = kind.defaultSize()
      listOf(size.widthMeters, size.depthMeters, size.heightMeters).forEach {
        assertTrue("$kind has $size", it.isFinite() && it > 0.0)
      }
    }
  }

  /** Breaks if two kinds get the same size, so that they cannot be told apart once placed. */
  @Test
  fun noTwoKindsHaveTheSameSize() {
    val sizes = PlacedObjectKind.entries.map { it.defaultSize() }

    assertEquals(sizes.size, sizes.distinct().size)
  }
}
