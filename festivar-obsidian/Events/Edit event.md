---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
tags: [festivar, events]
area: Events
---

<!-- Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com> -->
# Edit event

The edit event screen changes the title, dates and times, location and notes of an existing event. Only a member whose role has `Permission.CAN_EDIT_EVENT` (staff manager, admin, owner) can use it; anyone else is sent back as soon as the event is loaded.

## Behaviour

- Reached from the "Edit event" item of the top-bar menu on [[Event details]].
- On entry `fetchEvent(eventId)` loads the event.
  - While loading: a centred spinner, no save bar.
  - If the load fails: the error "Unable to load the event." with the shared `RetryButton` 8dp under the message (tag `RetryButtonTestTags.BUTTON`) that calls `fetchEvent` again.
  - If the current user is not a member or their role lacks `CAN_EDIT_EVENT`: `canEditEvent` becomes false and the screen calls `onBack()`.
  - Otherwise the form is filled from the event: name = `title`, range = the local dates and times of `startDate` and `endDate`, location text (`query`) = `location?.name` or empty, `selectedPlace` = `location`, notes = `description`, image URL = `imageUrl` (or `null` when empty). The start and end zones are taken from the stored date-times.
- The form shows the shared fields of [[Event form and image handling]]. Past days can be picked (`allowPast = true`) and "Ends in the past" is never shown, so an event that has ended can still be saved. "Ends before it starts" still applies.
- The image area is the one of [[Create event]], except that a removed or replaced image stays in storage, because the stored event still points to it.
- The "Save changes" button is enabled when the form is valid, differs from the loaded event (`hasChanges`), and nothing is loading, saving or already saved (`canSave`). While saving it shows a spinner, every field and the image area (picking, replacing and deleting the image) are disabled, and back does nothing. After a failed save the error is shown and everything is enabled again.
- Tapping "Save changes":
  1. The latest stored event is read again (15 second timeout). If the user can no longer edit it, nothing is written, `canEditEvent` becomes false and the screen leaves.
  2. The form values (`title`, `description`, `startDate`, `endDate`, `location`, `imageUrl`) are copied onto that latest event, so members, roles, tasks, announcements and chats changed meanwhile are kept, and it is saved with `eventsRepository.editEvent` (15 second timeout).
  3. On success the form is reloaded from the saved event (`load(eventToSave)`), `savedEventId` is set and the screen calls `onSaved`.
  4. On a failure or timeout the event is read back. If the stored event has the same six form values as the edited one, the save counts as a success. Otherwise "Unable to save the event changes." is shown above the button.
- Location: the saved `location` is `selectedPlace`. The stored place is seeded into the location search when the event is loaded, discarded or saved, so it stays while its name is the text (spaces at the ends do not count) and comes back when the name is typed again. Any other text gives `location = null`. The field lists the places found for the text, as on the Create event screen.
- Leaving (top-bar arrow or system back) goes through [[Form back handling]]. While saving nothing happens, with no dialog. Without changes (`hasChanges` is false) the screen leaves at once. With changes, the dialog "Discard event edits?" / "What you typed will be lost." with "Discard" and "Keep editing". Whenever the screen leaves this way, `discardChanges()` runs first: it deletes from storage the images uploaded for the form that are not the stored one, and restores the form to the loaded event.

## Screen

File `ui/event/edit/EditEventScreen.kt`.

- `EditEventScreen(eventId, viewModel, onBack, onSaved, modifier)`: collects `uiState`; `LaunchedEffect(eventId)` fetches the event; other effects call `onSaved` on `savedEventId != null` and `onBack` when `canEditEvent` is false. `EditEventContent` is drawn inside `FormBackHandling`, given `isSaving`, the `eventDiscard` dialog with the title "Discard event edits?" and `hasChanges`, and an `onBack` that calls `discardChanges()` and then the screen's `onBack`; its `requestBack` is the back arrow of the content.
- `EditEventContent(state, actions: EditEventActions, modifier, locationSuggestions: LocationSearchState = Idle, launchPicker)`: `locationSuggestions` are the places shown under the location field; stateless `Scaffold` tagged `editEventScreen` with the shared `EventFormTopBar` (title "Edit event", back arrow), `EventFormSaveBar` as bottom bar (only when an event is loaded), and a body that is the form (`EventFormImage`, then `EventFields`), the spinner or the fetch error. It also draws the `EventFormDeleteImageDialog`.
- `EditEventActions`: `onBack`, `onRetry`, `onNameChange`, `onRangeChange`, `onLocationChange`, `onLocationSelect`, `onLocationFocusLost`, `onNotesChange`, `onSave`, `onDeleteImageClick`, `onCancelDeleteImage`, `onConfirmDeleteImage`. `EditEventScreen` passes the ViewModel's `locationSuggestions` and wires `onLocationSelect` to `selectLocation` and `onLocationFocusLost` to `onLocationFocusLost`.
- Shared components: the form layout, image area and dialog of [[Event form and image handling]], `EventFields`, [[Form back handling]] (it draws the discard dialog).
- Test tags: `EventFormTestTags`, shared with [[Create event]]; `EditEventScreenTestTags` for `SCREEN`, `LOADING` and `FETCH_ERROR`.

