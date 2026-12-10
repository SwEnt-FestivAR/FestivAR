---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
tags: [festivar, tasks]
area: Tasks
---
# Edit task

The form of [[Create task]], filled with an existing task. A member of the task's event can use it when `Event.canEditTask` allows it: their role has `Permission.CAN_EDIT_TASK`, or they own the task and their role has `Permission.CAN_EDIT_OWN_TASK`. Any other user is sent back.

## Behaviour

1. The screen is opened with "Edit task" in the menu of [[Task details]], with the id of the task.
2. The screen calls `load()` once it is composed. Until the task is loaded, the top bar "Edit task" is shown over a centred spinner.
3. If the load fails, the text "Unable to load the task." is shown with the shared `RetryButton` (tag `RetryButtonTestTags.BUTTON`), which calls `load()` again.
4. If the user is not a member of the event or may not edit the task, the form is never filled: `canEdit` becomes false and the screen calls `onBack`.
5. Otherwise the form is filled from the task (see [[Task form]] for the fields). The stored start and end are shown in the device's time zone, always with an explicit time. The estimated time is shown in whole minutes. The form allows the past (`allowPast = true`): a task that has ended can be saved without changing its dates, and an upcoming task can be moved into the past.
6. The top bar reads "Edit task" and the button "Save changes". The button is enabled when the user can edit, the form is valid, the people needed are not fewer than the people already assigned, something changed compared to the stored task, and no save is running. Adding spaces around a text, or touching the title without changing it, is not a change.
7. If "People needed" is set below the current number of assignees, the error "Fewer than the people already assigned" is shown under the stepper.
8. Tapping "Save changes":
   - The event is read again (15-second timeout). If the user can no longer edit the task, nothing is written and the screen leaves. If the event cannot be read, "Unable to save the task." is shown.
   - Otherwise `TasksRepository.editTask` stores the new task (15-second timeout). On success the screen calls `onSaved`, which pops back to the details; the details reload on resume.
   - If the write fails or times out, the task is read back: if the stored task equals the new one, the save counts as done. Otherwise "Unable to save the task." is shown.
9. Going back with unsaved changes asks "Discard your changes?".

What is saved: title, description, start, end, estimated time, priority and people needed come from the form. Assignees, `takenAt`, `spot`, `completed`, `voiceNote`, owner and event are kept from the task as it was loaded. The Location field starts with the stored place, seeded in the form (`seedLocation`) before it is filled. The saved `location` is the place the field holds: the stored one while the text still equals its name (ignoring surrounding spaces), a place picked from the suggestions with its new coordinates, or `null` when the text was changed and no place was picked.

While a save runs, the screen's `isSaving` is given to the form (`TaskFormContent(isSaving = state.isSaving)`), so every field is disabled as on the Create screen, and going back does nothing: `FormBackHandling` is given `isSaving = { state.isSaving }`. After a failed save the fields and back work again and the error is shown.

`editTask` overwrites the whole task, so a take or a completion saved by someone else between the load and the save can be lost; the code links issue 186 for this.

## Screen

`ui/task/edit/EditTaskScreen.kt`

- `EditTaskScreen(viewModel: EditTaskViewModel, onBack, onSaved, modifier)`: collects `uiState` and `locationSuggestions`, calls `viewModel.load()` in a `LaunchedEffect(Unit)`, calls `onSaved` when `isSaved`, calls `onBack` when `canEdit` is false, and wraps the content in the shared `FormBackHandling(isSaving = { state.isSaving }, onBack = onBack, discard = taskDiscard(R.string.edit_task_discard_title) { state.needsDiscardConfirmation })` ([[Form back handling]]). Actions come from `taskFormActions(viewModel, onBack = requestBack, onSubmit = viewModel::save)`.
- `EditTaskContent(state: EditTaskUiState, actions: TaskFormActions, onRetry, modifier, locationSuggestions)`: stateless. When `state.task != null` it draws `TaskFormContent` with `state.form`, `isSaving = state.isSaving`, `errorMsg = state.errorMsg`, `TaskFormLabels(R.string.edit_task, R.string.edit_task_save)`, `canSubmit = state.canSave` and `maxAssignError = state.maxAssignError`. When there is a load error and no load runs, it draws the private `LoadError` inside `NoForm`. Otherwise the spinner inside `NoForm`.
- `EditTaskScreenTestTags`: `SCREEN`, `LOADING`, `LOAD_ERROR`, `GONE`, `GONE_CLOSE`. Retry carries `RetryButtonTestTags.BUTTON`. The fields use `TaskFormTags`, the same as the create screen.
- The file also holds five internal previews: `EditTaskLoadingPreview`, `EditTaskLoadErrorPreview`, `EditTaskLoadedPreview`, `EditTaskErrorsPreview` and `EditTaskDiscardDialogPreview`.

