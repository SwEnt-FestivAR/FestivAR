---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
tags: [festivar, shared-components]
area: Shared components
---
# Dialogs

The `ui/components/dialogs` package holds the dialogs shared by the screens. There are two kinds. `FestivarConfirmDialog` and `FestivarDiscardDialog` are Material `AlertDialog`s with a title, a message and two text buttons. `MemberDialog` and `OptionPickerDialog` are custom dialogs built on a plain `Dialog` with the shared rounded card `DialogSurface` and a close button. None of them holds state: the caller decides when a dialog is shown and what its buttons do.

## FestivarConfirmDialog

- An `AlertDialog` with 20dp rounded corners, `title` as its title, `message` as its text, a confirm button and a dismiss button. Both buttons are the internal `DialogButton`.
- The confirm button calls `onConfirm`. Its label is drawn in `error` when `destructive` is true, otherwise in `primary`.
- The dismiss button, and a tap outside the dialog or the back gesture (`onDismissRequest`), call `onDismiss`. The dismiss label is always drawn in `onSurfaceVariant`, so the button that steps back is quieter than the one that acts.
- The dialog does not close itself: the caller removes it from the composition in its callbacks.
- Parameters:
  - `title: String`: what is asked, e.g. "Discard this task?".
  - `message: String`: what happens if the user confirms.
  - `confirmText: String`: label of the button that does the action.
  - `dismissText: String`: label of the button that keeps things as they are.
  - `onConfirm: () -> Unit`: called when the user confirms.
  - `onDismiss: () -> Unit`: called when the user cancels or taps outside.
  - `modifier: Modifier = Modifier`: applied to the `AlertDialog`.
  - `confirmModifier: Modifier = Modifier`: applied to the confirm button, e.g. for a test tag.
  - `dismissModifier: Modifier = Modifier`: applied to the dismiss button, e.g. for a test tag.
  - `destructive: Boolean = true`: whether the confirm label is drawn in the error colour (true) or in `primary` (false). The dismiss label does not depend on it.
- Test tags: none of its own. Callers tag the dialog and its buttons through the three modifiers.
- Used in: `ui/authentication/login/LoginScreen.kt` ([[Authentication]]); `ui/chat/details/ChatDetailsScreen.kt` ([[Chat]]); `ui/event/create/CreateEventScreen.kt`, `ui/event/details/EventDetailsMembers.kt`, `ui/event/details/EventDetailsScreen.kt`, `ui/event/edit/EditEventScreen.kt` ([[Events]]); `ui/profile/ProfileScreen.kt` ([[Profile and users]]); `ui/task/details/TaskDetailsScreen.kt` ([[Tasks]]); `ui/voicenote/VoiceNoteSection.kt` ([[Voice notes and audio]]).

## FestivarDiscardDialog

- A `FestivarConfirmDialog` with fixed button labels: "Discard" (`R.string.discard_confirm`) and "Keep editing" (`R.string.discard_keep`). It does not pass `destructive`, so the "Discard" label is in the error colour.
- Parameters:
  - `title: String`: what is asked, e.g. "Discard this task?".
  - `onConfirm: () -> Unit`: called when the user discards.
  - `onDismiss: () -> Unit`: called when the user keeps editing or taps outside.
  - `modifier: Modifier = Modifier`: applied to the dialog.
  - `message: String = stringResource(R.string.discard_message)`: the text, by default "What you typed will be lost.".
  - `confirmModifier: Modifier = Modifier`: applied to the "Discard" button.
  - `dismissModifier: Modifier = Modifier`: applied to the "Keep editing" button.
- Test tags: none of its own.
- Used in: `ui/announcement/AnnouncementFormUi.kt` ([[Announcements]]); `ui/event/create/CreateEventScreen.kt`, `ui/event/edit/EditEventScreen.kt` ([[Events]]); `ui/task/TaskForm.kt` ([[Tasks]]).

## MemberDialog

- A `Dialog` showing one member in a `DialogSurface` card. First row: the user's `Avatar` at 56dp ([[People components]]), then the name `"${user.name} ${user.surname}".trim()` in `titleLarge` with, under it, a `FlowRow` holding the optional `badge` composable and the optional `supportingText` (`bodySmall`, `onSurfaceVariant`), then a close button at the top right.
- If `actions` is not empty, a second row shows one button per action, side by side with equal width and equal height (at least 48dp), 8dp apart. A normal action is filled with `inverseSurface` and `inverseOnSurface` text. A `destructive` action has a `surface` container, `error` text and a 1dp `outlineVariant` border. A label too long for one line wraps on two lines and then ends with an ellipsis. A disabled action cannot be tapped.
- The close button and a tap outside the dialog call `onDismiss`. Tapping an action only calls its `onClick`; the dialog does not close itself.
- Parameters:
  - `user: User`: the member shown.
  - `onDismiss: () -> Unit`: called by the close button or a tap outside.
  - `modifier: Modifier = Modifier`: applied to the card, before its test tag.
  - `badge: (@Composable () -> Unit)? = null`: content shown under the name, before the supporting text.
  - `supportingText: String? = null`: a line shown under the name.
  - `actions: List<MemberDialogAction> = emptyList()`: the buttons under the member.
