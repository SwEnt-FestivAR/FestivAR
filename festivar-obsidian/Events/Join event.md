---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
tags: [festivar, events]
area: Events
---
# Join event

The join screen lets any signed-in user, anonymous accounts included, become a member of an event by typing its six character join code. A user who joins gets the role `DEFAULT_ROLE`, which is `Role.VISITOR`. The join code of an event is shown on its [[Event details]] screen.

## Behaviour

- Reached from the "Join" button of [[Events overview]].
- The screen shows the title "Join by code", the subtitle "Enter the six character code the organizer shared with you.", and six code cells. The code field takes the focus on entry, so the keyboard opens. Tapping a cell focuses the field and shows the keyboard again.
- Typing: the input is uppercased, everything that is not a letter or digit is dropped, and it is cut to six characters (`JOIN_CODE_LENGTH`). Each change clears the previous results, the "not found" line and the error, and cancels a lookup still running for the previous code. Typing is ignored while a join is running or after one succeeded. Retyping the same code only triggers a new lookup if the last attempt ended with an error.
- When the code has six characters, the events with that code are looked up. While it runs, a progress mark (described "Looking the code up", tag `LOOKING_UP`) shows under the cells (`isLookingUp`):
  - One card per matching event, showing the title, then a line "<date>, <time>, <n> member(s)" built from the start date, start time and member count.
  - If more than one event matches (two event ids can share their first six letters and digits): "Several events share this code. Pick yours." above the cards.
  - If none matches: "No event matches this code." in the error colour.
  - If the lookup throws: "Could not look the code up. Try again.".
  - Offline, a lookup only sees the events stored on the phone (see Offline below).
- Each card has one button:
  - "Join as a volunteer" when the user is not a member of that event;
  - "Open event" when they already are, with the line "You are already in this event." above it.
- Tapping the button calls `join(eventId)`. While it runs, the code field, the six code cells and every card button are disabled, and back, from the top bar arrow and from the system, does nothing (see [[Form back handling]]). The event and the stored user are read again, then:
  - not a member, event not in `joinedEvents`: `dataRepository.joinEvent(eventId, userId)`;
  - a member, but the event is missing from the user's `joinedEvents`: only the user is repaired with `usersRepository.editUser(userId, user.addJoinedEvent(eventId))`;
  - not a member, but the user's `joinedEvents` lists the event: the stale entry is removed, then `dataRepository.joinEvent` is called;
  - a member on both sides: nothing is written;
  - the event was deleted since the code matched (`getEvent` throws `NoSuchElementException`): nothing is written, the card goes and the error "This event no longer exists." (`join_event_gone`) says so, since a retry could never succeed.
- On success the screen navigates to the details of the event and the join screen is removed from the back stack. `onEventOpened()` then clears `joinedEventId` so a recomposition does not navigate twice.
- On failure: "Could not join the event. Try again.", or "Could not open the event. Try again." when the card said the user was already a member. The code field gets the focus and the keyboard back so the user can retry, unless the app is offline: the field stays greyed out, and the reconnection gives them back. Once the join stops, everything but what being offline disables is enabled again, and back leaves as usual.
- Offline (`LocalIsOnline` false): the code field and its cells (greyed out) and the "Join as a volunteer" / "Open event" buttons are disabled, with one "Needs a connection." under the code (`OnlineOnly`, `NEEDS_SERVER`). The typed code is kept and the cards already found stay, greyed out. The progress mark, the "No event matches this code." line and the lookup or join error are hidden, since offline they would be wrong or meaningless.
- Back online, after the screen saw the app go offline: the code is looked up again with `lookUpAgain()`, and the code field gets its focus and the keyboard back. A screen opened online does nothing special at its first composition.
- An event whose id has fewer than six letters and digits has a shorter code and cannot be matched by this form (documented on `JOIN_CODE_LENGTH`).

## Screen

File `ui/event/join/JoinEventScreen.kt`.

- `JoinEventScreen(viewModel, onBack, onOpenEvent)`: collects `uiState` with `collectAsStateWithLifecycle`; a `LaunchedEffect(uiState.joinedEventId)` calls `onOpenEvent(id)` then `viewModel.onEventOpened()`; draws `JoinEventContent` with `requestFocusOnEntry = true`, inside a `FormBackHandling` (no discard dialog) that ignores back while `isJoining` and otherwise calls `onBack`. The back arrow of the content calls its `requestBack`.
- `JoinEventContent(state, onBack, onCode, onJoin, requestFocusOnEntry = false, onBackOnline = {})`: stateless; `JoinEventScreen` passes `viewModel::lookUpAgain` as `onBackOnline`. A `Scaffold` with a `TopAppBar` holding only the back arrow, then a scrollable column: title, subtitle, the code box, the "several" line, the cards, the "not found" line, the error line.
  - The code box is an invisible `BasicTextField` (`alpha(0f)`, capital letters, ASCII keyboard, no autocorrect) stretched over a row of six bordered boxes. The box at index `code.length` has a thicker, darker border. Accessibility labels: the field is "Join code", the row reads "Code is empty" or "Code so far: <code>", each cell is "Code character <n>".
  - The code box is wrapped in `OnlineOnly(reason = OfflineReason.NEEDS_SERVER)`, so the message shows once under the cells; the field is `enabled = !state.isJoining && online` and each cell `clickable(enabled = !state.isJoining && online)`. The progress mark, the cards' buttons, the "not found" line and the error line read `LocalIsOnline.current`.
  - State held in the composable: a `FocusRequester`, a `wentOffline` flag and three `LaunchedEffect`s (focus on entry; focus and keyboard after a failed join, only online; keyed on `isOnline`: sets `wentOffline` when offline, and when back online after that calls `onBackOnline()`, then gives the focus and the keyboard back).
