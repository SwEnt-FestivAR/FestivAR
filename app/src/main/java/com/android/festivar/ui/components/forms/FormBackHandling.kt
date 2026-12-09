// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.forms

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.android.festivar.R
import com.android.festivar.ui.components.dialogs.FestivarDiscardDialog

/**
 * The test tags of a form's discard dialog.
 *
 * @property dialog The dialog itself.
 * @property discardButton The button that leaves the form.
 * @property keepEditingButton The button that stays on the form.
 */
data class DiscardDialogTags(
    val dialog: String,
    val discardButton: String,
    val keepEditingButton: String,
)

/**
 * The discard dialog of a form: when it is asked, and what it says.
 *
 * @property needsConfirmation Gives whether leaving would lose something, so the dialog asks first.
 * @property title The question the dialog asks.
 * @property tags The test tags of the dialog and of its two buttons.
 * @property message What the dialog says is lost.
 */
data class FormDiscard(
    val needsConfirmation: () -> Boolean,
    @StringRes val title: Int,
    val tags: DiscardDialogTags,
    @StringRes val message: Int = R.string.discard_message,
)

/**
 * Back handling shared by the forms. Going back, by the system or by the top bar button passed to
 * [content] as `requestBack`:
 * - does nothing while a save runs: leaving would not undo a save that has started, so the saved
 *   item could still appear after the user chose to leave;
 * - asks first in the discard dialog of [discard] when it needs a confirmation;
 * - otherwise leaves at once.
 *
 * [isSaving] and the confirmation are read when back is pressed, not at composition: a back that
 * comes right after a state change, before the next recomposition, would otherwise act on the old
 * values.
 *
 * @param isSaving Gives whether a save is running.
 * @param onBack Called when the user leaves, at once or after confirming the discard.
 * @param discard The discard dialog, or null for a form that never asks before leaving.
 * @param content The form, given the `requestBack` to call from its back button.
 */
@Composable
fun FormBackHandling(
    isSaving: () -> Boolean,
    onBack: () -> Unit,
    discard: FormDiscard? = null,
    content: @Composable (requestBack: () -> Unit) -> Unit,
) {
  var askToDiscard by rememberSaveable { mutableStateOf(false) }
  val requestBack: () -> Unit = {
    if (!isSaving()) {
      if (discard?.needsConfirmation?.invoke() == true) askToDiscard = true else onBack()
    }
  }
  // Stays enabled during a save, as a disabled handler would let system back close the screen.
  BackHandler(onBack = requestBack)

  content(requestBack)

  discard
      ?.takeIf { askToDiscard }
      ?.let {
        FormDiscardDialog(
            discard = it,
            // No save check: the dialog is modal and opens only when no save runs.
            onConfirm = {
              askToDiscard = false
              onBack()
            },
            onDismiss = { askToDiscard = false },
        )
      }
}

/** The discard dialog of [discard], also drawn alone by the previews of the forms. */
@Composable
fun FormDiscardDialog(discard: FormDiscard, onConfirm: () -> Unit, onDismiss: () -> Unit) {
  FestivarDiscardDialog(
      title = stringResource(discard.title),
      message = stringResource(discard.message),
      onConfirm = onConfirm,
      onDismiss = onDismiss,
      modifier = Modifier.testTag(discard.tags.dialog),
      confirmModifier = Modifier.testTag(discard.tags.discardButton),
      dismissModifier = Modifier.testTag(discard.tags.keepEditingButton),
  )
}
