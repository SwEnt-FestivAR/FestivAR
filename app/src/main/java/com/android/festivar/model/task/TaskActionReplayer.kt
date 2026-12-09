// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.task

import android.util.Log
import com.android.festivar.model.datarepository.DataInconsistencyException
import com.android.festivar.model.datarepository.DataRepository
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.canMarkTaskDone
import com.android.festivar.model.event.role.Permission
import com.android.festivar.model.offline.PendingChange
import com.android.festivar.model.offline.PendingChangeReplayer
import com.android.festivar.model.offline.ReplayResult
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException

private const val TAG = "TaskActionReplayer"

/**
 * Sends the task actions made offline, on reconnect. Each one is done again on the latest data of
 * the server, with the checks the screens do online, and refused if it is no longer possible: the
 * task or its event was deleted, no place is left, the user is no longer assigned or no longer a
 * member, or their role no longer allows it. A task created is refused too if one of its assignees
 * can no longer hold tasks in the event. An action that cannot be read is refused, so that it does
 * not stop the sync.
 *
 * An action the server already has, as when the app stopped right after sending it, counts as
 * written without being written again.
 *
 * @param data does the actions. It must read and write the server as it is, without the changes
 *   still waiting: otherwise it would read its own action as already done.
 * @param readStoredTask rebuilds a task from the fields a creation keeps.
 */
class TaskActionReplayer(
    private val data: DataRepository,
    private val readStoredTask: suspend (id: String, fields: Map<String, Any?>) -> Task,
) : PendingChangeReplayer {
  override val collection = TASK_ACTIONS_COLLECTION

  override suspend fun replay(change: PendingChange): ReplayResult {
    val action =
        try {
          TaskAction.fromPendingChange(change)
        } catch (e: IllegalArgumentException) {
          // Unreadable, it would never be sent: kept, it would stop the sync at each reconnect.
          Log.e(TAG, "The action ${change.id} cannot be read", e)
          return ReplayResult.Refused("The action cannot be read: ${e.message}")
        }
    val result =
        try {
          apply(action)
        } catch (e: FirebaseFirestoreException) {
          // A server out of reach is tried again later; any other failure never goes through.
          when (e.code) {
            FirebaseFirestoreException.Code.UNAVAILABLE,
            FirebaseFirestoreException.Code.DEADLINE_EXCEEDED,
            FirebaseFirestoreException.Code.ABORTED -> throw e
            else -> ReplayResult.Refused("The action could not be written: ${e.code}.")
          }
        } catch (e: DataInconsistencyException) {
          // Written in part and not undone: sending it again could do it twice.
          Log.e(TAG, "The action ${change.id} was written in part", e)
          ReplayResult.Refused("The action was written in part.")
        } catch (e: NoSuchElementException) {
          ReplayResult.Refused("The task, its event or the user no longer exists: ${e.message}")
        } catch (e: IllegalArgumentException) {
          ReplayResult.Refused("The action is no longer possible: ${e.message}")
        } catch (e: IllegalStateException) {
          ReplayResult.Refused("The action is no longer possible: ${e.message}")
        }
    if (result == ReplayResult.Applied) refreshCache(action)
    return result
  }

  /** Does [action] if it is still possible on the latest data, or tells why it is not. */
  private suspend fun apply(action: TaskAction): ReplayResult =
      when (action.type) {
        TaskActionType.TAKE -> take(action.taskId, action.userId)
        TaskActionType.GIVE_BACK -> giveBack(action.taskId, action.userId)
        TaskActionType.MARK_DONE -> markDone(action.taskId, action.userId)
        TaskActionType.CREATE -> create(action.taskId, action.userId, checkNotNull(action.task))
      }

  /** Makes [uid] take task [taskId], if they are still a member allowed to take it. */
  private suspend fun take(taskId: String, uid: String): ReplayResult {
    val task = data.tasksRepository.getTask(taskId)
    if (task.assignees.any { it.uid == uid }) return ReplayResult.Applied
    val event = data.eventsRepository.getEvent(task.eventId)
    if (!event.allows(uid, Permission.CAN_TAKE_TASK)) return refusedByRole("take")
    data.joinTask(taskId, uid)
    return ReplayResult.Applied
  }

  /** Makes [uid] give task [taskId] back, if they still hold it. */
  private suspend fun giveBack(taskId: String, uid: String): ReplayResult {
    val task = data.tasksRepository.getTask(taskId)
    if (task.assignees.none { it.uid == uid }) return ReplayResult.Applied
    data.quitTask(taskId, uid)
    return ReplayResult.Applied
  }

  /** Marks task [taskId] done for [uid], if they are still a member allowed to. */
  private suspend fun markDone(taskId: String, uid: String): ReplayResult {
    val task = data.tasksRepository.getTask(taskId)
    if (task.completed) return ReplayResult.Applied
    val event = data.eventsRepository.getEvent(task.eventId)
    if (uid !in event.roles || !event.canMarkTaskDone(uid, task)) {
      return refusedByRole("mark done")
    }
    data.markTaskDone(taskId, uid)
    return ReplayResult.Applied
  }

  /**
   * Creates task [taskId] from its stored [fields], if [uid] is still a member allowed to create it
   * and its assignees can still hold tasks.
   */
  private suspend fun create(taskId: String, uid: String, fields: Map<String, Any?>): ReplayResult {
    if (exists(taskId)) return ReplayResult.Applied
    val task = readStoredTask(taskId, fields)
    val event = data.eventsRepository.getEvent(task.eventId)
    if (!event.allows(uid, Permission.CAN_CREATE_TASK)) return refusedByRole("create")
    val unable = task.assignees.map { it.uid }.filterNot { event.roles[it]?.canHoldTasks == true }
    if (unable.isNotEmpty()) {
      return ReplayResult.Refused("These assignees can no longer hold the task: $unable.")
    }
    data.addTask(task)
    return ReplayResult.Applied
  }

  /** Whether the task [taskId] is stored on the server. */
  private suspend fun exists(taskId: String): Boolean =
      try {
        data.tasksRepository.getTask(taskId)
        true
      } catch (_: NoSuchElementException) {
        false
      }

  /** Whether [uid] is still a member of this event, with a role that has [permission]. */
  private fun Event.allows(uid: String, permission: Permission) =
      uid in roles && canAct(uid, permission)

  private fun refusedByRole(what: String) =
      ReplayResult.Refused("The role of the user no longer lets them $what the task.")

  /**
   * Reads the task, its event and the users of [action] again from the server, so that the phone
   * keeps them as written: a transaction does not update the cache, so they would be read offline
   * as they were before. The action is written already, so a failure here changes nothing.
   */
  private suspend fun refreshCache(action: TaskAction) {
    try {
      val task = data.tasksRepository.getTask(action.taskId)
      data.eventsRepository.getEvent(task.eventId)
      data.usersRepository.getListUsers(
          (listOf(action.userId, task.ownerId) + task.assignees.map { it.uid }).distinct()
      )
    } catch (e: Exception) {
      if (e is CancellationException) throw e
      Log.w(TAG, "The task ${action.taskId} could not be read back after its action", e)
    }
  }
}
