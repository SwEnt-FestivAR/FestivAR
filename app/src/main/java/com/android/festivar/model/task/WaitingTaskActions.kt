// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.task

import com.android.festivar.model.offline.PendingChangesStore
import com.android.festivar.model.user.User

/**
 * The fields of a stored task that the [TaskAction]s change. An edit neither writes nor compares
 * them: they change only through the actions, which are done again on the latest data of the
 * server. So an edit made after an action on the same task is not refused for the change the action
 * made.
 */
val TASK_ACTION_FIELDS = setOf("assignees", "takenAt", "completed")

/** The [TaskAction]s still waiting in this store, in the order they were made. */
fun PendingChangesStore.waitingTaskActions(): List<TaskAction> =
    changes.value
        .filter { it.collection == TASK_ACTIONS_COLLECTION }
        .map { TaskAction.fromPendingChange(it) }

/**
 * This task as the waiting [actions] leave it, so that an action made offline is shown at once.
 * Only the actions on this task count, in their order. An action that no longer fits, such as a
 * take of a task that became full, is not shown: it is refused on reconnect.
 *
 * @param userOf reads the user who takes the task.
 */
suspend fun Task.withTaskActions(
    actions: List<TaskAction>,
    userOf: suspend (String) -> User,
): Task {
  var task = this
  for (action in actions.filter { it.taskId == taskId }) {
    val uid = action.userId
    val assigned = task.assignees.any { it.uid == uid }
    task =
        when (action.type) {
          TaskActionType.TAKE ->
              if (assigned || task.assignees.size >= task.maxAssign) task
              else task.copy(assignees = task.assignees + userOf(uid))
          TaskActionType.GIVE_BACK ->
              task.copy(
                  assignees = task.assignees.filterNot { it.uid == uid },
                  takenAt = task.takenAt - uid,
              )
          TaskActionType.MARK_DONE -> task.copy(completed = true)
          TaskActionType.CREATE -> task
        }
  }
  return task
}

/**
 * This user as the waiting [actions] leave their [User.tasksAssigned]: a task they take or create
 * is listed, and a task they give back is not.
 */
fun User.withTaskActions(actions: List<TaskAction>): User {
  var tasks = tasksAssigned
  for (action in actions) {
    val concerned =
        when (action.type) {
          TaskActionType.CREATE -> action.userId == uid || uid in assigneesOf(action)
          else -> action.userId == uid
        }
    if (!concerned) continue
    tasks =
        when (action.type) {
          TaskActionType.TAKE,
          TaskActionType.CREATE -> if (action.taskId in tasks) tasks else tasks + action.taskId
          TaskActionType.GIVE_BACK -> tasks - action.taskId
          TaskActionType.MARK_DONE -> tasks
        }
  }
  return if (tasks == tasksAssigned) this else copy(tasksAssigned = tasks)
}

/** The uids of the users assigned to the task created by [action]. */
private fun assigneesOf(action: TaskAction): List<String> =
    (action.task?.get("assignees") as? List<*>).orEmpty().filterIsInstance<String>()