## ViewModel

`EditEventViewModel` in `ui/event/edit/EditEventViewModel.kt`, a subclass of `EventFormViewModel<EditEventUIState>`.

Constructor: `dataRepository: DataRepository`, `userId: String`, `saveTimeoutMs: Long = 15_000` (must be positive), `ioDispatcher: CoroutineDispatcher = IO`. It uses `dataRepository.eventsRepository` and `dataRepository.imageStorage`. `userId` is the uid of the signed-in user. The [[Signed-in gate]] closes the screen on sign-out, so it stays the same for the life of the ViewModel; the role is still read again at each save.

`EditEventUIState`:

| Field | Meaning |
|---|---|
| `event: Event?` | The loaded event, `null` before loading. |
| `name`, `query`, `notes`, `range` | The draft values (`query` is the location text). |
| `selectedPlace` | The place saved as the event `location`; `null` when the text names none. |
| `nameEdited` | The name was typed in, so the empty-name error may show. |
| `isLoading` | The event is being fetched. |
| `isSaving` | The save is running. |
| `savedEventId: String?` | Set after a successful save; the screen then leaves. |
| `canEditEvent` | False when the user is not a member or cannot edit. True until the event is loaded. |
| `errorFetchMsg: Int?` | String resource of the load error. |
| `zone`, `endZone` | Zones of the start and end date-times, from the loaded event. |
| `errorMsg: Int?` | String resource of the save error. |
| `imageUrl: String?`, `showDeleteImageConfirmation` | Image state. |

Computed: `hasImage`, `startDateTime`, `endDateTime`, `nameError`, `endDateError` (past allowed), `isValid`, `hasChanges` (name, range, location text without its end spaces, `selectedPlace`, notes or image URL differ from the event), `canSave`. `toEvent()` copies the draft onto the loaded event. `load(event)` (internal) fills the form from an event and resets every transient flag.

Functions (besides those inherited):

- `uiState: StateFlow<EditEventUIState>`.
- `fetchEvent(eventId)`: does nothing if an event is already loaded, a save is running or a load job is active. A blank id sets the fetch error, unless an event is already loaded (the nav graph already rejects blank ids with `requireEventId`). Otherwise loads with `eventsRepository.getEvent`, then `load(event)` or `canEditEvent = false`. Any exception other than cancellation sets `errorFetchMsg = R.string.edit_event_error_fetch_failed`.
- `discardChanges()`: deletes from storage the images uploaded for the form except the stored one, and restores the form to the loaded event.
- `saveChanges()`: the save described above. On cancellation `isSaving` is reset and the exception rethrown.
- Private `canEdit(event)`: `userId in event.roles && event.canAct(userId, Permission.CAN_EDIT_EVENT)`.

## Model

- `Event` and `Location` (see [[Events model]]). Fields written by this feature: `title`, `description`, `startDate`, `endDate`, `location`, `imageUrl`.
- `EventsRepository.getEvent(eventId)`: throws `NoSuchElementException` when the event does not exist.
- `EventsRepository.editEvent(eventId, newValue)`: the Firestore implementation updates the document `events/{eventId}` in a transaction with the full field map; it throws `NoSuchElementException` when the document is missing.
- Permission: `Permission.CAN_EDIT_EVENT`, see [[Event roles]].

## Navigation

- Route: `"EditEvent/{eventId}"` (`AppScreens.editEvent(eventId)`), one string argument `eventId`, which must not be blank (`requireEventId`).
- `EditEventNavigator(navController, eventId)`: both `onBack` and `onSaved` call `popBackStack(AppScreens.eventDetails(eventId), inclusive = false)`. The details screen reloads on resume, so the saved values are shown.
- The ViewModel is created with `userId = firebaseUser.uid`.

## Files

- `app/src/main/java/com/android/festivar/ui/event/edit/EditEventScreen.kt`
- `app/src/main/java/com/android/festivar/ui/event/edit/EditEventViewModel.kt`
- `app/src/main/java/com/android/festivar/ui/event/EventFields.kt`
- `app/src/main/java/com/android/festivar/ui/event/EventFormHelpers.kt`
- `app/src/main/java/com/android/festivar/ui/event/EventImageHandler.kt`
- `app/src/main/java/com/android/festivar/navigation/event/EditEventNavigator.kt`
- `app/src/main/java/com/android/festivar/navigation/event/EventNavGraph.kt`
- `app/src/main/res/values/strings_edit_event.xml`

## Related

- [[Events]]
- [[Event form and image handling]], [[Create event]], [[Event details]]
- [[Event roles]], [[Events model]]
- [[Form back handling]], [[Shared components]], [[Data repository]]
