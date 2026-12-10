---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
tags: [festivar, voice-notes-and-audio]
area: Voice notes and audio
---
# Voice notes and audio model

The data layer of voice notes: the stored `VoiceNote`, the contracts for recording, storing and playing audio (`model/audio/AudioContracts.kt`), and their Android and Firebase implementations. There is no voice note repository: a `VoiceNote` is a field of a `Task` (and of a chat `MessageContent.Voice`), saved by the repository of its parent.

## Data classes

**`VoiceNote`** (`model/voicenote/VoiceNote.kt`), immutable:

| Field | Type | Meaning |
|---|---|---|
| `id` | `String` | Unique id of the note. Must not be blank. |
| `audioUrl` | `String` | Where the audio can be played from. Must not be blank. |
| `duration` | `Duration` | Length of the recording. Must be positive. |
| `createdAt` | `ZonedDateTime` | When the note was recorded. |
| `waveform` | `List<Float>` | Loudness bars, each between 0 and 1. Any length is valid, including empty (which means "unknown", not silence). |

No field has a default. The `init` block enforces the rules with `require`, so breaking one throws `IllegalArgumentException` ("The id cannot be empty.", "The audioUrl cannot be empty.", "The duration must be positive.", "The waveform bars must be between 0 and 1."). The class has no author field.

- `toMap()`: `id`, `audioUrl`, `duration` (nanoseconds, `Long`), `createdAt` (ISO text from `ZonedDateTime.toString()`), `waveform` (list of `Double`).
- `VoiceNote.fromMap(map)`: rebuilds the note; throws `IllegalArgumentException` when a field is missing or has the wrong type (the `waveform` list is required, even empty), when `createdAt` cannot be parsed, or when a rule of the class is broken.

**`Audio`** (`model/audio/AudioContracts.kt`): a finished local recording.

| Field | Type | Meaning |
|---|---|---|
| `file` | `File` | The temporary local file. Whoever received the `Audio` from `VoiceRecorder.stop()` owns it and must delete it. |
| `duration` | `Duration` | Length; must be positive (`require`). |
| `waveform` | `List<Float>` | Default `emptyList()`. `WAVEFORM_BAR_COUNT` bars, or empty when unknown. |

Computed: `fileName` (`file.name`), `uri` (`file.toUri()`).

**`RecorderState`** (sealed): `Idle`; `Recording(elapsed: Duration, isPaused: Boolean = false)` where `elapsed` excludes paused time; `Failed` (the recording failed by itself and was dropped).

**`PlayerState`** (sealed): `Idle`; `Playing(audioUrl)`; `Paused(audioUrl)`; `Failed(audioUrl)`.

**`PendingRecording`** (sealed, `model/audio/PendingRecording.kt`): a recording that is not sent yet, as the UI shows it. It only carries `duration`. Subtypes: `Waiting(duration)` (waits for the confirmation) and `Sending(duration)` (being uploaded).

**`VoiceRecorderException(message, cause?)`**: a recording could not be started or finished.

**Waveform** (`model/audio/Waveform.kt`): `WAVEFORM_BAR_COUNT = 40`; `MAX_AMPLITUDE = Short.MAX_VALUE` (32767); `toWaveformBars(amplitudes: List<Int>): List<Float>` reduces the sampled amplitudes to exactly 40 bars. Each bar is the loudest sample of its share of the list divided by `MAX_AMPLITUDE` and clamped to 0..1; with fewer samples than bars, neighbouring bars repeat a sample; an empty list gives an empty result.

**Where a `VoiceNote` is embedded:**
- `Task.voiceNote: VoiceNote? = null`, with `Task.attachVoiceNote(note)` (throws `IllegalStateException` if the task already has one) and `Task.removeVoiceNote()` (throws `IllegalStateException` if it has none). Neither checks permissions. `EditTaskViewModel` copies the original `voiceNote` into the edited task. See [[Tasks]].
- `MessageContent.Voice(voiceNote)` in `model/chat/Chat.kt`, stored as `"type" to "VOICE"` and `"voiceNote" to voiceNote.toMap()`. No production UI creates or plays such a message; `ChatsOverviewScreen` shows "Voice message" as its preview. See [[Chat]].

## Repository interfaces

All three are in `model/audio/AudioContracts.kt`.

**`VoiceRecorder`**: records one voice note at a time. The caller checks the microphone permission before `start`.
- `state: StateFlow<RecorderState>`: updated while recording.
- `start()`: starts recording into a new temporary file. Throws `IllegalStateException` if a recording is already running (even paused), `VoiceRecorderException` if it cannot start. On failure the recorder deletes the file itself.
- `pause()`: throws `IllegalStateException` if nothing is recording or it is already paused, `VoiceRecorderException` if it cannot pause (the recording is then dropped and its file deleted).
- `resume()`: throws `IllegalStateException` if no recording is paused, `VoiceRecorderException` if it cannot resume (recording dropped).
- `stop(): Audio`: stops, even if paused, and returns the recording; the caller then owns the file. Throws `IllegalStateException` if nothing is recording, `VoiceRecorderException` if the recording is unusable (file deleted).
- `cancel()`: stops and deletes the file; does nothing if nothing is recording.

