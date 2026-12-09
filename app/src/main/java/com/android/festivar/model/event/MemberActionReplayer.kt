// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.event

import com.android.festivar.model.datarepository.DataRepository
import com.android.festivar.model.offline.PendingChange
import com.android.festivar.model.offline.PendingChangeReplayer
import com.android.festivar.model.offline.ReplayResult
import com.android.festivar.model.offline.replayAction

private const val TAG = "MemberActionReplayer"

/**
 * Sends the kicks and role changes made offline, on reconnect, on the latest data of the server:
 * one the server already has counts as written, and one no longer possible is refused, as
 * [DataRepository] checks it online.
 *
 * @param data does the actions on the server as it is, without the changes still waiting: otherwise
 *   it would read its own action as already done.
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

  /** Does [action] unless the server has it. [DataRepository] throws if it is not allowed. */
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

  /** Reads the event and the member back, since a transaction does not update the cache. */
  private suspend fun refreshCache(action: MemberAction) {
    data.eventsRepository.getEvent(action.eventId)
    data.usersRepository.getUser(action.userId)
  }
}
