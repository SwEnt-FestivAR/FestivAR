---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
tags: [festivar, events]
area: Events
---
# Events model

The data layer of the Events area: the immutable `Event` data class with its invariants, the join code, the `EventsRepository` interface, its Firestore and in-memory implementations, and the provider that hands out the repository. Roles and permissions are detailed in [[Event roles]]. The `Announcement` class and the announcement screens belong to [[Announcements]]; only the event-side storage of announcements is described here.

## Data classes

### `Event` (`model/event/Event.kt`)

| Field | Type | Default | Meaning |
|---|---|---|---|
| `eventId` | `String` | required | Unique id. |
| `ownerId` | `String` | required | Uid of the user who owns the event. |
| `title` | `String` | required | Name of the event. |
| `description` | `String` | `""` | Free text. |
| `members` | `List<User>` | `listOf(User(ownerId))` | Everyone who joined, visitors included. |
| `roles` | `Map<String, Role>` | owner → `Role.OWNER`, every other member → `DEFAULT_ROLE` | Role of each member by uid. |
| `startDate`, `endDate` | `ZonedDateTime` | required | Start and end. |
| `location` | `Location?` | `null` | Name and coordinates, or none. |
| `tasks` | `List<Task>` | empty | Tasks of the event. |
| `closed` | `Boolean` | `false` | Whether the event was closed. |
| `announcements` | `List<Announcement>` | empty | Announcements of the event. |
| `chatIds` | `List<String>` | `listOf(eventId)` | Ids of the event's chats. The default chat has the event's id. |
| `imageUrl` | `String` | `""` | URL of the event image, empty when none. |

Constants: `MAX_ANNOUNCEMENTS_PER_EVENT = 100`, `DEFAULT_ROLE = Role.VISITOR`.

Invariants, checked in `init` with `require` (each violation throws `IllegalArgumentException`):

- `eventId`, `ownerId` and `title` are not blank;
- `chatIds` contains no blank and no duplicate id;
- task ids are unique; member uids are unique; announcement ids are unique;
- the owner is a member;
- the keys of `roles` are exactly the member uids;
- the owner has `Role.OWNER` and nobody else has it;
- at most `MAX_ANNOUNCEMENTS_PER_EVENT` announcements;
- `endDate` is strictly after `startDate`.

An `Event` is immutable. Every change returns a new `Event` that goes through `init` again:

- `close()`: copy with `closed = true`.
- `isPast(at)`: `closed || !endDate.isAfter(at)`. An event ending exactly at `at` is past.
- `addChatId(chatId)` (blank or duplicate refused), `removeChatId(chatId)` (must be linked).
- `addMember(user)`: adds the user with `DEFAULT_ROLE`; refuses an existing member.
- `removeMember(userId)`: removes the member and their role; refuses a non-member and the owner.
- `addTask(task)`: refuses a duplicate id and a task whose `eventId` differs. `removeTask(taskId)`: refuses an unknown id.
- `addAnnouncement`, `editAnnouncement`, `removeAnnouncement`, `announcementOrNull`: delegate to the internal list helpers `withAnnouncement`, `withEditedAnnouncement`, `withoutAnnouncement`, `announcementOrNull`, which the Firestore repository also uses.
- `roleOf`, `canAct`, `setRole`, `kickMember`, `transferOwnership`: see [[Event roles]].

### Join code (`model/event/JoinCode.kt`)

- `JOIN_CODE_LENGTH = 6`.
- `joinCodeOf(event)`: the letters and digits of `eventId`, the first six, uppercased. Two events can share a code. An id with fewer than six letters and digits gives a shorter code that the join form cannot match.

### Other classes used

- `Location(name, position: GeoPosition)` from `model/map`; the name must not be blank. `toMap()` stores it as `name` and `position`.
- `User`, `Task`, `Announcement`, `Role`, `Permission`: see [[Profile and users]], [[Tasks]], [[Announcements]], [[Event roles]].

## Repository interfaces

`EventsRepository` (`model/event/EventsRepository.kt`). Implementations backed by remote storage may also throw other exceptions when the storage cannot be reached or holds invalid data.