**`AudioRepository`**: remote storage of audio files.
- `getNewUid(): String`: a new unique id for an audio item.
- `suspend upload(audio: Audio, taskId: String): String`: uploads and returns the URL to play it from. Throws `IOException` if the storage cannot be reached or refuses the file.
- `suspend delete(audioUrl: String)`: deletes the file at the URL. A file that does not exist is not an error. Throws `IOException` otherwise.

**`VoicePlayer`**: plays one voice note at a time.
- `state: StateFlow<PlayerState>`: `Idle` again when a note ends.
- `position: StateFlow<Duration>`: how far into the note, updated about every 50 to 100 ms while playing, kept while paused, `Duration.ZERO` in `Idle` and `Failed`.
- `play(audioUrl)`: plays the note, stopping any other.
- `pause()`: `Playing` → `Paused`, position kept; otherwise nothing.
- `resume()`: `Paused` → `Playing` without reloading; otherwise nothing.
- `stop()`: stops a playing or paused note; the position is lost.
- `seekTo(position)`: moves within the note, clamped to its length; does nothing while loading, when nothing plays, or when the length is unknown.
- `release()`: frees the player; the instance must not be used afterwards.

The file comment of `AudioContracts.kt` gives the intended sequence: record → `upload` → delete the temporary file → build a `VoiceNote` → `Task.attachVoiceNote` → save the task; and for removal: `Task.removeVoiceNote` → save → `AudioRepository.delete`.

## Implementations

**`AndroidVoiceRecorder(context)`** (`model/audio/AndroidVoiceRecorder.kt`), a `MediaRecorder` wrapper to be used from the main thread. It keeps only the application context.
- Format: `AudioSource.MIC`, `OutputFormat.MPEG_4`, `AudioEncoder.AAC`, `SAMPLING_RATE_HZ = 44_100`, `BIT_RATE = 64_000`.
- File: `File.createTempFile("voice_note_", ".m4a", cacheDir)`. This is the only local file the area writes; it is deleted after a successful send, a cancel, a drop or a failure. There is no other cache.
- Timer: a coroutine in a `MainScope()` ticks every `TICK_INTERVAL_MILLIS = 200`, appends `MediaRecorder.maxAmplitude` to the amplitude list (when readable) and publishes `RecorderState.Recording(elapsed)`. Elapsed time uses `SystemClock.elapsedRealtime()` and excludes paused time. The first amplitude reading after start and after resume is discarded.
- Limits: `MIN_DURATION = 1 second`. `stop()` throws `VoiceRecorderException("The recording is too short.")` below it, `"The recording is empty."` for a zero-length file, and `"The recording could not be finished."` when `MediaRecorder.stop()` throws on a recording of at least one second. No maximum duration.
- `start()` wraps every failure, including a busy `MediaRecorder`, in `VoiceRecorderException("The recording could not start.")`.
- State machine: `Idle` → `start()` → `Recording(0)`; `pause()` → `Recording(elapsed, isPaused = true)`; `resume()` → `Recording(elapsed)`; `stop()` / `cancel()` → `Idle`; a `MediaRecorder` error callback → the recording is dropped, its file deleted, and the state becomes `Failed`. From `Failed`, `start()` begins a new recording. `cancel()` does not change the state when no recording is active, so it does not move `Failed` back to `Idle`.

**`AndroidVoicePlayer(context)`** (`model/audio/AndroidVoicePlayer.kt`), a `MediaPlayer` wrapper to be used from the main thread.
- One `MediaPlayer` per note: `play` releases the previous one and creates a new one; a player is released when its note ends, fails or is stopped.
- Loading: `setDataSource(appContext, audioUrl.toUri())` + `prepareAsync()`. The audio is streamed from the URL; nothing is written to disk by the app.
- `PlayerState.Playing` is reported from the call to `play`, before the note is ready. An internal `Current` (`None`, `Loading`, `Ready`) tracks the loading; the prepared listener starts the audio only if the state is still `Playing`.
- Load timeout: `LOAD_TIMEOUT_MS = 10_000`; a note not ready by then fails.
- Position: read from `MediaPlayer.currentPosition` every `POSITION_INTERVAL_MS = 50` on the main `Handler` while playing, once more on pause, reset to zero on stop, end or failure.
- Failures (`IOException`/`RuntimeException` on load, the error listener, an `IllegalStateException` on pause/resume/seek, the timeout) log the cause and set `Failed(audioUrl)`.
- Audio attributes: `CONTENT_TYPE_SPEECH`, `USAGE_MEDIA`. No audio focus request.
- `release()` is the same as `stop()`.

