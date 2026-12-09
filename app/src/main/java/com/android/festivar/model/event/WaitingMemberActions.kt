// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.event

import com.android.festivar.model.offline.PendingChangesStore
import com.android.festivar.model.task.TASK_ACTIONS_COLLECTION
import com.android.festivar.model.task.Task
import com.android.festivar.model.task.TaskAction
import com.android.festivar.model.task.withTaskActions
import com.android.festivar.model.user.User

/**
 * This event as the waiting [actions] on its members leave it, so that an action made offline is
 * shown at once: a member kicked out is no longer listed, and a member given a role has it. Only
 * the actions in this event count, in their order. An action that no longer fits, such as a kick of
 * a member who already left, is not shown: it is refused on reconnect.
 *
 * Its [Event.tasks] are left as they are: they are read with [withWaitingActions].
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

/**
 * This task without the members the waiting [actions] kick out, or give a role that cannot hold
 * tasks, as [com.android.festivar.model.datarepository.DataRepository] does. Only the actions in
 * the event of this task count.
 */
fun Task.withMemberActions(actions: List<MemberAction>): Task {
  val leaving = actions.filter { it.eventId == eventId && it.leavesTasks() }.map { it.userId }
  if (assignees.none { it.uid in leaving }) return this
  return copy(
      assignees = assignees.filterNot { it.uid in leaving },
      takenAt = takenAt - leaving.toSet(),
  )
}

/**
 * This task as every waiting action on tasks and on members in [store] leaves it, in the order they
 * were made: a take made after a kick that freed a place is shown, as it is sent after it.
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