- `MemberDialogAction` is a data class: `label: String`, `onClick: () -> Unit`, `destructive: Boolean = false`, `enabled: Boolean = true`.
- Test tags: `MemberDialogTestTags`: `DIALOG = "memberDialog"` on the card, `CLOSE_BUTTON = "memberDialogCloseButton"` on the close button, and `action(label) = "memberDialogAction_$label"` on each action button. The action tag depends on the displayed label.
- Used in: `ui/event/details/EventDetailsMembers.kt` ([[Events]]).

## OptionPickerDialog

- A generic `Dialog` (`<T>`) to pick one of `options`, in a `DialogSurface` card: a row with `title` in `titleLarge` and a close button, then one row per option, 6dp apart, each with 12dp rounded corners on `surfaceContainerLowest`. The caller draws the content of a row with the `option` lambda.
- A row whose value equals `current` is the current one: it gets a 1dp `outlineVariant` border, shows `currentLabel` in `labelMedium` at its end, and is not clickable. Every other row shows a right chevron and is clickable while `enabled` is true; tapping it calls `onPick(value)`.
- The close button and a tap outside call `onDismiss`. The dialog does not close itself after a pick.
- Parameters:
  - `title: String`: the title of the dialog.
  - `options: List<T>`: the choices, one row each, in this order.
  - `onPick: (T) -> Unit`: called with the option of the tapped row.
  - `onDismiss: () -> Unit`: called by the close button or a tap outside.
  - `modifier: Modifier = Modifier`: applied to the card, before its test tag.
  - `current: T? = null`: the option already chosen, shown as not clickable.
  - `currentLabel: String = ""`: the text shown at the end of the current row.
  - `enabled: Boolean = true`: whether the other rows react to taps.
  - `option: @Composable (T) -> Unit`: draws the content of the row of one option.
- Test tags: `OptionPickerDialogTestTags`: `DIALOG = "optionPickerDialog"`, `CLOSE_BUTTON = "optionPickerCloseButton"`, and `option(index) = "optionPickerOption_$index"` on each row, by position in `options`.
- Used in: `ui/event/details/EventDetailsMembers.kt` ([[Events]]).

## Internal parts (DialogParts.kt)

These three composables are `internal`, so only code in the app module uses them. In practice they are used only inside `ui/components`.

- `DialogSurface(modifier: Modifier, content: @Composable () -> Unit)`: the card of the custom dialogs. A full-width `Surface` with 20dp rounded corners in `surfaceContainerHigh`, whose content is a `Column` padded 20dp at the start, top and bottom and 12dp at the end. Used by `MemberDialog` and `OptionPickerDialog`.
- `DialogCloseButton(onClick: () -> Unit, modifier: Modifier = Modifier)`: a 40dp `IconButton` with the `Close` icon and the content description "Close" (`R.string.action_close`). Used by `MemberDialog` and `OptionPickerDialog`.
- `DialogButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, contentColor: Color = MaterialTheme.colorScheme.primary)`: a `TextButton` whose label colour is `contentColor`, `primary` by default for the button that does the action. A button that steps back passes `onSurfaceVariant`, and a destructive confirm passes `error`. Used by `FestivarConfirmDialog` and by `FestivarTimePickerDialog` in [[Date and time components]].

## Files

- `app/src/main/java/com/android/festivar/ui/components/dialogs/ConfirmDialog.kt`: `FestivarConfirmDialog`, `FestivarDiscardDialog`, one preview.
- `app/src/main/java/com/android/festivar/ui/components/dialogs/DialogParts.kt`: `DialogSurface`, `DialogCloseButton`, `DialogButton`.
- `app/src/main/java/com/android/festivar/ui/components/dialogs/MemberDialog.kt`: `MemberDialogTestTags`, `MemberDialogAction`, `MemberDialog`.
- `app/src/main/java/com/android/festivar/ui/components/dialogs/OptionPickerDialog.kt`: `OptionPickerDialogTestTags`, `OptionPickerDialog`.

## Related

- [[Shared components]]
- [[People components]] (`Avatar`)
- [[Date and time components]] (the time picker dialog and the full-screen date range picker live there)
- [[Events]]
