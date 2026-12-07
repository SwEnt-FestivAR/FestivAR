---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
tags: [festivar, tasks]
area: Tasks
---
# Task voice note

The voice note of a task, shown inside [[Task details]]. Everybody who sees the task can play the note. A user who may edit the task (`TaskDetailsPermissions.manageVoiceNotePermission`, equal to the edit permission) can record one, send it, retry a failed send and delete it. A task holds at most one voice note. The KDoc of these classes calls that user "the owner", but the code checks the edit permission, not `Task.ownerId`.

This note covers the logic in `ui/task/details`. The composables that draw the section (`VoiceNoteSection`, `VoiceNoteRecordBar`, `VoiceNotePlaybackNotice`), `VoiceNoteUiState`, `VoiceNoteCallbacks` and the recorder, player and storage are documented in [[Voice notes and audio]].

## Behaviour

Playing:

1. The play button plays the note at `task.voiceNote.audioUrl`. Tapping again pauses, then resumes. If the player holds another URL, it starts this one.

Recording (only when the user can manage the note, the task has no note, and nothing is loading or saving):

1. The user holds the record button. If the microphone permission is not granted, the permission request is launched instead of recording.
2. If the permission is refused, the section shows the microphone as off with a button that opens the app's system settings. When the user comes back (`ON_RESUME`), the permission is checked again.
3. Releasing the button stops the recording. The recording then waits: a dialog asks to send it or cancel.
4. "Send" uploads the audio with `AudioRepository.upload(audio, taskId)`, builds a `VoiceNote` (new id, URL, duration, current time, waveform), attaches it with `task.attachVoiceNote` and saves the task with `TasksRepository.editTask`. The temporary file is then deleted.
5. Cancel deletes the temporary file.
6. If starting or stopping the recorder throws `VoiceRecorderException` or `IllegalStateException`, the section shows a failed recording, which the user dismisses. One exception: when starting fails while a recording that could not be sent is still held, the stage stays `SendFailed`.
7. If the upload or the save fails, an already uploaded file is deleted from storage, the recording is kept, and the section shows a failed send. The save error of the details screen ("Unable to save the change.") is not shown for this failure. "Retry" sends the same recording again. Starting a new recording replaces the one that could not be sent.

Deleting (only when the user can manage the note, the task has one, and nothing is loading or saving):

1. Tapping the trash opens a confirmation.
2. On confirm, the note is removed from the task (`task.removeVoiceNote`) and the task is saved. Playback of that URL is stopped. Then the audio file is deleted from storage; a file that cannot be deleted is only logged.
3. If the save fails, the note stays and the screen shows "Unable to save the change.".

Without `VoiceNoteServices` (the factory returned null), nobody can record, delete or play: the section is read-only.

Leaving the screen (`TaskDetailsViewModel.onCleared`) drops a waiting or failed recording and its file, cancels the recorder and releases the player. A send in progress is left to finish.

## Screen

- `ui/task/details/VoiceNoteMicrophone.kt`: `rememberVoiceNoteCallbacks(controller, micDenied): VoiceNoteCallbacks`. It registers the `RequestPermission` launcher for `Manifest.permission.RECORD_AUDIO`, re-checks the permission on resume while `micDenied`, and returns `controller.callbacks(hasMicrophone, requestMicrophone, onOpenSettings)`. `onOpenSettings` starts `Settings.ACTION_APPLICATION_DETAILS_SETTINGS` for the app's package.
- `TaskDetailsContent` passes the state and the callbacks to `VoiceNoteSection` (in the page, with `state.ownerName`), and to `VoiceNotePlaybackNotice` and `VoiceNoteRecordBar` (in the fixed bottom bar).

## ViewModel

There is no separate ViewModel. `TaskDetailsViewModel` owns a `VoiceNoteController`, built with `viewModelScope`, a `VoiceNoteHost` and the optional `VoiceNoteServices`.

`VoiceNoteHost` (`VoiceNoteHost.kt`) is the interface the voice note logic uses to share the save gate of the details screen:

- `state: StateFlow<TaskDetailsUiState>`.
- `startSaving(allowed): Task?`: reserves the screen (`isUpdating = true`, `errorMsg = null`) if `allowed` holds and a task is shown; returns the task or null.
- `suspend saveTask(updated)`: `TasksRepository.editTask(taskId, updated)`.
- `finishSaving(updated, failed = false)`: ends the save; `failed` shows the save error.

The private inner class `TaskHost` of `TaskDetailsViewModel` implements it. This way a voice note save and a take, give back or mark done never run at the same time.

`VoiceNoteController` (`VoiceNoteController.kt`):

