// Co-authored-by: OpenAI Codex <noreply@openai.com>
package com.android.festivar.ui.ar

import android.graphics.Paint
import android.graphics.Typeface
import com.android.festivar.model.map.placedobject.PLACED_OBJECT_NAME_MAX_LENGTH
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ArObjectLabelTest {
  /** Breaks if the font shrinks a short name that fits the bitmap at its normal size. */
  @Test
  fun aShortNameKeepsTheNormalFontSize() {
    assertEquals(48f, objectLabelFontSize("Tent 1"), 0f)
  }

  /** Breaks if a valid wide name is clipped by the label bitmap or rendered at zero size. */
  @Test
  fun aWideNameFitsInsideTheLabel() {
    val name = "W".repeat(PLACED_OBJECT_NAME_MAX_LENGTH)
    val paint =
        Paint().apply {
          typeface = Typeface.DEFAULT_BOLD
          textSize = 48f
        }
    assertTrue(paint.measureText(name) > 512f)

    paint.textSize = objectLabelFontSize(name)

    assertTrue(paint.textSize > 0f)
    assertTrue(paint.measureText(name) <= 512f)
  }
}
