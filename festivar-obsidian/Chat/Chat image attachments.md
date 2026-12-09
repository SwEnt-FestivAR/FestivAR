---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
tags: [festivar, chat]
area: Chat
---
# Chat image attachments

Inside [[Chat conversation]] a user can attach one image to a message, with an optional caption. Whoever can send a text message in the chat can send an image (`ChatUiState.canSend`: the chat has no stored members, or the user is one of them). Every reader of the chat sees the image in the message bubble.

## Behaviour

1. **Pick.** The image button at the start of the input bar (content description "Attach image") opens the system content picker (`ActivityResultContracts.GetContent`) with the MIME type `image/*`. The button is disabled while `canSend` is false.
2. **Preview.** The picked image appears as an 80dp square thumbnail above the input row, with a small round close button in its top end corner. The close button removes the selection. Cancelling the picker keeps the previous selection; picking again replaces it. Only one image can be selected.
3. **Send.** With an image selected, the send icon is enabled even when the text is blank. Tapping it calls `sendImageMessage(uri, contentResolver, cacheDir, text)` with the current text as caption. The thumbnail and the text stay in the input bar while the message is being sent, and the text field, the close button of the thumbnail, the image button and the send icon are disabled until the send ends, also after a failure.
4. **Checks before upload** (in the ViewModel):
   - the MIME type reported by the `ContentResolver` must exist and start with `image/`;
   - the MIME type must map to a file extension in `MimeTypeMap`;
   - the image must be at most 10 MB (`MAX_CHAT_IMAGE_SIZE_BYTES` = 10 × 1024 × 1024 bytes). The size is checked while the bytes are copied to a temporary file.
5. **Upload and message.** The image is copied to a temporary file `chat_image_*.<ext>` in the app's cache directory, uploaded with `ImageStorage.upload(storedImage, "chat")`, and a message with `MessageContent.Text(text = caption, imageUrl = downloadUrl)` is added to the chat. The temporary file is always deleted afterwards.
6. **Success.** The message appears in the list and the input bar is cleared (thumbnail and text). The clearing is done by a `LaunchedEffect` in `ChatContent`, when `isSending` goes back to `false` without an error after an image send.
7. **Failure.** The thumbnail and the caption are kept and an error line with "Retry" is shown at the top:
   - image larger than 10 MB: "Image must be 10 MB or smaller." (`chat_image_too_large`);
   - any other failure (unknown or non-image type, unreadable file, upload failure, failure to store the message): "Could not send the message. Try again." (`chat_send_failed`).
   - If the upload succeeded but storing the message failed or the coroutine was cancelled, the uploaded file is deleted from storage with `ImageStorage.delete`, so no orphan image stays. A failure of that deletion is only logged.
   - "Retry" sends the same image and caption again while an image is selected. If the user removes the image first, "Retry" calls the ViewModel's `retry()` instead, which reloads the chat (an image send does not set `lastFailedMessage`). An image send does not clear `lastFailedMessage` either, so if a text message failed earlier and was not retried, `retry()` sends that text again instead of reloading.
8. **Display.** In a message bubble, the image is drawn 160dp high in a 220dp wide column, with `ContentScale.Fit` and rounded corners, and the caption below it if it is not blank. If the image cannot be loaded, a grey 160dp box with the `ic_event` icon is shown instead. Tapping an image does nothing: there is no full-screen viewer.
9. **Overview.** In [[Chats overview]], the preview of a last message that is an image shows only its caption; an image without caption gives an empty content after the sender's name.

## Screen

