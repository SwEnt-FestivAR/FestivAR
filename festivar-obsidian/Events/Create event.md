---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
tags: [festivar, events]
area: Events
---

<!-- Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com> -->
# Create event

The create event screen is a form that creates a new event with the signed-in user as its owner and only member. Any signed-in user with a regular account can use it. A user with an anonymous account cannot: the screen leaves immediately for them, and the save refuses anonymous accounts again.

## Behaviour

- Reached from the "Create" button of [[Events overview]] (empty state or floating menu).
- If `canCreateEvent` is false (anonymous account), a `LaunchedEffect` calls `onBack()` as soon as the screen is composed.
- The form shows, from top to bottom: the image area, then the shared fields described in [[Event form and image handling]] (name, dates and times, location, notes). The dates picker does not allow past days (`allowPast = false`), and an end before now gives "Ends in the past".
- Image:
  - Without an image, a dashed card with a camera icon and "Add an image". Tapping it opens the system picker (`ActivityResultContracts.GetContent()` with `"image/*"`). It is disabled while saving.
  - With an image, a preview card (not taller than its width). Tapping the preview opens the picker again to replace the image. Both the preview and the delete button are disabled while saving. A round delete button in the bottom-right corner opens the dialog "Delete image?" / "Are you sure you want to delete this image?" with the buttons "Delete image" and "Cancel".
  - While the image itself loads the card shows a spinner with "Loading…"; if it fails to load it shows a warning icon with "Image failed to load".
  - The image is uploaded as soon as it is picked, before the event exists. Upload rules and the 10 MB limit are in [[Event form and image handling]]. The upload has a 60 second limit (`IMAGE_UPLOAD_TIMEOUT_MS`). A read failure, an upload failure or the limit shows "Unable to add the image." under the form (`create_event_error_image_failed`), and the form can be used again. A failed deletion of the image that was replaced is only logged: the new image stays and no error shows.
- The "Create event" button at the bottom is enabled when the form is valid, no save is running and no event was created yet (`canCreate`). While saving, the button shows a spinner and every field is disabled.
- Tapping "Create event":
  1. An event id is taken from `eventsRepository.getNewUid()` the first time and reused on a retry (`pendingEventId`), so a retry never creates a second event.
  2. Within a 15 second timeout (`SAVE_TIMEOUT_MS`), the ViewModel checks that a user is signed in and not anonymous, reads the creator's stored `User` with `usersRepository.getUser(userId)`, builds the `Event` and calls `dataRepository.createEvent(newEvent)`.
  3. On success `createdEventId` is set and the screen calls `onCreated` with that id, which opens the details of the new event (see [[Event details]]) and drops the form from the back stack.
  4. On a failure or timeout, the ViewModel reads the event back (`checkStoredEventOnSaveFailed`). If the event is stored after all, the save counts as a success. Otherwise the error "Unable to create the event." is shown above the button and the form stays as it was.
- The event that is created has: `title` = the name and `description` = the notes, both trimmed of the spaces around them (the form keeps what was typed), `members` = the creator only, `ownerId` = the creator, the start and end date-times in the device zone, `imageUrl` = the uploaded URL or `""`, and `location` = `selectedPlace`, the place chosen for the location text (`null` when none is chosen, so a typed text alone is not stored). The location field lists the places found for the text; picking one sets `selectedPlace`, and a text that names no picked place is cleared when the field loses the focus.
- Leaving (top-bar back arrow or system back) goes through [[Form back handling]]:
  - While the event is being saved (`isSavingEvent`), or after it was created: nothing happens, with no dialog.
  - If nothing was entered (empty name, default range, empty location and notes, no image) and no image is uploading: the screen leaves at once.
  - Otherwise, or while an image is uploading, also on an otherwise empty form, the dialog "Discard this event?" with the message "What you typed will be lost." and the buttons "Discard" and "Keep editing". "Discard" leaves and deletes the uploaded image from storage; "Keep editing" closes the dialog. Leaving during an upload cancels it: the ViewModel is cleared, which cancels the coroutine, and `ImageStorageFirebase.upload` then cancels the Firebase `UploadTask` (the 60 second limit cancels it the same way).
  - Whenever the screen leaves this way, `discardUploadedImage()` runs first; it deletes the image only when one was uploaded and no event was created.
- If the ViewModel is cleared while an image is uploaded and no event was created, `onCleared` deletes that image from storage in a detached `NonCancellable` coroutine.

## Screen

File `ui/event/create/CreateEventScreen.kt`.

- `CreateEventScreen(modifier, viewModel, onBack, onCreated: (eventId: String) -> Unit, launchPhotoPicker: ((String) -> Unit)? = null)`: collects `uiState`; two `LaunchedEffect`s call `onCreated` with `createdEventId` once it is not null, and `onBack` when `canCreateEvent` is false. It creates the photo picker launcher (or uses `launchPhotoPicker` when given, for tests), then draws `CreateEventContent` inside `FormBackHandling` and the `EventFormDeleteImageDialog`. `FormBackHandling` gets `isSaving` (true while saving and once `createdEventId` is set), the `eventDiscard` dialog with the title "Discard this event?" and `needsDiscardConfirmation`, and an `onBack` that calls `discardUploadedImage()` and then the screen's `onBack`; its `requestBack` is the back arrow of the content.
- `CreateEventContent(state, actions: CreateEventActions, modifier, locationSuggestions: LocationSearchState = Idle, launchPicker)`: `locationSuggestions` are the places shown under the location field; stateless `Scaffold` tagged `createEventScreen` with the shared `EventFormTopBar` (title "Create event", back arrow), `EventFormSaveBar` as bottom bar, and an `EventFormColumn` with `EventFormImage` followed by `EventFields`.
- `CreateEventActions`: `onBack`, `onNameChange`, `onRangeChange`, `onLocationChange`, `onLocationSelect`, `onLocationFocusLost`, `onNotesChange`, `onCreate`, `onDeleteImageClick`. `CreateEventScreen` passes the ViewModel's `locationSuggestions` and wires `onLocationSelect` to `selectLocation` and `onLocationFocusLost` to `onLocationFocusLost`.
- Shared components: the form layout, image area and dialog of [[Event form and image handling]], [[Form back handling]] (it draws the discard dialog, with the `eventDiscard` texts and the tags of `EventFormTestTags`), and those used by `EventFields`.
- Test tags: `EventFormTestTags`, shared with [[Edit event]]; `CreateEventScreenTestTags.SCREEN` for the screen itself.

