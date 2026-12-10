---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
tags: [festivar, announcements]
area: Announcements
---
# Announcements model

The data layer of the announcements. An announcement has no repository of its own: it is an element of the `announcements` list of an `Event`, and it is read and written through `EventsRepository` (see [[Events]]).

## Data classes

### `Announcement` (`model/event/announcement/Announcement.kt`)

An immutable data class. Every "change" returns a new `Announcement`.

| Field | Type | Default | Meaning |
|---|---|---|---|
| `announcementId` | `String` | none | Unique id of the announcement. |
| `title` | `String` | none | Title shown in the feed and the details. |
| `authorId` | `String` | none | Uid of the user who published it. |
| `content` | `String` | `""` | Body text. |
| `priority` | `AnnouncementPriority` | `INFO` | How urgent it is. |
| `updatedAt` | `ZonedDateTime` | none | Time of creation or of the last edit. |
| `links` | `List<String>` | `emptyList()` | Links attached to the announcement. |
| `pinned` | `Boolean` | `false` | Whether it is pinned to the top of the feed. |

Limits, top-level constants of `Announcement.kt`: `ANNOUNCEMENT_TITLE_MAX_LENGTH = 80` and `ANNOUNCEMENT_CONTENT_MAX_LENGTH = 500`. They are rules of `init` (below), so an announcement over a limit can never be built: not by the constructor, `copy`, `fromMap`, `editTitle` or `editContent`.

Rules checked in `init` (each throws `IllegalArgumentException`):
- `announcementId` is not blank ("The announcementId cannot be empty.").
- `title` is not blank ("The title cannot be empty.").
- `title` has at most 80 characters ("The title cannot exceed 80 characters."; a title of exactly 80 passes).
- `authorId` is not blank ("The authorId cannot be empty.").
- `content` has at most 500 characters ("The content cannot exceed 500 characters."; a content of exactly 500 passes).
- no link is blank ("A link cannot be empty.") and no link appears twice ("A link is duplicated.").

The model allows a blank `content`. Only the form requires one (see [[Announcement form]]).

Functions that return an edited copy. All except `togglePin` take the time of the edit `at`, set `updatedAt = at`, and throw `IllegalArgumentException` ("The modification cannot be before the previous one.") when `at` is strictly before the current `updatedAt`:
- `editTitle(newTitle, at)`: also throws if `newTitle` is blank, or over 80 characters (refused by `init`, since `copy` runs it).
- `editContent(newContent, at)`: also throws if `newContent` is over 500 characters (refused by `init`, since `copy` runs it).
- `editPriority(newPriority, at)`.
- `addLink(link, at)`: throws if `link` is blank or already present.
- `removeLink(link, at)`: throws if `link` is not present.
- `editLinks(newLinks, at)`: throws if a link is blank or duplicated.
- `togglePin()`: inverts `pinned` and does not change `updatedAt`.

In production code, `editTitle`, `editContent` and `editPriority` are called by the [[Edit announcement]] ViewModel. `addLink`, `removeLink`, `editLinks` and `togglePin` have no caller in production code (pinning goes through `EventsRepository.setAnnouncementPinned`).

Serialisation:
- `toMap(): Map<String, Any>` gives the map stored in the database, with keys `announcementId`, `title`, `authorId`, `content`, `priority` (the enum name), `updatedAt` (`ZonedDateTime.toString()`, ISO text), `links`, `pinned`.
- `Announcement.fromMap(map)` rebuilds it. `content`, `links` and `pinned` take their default when absent or null. `announcementId`, `title`, `authorId`, `priority` and `updatedAt` are required. A missing field, a wrong type, an unknown priority name or an unparsable date throws `IllegalArgumentException` ("Invalid announcement data: ..."). A value that breaks a rule of `init`, a title or a content over its limit included, throws the message of that rule.

### `AnnouncementPriority`

Enum with `INFO`, `WARNING`, `URGENT`.

### In `Event` (`model/event/Event.kt`)

