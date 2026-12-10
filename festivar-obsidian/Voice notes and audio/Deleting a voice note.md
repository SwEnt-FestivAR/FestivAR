---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
tags: [festivar, voice-notes-and-audio]
area: Voice notes and audio
---
# Deleting a voice note

A user who may edit a task (`TaskDetailsPermissions.manageVoiceNotePermission`, set from `Event.canEditTask`) can delete its voice note from the Task details screen, after a confirmation. Other users do not see the trash button. Deleting is also the only way to replace a note: the record bar comes back once the task has none.

## Behaviour

1. The player card of the note shows a trash button (content description "Delete the voice note") when `VoiceNoteUiState.canManage` is true.
2. Tapping it calls `VoiceNoteController.requestDelete()`. The dialog opens only if `canDeleteVoiceNote` holds: the user may manage the note, the task has a note, and the screen is neither loading nor saving. Otherwise the tap does nothing.
3. The dialog (`FestivarConfirmDialog`, destructive style) shows the title "Delete this voice note?", the message "The volunteers on this task will no longer be able to hear it.", the confirm button "Delete" and the dismiss button "Keep it".
4. "Keep it" closes the dialog (`dismissDelete()`).
5. "Delete" closes the dialog and runs `VoiceNoteDeletion.delete()`:
   1. `host.startSaving { it.canDeleteVoiceNote }` reserves the screen's save gate; if refused, nothing happens.
   2. `task.removeVoiceNote()` and `TasksRepository.editTask(taskId, updated)` save the task without the note.
   3. Playback of that note is stopped if it is playing or paused.
   4. The gate is released with the updated task: the section switches to the empty state and the record bar appears.
   5. The audio file is deleted from Firebase Storage in a `NonCancellable` block through `VoiceNoteServices.deleteAudioQuietly`. A failure there is only logged: the note is already gone from the task and the file stays in storage.

**Errors.** If saving the task throws, the note stays, and the screen shows its own save error line with "Unable to save the change." (`R.string.task_details_save_failed`, set by `finishSaving(null, failed = true)`). The audio file is not touched in that case. If the coroutine is cancelled, the gate is released without an error.

**Storage rules.** `storage.rules` allows the deletion of `audio/voice-note/{taskId}/{file}` only to a signed-in user whose role in the task's event is `TEAM_LEAD`, `STAFF_MANAGER`, `ADMIN` or `OWNER`. The role is read from the event document in Firestore, which any signed-in user can write on `main`, so this check can be bypassed until #949.

## Screen

- `VoiceNoteDeleteButton(onClick)` in `app/src/main/java/com/android/festivar/ui/voicenote/VoiceNotePlayer.kt`: a 40dp `IconButton` with `Icons.Outlined.DeleteOutline`, tag `VoiceNoteTestTags.VOICE_NOTE_DELETE`. `VoiceNoteRow` passes it as the `trailing` slot of `VoiceNotePlayer` when `state.canManage`.
- The dialog is drawn by `VoiceNoteSection` in `app/src/main/java/com/android/festivar/ui/voicenote/VoiceNoteSection.kt` when `state.showDeleteDialog` (`canManage && note != null && showDeleteConfirm`). Tags: `CONFIRM_DELETE`, `CONFIRM_DELETE_BUTTON`, `KEEP_BUTTON`.
- Shared component: `FestivarConfirmDialog` (`ui/components/dialogs`). See [[Shared components]].
- Callbacks used: `onDelete`, `onConfirmDelete`, `onDismissDelete`.

## ViewModel

`VoiceNoteController` (owned by `TaskDetailsViewModel`, see [[Recording a voice note]]):
- `requestDelete()`: sets the private flag `showDeleteConfirm = true` if a `VoiceNoteDeletion` exists (services were given) and `host.state.value.canDeleteVoiceNote`.
- `dismissDelete()`: sets the flag back to `false`.
- `confirmDelete()`: `dismissDelete()` then `VoiceNoteDeletion.delete()`.

`VoiceNoteDeletion(scope, host, services, stopPlaying)` in `ui/task/details/VoiceNoteDeletion.kt` has the single function `delete()`, which launches the steps above in `scope` (`viewModelScope`). It catches `CancellationException` (releases the gate and rethrows) and any other `Exception` (logs, releases the gate with `failed = true`).

`TaskDetailsUiState.canDeleteVoiceNote` (`ui/task/details/VoiceNotePermissions.kt`) is `canManageVoiceNote && task?.voiceNote != null && !isUpdating && !isLoading`.

## Model

- `Task.removeVoiceNote()`: returns a copy with `voiceNote = null`; throws `IllegalStateException` if the task has no note. It only removes the reference.
- `TasksRepository.editTask(taskId, newValue)`: writes the task; the `voiceNote` field of the document `tasks/{taskId}` becomes `null`.
- `AudioRepository.delete(audioUrl)`: deletes the Storage object behind the URL. A missing object is not an error; other failures are `IOException`. See [[Voice notes and audio model]].

## Navigation

No route of its own and no navigation: the user stays on Task details. See [[Tasks]].

## Files

- `app/src/main/java/com/android/festivar/ui/voicenote/VoiceNotePlayer.kt`
- `app/src/main/java/com/android/festivar/ui/voicenote/VoiceNoteSection.kt`
- `app/src/main/java/com/android/festivar/ui/voicenote/VoiceNoteUiState.kt`
- `app/src/main/java/com/android/festivar/ui/task/details/VoiceNoteDeletion.kt`
- `app/src/main/java/com/android/festivar/ui/task/details/VoiceNoteController.kt`
- `app/src/main/java/com/android/festivar/ui/task/details/VoiceNotePermissions.kt`
- `app/src/main/java/com/android/festivar/ui/task/details/VoiceNoteServices.kt`
- `app/src/main/java/com/android/festivar/ui/task/details/VoiceNoteHost.kt`
- `app/src/main/java/com/android/festivar/ui/task/details/TaskDetailsViewModel.kt` (`TaskHost`, `finishSaving`)
- `app/src/main/java/com/android/festivar/ui/voicenote/VoiceNoteTestTags.kt`
- `app/src/main/java/com/android/festivar/model/task/Task.kt` (`removeVoiceNote`)
- `app/src/main/java/com/android/festivar/model/audio/AudioStorageFirebase.kt`
- `app/src/main/res/values/strings_voice_notes.xml`
- `storage.rules`

## Related

- [[Voice notes and audio]]
- [[Recording a voice note]]
- [[Playing a voice note]]
- [[Voice notes and audio model]]
- [[Tasks]]
