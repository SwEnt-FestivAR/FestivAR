---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
tags: [festivar, tasks]
area: Tasks
---
# My tasks

Every task the signed-in user has taken, across all their events, grouped by day. Any signed-in user can open it from its tab of the bottom bar; no role is checked here. The user can filter by status, priority and event, search, and open a task.

## Behaviour

1. The screen is opened with the My tasks tab of the bottom bar.
2. On every `ON_RESUME`, including the first, the screen calls `refresh()`. So a task taken or given back elsewhere shows on return.
3. Loading: the user document is read, then every task listed in `User.tasksAssigned` is read in parallel. A task that no longer exists is skipped. Tasks in which the user is not an assignee are dropped (that list also holds tasks the user created without taking them). Then the title of each distinct event is read in parallel; a missing event gives a null title, shown as "Unknown event" in the Events selector and left out of the row's subtitle.
4. While loading with no task known yet, a centred spinner is shown.
5. If the load fails, a snackbar appears at the bottom with a "Retry" action: "Unable to load your tasks." when no load ever succeeded, "Unable to refresh your tasks." when the previously loaded tasks are still shown. The filters are kept across reloads, except checked events that no longer hold any task, which are unchecked.
6. If the last successful load found no task: "No tasks yet" and "Take a task from an event and it shows up here.".
7. Filters. A task must match one selected value in each group; an empty group lets every task through.
   - The "Filters" chip folds and unfolds the status chips ("To do", "Done") and the priority chips in the order "Urgent", "High", "Medium", "Low", "No priority". Several can be selected. Each chip shows the number of tasks it would hold given the other groups and the search. Unfolded, a "Clear" button unselects all of them; it is disabled when none is selected. With active filters the chip reads "Filters · N", folded or not; when it is folded, a summary such as "To do · Urgent" is also shown beside it.
   - The "Events" selector unfolds a list of checkboxes under "Show tasks from", one line per event of the user's tasks, sorted by title, written "<title> · <count>". Its header shows "All", the title of the single checked event, or "N events". A "Clear" button unchecks all; it is disabled when no event is checked. The list is at most 240 dp high and scrolls.
   - The search icon opens or closes a field with the hint "Title or place"; closing clears the query. A task matches when its title or location name contains the trimmed query, ignoring case (`Task.matchesQuery`).
8. If the user has tasks but the filters and search hide them all: "No tasks match these filters." with a "Clear filters" button that drops every filter and the query.
9. The list has one section per day, in the time zone of the phone, earliest first; tasks without a start come last under "Any time". The label is "Today · Sat 17 Oct", "Tomorrow · …", "Yesterday · …", or only the date. Inside a day, rows are sorted by start time then title; done and to-do tasks are mixed.
10. Each row shows the title, a subtitle joining with " · " the priority (unless none), the location name and the event title, the start time, and on the right "Done" for a completed task or "in N min" for an unfinished task starting within the hour. The pin is `PinKind.DONE` for a completed task, `PinKind.MINE` otherwise.
11. Tapping a row opens [[Task details]], which keeps the My tasks tab selected; back returns here.

The "in N min" value is computed when the state is rebuilt (load, filter or search change); this ViewModel has no clock-following loop. The code has no offline handling.

## Screen

`ui/task/mytasks/MyTasksScreen.kt`

- `MyTasksScreen(viewModel: MyTasksViewModel, onOpenTask)`: collects `uiState`, calls `refresh()` on resume, delegates to `MyTasksContent`.
- `MyTasksContent(state, onToggleSearch, onQueryChange, onToggleStatus, onTogglePriority, onToggleEvent, onClearChips, onClearEvents, onClearFilters, onRetry, onOpenTask)`: stateless except for two layout flags held with `rememberSaveable`: `filtersOpen` and `eventsOpen`.
  - `TopAppBar` with the title "My tasks" and the search icon. There is no back arrow.
  - Optional search `OutlinedTextField`.
  - Private `FiltersZone` (a private `DropdownChip` and a `FlowRow` of `FilterChip`) and private `EventsSelector`.
  - Private `Body`: the spinner, one of the two empty states, or the private `TaskList` (a `LazyColumn` of `SectionLabel`, `TaskRow` and `Hairline`, with 88 dp of bottom padding).
  - `NoticeSnackbar` aligned at the bottom when `state.errorMsg` is set.
- The day labels compare with `LocalDate.now()` read in the composable.
- `ui/task/mytasks/MyTasksScreenPreview.kt` holds the previews only (list, empty, no match, refresh error).
- Test tags are in `MyTasksScreenTestTags`.

