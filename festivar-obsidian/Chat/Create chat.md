---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
tags: [festivar, chat]
area: Chat
---
# Create chat

On this screen a user creates a named chat inside one event and chooses which event members belong to it. Only a member of the event whose role has `Permission.CAN_CREATE_CHAT` can use it (`STAFF_MANAGER`, `ADMIN`, `OWNER`). The creator is always a member of the new chat and must choose at least one other event member.

## Behaviour

1. The screen is opened with the "New chat" button of [[Chats overview]].
2. On first composition the screen calls `load()`, which fetches the event. While it loads, the "Members" card shows "Loading event members" with a small spinner and cannot be opened. The name field is already usable.
3. **Not authorized.** If the user is not in `event.roles` or cannot `CAN_CREATE_CHAT`, `isAuthorized` becomes `false` and the screen calls `onBack()`. No message is shown; the form stays drawn without an event (the "Members" card still reads "Loading event members") until the screen is left. The same check runs again when the user submits.
4. **Load error.** If the event cannot be loaded, the message "Unable to load event members." (`create_chat_error_load_failed`) is shown above the submit button and the shared `RetryButton` (`action_retry`, tag `RetryButtonTestTags.BUTTON`) is shown in the form. Retry calls `load()` again; the typed name is kept. The members card stays disabled because there is no event, and its second line reads "Members unavailable". Editing the name clears `errorMsg` (`applyEdit`), which also removes the message and the "Retry" button (`showRetry` needs the load error) and puts the card back to "Loading event members" with its spinner, although no load is running.
5. **Loaded.** The form shows, from top to bottom: the event title and its date and location line, the text "Make a chat for your crew, like Bar or Stage.", the "Chat name" field, the "Members" card, then either the member hint or the list of selected members.
6. **Name.** The field accepts at most `CHAT_NAME_MAX_LENGTH` = 80 characters; text typed or pasted past the limit is cut off by `FestivarTextField`. The value saved is the trimmed name. Errors appear only after the user has edited the field:
   - trimmed name empty: "Give the chat a name" (`field_error_empty_chat_name`);
   - trimmed name longer than 80 characters: "Chat name is too long" (`field_error_too_long_chat_name`).
7. **Members.** Tapping the "Members" card opens a modal bottom sheet titled "Choose members", with the hint "You are included automatically. Choose at least one other event member.", a counter "%d member selected" / "%d members selected" (the count includes the current user), one row per event member (avatar, full name, role label in the event, checkbox) and a "Done" button that closes the sheet. The row of the current user is checked and disabled. Tapping another row toggles that member.
   - The card's second line reads "Members unavailable" if the event has no members, "Choose members" while only the current user is selected, otherwise the same plural counter.
   - Under the card, the hint is shown while nobody else is selected. Once at least one other member is selected, the selected members (including the current user) are listed with avatar, full name and role label, separated by dividers.
   - The full name is `name` and `surname` joined by a space, or the user's `email` if both are blank.
8. **Submit.** The "Create chat" button is enabled only when `canCreate` is true: the event is loaded, the user is authorized, the name is valid, the current user is one of the event's members, at least one other member is selected, every selected id is an event member other than the current user, and nothing is loading, being created or already created.
9. While the chat is being created the button shows a spinner in the content colour of the button, and the name field, the members card and the back arrow are disabled. The rows of the member sheet are disabled too, should it be open. System back does nothing either, with no dialog, so the screen cannot be left until the save ends (see [[Form back handling]]).
10. **Result.** On success `isCreated` becomes `true` and the screen calls `onChatCreated()`, which pops back to the overview; the overview fetches again on resume and shows the new chat. On failure the message "Unable to create the chat." (`create_chat_error_save_failed`) is shown above the button and the form becomes editable again. Any edit of the name or of the selection clears the error message.

No offline handling is implemented on this screen.

## Screen

