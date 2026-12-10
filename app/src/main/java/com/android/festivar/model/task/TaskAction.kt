// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.task

import com.android.festivar.model.offline.PendingChange
import com.android.festivar.model.offline.PendingChangeKind
import com.android.festivar.model.offline.PendingChangesStore
import java.util.UUID

/** The collection of the pending changes that hold a [TaskAction]. It is not a Firestore one. */
const val TASK_ACTIONS_COLLECTION = "task-actions"

/** What a [TaskAction] does. */
enum class TaskActionType {
  /** The user takes the task. */
  TAKE,

  /** The user gives the task back. */
  GIVE_BACK,

  /** The user marks the task done. */
  MARK_DONE,

  /** The user creates the task. */
  CREATE,
}

/**
 * An action on a task made offline, kept until the app is back online. It is then done again on the
 * latest data of the server, only if it is still possible.
 *
 * @param type what the action does.
 * @param taskId the task it is done on.
 * @param userId the user who does it.
 * @param task the stored fields of the task, for a [TaskActionType.CREATE] only.
 */
data class TaskAction(
    val type: TaskActionType,
    val taskId: String,
    val userId: String,
    val task: Map<String, Any?>? = null,
) {
  init {
    require((type == TaskActionType.CREATE) == (task != null)) {
      "Only the creation of a task holds the task."
    }
  }

  /**
   * The pending change that keeps this action. Each action is its own document of the store, so
   * that two actions on one task are never merged into one.
   */
  fun toPendingChange(): PendingChange {
    val id = UUID.randomUUID().toString()
    return PendingChange(
        id = id,
        collection = TASK_ACTIONS_COLLECTION,
        documentId = id,
        kind = PendingChangeKind.ACTION,
        data = mapOf(TYPE to type.name, TASK_ID to taskId, USER_ID to userId, TASK to task),
    )
  }

  companion object {
    private const val TYPE = "type"
    private const val TASK_ID = "taskId"
    private const val USER_ID = "userId"
    private const val TASK = "task"

    /**
     * The action kept by [change].
     *
     * @throws IllegalArgumentException if [change] does not keep a [TaskAction].
     */
    fun fromPendingChange(change: PendingChange): TaskAction {
      require(
          change.collection == TASK_ACTIONS_COLLECTION && change.kind == PendingChangeKind.ACTION
      ) {
        "The change ${change.id} is not an action on a task."
      }
      val data = change.data
      fun field(key: String) =
          requireNotNull(data[key] as? String) { "The action ${change.id} has no $key." }
      val task = data[TASK]
      require(task == null || task is Map<*, *>) { "The action ${change.id} has an invalid task." }
      @Suppress("UNCHECKED_CAST")
      return TaskAction(
          type = TaskActionType.valueOf(field(TYPE)),
          taskId = field(TASK_ID),
          userId = field(USER_ID),
          task = task as Map<String, Any?>?,
      )
    }
  }
}

/** Whether an action on the task [taskId] still waits to be sent. */
fun PendingChangesStore.isActionWaitingOn(taskId: String): Boolean =
    changes.value.any { it.collection == TASK_ACTIONS_COLLECTION && it.data["taskId"] == taskId }