- `Event.announcements: List<Announcement>`, default `emptyList()`.
- `MAX_ANNOUNCEMENTS_PER_EVENT = 100`.
- `Event.init` requires that no two announcements share an `announcementId` ("An announcement is duplicated.") and that there are at most 100 ("An event cannot have more than 100 announcements.").
- `addAnnouncement(announcement)`, `editAnnouncement(announcement)`, `removeAnnouncement(announcementId)` return a new `Event`. `announcementOrNull(announcementId)` finds one or returns `null`.
- The same four operations exist on the list alone as `internal` extensions (`withAnnouncement`, `withEditedAnnouncement`, `withoutAnnouncement`, `announcementOrNull`), used by `EventRepositoryFirebase`. `withAnnouncement` throws if the id is already used ("This announcement is already in the event.") or the list already has 100 items. `withEditedAnnouncement` and `withoutAnnouncement` throw "This announcement is not in the event." when the id is unknown. `withEditedAnnouncement` keeps the position in the list.

### Permissions (`model/event/role/Permission.kt`, `Role.kt`, `model/event/EventPermissionHandler.kt`)

| Permission | VISITOR | STAFF | TEAM_LEAD | STAFF_MANAGER | ADMIN | OWNER |
|---|---|---|---|---|---|---|
| `CAN_SEE_ANNOUNCEMENT` | yes | yes | yes | yes | yes | yes |
| `CAN_CREATE_ANNOUNCEMENT` | no | no | yes | yes | yes | yes |
| `CAN_EDIT_OWN_ANNOUNCEMENT` | no | no | yes | yes | yes | yes |
| `CAN_DELETE_OWN_ANNOUNCEMENT` | no | no | yes | yes | yes | yes |
| `CAN_EDIT_ANNOUNCEMENT` | no | no | no | yes | yes | yes |
| `CAN_DELETE_ANNOUNCEMENT` | no | no | no | yes | yes | yes |

- `Event.canAct(userId, permission)` tells whether the member's role has the permission. It throws `IllegalArgumentException` for a user who is not a member, so every ViewModel of this area first checks `userId in event.roles`.
- `Event.canEditAnnouncement(userId, announcement)`: true if the role has `CAN_EDIT_ANNOUNCEMENT`, or the user is the author and the role has `CAN_EDIT_OWN_ANNOUNCEMENT`. Pinning counts as editing. Throws if the announcement is not in the event or the user is not a member.
- `Event.canDeleteAnnouncement(userId, announcement)`: same with the two delete permissions.

## Repository interfaces

`EventsRepository` (`model/event/EventsRepository.kt`) holds the announcement methods. All except `getNewUid` are `suspend` and throw `NoSuchElementException` when the event does not exist, and a remote implementation may throw other exceptions when the storage cannot be reached or holds invalid data.

- `getNewUid(): String`: not `suspend`, takes no event and throws nothing. A new id, used as `announcementId` by [[Create announcement]].
- `getEvent(eventId): Event`: the event with its `announcements`. Every screen of the area reads announcements this way.
- `addAnnouncement(eventId, announcement)`: adds it. Throws `IllegalArgumentException` if the id is already used in the event or the event already has `MAX_ANNOUNCEMENTS_PER_EVENT` announcements.
- `editAnnouncement(eventId, announcement)`: replaces the announcement with the same id. Throws `IllegalArgumentException` if the event has none with that id.
- `setAnnouncementPinned(eventId, announcementId, pinned): Announcement`: sets only the pinned state and returns the updated announcement. Throws `IllegalArgumentException` if the announcement is not in the event.
- `deleteAnnouncement(eventId, announcementId)`: removes it. Throws `IllegalArgumentException` if the event has none with that id. No ViewModel calls it yet.

`UsersRepository.getUser(uId)` is also used, by [[Announcement details]] only, to read the author's `name` and `surname`. It throws `NoSuchElementException` when the user does not exist.

## Implementations

### `EventRepositoryFirebase` (Firestore)

