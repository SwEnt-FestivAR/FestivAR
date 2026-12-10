---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
tags: [festivar, announcements]
area: Announcements
---
# Create announcement

The form that publishes a new announcement in an event: a title, a description and a priority. Only a member of the event whose role has `CAN_CREATE_ANNOUNCEMENT` (team lead, staff manager, admin, owner) can publish. The signed-in user becomes the author.

## Behaviour

1. The screen opens from the "Add announcement" button of the [[Announcement feed]], which is shown only to users who may create.
2. The form (see [[Announcement form]]) starts empty with the priority "Info". The top bar reads "Create announcement" and the button reads "Publish".
3. When the screen opens, the ViewModel loads the event to check the user's role. If the user is not a member or their role cannot create announcements, the screen leaves (`onBack`). If this load fails, nothing changes and the form stays open.
4. "Publish" is enabled when the title and the description are both not blank and within their limits, no save is running, nothing was published yet and the user may create. Field errors: "Give the announcement a title" and "Write the announcement", each shown once its field was edited and is blank. Limits: title 80 characters, description 500 characters.
5. Tapping "Publish":
   - the inputs lock and the button shows a spinner (content description "Publishing");
   - the event is read again and the role checked again. If the role no longer allows it, nothing is saved and the screen leaves;
   - otherwise the announcement is added to the event with the trimmed title and description, the chosen priority, no links, not pinned, and `updatedAt` = the time of the first "Publish" tap;
   - on success the screen leaves (`onPublished`) back to the feed, which reloads on resume.
6. If the save fails or takes longer than 15 seconds, the ViewModel reads the event again (also limited to 15 seconds) to see whether the announcement was stored anyway:
   - if it is stored, the announcement counts as published and the screen leaves. If the form changed since that save, the stored announcement is first updated to the current form, keeping the stored author;
   - if it is not stored, or the check fails, "Unable to publish the announcement." is shown above the button and the user can tap "Publish" again. A retry reuses the same announcement id and the same time, so it cannot create a duplicate or move the announcement in the feed.
7. Going back with something typed (a non-empty title or description, or a priority other than "Info") opens the discard dialog "Discard this announcement?" / "What you typed will be lost." with "Discard" and "Keep editing". With nothing typed, back leaves at once. During a save, back does nothing.

An event can hold at most 100 announcements (`MAX_ANNOUNCEMENTS_PER_EVENT`). Adding one more is refused by the repository and ends as "Unable to publish the announcement." A title over 80 or a description over 500 characters cannot even be built (`Announcement.init`), and the form never offers one (`isValid`).

Offline, saving is greyed out and the typed text is kept: see [[Announcement form]].

## Screen

File `ui/announcement/create/CreateAnnouncementScreen.kt`.

- `CreateAnnouncementScreen(viewModel, onBack, onPublished, modifier)`: collects `viewModel.uiState`; calls the latest `onPublished` (`rememberUpdatedState`) from a `LaunchedEffect` when `state.isPublished`; calls `onBack()` from a `LaunchedEffect` when `state.canCreateAnnouncement` is false; wraps the content in `FormBackHandling` with `discard = announcementDiscard(R.string.create_announcement_discard_title, ...)`; wires `AnnouncementFormActions` to `viewModel::updateTitle`, `updateContent`, `updatePriority` and `publish`.
- `CreateAnnouncementContent(state, actions, modifier)`: stateless, draws `AnnouncementFormContent` with `form = state.form`, `isSaving`, `isEditable`, `canSubmit = state.canPublish`, `errorMsg`, the labels `createAnnouncementLabels` ("Create announcement", "Publish", "Publishing") and the tags `createAnnouncementTags`.

Layout and shared components: see [[Announcement form]].

Test tags: `CreateAnnouncementScreenTestTags` (`BACK_BUTTON`, `TITLE`, `TITLE_FIELD`, `TITLE_ERROR`, `DESCRIPTION_FIELD`, `DESCRIPTION_ERROR`, `PRIORITY_LABEL`, `SAVE_ERROR`, `PUBLISH_BUTTON`, `SAVING_INDICATOR`, `DISCARD_DIALOG`, `KEEP_EDITING_BUTTON`, `DISCARD_BUTTON`, `priorityChip(priority)`).

The only state held in composables is the `askToDiscard` flag of `FormBackHandling`.

## ViewModel

`CreateAnnouncementViewModel(eventId, userId, dataRepository, clock, saveTimeoutMs)` in `ui/announcement/create/CreateAnnouncementViewModel.kt`. It implements `AnnouncementFormEditor`.

- `eventId: String`: must not be blank (`init` throws `IllegalArgumentException`).
- `userId: String`: the uid of the signed-in user, who becomes the author. The [[Signed-in gate]] closes the screen on sign-out, so it stays the same for the life of the ViewModel; the role is still read again at each "Publish".
- `dataRepository: DataRepository`: only `eventsRepository` (`EventsRepository`) is used.
- `clock: Clock`: gives the publication time, `Clock.systemDefaultZone()` by default.
- `saveTimeoutMs: Long`: `ANNOUNCEMENT_SAVE_TIMEOUT_MS` (15 000 ms) by default.

