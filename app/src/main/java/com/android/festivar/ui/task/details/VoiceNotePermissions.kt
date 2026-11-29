// Co-authored-by: Copilot App
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.task.details

/** Whether the current user may edit the task shown, and so manage its voice note. */
internal val TaskDetailsUiState.canManageVoiceNote: Boolean
  get() = task != null && permissions.manageVoiceNotePermission

/** Whether the user can add a voice note while the screen is idle. */
internal val TaskDetailsUiState.canAddVoiceNote: Boolean
  get() = canManageVoiceNote && task?.voiceNote == null && !isUpdating && !isLoading

/** Whether the user can delete a voice note while the screen is idle. */
internal val TaskDetailsUiState.canDeleteVoiceNote: Boolean
  get() = canManageVoiceNote && task?.voiceNote != null && !isUpdating && !isLoading