| Method | Contract |
|---|---|
| `getNewUid(): String` | A new unique event id. |
| `suspend getAllEvents(): List<Event>` | Every event. |
| `suspend getEvent(eventId): Event` | The event; `NoSuchElementException` if not found; `IllegalStateException` if it lists a task or a member that does not exist. |
| `suspend getEventsForUser(userId): List<Event>` | The events whose members contain the user. A stored event that cannot be read, or that lists a task or a member that does not exist, is left out, not thrown; `NotCachedException` offline if the list was never loaded. |
| `suspend getEventsByJoinCode(code): List<Event>` | The events whose join code is `code` (uppercase letters and digits). Possibly empty or several. A stored event that cannot be read is left out, not thrown. |
| `suspend addEvent(event)` | Adds the event; `IllegalArgumentException` if the id already exists. |
| `suspend editEvent(eventId, newValue)` | Replaces the event; `IllegalArgumentException` if `newValue.eventId != eventId`; `NoSuchElementException` if not found. |
| `suspend deleteEvent(eventId)` | Deletes the event; `NoSuchElementException` if not found. |
| `suspend addAnnouncement(eventId, announcement)` | `IllegalArgumentException` on a duplicate announcement id or when the event already has 100; `NoSuchElementException` if the event is not found. |
| `suspend editAnnouncement(eventId, announcement)` | Replaces the announcement with the same id; `IllegalArgumentException` if it is not in the event; `NoSuchElementException` if the event is not found. |
| `suspend setAnnouncementPinned(eventId, announcementId, pinned): Announcement` | Changes only the pinned state and returns the updated announcement; same exceptions as `editAnnouncement`. |
| `suspend deleteAnnouncement(eventId, announcementId)` | `IllegalArgumentException` if the announcement is not in the event; `NoSuchElementException` if the event is not found. |

The repository only stores events. Keeping users, tasks and chats consistent with an event (creating, joining, deleting, kicking) is done by `DataRepository`, see [[Data repository]].

## Implementations

### `EventRepositoryFirebase(db: FirebaseFirestore)` (`model/event/EventRepositoryFirebase.kt`)

Collection: `events`, one document per event, document id = `eventId`.

Fields written by `toFirestoreData`:

| Field | Value |
|---|---|
| `eventId` | `event.eventId` |
| `chatIds` | list of strings |
| `ownerId` | string |
| `title`, `description` | strings |
| `members` | list of member uids |
| `roles` | map uid → `Role.name` |
| `startDate`, `endDate` | `ZonedDateTime.toString()` |
| `location` | `Location.toMap()` or `null` |
| `tasks` | list of task ids |
| `closed` | boolean |
| `joinCode` | `joinCodeOf(event)`, stored so a join is one query |
| `announcements` | list of `Announcement.toMap()` |
| `imageUrl` | string |

Because `joinCode` is stored on each document, a change to `joinCodeOf` or `JOIN_CODE_LENGTH` makes the stored codes stale and needs a backfill (stated in the code).

Reading (`documentToEvent`):

- `ownerId` and `title` are required; a missing one throws `IllegalArgumentException`.
- `eventId` falls back to the document id.
- `chatIds`: the stored list (an entry that is not a string throws `IllegalArgumentException`); if the field is absent or is not a list, a single id from the older `chatId` field, else the document id.
- `tasks`: each stored id is loaded with `TaskRepositoryFirebase(db).getTask(taskId)`; an absent field reads as no task, and an entry that is not a string throws `IllegalArgumentException`.
- `members`: each stored uid is loaded with `UsersRepositoryFirebase(db).getUser(userId)`; if the field is absent, only the owner is loaded. An entry that is not a string throws `IllegalArgumentException`.
- `roles`: `readRoles` reads the stored map (absent or null reads as empty; a non-map value, a non-string entry or an unknown role name throws `IllegalArgumentException`), then `repairRoles` adapts it to the members. `repairRoles` is marked TEMPORARY in the code, for events written before roles existed or by an older app version.
- `startDate`, `endDate`: `ZonedDateTime.parse`.
- `location`: `readStoredLocation(...)`; a value stored as a plain string (older format) reads as `null`.
- `closed` defaults to `false`, `description` and `imageUrl` to `""`.
- `announcements`: `readAnnouncements`: an absent field reads as empty; any other non-list value or an invalid entry throws `IllegalArgumentException`, so a transaction never overwrites data it could not read.

