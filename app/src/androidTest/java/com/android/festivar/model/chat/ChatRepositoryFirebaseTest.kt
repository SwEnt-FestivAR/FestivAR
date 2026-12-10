// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.chat

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.FirebaseEmulatorSetup
import com.android.festivar.model.firestore.NotCachedException
import com.android.festivar.model.offline.EditReplayer
import com.android.festivar.model.offline.PendingChange
import com.android.festivar.model.offline.PendingChangesStore
import com.android.festivar.model.offline.ReplayResult
import com.android.festivar.whileOffline
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.firestore
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ChatRepositoryFirebaseTest {
  private lateinit var repository: ChatRepositoryFirebase
  private val sentAt = ZonedDateTime.of(2026, 11, 20, 16, 0, 0, 0, ZoneOffset.UTC)

  @Before
  fun setUp() {
    FirebaseEmulatorSetup.configure()
    runBlocking { Firebase.auth.signInAnonymously().await() }
    repository = ChatRepositoryFirebase(Firebase.firestore)
  }

  @After
  fun tearDown() {
    runBlocking {
      val chats = Firebase.firestore.collection(CHAT_COLLECTION_PATH).get().await()
      for (document in chats.documents) {
        if (document.id.startsWith("chat-test-") || document.id.startsWith("chat-corrupt-")) {
          document.reference.delete().await()
        }
      }
      Firebase.auth.signOut()
    }
  }

  /** Breaks if UID generation returns blank or duplicate identifiers. */
  @Test
  fun getNewUid_returnsUniqueNonBlankIds() {
    val first = repository.getNewUid()
    val second = repository.getNewUid()

    assertTrue(first.isNotBlank())
    assertNotEquals(first, second)
  }

  /**
   * Breaks if a chat is not read back as it was added or edited, an edit with another id or a
   * second add is accepted, or a deleted chat can still be read, edited or deleted.
   */
  @Test
  fun chatCrud_roundTripsAndValidates() {
    runBlocking {
      val chat =
          Chat(
              chatId = "chat-test-${UUID.randomUUID()}",
              eventId = "event-test",
              members = listOf("u1"),
          )

      repository.addChat(chat)
      assertEquals(chat, repository.getChat(chat.chatId))
      assertEquals(listOf(chat), repository.getChatsForEvent(chat.eventId))
      assertTrue(repository.getAllChats().contains(chat))

      val updated = chat.copy(members = listOf("u1", "u2"))
      repository.editChat(chat.chatId, updated)
      assertEquals(updated, repository.getChat(chat.chatId))
      assertThrows(IllegalArgumentException::class.java) {
        runBlocking { repository.editChat(chat.chatId, updated.copy(chatId = "different-id")) }
      }

      assertThrows(IllegalArgumentException::class.java) {
        runBlocking { repository.addChat(chat) }
      }

      repository.deleteChat(chat.chatId)
      assertThrows(NoSuchElementException::class.java) {
        runBlocking { repository.getChat(chat.chatId) }
      }
      assertThrows(NoSuchElementException::class.java) {
        runBlocking { repository.editChat(chat.chatId, updated) }
      }
      assertThrows(NoSuchElementException::class.java) {
        runBlocking { repository.deleteChat(chat.chatId) }
      }
    }
  }

  /** Breaks if an edit made from an old copy of a chat erases a message sent meanwhile. */
  @Test
  fun editChat_keepsAMessageSentMeanwhile() = runBlocking {
    val chat =
        Chat(
            chatId = "chat-test-${UUID.randomUUID()}",
            eventId = "event-test",
            members = listOf("u1"),
        )
    repository.addChat(chat)
    val message = ChatMessage("m1", "u1", sentAt, MessageContent.Text("Hello"))
    repository.addMessage(chat.chatId, message)

    repository.editChat(chat.chatId, chat.copy(name = "Bar", members = listOf("u1", "u2")))

    assertEquals(
        chat.copy(name = "Bar", members = listOf("u1", "u2"), messages = listOf(message)),
        repository.getChat(chat.chatId),
    )
  }

  /** Breaks if event lookup omits chats or includes chats from another event. */
  @Test
  fun getChatsForEvent_returnsEveryLinkedChatOnly() = runBlocking {
    val first = Chat("chat-test-${UUID.randomUUID()}", "event-a")
    val second = Chat("chat-test-${UUID.randomUUID()}", "event-a")
    val other = Chat("chat-test-${UUID.randomUUID()}", "event-b")

    repository.addChat(first)
    repository.addChat(second)
    repository.addChat(other)

    val found = repository.getChatsForEvent("event-a")
    assertEquals(setOf(first.chatId, second.chatId), found.map { it.chatId }.toSet())
  }

  /**
   * Breaks if messages are not read back in the order they were added, a deleted message stays,
   * deleting an unknown message is accepted, or a message is added to an unknown chat.
   */
  @Test
  fun messageOperations_roundTripChronologicallyAndValidate() {
    runBlocking {
      val chat = Chat("chat-test-${UUID.randomUUID()}", "event-test")
      val first = ChatMessage("m1", "u1", sentAt, MessageContent.Text("First", "image.jpg"))
      val second = ChatMessage("m2", "u2", sentAt.plusHours(1), MessageContent.Text("Second"))

      repository.addChat(chat)
      repository.addMessage(chat.chatId, first)
      repository.addMessage(chat.chatId, second)

      assertEquals(listOf(first, second), repository.getChat(chat.chatId).messages)
      repository.deleteMessage(chat.chatId, "m1")
      assertEquals(listOf(second), repository.getChat(chat.chatId).messages)

      assertThrows(IllegalArgumentException::class.java) {
        runBlocking { repository.deleteMessage(chat.chatId, "missing") }
      }
      assertThrows(NoSuchElementException::class.java) {
        runBlocking { repository.addMessage("chat-test-missing-${UUID.randomUUID()}", first) }
      }
    }
  }

  /**
   * Breaks if an added member is not saved at the end, a removed member stays, or adding a member
   * twice is accepted.
   */
  @Test
  fun memberOperations_roundTripAndValidate() {
    runBlocking {
      val chat = Chat("chat-test-${UUID.randomUUID()}", "event-test", members = listOf("u1"))

      repository.addChat(chat)
      repository.addMember(chat.chatId, "u2")
      assertEquals(listOf("u1", "u2"), repository.getChat(chat.chatId).members)

      repository.removeMember(chat.chatId, "u1")
      assertEquals(listOf("u2"), repository.getChat(chat.chatId).members)

      assertThrows(IllegalArgumentException::class.java) {
        runBlocking { repository.addMember(chat.chatId, "u2") }
      }
    }
  }

  /**
   * Breaks if a chat whose messages are not maps is read instead of refused with an error naming
   * the chat.
   */
  @Test
  fun getChat_rejectsCorruptMessageData() = runBlocking {
    val chatId = "chat-corrupt-${UUID.randomUUID()}"
    Firebase.firestore
        .collection(CHAT_COLLECTION_PATH)
        .document(chatId)
        .set(
            mapOf(
                "chatId" to chatId,
                "eventId" to "event-test",
                "members" to emptyList<String>(),
                "messages" to listOf("not-a-message"),
            )
        )
        .await()

    val error =
        assertThrows(IllegalArgumentException::class.java) {
          runBlocking { repository.getChat(chatId) }
        }
    assertTrue(error.message!!.contains(chatId))
  }

  /**
   * Breaks if a chat stored with only its eventId does not take its document id as chatId and the
   * defaults for the other fields.
   */
  @Test
  fun getChat_defaultsMissingOptionalFieldsAndChatId() = runBlocking {
    val chatId = "chat-corrupt-${UUID.randomUUID()}"
    Firebase.firestore
        .collection(CHAT_COLLECTION_PATH)
        .document(chatId)
        .set(mapOf("eventId" to "event-test"))
        .await()

    assertEquals(Chat(chatId = chatId, eventId = "event-test"), repository.getChat(chatId))
  }

  /** Breaks if custom chat names are lost during storage or retrieval. */
  @Test
  fun getChat_readsStoredCustomName() = runBlocking {
    val chatId = "chat-test-${UUID.randomUUID()}"
    val chat = Chat(chatId = chatId, eventId = "event-test", name = "Stage Team")

    repository.addChat(chat)
    assertEquals(chat, repository.getChat(chatId))
  }

  /**
   * Breaks if a chat stored without eventId, or with an eventId, name, members or messages of the
   * wrong type, is read instead of refused with an error naming the chat.
   */
  @Test
  fun getChat_rejectsMissingEventAndInvalidMemberOrMessageData() = runBlocking {
    val chats = Firebase.firestore.collection(CHAT_COLLECTION_PATH)
    val missingEventChatId = "chat-corrupt-${UUID.randomUUID()}"
    val invalidEventChatId = "chat-corrupt-${UUID.randomUUID()}"
    val invalidNameChatId = "chat-corrupt-${UUID.randomUUID()}"
    val memberChatId = "chat-corrupt-${UUID.randomUUID()}"
    val invalidMemberChatId = "chat-corrupt-${UUID.randomUUID()}"
    val messageChatId = "chat-corrupt-${UUID.randomUUID()}"
    val malformedMessageChatId = "chat-corrupt-${UUID.randomUUID()}"
    chats.document(missingEventChatId).set(mapOf("members" to emptyList<String>())).await()
    chats.document(invalidEventChatId).set(mapOf("eventId" to 42)).await()
    chats.document(invalidNameChatId).set(mapOf("eventId" to "event-test", "name" to 42)).await()
    chats.document(memberChatId).set(mapOf("eventId" to "event-test", "members" to "u1")).await()
    chats
        .document(invalidMemberChatId)
        .set(mapOf("eventId" to "event-test", "members" to listOf("u1", 42)))
        .await()
    chats
        .document(messageChatId)
        .set(mapOf("eventId" to "event-test", "messages" to "not-a-list"))
        .await()
    chats
        .document(malformedMessageChatId)
        .set(mapOf("eventId" to "event-test", "messages" to listOf(mapOf("messageId" to "m1"))))
        .await()

    for (chatId in
        listOf(
            missingEventChatId,
            invalidEventChatId,
            invalidNameChatId,
            memberChatId,
            invalidMemberChatId,
            messageChatId,
            malformedMessageChatId,
        )) {
      val error =
          assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repository.getChat(chatId) }
          }
      assertTrue(error.message!!.contains(chatId))
    }
  }

  /** Breaks if a chat read online cannot be read again offline. */
  @Test
  fun getChat_offline_returnsTheChatReadBefore() = runBlocking {
    val chat = Chat("chat-test-${UUID.randomUUID()}", "event-test", members = listOf("u1"))
    repository.addChat(chat)
    repository.getChat(chat.chatId)

    assertEquals(chat, whileOffline { repository.getChat(chat.chatId) })
  }

  /** Breaks if a chat never read fails offline with another error than not cached. */
  @Test
  fun getChat_offline_throwsNotCachedForAChatNeverRead() {
    runBlocking {
      whileOffline {
        assertThrows(NotCachedException::class.java) {
          runBlocking { repository.getChat("chat-test-${UUID.randomUUID()}") }
        }
      }
    }
  }

  /** Breaks if the chats of an event read online cannot be read again offline. */
  @Test
  fun getChatsForEvent_offline_returnsTheChatsReadBefore() = runBlocking {
    val chat = Chat("chat-test-${UUID.randomUUID()}", "event-${UUID.randomUUID()}")
    repository.addChat(chat)
    repository.getChatsForEvent(chat.eventId)

    assertEquals(listOf(chat), whileOffline { repository.getChatsForEvent(chat.eventId) })
  }

  /** Breaks if the chats of an event never read are shown offline as an empty list. */
  @Test
  fun getChatsForEvent_offline_throwsNotCachedForAnEventNeverRead() {
    runBlocking {
      whileOffline {
        assertThrows(NotCachedException::class.java) {
          runBlocking { repository.getChatsForEvent("event-${UUID.randomUUID()}") }
        }
      }
    }
  }

  /** Breaks if the chats read online are not listed again offline. */
  @Test
  fun getAllChats_offline_returnsTheChatsReadBefore() = runBlocking {
    val chat = Chat("chat-test-${UUID.randomUUID()}", "event-test")
    repository.addChat(chat)
    repository.getAllChats()

    // Other tests may have cached other chats, so only this one is looked for.
    assertTrue(whileOffline { repository.getAllChats() }.contains(chat))
  }

  private val replayer by lazy {
    EditReplayer(Firebase.firestore, CHAT_COLLECTION_PATH, CHAT_ACTION_FIELDS, "chat")
  }

  /** A chat of `event-test` with u1, stored and read before going offline. */
  private val stored =
      Chat(
          chatId = "chat-test-${UUID.randomUUID()}",
          eventId = "event-test",
          members = listOf("u1"),
      )

  /** The edit of [stored] into [edited] made offline. */
  private suspend fun keptEdit(edited: Chat): PendingChange {
    repository.addChat(stored)
    repository.getChat(stored.chatId)
    val store = PendingChangesStore()
    whileOffline {
      ChatRepositoryFirebase(Firebase.firestore, pendingChanges = { store }, isOnline = { false })
          .editChat(stored.chatId, edited)
    }
    return store.changes.value.single()
  }

  /**
   * Breaks if a chat edit made offline is not written on reconnect, or erases a message sent since.
   */
  @Test
  fun replay_chatEdit_writesTheNameAndTheMembersAndKeepsTheMessages() = runBlocking {
    val change = keptEdit(stored.copy(name = "Stage", members = listOf("u1", "u2")))
    val message = ChatMessage("m1", "u1", sentAt, MessageContent.Text("Hello"))
    repository.addMessage(stored.chatId, message)

    assertEquals(ReplayResult.Applied, replayer.replay(change))
    assertEquals(
        stored.copy(name = "Stage", members = listOf("u1", "u2"), messages = listOf(message)),
        repository.getChat(stored.chatId),
    )
  }

  /** Breaks if a chat edit made offline erases a name changed on the server since. */
  @Test
  fun replay_chatChangedOnTheServer_refusesTheEdit() = runBlocking {
    val change = keptEdit(stored.copy(name = "Stage"))
    repository.editChat(stored.chatId, stored.copy(name = "Bar"))

    assertTrue(replayer.replay(change) is ReplayResult.Refused)
    assertEquals("Bar", repository.getChat(stored.chatId).name)
  }

  /**
   * Breaks if an edit made while an earlier edit of the chat is being sent is refused once that one
   * is written: it is then compared with what the earlier edit wrote.
   */
  @Test
  fun replay_anEditMergedWhileTheFirstIsSent_isWrittenAfterIt() = runBlocking {
    repository.addChat(stored)
    repository.getChat(stored.chatId)
    val store = PendingChangesStore()
    val phone =
        ChatRepositoryFirebase(Firebase.firestore, pendingChanges = { store }, isOnline = { false })
    whileOffline { phone.editChat(stored.chatId, stored.copy(name = "Stage")) }
    val sent = store.changes.value.single()
    whileOffline { phone.editChat(stored.chatId, stored.copy(name = "Bar")) }

    assertEquals(ReplayResult.Applied, replayer.replay(sent))
    store.markApplied(sent)
    assertEquals(ReplayResult.Applied, replayer.replay(store.changes.value.single()))
    assertEquals("Bar", repository.getChat(stored.chatId).name)
  }
}
