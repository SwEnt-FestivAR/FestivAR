---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
tags: [festivar, chat]
area: Chat
---
# Chat model

The data layer of the chat area: the `Chat` and `ChatMessage` classes, the `ChatRepository` interface with its Firestore and in-memory implementations (`model/chat`), and the image storage used for chat images, profile pictures and event images (`model/images`).

## Data classes

### `Chat` (`model/chat/Chat.kt`)

An immutable conversation of one event. Every change returns a new `Chat`.

| Field | Type, default | Meaning |
|---|---|---|
| `chatId` | `String` | Identifier of the chat. |
| `eventId` | `String` | Identifier of the event the chat belongs to. |
| `name` | `String = DEFAULT_CHAT_NAME` ("General") | Name of the chat. |
| `messages` | `List<ChatMessage> = emptyList()` | Messages, oldest first. |
| `members` | `List<String> = emptyList()` | User ids of the chat members. |

Constants: `CHAT_NAME_MAX_LENGTH = 80`, `DEFAULT_CHAT_NAME = "General"`.

The constructor throws `IllegalArgumentException` when: `chatId` is blank; `eventId` is blank; `name` is blank; `name` is longer than 80 characters; a member id is blank; a member id appears twice; a `messageId` appears twice; the messages are not sorted oldest first (`sentAt` may be equal).

Methods:

- `addMessage(message)`: inserts the message before the first message sent strictly later, or at the end. Throws `IllegalArgumentException` if the `messageId` is already used.
- `deleteMessage(messageId)`: removes the message. Throws `IllegalArgumentException` if the id is unknown.
- `addMember(userId)`: appends the user. Throws `IllegalArgumentException` if the id is blank or already a member.
- `removeMember(userId)`: removes the user. Throws `IllegalArgumentException` if they are not a member.

**The general chat.** An event's `chatIds` defaults to `listOf(eventId)`, and `DataRepository.createEvent` stores `Chat(chatId = chatId, eventId = event.eventId)` for each id. The general chat of an event is therefore the chat whose `chatId` equals the `eventId`, named "General", with an empty `members` list. The UI treats an empty `members` list as "everyone may send" (see [[Chat conversation]]) and shows this chat to every event member who may see chats (see [[Chats overview]]).

### `ChatMessage` (same file)

| Field | Type | Meaning |
|---|---|---|
| `messageId` | `String` | Identifier, unique in its chat. Must not be blank. |
| `authorId` | `String` | Uid of the author. Must not be blank. |
| `sentAt` | `ZonedDateTime` | Time the message was sent. |
| `content` | `MessageContent` | Text (with optional image) or voice. |

- `toMap()`: the map stored in Firestore (see Implementations).
- `ChatMessage.fromMap(map)`: rebuilds a message; throws `IllegalArgumentException` when a required field is missing, blank, of the wrong type, when `sentAt` cannot be parsed or when `type` is unknown.

### `MessageContent` (same file)

A sealed interface with two cases:

- `MessageContent.Text(text: String, imageUrl: String? = null)`: throws `IllegalArgumentException("The text cannot be empty.")` if `text` is blank and `imageUrl` is `null`. A message with an image is a `Text` with an `imageUrl`; see [[Chat image attachments]].
- `MessageContent.Voice(voiceNote: VoiceNote)`: wraps a `VoiceNote` from `model/voicenote`. The chat model serializes it with `VoiceNote.toMap()` and `VoiceNote.fromMap()`. No chat screen creates or plays a voice message; the overview only labels one "Voice message". The `VoiceNote` class and its recording and playback are documented in [[Voice notes and audio]].

### `StoredImage` (`model/images/ImageStorageFirebase.kt`)

`StoredImage(file: File, mimeType: String? = null)`: a local image file ready for upload, with the computed `fileName` (`file.name`) and `uri` (`file.toUri()`).

## Repository interfaces

### `ChatRepository` (`model/chat/ChatRepository.kt`)

