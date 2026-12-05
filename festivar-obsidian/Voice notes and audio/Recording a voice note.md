---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
tags: [festivar, voice-notes-and-audio]
area: Voice notes and audio
---
# Recording a voice note

A user who may edit a task can record one voice note for it on the Task details screen, confirm it, and have it uploaded and attached to the task. "May edit" is `Event.canEditTask(uid, task)`, copied into `TaskDetailsPermissions.manageVoiceNotePermission`; the code and the strings call this user "the owner", but the check is the edit permission, not `Task.ownerId`. A task holds at most one voice note, so recording is only offered while the task has none. Recording exists only on the Task details screen: no other screen in the app records audio.

## Behaviour

**Where it appears.** When the task has no voice note and the user may manage it (`VoiceNoteUiState.showRecordBar`, which is `canManage && note == null`):
- the page shows the "Voice note" section with the empty state: title "No voice note yet", body "Record a short explanation volunteers can listen to before they start.";
- the fixed bottom bar of the screen shows the record bar: a bordered pill with the label "Hold to record" and a round microphone button (content description "Record a voice note").

A user who may not manage the note sees neither the empty state nor the record bar.

**Microphone permission.** The manifest declares `android.permission.RECORD_AUDIO` and the feature `android.hardware.microphone` with `required="false"`.
1. On a press of the record button, `onRecordStart` first checks `ContextCompat.checkSelfPermission(RECORD_AUDIO)`.
2. If the permission is not granted, the press does not record. It launches the system permission dialog (`ActivityResultContracts.RequestPermission`). The answer goes to `VoiceNoteController.onMicPermissionResult(granted)`, which sets `micDenied = !granted`.
3. If the user grants it, nothing starts by itself: the user has to press the button again to record.
4. If the user refuses, `micDenied` is `true`: an `InfoNote` appears above the record bar with "Microphone is off for FestivAR. Turn it on in Settings to record a note." and an "Open settings" button, the record pill is drawn at 50% opacity, and the button is marked disabled and ignores presses.
5. "Open settings" starts `Settings.ACTION_APPLICATION_DETAILS_SETTINGS` for the app's package.
6. On every `ON_RESUME` of the screen while `micDenied` is `true`, the permission is checked again and `onMicPermissionResult` is called with the result, so the note disappears when the user comes back with the microphone turned on.

**Recording (hold to record).**
1. Pressing the button with the permission granted calls `VoiceNoteController.startRecording()`. It does nothing if a recording waits to be sent or is being sent, if the recorder is already recording, or if `canAddVoiceNote` is false (the user may not manage the note, the task already has a note, or the screen is loading or saving).
2. Otherwise `VoiceRecorder.start()` runs. A recording that previously failed to send is dropped at this point (its temporary file is deleted): the new recording replaces it.
3. While recording, the pill shows a red dot and "Recording %s · Release to stop", where `%s` is the elapsed time formatted by `formatVoiceDuration` (`m:ss`, or `h:mm:ss` from one hour). The recorder publishes a new elapsed time every 200 ms.
4. Releasing the button calls `finishRecording()`. The same happens when the press ends any other way (finger slides off, the system takes the gesture, the button becomes disabled): the gesture handler calls `onRecordRelease` in a `finally` block.
5. `VoiceRecorder.stop()` returns an `Audio` (temporary file, duration, waveform). The recording is now "waiting".

**Confirming.** While a recording waits:
- the record bar is replaced by a player card showing the recording's duration with a disabled play button (the recording cannot be listened to before it is sent);
- a dialog opens with title "Send this voice note?", message "The volunteers on this task will be able to listen to it.", confirm button "Send" and dismiss button "Cancel".
- "Cancel" (or dismissing the dialog) drops the recording and deletes its temporary file; the bar returns to "Hold to record".
- "Send" starts the upload.

