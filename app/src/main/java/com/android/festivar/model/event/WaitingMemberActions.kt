// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.event

import com.android.festivar.model.offline.PendingChangesStore
import com.android.festivar.model.task.TASK_ACTIONS_COLLECTION
import com.android.festivar.model.task.Task
import com.android.festivar.model.task.TaskAction
import com.android.festivar.model.task.withTaskActions
import com.android.festivar.model.user.User

/**
 * This event as the waiting [actions] on its members leave it, in their order: a member kicked out
 * is no longer listed, and a member given a role has it. An action that no longer fits is not
 * shown. Its [Event.tasks] are read with [withWaitingActions].
 */
fun Event.withMemberActions(actions: List<MemberAction>): Event {
  var event = this
  for (action in actions.filter { it.eventId == eventId }) {
    val uid = action.userId
    if (uid !in event.roles || uid == event.ownerId) continue
    event =
        when (action.type) {
          MemberActionType.KICK -> event.removeMember(uid)
          MemberActionType.CHANGE_ROLE ->
              event.copy(roles = event.roles + (uid to checkNotNull(action.role)))
        }
  }
  return event
}

/** This task without the members the waiting [actions] of its event take off their tasks. */
fun Task.withMemberActions(actions: List<MemberAction>): Task {
  val leaving = actions.filter { it.eventId == eventId && it.leavesTasks() }.map { it.userId }
  if (assignees.none { it.uid in leaving }) return this
  return copy(
      assignees = assignees.filterNot { it.uid in leaving },
      takenAt = takenAt - leaving.toSet(),
  )
}

/**
 * This task as the waiting actions on tasks and on members in [store] leave it, in their order.
 *
 * @param userOf reads the user who takes the task.
 */
suspend fun Task.withWaitingActions(
    store: PendingChangesStore,
    userOf: suspend (String) -> User,
): Task {
  var task = this
  for (change in store.changes.value) {
    task =
        when (change.collection) {
          TASK_ACTIONS_COLLECTION ->
              task.withTaskActions(listOf(TaskAction.fromPendingChange(change)), userOf)
          MEMBER_ACTIONS_COLLECTION ->
              task.withMemberActions(listOf(MemberAction.fromPendingChange(change)))
          else -> task
        }
  }
  return task
}

/** Whether this action takes the member off the tasks of the event. */
private fun MemberAction.leavesTasks(): Boolean =
    when (type) {
      MemberActionType.KICK -> true
      MemberActionType.CHANGE_ROLE -> !checkNotNull(role).canHoldTasks
    }