| Method | Contract |
|---|---|
| `getNewUid(): String` | A new unique id, for a chat or a message. |
| `suspend getAllChats(): List<Chat>` | Every chat in the repository. |
| `suspend getChat(chatId): Chat` | The chat; `NoSuchElementException` if not found. |
| `suspend getChatsForEvent(eventId): List<Chat>` | The chats whose `eventId` matches. |
| `suspend addChat(chat)` | Stores a new chat; `IllegalArgumentException` if the `chatId` already exists. |
| `suspend editChat(chatId, newValue)` | Replaces a chat; `IllegalArgumentException` if `newValue.chatId != chatId`, `NoSuchElementException` if not found. |
| `suspend deleteChat(chatId)` | Deletes the chat with its messages; `NoSuchElementException` if not found. |
| `suspend addMessage(chatId, message)` | Adds a message; `IllegalArgumentException` if the message id is duplicated, `NoSuchElementException` if the chat is not found. |
| `suspend deleteMessage(chatId, messageId)` | Removes a message; `IllegalArgumentException` if it is not in the chat, `NoSuchElementException` if the chat is not found. |
| `suspend addMember(chatId, userId)` | Adds a member; `IllegalArgumentException` if already a member or blank, `NoSuchElementException` if the chat is not found. |
| `suspend removeMember(chatId, userId)` | Removes a member; `IllegalArgumentException` if not a member, `NoSuchElementException` if the chat is not found. |

Callers in production code: the chat ViewModels call `getNewUid`, `getChat` and `addMessage`; `DataRepository` calls `addChat`, `getChat` and `deleteChat` (event creation and deletion, `createChat`, `deleteChat`). `getAllChats`, `getChatsForEvent`, `editChat`, `deleteMessage`, `addMember` and `removeMember` have no caller in production code. `DataRepository.deleteChat(chatId)` exists but no screen calls it.

The interface has no flow or listener: every read is a one-shot `suspend` call.

### `ImageStorage` (`model/images/ImageStorage.kt`)

| Method | Contract |
|---|---|
| `getNewUid(): String` | A new unique id for an image. |
| `suspend upload(storedImage, subFolder): String` | Uploads the image into the sub-folder and returns its URL; `IOException` if the storage cannot be reached or refuses the file. |
| `suspend delete(imageUrl)` | Deletes the file at this URL; deleting a file that does not exist is not an error; `IOException` if the storage cannot be reached or refuses. |

Sub-folders used in the app: `"chat"` (chat images, `ChatViewModel`), `"pfp"` (profile pictures, see [[Profile and users]]), `"events"` (event images, see [[Events]]).

## Implementations

### `ChatRepositoryFirebase(db: FirebaseFirestore)` (`model/chat/ChatRepositoryFirebase.kt`)

- **Collection:** `chats` (`CHAT_COLLECTION_PATH`). One document per chat, with the `chatId` as document id. Messages are not a sub-collection: they are an array inside the chat document.
- **Document fields** (`toFirestoreData`):

| Field | Value |
|---|---|
| `chatId` | `String` |
| `eventId` | `String` |
| `name` | `String` |
| `members` | list of user ids |
| `messages` | list of message maps, oldest first |

- **Message map** (`ChatMessage.toMap`):

| Field | Value |
|---|---|
| `messageId` | `String` |
| `authorId` | `String` |
| `sentAt` | `ZonedDateTime.toString()` (ISO text with zone) |
| `type` | `"TEXT"`, `"IMAGE"` (a text content with an image URL) or `"VOICE"` |
| `text` | text of a `TEXT` or `IMAGE` message |
| `imageUrl` | image URL of a `TEXT` or `IMAGE` message; the empty string when there is none |
| `voiceNote` | map of the voice note, for a `VOICE` message |

- **Reading a message** (`ChatMessage.fromMap`): `messageId`, `authorId`, `sentAt` and `type` must be non-blank strings. For `TEXT`, `text` must be a non-blank string; for `IMAGE`, a missing `text` becomes `""`. `imageUrl` must be a string if present, and a blank one becomes `null`. If `imageUrl` is absent or blank, the first element of a list field `imageUrls` is used when it is a string. For `VOICE`, `voiceNote` must be a map.
- **Reading a document** (`documentToChat`): a snapshot that does not exist throws `IllegalStateException`. `eventId` is required (`IllegalArgumentException` if missing or not a string). A missing `name` becomes "General"; a `name` that is not a string throws. Missing `members` or `messages` become empty lists; a value that is not a list, a member that is not a string, or a message that is not a valid map throws `IllegalArgumentException`. `chatId` falls back to the document id. All these errors are logged with the tag `ChatRepositoryFirebase`.
- **Methods:**
  - `getNewUid()`: `UUID.randomUUID().toString()`.
  - `getAllChats()`: reads the whole collection.
  - `getChat(chatId)`: reads the document; `NoSuchElementException` if it does not exist.
  - `getChatsForEvent(eventId)`: query `whereEqualTo("eventId", eventId)`.
  - `addChat(chat)`: a transaction that throws `IllegalArgumentException` if the document exists, else `set`.
  - `editChat(chatId, newValue)`: checks the id, then a transaction that throws `NoSuchElementException` if the document is missing, else `update` with all fields.
  - `deleteChat(chatId)`: a transaction that throws `NoSuchElementException` if the document is missing, else `delete`.
  - `addMessage`, `deleteMessage`, `addMember`, `removeMember`: all go through the private `updateChat(chatId, change)`: a transaction that reads the document, throws `NoSuchElementException` if it is missing, rebuilds the `Chat`, applies the matching `Chat` method and writes all fields back with `update`. A message is therefore added by rewriting the whole `messages` array of the document.