**Sending.** The pill is shown at 50% opacity, the button is disabled, and the label is "Sending voice note · %s" with the recording's duration. The steps, in `VoiceNoteRecording.send`:
1. `host.startSaving { it.canAddVoiceNote }` reserves the screen's save gate (`isUpdating = true`), so the task's other actions cannot save at the same time. If the gate is refused, nothing happens and the recording stays where it was.
2. `AudioRepository.upload(audio, task.taskId)` uploads the file and returns its download URL.
3. A `VoiceNote` is built with a new id (`VoiceNoteServices.newId`, a random UUID), that URL, the recording's duration, the current time (`VoiceNoteServices.now`) and the recording's waveform.
4. `task.attachVoiceNote(note)` then `TasksRepository.editTask(taskId, updated)` save the task.
5. The temporary file is deleted, the gate is released with the updated task, and the section now shows the note (see [[Playing a voice note]]). The record bar disappears because the task has a note.

**Limits and validation.**
- Minimum length: 1 second (`AndroidVoiceRecorder.MIN_DURATION`). A shorter recording, an empty file, or a `MediaRecorder` that cannot stop is deleted and reported as a failed recording.
- There is no maximum length in the app code: the recorder has no time limit and `formatVoiceDuration` accepts any duration. The only size limit is in `storage.rules`: the uploaded file must be smaller than 20 MiB and have no content type or one matching `audio/.*`.
- One recording at a time, one voice note per task.
- The recorder interface has `pause()` and `resume()`, but nothing in the UI calls them.

**Error states.**
- *Recording failed* (`recordingFailed`): the recording could not start, could not be finished (for example too short), or the `MediaRecorder` reported an error while recording. A dark notice above the record bar says "Couldn't record. Hold the button to try again." with a "Dismiss" action. Starting a new recording clears it. "Dismiss" clears it when the failure came from starting or finishing (stage `RecordingStage.Failed`). When the failure came from the `MediaRecorder` error callback (recorder state `RecorderState.Failed`), "Dismiss" calls `VoiceRecorder.cancel()`, and `AndroidVoiceRecorder.cancel()` does nothing when no recording is active, so the recorder stays in `Failed` and the notice stays until a new recording starts.
- *Send failed* (`sendFailed`): the upload or the task save threw. If the file was already uploaded, it is deleted from storage (failures of that deletion are only logged). The recording is kept in its temporary file. A notice says "Voice note not sent. Check your connection." with a "Retry" action, which sends the same recording again. The save gate is released without setting the screen's own save error. Pressing the record button again instead replaces the kept recording.
- If starting a new recording fails while a failed send is kept, the stage stays "send failed" (the kept recording is not lost and no "recording failed" notice is shown).
- *Cancelled send* (the coroutine is cancelled): an already uploaded file is deleted from storage in a `NonCancellable` block, the temporary file is deleted, and the gate is released.

**Leaving the screen.** `TaskDetailsViewModel.onCleared()` calls `VoiceNoteController.release()`: a waiting or failed recording is dropped with its file, the recorder is cancelled, and the player is released. A send in progress is not dropped there; its cleanup is done by the cancellation branch above.

**Offline.** There is no offline queue. An upload that fails ends in the "send failed" state described above, and the recording only survives as long as the screen's ViewModel does.

## Screen

- `app/src/main/java/com/android/festivar/ui/voicenote/VoiceNoteRecordBar.kt`
  - `ColumnScope.VoiceNoteRecordBar(state, callbacks)`: returns immediately unless `state.showRecordBar`. It draws `VoiceNoteOwnerNotices`, then either `WaitingRecording` (a disabled `VoiceNotePlayer`) when `state.waiting != null`, or `RecordPill`.
  - `RecordPill`: a `Row` with background `surfaceContainerLowest`, 1dp `outline` border, `shapes.medium`, alpha 0.5 when `!state.recordEnabled`. Left: `RecordingIndicator` (red 10dp dot and timer) when `state.isRecording`, otherwise `IdleLabel` ("Hold to record" or the sending text). Right: `RecordButton`.
  - `RecordButton`: a 48dp `primary` circle with a `Mic` icon. It uses `pointerInput(enabled)` with `detectTapGestures(onPress = { onStart(); try { tryAwaitRelease() } finally { onRelease() } })`. The callbacks are read through `rememberUpdatedState` so the long-lived gesture always calls the latest ones. When disabled it installs no gesture and sets the `disabled()` semantics.
