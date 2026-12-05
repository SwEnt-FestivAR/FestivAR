---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
tags: [festivar, voice-notes-and-audio]
area: Voice notes and audio
---
# Voice notes and audio

A task can carry one voice note: a user who may edit the task records it by holding a button on the Task details screen, confirms it, and it is uploaded to Firebase Storage and saved in the task document; everyone who sees the task can then play it. The composables live in `ui/voicenote`, the recorder, player and storage in `model/audio`, the stored data class in `model/voicenote`, and the logic that ties them to a task in `ui/task/details` (`VoiceNoteController`), which belongs to the [[Tasks]] screen. Task details is the only place where audio is recorded or played; the [[Chat]] model has a voice message type (`MessageContent.Voice`) that no screen produces or plays yet.

## Notes

- [[Recording a voice note]]: the microphone permission flow, hold-to-record, the send confirmation, the upload, the recording format and limits, and the recording and send error states.
- [[Playing a voice note]]: the voice note section of a task, play/pause/resume, the player state machine, streaming from the download URL, and the playback error notice.
- [[Deleting a voice note]]: the trash button, the confirmation dialog, and the removal of the note from the task and of its file from storage.
- [[Voice notes and audio model]]: `VoiceNote`, `Audio`, the `VoiceRecorder`, `VoicePlayer` and `AudioRepository` contracts, their Android and Firebase implementations, storage paths and rules, and how the services are wired.
