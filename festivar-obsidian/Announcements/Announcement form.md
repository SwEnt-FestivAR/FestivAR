---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
tags: [festivar, announcements]
area: Announcements
---
# Announcement form

The code shared by [[Create announcement]] and [[Edit announcement]]: the form state with its field rules, the stateless form layout, the back handling with the discard dialog, and the labels and pill styles of the priorities. It is not a screen and has no route of its own.

## Behaviour

Fields:
- **Title** (label "Title"): single line, at most 80 characters (`ANNOUNCEMENT_TITLE_MAX_LENGTH` of the model). Required.
- **Description** (label "Description"): multi-line, at most 500 characters (`ANNOUNCEMENT_CONTENT_MAX_LENGTH` of the model), with a "length/500" counter. Required.
- **Priority** (label "Priority"): one chip per `AnnouncementPriority`, labelled "Info", "Warning", "Urgent". `INFO` is the default.

Text typed or pasted past a limit is cut off by the text field. A text the field already holds that is longer than the limit would be kept, could not grow, and the field would be drawn as invalid; but a stored announcement can no longer be over a limit (`Announcement.init`), so the fields are never filled with one.

Validation:
- An error appears under a field only after that field was edited and is now blank: "Give the announcement a title" under the title, "Write the announcement" under the description.
- The form is valid (`isValid`) when the title and the description are both not blank and, once trimmed, within the limits. The submit button is enabled only when the screen's own conditions also hold.
- The title and the description are saved trimmed.

Bottom bar: when a save failed, the error of the screen is shown above the button. While a save runs, the button shows a spinner instead of its text, and the inputs are disabled.

Keyboard: the title starts with a capital letter and its "Next" key moves to the description. The description starts with a capital letter and its "Done" key closes the keyboard. "Done" does not publish; the priority comes after.

Going back (system back or the arrow of the top bar):
- during a save, back does nothing;
- if the screen says leaving would lose something, a discard dialog opens with the screen's title, the message "What you typed will be lost." (or the screen's own message), and the buttons "Discard" (leaves) and "Keep editing" (closes the dialog);
- otherwise the screen leaves at once.

## Screen

`ui/announcement/AnnouncementFormUi.kt`:

- `AnnouncementFormContent(form, isSaving, isEditable, canSubmit, errorMsg, actions, labels, tags, modifier)`: the stateless form. A `Scaffold` with, from top to bottom: `AnnouncementFormTopBar`, a scrollable column with the title field, the description field and the priority chips, and `AnnouncementFormSubmitBar` as bottom bar.
- `AnnouncementFormTopBar(title, onBack, tags)` (`internal`): a `TopAppBar` with the back arrow (content description "Back") and the title. The edit screen also uses it alone for its loading and error states.
- `AnnouncementFormSubmitBar` (`private`): the optional save error (`FestivarFieldError`) above a full-width `Button`, 52 dp high. When disabled the button uses `surfaceContainerHighest` with `onSurface` text. While `isSaving` it shows a 16 dp `CircularProgressIndicator` whose content description is `labels.submitting`.
- `AnnouncementFormBackHandling(isSaving, needsConfirmation, onBack, dialogTitle, tags, dialogMessage, content)` (`internal`): installs a `BackHandler`, gives `content` a `requestBack` callback for the top bar arrow, and shows `FestivarDiscardDialog`. `isSaving` and `needsConfirmation` are lambdas read when back is pressed, not at composition. The only state held is `askToDiscard` (`rememberSaveable`), so the dialog survives rotation.
- `AnnouncementFormActions`: the callbacks of the form: `onBack`, `onTitleChange`, `onContentChange`, `onPriorityChange`, `onSubmit` (all default to no-ops).
- `AnnouncementFormLabels`: the string resources that differ per screen: `title` (top bar), `submit` (button), `submitting` (spinner description).
- `AnnouncementFormTags`: the test tags of every node of the form. Each screen passes its own set.
- `AnnouncementFormKeyboard`: the `KeyboardOptions` of the fields, `title` (capital letter, "Next") and `description` (capital letter, "Done").