- `app/src/main/java/com/android/festivar/ui/voicenote/VoiceNoteNotices.kt`
  - `ColumnScope.VoiceNoteOwnerNotices(state, callbacks)`: in order, the send error (`ErrorNotice`, Retry → `onRetry`), the recording error (`ErrorNotice`, Dismiss → `onDismissRecordingFailed`), and the microphone note (`InfoNote` + `InfoNoteButton` → `onOpenSettings`).
  - `ErrorNotice`: wraps the shared `NoticeSnackbar` with string resources and test tags.
- `app/src/main/java/com/android/festivar/ui/voicenote/VoiceNoteSection.kt`: `VoiceNoteSection` draws the empty state (`EmptyVoiceNote`: a `Surface` with a 48dp disc holding a `Mic` icon, title and body) and the send confirmation dialog (`FestivarConfirmDialog`, `destructive = false`) when `state.showSendDialog`.
- `app/src/main/java/com/android/festivar/ui/task/details/VoiceNoteMicrophone.kt`: `rememberVoiceNoteCallbacks(controller, micDenied)` builds the `VoiceNoteCallbacks` with the parts that need the activity (permission check, permission launcher, app settings intent, the `ON_RESUME` re-check).
- Host: `TaskDetailsContent` in `ui/task/details/TaskDetailsScreen.kt` puts `VoiceNoteRecordBar` inside the shared `FixedBottomBar` of its `Scaffold`, between `VoiceNotePlaybackNotice` and the task's action buttons. The bar is rendered when `state.hasActions || voiceNote.hasBottomContent` (`hasBottomContent` is `playbackFailed || showRecordBar`).

Shared components used: `FixedBottomBar` (`ui/components/layout`), `NoticeSnackbar`, `InfoNote`, `InfoNoteButton` (`ui/components/states`), `FestivarConfirmDialog` (`ui/components/dialogs`), `SectionLabel` (`ui/components/layout`). See [[Shared components]].

Callbacks used by this feature (all fields of `VoiceNoteCallbacks`, none has a default): `onRecordStart`, `onRecordRelease`, `onConfirmSend`, `onCancelSend`, `onDismissRecordingFailed`, `onRetry`, `onOpenSettings`. `VoiceNoteCallbacks.NoOp` exists for previews and tests.

Test tags: `VoiceNoteRecordTestTags` (`RECORD_BAR`, `VOICE_NOTE_SENDING`, `VOICE_NOTE_RECORD`, `RECORDING_DOT`, `SEND_ERROR`, `SEND_RETRY`, `RECORDING_ERROR`, `RECORDING_ERROR_DISMISS`, `MIC_DENIED`, `OPEN_SETTINGS`) and, for the dialog and the empty state, `VoiceNoteTestTags` (`CONFIRM_SEND`, `CONFIRM_SEND_BUTTON`, `CANCEL_SEND_BUTTON`, `VOICE_NOTE_EMPTY`).

## ViewModel

There is no dedicated ViewModel. `TaskDetailsViewModel` owns a `VoiceNoteController` (`val voiceNote`), created with `viewModelScope`, a `VoiceNoteHost` (the inner class `TaskHost`) and the optional `VoiceNoteServices`.

**`VoiceNoteServices`** (`ui/task/details/VoiceNoteServices.kt`): `recorder: VoiceRecorder`, `storage: AudioRepository`, `player: VoicePlayer`, `newId: () -> String` (default random UUID), `now: () -> ZonedDateTime` (default `ZonedDateTime.now()`), and `deleteAudioQuietly(url)` which calls `storage.delete` and only logs a failure. When the ViewModel gets `null` services, nobody can record, delete or play.

**`VoiceNoteHost`** (`ui/task/details/VoiceNoteHost.kt`): `state: StateFlow<TaskDetailsUiState>`, `startSaving(allowed)` (atomically sets `isUpdating = true` and clears `errorMsg` if allowed and a task is shown; returns the task or `null`), `suspend saveTask(updated)` (`TasksRepository.editTask`), `finishSaving(updated, failed = false)` (clears `isUpdating`, shows `updated` if not null, sets `R.string.task_details_save_failed` if `failed`).

**`VoiceNoteController`** (`ui/task/details/VoiceNoteController.kt`) combines five flows into `uiState: StateFlow<VoiceNoteUiState>` with `stateIn(scope, SharingStarted.Eagerly, VoiceNoteUiState())`: the host state, the recording stage, the recorder state, the player state, and a private `Flags(micDenied, showDeleteConfirm)`.

