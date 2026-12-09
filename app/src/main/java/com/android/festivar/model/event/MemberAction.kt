// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.event

import com.android.festivar.model.event.role.Role
import com.android.festivar.model.offline.PendingChange
import com.android.festivar.model.offline.PendingChangeKind
import com.android.festivar.model.offline.PendingChangesStore
import java.util.UUID

/** The collection of the pending changes that hold a [MemberAction]. It is not a Firestore one. */
const val MEMBER_ACTIONS_COLLECTION = "member-actions"

/** What a [MemberAction] does. */
enum class MemberActionType {
  /** The actor kicks the member out of the event. */
  KICK,

  /** The actor gives the member a new role. */
  CHANGE_ROLE,
}

/**
 * An action on a member of an event made offline, kept until the app is back online. It is then
 * done again on the latest data of the server, only if it is still possible.
 *
 * @param type what the action does.
 * @param eventId the event it is done in.
 * @param actorId the member who does it.
 * @param userId the member it is done on.
 * @param role the role the member gets, for a [MemberActionType.CHANGE_ROLE] only.
 */
data class MemberAction(
    val type: MemberActionType,
    val eventId: String,
    val actorId: String,
    val userId: String,
    val role: Role? = null,
) {
  init {
    require((type == MemberActionType.CHANGE_ROLE) == (role != null)) {
      "Only a change of role holds the role."
    }
  }

  /**
   * The pending change that keeps this action. Each action is its own document of the store, so
   * that two actions on one member are never merged into one.
   */
  fun toPendingChange(): PendingChange {
    val id = UUID.randomUUID().toString()
    return PendingChange(
        id = id,
        collection = MEMBER_ACTIONS_COLLECTION,
        documentId = id,
        kind = PendingChangeKind.ACTION,
        data =
            mapOf(
                TYPE to type.name,
                EVENT_ID to eventId,
                ACTOR_ID to actorId,
                USER_ID to userId,
                ROLE to role?.name,
            ),
    )
  }

  companion object {
    private const val TYPE = "type"
    private const val EVENT_ID = "eventId"
    private const val ACTOR_ID = "actorId"
    private const val USER_ID = "userId"
    private const val ROLE = "role"

    /**
     * The action kept by [change].
     *
     * @throws IllegalArgumentException if [change] does not keep a [MemberAction].
     */
    fun fromPendingChange(change: PendingChange): MemberAction {
      require(
          change.collection == MEMBER_ACTIONS_COLLECTION && change.kind == PendingChangeKind.ACTION
      ) {
        "The change ${change.id} is not an action on a member."
      }
      val data = change.data
      fun field(key: String) =
          requireNotNull(data[key] as? String) { "The action ${change.id} has no $key." }
      val role = data[ROLE]
      require(role == null || role is String) { "The action ${change.id} has an invalid role." }
      return MemberAction(
          type = MemberActionType.valueOf(field(TYPE)),
          eventId = field(EVENT_ID),
          actorId = field(ACTOR_ID),
          userId = field(USER_ID),
          role = (role as String?)?.let { Role.valueOf(it) },
      )
    }
  }
}

/**
 * The actions on members that still wait to be sent, in the order they were made.
 *
 * @throws IllegalArgumentException if a change of their collection does not keep a valid action.
 */
fun PendingChangesStore.waitingMemberActions(): List<MemberAction> =
    changes.value
        .filter { it.collection == MEMBER_ACTIONS_COLLECTION }
        .map { MemberAction.fromPendingChange(it) }

/** Whether an action on a member of the event [eventId] still waits to be sent. */
fun PendingChangesStore.isMemberActionWaitingOn(eventId: String): Boolean =
    changes.value.any {
      it.collection == MEMBER_ACTIONS_COLLECTION && it.data["eventId"] == eventId
    }
