// Co-authored-by: Copilot App
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.task.details

import com.android.festivar.model.task.Task
import com.android.festivar.model.voicenote.VoiceNote
import java.time.Duration
import java.time.ZoneOffset
import java.time.ZonedDateTime
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceNotePermissionsTest {
  private val ownerId = "owner"
  private val ownerTask =
      Task(taskId = "task", eventId = "event", title = "Task", ownerId = ownerId)
  private val taskWithNote =
      ownerTask.copy(
          voiceNote =
              VoiceNote(
                  id = "note",
                  audioUrl = "https://example.com/note.m4a",
                  duration = Duration.ofSeconds(5),
                  createdAt = ZonedDateTime.of(2026, 10, 17, 9, 12, 0, 0, ZoneOffset.UTC),
                  waveform = listOf(0.25f, 0.5f, 1f),
              ),
      )

  /** Breaks if the note can be managed without the permission, or before the task is loaded. */
  @Test
  fun canManageVoiceNote_followsThePermission() {
    assertTrue(state(task = ownerTask).canManageVoiceNote)
    assertFalse(state(task = ownerTask, canManage = false).canManageVoiceNote)
    assertFalse(state().canManageVoiceNote)
  }

  /** Breaks if owning the task decides who manages the note instead of the permission. */
  @Test
  fun canManageVoiceNote_doesNotDependOnOwningTheTask() {
    assertTrue(state(currentUserId = "someone", task = ownerTask).canManageVoiceNote)
    assertFalse(state(task = ownerTask, canManage = false).canManageVoiceNote)
  }

  /** Breaks if adding is allowed without the permission, an idle screen, or an empty note slot. */
  @Test
  fun canAddVoiceNote_requiresThePermissionAnIdleScreenAndNoNote() {
    assertTrue(state(task = ownerTask, isLoading = false).canAddVoiceNote)
    assertFalse(state(task = taskWithNote, isLoading = false).canAddVoiceNote)
    assertFalse(state(task = ownerTask, isLoading = false, isUpdating = true).canAddVoiceNote)
    assertFalse(state(task = ownerTask, isLoading = false, canManage = false).canAddVoiceNote)
    assertFalse(state(task = ownerTask).canAddVoiceNote)
  }

  /** Breaks if deleting is allowed without the permission, an idle screen, or an existing note. */
  @Test
  fun canDeleteVoiceNote_requiresThePermissionAnIdleScreenAndANote() {
    assertTrue(state(task = taskWithNote, isLoading = false).canDeleteVoiceNote)
    assertFalse(state(task = ownerTask, isLoading = false).canDeleteVoiceNote)
    assertFalse(
        state(task = taskWithNote, isLoading = false, isUpdating = true).canDeleteVoiceNote,
    )
    assertFalse(
        state(task = taskWithNote, isLoading = false, canManage = false).canDeleteVoiceNote,
    )
    assertFalse(state(task = taskWithNote).canDeleteVoiceNote)
  }

  private fun state(
      currentUserId: String = ownerId,
      task: Task? = null,
      isLoading: Boolean = true,
      isUpdating: Boolean = false,
      canManage: Boolean = true,
  ) =
      TaskDetailsUiState(
          currentUserId = currentUserId,
          task = task,
          isLoading = isLoading,
          isUpdating = isUpdating,
          permissions = TaskDetailsPermissions(manageVoiceNotePermission = canManage),
      )
}
