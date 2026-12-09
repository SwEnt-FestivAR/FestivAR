---
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
tags: [festivar, shared-components]
area: Shared components
---
# Form back handling

Two composables in `ui/components/forms` decide what going back does on a form. `FormBackHandling` is for the forms that have a back of their own (the top bar arrow and the system back). `SavingBackHandler` is for a screen with no back of its own, such as a start screen. Both are stateless apart from the dialog flag below.

## FormBackHandling

Going back, by the system or by the top bar button the form calls as `requestBack`:

- while a save runs, nothing happens, with no dialog: leaving would not undo a save that has started;
- when the form says leaving would lose something, a discard dialog asks first: "Discard" leaves, "Keep editing" closes it;
- otherwise the screen leaves at once, and also when the form gives no dialog at all.

`isSaving` and the confirmation are lambdas read when back is pressed, not at composition, so a back right after a state change acts on the new values. The system back handler stays enabled during a save, so system back cannot close the screen either. The only state held is `askToDiscard` (`rememberSaveable`), so the dialog survives rotation.

### Parameters

- `isSaving: () -> Boolean`: whether a save is running.
- `onBack: () -> Unit`: called when the user leaves, at once or after confirming the discard.
- `discard: FormDiscard? = null`: the dialog, or `null` for a form that never asks.
- `content: @Composable (requestBack: () -> Unit) -> Unit`: the form, given the `requestBack` to call from its back button.

### FormDiscard and DiscardDialogTags

- `FormDiscard(needsConfirmation: () -> Boolean, title: Int, tags: DiscardDialogTags, message: Int = R.string.discard_message)`: when the dialog asks and what it says.
- `DiscardDialogTags(dialog, discardButton, keepEditingButton)`: the test tags of the dialog and its two buttons.
- `FormDiscardDialog(discard, onConfirm, onDismiss)`: the dialog itself (a [[Dialogs]] `FestivarDiscardDialog` with the tags of `discard`). It is public so that the previews of the forms can draw it alone.

Each form keeps its own texts and tags in a small helper: `taskDiscard(title, needsConfirmation)` for the task forms ([[Task form]]) and `announcementDiscard(title, tags, message, needsConfirmation)` for the announcement forms ([[Announcement form]]).

## SavingBackHandler

`SavingBackHandler(isSaving: Boolean)` blocks system back only while `isSaving`, and leaves it untouched otherwise. It is for a screen where `FormBackHandling` cannot be used because it always takes back over and needs an `onBack` to leave. Leaving during a save would not undo a save that has started. `isSaving` is read at composition, so a value from Compose state must be passed.

## Test tags

None of its own: each form passes its tags through `DiscardDialogTags`.

## Files

- `app/src/main/java/com/android/festivar/ui/components/forms/FormBackHandling.kt`
- `app/src/main/java/com/android/festivar/ui/components/forms/SavingBackHandler.kt`

## Related

- [[Shared components]]
- [[Dialogs]] (`FestivarDiscardDialog`)
- [[Task form]]
- [[Announcement form]]
