---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
tags: [festivar, data-repository]
area: Data repository
---
# Data repository

`DataRepository` is the single object through which the ViewModels reach the stored data (the two AR ViewModels, `ArViewModel` and `ArEntryViewModel`, do not receive it). It is an interface that holds the feature repositories (authentication, tasks, events, users, chats, image storage) as properties, and it implements, as default methods, the operations that must change several repositories together, such as creating an event or joining a task. There are two implementations, `DataRepositoryFirebase` for the app and `DataRepositoryLocal` for in-memory use. One instance is created in the root composable `FestivAR` and passed down through the navigation graphs into each ViewModel constructor.

## What it holds

| Property | Type | Used for |
|---|---|---|
| `authRepository` | `AuthRepository` | Current user, sign-in, sign-up, sign-out. See [[Authentication]]. |
| `tasksRepository` | `TasksRepository` | Stored `Task`s. See [[Tasks]]. |
| `eventsRepository` | `EventsRepository` | Stored `Event`s. Announcements are part of the event model (`model/event/announcement`), so there is no separate announcements repository. See [[Events]], [[Announcements]]. |
| `usersRepository` | `UsersRepository` | Stored `User`s. See [[Profile and users]]. |
| `chatRepository` | `ChatRepository?` | Stored chats. Nullable: the chat operations throw `IllegalStateException` when it is null, and `createEvent` / `deleteEvent` skip the chat part. See [[Chat]]. |
| `imageStorage` | `ImageStorage` | Uploaded images: chat images (sub-folder `"chat"`, `ChatViewModel`), profile pictures (`"pfp"`, `ProfileViewModel`) and event images (`"events"`, `EventImageHandler`, built by `CreateEventViewModel` and `EditEventViewModel`). |

Not part of `DataRepository`: the audio storage for voice notes (`AudioStorageFirebase`, given to the task graph through `VoiceNoteServices`, see [[Voice notes and audio]]) and the location search (`LocationRepositoryProvider`, see [[Map and AR]]), which the create and edit event and task ViewModels take as a constructor parameter, with the provider's repository as default.

ViewModels use the properties for reads and for writes that touch one repository (for example `dataRepository.eventsRepository`), and the methods of `DataRepository` itself for writes that span several. The methods are described in [[Cross-repository operations]].

## Implementations

### `DataRepositoryFirebase`

The implementation used by the app. All constructor parameters have defaults:

| Parameter | Default |
|---|---|
| `authRepository` | `AuthRepositoryFirebase()` |
| `tasksRepository` | `TasksRepositoryProvider.repository` |
| `eventsRepository` | `EventsRepositoryProvider.repository` |
| `usersRepository` | `UsersRepositoryProvider.repository` |
| `chatRepository` | `ChatRepositoryProvider.repository` |
| `imageStorage` | `null` |

- The class itself contains no Firebase call except for the image storage. The Firestore-backed repositories come from the per-feature providers.
- `imageStorage` is a property with a getter: it returns the instance passed to the constructor, or, when none was passed, `ImageStorageFirebase(Firebase.storage.reference)`. In that case a new `ImageStorageFirebase` is built on every read of the property, and `Firebase.storage` is only touched when the property is read.
- The class KDoc lists the constructor parameters but does not mention `chatRepository`.

### `DataRepositoryLocal`

Keeps its data in memory. Its KDoc says it is meant for tests and previews.

| Parameter | Default |
|---|---|
| `authRepository` | none, must be given |
| `tasksRepository` | `TasksRepositoryLocal()` |
| `eventsRepository` | `EventsRepositoryLocal()` |
| `usersRepository` | `UsersRepositoryLocal()` |
| `chatRepository` | `ChatRepositoryLocal()` |
| `imageStorage` | `ImageStorageLocal()` |

All local repositories start empty. `app/src/main` contains no in-memory `AuthRepository`, which is why `authRepository` has no default. Nothing in `app/src/main` constructs a `DataRepositoryLocal`.

Both implementations only supply the properties. The cross-repository methods are default methods of the interface, so they behave the same with both.

## How it is provided to ViewModels

1. `FestivAR` (in `MainActivity.kt`) has the parameter `dataRepository: DataRepository = remember { DataRepositoryFirebase() }`. `MainActivity` calls `FestivAR()` without arguments, so the app uses one `DataRepositoryFirebase` for the lifetime of the composition.
2. `FestivAR` passes it to the six feature graphs: `authGraph`, `eventGraph`, `taskGraph`, `announcementGraph`, `chatGraph`, `profileGraph`.
3. Each destination creates its ViewModel with `viewModel { SomeViewModel(..., dataRepository) }`. Every ViewModel in `ui/` except `ArViewModel` (no constructor parameter) and `ArEntryViewModel` (takes an `ArSupport`) takes `dataRepository: DataRepository` as a constructor parameter, without a default value, and reads the repositories it needs from it (for example `private val eventsRepository: EventsRepository = dataRepository.eventsRepository`).
4. `RequireSignedIn` also receives it and uses `dataRepository.authRepository` for the sign-in gate (see [[App startup]]).

No ViewModel or screen imports a repository implementation or a provider for these repositories. There is no dependency injection framework.

### `DataRepositoryProvider`

