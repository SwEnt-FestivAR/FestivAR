// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.model.chat

import com.android.festivar.model.datarepository.DataRepository
import com.android.festivar.model.images.StoredImage
import com.android.festivar.model.offline.PendingChange
import com.android.festivar.model.offline.PendingChangeReplayer
import com.android.festivar.model.offline.ReplayResult
import com.android.festivar.model.offline.replayAction
import java.io.File

private const val TAG = "ChatActionReplayer"

/**
 * Sends the chat actions made offline, on reconnect. Each one is done again on the latest data of
 * the server, and refused if it is no longer possible: the chat or its event was deleted, or the
 * user is no longer a member.
 *
 * @param data does the actions on the server as it is, without the changes still waiting.
 */
class ChatActionReplayer(
    private val data: DataRepository,
) : PendingChangeReplayer {
  override val collection = CHAT_ACTIONS_COLLECTION

  override suspend fun replay(change: PendingChange): ReplayResult =
      replayAction(
          TAG,
          change,
          gone = "The chat, its event or the user",
          read = ChatAction::fromPendingChange,
          apply = ::apply,
          refreshCache = ::refreshCache,
      )

  private suspend fun apply(action: ChatAction): ReplayResult {
    val chatRepository = checkNotNull(data.chatRepository) { "Chat repository is not configured." }
    val chat = chatRepository.getChat(action.chatId)
    val event = data.eventsRepository.getEvent(chat.eventId)

    val authorId = action.message.authorId
    if (authorId !in event.roles) {
      return ReplayResult.Refused("The author is no longer a member of the event.")
    }
    if (chat.members.isNotEmpty() && authorId !in chat.members) {
      return ReplayResult.Refused("The author is no longer a member of the chat.")
    }

    var messageToSend = action.message.copy(isPending = false)
    val content = messageToSend.content
    if (content is MessageContent.Text && content.imageUrl != null) {
      val url = content.imageUrl
      if (url.startsWith("file:") || url.startsWith("/")) {
        val path = url.removePrefix("file:")
        val file = File(path)
        if (file.exists()) {
          val uploadedUrl = data.imageStorage.upload(StoredImage(file), "chat")
          messageToSend = messageToSend.copy(content = content.copy(imageUrl = uploadedUrl))
        }
      }
    }

    chatRepository.addMessage(action.chatId, messageToSend)
    return ReplayResult.Applied
  }

  private suspend fun refreshCache(action: ChatAction) {
    val chatRepository = checkNotNull(data.chatRepository) { "Chat repository is not configured." }
    chatRepository.getChat(action.chatId)
  }
}