- **Listeners:** none. The conversation screen polls `getChat` every 3 seconds.

### `ChatRepositoryLocal(initialChats: List<Chat> = emptyList())` (`model/chat/ChatRepositoryLocal.kt`)

An in-memory list. `getNewUid()` returns `UUID.randomUUID().toString()`. The constructor throws `IllegalArgumentException` if two initial chats share a `chatId`. It follows the interface contract with the same exception types: `getChat`, `editChat` and `deleteChat` throw `NoSuchElementException` for an unknown id; `addChat` and `editChat` use `require`. `addMessage`, `deleteMessage`, `addMember` and `removeMember` read the chat, apply the `Chat` method and call `editChat`. Nothing is persisted.

### `ImageStorageFirebase(storageRef: StorageReference)` (`model/images/ImageStorageFirebase.kt`)

- **Path:** `image/<subFolder>/<uuid><extension>` under the given root reference. The sub-folder is trimmed of `/`. The extension is the file's own, or `.png` if the file has none.
- `upload`: content type is `storedImage.mimeType`, else the type guessed from the file name, else `image/png`. Calls `putFile` with that metadata, then returns the download URL as a string. A blank URL throws `IOException("Image upload did not return a valid download URL.")`. Any other failure is wrapped in `IOException("Failed to upload image file.", e)`; cancellation is rethrown unchanged, after cancelling the Firebase `UploadTask` if the upload was still in flight.
- `delete`: does nothing for a blank URL. Resolves the reference with `getReferenceFromUrl`; if that rejects the URL (the case of emulator URLs), it takes the object path between `/o/` and `?`, URL-decodes it and requires it to start with `image/`. Then deletes the object. `ERROR_OBJECT_NOT_FOUND` is ignored. Any other failure is wrapped in `IOException("Failed to delete image from storage.", e)`; cancellation is rethrown.
- Images are displayed with Glide's `GlideImage(model = imageUrl)`; the storage class has no display method.

### `ImageStorageLocal` (`model/images/ImageStorage.kt`)

For tests and previews: `upload` returns `storedImage.uri.toString()` without storing anything, `delete` does nothing.

## Providers / dependency injection

- `ChatRepositoryProvider` (`model/chat/ChatRepositoryProvider.kt`): an object with a `repository` property. It returns the override set through the setter if there is one, else a lazily created `ChatRepositoryFirebase(Firebase.firestore)`. `reset()` removes the override.
- ViewModels do not read the provider. They receive a `DataRepository` and read `dataRepository.chatRepository` (type `ChatRepository?`) and `dataRepository.imageStorage` (type `ImageStorage`). See [[Data repository]].
  - `DataRepositoryFirebase`: `chatRepository` defaults to `ChatRepositoryProvider.repository`; `imageStorage` is the instance given to the constructor, else a new `ImageStorageFirebase(Firebase.storage.reference)` on each read.
  - `DataRepositoryLocal`: `chatRepository` defaults to `ChatRepositoryLocal()`, `imageStorage` to `ImageStorageLocal()`.
- Because `chatRepository` is nullable, each user handles `null`: `ChatViewModel` throws `IllegalStateException` in its constructor, `ChatsOverviewViewModel` and `CreateChatViewModel` fail the operation and show their error message, and `DataRepository.createEvent` and `deleteEvent` skip the chat steps.
- There is no provider object for `ImageStorage`.

## Files

- `app/src/main/java/com/android/festivar/model/chat/Chat.kt`
- `app/src/main/java/com/android/festivar/model/chat/ChatRepository.kt`
- `app/src/main/java/com/android/festivar/model/chat/ChatRepositoryFirebase.kt`
- `app/src/main/java/com/android/festivar/model/chat/ChatRepositoryLocal.kt`
- `app/src/main/java/com/android/festivar/model/chat/ChatRepositoryProvider.kt`
- `app/src/main/java/com/android/festivar/model/images/ImageStorage.kt`
- `app/src/main/java/com/android/festivar/model/images/ImageStorageFirebase.kt`

## Related

- [[Chat]]
- [[Chats overview]]
- [[Create chat]]
- [[Chat conversation]]
- [[Chat image attachments]]
- [[Data repository]]
- [[Events]]
- [[Voice notes and audio]]
- [[Profile and users]]
