---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
tags: [festivar, events]
area: Events
---

<!-- Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com> -->
# Event form and image handling

The create and edit event screens share one set of form fields, their layout (top bar, save bar, scrolling column, image area), their test tags, one abstract ViewModel, a few validation helpers and one image handler. This note describes that shared code. It is not a screen on its own: users meet it through [[Create event]] and [[Edit event]].

## Behaviour

Form fields, in order, as drawn by `EventFields`:

1. Event name: a single-line text field labelled "Event name". When the field has been edited and is blank, the error "Give the event a name" (`FieldError.EMPTY_EVENT_NAME`) is shown under it.
2. Dates and times: the shared `FestivarDatesAndTimes` component, which edits one `DateTimeRange` (start date, start time, end date, end time). The error under the times comes from `endDateError(...)`:
   - "Ends before it starts" (`FieldError.END_BEFORE_START`) when the end is not strictly after the start;
   - "Ends in the past" (`FieldError.OUTDATED`) when the end is before now, only if the past is not allowed (create form).
   A missing start time counts as `START_OF_DAY` (00:00) and a missing end time as `END_OF_DAY` (23:59). No error is computed while the end date is missing.
3. Location: a `LocationSearchField` labelled "Location". `EventFields` takes the places found (`locationSuggestions`), a selection callback (`onLocationSelect`) and a focus-lost callback (`onLocationFocusLost`); the create and edit screens pass them from `LocationFormViewModel`, so the field lists the places found for the text and a text that names no picked place is cleared on focus loss.
4. Notes: a multi-line text field labelled "Notes for the team, optional", limited to `LONG_TEXT_MAX_LENGTH` (500) characters, with a character counter.

A form is valid (`isEventFormValid`) when the event is loaded (always true for create), the name is not blank, both the start and end date-times can be computed (so both dates are set), and neither the name error nor the times error is present.

Editing any of the four fields clears the save error message of the form (`clearError`).

Image handling (`EventImageHandler`):

- Picking an image (`updateImage`): ignored while the form is saving. The form is put in `isSaving = true`, the picked `Uri` is copied on the IO dispatcher into a temporary file `temp-event-image-*.<ext>` in the cache directory (the extension comes from the MIME type, `jpg` when unknown).
  - If the file is larger than 10 MB (`isProfilePictureTooLarge`, shared with the profile feature), the temporary file is deleted and the form shows `R.string.profile_picture_too_large`: "Profile pictures must be 10 MB or smaller.".
  - Otherwise the file is uploaded with `imageStorage.upload(storedImage, "events")`, within `uploadTimeoutMs` when the handler has one (a longer upload is handled like a failed one, and the Firebase upload is cancelled too if the file is still being sent), and the returned URL becomes `imageUrl` in the form state with `isSaving = false`.
  - On the create form, the previously set image (if any, and different from the new URL) is then deleted from storage. If that deletion fails, the failure is only logged: the new image stays and no error shows.
  - On the edit form (`defersImageDeletion` is true for `EditEventUIState`), the previous image is not deleted from storage, because the stored event still points to it.
  - If the upload fails, the form state gets `imageUrl = null`, `isSaving = false` and the image error of the form (`imageSaveErrorResId`: "Unable to add the image." on the create form, the save error of the form on the edit form). If reading the picked file fails, only `isSaving = false` and the error are set.
  - The temporary file is always deleted at the end, in a `NonCancellable` block.
- Deleting the image: `requestDeleteImage` opens the confirmation (`showDeleteImageConfirmation = true`) only if the form has an image. `cancelDeleteImage` closes it. `confirmDeleteImage` sets `imageUrl = null`, closes the dialog and, on the create form only, deletes the file from storage in a `NonCancellable` IO coroutine (a failure is only logged).

## Screen

File `ui/event/EventFields.kt`.

- `EventFields(name, nameError, range, timesError, location, notes, allowPast, enabled = true, onNameChange, onRangeChange, onLocationChange, onNotesChange, locationSuggestions = LocationSearchState.Idle, onLocationSelect = {}, onLocationFocusLost = {})`: stateless column of the four fields. `allowPast` is forwarded to the dates picker so the edit screen can pick days that are over. `enabled` disables every field.
- Shared components used: `FestivarFieldWithError`, `FestivarTextField`, `FieldError`, `LONG_TEXT_MAX_LENGTH` (`ui/components/forms`); `FestivarDatesAndTimes`, `DatesAndTimesFieldTags`, `DateTimeRange` (`ui/components/datetime`); `LocationSearchField`, `LocationSearchState`, `LocationSearchTags` (`ui/components/map`).

File `ui/event/EventForm.kt`.

- `EventFormTestTags`: the test tags of the event forms, the same on both screens: top bar, fields and their errors, places listed under the location, image area, delete-image and discard dialogs, button, spinner and save error. Each screen keeps only its own tags (`CreateEventScreenTestTags.SCREEN`; `EditEventScreenTestTags.SCREEN`, `LOADING`, `FETCH_ERROR`).
- `EventFormLabels(title, back, submit)`: the texts that differ between the two forms.
- `eventDiscard(title, needsConfirmation)`: the `FormDiscard` of the event forms for [[Form back handling]], with the given title and the discard tags of `EventFormTestTags`. Both screens pass it to `FormBackHandling`.
- `EventFormTopBar(labels, onBack)`, `EventFormSaveBar(labels, canSubmit, isSaving, errorMsg, onSubmit)` (the error line above the button, which shows a spinner while saving) and `EventFormColumn(padding, content)` (the scrolling column of the fields). They hold only the event tags and the look of the event button; the bars themselves are the shared `FormTopBar`, `FormSaveBar` and `formColumn` of [[Form components]].

