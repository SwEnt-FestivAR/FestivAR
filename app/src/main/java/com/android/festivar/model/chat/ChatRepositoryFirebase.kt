// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.model.chat

import android.util.Log
import com.android.festivar.model.connectivity.ConnectivityRepositoryProvider
import com.android.festivar.model.firestore.getOrThrowIfNotCached
import com.android.festivar.model.offline.PendingChangesStore
import com.android.festivar.model.offline.PendingChangesStoreProvider
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import java.util.UUID
import kotlinx.coroutines.tasks.await

const val CHAT_COLLECTION_PATH = "chats"
private const val TAG = "ChatRepositoryFirebase"

/**
 * Firestore-backed [ChatRepository] that persists chats and their messages and members.
 *
 * @param db Firestore instance used to access chat documents.
 * @param pendingChanges where the actions made offline wait; the store of the app by default.
 * @param isOnline tells whether the app is online; the connectivity of the app by default.
 */
class ChatRepositoryFirebase(
    private val db: FirebaseFirestore,
    private val pendingChanges: () -> PendingChangesStore = { PendingChangesStoreProvider.store },
    private val isOnline: () -> Boolean = {
      ConnectivityRepositoryProvider.repository.isOnline.value
    },
) : ChatRepository {
  private val chatCollection
    get() = db.collection(CHAT_COLLECTION_PATH)

  override fun getNewUid(): String {
    return UUID.randomUUID().toString()
  }

  override suspend fun getAllChats(): List<Chat> {
    val documents = chatCollection.getOrThrowIfNotCached(isOnline).documents
    val chats = documents.map { documentToChat(it) }
    return chats.map { chat ->
      chat.withWaitingMessages(pendingChanges().waitingChatActionsFor(chat.chatId))
    }
  }

  override suspend fun getChat(chatId: String): Chat {
    val document = chatCollection.document(chatId).getOrThrowIfNotCached(isOnline)
    if (!document.exists()) {
      Log.e(
          TAG,
          "Chat '$chatId' does not exist",
      )
      throw NoSuchElementException("Chat '$chatId' does not exist.")
    }
    val chat = documentToChat(document)
    return chat.withWaitingMessages(pendingChanges().waitingChatActionsFor(chatId))
  }

  override suspend fun getChatsForEvent(eventId: String): List<Chat> {
    val eventChatsDoc =
        chatCollection.whereEqualTo("eventId", eventId).getOrThrowIfNotCached(isOnline).documents
    val eventChats = eventChatsDoc.map { documentToChat(it) }
    return eventChats.map { chat ->
      chat.withWaitingMessages(pendingChanges().waitingChatActionsFor(chat.chatId))
    }
  }

  override suspend fun addChat(chat: Chat) {
    val document = chatCollection.document(chat.chatId)
    db.runTransaction { transaction ->
          val exists = transaction.get(document).exists()
          if (exists) {
            Log.e(
                TAG,
                "Chat '${chat.chatId}' already exists",
            )
            throw IllegalArgumentException("A Chat with chatId '${chat.chatId}' already exists.")
          }
          transaction.set(document, toFirestoreData(chat))
        }
        .await()
  }

  override suspend fun editChat(chatId: String, newValue: Chat) {
    if (chatId != newValue.chatId) {
      Log.e(
          TAG,
          "Edited chat '$chatId' does not keep its chatId",
      )
      throw IllegalArgumentException("The edited Chat must keep its existing chatId.")
    }
    val document = chatCollection.document(chatId)
    db.runTransaction { transaction ->
          if (!transaction.get(document).exists()) {
            Log.e(
                TAG,
                "Chat '$chatId' does not exist",
            )
            throw NoSuchElementException("Chat '$chatId' does not exist.")
          }
          transaction.update(
              document,
              toFirestoreData(newValue),
          )
        }
        .await()
  }

  override suspend fun deleteChat(chatId: String) {
    val document = chatCollection.document(chatId)
    db.runTransaction { transaction ->
          val docEsxists = transaction.get(document).exists()
          if (!docEsxists) {
            Log.e(
                TAG,
                "Chat '$chatId' does not exist",
            )
            throw NoSuchElementException("Chat '$chatId' does not exist.")
          }
          transaction.delete(document)
        }
        .await()
  }

  override suspend fun addMessage(chatId: String, message: ChatMessage) {
    if (!isOnline()) {
      val action =
          ChatAction(
              type = ChatActionType.SEND_MESSAGE,
              chatId = chatId,
              message = message.copy(isPending = true),
          )
      pendingChanges().add(action.toPendingChange())
      return
    }
    try {
      updateChat(chatId) { it.addMessage(message.copy(isPending = false)) }
    } catch (e: FirebaseFirestoreException) {
      if (e.code == FirebaseFirestoreException.Code.INVALID_ARGUMENT) {
        // Messages share one document; Firestore caps it at 1 MiB. Keep the draft and explain that
        // users need a new chat instead of silently dropping older messages.
        throw ChatDocumentFullException(e)
      }
      throw e
    }
  }

  override suspend fun deleteMessage(chatId: String, messageId: String) =
      updateChat(chatId) { it.deleteMessage(messageId) }

  override suspend fun addMember(chatId: String, userId: String) =
      updateChat(chatId) { it.addMember(userId) }

  override suspend fun removeMember(chatId: String, userId: String) =
      updateChat(chatId) { it.removeMember(userId) }

  private suspend fun updateChat(chatId: String, change: (Chat) -> Chat) {
    val document = chatCollection.document(chatId)
    db.runTransaction { transaction ->
          val snapshot = transaction.get(document)
          val snapExists = snapshot.exists()
          if (!snapExists) {
            Log.e(TAG, "Chat '$chatId' does not exist")
            throw NoSuchElementException("Chat '$chatId' does not exist.")
          }
          transaction.update(
              document,
              toFirestoreData(change(documentToChat(snapshot))),
          )
        }
        .await()
  }

  private fun toFirestoreData(chat: Chat): Map<String, Any> =
      mapOf(
          "chatId" to chat.chatId,
          "eventId" to chat.eventId,
          "name" to chat.name,
          "members" to chat.members,
          "messages" to chat.messages.map { it.toMap() },
      )

  private fun documentToChat(document: DocumentSnapshot): Chat {
    if (!document.exists()) {
      Log.e(
          TAG,
          "Chat '${document.id}' does not exist",
      )
      throw IllegalStateException("Chat '${document.id}' does not exist.")
    }

    val eventId = document.get("eventId") as? String
    if (eventId == null) {
      Log.e(
          TAG,
          "Chat '${document.id}' has a missing or invalid eventId",
      )
      throw IllegalArgumentException("Chat '${document.id}' has a missing or invalid eventId.")
    }

    val storedName = document.get("name")
    val name =
        when (storedName) {
          null -> DEFAULT_CHAT_NAME
          is String -> storedName
          else -> {
            Log.e(
                TAG,
                "Invalid chat name data for chat '${document.id}'",
            )
            throw IllegalArgumentException(
                "Invalid chat name data for chat '${document.id}': expected a string."
            )
          }
        }

    val storedMembers = document.get("members")
    val members =
        when (storedMembers) {
          null -> emptyList()
          is List<*> ->
              storedMembers.map { value ->
                value as? String
                    ?: run {
                      Log.e(
                          TAG,
                          "Invalid chat member data for chat '${document.id}'",
                      )
                      throw IllegalArgumentException(
                          "Invalid chat member data for chat '${document.id}': $value"
                      )
                    }
              }
          else -> {
            Log.e(
                TAG,
                "Invalid chat member data for chat '${document.id}'",
            )
            throw IllegalArgumentException(
                "Invalid chat member data for chat '${document.id}': expected a list."
            )
          }
        }

    val storedMessages = document.get("messages")
    val messages =
        when (storedMessages) {
          null -> emptyList()
          is List<*> ->
              storedMessages.map { value ->
                val map =
                    value as? Map<*, *>
                        ?: run {
                          Log.e(
                              TAG,
                              "Invalid chat message data for chat '${document.id}'",
                          )
                          throw IllegalArgumentException(
                              "Invalid chat message data for chat '${document.id}'."
                          )
                        }
                try {
                  ChatMessage.fromMap(map)
                } catch (e: IllegalArgumentException) {
                  Log.e(
                      TAG,
                      "Invalid chat message data for chat '${document.id}'",
                      e,
                  )
                  throw IllegalArgumentException(
                      "Invalid chat message data for chat '${document.id}': ${e.message}",
                      e,
                  )
                }
              }
          else -> {
            Log.e(
                TAG,
                "Invalid chat message data for chat '${document.id}'",
            )
            throw IllegalArgumentException(
                "Invalid chat message data for chat '${document.id}': expected a list."
            )
          }
        }

    return Chat(
        chatId = document.getString("chatId") ?: document.id,
        eventId = eventId,
        name = name,
        messages = messages,
        members = members,
    )
  }
}
