// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.forms

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable

/**
 * Blocks system back while a save runs, and leaves it untouched otherwise.
 *
 * For a screen with no back of its own, such as a start screen, where [FormBackHandling] cannot be
 * used: it always takes back over and needs an `onBack` to leave. Leaving during a save would not
 * undo a save that has started.
 *
 * @param isSaving Whether a save runs, read at composition: pass a value from Compose state.
 */
@Composable
fun SavingBackHandler(isSaving: Boolean) {
  BackHandler(enabled = isSaving) {}
}
