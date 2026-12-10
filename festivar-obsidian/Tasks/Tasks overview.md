---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
tags: [festivar, tasks]
area: Tasks
---
# Tasks overview

The list of every task of one event. A member whose role has `Permission.CAN_SEE_TASK` (staff and above) can filter and search the tasks and open one. A member whose role has `Permission.CAN_CREATE_TASK` (team lead and above) also sees the "Add task" button. A visitor, or a user who is no longer a member of the event, is sent back.

## Behaviour

1. The screen is opened from the event details with the id of the event.
2. On every `ON_RESUME`, including the first, the screen calls `refresh()`. So a task created on the next screen appears when the user comes back from the details of the new task, which open right after the save.
3. While a load runs and the event has no task, the list shows a centred spinner. The user can also reload by swiping the list down: a reload keeps the sections shown and only adds the pull-to-refresh indicator.
4. If the load proves that the user may not see the tasks, `permissions.canSeeTasks` becomes false and the screen calls `onBack` at once. No error is shown and the tasks are not fetched.
5. If the load fails, the previous sections and permissions stay. When the event has tasks, an error line with a compact Retry appears above the list; when it has none (for example a failed first load), the list shows a centred error with a Retry instead. Both Retry buttons and the swipe call `refresh()`. The text is the string resource `overview_load_failed`; the exception is only logged.
6. Four single-select chips filter the list, each with its count: "Open", "Mine", "Done", "All". "Open" is selected by default.
   - Open: not completed and `assignees.size < maxAssign`.
   - Mine: the user is an assignee (completed or not).
   - Done: completed.
   - All: every task.
   The counts are computed on all tasks, before the search.
7. The search icon of the top bar opens or closes a text field with the hint "Title or place". Closing it clears the query. A task matches when its title or its location name contains the trimmed query, ignoring case.
8. The matching tasks are grouped in sections, by day and then by part of the day, in start order:
   - "Now": the task is not completed and either starts within the next hour or is under way (it started, and the current time is before its `endTime`, or before midnight after its start day when it has no end). A "Now" section belongs to today.
   - "Morning": start hour before 12. "Afternoon": before 18. "Evening": otherwise.
   - "Any time": the task has no start. This section has no day and comes last.
   A section label reads for example "Morning · Sun 11 Oct".
9. Each row shows the title, a subtitle, the start time, and "N of M" (assignees of `maxAssign`). The subtitle joins with " · " the location name, "N people needed" (only when `maxAssign > 1`) and the estimated time ("20 min", "2 h", "1 h 30 min", only when above zero). The pin is `PinKind.DONE` for a completed task, `MINE` when the user holds it, `TAKEN` when it is full, `STRUCTURE` otherwise.
10. When the event has no task at all, a centred line says "Nothing here. Try another filter.", or "No task here matches “query”." when a search is active. When it has tasks but the chip and the search show none, the same sentence is a small line at the top of the list (the shared `FilterEmptyMessage`).
11. Switching chip starts the list back at the top.
12. Tapping a row opens [[Task details]]. Tapping "Add task" opens [[Create task]] for this event.
13. While the screen is collected, the "Now" group follows the clock: the ViewModel sleeps until the next instant at which a task changes group (one hour before a start, an end, or midnight) and regroups then. It does not use a fixed timer.

The code has no offline handling.

## Screen

`ui/task/overview/TaskOverviewScreen.kt`

- `TaskOverviewScreen(viewModel, onBack, onOpenTask, onAddTask)`: collects `uiState`, calls `refresh()` on resume, calls `onBack` when `canSeeTasks` is false, and delegates to the stateless `TaskOverviewContent`.
- `TaskOverviewContent(state, onBack, onSelectFilter, onToggleSearch, onQueryChange, onRefresh, onOpenTask, onAddTask)`:
  - `TopAppBar` with the title "Task overview", a back arrow and the search icon.
  - Optional `OutlinedTextField` for the search.
  - A horizontally scrolling row of `FilterChip` (from `ui/components/states`).
  - A [[Refreshable state list]] with `hasNoItems = state.hasNoTasks`, `listKey = state.filter` and `TouchingRowsSpacing`. It shows the spinner, the errors with their Retry, the private `EmptyLine` when the event has no task, `FilterEmptyMessage` when the chip and the search show none, or the items: a `SectionLabel`, then for each task a `TaskRow` (from `ui/components/tasks`) followed by a `Hairline`. Its default bottom padding keeps the last row clear of the button.
  - The floating button `AddTaskButton` ("Add task"), an `ExtendedFloatingActionButton` with the `floatingShadow` modifier, shown only when `state.permissions.canCreateTask`.