Each event read therefore costs one extra read per member and per task.

Methods:

- `getNewUid()`: `UUID.randomUUID().toString()`.
- `getAllEvents()`: reads the whole collection.
- `getEvent(eventId)`: reads the document; `NoSuchElementException` if it does not exist. A task, member or owner it lists that has no document is rethrown by `readStored` as `IllegalStateException`, so `NoSuchElementException` only ever means the event itself is missing (Event details leaves the screen on it).
- `getEventsForUser(userId)`: `whereArrayContains("members", userId)`, read with `getOrThrowIfNotCached`; a document that fails to convert (including an `IllegalStateException` from `readStored`) is logged and skipped; `CancellationException`, `FirebaseFirestoreException` and `NotCachedException` (the storage cannot be reached) are rethrown.
- `getEventsByJoinCode(code)`: `whereEqualTo("joinCode", code)`; a document that fails to convert is logged and skipped; `CancellationException` is rethrown.
- `addEvent`, `editEvent`, `deleteEvent`: each in a Firestore transaction that first checks whether the document exists. `addEvent` uses `set`, `editEvent` uses `update` with the full field map, `deleteEvent` uses `delete`. `editEvent` checks `eventId == newValue.eventId` with `require` before the transaction.
- `addAnnouncement`, `editAnnouncement`, `deleteAnnouncement`: through `updateAnnouncements`, one transaction that reads the `announcements` field, applies the list helper and updates only that field, so two concurrent changes cannot overwrite each other. `setAnnouncementPinned` does the same and returns the updated announcement.

The implementation uses one-shot reads (`get().await()`) and transactions only. It registers no snapshot listener and has no local cache of its own.

### `EventsRepositoryLocal(initialEvents: List<Event> = emptyList())` (`model/event/EventsRepositoryLocal.kt`)

An in-memory `MutableList<Event>`. The constructor requires unique event ids. It follows the interface contract: `getEvent`, `editEvent` and `deleteEvent` throw `NoSuchElementException` for an unknown id, `addEvent` and `editEvent` throw `IllegalArgumentException` as documented. `getEventsByJoinCode` filters with `joinCodeOf(it) == code`. The announcement methods read the event, apply the matching `Event` function and store the result with `editEvent`. It is the default `eventsRepository` of `DataRepositoryLocal`.

## Providers / dependency injection

- `EventsRepositoryProvider` (`model/event/EventsRepositoryProvider.kt`): an `object` with a mutable `repository` property. The getter returns the override if one was set, otherwise a lazily built `EventRepositoryFirebase(Firebase.firestore)`. Setting `repository` (for example to an in-memory one in a test) never builds the Firebase one. `reset()` removes the override. The override field is `@Volatile`.
- `DataRepositoryFirebase` takes `EventsRepositoryProvider.repository` as its default `eventsRepository`.
- ViewModels do not use the provider. Each one receives a `DataRepository` in its constructor from `eventGraph(navController, dataRepository)` and reads `dataRepository.eventsRepository`. `eventGraph` is called from `MainActivity`.

## Files

- `app/src/main/java/com/android/festivar/model/event/Event.kt`
- `app/src/main/java/com/android/festivar/model/event/JoinCode.kt`
- `app/src/main/java/com/android/festivar/model/event/EventsRepository.kt`
- `app/src/main/java/com/android/festivar/model/event/EventRepositoryFirebase.kt`
- `app/src/main/java/com/android/festivar/model/event/EventsRepositoryLocal.kt`
- `app/src/main/java/com/android/festivar/model/event/EventsRepositoryProvider.kt`
- `app/src/main/java/com/android/festivar/model/event/EventPermissionHandler.kt`
- `app/src/main/java/com/android/festivar/model/event/role/Role.kt`
- `app/src/main/java/com/android/festivar/model/event/role/Permission.kt`

## Related

- [[Events]]
- [[Event roles]], [[Events overview]], [[Create event]], [[Edit event]], [[Join event]], [[Event details]]
- [[Data repository]], [[Announcements]], [[Tasks]], [[Chat]], [[Profile and users]], [[Map and AR]]
