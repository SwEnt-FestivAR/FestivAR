---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
tags: [festivar, shared-components]
area: Shared components
---
# Form components

The `ui/components/forms` package holds the inputs of the forms: the outlined text field `FestivarTextField` with its length limit, the read-only `FestivarPickerField` that opens a picker, the error line under a field (`FestivarFieldError`, `FestivarFieldWithError`) with the `FieldError` enum that the form ViewModels use, the number stepper `FestivarStepper`, and the single-choice chip row `FestivarChipSelector`. All of them are stateless except for the text typed in a typeable stepper: the form owns the values and the errors.

## FestivarTextField

- A full-width Material `OutlinedTextField` with a 12dp rounded shape, the label on the border, text in `bodyLarge`, and Material's own colours: the field sets none, so the focused border, focused label and cursor are drawn in `primary`.
- Length limit: every edit goes through `limitEdit(value, newText, maxLength)` before `onValueChange` is called, so text typed or pasted past `maxLength` is cut off. If the field already holds a text longer than `maxLength`, that text is kept but cannot grow, and the field is drawn as invalid (`isError || value.length > maxLength`).
- With `showCounter`, a "length/maxLength" counter (`"${value.length}/$maxLength"`, `bodySmall`) is shown as supporting text under the field.
- The field does not show an error message itself. The message goes under it with `FestivarFieldError` or `FestivarFieldWithError`.
- Parameters:
  - `value: String`: the current text.
  - `onValueChange: (String) -> Unit`: called with the new text, already limited.
  - `label: String`: the label on the border.
  - `modifier: Modifier = Modifier`: applied to the field, before `fillMaxWidth()`; the place for a test tag.
  - `enabled: Boolean = true`: a disabled field is greyed out and takes no input.
  - `singleLine: Boolean = true`: one line, or multi-line when false.
  - `isError: Boolean = false`: draws the field as invalid.
  - `keyboardOptions: KeyboardOptions = KeyboardOptions.Default`: the keyboard to show.
  - `keyboardActions: KeyboardActions = KeyboardActions.Default`: the IME actions.
  - `visualTransformation: VisualTransformation = VisualTransformation.None`: how the text is displayed, e.g. `PasswordVisualTransformation`.
  - `trailingIcon: (@Composable () -> Unit)? = null`: content at the end of the field.
  - `maxLength: Int = DEFAULT_MAX_LENGTH`: maximum number of characters.
  - `showCounter: Boolean = false`: whether the counter is shown.
- Length constants in the same file: `DEFAULT_MAX_LENGTH = 80` (a title or a name), `LONG_TEXT_MAX_LENGTH = 500` (a description), `CREDENTIAL_MAX_LENGTH = 320` (an email or a password).
- Test tags: `FestivarTextFieldTestTags.COUNTER = "festivarTextFieldCounter"` on the counter text. The field itself has no tag of its own.
- Used in: `ui/announcement/AnnouncementFormUi.kt` ([[Announcements]]); `ui/authentication/forgotpassword/ForgotPasswordScreen.kt`, `ui/authentication/login/LoginScreen.kt`, `ui/authentication/signup/SignUpScreen.kt` ([[Authentication]]); `ui/chat/ChatFormContent.kt` ([[Chat]]); `ui/components/map/LocationSearchField.kt` ([[Map and AR]]); `ui/event/EventFields.kt` ([[Events]]); `ui/profile/ProfileScreen.kt` ([[Profile and users]]); `ui/task/create/CreateTaskScreen.kt` ([[Tasks]]).
- Constants used outside: `LONG_TEXT_MAX_LENGTH` in `AnnouncementFormUi.kt`, `EventFields.kt`, `CreateTaskScreen.kt`; `CREDENTIAL_MAX_LENGTH` in the three authentication screens; `ui/components/map/LocationSearchField.kt` passes its own `LOCATION_FIELD_MAX_LENGTH` (1000).

### limitEdit

`internal fun limitEdit(old: String, new: String, maxLength: Int): String` fits one edit in the limit by cutting only what was typed or pasted.

