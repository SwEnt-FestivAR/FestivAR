---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
tags: [festivar, profile-and-users]
area: Profile and users
---
# Users model

The data layer for app users: the `User` data class, the `UsersRepository` interface with its Firestore and in-memory implementations, the provider that hands out the repository, and the helper that generates a name and surname from an email address. All files are in `app/src/main/java/com/android/festivar/model/user/`.

## Data classes

### `User`

| Field | Type | Default | Meaning |
|---|---|---|---|
| `uid` | `String` | required | Unique identifier. It is the Firebase Auth uid and the Firestore document id. |
| `name` | `String` | `""` | First name. |
| `surname` | `String` | `""` | Family name. |
| `email` | `String` | `""` | Email address. Empty for a guest account. |
| `joinedEvents` | `List<String>` | empty | Ids of the events the user has joined. |
| `tasksAssigned` | `List<String>` | empty | Ids of the tasks assigned to the user. |
| `profilePictureUrl` | `String?` | `null` | Download URL of the profile picture. |

`User` is immutable. Its `init` block throws `IllegalArgumentException` when `uid` is blank, or when `joinedEvents` or `tasksAssigned` contains a blank or duplicate id. `name`, `surname` and `email` are not validated here.

Methods, each returning a new `User` and changing only this object (updating the matching `Event` or `Task` is the caller's job):

- `addJoinedEvent(eventId)`: throws `IllegalArgumentException` if already joined.
- `removeJoinedEvent(eventId)`: throws `IllegalArgumentException` if not joined.
- `addAssignedTask(taskId)`: throws `IllegalArgumentException` if already assigned.
- `removeAssignedTask(taskId)`: throws `IllegalArgumentException` if not assigned.

### Names from the email (`NameFromEmail.kt`)

This is where a user's stored name and surname first come from. Screens then read them from the stored `User`. The only read of `FirebaseUser.displayName` in production code is in `navigation/task/TaskNavGraph.kt`: the task details route builds the `User` it passes to `TaskDetailsViewModel` as `User(uid = firebaseUser.uid, name = firebaseUser.displayName.orEmpty(), email = firebaseUser.email.orEmpty())` instead of loading the stored one.

- `UNKNOWN_NAME = "Unknown"`: used when no name or surname can be read.
- `nameAndSurnameFromEmail(email): Pair<String, String>`: takes the part before `@`, drops everything from the first `+`, splits on `.` and `_`, and cleans each word: only letters, `-`, `'` and `’` are kept, each hyphen-separated part is lower-cased with its first letter in title case, a hyphen-separated part with no letter is dropped, and a word with no letter is dropped. The first word is the name; the remaining words joined with spaces are the surname. A missing value is `"Unknown"`. Examples: `sara.keller@epfl.ch` gives ("Sara", "Keller"); `jean-pierre_de.la42+x@a.b` gives ("Jean-Pierre", "De La"); `sara@a.b` gives ("Sara", "Unknown"); an empty email gives ("Unknown", "Unknown").
- `User.withNamesFromEmail(): User`: returns a copy where `name` and `surname` are replaced by the generated values only when the current value is blank or equal to `"Unknown"`. A value already set, for example one saved from the profile screen, is kept. It reads `this.email`, so the email must be set first.

`withNamesFromEmail` is called by `AuthRepositoryFirebase` (see [[Authentication]]): when it creates the `User` document of a new account, and when a guest account is linked to an email or Google credential (the document is rewritten with the new email, then `withNamesFromEmail()`). A guest's document is created with an empty email, so its name and surname are both "Unknown" until the user edits them or upgrades the account.

The avatar initials are computed from `User.name` and `User.surname` by `initials(user)` in the shared `Avatar` component (see [[Shared components]] and [[Profile screen]]).

## Repository interfaces

`UsersRepository`:

| Method | Contract |
|---|---|
| `fun getNewUid(): String` | Returns a new unique id. |
| `suspend fun getAllUsers(): List<User>` | Returns every user. |
| `suspend fun getUser(uId): User` | Returns the user. Throws `NoSuchElementException` if it does not exist. |
| `suspend fun getListUsers(uIds): List<User>` | Returns the users for the given ids in one call, in the order of `uIds`. Throws `NoSuchElementException` if one is missing. |
| `suspend fun addUser(user)` | Adds a user. Throws `IllegalArgumentException` if a user with the same `uid` exists. |
| `suspend fun editUser(uId, newValue)` | Replaces a user. Throws `IllegalArgumentException` if `newValue.uid != uId`, `NoSuchElementException` if it does not exist. |
| `suspend fun deleteUser(uId)` | Deletes a user. Throws `NoSuchElementException` if it does not exist. |

The KDoc of `getUser`, `addUser`, `editUser` and `deleteUser` states that implementations backed by a remote storage may throw other exceptions when the storage cannot be reached or holds invalid data. The order of the result of `getListUsers` is not stated in the interface; both implementations return the users in the order of `uIds`. The repository exposes no flow and no listener: every read is a one-shot call.

## Implementations

### `UsersRepositoryFirebase(db: FirebaseFirestore)`

- Collection: `users` (`USER_COLLECTION_PATH`). One document per user; the document id is the `uid`, which is not stored as a field.
- Fields written by `toFirestoreData`: `name`, `surname`, `email`, `joinedEvents`, `tasksAssigned`, `profilePictureUrl` (the same names as the `User` properties).
- Reading (`documentToUser`): a missing `name`, `surname` or `email` becomes `""`; a missing list, or a value that is not a list, becomes empty; a list element that is not a `String` throws `IllegalStateException` ("User '<id>' has invalid <field>."); `profilePictureUrl` may be `null`. `documentToUser` first throws `IllegalStateException` ("User '<id>' does not exist.") if the snapshot does not exist. The `User` constructor rules then apply.
- `getNewUid()`: the id of a new empty document reference in `users`.
- `getAllUsers()`: one `get()` on the collection.
- `getUser(uId)`: one `get()` on the document; `NoSuchElementException("User '<uId>' does not exist.")` if absent.
- `getListUsers(uIds)`: returns an empty list for an empty input. Otherwise it removes duplicate ids, splits them into chunks of 30 (`FIRESTORE_IN_QUERY_LIMIT`), runs one `whereIn(FieldPath.documentId(), chunk)` query per chunk one after the other, and maps the result back to the original `uIds` order (duplicates in the input are returned twice). A missing id throws `NoSuchElementException`.
- `addUser`, `editUser`, `deleteUser`: each runs in a Firestore transaction that first reads the document to check that it exists (or does not, for `addUser`), then calls `set`, `update` (with all six fields) or `delete`.
- There is no snapshot listener and no local cache code in this class.

### `UsersRepositoryLocal(initialUsers: List<User> = emptyList())`

An in-memory list. The constructor throws `IllegalArgumentException` if two initial users share a `uid`. `getNewUid()` returns a random UUID. `getListUsers` calls `getUser` for each id. The other methods follow the interface contract with the same exception types. Nothing is persisted.

There is no separate fake implementation in production code; `UsersRepositoryLocal` is the one used by `DataRepositoryLocal`.

## Providers / dependency injection

- `UsersRepositoryProvider` (object): `repository` returns the value that was assigned to it, or else a lazily built `UsersRepositoryFirebase(Firebase.firestore)`. Assigning a repository never builds the Firebase one. The override is `@Volatile`. `reset()` goes back to the Firestore repository.
- `DataRepositoryFirebase` takes `usersRepository = UsersRepositoryProvider.repository` by default, and `DataRepositoryLocal` takes `UsersRepositoryLocal()` by default. ViewModels get the repository as `dataRepository.usersRepository` (see [[Data repository]]).
- `AuthRepositoryFirebase` also takes `UsersRepositoryProvider.repository` by default.
- `TaskRepositoryFirebase` and `EventRepositoryFirebase` each build their own `UsersRepositoryFirebase(db)` directly (`private val userRepo by lazy { ... }`), without going through the provider.

Users of `dataRepository.usersRepository` outside this area: the chat, chats overview, task details, my tasks, create task, announcement details, join event and create event ViewModels, and the `DataRepository` operations that keep users in sync with events and tasks. See [[Chat]], [[Tasks]], [[Announcements]], [[Events]].

## Files

- `app/src/main/java/com/android/festivar/model/user/User.kt`
- `app/src/main/java/com/android/festivar/model/user/NameFromEmail.kt`
- `app/src/main/java/com/android/festivar/model/user/UsersRepository.kt`
- `app/src/main/java/com/android/festivar/model/user/UsersRepositoryFirebase.kt`
- `app/src/main/java/com/android/festivar/model/user/UsersRepositoryLocal.kt`
- `app/src/main/java/com/android/festivar/model/user/UsersRepositoryProvider.kt`

## Related

- [[Profile screen]]
- [[Profile and users]]
- [[Authentication]]
- [[Data repository]]
- [[Shared components]]
