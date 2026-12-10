---
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
tags: [festivar, chat]
area: Chat
---
# Chat details

The chat details screen shows one chat: a header with its name and its event, the number of its members and the members with their role. A user whose role may edit the chat gets a three-dot menu to edit or delete it. The screen is reached from the chat conversation and "Edit chat" opens the edit screen (see Navigation).

## Behaviour

1. Nothing is fetched when the ViewModel is created. The screen calls `load()` on every `ON_RESUME`, so the chat is fetched when the screen opens and again each time the user comes back to it (for example after editing the chat). It is also fetched when the user swipes the screen down (`onRefresh`), and again when the connection comes back (`LocalIsOnline` goes from `false` to `true`). A chat edit made offline and still waiting to be sent is shown online too, as the chat repository overlays it until the sync has sent it; the role labels and the members of the General chat come from the event, whose member kicks and role changes still waiting are not overlaid online, so they may show the old value until the next resume or swipe. `load()` does nothing while a load runs or a deletion has started. A reload keeps the error of a failed deletion, so rotating, coming back to the app or swiping does not wipe it unread.
2. **Loading.** The initial state has `isLoading = true` and no chat: the body is the loading state of `RefreshableStateList` (`RefreshableListTestTags.LOADING`). A reload over a shown chat keeps the chat and shows only the pull indicator.
3. **Top bar.** A back arrow, then the title "Chat details" (`chat_details_title`) on one line with an ellipsis, in every state (loading, error, loaded).
4. **Header.** Once the chat is loaded, a fixed header (not scrolled with the list) sits above the members: a 72dp `surfaceContainerHigh` circle with the `ic_groups` icon at 32dp, the chat name centred (`titleLarge`, at most 2 lines, ellipsis, `CHAT_NAME`), and the title of the event centred under it (`bodyMedium`, `onSurfaceVariant`, 1 line, ellipsis, `EVENT_NAME`), so a very long name leaves room for the members. There is no header before the first load succeeds, nor on the load error state; a reload keeps it.
5. **Members.** Below the header, the body shows the member count ("1 member" / "N members", the plural `join_event_members`, in `titleSmall`), then the shared `UserList` with one row per member. The name line of the signed-in user is "`<name>` (you)" (`chat_details_member_you`, through the `displayName` of `UserList`); under each name is only the role label of the member in the event (`Role.labelRes()`). A member who is no longer in the event has no role, so only the name is shown.
   - The members of the General chat (the chat whose id is the event id) are the members of the event whose role has `Permission.CAN_SEE_CHAT`, because the General chat has no stored members. The members of another chat are `chat.members`.
   - Order: highest role first, then members with a name before members without one, then by name and surname ignoring case.
   - A member with no stored `User` (`getUser` throws `NoSuchElementException`) becomes `User(id)` and is shown with an empty name.
6. **Menu.** The three-dot menu (`EditDeleteMenu`, "More chat actions") is shown only when a chat is loaded, `permissions.canEditChat` is `true` and no deletion is running. It holds "Edit chat" and, only when `canDelete` is `true`, "Delete chat". Both rights need `Permission.CAN_CREATE_CHAT` (`STAFF_MANAGER`, `ADMIN`, `OWNER`) because no permission of their own exists, and neither is ever granted on the General chat, so the menu is never shown there.
7. **Edit.** "Edit chat" calls `onEditChat(chatId)` with the id of the chat.
8. **Delete.** "Delete chat" opens a `FestivarConfirmDialog` titled "Delete `<chat name>`?" (`chat_details_delete_confirmation_title`) with the message "Its messages go with it. This cannot be undone." and the buttons "Keep it" (closes the dialog) and "Delete". "Delete" closes the dialog and calls `deleteChat()`; the dialog state is saved over rotation (`rememberSaveable`).
   - `deleteChat()` does nothing unless `canDelete` (a right, and no deletion running or done). It sets `isDeleting`, reads the chat and its event again and recomputes the permissions, then calls `DataRepository.deleteChat(chatId)` (which deletes the chat and unlinks it from its event, undoing the first write if the second fails), then sets `isDeleted`. `isDeleting` stays `true` after a success because the screen is left for good.
   - **Role read again.** If the user may no longer delete the chat (role lowered, or removed from the chat), nothing is deleted: the state takes the chat just read (none if the user may no longer see it, then with no members), the new permissions and `isDeleting = false`, with no error message. A user who may no longer see the chat then leaves through the `canSeeChat` effect (Behaviour 10).
   - On success the screen calls `onChatDeleted()` (a `LaunchedEffect` on `isDeleted`, with the latest callback).
   - On failure `isDeleting` is reset, the chat stays shown and "Unable to delete the chat. Please try again." (`chat_details_delete_failed`) appears in a `NoticeSnackbar` with a "Dismiss" action, which calls `clearError()`.
