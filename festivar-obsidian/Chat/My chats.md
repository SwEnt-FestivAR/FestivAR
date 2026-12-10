---
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
tags: [festivar, chat]
area: Chat
---
# My chats

The events of the signed-in user that have a chat they can see, each with the preview of its last message, the most recent first. Any signed-in user can open it from its tab of the bottom bar; an event shows only if the user's role in it has `Permission.CAN_SEE_CHAT`.

## Behaviour

1. The screen is opened with the My chats tab of the bottom bar.
2. Nothing is fetched when the ViewModel is created. The screen calls `refreshUIState()` on every `ON_RESUME`, so the list is fetched on opening and again each time the user comes back to it, and again when the connection comes back (`LocalIsOnline` goes from `false` to `true`). The initial state has `isLoading = true`.
3. Loading: the events of the user (`getEventsForUser`) are kept when the user's role has `CAN_SEE_CHAT`. For each, every chat of `Event.chatIds` is fetched in parallel; a missing chat, or one that cannot be read (`IllegalArgumentException` of the repository), is skipped. A chat is visible when it is the General chat (its id is the event id), whoever its members are, or when the user is one of its members. An event with no visible chat is left out.
4. Row: the event title, the most recent last message over the visible chats of the event, its time and a one-line preview, drawn by the shared `ChatRow` (see [[Shared components]]). The sender is "You" for the user's own message, else the stored author's first name. An event whose chats hold no message shows "No messages yet".
5. Order: the most recent last message first, events without messages last.
6. While loading with no row, a centred spinner is shown; a later refresh keeps the rows and shows the pull-to-refresh indicator.
7. If the load fails, "Failed to load chats." (`my_chats_load_failed`) is shown, as a full error state with a retry button when no row is shown, or above the rows otherwise. The error stays until a fetch succeeds. A cancelled fetch never touches the state.
8. If no event has a visible chat: the shared `EmptyState` with the `ic_forum` icon, "No chats yet" and "The chats of your events show up here, most recent first.".
9. Tapping a row opens the [[Chats overview]] of that event, which shows no bottom bar; back returns here. A second tap during the transition does nothing.

There is no filter, no search, no unread badge and no notification. There is no real-time listener: the list changes only on resume, reconnection, pull-to-refresh or retry.

## Screen

`ui/chat/mychats/MyChatsScreen.kt`

- `MyChatsScreen(viewModel, onSelectEvent)`: collects `uiState`, calls `refreshUIState()` in a `LifecycleEventEffect(ON_RESUME)` and again each time `LocalIsOnline` becomes `true` (`snapshotFlow`, `drop(1)`, `filter`; a `LaunchedEffect(Unit)` calls the ViewModel read through `rememberUpdatedState`, in `onEach` and `launchIn`; `drop(1)` skips the first composition, where `ON_RESUME` already fetches), delegates to `MyChatsContent`.
- `MyChatsContent(uiState, today = LocalDate.now(), onRefresh, onSelectEvent)`: stateless. A `Scaffold` with a `TopAppBar` titled "My chats" (`my_chats_title`) and no back arrow, and a `RefreshableStateList` (`ui/components/states`) of `ChatRow`s keyed by event id, with 20 dp of horizontal padding and no filter.
- Previews: `MyChatsContentPreview`, `MyChatsEmptyPreview`.
- Test tags: `MyChatsScreenTestTags` (`TITLE`, `CHAT_LIST`, `EMPTY_STATE`, `chatRow(eventId)`).

Shared components used: `ChatRow`, `RefreshableStateList`, `EmptyState`. The bottom bar is placed around the screen by the app shell, not by this screen.

## ViewModel

`MyChatsViewModel(dataRepository: DataRepository, currentUserId: String, clock: Clock = Clock.systemDefaultZone())` in `ui/chat/mychats/MyChatsViewModel.kt`. It reads `eventsRepository`, `usersRepository` and `chatRepository` (nullable; a null one fails the load like any error).

`MyChatsUIState`: `chats: List<MyChatsItem>`, `isLoading: Boolean = false`, `errorMsg: Int? = null`, and `hasNoChats` (`chats.isEmpty()`).

`MyChatsItem(eventId, eventTitle, lastMessage: ChatMessage? = null, lastMessageAuthor: User? = null, isLastMessageOwn: Boolean = false)`; `lastMessage.sentAt` is converted to the zone of the clock.

Public function: `refreshUIState()`, which cancels a running fetch, sets `isLoading = true` and launches a new one in `viewModelScope`. The authors of the last messages are fetched with `UsersRepository` (a missing author is left out). After the fetches, `ensureActive()` stops a stale result; a non-cancellation exception is logged and sets `errorMsg`, keeping the rows already shown.

## Model

`EventsRepository.getEventsForUser(userId)`, `Event.canAct`, `Event.chatIds`, `ChatRepository.getChat` (through `getChatsSkippingMissing`), `UsersRepository.getUser` (through `getAuthorsSkippingMissing`). See [[Chat model]], [[Events]], [[Profile and users]].

## Navigation

- Route: `"MyChats"` (`AppScreens.MyChats.name`), no arguments.
- Reached from the bottom bar (`BottomBarNavigator`, tab `NavigationTab.MY_CHATS`).
- Declared in `chatGraph`, wrapped in `RequireSignedIn`. The ViewModel key is the user's uid.
- `MyChatsNavigator(navController, backStackEntry).onSelectEvent(eventId)` navigates to `AppScreens.chatsOverview(eventId)` only while the My chats entry is the current one.

## Files

- `app/src/main/java/com/android/festivar/ui/chat/mychats/MyChatsScreen.kt`
- `app/src/main/java/com/android/festivar/ui/chat/mychats/MyChatsViewModel.kt`
- `app/src/main/java/com/android/festivar/navigation/chat/MyChatsNavigator.kt`
- `app/src/main/java/com/android/festivar/navigation/chat/ChatNavGraph.kt`
- `app/src/main/res/values/strings_my_chats.xml`

## Related

- [[Chat]], [[Chats overview]], [[Chat model]]
- [[Profile and users]], [[Events]], [[Shared components]], [[Navigation and app shell]]
