---
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
tags: [festivar, tasks]
area: Tasks
---
# Task form

The form shared by [[Create task]] and [[Edit task]]: the fields, their validation rules, the setters, the top bar and the discard dialog. It has no route of its own.

## Behaviour

Fields, from top to bottom:

| Field | Label | Rule |
|---|---|---|
| Title | "Title" | Required. Once the title was edited and is blank, the error "Give the task a title" is shown. Default maximum length of `FestivarTextField` (80). |
| Description | "Description, optional" | Multi-line, at most 500 characters (`LONG_TEXT_MAX_LENGTH`), with a counter. |
| Location | "Location" | Free text. See the note on saving below. |
| Dates and times | `FestivarDatesAndTimes` | A date without a time covers the whole day: the start is at 00:00 (`START_OF_DAY`) and the end at 23:59 (`END_OF_DAY`). When an end is set: if it is not strictly after the start, "Ends before it starts"; if it is in the past and the form does not allow the past, "Ends in the past". |
| Priority | "Priority" | Chips "None", "Low", "Medium", "High", "Urgent". Default "None". |
| People needed | "People needed" | A stepper, also typeable, minimum 1 (`MIN_MAX_ASSIGN`). The decrease button stops at 1; a typed value that is not a number of at least 1 is ignored. The two buttons have the content descriptions "Fewer people" and "More people". The Edit form can show "Fewer than the people already assigned" under it. |
| Estimated time | "Estimated time (minutes)" | Optional. Only digits are kept, at most 9 (`MAX_ESTIMATED_DIGITS`). A value of 0 shows "Enter at least 1 minute". |

A button at the bottom submits the form. Above it, a save or load error message is shown when there is one. While the form state has `isSaving`, every field is disabled.

Going back, with the system back or the top bar arrow, asks first when the form has unsaved changes: a discard dialog with the title given by the screen ("Discard this task?" by default). Confirming leaves; dismissing keeps editing.

What `CreateTaskUiState.toTask` saves: the title and the description are trimmed; `startTime` and `endTime` come from the range in the form's zone; `estimatedTime` is the minutes as a `Duration`; `priority` and `maxAssign` are copied. `location` is always set to `null`: a typed location has no coordinates, and the code leaves setting them to the place search (issue 708 in the code comment). So the text typed in the Location field is not stored by the create form.

## Screen

`ui/task/create/CreateTaskScreen.kt`

- `CreateTaskContent(state: CreateTaskUiState, actions: CreateTaskActions, modifier, labels: TaskFormLabels, canSubmit: Boolean = state.canCreate, maxAssignError: FieldError? = null)`: the stateless form. A `Scaffold` with `TaskFormTopBar`, a scrolling column of fields, and a bottom bar with the error (`FestivarFieldError`) and the submit button.
- `CreateTaskActions`: a class of callbacks (`onBack`, `onTitleChange`, `onDescriptionChange`, `onLocationChange`, `onPriorityChange`, `onMaxAssignDecrease`, `onMaxAssignIncrease`, `onMaxAssignChange`, `onEstimatedMinutesChange`, `onRangeChange`, `onCreate`), all defaulting to no-ops.
- `CreateTaskScreenTestTags`: the tags of every field. The Edit screen reuses them.

`ui/task/TaskForm.kt`

- `taskFormActions(editor: TaskFormEditor, onBack, onSubmit): CreateTaskActions`: wires the setters of a `TaskFormEditor` to the actions.
- `TaskFormBackHandling(needsConfirmation, isSaving = false, onBack, dialogTitle, content)`: installs a `BackHandler` and gives `content` a `requestBack` lambda. `requestBack` does nothing while `isSaving`; otherwise it opens the discard dialog when `needsConfirmation`, or calls `onBack`. The flag `askToDiscard` is held with `rememberSaveable`.
- `DiscardTaskDialog(onConfirm, onDismiss, title = R.string.create_task_discard_title)`: wraps `FestivarDiscardDialog`.
- `TaskFormTopBar(title, onBack)`: the shared `FormTopBar` with the task tags and the content description "Back".
- `TaskFormLabels(title, submit)`: the two string resources that differ between the screens.