- Announcements are stored in the event document: collection `events`, document id = `eventId`, field `announcements`, an array of maps written by `Announcement.toMap()` (`announcementId`, `title`, `authorId`, `content`, `priority`, `updatedAt`, `links`, `pinned`).
- `getEvent` reads the document and builds the announcements with `readAnnouncements`. A missing `announcements` field gives an empty list. A value that is not a list, an element that is not a map, or a map refused by `Announcement.fromMap` throws `IllegalArgumentException` ("Invalid announcement data for event <id>..."), so one bad announcement makes the whole event unreadable. An announcement stored with a title over 80 or a content over 500 characters (written before the limits, or by another client) is now such a bad announcement: `getEvent`, `getAllEvents` and `getEventsForUser` throw, `getEventsByJoinCode` skips the event, and `addAnnouncement`, `editAnnouncement`, `deleteAnnouncement` and `setAnnouncementPinned` fail in their transaction before writing. There is no lenient read.
- `addAnnouncement`, `editAnnouncement` and `deleteAnnouncement` go through `updateAnnouncements`: one Firestore transaction that reads the document, throws `NoSuchElementException` if it does not exist, applies the list change (`withAnnouncement`, `withEditedAnnouncement`, `withoutAnnouncement`) and updates only the `announcements` field. The transaction keeps two concurrent changes from overwriting each other.
- `setAnnouncementPinned` runs its own transaction: reads the list, copies the announcement with the new `pinned` value, updates the `announcements` field and returns the copy.
- The other reads (`getAllEvents`, `getEventsForUser`, `getEventsByJoinCode`) build each event with the same `documentToEvent`, so they read the announcements with `readAnnouncements` too. `addEvent` and `editEvent` write the whole document with `toFirestoreData`, which includes the `announcements` field (`event.announcements.map { it.toMap() }`).
- `getNewUid` returns `UUID.randomUUID().toString()`.
- There are no snapshot listeners: every read is a one-shot `get()`. The screens refresh by calling `getEvent` again.

### `EventsRepositoryLocal` (in memory)

Keeps the events in a `MutableList`. `addAnnouncement`, `editAnnouncement` and `deleteAnnouncement` read the event, apply `Event.addAnnouncement` / `editAnnouncement` / `removeAnnouncement` and store the result with `editEvent`. `setAnnouncementPinned` copies the announcement with the new `pinned` value, stores the event and returns the copy; it throws `IllegalArgumentException` ("This announcement is not in the event.") for an unknown id.

### Offline

The announcement code has no cache of its own and no offline branch. A failed read or write surfaces as the error string of the screen. The screens grey out every write while the app is offline: see [[Announcement feed]], [[Announcement details]] and [[Announcement form]].

## Providers / dependency injection

- The ViewModels of this area take a `DataRepository` and read `dataRepository.eventsRepository` (and `dataRepository.usersRepository` for the details). See [[Data repository]].
- `DataRepositoryFirebase` takes `EventsRepositoryProvider.repository` by default; `DataRepositoryLocal` takes a new `EventsRepositoryLocal()`.
- `EventsRepositoryProvider` (`model/event/EventsRepositoryProvider.kt`) lazily builds `EventRepositoryFirebase(Firebase.firestore)`. Its `repository` can be assigned (tests) and `reset()` goes back to Firestore.
- The ViewModels are created in `announcementGraph` with the `DataRepository` passed down from `MainActivity` (see [[Navigation and app shell]]).

## Files

- `app/src/main/java/com/android/festivar/model/event/announcement/Announcement.kt`
- `app/src/main/java/com/android/festivar/model/event/Event.kt` (announcement list and its rules)
- `app/src/main/java/com/android/festivar/model/event/EventPermissionHandler.kt` (`canEditAnnouncement`, `canDeleteAnnouncement`)
- `app/src/main/java/com/android/festivar/model/event/role/Permission.kt`, `Role.kt`
- `app/src/main/java/com/android/festivar/model/event/EventsRepository.kt`
- `app/src/main/java/com/android/festivar/model/event/EventRepositoryFirebase.kt`
- `app/src/main/java/com/android/festivar/model/event/EventsRepositoryLocal.kt`
- `app/src/main/java/com/android/festivar/model/event/EventsRepositoryProvider.kt`

## Related

- [[Announcements]]
- [[Announcement feed]], [[Announcement details]], [[Create announcement]], [[Edit announcement]], [[Announcement form]]
- [[Events]], [[Data repository]], [[Profile and users]]
