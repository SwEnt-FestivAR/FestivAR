---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
tags: [festivar, events]
area: Events
---
# Events overview

The events overview lists the events the signed-in user is a member of, split into three filters: Ongoing, Upcoming and Past. From here the user opens an event, joins one by code, or creates one. Every signed-in user sees the screen; a user with an anonymous account cannot create events, so the "Create" buttons are hidden for them and only "Join" is offered.

## Behaviour

- The screen is the destination `AppScreens.EventsOverview`. It is the Events tab of the bottom bar and the screen the login and sign-up flows navigate to. `MainActivity` also uses it as the start destination when a user is already signed in.
- Each time the screen reaches `ON_RESUME` (first display, coming back from another screen, coming back from the background) it calls `refreshUIState()`, which fetches the user's events again. The user can also pull the list down to refresh, or tap "Retry" on the error state.
- The state starts with `isLoading = true`, so the first thing shown is the loading state of `RefreshableStateList`, never the empty state.
- After a successful fetch the events are split using the current time:
  - Past: `event.isPast(now)`, that is the event is `closed` or its `endDate` is not after now. Sorted by `endDate`, most recently ended first.
  - Upcoming: not past and `startDate` is after now. Sorted by `startDate`, soonest first.
  - Ongoing: everything else (started and not ended). Sorted by `startDate`, earliest first.
- The first successful fetch picks the filter: the first non-empty one among Ongoing, Upcoming, Past, or Ongoing if the user has no event. After that, or once the user tapped a chip, a refresh never changes the selected filter.
- Three chips at the top, "Ongoing", "Upcoming" and "Past", each show the number of events in that group. Tapping one selects that filter. The list uses a new scroll state per filter, so switching filter starts at the top.
- Empty states:
  - No event at all: an `EmptyState` titled "No events yet" with the subtitle "Join or create an event." (or "Join an event." for an anonymous account), a "Join" button and, unless the account is anonymous, a "Create" button. In this state the floating button is not shown.
  - Events exist but none in the selected filter: "You have no ongoing event.", "You have no upcoming event." or "You have no past event.".
- Error: when the fetch throws, the exception is logged (`Log.e`) and `errorMsg` is set to `R.string.events_overview_load_failed`, the one sentence "Failed to load events.". The text of the exception is never shown. The error stays until a fetch succeeds. Events already loaded are kept in the state. `RefreshableStateList` shows the error in two ways: with no event at all, a centred error state with the message and "Retry"; with events already loaded, the list stays and an error line with "Retry" is added above it.
- Floating "+" button (shown when `errorMsg` is set or at least one event): tapping it turns it into a close button and reveals two extended buttons above it, "Join" and "Create" ("Create" only if `canCreateEvent`). Tapping either collapses the menu and navigates. The system back button collapses an expanded menu instead of leaving the screen. The expanded flag survives rotation (`rememberSaveable`).
- Tapping an event card opens [[Event details]] for that event. "Join" opens [[Join event]]. "Create" opens [[Create event]]. A double tap on a card, on "Join" or on "Create" opens one screen, not two (`launchSingleTop`).
- Notice: when Event details sends the user back because they were removed from the event or the event cannot be found, a `NoticeSnackbar` is shown at the bottom of the screen until the user taps "Dismiss". It reads "You are no longer a member of this event." (`REMOVED_FROM_EVENT`) or "This event cannot be found. It may have been deleted." (`EVENT_GONE`). The notice is not ViewModel state: it arrives as a parameter of the screen, read by the navigation graph from the saved state of the overview's back stack entry (key `EVENTS_OVERVIEW_NOTICE_KEY`), and "Dismiss" clears it there. The graph also clears it once the user leaves the overview for another screen, so it is not shown again on the way back, while a rotation keeps it. After a deletion or a leave nothing is shown.
- Offline: the "Join" button of the empty state is greyed out and cannot be tapped, with "Needs a connection." under it, because joining looks the event up on the server. The "Join" button of the floating menu is greyed out too, with no message and no click; tapping it leaves the menu open. "Create" and the round "+" button stay enabled. When the connection comes back, the events are fetched again without any action. A storage failure is still reported as the error above. An event document that cannot be read is left out of the list by the repository and does not fail the fetch.

