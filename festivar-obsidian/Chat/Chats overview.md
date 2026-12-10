---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
tags: [festivar, chat]
area: Chat
---
# Chats overview

The chats overview lists the chats of one event: the general chat of the event under "Everyone", then the other chats the signed-in user is a member of under "Your chats". A user sees the screen only if they are a member of the event and their role has `Permission.CAN_SEE_CHAT` (`STAFF` and every role above it; a `VISITOR` does not have it). The "New chat" button is shown only to a member whose role has `Permission.CAN_CREATE_CHAT` (`STAFF_MANAGER`, `ADMIN`, `OWNER`).

## Behaviour

1. The screen is opened from the "Chats" row of the event details screen (see [[Events]]), which is shown only when the user has `CAN_SEE_CHAT`, or from a row of [[My chats]]. Back returns to where it was opened from.
2. Nothing is fetched when the ViewModel is created. The screen calls `refreshUIState()` on every `ON_RESUME`, so the list is fetched when the screen opens and again each time the user comes back to it (for example after creating a chat or leaving a conversation). It also fetches again when the connection comes back (`LocalIsOnline` goes from `false` to `true`, through `snapshotFlow`, `drop(1)` and `filter`).
3. **Loading.** The initial state has `isLoading = true`, so the first thing shown is a centred spinner. A later refresh keeps the current rows and shows the pull-to-refresh indicator instead. The spinner is shown again by any refresh that runs while there is no chat to show (`isLoading && hasNoItems` in `RefreshableStateList`).
4. **Title.** The top bar shows "Chats" (`chats_overview_title_fallback`) until the event is loaded, then "`<event title>`'s chats" (`chats_overview_title`), on one line with an ellipsis.
5. **List.**
   - If the general chat was found, a section label "Everyone" and one row for it.
   - A section label "Your chats", always shown when the list shows items.
   - Under it, one row per chat the user is a member of, most recent last message first, chats without messages last. If there are none, the text "No team chats yet. Make one for a crew, like Bar or Stage." (`chats_overview_no_team_chats`).
6. **Row.** A 40dp round icon (`ic_forum` on a primary container for the general chat, `ic_groups` on a neutral container for the others), the stored chat name, the time of the last message at the end of the same line, and one line of preview below. The helpers below (`lastMessageTimeLabel`, `lastMessageSender`, `lastMessagePreview`) belong to the shared `ChatRow` (`ui/components/chat/ChatRow.kt`, see [[Shared components]]).
   - Time label (`lastMessageTimeLabel`): the time `HH:mm` if the message was sent today; the weekday (`EEE`, e.g. "Fri") if it was sent in the 6 days before today; otherwise the date (`EEE d MMM`, e.g. "Sat 10 Oct"). A date in the future also gets the date format. No time is shown for a chat without messages.
   - Preview (`lastMessagePreview`): "No messages yet" without message. Otherwise "`<sender>`: `<content>`" (`chats_overview_last_message`), where the sender is "You" when the signed-in user wrote the message, else the first name (`User.name`) of the stored author. If the author no longer exists or has a blank name, only the content is shown. The content is the text of a text message, or "Voice message" for a `MessageContent.Voice`. An image message without caption has an empty text, so its content part is empty.
7. **Empty state.** If there is neither a general chat nor any chat of the user, the list shows the shared `EmptyState` with the `ic_forum` icon, title "No chats yet" and subtitle "No team chats yet. Make one for a crew, like Bar or Stage.".
8. **Errors.** A failed fetch sets "Failed to load chats." (`chats_overview_load_failed`). With no rows it is shown as a full error state with a retry button; with rows already shown, the rows stay and an error line with a retry button appears above them. The error stays until a fetch succeeds. Retry and pull-to-refresh both call `refreshUIState()`. A chat that cannot be read (see `getShownChats`) is not an error: it is left out.
   - **Event gone.** If the event no longer exists (`getEvent` throws a `NoSuchElementException`), this is not a load error to retry: `isGone` is set, the screen shows the shared `EmptyState` with the `ic_forum` icon, title "Event not found" (`chats_overview_gone_title`) and subtitle "This event no longer exists. It may have been deleted." (`chats_overview_gone_subtitle`), and the "New chat" button is hidden. The state stays until a fetch succeeds; pull-to-refresh still works.
9. **Losing access.** Each successful fetch recomputes the permissions. When `canSeeChats` becomes `false` (the user is no longer in `event.roles`, or their role lost `CAN_SEE_CHAT`), a `LaunchedEffect` calls `onBack()` and the screen is left. In that case no chat and no user is fetched. `canSeeChats` starts at `true` and is not changed by a failed fetch, so the screen does not close before the event is loaded or after an error.
10. **Actions.** The back arrow calls `onBack`. Tapping a row calls `onSelectChat(chatId)` and opens [[Chat conversation]]. The "New chat" extended floating button calls `onCreateChat` and opens [[Create chat]]; offline it is greyed out and does nothing (see Offline).

