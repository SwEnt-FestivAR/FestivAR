// Co-authored-by: OpenAI Codex <noreply@openai.com>
package com.android.festivar.ui.ar

import android.graphics.Paint
import android.graphics.Typeface

private const val LABEL_FONT_SIZE_PX = 48f
// SceneView 4.70 renders each label on a 512 px bitmap. Keep 16 px free at each edge.
private const val LABEL_TEXT_WIDTH_PX = 480f

/** Fits the whole name into the SceneView label using its default bold typeface. */
internal fun objectLabelFontSize(name: String): Float {
  val paint =
      Paint().apply {
        typeface = Typeface.DEFAULT_BOLD
        textSize = LABEL_FONT_SIZE_PX
      }
  val width = paint.measureText(name)
  return LABEL_FONT_SIZE_PX * (LABEL_TEXT_WIDTH_PX / maxOf(LABEL_TEXT_WIDTH_PX, width))
}
