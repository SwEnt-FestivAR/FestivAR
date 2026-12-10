---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
tags: [festivar, announcements]
area: Announcements
---
# Announcement feed

The list of the announcements of one event. Every member of the event whose role has `CAN_SEE_ANNOUNCEMENT` (all roles, visitors included) can read it and filter it by priority. The "Add announcement" button is shown only to members whose role has `CAN_CREATE_ANNOUNCEMENT` (team lead and above). A user who is not a member of the event is sent back.

## Behaviour

1. The feed opens from the "Announcements" row of the Event details screen (see [[Events]]).
2. Nothing is fetched when the ViewModel is created. The screen calls `refreshUIState()` on every `ON_RESUME`, so the list is fetched when the screen opens and again each time the user comes back to it (for example after publishing or editing an announcement).
3. While a fetch runs and the state holds no announcement (the first fetch, a refresh of an empty feed, or a retry after a failed first fetch), a spinner fills the list. A refresh with announcements loaded keeps the current list and shows the pull-to-refresh indicator.
4. The top of the screen shows four filter chips in this order: "All", "Urgent", "Warning", "Info". Each chip shows how many announcements it selects (pinned ones included); the counts do not depend on the selected chip. "All" is selected at first. Tapping a chip selects it and the list starts back at the top. A refresh keeps the selected filter.
5. The list shows:
   - if at least one shown announcement is pinned, the section label "Pinned", then the pinned announcements, most recently updated first;
   - then the unpinned announcements grouped by the day of their `updatedAt`, most recent day first, most recently updated first inside a day. The label of a day is "Today · Sat 17 Oct", "Yesterday · Fri 16 Oct", or only the date ("Thu 15 Oct") for older days.
6. Each row shows the priority pill ("Info" grey, "Warning" amber, "Urgent" red), the time (`HH:mm`), the title and, if it is not blank, the full content. A pinned row has no date header, so it shows a pin icon and the weekday before the time ("Fri 09:00"). Times and days are in the time zone of the device.
7. Tapping a row opens [[Announcement details]].
8. Tapping "Add announcement" opens [[Create announcement]].
9. Pulling the list down, or tapping "Retry", fetches again.

States:
- **Empty**: no announcement at all shows the bell icon, "No announcements yet" and "Organizers post updates about the event here."
- **Filter shows nothing**: "Nothing here. Try another filter."
- **Error with nothing loaded**: "Unable to load the announcements." with a "Retry" button in place of the list.
- **Error with items already shown**: the items stay, and the same message with "Retry" appears on a line above the list. The error stays until a fetch succeeds.

Permissions: each successful fetch recomputes them from the user's role in the loaded event. If the user is not a member, or their role lacks `CAN_SEE_ANNOUNCEMENT`, the state holds no announcement and the screen calls `onBack`. Until the first fetch succeeds, `canSeeAnnouncements` is `true` and `canCreateAnnouncement` is `false`, so the screen stays open and the add button is hidden; a failed fetch keeps the previous permissions.