## ViewModel

`EditTaskViewModel(taskId: String, userId: String, dataRepository: DataRepository, saveTimeoutMs: Long = 15_000, zone: ZoneId = ZoneId.systemDefault())` in `ui/task/edit/EditTaskViewModel.kt`. It uses `dataRepository.tasksRepository` and `dataRepository.eventsRepository`, and extends `TaskFormViewModel` (see [[Task form]]). It takes `locationRepository: LocationRepository = LocationRepositoryProvider.repository` for the places of the Location field. A blank `taskId` throws `IllegalArgumentException` in `init`. `userId` is the uid of the signed-in user. The [[Signed-in gate]] closes the screen on sign-out, so it stays the same for the life of the ViewModel; the role is still read again at each save.

`EditTaskUiState`:

- `task: Task? = null`: the task as stored; null until loaded.
- `form: TaskFormState`: what the user edits (see [[Task form]]).
- `canEdit: Boolean = true`: false once a check proves the user may not edit.
- `isLoading: Boolean = false`, `isSaving: Boolean = false`, `isSaved: Boolean = false`.
- `errorMsg: Int? = null`.
- Derived: `hasChanges` (compares the normalised form with the form rebuilt from `task`), `needsDiscardConfirmation`, `maxAssignError` (`FieldError.TOO_FEW_SLOTS`), `canSave`.
- `toTask(): Task`: builds the edited task as described above.

Public functions:

- `load()`: does nothing if a load is running or a task is already loaded, so a resume never wipes unsaved edits. Reads the task and its event without a timeout. Sets `R.string.edit_task_error_load_failed` on failure.
- The form setters and the location functions of the base: ignored until a task is loaded and after the edit is saved.
- `save()`: described above.
- `clearError()`: sets `errorMsg` to null. `EditTaskScreen` does not call it.

Private helpers: `Event.allowsEditing(task)` (`userId in roles && canEditTask(userId, task)`), `canStillEdit(task): Boolean?` (null when the event cannot be read), `isStored(newTask, e)`, `Task.toForm(zone)`, `TaskFormState.normalised()`.

Coroutines: `viewModelScope.launch`, with `withTimeout(saveTimeoutMs)` around each step of the save.

## Model

Calls `TasksRepository.getTask`, `TasksRepository.editTask` and `EventsRepository.getEvent`. It does not go through `DataRepository` for the write; the event stores only task ids, so the event document does not change. See [[Tasks model]].

## Navigation

- Route: `"EditTask/{taskId}"`, built with `AppScreens.editTask(taskId)`. `taskId` is a required, non-blank string.
- Reached from `TaskDetailsNavigator.onEdit` (with `launchSingleTop = true`).
- The destination is wrapped in `RequireSignedIn`. The ViewModel is scoped to the back stack entry, without a key, and receives `firebaseUser.uid`.
- Both `onBack` and `onSaved` pop the back stack, returning to [[Task details]].
- The bottom bar is hidden on this screen.

## Files

- `app/src/main/java/com/android/festivar/ui/task/edit/EditTaskScreen.kt`
- `app/src/main/java/com/android/festivar/ui/task/edit/EditTaskViewModel.kt`
- `app/src/main/java/com/android/festivar/ui/task/TaskForm.kt`, `TaskFields.kt` and `TaskFormHelpers.kt` ([[Task form]])
- `app/src/main/java/com/android/festivar/navigation/task/TaskNavGraph.kt`

## Related

- [[Task form]], [[Location search]], [[Create task]], [[Task details]], [[Tasks model]], [[Tasks]]
- [[Events]], [[Navigation and app shell]]