- `CreateChatScreen(viewModel, onBack, onChatCreated, modifier)` in `ui/chat/create/CreateChatScreen.kt`. It collects `viewModel.uiState`, runs three `LaunchedEffect`s (`viewModel.load()` once per ViewModel; `onChatCreated()` when `state.isCreated`; `onBack()` when `state.isAuthorized == false`) and renders `ChatFormContent` inside `FormBackHandling` (no discard dialog), whose `requestBack` is the back arrow's `onBack` and which also handles system back; both do nothing while `state.isCreating`. It passes `selectedMemberIds = state.selectedMemberIds.toSet() + state.currentUserId`, `pinnedMemberIds = setOf(state.currentUserId)`, `isSaving = state.isCreating`, `canSubmit = state.canCreate`, and `showRetry = state.errorMsg == R.string.create_chat_error_load_failed && state.event == null`.
- `ChatFormContent(...)` in `ui/chat/ChatFormContent.kt` is the stateless form. Its KDoc says it is shared by create and edit screens; only the create screen uses it, there is no edit chat screen in the code. Parameters: `form`, `event`, `members`, `selectedMemberIds`, `pinnedMemberIds`, `isLoading`, `isEditable`, `isSaving`, `canSubmit`, `errorMessage`, `showRetry`, `labels`, the callbacks `onBack`, `onNameChange`, `onToggleMember`, `onRetryLoad`, `onSubmit`, and `modifier`.
  - `Scaffold` with a `TopAppBar` (title from `labels.title`, back arrow disabled while saving) and a bottom bar holding the optional error (`FestivarFieldError`) and the submit `Button` (52dp high, spinner while saving).
  - Scrollable column with the content described above.
  - It holds one piece of state: `showMemberSheet`.
  - Private composables: `ChatMemberSummary(user, event)`, `ChatMemberSelectionSheet(...)` (a `ModalBottomSheet` with `skipPartiallyExpanded = true`, at most 640dp high), `ChatMemberChoice(user, event, selected, enabled, onClick)`.
- `ChatFormLabels(title, submit, description, memberHint)` carries the string resources that differ between form uses. The create screen passes `create_chat_title` ("Create chat"), `create_chat_button` ("Create chat"), `create_chat_description`, `create_chat_member_hint`.
- Shared components used: `FestivarTextField`, `FestivarFieldWithError`, `FestivarFieldError`, `Avatar`, `formatEventDateAndLocation`, and `Role.labelRes()` from `ui/event/details`. See [[Shared components]].
- Test tags: `ChatFormTestTags` (`BACK_BUTTON`, `TITLE`, `NAME_FIELD`, `NAME_ERROR`, `MEMBERS_PICKER`, `MEMBER_SHEET`, `MEMBER_COUNT`, `MEMBER_ROW_PREFIX` + uid, `SAVE_ERROR`, `SUBMIT`).
- Previews: `CreateChatScreenPreview`, `ChatFormContentPreview`.

## ViewModel

`CreateChatViewModel(eventId: String, currentUserId: String, dataRepository: DataRepository)` in `ui/chat/create/CreateChatViewModel.kt`. It implements `ChatFormEditor`. Both ids must be non-blank (`require` in `init`). It uses `dataRepository.eventsRepository`, `dataRepository.chatRepository` and `dataRepository.createChat`.

`CreateChatUiState`:

| Field | Meaning |
|---|---|
| `event: Event? = null` | The loaded event; `null` until loaded. |
| `form: ChatFormState` | The name field. |
| `members: List<User> = emptyList()` | `event.members`, the users who can be chosen. |
| `selectedMemberIds: List<String> = emptyList()` | Chosen members, without the current user. |
| `currentUserId: String = ""` | The signed-in user. |
| `isLoading: Boolean = false` | The event is being loaded. |
| `isCreating: Boolean = false` | The chat is being stored. |
| `isCreated: Boolean = false` | The chat was stored; the screen leaves. |
| `isAuthorized: Boolean? = null` | `null` until the event is loaded, then whether the user may create a chat. |
| `errorMsg: Int? = null` | String resource of the load or save error. |
| `selectedMemberCount` (computed) | `selectedMemberIds.size`, plus 1 if `currentUserId` is not blank. Not read by the screen. |
| `canCreate` (computed) | The submit condition listed under Behaviour. |
| `isEditable` (computed) | `!isCreating && !isCreated`. |

`ChatFormState(name: String = "", nameEdited: Boolean = false)` in `ui/chat/ChatForm.kt`, with `trimmedName`, `nameError` (`FieldError.EMPTY_CHAT_NAME`, `FieldError.TOO_LONG_CHAT_NAME` or `null`; always `null` before the first edit) and `isValid` (trimmed name not empty and at most 80 characters).

