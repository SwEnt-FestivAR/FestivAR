// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.chat

import com.android.festivar.model.datarepository.DataRepository
import com.android.festivar.model.event.role.Permission
import com.android.festivar.model.offline.PendingChange
import com.android.festivar.model.offline.PendingChangeReplayer
import com.android.festivar.model.offline.ReplayResult
import com.android.festivar.model.offline.replayAction

private const val TAG = "ChatMessageReplayer"

/**
 * Sends the messages written offline, on reconnect, in the order they were written, on the latest
 * data of the server: one the server already has counts as sent, and one its author can no longer
 * write is refused, as the chat screen checks it online. The author must still see the chats of the
 * event, and be a member of the chat unless it is the general chat of the event.
 *
 * @param data sends the messages on the server as it is, without the changes still waiting:
 *   otherwise it would read its own message as already sent.
 */
class ChatMessageReplayer(private val data: DataRepository) : PendingChangeReplayer {
  override val collection = CHAT_MESSAGES_COLLECTION

  override suspend fun replay(change: PendingChange): ReplayResult =
      replayAction(
          TAG,
          change,
          gone = "The chat or its event",
          read = WaitingMessage::fromPendingChange,
          apply = ::send,
          refreshCache = { chats().getChat(it.chatId) },
      )

  /** Sends [waiting] unless the server has it or its author can no longer write in the chat. */
  private suspend fun send(waiting: WaitingMessage): ReplayResult {
    val chats = chats()
    val chat = chats.getChat(waiting.chatId)
    val message = waiting.message
    if (chat.messages.any { it.messageId == message.messageId }) return ReplayResult.Applied
    val event = data.eventsRepository.getEvent(chat.eventId)
    val author = message.authorId
    val canWrite =
        author in event.roles &&
            event.canAct(author, Permission.CAN_SEE_CHAT) &&
            chat.chatId in event.chatIds &&
            (chat.chatId == chat.eventId || author in chat.members)
    if (!canWrite) return ReplayResult.Refused("The author can no longer write in this chat.")
    return try {
      chats.addMessage(chat.chatId, message)
      ReplayResult.Applied
    } catch (_: ChatDocumentFullException) {
      // Not a failure of the server: sent again, it would stop the sync on it forever.
      ReplayResult.Refused("The chat is full.")
    }
  }

  /** The chats of [data]. A repository without them cannot send any message. */
  private fun chats(): ChatRepository =
      checkNotNull(data.chatRepository) { "Chat repository is not configured." }
}
