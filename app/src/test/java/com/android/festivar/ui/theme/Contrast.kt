// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/** The WCAG contrast ratio between [a] and [b], from 1 to 21. */
internal fun contrast(a: Color, b: Color): Float {
  val lighter = maxOf(a.luminance(), b.luminance())
  val darker = minOf(a.luminance(), b.luminance())
  return (lighter + 0.05f) / (darker + 0.05f)
}