`ui/task/TaskPriorityUi.kt`: `priorityLabelRes(priority)` maps a `Priority` to its string resource. It is also used by [[My tasks]] and by the preview of `FestivarChipSelector` in `ui/components/forms/ChipSelector.kt`.

Shared components used: `FestivarTextField`, `FestivarFieldWithError`, `FestivarFieldError`, `FestivarChipSelector`, `FestivarStepper`, `FestivarDatesAndTimes` with `DatesAndTimesFieldTags`, `FestivarDiscardDialog` (see [[Shared components]]).

## ViewModel

The form has no ViewModel of its own. Both ViewModels implement `TaskFormEditor` by delegation to one `TaskFormEditing` instance.

`TaskFormEditor` (`ui/task/TaskFormEditing.kt`), the setters a form screen needs:

- `updateTitle(title)`: sets the title and `titleEdited = true`.
- `updateDescription(description)`, `updateLocation(location)`, `updatePriority(priority)`.
- `incrementMaxAssign()`, `decrementMaxAssign()` (not below `MIN_MAX_ASSIGN`), `updateMaxAssign(text)` (ignored unless `text` is an integer of at least `MIN_MAX_ASSIGN`).
- `updateEstimatedMinutes(text)`: keeps the digits, at most `MAX_ESTIMATED_DIGITS`.
- `updateRange(range: DateTimeRange)`.

`TaskFormEditing` is the single implementation. It does not own the state: each setter calls `applyEdit`, a `lateinit` function that the owning ViewModel sets in its `init` and that decides how the change reaches its state (and when it is ignored, for example once the task is created or saved).

`CreateTaskUiState` (`ui/task/create/CreateTaskViewModel.kt`), the form state:

- `title`, `description`, `location`: strings, default `""`.
- `range: DateTimeRange = DateTimeRange()`.
- `priority: Priority = Priority.NONE`.
- `maxAssign: Int = MIN_MAX_ASSIGN`.
- `estimatedMinutes: String = ""`: kept as typed.
- `titleEdited: Boolean = false`.
- `isSaving: Boolean = false`, `createdTaskId: String? = null`: the id of the task once it is saved.
- `zone: ZoneId = ZoneId.systemDefault()`.
- `allowPast: Boolean = false`: whether past days can be picked and an end in the past is accepted.
- `canActTask: Boolean = true`: false when the user's role cannot create a task.
- `errorMsg: Int? = null`.
- Derived: `isCreated` (`createdTaskId != null`), `startDateTime`, `endDateTime`, `titleError`, `endDateError`, `estimatedTimeError`, `hasChanges` (any field differs from its default), `needsDiscardConfirmation` (`hasChanges && !isCreated`), `isValid` (title not blank, no date error, no estimated time error), `canCreate` (`isValid && canActTask && !isSaving && !isCreated`).
- `toTask(taskId, eventId, ownerId): Task`: throws `IllegalArgumentException` if the form is not valid, or (from the `init` block of `Task`) if `ownerId` is blank.

## Model

Builds a `Task` (see [[Tasks model]]). Uses `Priority`, `DateTimeRange`, `FieldError`.

## Files

- `app/src/main/java/com/android/festivar/ui/task/TaskForm.kt`
- `app/src/main/java/com/android/festivar/ui/task/TaskFormEditing.kt`
- `app/src/main/java/com/android/festivar/ui/task/TaskPriorityUi.kt`
- `app/src/main/java/com/android/festivar/ui/task/create/CreateTaskScreen.kt` (`CreateTaskContent`, `CreateTaskActions`, `CreateTaskScreenTestTags`)
- `app/src/main/java/com/android/festivar/ui/task/create/CreateTaskViewModel.kt` (`CreateTaskUiState`, `MIN_MAX_ASSIGN`, `MAX_ESTIMATED_DIGITS`)

## Related

- [[Create task]], [[Edit task]], [[Tasks model]], [[Tasks]]
- [[Shared components]]