**`AudioStorageFirebase(storageRef)`** (`model/audio/AudioStorageFirebase.kt`); the no-argument constructor uses `FirebaseStorage.getInstance().reference`.
- Base path: `audio/voice-note`.
- `getNewUid()`: `UUID.randomUUID().toString()`. Its only production caller is `upload`, for the file name; the id of a `VoiceNote` comes from `VoiceNoteServices.newId`.
- `upload(audio, taskId)`: object `audio/voice-note/{taskId}/{uuid}{ext}`, where `ext` is the file's extension or `.m4a` if it has none; metadata content type `audio/m4a`; `putFile(audio.uri, metadata)`, then `downloadUrl`. Returns the download URL as text. A blank URL throws `IOException("Audio upload did not return a valid download URL.")`. `CancellationException` and `IOException` are rethrown as they are; any other exception becomes `IOException("Failed to upload audio file.")`.
- `delete(audioUrl)`: returns at once for a blank URL. Resolves the reference with `getReferenceFromUrl`; if that throws `IllegalArgumentException` (emulator URLs), it takes the path between `/o/` and `?`, URL-decodes it, requires it to start with `audio/voice-note/`, and uses it as a child of the root reference. A `StorageException` with `ERROR_OBJECT_NOT_FOUND` is ignored; every other failure, including a URL that is not a voice note URL, becomes `IOException("Failed to delete audio file.")`.

**Firestore.** `TaskRepositoryFirebase` stores the note in the task document, collection `tasks` (`TASK_COLLECTION_PATH`), field `voiceNote`: the map of `VoiceNote.toMap()` or `null`. On read, a `voiceNote` value that is not a map or that `fromMap` refuses throws `IllegalArgumentException("Invalid voice note data for task {id}...")`, which fails the read of that task: `getTask` throws, and so does `getAllTasks` for the whole event, because it maps every document without catching.

**Storage rules** (`storage.rules`), for `audio/voice-note/{taskId}/{file}`:
- read: signed in and the document `tasks/{taskId}` exists;
- create/update: signed in, role in the task's event is `TEAM_LEAD`, `STAFF_MANAGER`, `ADMIN` or `OWNER`, file smaller than 20 MiB, content type absent or matching `audio/.*`;
- delete: same role check.

The role is read from the event document in Firestore, which any signed-in user can write on `main`, so the role check of create, update and delete can be bypassed until #949.

There is no fake or local implementation of these interfaces in production code, and no listener: everything is one-shot calls and `StateFlow`s.

## Providers / dependency injection

There is no `*RepositoryProvider` for audio and these services are not part of `DataRepository`. They are bundled in `VoiceNoteServices` (`ui/task/details/VoiceNoteServices.kt`: `recorder`, `storage`, `player`, `newId`, `now`) and passed down by hand:
1. `FestivAR(...)` in `MainActivity.kt` has the parameter `voiceNoteServices: () -> VoiceNoteServices?`, whose default builds `VoiceNoteServices(AndroidVoiceRecorder(context), AudioStorageFirebase(), AndroidVoicePlayer(context))`.
2. It is passed to `taskGraph(navController, dataRepository, voiceNoteServices)` (the default there is `{ null }`).
3. The Task details destination calls the factory once when it creates `TaskDetailsViewModel(taskId, currentUser, dataRepository, voiceNoteServices())`, so each Task details ViewModel has its own recorder and player, released in `onCleared()`.

With `null` services the voice note section is read-only and cannot play. See [[Navigation and app shell]] and [[Data repository]].

## Files

- `app/src/main/java/com/android/festivar/model/voicenote/VoiceNote.kt`
- `app/src/main/java/com/android/festivar/model/audio/AudioContracts.kt`
- `app/src/main/java/com/android/festivar/model/audio/AndroidVoiceRecorder.kt`
- `app/src/main/java/com/android/festivar/model/audio/AndroidVoicePlayer.kt`
- `app/src/main/java/com/android/festivar/model/audio/AudioStorageFirebase.kt`
- `app/src/main/java/com/android/festivar/model/audio/PendingRecording.kt`
- `app/src/main/java/com/android/festivar/model/audio/Waveform.kt`
- `app/src/main/java/com/android/festivar/ui/task/details/VoiceNoteServices.kt`
- `app/src/main/java/com/android/festivar/MainActivity.kt` (wiring)
- `app/src/main/java/com/android/festivar/navigation/task/TaskNavGraph.kt` (wiring)
- `app/src/main/java/com/android/festivar/model/task/Task.kt`, `app/src/main/java/com/android/festivar/model/task/TaskRepositoryFirebase.kt` (where the note is stored)
- `app/src/main/java/com/android/festivar/model/chat/Chat.kt` (`MessageContent.Voice`)
- `storage.rules`

## Related

- [[Voice notes and audio]]
- [[Recording a voice note]]
- [[Playing a voice note]]
- [[Deleting a voice note]]
- [[Tasks]]
- [[Chat]]
- [[Data repository]]