Shared components used (see [[Shared components]]): `FestivarTextField`, `FestivarFieldWithError`, `FestivarFieldError`, `FestivarChipSelector`, `FestivarDiscardDialog`.

`ui/announcement/AnnouncementPriorityUi.kt`:
- `announcementPriorityLabelRes(priority)`: `INFO` -> "Info", `WARNING` -> "Warning", `URGENT` -> "Urgent" (`R.string.create_announcement_priority_*`). Used by the form chips and by the pills of the feed and the details.
- `announcementPriorityPillStyle(priority)`: `INFO` -> `PillStyle.MUTED`, `WARNING` -> `PillStyle.AMBER`, `URGENT` -> `PillStyle.ERROR`.

## ViewModel

There is no shared ViewModel. `ui/announcement/AnnouncementForm.kt` holds what the create and edit ViewModels share.

`AnnouncementFormState` (held in the UI state of both ViewModels):

| Field | Default | Meaning |
|---|---|---|
| `title` | `""` | The title as typed. |
| `content` | `""` | The description as typed. |
| `priority` | `AnnouncementPriority.INFO` | The selected priority. |
| `titleEdited` | `false` | Whether the title was edited, so an empty one is reported. |
| `contentEdited` | `false` | Whether the description was edited, so an empty one is reported. |

Computed properties:
- `titleError`: `FieldError.EMPTY_ANNOUNCEMENT_TITLE` when `titleEdited` and the title is blank, else `null`.
- `contentError`: `FieldError.EMPTY_ANNOUNCEMENT_CONTENT` when `contentEdited` and the content is blank, else `null`.
- `isValid`: title and content both not blank, and the trimmed title and content within `ANNOUNCEMENT_TITLE_MAX_LENGTH` and `ANNOUNCEMENT_CONTENT_MAX_LENGTH`.
- `trimmedTitle`, `trimmedContent`: the texts as they are saved.

Functions:
- `toAnnouncement(announcementId, authorId, updatedAt)`: builds the `Announcement` with trimmed texts, the form's priority, no links and `pinned = false`. Throws `IllegalArgumentException` ("The form is not valid.") when `isValid` is false.
- `matches(announcement)`: whether a stored announcement holds what this form saves. It compares only the trimmed title, the trimmed content and the priority, not the time, the links or the pin.

`AnnouncementFormEditor` (interface implemented by both ViewModels): the ViewModel implements `applyEdit(change)`, which decides whether a change reaches its state. The interface provides `updateTitle(title)` (sets the title and `titleEdited = true`), `updateContent(content)` (sets the content and `contentEdited = true`) and `updatePriority(priority)`.

`ANNOUNCEMENT_SAVE_TIMEOUT_MS = 15_000L`: how long a save may last before it is reported as failed, the default `saveTimeoutMs` of both ViewModels.

## Model

`Announcement` and `AnnouncementPriority`, see [[Announcements model]]. `FieldError` and its messages come from `ui/components/forms/FormFields.kt` (see [[Shared components]]).

## Files

- `app/src/main/java/com/android/festivar/ui/announcement/AnnouncementForm.kt`
- `app/src/main/java/com/android/festivar/ui/announcement/AnnouncementFormUi.kt`
- `app/src/main/java/com/android/festivar/ui/announcement/AnnouncementPriorityUi.kt`
- `app/src/main/res/values/strings_announcement_form.xml`
- `app/src/main/res/values/strings_create_announcement.xml` (priority labels)
- `app/src/main/res/values/strings.xml` (`field_error_empty_announcement_title`, `field_error_empty_announcement_content`, `discard_message`, `discard_confirm`, `discard_keep`)
- `app/src/main/res/values-fr/strings_announcement_form.xml`, `values-fr/strings_create_announcement.xml`, `values-fr/strings.xml` (French)

## Related

- [[Create announcement]]
- [[Edit announcement]]
- [[Announcements model]]
- [[Announcements]]
- [[Shared components]]
