// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.event

import com.android.festivar.model.datarepository.DataRepository
import com.android.festivar.model.offline.PendingChange
import com.android.festivar.model.offline.PendingChangeReplayer
import com.android.festivar.model.offline.ReplayResult
import com.android.festivar.model.offline.replayAction

private const val TAG = "MemberActionReplayer"

/**
 * Sends the kicks and the changes of role made offline, on reconnect. Each one is done again on the
 * latest data of the server, with the checks the screens do online, and refused if it is no longer
 * possible: the event was deleted, the member who acts left it, or their role no longer allows it.
 * A member kicked out or given a role that cannot hold tasks is taken off their tasks in full or
 * not at all, as [DataRepository] does. An action that cannot be read is refused, so that it does
 * not stop the sync.
 *
 * An action the server already has, as when the member already left or already has the role, counts
 * as written without being written again.
 *
 * @param data does the actions. It must read and write the server as it is, without the changes
 *   still waiting: otherwise it would read its own action as already done.
 */
class MemberActionReplayer(private val data: DataRepository) : PendingChangeReplayer {
  override val collection = MEMBER_ACTIONS_COLLECTION

  override suspend fun replay(change: PendingChange): ReplayResult =
      replayAction(
          TAG,
          change,
          gone = "The event or the user",
          read = MemberAction::fromPendingChange,
          apply = ::apply,
          refreshCache = ::refreshCache,
      )

  /**
   * Does [action] unless the server already has it. [DataRepository.kickMember] and
   * [DataRepository.changeRole] check on the latest data that the member who acts is still allowed
   * to, and throw otherwise, so that the action is refused.
   */
  private suspend fun apply(action: MemberAction): ReplayResult {
    val event = data.eventsRepository.getEvent(action.eventId)
    val uid = action.userId
    when (action.type) {
      MemberActionType.KICK ->
          if (uid in event.roles) data.kickMember(action.eventId, action.actorId, uid)
      MemberActionType.CHANGE_ROLE -> {
        val role = checkNotNull(action.role)
        if (event.roles[uid] != role) data.changeRole(action.eventId, action.actorId, uid, role)
      }
    }
    return ReplayResult.Applied
  }

  /**
   * Reads the event, with its tasks and members, and the member of [action] again from the server,
   * so that the phone keeps them as written: a transaction does not update the cache, so they would
   * be read offline as they were before. A member kicked out is no longer read with the event.
   */
  private suspend fun refreshCache(action: MemberAction) {
    data.eventsRepository.getEvent(action.eventId)
    data.usersRepository.getUser(action.userId)
  }
}