- The effective limit is `maxOf(maxLength, old.length)`, so an `old` text that is already too long is kept but cannot grow.
- If `new` fits in the limit, it is returned unchanged.
- Otherwise the typed part is what lies between the prefix and the suffix that `new` shares with `old`. Only that part is shortened to the room left; the text before and after it is kept.
- If the cut would fall after a high surrogate (the first half of an emoji or another character outside the BMP), one more char is removed so that half a character is never kept.
- Examples from the KDoc, with a limit of 5: typing "X" in the middle of "abcde" keeps "abcde"; pasting "0123456789" over the whole of "abc" gives "01234".

## FestivarPickerField

- Looks like `FestivarTextField` (same shape, colours and text style) but is `readOnly`: it shows `value` on one line and cannot be typed into. A tap calls `onClick`, which the caller uses to open a picker.
- The tap is detected on the field's `MutableInteractionSource`, because a read-only text field has no click callback: `onClick` is called on each `PressInteraction.Release` that the field reports.
- Parameters:
  - `value: String`: the text shown, empty while nothing is picked.
  - `label: String`: the label on the border.
  - `onClick: () -> Unit`: called when the field is tapped.
  - `modifier: Modifier = Modifier`: applied to the field, before `fillMaxWidth()`.
  - `enabled: Boolean = true`: whether the field reacts to taps.
  - `isError: Boolean = false`: draws the field as invalid.
- Test tags: none.
- Used in: only `FestivarDatesAndTimes` in [[Date and time components]].

## FestivarFieldError

- One line of text in `bodySmall` and the `error` colour, full width, inset 16dp from the start and 4dp from the top, to sit under a field.
- Parameters: `message: String` (the text), `modifier: Modifier = Modifier`.
- Test tags: none.
- Used in: `ui/announcement/AnnouncementFormUi.kt` ([[Announcements]]); `ui/chat/ChatFormContent.kt` ([[Chat]]); `ui/event/create/CreateEventScreen.kt`, `ui/event/edit/EditEventScreen.kt` ([[Events]]); `ui/profile/ProfileScreen.kt` ([[Profile and users]]); `ui/task/create/CreateTaskScreen.kt` ([[Tasks]]).

## FieldError

Enum of what can be wrong with a field of a form. The ViewModels and form classes produce these values; `fieldErrorMessageRes(error: FieldError): Int` maps each one to its string resource.

| Value | Meaning in the code | Message (`strings.xml`) |
|---|---|---|
| `EMPTY_TITLE` | the title was edited and is now blank | "Give the task a title" (`field_error_empty_title`) |
| `EMPTY_EVENT_NAME` | the event name was edited and is now blank | "Give the event a name" (`field_error_empty_event_name`) |
| `EMPTY_ANNOUNCEMENT_TITLE` | the announcement title was edited and is now blank | "Give the announcement a title" (`field_error_empty_announcement_title`) |
| `EMPTY_ANNOUNCEMENT_CONTENT` | the announcement content was edited and is now blank | "Write the announcement" (`field_error_empty_announcement_content`) |
| `EMPTY_CHAT_NAME` | the chat name was edited and is now blank | "Give the chat a name" (`field_error_empty_chat_name`) |
| `TOO_LONG_CHAT_NAME` | the chat name is longer than its limit | "Chat name is too long" (`field_error_too_long_chat_name`) |
| `END_BEFORE_START` | the end is before the start | "Ends before it starts" (`field_error_end_before_start`) |
| `INVALID_ESTIMATED_TIME` | the estimated time is not a number of minutes of at least 1 | "Enter at least 1 minute" (`field_error_invalid_estimated_time`) |
| `OUTDATED` | the selected range is in the past | "Ends in the past" (`field_error_outdated`) |
| `TOO_FEW_SLOTS` | fewer people than are already assigned | "Fewer than the people already assigned" (`field_error_too_few_slots`) |