## ViewModel

`CreateEventViewModel` in `ui/event/create/CreateEventViewModel.kt`, a subclass of `EventFormViewModel<CreateEventUIState>`.

Constructor: `dataRepository: DataRepository`, `userId: String = ""`, `saveTimeoutMs: Long = 15_000`, `imageUploadTimeoutMs: Long = 60_000`, `ioDispatcher: CoroutineDispatcher = IO`, `isAnonymous: () -> Boolean = { false }`. It uses `dataRepository.eventsRepository`, `dataRepository.usersRepository`, `dataRepository.imageStorage` and `dataRepository.createEvent`.

`CreateEventUIState`:

| Field | Meaning |
|---|---|
| `name`, `query`, `notes` | Text of the fields (`query` is the location text). Default `""`. |
| `selectedPlace` | The place chosen for `query`, saved as the event `location`; `null` when none is chosen. |
| `nameEdited` | The name was typed in at least once, so the empty-name error may show. |
| `range: DateTimeRange` | Dates and times. Default empty. |
| `isSaving` | A save or an image upload is running. `isSavingEvent` tells the two apart. |
| `createdEventId: String?` | Set once the event is saved; the screen then leaves. |
| `showDeleteImageConfirmation` | The delete-image dialog is open. |
| `canCreateEvent` | `!isAnonymous()` at construction. |
| `zone: ZoneId` | `ZoneId.systemDefault()`, used for both date-times. |
| `errorMsg: Int?` | String resource of the error under the form: `create_event_error_save_failed` or `create_event_error_image_failed`. |
| `imageUrl: String?` | URL of the uploaded image. |

Computed: `hasImage`, `startDateTime`, `endDateTime`, `nameError`, `endDateError` (past not allowed), `isValid`, `canCreate`. `toEvent(eventId, owner)` builds the `Event` and requires a valid form.

Functions (besides those inherited, see [[Event form and image handling]]):

- `uiState: StateFlow<CreateEventUIState>`.
- `isSavingEvent`: true while the event is being written.
- `needsDiscardConfirmation`: true when nothing is created, no event is being written, and the form has changes or an image is uploading.
- `discardUploadedImage()`: when no event was created and the image URL is not blank, launches the deletion of the image on `ioDispatcher` and logs a failure.
- `createEvent()`: the save described above, in `viewModelScope` with `withTimeout`. `TimeoutCancellationException` and other exceptions go to `onSaveFailed`; other cancellations are rethrown.
- `onCleared()`: the fallback image cleanup.

## Model

- `Event` (see [[Events model]]): built with `members = listOf(owner)`, so by the defaults of `Event` the owner gets `Role.OWNER` and `chatIds = listOf(eventId)`.
- `User` from `UsersRepository.getUser(userId)`: the stored profile of the creator, see [[Profile and users]].
- `DataRepository.createEvent(event)`: stores the event with `eventsRepository.addEvent`, creates one chat per `chatIds` entry when a chat repository is configured, and adds the event to `User.joinedEvents` of each member, undoing earlier writes if one fails. It throws `IllegalArgumentException` (event already exists or has tasks, member already joined), `NoSuchElementException` (member missing) or `DataInconsistencyException`. See [[Data repository]].
- `EventsRepository.getNewUid()` gives a random UUID; `getEvent` is used for the read-back after a failure.
- Image: `ImageStorage` sub-folder `"events"`.

## Navigation

- Route: `AppScreens.CreateEvent.name`, no arguments.
- `CreateEventNavigator(navController, backStackEntry)` holds the guard. `onBack` and `onCreated` are passed to the screen as they are; each runs only if this destination is still the current back stack entry (`navController.currentBackStackEntry == backStackEntry`), so a double trigger acts once. `onBack` is `popBackStack(AppScreens.EventsOverview.name, inclusive = false)`.
- `onCreated(eventId)` is `navigate(AppScreens.eventDetails(eventId))` with `popUpTo(AppScreens.EventsOverview.name)` (the overview stays, everything above it goes, also a second form opened by a double tap on "Create"), so back from the details returns to the overview, which refreshes on resume and lists the new event.

## Files

- `app/src/main/java/com/android/festivar/ui/event/create/CreateEventScreen.kt`
- `app/src/main/java/com/android/festivar/ui/event/create/CreateEventViewModel.kt`
- `app/src/main/java/com/android/festivar/ui/event/EventFields.kt`
- `app/src/main/java/com/android/festivar/ui/event/EventFormHelpers.kt`
- `app/src/main/java/com/android/festivar/ui/event/EventImageHandler.kt`
- `app/src/main/java/com/android/festivar/navigation/event/CreateEventNavigator.kt`
- `app/src/main/java/com/android/festivar/navigation/event/EventNavGraph.kt`
- `app/src/main/res/values/strings_create_event.xml`

## Related

- [[Events]]
- [[Event form and image handling]], [[Edit event]], [[Events overview]]
- [[Form back handling]]
- [[Events model]], [[Event roles]]
- [[Data repository]], [[Profile and users]], [[Shared components]]
