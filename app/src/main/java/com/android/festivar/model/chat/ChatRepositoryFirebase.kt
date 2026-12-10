// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.chat

import android.util.Log
import com.android.festivar.model.connectivity.ConnectivityRepositoryProvider
import com.android.festivar.model.firestore.getOrThrowIfNotCached
import com.android.festivar.model.offline.PendingChange
import com.android.festivar.model.offline.PendingChangeKind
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
 * The fields of a chat only the actions change, as sending a message: an edit neither sends nor
 * compares them, so that a message sent since does not refuse it.
 */
val CHAT_ACTION_FIELDS = setOf("messages")

/**
 * Firestore-backed [ChatRepository] that persists chats and their messages and members. A chat is
 * read with the edit and the messages still waiting for it in [pendingChanges], and offline an edit
 * or a message is kept there until it is sent.
 *
 * @param db Firestore instance used to access chat documents.
 * @param pendingChanges where the changes made offline wait; the store of the app by default.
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
    val documents = chatCollection.getOrThrowIfNotCached().documents
    val retVal = documents.map { withWaitingChanges(documentToChat(it)) }
    return retVal
  }

  override suspend fun getChat(chatId: String): Chat {
    val document = chatCollection.document(chatId).getOrThrowIfNotCached()
    if (!document.exists()) {
      Log.e(
          TAG,
          "Chat '$chatId' does not exist",
      )
      throw NoSuchElementException("Chat '$chatId' does not exist.")
    }
    val chat = withWaitingChanges(documentToChat(document))
    return chat
  }

  override suspend fun getChatsForEvent(eventId: String): List<Chat> {
    val eventChatsDoc =
        chatCollection.whereEqualTo("eventId", eventId).getOrThrowIfNotCached().documents
    val eventChats = eventChatsDoc.map { withWaitingChanges(documentToChat(it)) }
    return eventChats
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
    // Behind an edit still waiting, the edit waits too, so that they are sent in order.
    if (!isOnline() || pendingChanges().isWaiting(CHAT_COLLECTION_PATH, chatId)) {
      keepEdit(chatId, newValue)
      return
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
          // Only what an edit changes: a message sent meanwhile is kept.
          transaction.update(
              document,
              mapOf("name" to newValue.name, "members" to newValue.members),
          )
        }
        .await()
  }

  /**
   * Keeps the edit of chat [chatId] until it is sent, with the chat as the phone has it, so that it
   * is sent only if no one changed its name or its members since. Returns once it is kept, without
   * the server.
   *
   * @throws NoSuchElementException if the chat does not exist.
   * @throws com.android.festivar.model.firestore.NotCachedException if the app is offline and the
   *   chat was never loaded.
   */
  private suspend fun keepEdit(chatId: String, newValue: Chat) {
    val stored = chatCollection.document(chatId).getOrThrowIfNotCached()
    if (!stored.exists()) throw NoSuchElementException("Chat '$chatId' does not exist.")
    pendingChanges()
        .add(
            PendingChange(
                id = UUID.randomUUID().toString(),
                collection = CHAT_COLLECTION_PATH,
                documentId = chatId,
                kind = PendingChangeKind.EDIT,
                // The whole chat but its messages, as for the other documents: once an edit is
                // sent, an edit merged into it meanwhile is compared with these data.
                data =
                    stored.data.orEmpty() - CHAT_ACTION_FIELDS +
                        mapOf("name" to newValue.name, "members" to newValue.members),
                // Not used when an edit of the chat already waits: the store keeps the base of
                // that one, the chat as the phone had it before the first edit.
                baseData = stored.data,
            )
        )
  }

  /**
   * [chat] as the changes still waiting for it leave it, so that what was done offline is shown at
   * once. Only for the reads: a write made from it would send them before their turn.
   */
  private fun withWaitingChanges(chat: Chat): Chat = withWaitingMessages(withWaitingEdit(chat))

  /** [chat] with the messages still waiting for it. One already stored is shown once. */
  private fun withWaitingMessages(chat: Chat): Chat =
      pendingChanges().waitingMessages(chat.chatId).fold(chat) { shown, message ->
        if (shown.messages.any { it.messageId == message.messageId }) shown
        else shown.addMessage(message)
      }

  /** [chat] as the edit still waiting for it leaves it. */
  private fun withWaitingEdit(chat: Chat): Chat {
    val edit =
        pendingChanges().changes.value.firstOrNull {
          it.collection == CHAT_COLLECTION_PATH && it.documentId == chat.chatId
        } ?: return chat
    return chat.copy(
        name = edit.data["name"] as? String ?: chat.name,
        members = (edit.data["members"] as? List<*>)?.filterIsInstance<String>() ?: chat.members,
    )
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
    // Behind a message of the chat still waiting, it waits too, so that they are sent in order.
    val store = pendingChanges()
    if (!isOnline() || store.waitingMessages(chatId).isNotEmpty()) {
      // Checked on the chat as the phone has it: a chat that does not exist or a duplicated id
      // throws, and nothing is kept.
      getChat(chatId).addMessage(message)
      store.add(WaitingMessage(chatId, message).toPendingChange())
      return
    }
    try {
      updateChat(chatId) { it.addMessage(message) }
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
