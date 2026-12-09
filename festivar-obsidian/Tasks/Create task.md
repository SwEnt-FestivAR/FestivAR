---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
tags: [festivar, tasks]
area: Tasks
---
# Create task

A form that adds a task to an event. Only a member of the event whose role has `Permission.CAN_CREATE_TASK` (team lead and above) can use it; the signed-in user becomes the owner of the task. Any other user is sent back.

## Behaviour

1. The screen is opened with the "Add task" button of [[Tasks overview]], with the id of the event.
2. When the ViewModel is created it reads the event and checks the role of the user.
   - If the user is not a member or their role lacks `CAN_CREATE_TASK`, `canActTask` becomes false and the screen calls `onBack` at once, without the discard dialog and without a message.
   - If the check fails or takes longer than 15 seconds, the message "Unable to check your role in this event." is shown above the button and the form stays open.
3. The user fills the form described in [[Task form]]. The title in the top bar and the button both read "Create task". Days in the past cannot be picked and an end in the past is refused ("Ends in the past").
4. The button is enabled when the title is not blank, there is no date or estimated time error, the role allows it, and no save is running.
5. Tapping "Create task":
   - The form is frozen into a `Task` (a new id is taken from `TasksRepository.getNewUid()` on the first tap and reused on retries), the fields are disabled, and the event is read again to re-check the role. If the role no longer allows it, nothing is saved and the screen leaves. Otherwise `DataRepository.addTask(task)` stores the task, adds it to its event and to the owner's `tasksAssigned`.
   - On success the screen calls `onTaskCreated`, which pops back to the overview. The overview reloads on resume and shows the new task.
6. If the save fails or exceeds 15 seconds, the ViewModel checks whether the task was stored anyway: it reads the task by id; if the stored task differs from the form's task it is overwritten with `editTask`; then the event and the owner are repaired if the task is missing from them. If all of that succeeds the task counts as created. Otherwise "Unable to create the task." is shown and the user can tap again; the retry reuses the same task id, so a second task is not created.
7. Going back with unsaved input asks "Discard this task?". Going back is ignored while a save runs.

The place picked in the Location field is saved with its coordinates; a text typed without picking a place is not (`location = null`, see [[Task form]]). The created task has no assignees.

The code has no offline handling beyond the 15-second timeout.

## Screen

`ui/task/create/CreateTaskScreen.kt`

- `CreateTaskScreen(viewModel: CreateTaskViewModel, onBack, onTaskCreated, modifier)`: collects `uiState` and `locationSuggestions`; a `LaunchedEffect(state.isCreated)` calls `onTaskCreated` (through `rememberUpdatedState`); a `LaunchedEffect(canActTask)` calls `onBack` when it is false. It wraps `CreateTaskContent` in `TaskFormBackHandling(needsConfirmation = state.needsDiscardConfirmation, isSaving = state.isSaving, dialogTitle = R.string.create_task_discard_title)` and builds the actions with `taskFormActions(viewModel, onBack = requestBack, onSubmit = viewModel::createTask)`.
- `CreateTaskContent(state: CreateTaskUiState, actions: TaskFormActions, modifier, locationSuggestions)`: stateless; draws `TaskFormContent` with the labels "Create task" and the state of the form.
- `CreateTaskScreenTestTags`: the tag of the screen. The fields use `TaskFormTags`.
- The layout is `TaskFormContent`, described in [[Task form]].
- The file also holds four internal previews: `CreateTaskEmptyPreview`, `CreateTaskFilledPreview`, `CreateTaskErrorsPreview` and `CreateTaskDiscardDialogPreview`.

## ViewModel

`CreateTaskViewModel(eventId: String, userId: String, dataRepository: DataRepository, saveTimeoutMs: Long = 15_000, zone: ZoneId = ZoneId.systemDefault())` in `ui/task/create/CreateTaskViewModel.kt`. It extends `TaskFormViewModel` (see [[Task form]]) and takes `locationRepository: LocationRepository = LocationRepositoryProvider.repository` for the places of the Location field. A blank `eventId` throws `IllegalArgumentException` in `init`. `userId` is the uid of the signed-in user, who becomes the owner. The [[Signed-in gate]] closes the screen on sign-out, so it stays the same for the life of the ViewModel; the role is still read again at each tap.

- `uiState: StateFlow<CreateTaskUiState>` (`CreateTaskUiState(form: TaskFormState, isSaving, isCreated, canActTask, errorMsg)`; the fields of `form` are in [[Task form]]).
- The form setters (`updateTitle`, …) and the location functions of the base apply their change unless `isCreated` is already true.
- `createTask()`: described above. Does nothing unless `canCreate`.
- Private: `checkPermission()` (run in `init`), `canCreateTaskIn(event, userId)` (`userId in event.roles && event.canAct(userId, Permission.CAN_CREATE_TASK)`), `onSaveFailed(task, e)`, `repairTaskSync(task)`.

Coroutines: `viewModelScope.launch` with `withTimeout(saveTimeoutMs)` around the permission check, around the role re-check plus save, and around the after-failure check. A `CancellationException` is rethrown everywhere; only the one caught in `createTask()` resets `isSaving` first. A `TimeoutCancellationException` is treated as a failure.

## Model

- Builds a `Task` with `ownerId` set to the current user.
- Calls `EventsRepository.getEvent`, `DataRepository.addTask`, and on failure `TasksRepository.getTask`, `TasksRepository.editTask`, `EventsRepository.editEvent` (with `event.addTask(task)`), `UsersRepository.getUser`, `UsersRepository.editUser` (with `owner.addAssignedTask(taskId)`).
- `DataRepository.addTask` does not check membership or role; this ViewModel does.

See [[Tasks model]] and [[Data repository]].

## Navigation

- Route: `"CreateTask/{eventId}"`, built with `AppScreens.createTask(eventId)`.
- Reached from `TaskOverviewNavigator.onAddTask`.
- The destination is wrapped in `RequireSignedIn`. The ViewModel is scoped to the back stack entry, without a key, and receives `firebaseUser.uid`.
- Both `onBack` and `onTaskCreated` are the same `leave` lambda: it pops the back stack only if this entry is still the current one.
- The bottom bar is hidden on this screen.

## Files

- `app/src/main/java/com/android/festivar/ui/task/create/CreateTaskScreen.kt`
- `app/src/main/java/com/android/festivar/ui/task/create/CreateTaskViewModel.kt`
- `app/src/main/java/com/android/festivar/ui/task/TaskForm.kt`, `TaskFields.kt` and `TaskFormHelpers.kt` ([[Task form]])
- `app/src/main/java/com/android/festivar/navigation/task/TaskNavGraph.kt`

## Related

- [[Task form]], [[Location search]], [[Edit task]], [[Tasks overview]], [[Tasks model]], [[Tasks]]
- [[Events]], [[Data repository]], [[Navigation and app shell]]