Shared components used: `FilterChip`, `NoticeSnackbar`, `SectionLabel`, `Hairline`, `TaskRow`, `PinKind`, `formatDate` (see [[Shared components]]). The bottom bar is placed around the screen by the app shell, not by this screen.

## ViewModel

`MyTasksViewModel(userId: String, dataRepository: DataRepository, clock: Clock = Clock.systemDefaultZone())` in `ui/task/mytasks/MyTasksViewModel.kt`. It reads `dataRepository.usersRepository`, `tasksRepository` and `eventsRepository`.

`MyTasksUiState`:

- `statusesSelected: Set<MyTaskStatus>`, `prioritiesSelected: Set<Priority>`, `eventIdsSelected: Set<String>`: the three filter groups, empty by default.
- `searchOpen: Boolean = false`, `query: String = ""`.
- `statusCounts: Map<MyTaskStatus, Int>`, `priorityCounts: Map<Priority, Int>`: the number on each chip.
- `events: List<EventFilterOption>`: `EventFilterOption(eventId, title: String?, count, selected)`.
- `sections: List<MyTasksDaySection>`: `MyTasksDaySection(day: LocalDate?, rows: List<MyTaskRowUi>)`; `MyTaskRowUi(task, eventTitle: String?, startTime: LocalTime?, minutesUntilStart: Int?)`.
- `totalTasks: Int = 0`: the tasks taken, before any filter.
- `isLoading: Boolean = true`, `hasLoaded: Boolean = false`.
- `errorMsg: Int? = null`.
- Derived: `activeFilterCount` (statuses plus priorities, not events), `hasNoTasks` (`hasLoaded && !isLoading && totalTasks == 0`), `nothingMatches` (`totalTasks > 0 && sections.isEmpty()`).

`MyTaskStatus` is `TODO` or `DONE`.

Public functions:

- `refresh()`: cancels a running load and starts a new one in `viewModelScope`. On failure logs the exception and sets the error resource.
- `toggleStatus(status)`, `togglePriority(priority)`, `toggleEvent(eventId)`.
- `clearEvents()`, `clearChips()` (statuses and priorities), `clearFilters()` (all three groups and the query).
- `toggleSearch()`, `setQuery(query)`.
- `dismissError()`: sets `errorMsg` to null. `MyTasksScreen` does not call it; the snackbar only offers "Retry".

Each action updates the state and rebuilds sections, counts and event options with the private `derive`. The private `passes(task, state, ignore)` applies the three groups and the search, leaving one group out so that a chip's count does not depend on the other chips of its own group.

Coroutines: `coroutineScope` with `async` / `awaitAll` for the parallel task and event reads.

## Model

Calls `UsersRepository.getUser(userId)` for `User.tasksAssigned`, `TasksRepository.getTask(id)` per task (catching `NoSuchElementException`), and `EventsRepository.getEvent(id)` per event for its title (catching `NoSuchElementException`). Any other exception fails the whole load. See [[Tasks model]].

`ui/task/TaskSearch.kt` holds `Task.matchesQuery(query)`, the search rule used here.

## Navigation

- Route: `"MyTasks"` (`AppScreens.MyTasks.name`), no arguments.
- Reached from the bottom bar (`BottomBarNavigator`, tab `NavigationTab.MY_TASKS`).
- The destination is wrapped in `RequireSignedIn`. The ViewModel key is the user's uid.
- `MyTasksNavigator.onOpenTask(taskId)` navigates to `AppScreens.taskDetails(taskId, TaskOrigin.MY_TASKS)`.

## Files

- `app/src/main/java/com/android/festivar/ui/task/mytasks/MyTasksScreen.kt`
- `app/src/main/java/com/android/festivar/ui/task/mytasks/MyTasksViewModel.kt`
- `app/src/main/java/com/android/festivar/ui/task/mytasks/MyTasksScreenPreview.kt`
- `app/src/main/java/com/android/festivar/ui/task/TaskSearch.kt`
- `app/src/main/java/com/android/festivar/ui/task/TaskPriorityUi.kt`
- `app/src/main/java/com/android/festivar/navigation/task/MyTasksNavigator.kt`
- `app/src/main/java/com/android/festivar/navigation/task/TaskNavGraph.kt`

## Related

- [[Tasks]], [[Task details]], [[Tasks overview]], [[Tasks model]]
- [[Profile and users]], [[Events]], [[Shared components]], [[Navigation and app shell]]