`ChatFormEditor` (same file) declares `applyEdit(change)` and provides `updateName(name)`, which sets the name and `nameEdited = true`.

Functions:

- `load()`: does nothing if a load is running or the event is already loaded. Sets `isLoading = true`, `errorMsg = null`, then `eventsRepository.getEvent(eventId)`. If the user is not in `event.roles` or cannot `CAN_CREATE_CHAT`, sets `isLoading = false`, `isAuthorized = false` and stops. Otherwise stores `event`, `members = event.members`, `isAuthorized = true`. A `CancellationException` resets `isLoading` and is rethrown; any other exception is logged and sets `errorMsg = R.string.create_chat_error_load_failed`.
- `applyEdit(change)`: applies the change to `form` and clears `errorMsg`, unless the form is not editable.
- `updateName(name)`: inherited from `ChatFormEditor`.
- `toggleMember(userId)`: ignored when the form is not editable, the event is not loaded, the id is the current user, or the id is not in `members`. Otherwise adds or removes the id in `selectedMemberIds` and clears `errorMsg`.
- `createChat()`: atomically sets `isCreating = true` with `getAndUpdate` if `canCreate` held, and returns otherwise, so a double tap creates one chat. Then, in `viewModelScope`:
  1. Fetches the event again and repeats the authorization check; if it fails, sets `isCreating = false`, `isAuthorized = false`.
  2. Takes `dataRepository.chatRepository`, or throws `IllegalStateException("Chat repository is not configured.")`.
  3. Builds the member list from the state captured at the tap: the event members, in the event's order, that are the current user or selected.
  4. Builds `Chat(chatId = chatRepository.getNewUid(), eventId, name = form.trimmedName, members = memberIds)` and calls `dataRepository.createChat(chat)`.
  5. On success sets `isCreating = false`, `isCreated = true`. A `CancellationException` resets `isCreating` and is rethrown. Any other exception is logged and sets `errorMsg = R.string.create_chat_error_save_failed`.

## Model

- `Chat` and `ChatRepository.getNewUid()`: see [[Chat model]].
- `DataRepository.createChat(chat)` (see [[Data repository]]): loads the event of the chat, requires every chat member to be in `event.members` (`IllegalArgumentException("Every chat member must belong to its event.")`), calls `ChatRepository.addChat(chat)`, then `EventsRepository.editEvent` with `event.addChatId(chat.chatId)` (`addChatId` throws `IllegalArgumentException` if the id is already linked to the event). If a step fails, the steps already done are rolled back and the exception is rethrown. It throws `IllegalStateException` without a chat repository, `NoSuchElementException` if the event does not exist, and `DataInconsistencyException` if the rollback fails.
- `Event.members`, `Event.roles`, `Event.canAct`, `Event.roleOf`: see [[Events]].

## Navigation

- Route `"${AppScreens.CreateChat.name}/{eventId}"`, built with `AppScreens.createChat(eventId)`. Argument `eventId` (string, must not be blank).
- Declared in `chatGraph`, wrapped in `RequireSignedIn`. The ViewModel is keyed by `"$eventId:${firebaseUser.uid}"`.
- Reached from `ChatsOverviewNavigator.onCreateChat`.
- `CreateChatNavigator(navController, backStackEntry)`: `onBack` and `onChatCreated` are the same action, a `popBackStack()` done only while this screen's entry is the current one. After creation the user is back on the overview, not inside the new chat.

## Files

- `app/src/main/java/com/android/festivar/ui/chat/create/CreateChatScreen.kt`
- `app/src/main/java/com/android/festivar/ui/chat/create/CreateChatViewModel.kt`
- `app/src/main/java/com/android/festivar/ui/chat/ChatForm.kt`
- `app/src/main/java/com/android/festivar/ui/chat/ChatFormContent.kt`
- `app/src/main/java/com/android/festivar/navigation/chat/ChatNavGraph.kt`
- `app/src/main/java/com/android/festivar/navigation/chat/CreateChatNavigator.kt`
- `app/src/main/res/values/strings.xml` (section "Chat create/edit form")

## Related

- [[Chat]]
- [[Chats overview]]
- [[Chat conversation]]
- [[Chat model]]
- [[Events]]
- [[Data repository]]
- [[Shared components]]
- [[Form back handling]]
- [[Navigation and app shell]]