`VoiceNoteUiState` (`ui/voicenote/VoiceNoteUiState.kt`) fields:
| Field | Meaning |
|---|---|
| `note: VoiceNote?` | The task's note, `null` if none. |
| `canManage: Boolean` | Services exist and `canManageVoiceNote` (task loaded and `manageVoiceNotePermission`). |
| `recorder: RecorderState` | The recorder's state; forced to `RecorderState.Failed` when the stage is `RecordingStage.Failed`. |
| `pending: PendingRecording?` | `Waiting(duration)` or `Sending(duration)`, from the stage. |
| `player: PlayerState` | The player's state. |
| `sendFailed: Boolean` | Stage is `RecordingStage.SendFailed`. |
| `micDenied: Boolean` | The permission was refused. |
| `showDeleteConfirm: Boolean` | The delete dialog was requested. |

Every field has a default: `null` for `note` and `pending`, `false` for the booleans, `RecorderState.Idle` and `PlayerState.Idle`.

Derived properties used here: `isVisible` (`note != null || canManage`), `showRecordBar`, `showSendDialog` (`showRecordBar && waiting != null`), `waiting`, `sending`, `recordEnabled` (`!micDenied && sending == null`), `isRecording`, `elapsed`, `recordingFailed` (`recorder is RecorderState.Failed`). The state has no error message string on purpose: errors are flags and the composables pick the text and the action.

Controller functions for recording:
- `callbacks(hasMicrophone, requestMicrophone, onOpenSettings)`: builds `VoiceNoteCallbacks`; `onRecordStart` is `if (hasMicrophone()) startRecording() else requestMicrophone()`.
- `startRecording()`, `finishRecording()`, `confirmSend()`, `cancelSend()`, `dismissRecordingFailed()`: delegate to `VoiceNoteRecording`.
- `retry()`: resends if `recording.hasFailedSend`, otherwise toggles playback.
- `onMicPermissionResult(granted)`: sets `micDenied = !granted`.
- `release()`: `recording.releaseResources()` and `playback.release()`.

**`VoiceNoteRecording`** (`ui/task/details/VoiceNoteRecording.kt`) holds the only recording state, `stage: StateFlow<RecordingStage>`:

| `RecordingStage` | Meaning | Leaves by |
|---|---|---|
| `Idle` | No recording, or the last one is saved or dropped. | `finish()` → `Waiting`; a failed `start()`/`finish()` → `Failed` |
| `Failed` | The recording could not be started or finished. | `dismissFailure()` → `Idle`; a successful `start()` → `Idle` |
| `Waiting(audio)` | Released, waits for the confirmation. | `confirmSend()` → `Sending`; `cancelSend()` → `Idle` |
| `Sending(audio)` | Uploading and saving. | success or cancellation → `Idle`; error → `SendFailed` |
| `SendFailed(audio)` | Kept for another try. | `retrySend()` → `Sending`; a successful `start()` → `Idle` |