- `uiState: StateFlow<VoiceNoteUiState>`: a `combine` of the host state, the recording stage, the recorder state, the player state and two local flags (`micDenied`, `showDeleteConfirm`), shared with `stateIn(scope, SharingStarted.Eagerly, VoiceNoteUiState())`. `canManage` is `services != null && state.canManageVoiceNote`. A `RecordingStage.Failed` is reported as `RecorderState.Failed`. `note` is `task.voiceNote`, `sendFailed` is true in the stage `SendFailed`, and `pending` is `stage.pending`.
- `callbacks(hasMicrophone, requestMicrophone, onOpenSettings): VoiceNoteCallbacks`.
- `startRecording()`, `finishRecording()`, `confirmSend()`, `cancelSend()`, `dismissRecordingFailed()`.
- `retry()`: resends the recording if the last send failed, otherwise toggles playback.
- `togglePlay()`.
- `requestDelete()` (only if `canDeleteVoiceNote`), `dismissDelete()`, `confirmDelete()`.
- `onMicPermissionResult(granted)`: sets `micDenied = !granted`.
- `release()`.

The work is split in three internal classes:

- `VoiceNoteRecording(scope, host, services)`: holds the `RecordingStage` flow (`stage`), and exposes `recorderState` (the recorder's state) and `hasFailedSend`. `start()`, `finish()`, `confirmSend()`, `cancelSend()`, `retrySend()`, `dismissFailure()` (resets a `Failed` stage to `Idle` and calls `recorder.cancel()` when the recorder itself reports `RecorderState.Failed`), `releaseResources()`. `start()` does nothing while a recording waits, is being sent or is being recorded. On cancellation of a send, the uploaded file is deleted inside `NonCancellable`, the recording is dropped and the save is ended.
- `VoiceNotePlayback(player, noteUrl)`: `toggle()`, `stop(url)`, `release()`; `state` is the player's state.
- `VoiceNoteDeletion(scope, host, services, stopPlaying)`: `delete()`.

`RecordingStage` (`RecordingStage.kt`) is a sealed interface: `Idle`, `Failed`, and the `Held` stages that keep an `Audio` in a temporary file: `Waiting`, `Sending`, `SendFailed`. The extension `RecordingStage.pending` maps `Waiting` and `Sending` to `PendingRecording.Waiting(duration)` / `PendingRecording.Sending(duration)` and everything else to null.

`VoiceNotePermissions.kt` adds three extension properties on `TaskDetailsUiState`: `canManageVoiceNote` (a task is shown and the permission is set), `canAddVoiceNote` (also no note, not updating, not loading) and `canDeleteVoiceNote` (also a note exists, not updating, not loading).

`VoiceNoteServices(recorder: VoiceRecorder, storage: AudioRepository, player: VoicePlayer, newId = UUID, now = ZonedDateTime.now)` (`VoiceNoteServices.kt`) bundles the dependencies. `deleteAudioQuietly(url)` calls `storage.delete(url)` and only logs a failure.

## Model

- `Task.voiceNote: VoiceNote?`, `Task.attachVoiceNote`, `Task.removeVoiceNote` (see [[Tasks model]]). The note is stored in the task document under the field `voiceNote`.
- `AudioRepository.upload(audio, taskId)` and `AudioRepository.delete(url)`, `VoiceRecorder`, `VoicePlayer`, `VoiceNote`, `Audio` (see [[Voice notes and audio]]).

## Navigation

None of its own. The services are created by the `voiceNoteServices` factory passed to `taskGraph`, once per Task details ViewModel. `MainActivity` passes `AndroidVoiceRecorder`, `AudioStorageFirebase` and `AndroidVoicePlayer`; the default of `taskGraph` returns null.

## Files

- `app/src/main/java/com/android/festivar/ui/task/details/VoiceNoteController.kt`
- `app/src/main/java/com/android/festivar/ui/task/details/VoiceNoteHost.kt`
- `app/src/main/java/com/android/festivar/ui/task/details/VoiceNoteRecording.kt`
- `app/src/main/java/com/android/festivar/ui/task/details/VoiceNotePlayback.kt`
- `app/src/main/java/com/android/festivar/ui/task/details/VoiceNoteDeletion.kt`
- `app/src/main/java/com/android/festivar/ui/task/details/VoiceNoteServices.kt`
- `app/src/main/java/com/android/festivar/ui/task/details/VoiceNotePermissions.kt`
- `app/src/main/java/com/android/festivar/ui/task/details/VoiceNoteMicrophone.kt`
- `app/src/main/java/com/android/festivar/ui/task/details/RecordingStage.kt`

## Related

- [[Task details]], [[Tasks model]], [[Tasks]]
- [[Voice notes and audio]]
