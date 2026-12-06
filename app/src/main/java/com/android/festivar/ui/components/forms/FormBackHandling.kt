// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.forms

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

/**
 * Back handling shared by the forms: going back, by the system or by the top bar button passed to
 * [content] as `requestBack`, does nothing while a save runs, asks first in a discard dialog when
 * [needsConfirmation], and otherwise leaves at once.
 *
 * A save that has started cannot be undone by leaving, so the saved item could still appear after
 * the user chose to discard it: back does nothing meanwhile.
 *
 * [isSaving] and [needsConfirmation] are read when back is pressed, not at composition: a back that
 * comes right after a state change, before the next recomposition, would otherwise act on the old
 * values.
 *
 * @param isSaving Gives whether a save is running.
 * @param needsConfirmation Gives whether leaving would lose something.
 * @param onBack Called when the user leaves, at once or after confirming the discard.
 * @param discardDialog Draws the discard dialog, given what to call when the user confirms the
 *   discard and when they keep editing.
 * @param content The form, given the `requestBack` to call from its back button.
 */
@Composable
fun FormBackHandling(
    isSaving: () -> Boolean,
    needsConfirmation: () -> Boolean,
    onBack: () -> Unit,
    discardDialog: @Composable (onConfirm: () -> Unit, onDismiss: () -> Unit) -> Unit,
    content: @Composable (requestBack: () -> Unit) -> Unit,
) {
  var askToDiscard by rememberSaveable { mutableStateOf(false) }
  val requestBack: () -> Unit = {
    if (!isSaving()) {
      if (needsConfirmation()) askToDiscard = true else onBack()
    }
  }
  // Stays enabled during a save, as a disabled handler would let system back close the screen.
  BackHandler(onBack = requestBack)

  content(requestBack)

  if (askToDiscard) {
    discardDialog(
        {
          askToDiscard = false
          onBack()
        },
        { askToDiscard = false },
    )
  }
}