Offline, the add button is greyed out (the disabled colours of the announcement forms' button, `surfaceContainerHighest` with `onSurface`), does nothing when tapped and is reported as disabled; it shows no message. The cached announcements stay readable. When the connection comes back, the screen fetches again once with `refreshUIState()`, but not at the first composition, where the ON_RESUME fetch already runs. A failed fetch is shown as the load error.

## Screen

File `ui/announcement/feed/AnnouncementFeedScreen.kt`.

- `AnnouncementFeedScreen(viewModel, onBack, onAddAnnouncement, onSelectAnnouncement)`: collects `viewModel.uiState`, calls `viewModel.refreshUIState()` in a `LifecycleEventEffect(ON_RESUME)` and again each time `LocalIsOnline` turns back to `true` (a `snapshotFlow` with `drop(1)` and `filter { it }`), calls `onBack()` from a `LaunchedEffect` when `permissions.canSeeAnnouncements` is false, and draws `AnnouncementFeedContent`.
- `AnnouncementFeedContent(uiState, canAddAnnouncement, today, onSelectFilter, onRefresh, onBack, onAddAnnouncement, onSelectAnnouncement)`: stateless. `today` defaults to `LocalDate.now()` and decides the "Today" and "Yesterday" headers.

Layout from top to bottom:
1. `TopAppBar`: back arrow (content description "Back") and the title "Announcements".
2. A `FlowRow` of `FilterChip`s in the order of `chipOrder` (`ALL`, `URGENT`, `WARNING`, `INFO`), which wraps onto a second line when the chips do not fit.
3. `RefreshableStateList`, which owns the pull-to-refresh, loading, error, empty and filter-empty states. Its content is the "Pinned" `SectionLabel` and rows, then one `SectionLabel` and rows per day. `listKey = uiState.selectedFilter` gives each filter its own scroll state.
4. Floating `ExtendedFloatingActionButton` "Add announcement" (`AddAnnouncementButton`), only when `canAddAnnouncement`.

Private composables: `AnnouncementRow` (pill, time, title, content, `Hairline`), `AddAnnouncementButton`, `filterLabel`, `dateHeader`. The private `LazyListScope.announcementRows(announcements, onSelectAnnouncement)` adds one `AnnouncementRow` item per announcement, keyed by `"announcement${announcementId}"`. `dateHeaderPrefixRes(date, today)` is `internal` and returns the "Today"/"Yesterday" resource or `null`.

Shared components used (see [[Shared components]]): `RefreshableStateList`, `FilterChip`, `EmptyState`, `SectionLabel`, `Hairline`, `StatusPill`, `floatingShadow`, and the formatters `formatDate` (`EEE d MMM`), `formatTime` (`HH:mm`), `formatWeekday` (`EEE`).

Test tags: `AnnouncementFeedScreenTestTags` (`BACK_BUTTON`, `TITLE`, `ANNOUNCEMENT_LIST`, `PINNED_HEADER`, `ADD_ANNOUNCEMENT_FAB`, `filterChip(filter)`, `dateHeader(date)`, `announcementRow(announcement)`).

The composable holds no state of its own.

## ViewModel

`AnnouncementFeedViewModel(eventId, dataRepository, userId, clock)` in `ui/announcement/feed/AnnouncementFeedViewModel.kt`.

- `eventId: String`: the event whose announcements are shown.
- `dataRepository: DataRepository`: only `dataRepository.eventsRepository` (`EventsRepository`) is used.
- `userId: String`: the uid of the signed-in user. The [[Signed-in gate]] closes the screen on sign-out, so it stays the same for the life of the ViewModel; the role is still read again at each fetch.
- `clock: Clock`: gives the time zone of the times and of the day sections. `Clock.systemDefaultZone()` by default.

`AnnouncementFeedUIState`:

| Field | Default | Meaning |
|---|---|---|
| `pinnedAnnouncements` | `emptyList()` | Every pinned announcement, most recently updated first, whatever the filter. |
| `sections` | `emptyList()` | Every unpinned announcement as `AnnouncementFeedSection(date, announcements)`, most recent day first, whatever the filter. |
| `selectedFilter` | `AnnouncementFilter.ALL` | The selected chip. |
| `isLoading` | `false` (the ViewModel starts with `true`) | Whether a fetch is running. |
| `permissions` | `AnnouncementFeedPermissions()` | `canSeeAnnouncements` (default `true`) and `canCreateAnnouncement` (default `false`). |
| `errorMsg` | `null` | String resource of the failed fetch (`R.string.announcement_feed_load_failed`), kept until a fetch succeeds. |

Computed properties: `shownPinnedAnnouncements` and `shownSections` (the two lists filtered by `selectedFilter`, empty sections removed), `hasNoAnnouncements` (both lists empty, whatever the filter), `counts` (number of announcements per `AnnouncementFilter`).

`AnnouncementFilter` is an enum with a nullable `priority`: `URGENT`, `WARNING`, `INFO`, and `ALL` (`priority = null`, matches everything).

Public functions:
- `selectFilter(filter)`: sets `selectedFilter`.
- `refreshUIState()`: cancels the fetch in progress (`getAnnouncementsJob`), sets `isLoading = true` and launches a new fetch in `viewModelScope`:
  1. `eventsRepository.getEvent(eventId)`, then `ensureActive()` so a cancelled fetch never writes stale data;
  2. converts every `updatedAt` to the zone of `clock` (`withZoneSameInstant`);
  3. splits pinned and unpinned, sorts by instant descending, groups the unpinned ones by local date;
  4. computes the permissions: `userId in event.roles` and `event.canAct(userId, Permission.CAN_SEE_ANNOUNCEMENT)` / `CAN_CREATE_ANNOUNCEMENT`;
  5. updates the state with the lists (empty when the user may not see them), `isLoading = false`, the permissions and `errorMsg = null`.
  - On an exception: a `CancellationException` is rethrown without touching the state; any other one is logged and sets `isLoading = false` and `errorMsg = R.string.announcement_feed_load_failed`, keeping the announcements already shown.

State is exposed as `uiState: StateFlow<AnnouncementFeedUIState>`.

## Model

- Reads `Event.announcements` and `Event.roles` through `EventsRepository.getEvent(eventId)`. No write.
- `Announcement` fields shown: `priority`, `updatedAt`, `pinned`, `title`, `content`.
- See [[Announcements model]] for the storage and the permissions per role.

## Navigation

- Route: `AnnouncementFeed/{eventId}` (`AppScreens.announcementFeed(eventId)`), argument `eventId` (string, required: `requireEventId` throws "eventId argument is required"). `requireEventId` is `internal` in `AnnouncementNavGraph.kt` and is also called by `ChatNavGraph`. It does not refuse a blank id, and `AnnouncementFeedViewModel` does not check `eventId` either.
- Reached from the Event details screen: `EventDetailsNavigator.onAnnouncementsClicked` (see [[Events]]).
- The destination is wrapped in `RequireSignedIn`, which opens the login when nobody is signed in (see [[Authentication]]). The ViewModel is created with `viewModel { ... }`, scoped to the back stack entry.
- `AnnouncementFeedNavigator(navController, backStackEntry)`:
  - `onBack`: pops the back stack only if the feed is the current entry, so a second tap during the exit transition does nothing.
  - `onAddAnnouncement(eventId)`: navigates to `AppScreens.createAnnouncement(eventId)`, only while the feed is the current entry, so two taps handled before the next frame open one screen.
  - `onSelectAnnouncement(eventId, announcementId)`: navigates to `AppScreens.announcementDetails(eventId, announcementId)`, only while the feed is the current entry.

## Files

- `app/src/main/java/com/android/festivar/ui/announcement/feed/AnnouncementFeedScreen.kt`
- `app/src/main/java/com/android/festivar/ui/announcement/feed/AnnouncementFeedViewModel.kt`
- `app/src/main/java/com/android/festivar/navigation/announcement/AnnouncementFeedNavigator.kt`
- `app/src/main/java/com/android/festivar/navigation/announcement/AnnouncementNavGraph.kt`
- `app/src/main/java/com/android/festivar/ui/announcement/AnnouncementPriorityUi.kt`
- `app/src/main/res/values/strings_announcement_feed.xml`
- `app/src/main/res/values-fr/strings_announcement_feed.xml` (French)

## Related

- [[Announcement details]]
- [[Create announcement]]
- [[Announcements model]]
- [[Announcements]]
- [[Events]], [[Shared components]], [[Navigation and app shell]]