`Waiting`, `Sending` and `SendFailed` implement `RecordingStage.Held` and carry the `Audio`. `RecordingStage.pending` maps `Waiting`/`Sending` to `PendingRecording`. `start()` and `finish()` catch `VoiceRecorderException` and `IllegalStateException`, log them, and set `Failed`. `dismissFailure()` also calls `recorder.cancel()` when the recorder itself is in `RecorderState.Failed`. The private `drop()` deletes the held temporary file and sets `Idle`. The class also exposes `recorderState` (the recorder's `state` flow), `hasFailedSend` (the stage is `SendFailed`) and `releaseResources()`, which calls `drop()` unless the stage is `Sending` and then `recorder.cancel()`.

`TaskDetailsUiState` extension properties (`ui/task/details/VoiceNotePermissions.kt`, `internal`): `canManageVoiceNote` (`task != null && permissions.manageVoiceNotePermission`), `canAddVoiceNote` (`canManageVoiceNote && task?.voiceNote == null && !isUpdating && !isLoading`).

## Model

See [[Voice notes and audio model]] for the full contracts. This feature uses:
- `VoiceRecorder.start()`, `stop()`, `cancel()` and `state`; implementation `AndroidVoiceRecorder`.
- `AudioRepository.upload(audio, taskId)` and `delete(audioUrl)`; implementation `AudioStorageFirebase`.
- `Audio`, `VoiceNote`, `PendingRecording`, `RecorderState`, `VoiceRecorderException`.
- `Task.attachVoiceNote(note)` (throws `IllegalStateException` if the task already has a note) and `TasksRepository.editTask`.

Recording format, from `AndroidVoiceRecorder`: microphone source, MPEG-4 container, AAC encoder, 44 100 Hz, 64 000 bit/s, written to a temporary file `voice_note_*.m4a` in the app's `cacheDir`. The waveform is 40 bars (`WAVEFORM_BAR_COUNT`) computed from amplitudes sampled every 200 ms.

Upload: Firebase Storage object `audio/voice-note/{taskId}/{uuid}.m4a` with content type `audio/m4a`; the stored `VoiceNote.audioUrl` is the object's download URL. The note is stored in the task document (`tasks/{taskId}`, field `voiceNote`).

## Navigation

No route of its own. The feature lives on the Task details destination, `"${AppScreens.TaskDetails.name}/{taskId}?from={from}"` in `navigation/task/TaskNavGraph.kt`, and navigates nowhere except to the system permission dialog and the system app settings. `taskGraph` receives a `voiceNoteServices: () -> VoiceNoteServices?` factory and calls it once per `TaskDetailsViewModel`. See [[Tasks]] and [[Navigation and app shell]].

## Files

- `app/src/main/java/com/android/festivar/ui/voicenote/VoiceNoteRecordBar.kt`
- `app/src/main/java/com/android/festivar/ui/voicenote/VoiceNoteNotices.kt`
- `app/src/main/java/com/android/festivar/ui/voicenote/VoiceNoteSection.kt`
- `app/src/main/java/com/android/festivar/ui/voicenote/VoiceNoteUiState.kt`
- `app/src/main/java/com/android/festivar/ui/voicenote/VoiceNoteFormat.kt`
- `app/src/main/java/com/android/festivar/ui/voicenote/VoiceNoteTestTags.kt`
- `app/src/main/java/com/android/festivar/ui/voicenote/VoiceNotePlayer.kt` (the card of a waiting recording)
- `app/src/main/java/com/android/festivar/ui/task/details/TaskDetailsScreen.kt` (host)
- `app/src/main/java/com/android/festivar/ui/task/details/TaskDetailsViewModel.kt` (`voiceNote`, `TaskHost`, `TaskDetailsPermissions`)
- `app/src/main/java/com/android/festivar/ui/task/details/VoiceNoteController.kt`
- `app/src/main/java/com/android/festivar/ui/task/details/VoiceNoteRecording.kt`
- `app/src/main/java/com/android/festivar/ui/task/details/RecordingStage.kt`
- `app/src/main/java/com/android/festivar/ui/task/details/VoiceNoteMicrophone.kt`
- `app/src/main/java/com/android/festivar/ui/task/details/VoiceNotePermissions.kt`
- `app/src/main/java/com/android/festivar/ui/task/details/VoiceNoteServices.kt`
- `app/src/main/java/com/android/festivar/ui/task/details/VoiceNoteHost.kt`
- `app/src/main/java/com/android/festivar/model/audio/AndroidVoiceRecorder.kt`
- `app/src/main/java/com/android/festivar/model/audio/AudioStorageFirebase.kt`
- `app/src/main/java/com/android/festivar/model/audio/AudioContracts.kt`
- `app/src/main/java/com/android/festivar/model/audio/PendingRecording.kt`
- `app/src/main/java/com/android/festivar/model/audio/Waveform.kt`
- `app/src/main/java/com/android/festivar/model/voicenote/VoiceNote.kt`
- `app/src/main/res/values/strings_voice_note_record.xml`, `app/src/main/res/values/strings_voice_notes.xml` (French: the same file names in `app/src/main/res/values-fr/`; "Cancel", "Retry", "Dismiss" and "Open settings" are `action_*` strings in `app/src/main/res/values/strings.xml`)
- `app/src/main/AndroidManifest.xml` (permission), `storage.rules` (upload rules)

## Related

- [[Voice notes and audio]]
- [[Playing a voice note]]
- [[Deleting a voice note]]
- [[Voice notes and audio model]]
- [[Tasks]]
- [[Shared components]]