- `ChatInputBar` (private, `ui/chat/ChatScreen.kt`): draws the thumbnail with `GlideImage(model = selectedImageUri, contentScale = Crop)` (content description "Selected image preview"), the remove button (content description `action_close`, "Close"), and the attach `IconButton` (`Icons.Default.Image`, tag `ChatScreenTestTags.ATTACH_IMAGE_BUTTON`).
- `ChatContent` holds the state: `selectedImageUri: Uri?`, `textInput: String`, `pendingImageSend: Boolean`. It creates the picker launcher with `rememberLauncherForActivityResult(GetContent())`; the optional `launchPhotoPicker: ((String) -> Unit)?` parameter replaces it in tests.
- `ChatErrorMessage` (private): its Retry button sets `pendingImageSend = true` and calls `onSendImageMessage(imageUri, textInput)` when an image is selected, else `onRetry()`.
- `MessageContentColumn` (private, `ui/chat/ChatMessageRow.kt`): draws the image of a message with `GlideImage(model = imageUrl)` (content description "Chat image", tag `ChatMessageTestTags.MESSAGE_IMAGE`), with a failure placeholder tagged `MESSAGE_IMAGE_FAILURE`. In Compose previews it uses `app_logo` as the loading placeholder.

## ViewModel

`ChatViewModel.sendImageMessage(uri: Uri, contentResolver: ContentResolver, cacheDir: File, text: String = "")` in `ui/chat/ChatViewModel.kt`:

1. Returns if `canSend` is false. Sets `isSending = true`, `errorMsg = null`.
2. On `ioDispatcher`: reads `contentResolver.getType(uri)` (lower-cased). Throws `IOException` if it is `null`, if it does not start with `image/`, or if `MimeTypeMap.getExtensionFromMimeType` returns `null`.
3. On `ioDispatcher`: creates the temporary file with `File.createTempFile("chat_image_", ".$extension", cacheDir)`, opens the input stream (an `IOException` if `null`) and copies it with the private `copyImageWithSizeLimit`, which throws the private `ChatImageTooLargeException` (an `IOException`) as soon as the copied bytes would exceed the limit. Builds `StoredImage(file, mimeType)`.
4. `imageStorage.upload(storedImage, "chat")` returns the download URL.
5. Builds `ChatMessage(chatRepository.getNewUid(), currentUserId, ZonedDateTime.now(clock), MessageContent.Text(text, imageUrl))` and calls `chatRepository.addMessage(chatId, message)`.
6. Adds the message to the chat in the state with `Chat.addMessage` and sets `isSending = false`. Unlike `sendMessage`, it does not fetch the chat or the users again; the next poll does.
7. Error handling: `ChatImageTooLargeException` sets `errorMsg = R.string.chat_image_too_large`; cancellation deletes the uploaded image (if any), resets `isSending` and is rethrown; any other exception deletes the uploaded image (if any), is logged and sets `errorMsg = R.string.chat_send_failed`.
8. `finally`: deletes the temporary file in a `NonCancellable` context on `ioDispatcher`.

The private `deleteUploadedImage(imageUrl)` calls `imageStorage.delete(imageUrl)` in a `NonCancellable` context and logs a failure.

## Model

- `MessageContent.Text(text: String, imageUrl: String? = null)`: a message with an image is a text content with an `imageUrl`. The text may be blank only if `imageUrl` is not `null`. In Firestore such a message is stored with `type = "IMAGE"`. See [[Chat model]].
- `StoredImage(file: File, mimeType: String? = null)` and the `ImageStorage` interface (`upload`, `delete`): see [[Chat model]]. In the Firebase implementation the file is stored in Firebase Storage at `image/chat/<uuid>.<ext>`, and the stored value in the message is its download URL.

## Navigation

The feature has no destination of its own. It lives in the conversation route `"${AppScreens.Chat.name}/{chatId}"` and opens only the system picker.

## Files

- `app/src/main/java/com/android/festivar/ui/chat/ChatScreen.kt`
- `app/src/main/java/com/android/festivar/ui/chat/ChatMessageRow.kt`
- `app/src/main/java/com/android/festivar/ui/chat/ChatViewModel.kt`
- `app/src/main/java/com/android/festivar/model/images/ImageStorage.kt`
- `app/src/main/java/com/android/festivar/model/images/ImageStorageFirebase.kt`
- `app/src/main/res/values/strings_chat.xml`
- `app/src/main/res/values/strings.xml` (`chat_image_content_description`, `action_close`)

## Related

- [[Chat]]
- [[Chat conversation]]
- [[Chats overview]]
- [[Chat model]]
- [[Data repository]]