- `FoundCard(found, enabled, onJoin)` (private): the result card.
- It uses `formatDate` and `formatTime` from `ui/components/datetime`; no other shared component.
- Test tags: `JoinEventScreenTestTags` (`cell(i)`, `result(eventId)`, `resultName`, `resultLine`, `alreadyMember`, `join(eventId)`).

## ViewModel

`JoinEventViewModel` in `ui/event/join/JoinEventViewModel.kt`.

Constructor: `userId: String`, `dataRepository: DataRepository`. It uses `dataRepository.eventsRepository`, `dataRepository.usersRepository` and `dataRepository.joinEvent`.

`JoinEventUIState`:

| Field | Meaning |
|---|---|
| `code` | What was typed: uppercase letters and digits, at most six. |
| `isLookingUp` | The events of a complete code are being read; the screen shows the progress mark. |
| `matches: List<FoundEventUi>` | The events the code matched, one card each. |
| `notFound` | Six characters matched no event. |
| `isJoining` | A join is running. |
| `joinedEventId: String?` | The event just joined; consumed by `onEventOpened()`. |
| `errorRes: Int?` | String resource of the lookup or join error. The exception text is never shown. |

`FoundEventUi`: `id`, `name` (title), `start: ZonedDateTime`, `members: Int`, `isMember: Boolean = false`.

Functions:

- `setCode(raw)`: normalises the code; returns if it is unchanged and there is no error, else calls `startLookUp(code)`.
- `lookUpAgain()`: `startLookUp` with the current code, even unchanged. The screen calls it when the connection comes back. The ViewModel knows nothing about connectivity.
- Private `startLookUp(code)`: ignored while a join runs or once one succeeded; updates the state (`isLookingUp` for a complete code, results and error cleared), cancels the previous lookup job and, for a six character code, launches `lookUp(code)` in `viewModelScope`.
- Private `lookUp(code)`: `eventsRepository.getEventsByJoinCode(code)` mapped to `FoundEventUi`; sets `matches` and `notFound`, and clears `isLookingUp`. Any exception other than cancellation sets `errorRes = R.string.join_event_lookup_failed`.
- `join(eventId)`: ignored unless `eventId` is among `matches` and no join is running. Runs the four-case logic above in `viewModelScope`; on success sets `isJoining = false` and `joinedEventId`; on failure sets `isJoining = false` and the error; an event deleted meanwhile drops its card and sets `join_event_gone`.
- `onEventOpened()`: sets `joinedEventId = null`.

## Model

- `joinCodeOf(event)` (`model/event/JoinCode.kt`): the first six letters or digits of `eventId`, uppercased. `JOIN_CODE_LENGTH = 6`.
- `EventsRepository.getEventsByJoinCode(code)`: Firestore runs `events.whereEqualTo("joinCode", code)`; the `joinCode` field is written with every event. A document that cannot be read is skipped with a log instead of failing the lookup. The in-memory implementation filters with `joinCodeOf(it) == code`.
- `EventsRepository.getEvent`, `UsersRepository.getUser`, `UsersRepository.editUser`, `User.joinedEvents`, `User.addJoinedEvent`, `User.removeJoinedEvent`: see [[Events model]] and [[Profile and users]].
- `DataRepository.joinEvent(eventId, userId)`: adds the user to `Event.members` (with `Event.addMember`, so the role is `DEFAULT_ROLE`) and the event to `User.joinedEvents`, undoing the first write if the second fails. Throws `NoSuchElementException` (event or user missing), `IllegalArgumentException` (already a member) or `DataInconsistencyException`. See [[Data repository]].

## Navigation

- Route: `AppScreens.JoinEvent.name`, no arguments. The ViewModel is created with `firebaseUser.uid`.
- `JoinEventNavigator`: `onBack` is `popBackStack()`. `onOpenEvent(eventId)` navigates to `AppScreens.eventDetails(eventId)` with `popUpTo(AppScreens.JoinEvent.name) { inclusive = true }`, so back from the event returns to the overview.

## Files

- `app/src/main/java/com/android/festivar/ui/event/join/JoinEventScreen.kt`
- `app/src/main/java/com/android/festivar/ui/event/join/JoinEventViewModel.kt`
- `app/src/main/java/com/android/festivar/model/event/JoinCode.kt`
- `app/src/main/java/com/android/festivar/navigation/event/JoinEventNavigator.kt`
- `app/src/main/java/com/android/festivar/navigation/event/EventNavGraph.kt`
- `app/src/main/res/values/strings.xml` (the `join_event_*` strings)

## Related

- [[Events]]
- [[Events overview]], [[Event details]], [[Event roles]]
- [[Events model]]
- [[Data repository]], [[Profile and users]]
- [[Form back handling]]