There is no unread badge, no notification and no filter on this screen. There is no real-time listener: the list changes only on resume, reconnection, pull-to-refresh or retry.

## Offline

The rows, the title and the back arrow work from the cache, as the reads do offline. "New chat" (`CreateChatButton`, which reads `LocalIsOnline`) is greyed out offline: the click is ignored, it is reported as disabled to accessibility services, it takes the disabled colours (`surfaceContainerHighest`, `onSurface`) and no message is shown, since a chat is not created offline. It is enabled again, and the chats are fetched again, when the connection comes back. The ViewModel knows nothing about connectivity.

## Screen

File `app/src/main/java/com/android/festivar/ui/chat/overview/ChatsOverviewScreen.kt`.

- `ChatsOverviewScreen(viewModel, onBack, onCreateChat, onSelectChat)`: collects `viewModel.uiState` with `collectAsState`, calls `viewModel.refreshUIState()` in a `LifecycleEventEffect(ON_RESUME)` and again each time `LocalIsOnline` becomes `true` (a `LaunchedEffect` over `snapshotFlow { isOnline }.drop(1).filter { it }`, where a `LaunchedEffect(Unit)` calls the ViewModel read through `rememberUpdatedState`, in `onEach` and `launchIn`; `drop(1)` skips the first composition, which `ON_RESUME` already covers), calls `onBack()` when `uiState.permissions.canSeeChats` is `false`, and renders `ChatsOverviewContent`.
- `ChatsOverviewContent(uiState, today = LocalDate.now(), onRefresh, onBack, onCreateChat, onSelectChat)`: stateless. A `Scaffold` with a `TopAppBar` (back `IconButton` on a `surfaceContainerHigh` container, title), a floating action button shown when `uiState.permissions.canCreateChat`, and the body.
- Body: `RefreshableStateList` from `ui/components/states` with `isLoading = uiState.isLoading`, `hasNoItems = uiState.hasNoChats`, `errorMessage` from `uiState.errorMsg`, `onRefresh`, and `EmptyState` as the empty state. The screen has no filter, so it gives no filter empty state. See [[Shared components]].
- Private composables: `OverviewChatRow(item, isGeneral, today, onClick)`, which draws the row with the shared `ChatRow` (`ui/components/chat`), and `CreateChatButton(onClick)` (an `ExtendedFloatingActionButton` with `ic_add`, zero elevation and the shared `floatingShadow` modifier; it reads `LocalIsOnline` and is greyed out and inert offline).
- Shared components used: `RefreshableStateList`, `EmptyState`, `SectionLabel`, `ChatRow`, `floatingShadow`. The time label and the preview are computed by the shared `ChatRow`.
- Test tags: `ChatsOverviewScreenTestTags` (`BACK_BUTTON`, `TITLE`, `CHAT_LIST`, `EVERYONE_HEADER`, `YOUR_CHATS_HEADER`, `EMPTY_STATE`, `GONE`, `CREATE_CHAT_FAB`, `chatRow(chatId)`). `EMPTY_STATE` tags the "No team chats yet" line under "Your chats", not the full-screen `EmptyState`. `GONE` tags the `EmptyState` of an event that no longer exists, shown in the `emptyState` slot instead of the "No chats yet" one.
- The composables hold no state of their own.
- Previews: `ChatsOverviewContentPreview`, `ChatsOverviewVolunteerPreview`.

## ViewModel

`ChatsOverviewViewModel(eventId: String, dataRepository: DataRepository, currentUserId: String, clock: Clock = Clock.systemDefaultZone())` in `ui/chat/overview/ChatsOverviewViewModel.kt`.

It uses `dataRepository.eventsRepository` (`EventsRepository`), `dataRepository.usersRepository` (`UsersRepository`) and `dataRepository.chatRepository` (`ChatRepository?`, read only inside a fetch).

`ChatsOverviewUIState`:

| Field | Meaning |
|---|---|
| `eventTitle: String = ""` | Title of the event; empty until the first successful fetch. |
| `generalChat: ChatsOverviewItem? = null` | The general chat, or `null` if not loaded or not found. |
| `yourChats: List<ChatsOverviewItem> = emptyList()` | The other chats the user is a member of, most recent message first. |
| `isLoading: Boolean = false` | A fetch is running. The ViewModel starts with `true`. |
| `permissions: ChatsOverviewPermissions` | Updated by each successful fetch; kept by a failed one. |
| `errorMsg: Int? = null` | String resource of the failed fetch; cleared only by a successful fetch. |
| `isGone: Boolean = false` | The latest fetch found that the event no longer exists. The state then holds no chat, `canCreateChat` is `false` and `errorMsg` is `null`. Set back to `false` by a successful fetch; other failures leave it as it was. |
| `hasNoChats` (computed) | `generalChat == null && yourChats.isEmpty()`. |

`ChatsOverviewPermissions(canSeeChats: Boolean = true, canCreateChat: Boolean = false)`.

