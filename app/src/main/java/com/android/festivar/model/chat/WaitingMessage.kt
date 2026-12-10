// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.chat

import com.android.festivar.model.offline.PendingChange
import com.android.festivar.model.offline.PendingChangeKind
import com.android.festivar.model.offline.PendingChangesStore
import java.util.UUID

/** The collection of the pending changes that keep a [WaitingMessage], not a Firestore one. */
const val CHAT_MESSAGES_COLLECTION = "chat-messages"

/**
 * A message sent offline to the chat [chatId], sent on reconnect in the order it was written.
 *
 * @param chatId the chat it is sent to.
 * @param message the message, with its id, author and time of sending.
 */
data class WaitingMessage(val chatId: String, val message: ChatMessage) {

  /** The pending change that keeps this message, as its own document so it is never merged. */
  fun toPendingChange(): PendingChange {
    val id = UUID.randomUUID().toString()
    return PendingChange(
        id = id,
        collection = CHAT_MESSAGES_COLLECTION,
        documentId = id,
        kind = PendingChangeKind.ACTION,
        data = mapOf(CHAT_ID to chatId, MESSAGE to message.toMap()),
    )
  }

  companion object {
    private const val CHAT_ID = "chatId"
    private const val MESSAGE = "message"

    /** The message kept by [change]. Throws [IllegalArgumentException] if it keeps none. */
    fun fromPendingChange(change: PendingChange): WaitingMessage {
      require(
          change.collection == CHAT_MESSAGES_COLLECTION && change.kind == PendingChangeKind.ACTION
      ) {
        "The change ${change.id} is not a message."
      }
      val chatId =
          requireNotNull(change.data[CHAT_ID] as? String) {
            "The message ${change.id} has no chat."
          }
      val message =
          requireNotNull(change.data[MESSAGE] as? Map<*, *>) {
            "The message ${change.id} has no content."
          }
      return WaitingMessage(chatId, ChatMessage.fromMap(message))
    }
  }
}

/** The messages sent offline to the chat [chatId] that still wait, in the order they were sent. */
fun PendingChangesStore.waitingMessages(chatId: String): List<ChatMessage> =
    changes.value
        .filter { it.collection == CHAT_MESSAGES_COLLECTION && it.data["chatId"] == chatId }
        .map { WaitingMessage.fromPendingChange(it).message }
