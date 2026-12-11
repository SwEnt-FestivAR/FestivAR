---
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
tags: [festivar, tasks]
area: Tasks
---
# Task details

<!-- Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com> -->

The page of one task. A member of the task's event whose role has `Permission.CAN_SEE_TASK` sees its status, time, place, description, the people on it, its voice note and a map of its location. Depending on their role they can take the task (`CAN_TAKE_TASK`), give it back, mark it done (an assignee with `CAN_MARK_TAKEN_TASK_DONE`), edit it (`Event.canEditTask`) and delete it (`Event.canDeleteTask`). A user who is not a member, or who may not see tasks, is sent back.

## Behaviour

1. The screen is opened from [[Tasks overview]] or [[My tasks]] with the id of the task.
2. On every `ON_RESUME`, including the first, the screen calls `load()`. So an edit made on [[Edit task]] shows on return.
3. While the first load runs, a spinner is shown. If the load fails, the line "Unable to load the task." appears. With no task shown its button is "Retry"; when a task is already shown its button is "Dismiss".
4. If the load proves that the user may not see the task, the task is not put in the state and the screen calls `onBack`.
5. The page shows, from top to bottom:
   - A status badge: "Open" (not done, a place is left), "Taken" (not done, full, and the user is not on it), "Yours" (the user is an assignee), "Done" (completed). Done wins over Yours, which wins over Taken.
   - The title.
   - The time line, for example "Sat 17 Oct, 09:30 to 09:50", or without the end when there is none. Hidden when the task has no start.
   - "Location: <name>" when the task has a location.
   - "Description" and the text, when it is not blank.
   - The voice note section, see [[Task voice note]].
   - The "On this task" card with the assignees, when there is at least one. Tapping it opens a read-only bottom sheet titled "On this task", with the subtitle "<people count> · <task title>", listing each person with "Took it <date>, <time>" and a tag "Taken" or "Done". Nothing in the sheet removes a person.
   - A map card centred on the location with one task pin and the address under it, when the task has a location. The card does not react to touches.
   - Without a location, a user who may edit the task sees instead a card "Not on the map yet" with a "Pin it" button, which opens the position screen of the task (see [[Event and task maps]]). Other users see neither card.
6. Bottom bar actions, shown only for an open task the user may take or for the user's own task:
   - Open: "Take this task". It calls `DataRepository.joinTask`, then reads the task again.
   - Yours: "Give it back" and "Mark done".
     - "Give it back" first asks "Give this task back?" with the message "Others will be able to take “<title>”. You can take it again if it is still free." and the buttons "Give it back" / "Keep it". On confirm it calls `DataRepository.quitTask`, then reads the task again.
     - "Mark done" (enabled only with the mark-done permission) asks "Mark this task as done?" with "Are you sure you want to mark “<title>” as done?" and the buttons "Mark done" / "Leave undone". On confirm it saves `task.complete()` with `TasksRepository.editTask`.
   - Before taking, giving back or marking done, the latest stored task is read again, once. If it was deleted meanwhile, the screen leaves, without a message.
   - Before taking or giving back, that task must still have the badge the action needs ("Open" to take, "Yours" to give back). Otherwise (for example it is now done or full, or the user was removed from it), nothing is saved, the latest task is shown with the user's permissions on it, and "The task changed meanwhile. Here is its latest version." appears with "Dismiss".
   - Before taking or marking done, the latest event is also read. If the user's role no longer allows the action, nothing is saved and the new permissions are shown.
   - While a save or a load runs, the buttons are disabled, so a second tap does nothing.
7. Top bar menu ("More task actions"), shown once a task is loaded for a user who may edit it. While a load or a save runs it stays in the bar, greyed out and closed (`EditDeleteMenu` with `enabled = false`), so that the event title beside it does not move:
   - "Edit task" opens [[Edit task]].
   - "Delete task", present only when the user may also delete it. It asks "Delete this task?" with "“<title>” will be removed and its volunteers told. This cannot be undone." and the buttons "Delete task" / "Keep it". On confirm the permissions are read again; if deletion is still allowed, `DataRepository.deleteTask` runs and the screen calls `onTaskDeleted`. The delete entry lives inside the edit menu, so a user who could delete but not edit would not see it.
   - No code in this flow notifies the volunteers, despite the dialog text.
8. A failed take, give back, mark done, delete or voice note deletion shows "Unable to save the change." with "Dismiss". A task that changed meanwhile shows its own message instead (see 6). A failed send of a voice note does not: it is shown in the voice note section as a failed send (see [[Task voice note]]). A reload on resume clears a load error but keeps a save error.

