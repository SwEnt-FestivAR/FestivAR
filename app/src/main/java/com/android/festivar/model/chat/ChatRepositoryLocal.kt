// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.chat

import java.util.UUID

/**
 * Represents a repository that manages a local list of chats.
 *
 * @param initialChats The [Chat] items the repository starts with. Their chat identifiers must be
 *   unique.
 */
class ChatRepositoryLocal(initialChats: List<Chat> = emptyList()) : ChatRepository {
  private val chats: MutableList<Chat> = initialChats.toMutableList()

  init {
    require(chats.map { it.chatId }.distinct().size == chats.size) {
      "ChatRepositoryLocal: initialChats contains two Chats with the same chatId"
    }
  }

  override fun getNewUid(): String = UUID.randomUUID().toString()

  override suspend fun getAllChats(): List<Chat> = chats.toList()

  override suspend fun getChat(chatId: String): Chat =
      chats.find { it.chatId == chatId }
          ?: throw NoSuchElementException("ChatRepositoryLocal: Chat $chatId not found")

  override suspend fun getChatsForEvent(eventId: String): List<Chat> = chats.filter {
    it.eventId == eventId
  }

  override suspend fun addChat(chat: Chat) {
    require(chats.none { it.chatId == chat.chatId }) {
      "ChatRepositoryLocal: a Chat with chatId ${chat.chatId} already exists"
    }
    chats.add(chat)
  }

  override suspend fun editChat(chatId: String, newValue: Chat) {
    require(newValue.chatId == chatId) {
      "ChatRepositoryLocal: newValue.chatId (${newValue.chatId}) must be equal to chatId " +
          "($chatId)"
    }

    val index = chats.indexOfFirst { it.chatId == chatId }
    if (index != -1) {
      chats[index] = chats[index].copy(name = newValue.name, members = newValue.members)
    } else {
      throw NoSuchElementException("ChatRepositoryLocal: Chat $chatId not found")
    }
  }

  override suspend fun deleteChat(chatId: String) {
    val index = chats.indexOfFirst { it.chatId == chatId }
    if (index != -1) {
      chats.removeAt(index)
    } else {
      throw NoSuchElementException("ChatRepositoryLocal: Chat $chatId not found")
    }
  }

  override suspend fun addMessage(chatId: String, message: ChatMessage) {
    replace(getChat(chatId).addMessage(message))
  }

  override suspend fun deleteMessage(chatId: String, messageId: String) {
    replace(getChat(chatId).deleteMessage(messageId))
  }

  override suspend fun addMember(chatId: String, userId: String) {
    replace(getChat(chatId).addMember(userId))
  }

  override suspend fun removeMember(chatId: String, userId: String) {
    replace(getChat(chatId).removeMember(userId))
  }

  /** Stores [chat] in place of the stored chat with its id, messages included. */
  private fun replace(chat: Chat) {
    chats[chats.indexOfFirst { it.chatId == chat.chatId }] = chat
  }
}
