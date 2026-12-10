// Co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
package com.android.festivar.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.text.TextLayoutResult

/**
 * Whether this text node shows all its text on one line: no second line and nothing left out. Call
 * it on the Text node itself, found in the unmerged tree.
 */
internal fun SemanticsNodeInteraction.textFitsOnOneLine(): Boolean {
  val layouts = mutableListOf<TextLayoutResult>()
  fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
  return layouts.single().let { it.lineCount == 1 && !it.multiParagraph.didExceedMaxLines }
}