Offline, reads use the Firestore cache. A task never opened before throws `NotCachedException`, which `load()` turns into the load error with "Retry" (item 3). Taking, giving back and marking done are queued and replayed (#1294). The screen greys out little itself: the "Delete task" menu entry is greyed offline by the shared `EditDeleteMenu` / `DeleteMenuItem` with the `OfflineReason.DELETE` message (see [[Layout components]]), and the voice note's record bar and delete button are greyed offline (see [[Task voice note]]). Take, give back and mark done stay active.

## Screen

`ui/task/details/TaskDetailsScreen.kt`

- `TaskDetailsScreen(viewModel, onBack, onEdit, onMapClicked, onPinLocation, onTaskDeleted)`: collects `viewModel.uiState` and `viewModel.voiceNote.uiState`, builds the voice note callbacks with `rememberVoiceNoteCallbacks`, calls `load()` on resume, calls `onBack` when `permissions.seeTaskPermission` is false, and delegates to `TaskDetailsContent`.
- `TaskDetailsContent(state, onBack, onTake, onGiveBack, onMarkDone, onConfirmMarkDone, onDismissMarkDone, onRefresh, onDismissError, onEdit, onMapClicked, onPinLocation, onDeleteTask, voiceNote, voiceNoteCallbacks)`: stateless apart from three flags it holds itself: `showDeleteConfirmation` (`remember`), `showGiveBackConfirmation` and `showPeople` (`rememberSaveable`). The mark-done dialog is driven by `state.showMarkDoneConfirmation` instead.
- Private composables: `Body`, `PeopleOnTask`, `PeopleSheet`, `SubtitleText`, `Actions`, `ErrorLine`. `whenLine(task, rangeFormat)` (internal) builds the time line.
- The file also holds ten internal previews: `TaskDetailsOpenPreview`, `TaskDetailsTakenPreview`, `TaskDetailsYoursPreview`, `TaskDetailsDonePreview`, `TaskDetailsVoiceNoteOwnerPreview`, `TaskDetailsVoiceNoteVolunteerPreview`, `TaskDetailsLoadErrorPreview`, `TaskDetailsSaveErrorPreview`, `TaskDetailsTaskChangedPreview` and `TaskDetailsNoLocationPreview`.
- `ui/task/details/TaskMapCard.kt`: `TaskMapCard(location: GeoPosition, address: String, modifier)` draws a `MapCard` 123 dp high with one `MapPin` of kind `MapPinKind.TASK`, and the address under it when not blank. The pin comes from the internal `taskMapPin(location)`, which returns a `TaskMapPin(kind, position)`; its position is also the camera center of the map. The file has one preview, `TaskMapCardPreview`.

Shared components used: `StatusPill` / `PillStyle`, `EditDeleteMenu` / `DeleteMenuItem`, `FixedBottomBar`, `SectionLabel`, `FestivarConfirmDialog`, `EmptyStateCard`, `PeopleCard`, `UserListBottomSheet`, `UserTag`, `peopleCount`, `formatDate`, `formatTime`, `MapCard`, `MapPin` (see [[Shared components]] and [[Map and AR]]), and `VoiceNoteSection`, `VoiceNotePlaybackNotice`, `VoiceNoteRecordBar` from `ui/voicenote` (see [[Voice notes and audio]]).

The bottom bar (`FixedBottomBar`) is drawn when `state.hasActions` or when the voice note has a failed playback or a record bar to show. It stacks the playback notice, the record bar and the task buttons.

Test tags are in `TaskDetailsScreenTestTags`, `TaskMapCardTestTags` and, for the "Pin it" card, `EmptyStateCardTestTags`.

## ViewModel

`TaskDetailsViewModel(taskId: String, currentUser: User, dataRepository: DataRepository, voiceNoteServices: VoiceNoteServices? = null)` in `ui/task/details/TaskDetailsViewModel.kt`. It uses `dataRepository.tasksRepository`, `eventsRepository` and `usersRepository`. Only `currentUser.uid` is read from `currentUser`.

`TaskDetailsUiState`:

- `currentUserId: String`.
- `task: Task? = null`: null until loaded, or when the user may not see it.
- `isLoading: Boolean = true`.
- `isUpdating: Boolean = false`: true while an action is being saved.
- `errorMsg: Int?`: string resource of the last failure.
- `ownerName: String = ""`: "name surname" of the task owner, read from `UsersRepository` only when the task has a voice note and the owner is someone else.
- `showMarkDoneConfirmation: Boolean = false`.
- `permissions: TaskDetailsPermissions`.
- Derived: `status: TaskStatus?` (`OPEN`, `TAKEN`, `YOURS`, `DONE`), `canTake`, `canGiveBack`, `canMarkDone`, `canEdit`, `canDelete`, `hasActions`.

`TaskDetailsPermissions`: `seeTaskPermission` (default true, so the screen does not leave before a load), `takePermission`, `markDonePermission`, `editPermission`, `deletePermission`, `manageVoiceNotePermission` (all default false). `permissionsIn(event, task)` gives a non-member only `seeTaskPermission = false`; otherwise it uses `event.canAct`, `event.canMarkTaskDone`, `event.canEditTask` and `event.canDeleteTask`. `manageVoiceNotePermission` equals `editPermission`.

Public members:

- `uiState: StateFlow<TaskDetailsUiState>`.
- `voiceNote: VoiceNoteController`: see [[Task voice note]].
- `load()`: does nothing while an action is saving or another load runs. Reads the task, its event, the permissions and the owner name. On failure sets `R.string.task_details_load_failed` and keeps what is shown.
- `take()`, `giveBack()`: described above; both go through the private `saveIf`.
- `requestMarkDone()`, `dismissMarkDoneConfirmation()`, `markDone()`.
- `deleteTask(onDeleted)`.
- `clearError()`.

`saveIf` reserves the screen with `startSaving` (an atomic `getAndUpdate` that sets `isUpdating`, so two taps cannot both start). When given `stillStatus` (take, give back) or `stillAllowed` (take, mark done), it reads the latest task once: if it was deleted, it sets `task = null` and `seeTaskPermission = false` so the screen leaves; if its badge is not `stillStatus`, it shows it with `R.string.task_details_task_changed`; then it re-checks the latest permissions with `latestPermissions(task)`, which fails the action if the event cannot be read. It then runs the save and calls `finishSaving` with the saved task and the permissions from `latestPermissionsOrNull(saved)`. If the event cannot be read after the save, or when showing a task that changed, that task is shown with the previous permissions. `onCleared()` calls `voiceNote.release()`.

A comment in the code notes that `editTask` overwrites the whole task, so two users acting at once can lose a change (issue 186).

## Model

`Task`, `TaskStatus` (UI enum), `Event` permissions. Calls: `TasksRepository.getTask`, `TasksRepository.editTask`, `EventsRepository.getEvent`, `UsersRepository.getUser`, `DataRepository.joinTask`, `DataRepository.quitTask`, `DataRepository.deleteTask`. See [[Tasks model]] and [[Data repository]].

## Navigation

- Route: `"TaskDetails/{taskId}?from={from}"`, built with `AppScreens.taskDetails(taskId, from = TaskOrigin.EVENT)`. `from` is `TaskOrigin.EVENT` or `TaskOrigin.MY_TASKS` and is read only by the bottom bar, to keep the Events or the My tasks tab selected.
- The destination is wrapped in `RequireSignedIn`. The nav graph builds the `User` passed to the ViewModel from the `FirebaseUser` (`uid`, `displayName`, `email`); the ViewModel key is `"$taskId:${currentUser.uid}"`. The voice note services come from the `voiceNoteServices` factory given to `taskGraph` (`MainActivity` passes the Android recorder, Firebase audio storage and Android player).
- The details are also reached from `CreateTaskNavigator.onTaskCreated`, right after a task is created, on top of the task overview, so back returns to the overview and not to the Create task form (see [[Create task]]).
- `TaskDetailsNavigator`: `onBack` and `onTaskDeleted` pop the back stack; `onEdit(taskId)`, `onMapClicked(taskId)` and `onPinLocation(taskId)` navigate to `AppScreens.editTask(taskId)`, `taskMap(taskId)` and `taskLocation(taskId)` with `launchSingleTop = true`.

## Files

- `app/src/main/java/com/android/festivar/ui/task/details/TaskDetailsScreen.kt`
- `app/src/main/java/com/android/festivar/ui/task/details/TaskDetailsViewModel.kt`
- `app/src/main/java/com/android/festivar/ui/task/details/TaskMapCard.kt`
- `app/src/main/java/com/android/festivar/navigation/task/TaskDetailsNavigator.kt`
- `app/src/main/java/com/android/festivar/navigation/task/TaskNavGraph.kt`

## Related

- [[Tasks]], [[Task voice note]], [[Edit task]], [[Tasks overview]], [[My tasks]], [[Tasks model]]
- [[Events]], [[Voice notes and audio]], [[Map and AR]], [[Shared components]], [[Data repository]], [[Navigation and app shell]]
