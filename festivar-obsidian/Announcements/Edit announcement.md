---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
tags: [festivar, announcements]
area: Announcements
---
# Edit announcement

The form that changes the title, the description and the priority of an existing announcement. A member of the event can edit it if their role has `CAN_EDIT_ANNOUNCEMENT` (staff manager, admin, owner), or if they are its author and their role has `CAN_EDIT_OWN_ANNOUNCEMENT` (team lead and above). Links and the pin cannot be changed here.

## Behaviour

1. The screen opens from the edit button of [[Announcement details]], which is shown only to users who can edit.
2. The top bar reads "Edit announcement". While the announcement loads, a spinner is shown under the top bar.
3. If the load fails (network or missing event), "Unable to load the announcement." is shown in the centre with a "Retry" button. If the event is read and no longer holds the announcement (it was deleted), that is not a failure to retry: a Toast "This announcement no longer exists." is shown and the screen leaves (`onBack`), once, even across a rotation. The deleted state is final: a later `load()` does nothing and reads nothing.
4. If the load finds that the user is not a member or cannot edit the announcement, the screen leaves (`onBack`) without showing the form.
5. Once loaded, the form (see [[Announcement form]]) is filled with the stored title, description and priority. The button reads "Save changes". If the stored description is blank (the model allows it), the error "Write the announcement" is shown from the start, because the form requires a description.
6. "Save changes" is enabled when the user can edit, the title and the description are not blank and, once trimmed, within their limits (a stored text over its limit keeps Save disabled until it is shortened), the form differs from the stored announcement (trimmed title, trimmed description or priority), and no save is running or done. Field errors and limits are those of the shared form: "Give the announcement a title", "Write the announcement", title 80 characters, description 500 characters.
7. Tapping "Save changes":
   - the inputs lock and the button shows a spinner (content description "Saving");
   - the event is read again. The edit is applied to the latest stored copy of the announcement, not to the copy loaded when the screen opened, so a pin or a link changed in the meantime is kept;
   - if the user can no longer edit it, nothing is written and the screen leaves;
   - otherwise the title, the description and the priority are replaced and `updatedAt` becomes the current time. If the device's clock is behind the stored `updatedAt`, the stored time is kept;
   - on success the screen leaves (`onSaved`) back to the details, which reload on resume.
8. If the save fails or takes longer than 15 seconds, the announcement is read back (also limited to 15 seconds). If the stored copy holds the edit, the save counts as done and the screen leaves. Otherwise "Unable to save your changes." is shown above the button and the user can try again. If the announcement was deleted before the save, or between the read and the write (found when it is read back), nothing is stored and it is the deleted case of point 3: the Toast, then the screen leaves, with no save error and no discard dialog. An exception while reading the event (even a `NoSuchElementException`) is a plain failure, not a deletion.
9. Going back with unsaved changes opens the discard dialog "Discard your changes?" / "Your edits to this announcement will be lost." with "Discard" and "Keep editing". Without changes, back leaves at once. During a save, back does nothing.