- The time is formatted "HH:mm" or "h:mm a" following the device's 24-hour setting.
- Test tags are in `TaskOverviewScreenTestTags`.

The composable holds no state of its own. See [[Shared components]] for `FilterChip`, `SectionLabel`, `Hairline`, `TaskRow` and `PinKind`.

## ViewModel

`TaskOverviewViewModel(eventId: String, userId: String, dataRepository: DataRepository, clock: Clock = Clock.systemDefaultZone())` in `ui/task/overview/TaskOverviewViewModel.kt`. It reads `dataRepository.eventsRepository` and `dataRepository.tasksRepository`.

`TaskOverviewUiState`:

- `filter: OverviewFilter = OPEN`: the selected chip.
- `searchOpen: Boolean = false`, `query: String = ""`.
- `counts: Map<OverviewFilter, Int>`: tasks per chip, before the search.
- `sections: List<OverviewSectionUi>`: the visible rows. `OverviewSectionUi(group: OverviewGroup, rows, day: LocalDate?)`.
- `isLoading: Boolean = true`.
- `errorMsg: Int? = null`: the string resource of the latest failed load or delete.
- `noResultsFor: String?`: the trimmed query when it is not blank and nothing matches.
- `permissions: TaskOverviewPermissions(canSeeTasks = true, canCreateTask = false)`.
- `hasNoTasks: Boolean` (computed): whether the "All" count is zero, whatever the chip and the search.

`OverviewRowUi` carries `task`, `location`, `peopleNeeded`, `estimatedMinutes`, `startTime`, `assigned`, `isMine`, `isFull`.

Public functions:

- `refresh()`: cancels a running load, sets `isLoading`, reads the event, computes the permissions (a non-member gets none), and reads `getAllTasks(eventId)` only when `canSeeTasks`. The tasks are sorted by `startTime` (nulls last) then title. On failure it keeps the previous data and sets `errorMsg`.
- `selectFilter(filter)`, `toggleSearch()`, `setQuery(query)`: update the state and rebuild the sections with the private `derive`.
- `deleteTask(taskId)`: calls `dataRepository.deleteTask` and removes the task from the list on success; a second call for the same id while one runs is ignored. On failure the list is kept and `errorMsg` is set to `overview_delete_failed`. No composable calls it: `TaskOverviewScreen` does not wire it.

Coroutines: everything runs in `viewModelScope`. In `init`, the ViewModel watches `_uiState.subscriptionCount` and runs `followTheClock()` while at least one collector exists. A conflated `Channel<Unit>` (`tasksChanged`) wakes that loop after every load or delete so the next boundary is recomputed.

The search rule is written inline in `derive`; it is the same rule as `Task.matchesQuery` in `ui/task/TaskSearch.kt`, which this ViewModel does not call.

## Model

Reads `Event` (its `roles` and `canAct`) through `EventsRepository.getEvent` and `Task` through `TasksRepository.getAllTasks`. See [[Tasks model]].

## Navigation

- Route: `"TaskOverview/{eventId}"`, built with `AppScreens.taskOverview(eventId)`. The argument `eventId` is a required, non-blank string.
- Reached from the event details (`EventDetailsNavigator`).
- The destination is wrapped in `RequireSignedIn`. The ViewModel is created with the key `"$eventId:${firebaseUser.uid}"`.
- `TaskOverviewNavigator`: `onBack` pops the back stack, `onOpenTask(taskId)` navigates to `AppScreens.taskDetails(taskId)` (origin `TaskOrigin.EVENT`), `onAddTask(eventId)` navigates to `AppScreens.createTask(eventId)`.
- The bottom bar is shown with the Events tab selected and the sub-screen `EVENT_TASKS`.

## Files

- `app/src/main/java/com/android/festivar/ui/task/overview/TaskOverviewScreen.kt`
- `app/src/main/java/com/android/festivar/ui/task/overview/TaskOverviewViewModel.kt`
- `app/src/main/java/com/android/festivar/navigation/task/TaskOverviewNavigator.kt`
- `app/src/main/java/com/android/festivar/navigation/task/TaskNavGraph.kt`

## Related

- [[Tasks]], [[Task details]], [[Create task]], [[My tasks]], [[Tasks model]]
- [[Events]], [[Shared components]], [[Navigation and app shell]], [[Data repository]]
