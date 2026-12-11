---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
tags: [festivar, chat]
area: Chat
---
# Chat conversation

The conversation screen shows the messages of one chat, grouped by day, and lets the user send text messages and images. Any signed-in user who reaches the route can read the chat: the screen and its ViewModel do not check the user's role in the event or the chat's member list for reading. Sending is allowed when the chat has no members stored (the case of the general chat of an event) or when the user is in `Chat.members`.

## Behaviour

1. The screen is opened by tapping a row of [[Chats overview]].
2. On every `ON_RESUME` the screen calls `loadChat()`; on every `ON_PAUSE` it calls `stopPolling()`.
3. **Loading.** Until the chat is loaded for the first time, a centred spinner is shown. Later reloads keep the messages on screen.
4. **Title.** The top bar shows the stored chat name (`Chat.name`). Before the chat is loaded it shows "General" (`chat_default_title`).
5. **Empty chat.** A loaded chat without messages shows "No messages yet. Start the conversation!" (`chat_empty`).
6. **Messages.** Messages are grouped by the local date of `sentAt` (in the zone stored with the message). Each group starts with a centred header: "TODAY" (`chat_today`) for today's date, otherwise the date formatted `EEE d MMM` in upper case. Under it, one row per message, oldest first:
   - A message of the signed-in user is aligned to the end, in a bubble with the primary colour, with the avatar after the bubble. Its author label is "You" (`chat_author_you`).
   - A message of someone else is aligned to the start, in a `surfaceContainerLow` bubble, with the avatar before it. Its author label is the author's first name (`User.name`), or the raw `authorId` if the user was not found.
   - Above the bubble, "`<author>` · `<HH:mm>`" in upper case.
   - The avatar is shown only if the author's `User` was loaded.
   - A text message shows its text. A message with an image shows the image and, if any, the caption below it: see [[Chat image attachments]].
   - A `MessageContent.Voice` message draws nothing: `ChatMessageRow` returns without output when the message has neither text nor image URL. The day header of such a message is still shown. The screen has no control to record or send a voice message. The data model for voice content is described in [[Chat model]]; recording and playback belong to [[Voice notes and audio]].
7. **Updates.** After a successful load, the ViewModel polls the chat every 3 seconds while the screen is resumed and replaces the shown chat when it differs. Errors during polling are ignored silently. There is no Firestore listener.
8. **Input bar.** At the bottom: an image button (`chat_attach_image`), a single-line text field with the placeholder "Type a message…" (`chat_input_placeholder`), and a send icon inside the field. The image button is enabled when `canSend` is true. The send icon is enabled when `canSend` is true and the text is not blank or an image is selected. There is no length limit on the text.
9. **Sending text.** Tapping send calls `sendMessage(MessageContent.Text(text))` with the text as typed (not trimmed) and clears the field immediately. While the message is being sent, the text field, the image button, the microphone button and the send icon are all disabled (the field and the buttons follow `canSend`, which is false during a send; the image removal follows `isSending`), and they are enabled again when the send ends, also after a failure. On success the message is added to the list and the chat is fetched again from the repository.
10. **Errors.** An error is shown as a red line at the top of the body with the compact shared `RetryButton` ("Retry", `action_retry`):
    - load failure: "Could not load the chat. Try again." (`chat_load_failed`). If no chat was ever loaded, the body below the error is empty and sending is disabled. Retry loads again.
    - send failure: "Could not send the message. Try again." (`chat_send_failed`). The field was already cleared; Retry sends the failed content again (`retry()` uses `lastFailedMessage`).
    - deletion failure: "Could not delete the message. Try again." (`chat_delete_message_failed`). Retry deletes the message again.
    - With an image still selected in the input bar, Retry sends the image again instead: see [[Chat image attachments]].
    - Offline, Retry is greyed out for a deletion error or while an image is selected; it comes back by itself once online. Retry of any other error stays active (a load reads the cache, a text send is queued).
11. **Sending not allowed.** If the chat has a non-empty member list that does not contain the user, the image button and the send icon are disabled; the text field still accepts text. No message explains why.
12. The back arrow calls `onBack`.
13. **Offline delete.** Holding one of my messages still opens the delete sheet offline. "Delete" is greyed out with "Needs a connection." (`offline_needs_server`, `OfflineReason.NEEDS_SERVER`) under it, and comes back by itself once online. "Keep" always works. Deleting is a Firestore transaction, so it needs the server.