Used in: `ui/announcement/AnnouncementForm.kt` ([[Announcements]]); `ui/chat/ChatForm.kt` ([[Chat]]); `ui/event/EventFields.kt`, `ui/event/EventFormHelpers.kt`, `ui/event/create/CreateEventViewModel.kt`, `ui/event/edit/EditEventViewModel.kt` ([[Events]]); `ui/task/create/CreateTaskScreen.kt`, `ui/task/create/CreateTaskViewModel.kt`, `ui/task/edit/EditTaskViewModel.kt` ([[Tasks]]); and `endDateError` and `FestivarDatesAndTimes` in [[Date and time components]]. `fieldErrorMessageRes` is called only by `FestivarFieldWithError`.

## FestivarFieldWithError

- A `Column` that shows `field`, then, when `error` is not null, a `FestivarFieldError` with the message of `fieldErrorMessageRes(error)` and the test tag `errorTag`.
- Parameters:
  - `error: FieldError?`: the error of the field, or `null` for none.
  - `errorTag: String`: the test tag given to the error message.
  - `modifier: Modifier = Modifier`: applied to the column.
  - `field: @Composable () -> Unit`: the field itself.
- Test tags: none of its own; the error line takes the caller's `errorTag`.
- Used in: `ui/announcement/AnnouncementFormUi.kt` ([[Announcements]]); `ui/chat/ChatFormContent.kt` ([[Chat]]); `ui/event/EventFields.kt` ([[Events]]); `ui/task/create/CreateTaskScreen.kt` ([[Tasks]]); and `FestivarDatesAndTimes` in [[Date and time components]].

## FestivarStepper

- A full-width, 56dp high outlined surface (`surfaceContainerLowest`, 1dp `outline` border, 12dp corners) with a minus button, the number centred, and a plus button. The `label` is drawn in 12sp over the top border, offset to look like the floating label of `FestivarTextField`.
- The minus and plus buttons are 32dp round tonal icon buttons (`surfaceContainerHigh`) with 20dp icons. Minus is enabled only when `enabled && value > minValue`; plus is enabled when `enabled`. They call `onDecrease` and `onIncrease`; the component does not change `value` itself.
- When `typeable` is false, the number is a plain `Text` of `value`.
- When `typeable` is true, the number is a `BasicTextField` with a number keyboard. The text typed is kept in local state `typedValue`, which is reset to `value.toString()` each time `value` changes (`remember(value)`). On each edit the non-digit characters are removed and `onValueChange` is called with the remaining digits. That string can be empty, and the component does not compare it with `minValue`: the caller validates it.
- Accessibility: the whole component has `contentDescription = label` and `stateDescription = value.toString()`; the buttons carry `decreaseDescription` and `increaseDescription`.
- Parameters, in declaration order:
  - `value: Int`: the current number.
  - `label: String`: the label on the border, e.g. "People needed".
  - `onDecrease: () -> Unit`: called when the minus button is tapped.
  - `onIncrease: () -> Unit`: called when the plus button is tapped.
  - `decreaseDescription: String`: content description of the minus button.
  - `increaseDescription: String`: content description of the plus button.
  - `enabled: Boolean = true`: whether the buttons can be tapped. It does not disable the typeable text field.
  - `modifier: Modifier = Modifier`: applied to the whole component; the place for a test tag.
  - `minValue: Int = 1`: the lowest number, where the minus button is disabled.
  - `typeable: Boolean = false`: whether the number can be typed.
  - `onValueChange: (String) -> Unit = {}`: called with the typed digits when `typeable`.
  - `decreaseModifier: Modifier = Modifier`: applied to the minus button.
  - `increaseModifier: Modifier = Modifier`: applied to the plus button.
- Test tags: none of its own; the caller passes tags through `modifier`, `decreaseModifier` and `increaseModifier`.
- Used in: `ui/task/create/CreateTaskScreen.kt` ([[Tasks]]), for the number of people a task needs, with `typeable = true` and inside a `FestivarFieldWithError`.

## FestivarChipSelector