`DataRepositoryProvider` is an `object` with the same shape as the per-feature providers: a lazy `DataRepositoryFirebase()`, a `@Volatile` `override`, a `repository` property whose getter returns `override ?: firebaseRepository`, and `reset()`. **Nothing in `app/src/main` reads it.** `FestivAR` creates its own `DataRepositoryFirebase()` instead, so assigning `DataRepositoryProvider.repository` has no effect on the running app.

### The old per-feature providers still exist

These `object`s are still in `app/src/main` next to `DataRepository`:

| Provider | Default repository | Read in `app/src/main` by |
|---|---|---|
| `EventsRepositoryProvider` | `EventRepositoryFirebase(Firebase.firestore)` | default argument of `DataRepositoryFirebase` |
| `TasksRepositoryProvider` | `TaskRepositoryFirebase(Firebase.firestore)` | default argument of `DataRepositoryFirebase` |
| `UsersRepositoryProvider` | `UsersRepositoryFirebase(Firebase.firestore)` | default arguments of `DataRepositoryFirebase` and of `AuthRepositoryFirebase` |
| `ChatRepositoryProvider` | `ChatRepositoryFirebase(Firebase.firestore)` | default argument of `DataRepositoryFirebase` |
| `LocationRepositoryProvider` | `NominatimLocationRepository(OkHttpClient())` | `ui/components/map/LocationSearch.kt` and `FormLocationSearch.kt`, and the default `locationRepository` argument of `CreateEventViewModel`, `EditEventViewModel`, `CreateTaskViewModel` and `EditTaskViewModel` (not through `DataRepository`) |

Each one builds its default repository lazily, holds a `@Volatile` `override`, and offers `repository` (get and set) and `reset()`. There is no provider for `AuthRepository` or `ImageStorage`.

Because `DataRepositoryFirebase` reads the providers in its default arguments, the provider values are captured when the `DataRepositoryFirebase` is constructed. A provider that is assigned afterwards does not change an existing `DataRepositoryFirebase`.

`AuthRepositoryFirebase` takes its own `usersRepository` from `UsersRepositoryProvider.repository`. With the defaults this is the same instance as `DataRepositoryFirebase.usersRepository`; when `DataRepositoryFirebase` is built with an explicit `usersRepository` but the default `authRepository`, the two differ.

## How it can be replaced (production side)

The production code offers these seams, without any test-only code in `app/src/main`:

- `FestivAR(dataRepository = ...)`: the whole app UI runs on the given `DataRepository`. `startDestinationOverride`, `credentialManager` and `voiceNoteServices` are replaceable in the same way.
- ViewModel constructors: each takes a `DataRepository`, so a ViewModel can be built directly with a `DataRepositoryLocal` or any other implementation.
- `DataRepositoryLocal(authRepository, ...)`: each repository can be replaced individually; its KDoc gives the example of a repository that fails on purpose to exercise the rollback.
- `DataRepositoryFirebase(...)`: each repository can also be passed explicitly.
- The per-feature providers: assigning `XRepositoryProvider.repository` before a `DataRepositoryFirebase()` is created makes that instance use the assigned repository, and never builds the Firestore one; `reset()` undoes it.
- `DataRepositoryProvider.repository` can be assigned, but, as said above, the app does not read it.

## Offline and caching behaviour

- `DataRepository` and its two implementations contain no cache and no offline logic. Each cross-repository operation reads the current data from the repositories at the start and writes back to them.
- `app/src/main` contains no Firestore settings call (no `firestoreSettings`, no explicit persistence or cache configuration) and no read with an explicit `Source`. Whatever offline behaviour the app has for Firestore data is therefore the default of the Firebase SDK; it is not configured or handled in this layer.
- `DataRepositoryLocal` holds everything in memory and loses it when the object is discarded.
- The multi-step writes are not atomic and have no offline handling of their own: see the limits in [[Cross-repository operations]].

## Files

- `app/src/main/java/com/android/festivar/model/datarepository/DataRepository.kt`
- `app/src/main/java/com/android/festivar/model/datarepository/DataRepositoryFirebase.kt`
- `app/src/main/java/com/android/festivar/model/datarepository/DataRepositoryLocal.kt`
- `app/src/main/java/com/android/festivar/model/datarepository/DataRepositoryProvider.kt`
- `app/src/main/java/com/android/festivar/model/images/ImageStorage.kt` (`ImageStorage`, `ImageStorageLocal`)
- `app/src/main/java/com/android/festivar/model/images/ImageStorageFirebase.kt`
- `app/src/main/java/com/android/festivar/MainActivity.kt`
- `app/src/main/java/com/android/festivar/model/event/EventsRepositoryProvider.kt`
- `app/src/main/java/com/android/festivar/model/task/TasksRepositoryProvider.kt`
- `app/src/main/java/com/android/festivar/model/user/UsersRepositoryProvider.kt`
- `app/src/main/java/com/android/festivar/model/chat/ChatRepositoryProvider.kt`
- `app/src/main/java/com/android/festivar/model/map/LocationRepositoryProvider.kt`
- `app/src/main/java/com/android/festivar/model/authentication/AuthRepositoryFirebase.kt`

## Related

- [[Cross-repository operations]]
- [[Navigation and app shell]]
- [[Authentication]]
- [[Events]]
- [[Announcements]]
- [[Tasks]]
- [[Chat]]
- [[Profile and users]]
- [[Voice notes and audio]]
- [[Map and AR]]