The list does not scroll to the newest message on its own: `ChatMessagesList` creates a `LazyListState` and never scrolls it. Own messages are deleted by holding them, through `ChatDeleteSheet` (see Screen); messages cannot be edited. Offline, the screen reads `LocalIsOnline` to grey out "Delete" and some Retry buttons.

## Screen

File `app/src/main/java/com/android/festivar/ui/chat/ChatScreen.kt`.

- `ChatScreen(viewModel, modifier, onBack, chatTitle = stringResource(R.string.chat_default_title), launchPhotoPicker = null)`: collects `viewModel.uiState` with `collectAsStateWithLifecycle`, wires the two lifecycle effects, computes the title (`uiState.chat?.name?.ifBlank { chatTitle } ?: chatTitle`) and renders `ChatContent`. It passes `viewModel.currentUserId`, `onSendMessage = { viewModel.sendMessage(MessageContent.Text(it)) }`, `onSendImageMessage = { uri, text -> viewModel.sendImageMessage(uri, context.contentResolver, context.cacheDir, text) }` and `onRetry = viewModel::retry`. `launchPhotoPicker` replaces the system picker in tests.
- `ChatContent(state, currentUserId, modifier, chatTitle, onBack, onSendMessage, onSendImageMessage, onRetry, clockToday = LocalDate.now(), launchPhotoPicker)`: a `Scaffold` with a `TopAppBar` (bold title, back arrow), the `ChatInputBar` as bottom bar, and a column with `ChatErrorMessage` then `ChatBodyContent`. State held here: `selectedImageUri`, `textInput`, `pendingImageSend`.
- `ChatDeleteSheet(deleteEnabled, onConfirm, onKeep)` in `ui/chat/ChatDeleteSheet.kt`: the sheet shown when a message is held. `deleteEnabled` is `LocalIsOnline.current`; it greys out "Delete" (wrapped in `OnlineOnly`).
- Private composables: `ChatErrorMessage`, `ChatBodyContent` (spinner, empty text or list), `ChatMessagesList` (a `LazyColumn`; messages grouped with `groupBy { it.sentAt.toLocalDate() }`, keys `"date_$date"` and `messageId`), `ChatInputBar`.
- `ChatMessageRow(message, authorName, authorUser, isCurrentUser, formattedTime, modifier)` in `ui/chat/ChatMessageRow.kt` draws one message, using the private `MessageContentColumn`. `ImageChatMessageRow` in the same file has the same parameters and only calls `ChatMessageRow`; it is used only by previews.
- Shared components used: `Avatar` (`ui/components/people`), `formatDate` and `formatTime` (`ui/components/datetime`). See [[Shared components]]. Images are drawn with Glide's `GlideImage`.
- Test tags: `ChatScreenTestTags` (`SCREEN`, `BACK_BUTTON`, `TITLE`, `LOADING`, `ERROR`, `MESSAGE_LIST`, `INPUT_FIELD`, `SEND_BUTTON`, `ATTACH_IMAGE_BUTTON`, `EMPTY_CHAT`, `dateHeader(dateString)`) and `ChatMessageTestTags` (`MESSAGE_ROW`, `MESSAGE_TEXT`, `MESSAGE_IMAGE`, `MESSAGE_IMAGE_FAILURE`, `AUTHOR_TIME`, `AVATAR`).
- Previews: `ChatScreenPreview`, `IncomingMessagePreview`, `OutgoingMessagePreview`, `IncomingImageMessagePreview`, `OutgoingImageMessagePreview`.

## ViewModel

`ChatViewModel(chatId: String, dataRepository: DataRepository, currentUserId: String, clock: Clock = Clock.systemDefaultZone(), ioDispatcher: CoroutineDispatcher = Dispatchers.IO)` in `ui/chat/ChatViewModel.kt`. `currentUserId` is public and read by the screen.

It takes `dataRepository.chatRepository` (`ChatRepository`), `dataRepository.usersRepository` (`UsersRepository`) and `dataRepository.imageStorage` (`ImageStorage`). The constructor throws `IllegalStateException("Chat repository is not configured.")` if `chatRepository` is `null`, and `IllegalArgumentException` if `chatId` or `currentUserId` is blank.

`ChatUiState`:

| Field | Meaning |
|---|---|
| `chat: Chat? = null` | The loaded chat. |
| `authors: Map<String, User> = emptyMap()` | Users by uid, for the members and the message authors. |
| `isLoading: Boolean = true` | The first load is running. |
| `isSending: Boolean = false` | A message is being sent. |
| `errorMsg: Int? = null` | String resource of the last load or send failure. |
| `isMember: Boolean = false` | `currentUserId` is in `chat.members`. |
| `canSend` (computed) | `chat != null && !isLoading && !isSending && (chat.members.isEmpty() \|\| isMember)`. |

Functions:

- `loadChat()`: returns if a message is being sent or a load is already running. Sets `isLoading` to `true` only when no chat is loaded yet. Calls `chatRepository.getChat(chatId)`, then `usersRepository.getListUsers(ids)` with the distinct ids of the members and the message authors. On success it clears `lastFailedMessage`, updates `chat`, `authors`, `isMember`, sets `isLoading = false`, `errorMsg = null`, and calls `startPolling()`. A `CancellationException` is rethrown; any other exception is logged and sets `isLoading = false`, `errorMsg = R.string.chat_load_failed`.
- `startPolling()`: if no poll job is active, launches a loop in `viewModelScope` that waits 3 seconds and runs the private `pollChatUpdate()`. That function skips its turn while a message is being sent, fetches the chat and its users, and updates `chat`, `authors` and `isMember` only when the fetched chat differs from the shown one. It ignores every exception except cancellation.
- `stopPolling()`: cancels the poll job. Also called from `onCleared()`.
- `retry()`: resends `lastFailedMessage` with `sendMessage` if there is one, otherwise calls `loadChat()`.
- `sendMessage(content: MessageContent)`: returns if `canSend` is false. Clears `lastFailedMessage`, sets `isSending = true`, `errorMsg = null`. Builds `ChatMessage(messageId = chatRepository.getNewUid(), authorId = currentUserId, sentAt = ZonedDateTime.now(clock), content)` and calls `chatRepository.addMessage(chatId, message)`.
  - On failure: stores the content in `lastFailedMessage`, sets `isSending = false`, `errorMsg = R.string.chat_send_failed`.
  - On success: adds the message to the chat in the state with `Chat.addMessage`, fetches the users again (a failure here is only logged and leaves the authors unchanged), sets `isSending = false`. Then it fetches the chat and its users again from the repositories and replaces `chat`, `authors` and `isMember`; a failure of this refresh is only logged.
  - Cancellation resets `isSending` and is rethrown.
- `sendImageMessage(uri, contentResolver, cacheDir, text = "")`: see [[Chat image attachments]].
- `clearError()`: clears `lastFailedMessage` and `errorMsg`. The screen does not call it.

State is exposed as `StateFlow<ChatUiState>` from a `MutableStateFlow`. Jobs: `loadJob`, `pollJob`.

## Model

- `Chat`, `ChatMessage`, `MessageContent.Text`, `MessageContent.Voice`: see [[Chat model]].
- `ChatRepository.getChat(chatId)` (throws `NoSuchElementException` if missing), `ChatRepository.getNewUid()`, `ChatRepository.addMessage(chatId, message)` (throws `NoSuchElementException` if the chat is missing, `IllegalArgumentException` if the message id is already used).
- `UsersRepository.getListUsers(uids)`: see [[Profile and users]]. The author name and avatar come from these stored users.

## Navigation

- Route `"${AppScreens.Chat.name}/{chatId}"`, built with `AppScreens.chat(chatId)`. Argument `chatId` (string); a missing value throws `IllegalArgumentException("chatId argument is required")` (`requireChatId`).
- Declared in `chatGraph`, wrapped in `RequireSignedIn`; the ViewModel is created with `ChatViewModel(chatId, dataRepository, firebaseUser.uid)`.
- Reached from `ChatsOverviewNavigator.onSelectChat`.
- `onBack` pops the back stack only while this screen's entry is the current one. The screen navigates nowhere else.

## Files

- `app/src/main/java/com/android/festivar/ui/chat/ChatScreen.kt`
- `app/src/main/java/com/android/festivar/ui/chat/ChatMessageRow.kt`
- `app/src/main/java/com/android/festivar/ui/chat/ChatViewModel.kt`
- `app/src/main/java/com/android/festivar/navigation/chat/ChatNavGraph.kt`
- `app/src/main/res/values/strings_chat.xml`

## Related

- [[Chat]]
- [[Chats overview]]
- [[Chat image attachments]]
- [[Chat model]]
- [[Voice notes and audio]]
- [[Profile and users]]
- [[Shared components]]
- [[Navigation and app shell]]
- [[Data repository]]