## Screen

File `ui/event/overview/EventsOverviewScreen.kt`.

- `EventsOverviewScreen(eventsOverviewViewModel, onSelectEvent, onJoinEvent, onAddEvent, notice, onNoticeDismissed)`: collects `uiState`, registers `LifecycleEventEffect(Lifecycle.Event.ON_RESUME)` to refresh, also refreshes when the connection comes back (`snapshotFlow` on `LocalIsOnline`, `drop(1)`), and delegates to `EventsOverviewContent`.
- `EventsOverviewContent(uiState, onSelectFilter, onRefresh, onSelectEvent, onJoinEvent, onAddEvent, notice, onNoticeDismissed)`: stateless. A `Scaffold` with:
  - a `TopAppBar` titled "Events overview";
  - a row of three `FilterChip` (from `ui/components/states`) with label, count and selected flag;
  - a `RefreshableStateList` (from `ui/components/states`) given `isLoading`, `hasNoItems`, the error message (`errorMsg` resolved with `stringResource`, `null` without error), `onRefresh`, a `filterEmptyState` (a `FilterEmptyMessage` when the selected filter has no event), the `emptyState` slot, `listKey = selectedFilter` and the list test tag; its items are `EventItem` keyed by `eventId`;
  - the `floatingActionButton` slot holding `EventActionsMenu`;
  - a `snackbarHost` drawing, when `notice` is not null, a `NoticeSnackbar` (from `ui/components/states`) with the text of the notice, the action "Dismiss" (`R.string.action_dismiss`, calling `onNoticeDismissed`) and 20 dp horizontal padding.
- `EventsOverviewNotice(message)` (public enum, same file): `REMOVED_FROM_EVENT` and `EVENT_GONE`, each with its string resource. `notice` is `null` by default.
- `EmptyEventsState` (private): `EmptyState` from `ui/components/states` with icon `R.drawable.ic_event` and the two buttons sharing the width equally; the Join button is wrapped in `OnlineOnly` (reason `NEEDS_SERVER`).
- `EventActionsMenu` (private): holds `expanded` in `rememberSaveable`, an `AnimatedVisibility` column of `EventActionButton(..., enabled = true)` (an `ExtendedFloatingActionButton`, greyed out and ignoring clicks when not enabled; Join is disabled offline) and the round `FloatingActionButton`. It uses `Modifier.floatingShadow` from `ui/components/layout` instead of Material elevation. Content descriptions: "Close" when expanded, otherwise "Join or create an event" or, without create rights, "Join an event".
- `EventItem` (private): a rounded clickable card. If `event.imageUrl` is not blank, a `GlideImage` at the top (cropped, at most 200 dp high, with a spinner placeholder while loading and a warning icon on failure). Below it the title and the text from `formatEventDateAndLocation(event)` (days, then " · " and the location name when the event has a location).
- Test tags are in `EventsOverviewScreenTestTags`; a card is tagged `"eventItem" + eventId`, the notice `"eventsOverviewNotice"` (`NOTICE`) and its button `"eventsOverviewNoticeDismiss"` (`NOTICE_DISMISS`).

## ViewModel

`EventsOverviewViewModel` in `ui/event/overview/EventsOverviewViewModel.kt`.

Constructor: `dataRepository: DataRepository` (only `dataRepository.eventsRepository` is used), `uId: String` (the signed-in user), `now: () -> ZonedDateTime = ZonedDateTime::now`, `isAnonymous: () -> Boolean = { false }`.

`EventsOverviewUIState`:

| Field | Meaning |
|---|---|
| `ongoingEvents`, `upcomingEvents`, `pastEvents` | The three sorted lists described above. Default empty. |
| `selectedFilter: EventsFilter` | `ONGOING`, `UPCOMING` or `PAST`. Default `ONGOING`. |
| `canCreateEvent` | `!isAnonymous()`. Default `true`. |
| `isLoading` | A fetch is running. The ViewModel starts with `true`. |
| `errorMsg: Int?` | A string resource (`@StringRes`) for the failed fetch, `R.string.events_overview_load_failed`, or `null` without error. It stays until a fetch succeeds. |
| `shownEvents` (computed) | The list matching `selectedFilter`. |
| `hasNoEvents` (computed) | All three lists are empty. |

Functions:

- `selectFilter(filter)`: marks the filter as chosen (`isFilterChosen = true`) and sets `selectedFilter`.
- `refreshUIState()`: calls the private `getEvents()`, which cancels the previous fetch job, sets `isLoading = true` and recomputes `canCreateEvent`, then in `viewModelScope` calls `eventsRepository.getEventsForUser(uId)`. After the call it runs `ensureActive()` so that a fetch cancelled by a newer one never writes its result. It then partitions and sorts the events, picks the default filter on the first success, and clears the loading and error fields (`errorMsg = null`). Starting a fetch does not clear `errorMsg`. `CancellationException` is rethrown; any other exception is logged with `Log.e` (tag `EventsOverviewViewModel`) and sets `isLoading = false`, `errorMsg = R.string.events_overview_load_failed`.

The state is a `MutableStateFlow` exposed as `StateFlow`.

## Model

- `Event` fields read here: `eventId`, `title`, `imageUrl`, `startDate`, `endDate`, `closed`, `location`. See [[Events model]].
- `Event.isPast(at)` decides the Past group.
- Repository call: `EventsRepository.getEventsForUser(userId)`. The Firestore implementation queries `events` with `whereArrayContains("members", userId)` and rebuilds each event, reading every member and every task of every event. An event document that cannot be read is logged and left out of the result. A storage failure (`FirebaseFirestoreException`), a `NotCachedException` (offline, with the list never loaded) and a cancellation are rethrown, and the screen shows the storage failure and the `NotCachedException` as its load error.

## Navigation

- Route: `AppScreens.EventsOverview.name`, no arguments. Registered in `eventGraph`; the ViewModel is created with `firebaseUser.uid` and `isAnonymous = { dataRepository.authRepository.currentUser?.isAnonymous == true }`.
- `EventsOverviewNavigator`: `onSelectEvent` navigates to `AppScreens.eventDetails(event.eventId)`, `onJoinEvent` to `AppScreens.JoinEvent.name`, `onAddEvent` to `AppScreens.CreateEvent.name`, each with `launchSingleTop = true`.
- Screens that return here: create event (back and discard pop back to the overview; saving opens the new event on top of it), event details after a deletion or a leave (no notice) and after a removal or an event that cannot be found (with the notice, set in this entry's saved state under `EVENTS_OVERVIEW_NOTICE_KEY` by `EventDetailsNavigator.onKicked` / `onEventGone`, read in `EventNavGraph.kt`), and the back arrow of the details and join screens.

## Files

- `app/src/main/java/com/android/festivar/ui/event/overview/EventsOverviewScreen.kt`
- `app/src/main/java/com/android/festivar/ui/event/overview/EventsOverviewViewModel.kt`
- `app/src/main/java/com/android/festivar/navigation/event/EventsOverviewNavigator.kt`
- `app/src/main/java/com/android/festivar/navigation/event/EventNavGraph.kt`
- `app/src/main/res/values/strings_events_overview.xml`
- `app/src/main/res/values-fr/strings_events_overview.xml`

## Related

- [[Events]]
- [[Event details]], [[Join event]], [[Create event]]
- [[Events model]]
- [[Shared components]], [[Navigation and app shell]], [[Authentication]]