- A titled single-choice row for an enum type (`<T : Enum<T>>`): a `SectionLabel` ([[Layout components]]) with `label`, then a horizontally scrollable row of `FilterChip`s ([[State components]]) 8dp apart, one per entry of `options`, without counts. The chip whose option equals `selected` is drawn selected.
- Tapping a chip calls `onSelect(option)`, including for the chip that is already selected. With `enabled = false` the chips are faded and ignore taps.
- The chip text is `stringResource(optionLabelRes.of(option))`. `OptionLabelRes<T>` is a `fun interface` with one method `@StringRes fun of(option: T): Int`; it exists so that the result is marked `@StringRes`, and a function reference such as `::priorityLabelRes` fits it.
- Parameters:
  - `options: List<T>`: the choices, one chip each, in this order.
  - `selected: T`: the current choice.
  - `onSelect: (T) -> Unit`: called with the option whose chip was tapped.
  - `label: String`: the title above the chips (shown in capitals by `SectionLabel`).
  - `optionLabelRes: OptionLabelRes<T>`: gives the string resource of an option.
  - `modifier: Modifier = Modifier`: applied to the whole column.
  - `enabled: Boolean = true`: whether the chips react to taps.
  - `labelModifier: Modifier = Modifier`: applied to the title.
  - `chipModifier: (T) -> Modifier = { Modifier }`: gives the modifier of the chip of an option.
- Test tags: none of its own; tags go through `modifier`, `labelModifier` and `chipModifier`.
- Used in: `ui/announcement/AnnouncementFormUi.kt` ([[Announcements]]) and `ui/task/create/CreateTaskScreen.kt` ([[Tasks]]).

## FormTopBar, FormSaveBar and formColumn

File `ui/components/forms/FormBars.kt`: the bars that the event forms and the task forms share. Each form passes its own tags and the look of its button.

- `FormTopBar(title, backDescription, tags, onBack)`: a `TopAppBar` with the title and an outlined back arrow.
- `FormSaveBar(submit, canSubmit, errorMsg, tags, style, onSubmit, isSaving = false)`: the error line above the save button. While `isSaving` the button shows a spinner instead of its text, only when the tags have a `savingIndicator`.
- `Modifier.formColumn(padding, fieldsPadding)`: fills the screen, scrolls, and keeps the fields `fieldsPadding` from the edges.
- `FormBarTags(title, backButton, submitButton, saveError, savingIndicator = null)`: the test tags of the bars.
- `FormSaveBarStyle(height, cornerRadius, horizontalPadding, verticalPadding, colors)`: how the button looks. The event forms and the task forms still have their own looks (48dp and 52dp high), kept in `EventForm.kt` and `TaskForm.kt`.

Used in: `ui/event/EventForm.kt` ([[Events]]), `ui/task/TaskForm.kt` ([[Tasks]]).

## Files

- `app/src/main/java/com/android/festivar/ui/components/forms/FormFields.kt`: the length constants, `FestivarTextFieldTestTags`, `limitEdit`, `FestivarTextField`, `FestivarPickerField`, `FestivarFieldError`, `FieldError`, `fieldErrorMessageRes`, `FestivarFieldWithError`, one preview.
- `app/src/main/java/com/android/festivar/ui/components/forms/Stepper.kt`: `FestivarStepper`, the private `StepperButton`, one preview.
- `app/src/main/java/com/android/festivar/ui/components/forms/ChipSelector.kt`: `OptionLabelRes`, `FestivarChipSelector`, one preview. The preview imports `Priority` from `model/task` and `priorityLabelRes` from `ui/task`.


## Related

- [[Shared components]]
- [[Date and time components]] (`FestivarDatesAndTimes` builds on `FestivarPickerField` and `FestivarFieldWithError`; `endDateError` returns a `FieldError`)
- [[State components]] (`FilterChip`)
- [[Layout components]] (`SectionLabel`)
- [[Dialogs]] (`FestivarDiscardDialog` for leaving a form)
- [[Form back handling]] (what going back does on a form)