`CreateAnnouncementUiState`:

| Field | Default | Meaning |
|---|---|---|
| `form` | `AnnouncementFormState()` | What the user typed, with the field rules. |
| `isSaving` | `false` | True while the announcement is being saved. |
| `isPublished` | `false` | True once the announcement is stored; the form is final from then on. |
| `canCreateAnnouncement` | `true` | Whether the user's role has `CAN_CREATE_ANNOUNCEMENT`. `true` until the event is loaded. |
| `errorMsg` | `null` | `R.string.create_announcement_error_save_failed` after a failed save. |

Computed: `hasChanges` (title or content not empty, or priority not `INFO`), `needsDiscardConfirmation` (`hasChanges && !isPublished`), `canPublish` (`form.isValid && !isSaving && !isPublished && canCreateAnnouncement`), `isEditable` (`!isSaving && !isPublished`).

Functions:
- `init`: launches `loadPermission()` in `viewModelScope`: `eventsRepository.getEvent(eventId)`, then sets `canCreateAnnouncement` to `userId in event.roles && event.canAct(userId, Permission.CAN_CREATE_ANNOUNCEMENT)`. A failed load is logged and changes nothing.
- `applyEdit(change)`: applies a form change unless `isPublished`. `updateTitle`, `updateContent` and `updatePriority` come from `AnnouncementFormEditor`.
- `publish()`: returns if `!canPublish`. Takes a snapshot of the form. Picks `pendingId` (or `eventsRepository.getNewUid()`) and `pendingUpdatedAt` (or `ZonedDateTime.now(clock)`) and keeps both for retries. Builds the announcement with `form.toAnnouncement(id, userId, updatedAt)`. Sets `isSaving = true`, `errorMsg = null`, then launches in `viewModelScope` inside `withTimeout(saveTimeoutMs)`: `getEvent`, role check, then either `addAnnouncement(eventId, announcement)` and `isPublished = true`, or `canCreateAnnouncement = false`. A timeout or any other exception goes to `onPublishFailed`; a plain `CancellationException` resets `isSaving` and is rethrown.
- `onPublishFailed` (private): inside a second `withTimeout(saveTimeoutMs)`, reads the event and looks for the announcement with `announcementOrNull`. If it is stored and `!form.matches(stored)`, calls `editAnnouncement(eventId, announcement.copy(authorId = stored.authorId))`. The state becomes `isPublished = true` when it is stored, otherwise `errorMsg = SAVE_FAILED_MESSAGE`. `isSaving` is reset in both cases.

State is exposed as `uiState: StateFlow<CreateAnnouncementUiState>`.

## Model

- `EventsRepository.getNewUid()`: the id of the new announcement.
- `EventsRepository.getEvent(eventId)`: the roles, and the read-back after a failed save.
- `EventsRepository.addAnnouncement(eventId, announcement)`: stores it. Throws `IllegalArgumentException` if the id is already in the event or the event already has 100 announcements, `NoSuchElementException` if the event does not exist.
- `EventsRepository.editAnnouncement(eventId, announcement)`: used only in the recovery path described above.
- The announcement is built with `links = emptyList()` and `pinned = false`.
- See [[Announcements model]] for the storage.

## Navigation

- Route: `CreateAnnouncement/{eventId}` (`AppScreens.createAnnouncement(eventId)`), argument `eventId` (string, required).
- Reached from [[Announcement feed]] (`AnnouncementFeedNavigator.onAddAnnouncement`).
- Wrapped in `RequireSignedIn` (see [[Authentication]]). The ViewModel is created with `viewModel { ... }`, scoped to the back stack entry.
- `onBack` and `onPublished` are the same lambda, `leave`, defined in `announcementGraph`: it pops the back stack only if this screen is the current entry. Both return to the feed. There is no navigator class for this screen.

## Files

- `app/src/main/java/com/android/festivar/ui/announcement/create/CreateAnnouncementScreen.kt`
- `app/src/main/java/com/android/festivar/ui/announcement/create/CreateAnnouncementViewModel.kt`
- `app/src/main/java/com/android/festivar/ui/announcement/AnnouncementForm.kt`
- `app/src/main/java/com/android/festivar/ui/announcement/AnnouncementFormUi.kt`
- `app/src/main/java/com/android/festivar/navigation/announcement/AnnouncementNavGraph.kt`
- `app/src/main/res/values/strings_create_announcement.xml`
- `app/src/main/res/values-fr/strings_create_announcement.xml` (French)

## Related

- [[Announcement form]]
- [[Announcement feed]]
- [[Edit announcement]]
- [[Announcements model]]
- [[Announcements]]