9. **Load error.** A failed load (not a missing chat or event, see Behaviour 12) sets `hasLoadError`, which stays until a load succeeds (also while the next load runs). With no chat shown, `RefreshableStateList` shows its error state with "Failed to load chat." (`chat_details_load_failed`) and "Retry", which calls `onRefresh`. With a chat already shown, the chat stays and the error line with "Retry" is above it. The `NoticeSnackbar` with "Dismiss" is only for a failed deletion.
10. **Losing access.** Each successful load recomputes the permissions. A user may see the chat only if they are in `event.roles`, their role has `CAN_SEE_CHAT`, and the chat is the General chat or they are in `chat.members`. When `canSeeChat` becomes `false`, the state holds no chat and no members and a `LaunchedEffect` calls `onBack()` once. `canSeeChat` starts at `true`, so the screen is not left before the first load or after a failed one.
11. The back arrow calls `onBack`.
12. **Gone.** When the chat or its event no longer exists (`getChat` or `getEvent` throws `NoSuchElementException`, on a load or a deletion), the state is exactly `ChatDetailsUIState(isLoading = false, isGone = true)`: no chat, no members, no error, `canSeeChat` still `true` so the screen does not leave by itself. The body is the `emptyState` of `RefreshableStateList`, a shared `EmptyState` (`ic_groups`, "Chat not found", "This chat no longer exists. It may have been deleted.", tag `GONE`), with no menu and no Retry; the back arrow is the way out. `isDeleted` is the one field kept: a load that was running when the user deleted the chat does not undo the deletion. A load is not blocked by `isGone` (resume, swipe), and a success clears it.

There is no real-time listener: the screen changes only on resume, reconnection, swipe down or retry.

## Screen

File `app/src/main/java/com/android/festivar/ui/chat/details/ChatDetailsScreen.kt`.

- `ChatDetailsScreen(viewModel, onBack, onEditChat, onChatDeleted, modifier)`: collects `viewModel.uiState`, calls `load()` in a `LifecycleEventEffect(ON_RESUME)` and again each time `LocalIsOnline` becomes `true` (`snapshotFlow`, `drop(1)`, `filter`; a `LaunchedEffect(Unit)` calls the ViewModel read through `rememberUpdatedState`, in `onEach` and `launchIn`; `drop(1)` skips the first composition, where `ON_RESUME` already loads), runs the two `LaunchedEffect`s (`isDeleted` and `canSeeChat`) and renders `ChatDetailsContent`.
- `ChatDetailsContent(uiState, modifier, onBack, onEditChat, onDeleteChat, onRefresh, onErrorShown)`: shows the gone state when `isGone`; stateless apart from the saved delete-dialog flag. A `Scaffold` with a `TopAppBar` (back `IconButton` on a `surfaceContainerHigh` container, "Chat details" title, menu), a snackbar host showing `NoticeSnackbar` when a chat is shown and `errorMsg` is set, and the body, a `RefreshableStateList` (pull to refresh, spinner, load error) whose only item is the page (header and members), sized with `fillParentMaxSize` because `UserList` scrolls itself.
- Private composable `ChatHeader(name, eventTitle)`: the icon circle, the chat name and the event title.
- Private composable `Members(members, modifier)`: the count and the `UserList` with `displayName` (the signed-in member gets "(you)", via `defaultUserListName`) and `supportingText` (the role labels).
- Shared components used: `UserList`, `EditDeleteMenu` / `DeleteMenuItem`, `FestivarConfirmDialog`, `NoticeSnackbar`, `RefreshableStateList` (it brings the `RetryButton`). See [[Shared components]].
- Test tags: `ChatDetailsScreenTestTags` (`BACK_BUTTON`, `TITLE`, `CHAT_NAME`, `EVENT_NAME`, `MORE_BUTTON`, `EDIT_CHAT`, `DELETE_CHAT`, `MEMBER_COUNT`, `DELETE_DIALOG`, `DELETE_CONFIRM_BUTTON`, `DELETE_DISMISS_BUTTON`, `ACTION_ERROR`, `ACTION_ERROR_DISMISS`, `GONE`). The loading, error and retry states are found with `RefreshableListTestTags`.
- Previews: `ChatDetailsOrganizerPreview`, `ChatDetailsVolunteerPreview`, `ChatDetailsLoadErrorPreview`.
- Strings: `app/src/main/res/values/strings_chat_details.xml` and its French counterpart.