`ChatsOverviewItem(chatId, name, lastMessage: ChatMessage? = null, lastMessageAuthor: User? = null, isLastMessageOwn: Boolean = false)`. `lastMessage.sentAt` is converted to the zone of the ViewModel's `clock`.

Public function:

- `refreshUIState()`: calls the private `getChats()`.

`getChats()`:

1. Cancels the previous fetch job (`getChatsJob`), sets `isLoading = true`, launches a new job in `viewModelScope`.
2. `eventsRepository.getEvent(eventId)`.
3. `isMember = currentUserId in event.roles`. `canSeeChats = isMember && event.canAct(currentUserId, Permission.CAN_SEE_CHAT)`, `canCreateChat = isMember && event.canAct(currentUserId, Permission.CAN_CREATE_CHAT)`.
4. If `canSeeChats`, `getShownChats(event.chatIds)`; otherwise `null` and an empty list.
5. `ensureActive()`, then one state update with the event title, the chats, the permissions, `isLoading = false`, `errorMsg = null`, `isGone = false`.
6. On an exception: `ensureActive()` and rethrow of a `CancellationException`, so a cancelled fetch never touches the state. A `NoSuchElementException` (only `getEvent` lets one through: the chat and author fetches skip theirs) is logged and sets `generalChat = null`, `yourChats = emptyList()`, `isLoading = false`, `canCreateChat = false`, `errorMsg = null` and `isGone = true`; `eventTitle` and `canSeeChats` are kept. Any other exception is logged and sets `isLoading = false`, `errorMsg = R.string.chats_overview_load_failed`; the chats and permissions already shown are kept.

`getShownChats(chatIds)`:

- Fails with `IllegalStateException("Chat repository is not configured.")` if `dataRepository.chatRepository` is `null`; this ends as the normal load error.
- Fetches every id in parallel (`coroutineScope` + `async`/`awaitAll`) with `chatRepository.getChat(id)`. A `NoSuchElementException` (chat listed in the event but missing) or an `IllegalArgumentException` (a chat that cannot be read, e.g. malformed data) is logged and the chat is left out. Any other failure fails the fetch; a `CancellationException` is never swallowed. The limit: `documentToChat` reads `eventId` and `chatId` with Firestore's `getString`, which throws a plain `RuntimeException` when the field is stored with a type other than a string (e.g. `eventId: 1`); that is not caught and still fails the fetch.
- The general chat is the chat whose `chatId` equals `eventId`. It is shown whatever its `members` list is.
- The other chats are kept only if `currentUserId in chat.members`.
- The authors of the last messages of the shown chats are fetched in parallel with `usersRepository.getUser(id)`. A `NoSuchElementException` leaves the author out; any other failure fails the fetch.
- `yourChats` is sorted by `lastMessage.sentAt.toInstant()` descending, with `Instant.MIN` for chats without messages.

## Model

- `Event.chatIds` (default `listOf(eventId)`) lists the chats of the event; `Event.roles` and `Event.canAct` decide the permissions. See [[Events]].
- `ChatRepository.getChat(chatId)` is the only chat repository call. `getChatsForEvent` is not used by this screen.
- `UsersRepository.getUser(uid)` gives the author of each last message. See [[Profile and users]].
- Data classes and storage: [[Chat model]].

## Navigation

- Route `"${AppScreens.ChatsOverview.name}/{eventId}"`, built with `AppScreens.chatsOverview(eventId)`. Argument `eventId` (string); a missing or blank value throws `IllegalArgumentException` (`requireEventId`, `requireNonBlankChatEventId`).
- Declared in `chatGraph` (`navigation/chat/ChatNavGraph.kt`), wrapped in `RequireSignedIn`; the ViewModel receives `firebaseUser.uid` as `currentUserId`.
- Reached from `EventDetailsNavigator.onChatsClicked` and from `MyChatsNavigator.onSelectEvent(eventId)` (a row of [[My chats]], navigating only while My chats is the current entry). The overview shows no bottom bar wherever it is opened from.
- `ChatsOverviewNavigator(navController, backStackEntry)` gives the three callbacks. Each one acts only while the overview's own back stack entry is the current one, so a double tap or a tap during the exit transition does nothing: `onBack` pops the back stack, `onCreateChat(eventId)` navigates to `AppScreens.createChat(eventId)`, `onSelectChat(chatId)` navigates to `AppScreens.chat(chatId)`.

## Files

- `app/src/main/java/com/android/festivar/ui/chat/overview/ChatsOverviewScreen.kt`
- `app/src/main/java/com/android/festivar/ui/chat/overview/ChatsOverviewViewModel.kt`
- `app/src/main/java/com/android/festivar/navigation/chat/ChatNavGraph.kt`
- `app/src/main/java/com/android/festivar/navigation/chat/ChatsOverviewNavigator.kt`
- `app/src/main/res/values/strings_chats_overview.xml`

## Related

- [[Chat]]
- [[Chat conversation]]
- [[Create chat]]
- [[Chat model]]
- [[Events]]
- [[Profile and users]]
- [[Shared components]]
- [[Navigation and app shell]]
- [[Data repository]]
