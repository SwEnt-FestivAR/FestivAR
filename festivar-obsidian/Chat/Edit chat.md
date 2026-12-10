---
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
tags: [festivar, chat]
area: Chat
---
# Edit chat

On this screen a user changes the name and the members of an existing chat. It uses the same form as [[Create chat]]. Only a member of the chat's event whose role has `Permission.CAN_CREATE_CHAT` can use it.

## Behaviour

1. The screen is opened with "Edit chat" in the menu of [[Chat details]], which is never shown for the General chat.
2. On first composition the screen calls `load()`, which reads the chat, then its event. The form is filled with the chat's name and with its members that are still in the event.
3. **Not authorized.** If the user may not manage chats of the event, the screen calls `onBack()` without a message. The same check runs again on save.
4. **Load error.** "Unable to load the chat." is shown above the button, with "Retry" in the form while no chat is loaded.
5. The title is "Edit chat" and the button "Save changes". The name rules and the member picker are those of [[Create chat]]: the current user is always included and at least one other event member must be chosen.
6. **While saving**, the button shows a spinner, and the name field, the members card, the rows of the member sheet and the back arrow are disabled. System back does nothing either, with no dialog (see [[Form back handling]]).
7. **Result.** On success the screen calls `onChatSaved()`. On failure "Unable to save the chat." is shown above the button and the form can be edited again.
8. Leaving otherwise never asks for confirmation: unsaved changes are dropped.

## Screen and ViewModel

- `EditChatScreen(viewModel, onBack, onChatSaved, modifier)` renders the shared `ChatFormScreen`, which wraps `ChatFormContent` in `FormBackHandling` with no discard dialog.
- `EditChatViewModel(chatId, currentUserId, dataRepository)`: `load()`, `updateName(name)`, `toggleMember(userId)` and `saveChat()`. Edits are ignored while a save runs or once it succeeded.
- `EditChatUiState` has the fields of `ChatFormUiState`, plus `chat` and `errorMsg`. `canSave` needs a loaded chat and a form that can be submitted.
- `saveChat()` saves once at a time. It passes the chat as loaded, with the new name and members, to `ChatRepository.editChat`. The Firestore repository writes only `name` and `members`, so messages sent meanwhile are kept.

## Navigation

- Route `"${AppScreens.EditChat.name}/{chatId}"`, built with `AppScreens.editChat(chatId)`, declared in `chatGraph` and wrapped in `RequireSignedIn`. The ViewModel is keyed by `"$chatId:${firebaseUser.uid}"`.
- `onBack` and `onChatSaved` both call `popBackStack()`, which returns to the chat details.

## Files

- `app/src/main/java/com/android/festivar/ui/chat/edit/EditChatScreen.kt`
- `app/src/main/java/com/android/festivar/ui/chat/edit/EditChatViewModel.kt`
- `app/src/main/java/com/android/festivar/ui/chat/ChatFormScreen.kt`
- `app/src/main/java/com/android/festivar/ui/chat/ChatFormContent.kt`

## Related

- [[Chat]]
- [[Chat details]]
- [[Create chat]]
- [[Form back handling]]
- [[Chat model]]