Because `updatedAt` changes on save, an edited announcement moves to the top of its day (or to today's section) in the [[Announcement feed]].

There is no offline handling in this code beyond the timeout above.

## Screen

File `ui/announcement/edit/EditAnnouncementScreen.kt`.

- `EditAnnouncementScreen(viewModel, onBack, onSaved, modifier)`: collects `viewModel.uiState`; calls `viewModel.load()` in a `LaunchedEffect(Unit)`; calls the latest `onSaved` (`rememberUpdatedState`) when `state.isSaved`; calls `onBack()` when `state.canEdit` is false; when `state.isDeleted` becomes true and `deletedReported` is still false, sets it, shows `Toast.makeText(context, R.string.edit_announcement_deleted, Toast.LENGTH_LONG)` and calls `onBack()` directly (not the back handling, so no discard dialog), once; wraps the content in `AnnouncementFormBackHandling` with `dialogTitle = R.string.edit_announcement_discard_title` and `dialogMessage = R.string.edit_announcement_discard_message`; wires `AnnouncementFormActions` to `viewModel::updateTitle`, `updateContent`, `updatePriority` and `save`.
- `EditAnnouncementContent(state, actions, onRetry, modifier)`: stateless. Inside a `Box` tagged `SCREEN` it shows one of:
  - `AnnouncementFormContent` when `state.announcement != null && state.canEdit`, with `canSubmit = state.canSave`, the labels `editAnnouncementLabels` ("Edit announcement", "Save changes", "Saving") and the tags `editAnnouncementTags`;
  - the private `NoForm` (the form's top bar over centred content) with `LoadError` (the message and a `RetryButton`) when `errorMsg != null && !isLoading`;
  - `NoForm` with a `CircularProgressIndicator` otherwise, which also covers the first frames before `load()` runs.

Shared components used (see [[Shared components]]): `RetryButton`, plus those of [[Announcement form]].

Test tags: `EditAnnouncementScreenTestTags` (`SCREEN`, `BACK_BUTTON`, `TITLE`, `TITLE_FIELD`, `TITLE_ERROR`, `DESCRIPTION_FIELD`, `DESCRIPTION_ERROR`, `PRIORITY_LABEL`, `SAVE_ERROR`, `SAVE_BUTTON`, `SAVING_INDICATOR`, `DISCARD_DIALOG`, `KEEP_EDITING_BUTTON`, `DISCARD_BUTTON`, `LOADING`, `LOAD_ERROR`, `priorityChip(priority)`).

The state held in composables is the `askToDiscard` flag of `AnnouncementFormBackHandling` and the `deletedReported` flag of `EditAnnouncementScreen` (`rememberSaveable`, so a rotation while the screen leaves shows no second Toast and calls no second `onBack`).

## ViewModel

`EditAnnouncementViewModel(eventId, announcementId, userId, dataRepository, clock, saveTimeoutMs)` in `ui/announcement/edit/EditAnnouncementViewModel.kt`. It implements `AnnouncementFormEditor`.

- `eventId`, `announcementId`: must not be blank (`init` throws `IllegalArgumentException`).
- `userId: String`: the uid of the signed-in user. The [[Signed-in gate]] closes the screen on sign-out, so it stays the same for the life of the ViewModel; the role is still read again at load and at each save.
- `dataRepository: DataRepository`: only `eventsRepository` (`EventsRepository`) is used.
- `clock: Clock`: gives the time of the edit, `Clock.systemDefaultZone()` by default.
- `saveTimeoutMs: Long`: `ANNOUNCEMENT_SAVE_TIMEOUT_MS` (15 000 ms) by default.

`EditAnnouncementUiState`:

| Field | Default | Meaning |
|---|---|---|
| `announcement` | `null` | The announcement as stored, or `null` until loaded, and again `null` once found deleted. After a successful save, the saved version. |
| `form` | `AnnouncementFormState()` | What the user edits. |
| `canEdit` | `true` | Whether the user is a member who can edit the announcement. `true` until the load says otherwise; set to `false` when a save finds the user can no longer edit. |
| `isLoading` | `false` | True while a load runs. |
| `isSaving` | `false` | True while a save runs. |
| `isSaved` | `false` | True once the edit is stored; the form is then final. |
| `isDeleted` | `false` | True once a load or a save found that the event no longer holds the announcement; final. The screen then shows the Toast and leaves. |
| `errorMsg` | `null` | `R.string.edit_announcement_error_load_failed` or `R.string.edit_announcement_error_save_failed`. |

Computed: `hasChanges` (`announcement != null && !form.matches(announcement)`), `needsDiscardConfirmation` (`hasChanges && !isSaved`), `canSave` (`canEdit && form.isValid && hasChanges && !isSaving && !isSaved`), `isEditable` (`!isSaving && !isSaved`).

Functions:
- `load()`: returns if a load is active, an announcement is already loaded or `isDeleted`, so unsaved edits are never wiped. Sets `isLoading = true`, `errorMsg = null`, then launches in `viewModelScope`: `eventsRepository.getEvent(eventId)`, `event.announcementOrNull(announcementId)` (missing sets the deleted state and returns), then stores the announcement, the form built by the private `Announcement.toForm()` (which sets `contentEdited = true` when the stored content is blank), and `canEdit`. Any exception other than cancellation is logged and sets `errorMsg = R.string.edit_announcement_error_load_failed`. After a failed load it can be called again.
- `applyEdit(change)`: ignores the change when no announcement is loaded, during a save, after a save, or when `canEdit` is false. `updateTitle`, `updateContent` and `updatePriority` come from `AnnouncementFormEditor`.
- `save()`: returns if `!canSave`. Takes a snapshot of the form, sets `isSaving = true`, `errorMsg = null`, launches in `viewModelScope` and calls the private `editOrStoredCopy(form)`. The result decides the state: a non-null announcement gives `isSaved = true`; `null` with `canEdit == false` or `isDeleted` only resets `isSaving`; `null` otherwise sets the save error. A `CancellationException` resets `isSaving` and is rethrown.
- `editOrStoredCopy` (private): runs `editLatest(form)` inside `withTimeout(saveTimeoutMs)`. On a timeout or any other exception it calls `storedCopy`.
- `editLatest` (private): reads the event, finds the latest stored announcement, checks `canEdit(event, latest)` (if false: `canEdit = false`, returns `null`, nothing written). A missing latest announcement sets the deleted state and returns `null`, nothing written. Computes `at` = now, or `latest.updatedAt` when now is before it. Applies `editTitle(form.trimmedTitle, at)`, `editContent(form.trimmedContent, at)`, `editPriority(form.priority, at)` and calls `eventsRepository.editAnnouncement(eventId, edited)`.
- `storedCopy` (private): inside `withTimeout(saveTimeoutMs)`, reads the event and returns the stored announcement only if `form.matches(it)`. If the event is read and no longer holds the announcement, sets the deleted state and returns `null`. A timeout or failure returns `null`.
- `canEdit(event, announcement)` (private): `userId in event.roles && event.canEditAnnouncement(userId, announcement)`.

The deleted state is set by the private `markDeleted()`: `announcement = null`, `isDeleted = true`, `isLoading = false`, `errorMsg = null`; `canEdit`, `form` and `isSaved` stay. With no announcement, `hasChanges`, `needsDiscardConfirmation` and `canSave` are false and `applyEdit` ignores edits.

State is exposed as `uiState: StateFlow<EditAnnouncementUiState>`.

## Model

- `EventsRepository.getEvent(eventId)`: the announcement, the roles, and the read-back after a failed save.
- `EventsRepository.editAnnouncement(eventId, announcement)`: replaces the stored announcement with the same id. Throws `IllegalArgumentException` if the event has none with that id, `NoSuchElementException` if the event does not exist.
- `Announcement.editTitle`, `editContent`, `editPriority`: each returns a copy with the new value and `updatedAt = at`, and throws if `at` is before the current `updatedAt` (avoided by the clock rule above). `editTitle` and `editContent` also refuse a new text over its limit (see [[Announcements model]]).
- `Event.canEditAnnouncement(userId, announcement)` from `EventPermissionHandler.kt`.
- See [[Announcements model]] for the storage.

## Navigation

- Route: `EditAnnouncement/{eventId}/{announcementId}` (`AppScreens.editAnnouncement(eventId, announcementId)`), two required string arguments checked by `requireAnnouncementArguments` (missing or blank throws `IllegalArgumentException`).
- Reached from [[Announcement details]] (`AnnouncementDetailsNavigator.onEdit`, with `launchSingleTop`).
- Wrapped in `RequireSignedIn` (see [[Authentication]]). The ViewModel is created with `viewModel { ... }`, scoped to the back stack entry.
- `EditAnnouncementNavigator(navController, backStackEntry)`: `onBack` and `onSaved` are the same action: pop the back stack only if the edit screen is the current entry. Both return to the details.

## Files

- `app/src/main/java/com/android/festivar/ui/announcement/edit/EditAnnouncementScreen.kt`
- `app/src/main/java/com/android/festivar/ui/announcement/edit/EditAnnouncementViewModel.kt`
- `app/src/main/java/com/android/festivar/ui/announcement/AnnouncementForm.kt`
- `app/src/main/java/com/android/festivar/ui/announcement/AnnouncementFormUi.kt`
- `app/src/main/java/com/android/festivar/navigation/announcement/EditAnnouncementNavigator.kt`
- `app/src/main/java/com/android/festivar/navigation/announcement/AnnouncementNavGraph.kt`
- `app/src/main/res/values/strings_edit_announcement.xml`
- `app/src/main/res/values-fr/strings_edit_announcement.xml` (French)

## Related

- [[Announcement form]]
- [[Announcement details]]
- [[Create announcement]]
- [[Announcements model]]
- [[Announcements]]
