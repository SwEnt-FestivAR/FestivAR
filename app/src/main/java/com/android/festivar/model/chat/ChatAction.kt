// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.model.chat

import com.android.festivar.model.offline.PendingChange
import com.android.festivar.model.offline.PendingChangeKind
import com.android.festivar.model.offline.PendingChangesStore
import java.util.UUID

/** The collection of the pending changes that hold a [ChatAction]. It is not a Firestore one. */
const val CHAT_ACTIONS_COLLECTION = "chat-actions"

/** What a [ChatAction] does. */
enum class ChatActionType {
  /** The user sends a chat message. */
  SEND_MESSAGE,
}

/**
 * An action on a chat made offline, kept until the app is back online.
 *
 * @param type what the action does.
 * @param chatId the chat it is done in.
 * @param message the message to send.
 */
data class ChatAction(
    val type: ChatActionType,
    val chatId: String,
    val message: ChatMessage,
) {
  /** The pending change that keeps this action, as its own document so it is never merged. */
  fun toPendingChange(): PendingChange {
    val id = UUID.randomUUID().toString()
    return PendingChange(
        id = id,
        collection = CHAT_ACTIONS_COLLECTION,
        documentId = id,
        kind = PendingChangeKind.ACTION,
        data =
            mapOf(
                TYPE to type.name,
                CHAT_ID to chatId,
                MESSAGE to message.toMap(),
            ),
    )
  }

  companion object {
    private const val TYPE = "type"
    private const val CHAT_ID = "chatId"
    private const val MESSAGE = "message"

    /** The action kept by [change]. Throws [IllegalArgumentException] if it keeps none. */
    fun fromPendingChange(change: PendingChange): ChatAction {
      require(
          change.collection == CHAT_ACTIONS_COLLECTION && change.kind == PendingChangeKind.ACTION
      ) {
        "The change ${change.id} is not an action on a chat."
      }
      val data = change.data
      fun field(key: String) =
          requireNotNull(data[key] as? String) { "The action ${change.id} has no $key." }
      val messageMap =
          requireNotNull(data[MESSAGE] as? Map<*, *>) {
            "The action ${change.id} has an invalid message."
          }
      val message = ChatMessage.fromMap(messageMap).copy(isPending = true)
      return ChatAction(
          type = ChatActionType.valueOf(field(TYPE)),
          chatId = field(CHAT_ID),
          message = message,
      )
    }
  }
}

/** The actions on chats still waiting, in order. */
fun PendingChangesStore.waitingChatActions(): List<ChatAction> =
    changes.value
        .filter { it.collection == CHAT_ACTIONS_COLLECTION }
        .map { ChatAction.fromPendingChange(it) }

/** The actions on the chat [chatId] still waiting, in order. */
fun PendingChangesStore.waitingChatActionsFor(chatId: String): List<ChatAction> =
    waitingChatActions().filter { it.chatId == chatId }