File `ui/event/EventImage.kt`.

- `EventFormImage(imageUrl, isSaving, onPickImage, onDeleteImage)`: the image area at the top of a form, `ImageViewer` when there is an image, else the `ImagePlaceholderPicker` that adds one.
- `ImagePlaceholderPicker(modifier, icon: IconsType, text, enabled, onEditImageClick)`: the dashed card; `IconsType` is `CAM`, `WARNING` or `LOAD` (a spinner, while the image loads).
- `ImageViewer(url, modifier, isSaving, onEditImageClick, onDeleteImageClick)`: a `GlideImage` in a clickable card, described as "Image of the event", plus the delete `IconButton`.
- `EventFormDeleteImageDialog(onConfirm, onDismiss)`: the confirmation before the image is deleted.
- `rememberEventImagePicker(viewModel, launchPhotoPicker)`: the photo picker, whose image goes to `viewModel.updateImage`; tests pass `launchPhotoPicker` instead.

## ViewModel

File `ui/event/EventFormHelpers.kt`.

`abstract class EventFormViewModel<S>(initialState: S, locationRepository: LocationRepository) : LocationFormViewModel(locationRepository)` holds the form state in a private `MutableStateFlow<S>`, exposed to subclasses as `formState: StateFlow<S>` and `currentState`, and changed by subclasses through the protected `updateState(change)`. Subclasses provide `imageHandler: EventImageHandler`, `imageSaveErrorResId` and the state reducers `clearError`, `updateNameState`, `updateRangeState`, `updateLocationState(state, query, selectedPlace)`, `updateNotesState`.

`LocationFormViewModel` (`ui/components/map`) owns the `FormLocationSearch` of the location field and gives `locationSuggestions`, `updateLocation(text)`, `selectLocation(place)`, `onLocationFocusLost()` and the protected `seedLocation(place)`. Its `setLocation(query, selectedPlace)` is implemented here with `updateLocationState`, then `clearError`. The event ViewModels search `LocationRepositoryProvider.repository` (Nominatim) by default.

Public functions:

- `updateName(newName)`, `updateRange(range)`, `updateNotes(newNotes)`: apply the matching reducer, then `clearError`. The location is changed through `LocationFormViewModel`.
- `requestDeleteImage()`, `cancelDeleteImage()`, `confirmDeleteImage()`: forward to the image handler with the current state and `viewModelScope`.
- `updateImage(uri, contentResolver, cacheDir)`: forwards to `imageHandler.updateImage` with `imageSaveErrorResId`.
- `deleteTemporaryImageForTesting(file)` and `setImageUrlForTesting(url)` are `internal` hooks for tests.

Top-level helpers in the same file:

- `validateEventName(name, edited)`: `FieldError.EMPTY_EVENT_NAME` if edited and blank, else `null`.
- `isEventFormValid(isLoaded, name, startDateTime, endDateTime, nameError, endDateError)`: the validity rule above.
- `checkStoredEventOnSaveFailed(eventId, eventsRepository, saveTimeoutMs, logTag, error)`: after a failed or timed-out save, reads the event back with `getEvent` under `withTimeout(saveTimeoutMs)`. Returns the stored event, or `null` when the read times out or fails. Cancellation is rethrown. Used by the create ViewModel, by the edit ViewModel in its private `onSaveFailed`, and by `EventLocationViewModel`.

File `ui/event/EventImageHandler.kt`.

`class EventImageHandler(imageStorage: ImageStorage, ioDispatcher: CoroutineDispatcher, uploadTimeoutMs: Long? = null)` (the create form passes 60 s, the edit form none) works on any state `S : EventImageState<S>` and knows neither screen. Public functions: `requestDeleteImage`, `cancelDeleteImage`, `confirmDeleteImage`, `deleteTemporaryImage(file)`, `updateImage(...)`.

File `ui/event/EventImageState.kt`.

`interface EventImageState<S>`: what the handler reads (`imageUrl`, `hasImage`, `isSaving`, `errorMsg`, `showDeleteImageConfirmation`, `defersImageDeletion`) and `withImageFields(imageUrl, isSaving, errorMsg, showDeleteImageConfirmation)`, which returns the state with those fields changed. `CreateEventUIState` and `EditEventUIState` implement it.

## Model

- `ImageStorage.upload(storedImage: StoredImage, subFolder: String): String` is called with the sub-folder `"events"` and returns the image URL stored in `Event.imageUrl`. `ImageStorage.delete(imageUrl)` removes a file; deleting a missing file does not throw. Both throw `IOException` when storage cannot be reached or refuses.
- `StoredImage(file)` wraps the temporary file.

## Files

- `app/src/main/java/com/android/festivar/ui/event/EventFields.kt`
- `app/src/main/java/com/android/festivar/ui/event/EventForm.kt`
- `app/src/main/java/com/android/festivar/ui/event/EventFormHelpers.kt`
- `app/src/main/java/com/android/festivar/ui/event/EventImage.kt`
- `app/src/main/java/com/android/festivar/ui/event/EventImageHandler.kt`
- `app/src/main/java/com/android/festivar/ui/event/EventImageState.kt`

## Related

- [[Events]]
- [[Create event]], [[Edit event]]
- [[Form back handling]]
- [[Events model]]
- [[Shared components]], [[Map and AR]], [[Profile and users]]