## ViewModel

`ChatDetailsViewModel(chatId: String, dataRepository: DataRepository, currentUserId: String)` in `ui/chat/details/ChatDetailsViewModel.kt`. It uses `dataRepository.chatRepository` (`ChatRepository?`, `checkNotNull` inside a load), `eventsRepository`, `usersRepository`, and `dataRepository.deleteChat`.

`ChatDetailsUIState`:

| Field | Meaning |
|---|---|
| `chat: Chat? = null` | The loaded chat; `null` until a load succeeds or if the user may not see it. |
| `eventTitle: String = ""` | Title of the chat's event; shown under the chat name in the header. |
| `members: List<ChatDetailsMember> = emptyList()` | Members, sorted as in Behaviour. |
| `permissions: ChatDetailsPermissions` | Updated by each successful load. |
| `isLoading: Boolean = true` | A load runs, or none has run yet. |
| `isDeleting`, `isDeleted: Boolean = false` | A deletion runs; the chat is deleted. |
| `errorMsg: Int? = null` | String resource of the failed deletion only; a load never sets it. |
| `hasLoadError: Boolean = false` | The latest load failed; stays until a load succeeds. |
| `isGone: Boolean = false` | The latest load or a deletion found that the chat or its event no longer exists; no chat, no members; stays until a load succeeds. |
| `isGeneralChat` (computed) | `chat.chatId == chat.eventId`. |
| `canDelete` (computed) | A chat, `permissions.canDeleteChat`, not deleting, not deleted. |

`ChatDetailsPermissions(canSeeChat = true, canEditChat = false, canDeleteChat = false)`. `ChatDetailsMember(user: User, role: Role? = null, isCurrentUser: Boolean = false)`.

Public functions: `load()`, `deleteChat()`, `clearError()`.

`load()`: sets `isLoading = true` (it does not touch `errorMsg`), then in `viewModelScope` reads the chat, its event (`chat.eventId`) and the permissions (one private function shared with `deleteChat()`), fetches the members only if the user may see the chat (users in parallel), and updates the state. A success also sets `hasLoadError = false` and `isGone = false`. A `NoSuchElementException` sets the gone state (Behaviour 12). Any other exception except a `CancellationException` is logged and sets `isLoading = false` and `hasLoadError = true`; `errorMsg` is not set and what was shown is kept.

## Model

- `Chat` (`chatId`, `eventId`, `name`, `members`), `ChatRepository.getChat`, `DataRepository.deleteChat`: see [[Chat model]].
- `Event.roles` and `Event.canAct` decide the permissions and the members of the General chat. See [[Events]].
- `UsersRepository.getUser(uid)` gives each member. See [[Profile and users]].

## Navigation

The screen has a route in `chatGraph` (`navigation/chat/ChatNavGraph.kt`): `"${AppScreens.ChatDetails.name}/{eventId}/{chatId}"`, built by `AppScreens.chatDetails(eventId, chatId)`, with a `ChatDetailsNavigator`. Its callbacks are `onBack`, `onEditChat(chatId)`, which opens the `EditChatScreen` of the chat (route `"${AppScreens.EditChat.name}/{chatId}"`), and `onChatDeleted`.

## Files

- `app/src/main/java/com/android/festivar/ui/chat/details/ChatDetailsScreen.kt`
- `app/src/main/java/com/android/festivar/ui/chat/details/ChatDetailsViewModel.kt`
- `app/src/main/res/values/strings_chat_details.xml`

## Related

- [[Chat]]
- [[Chats overview]]
- [[Chat model]]
- [[Events]]
- [[Profile and users]]
- [[Shared components]]
- [[Refreshable state list]]
- [[Data repository]]
