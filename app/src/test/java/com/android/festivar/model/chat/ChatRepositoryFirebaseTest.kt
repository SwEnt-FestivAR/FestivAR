// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Gemini <noreply@google.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.chat

import com.android.festivar.model.offline.PendingChangesStore
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.SnapshotMetadata
import com.google.firebase.firestore.Source
import io.mockk.*
import java.lang.reflect.InvocationTargetException
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ChatRepositoryFirebaseTest {
  private val db = mockk<FirebaseFirestore>()
  private val collectionRef = mockk<CollectionReference>()
  private val documentRef = mockk<DocumentReference>()
  private val repository = ChatRepositoryFirebase(db)

  @Before
  fun setUp() {
    clearAllMocks()
  }

  private val sentAt = ZonedDateTime.of(2026, 11, 20, 16, 0, 0, 0, ZoneOffset.UTC)
  private val chat =
      Chat(
          chatId = "c1",
          eventId = "e1",
          name = "General",
          messages = listOf(ChatMessage("m1", "u1", sentAt, MessageContent.Text("Hello"))),
          members = listOf("u1", "u2"),
      )

  private val converter =
      ChatRepositoryFirebase::class
          .java
          .getDeclaredMethod("documentToChat", DocumentSnapshot::class.java)
          .apply { isAccessible = true }

  @Test
  fun getNewUid_returnsUniqueId() {
    val uid1 = repository.getNewUid()
    val uid2 = repository.getNewUid()
    assertNotNull(uid1)
    assertNotNull(uid2)
    assertTrue(uid1.isNotEmpty())
  }

  @Test
  fun documentToChat_rejectsNonexistentDocument() {
    val chatId = "missing-chat"
    val missingDoc =
        mockk<DocumentSnapshot> {
          every { exists() } returns false
          every { id } returns chatId
        }
    val invocationError =
        assertThrows(InvocationTargetException::class.java) {
          converter.invoke(repository, missingDoc)
        }

    assertEquals(IllegalStateException::class.java, invocationError.cause!!::class.java)
    assertEquals("Chat '$chatId' does not exist.", invocationError.cause!!.message)
  }

  @Test
  fun documentToChat_rejectsMissingEventId() {
    val chatId = "chat-1"
    val document = mockk<DocumentSnapshot>()
    every { document.exists() } returns true
    every { document.id } returns chatId
    every { document.get("eventId") } returns null
    val invocationError =
        assertThrows(InvocationTargetException::class.java) {
          converter.invoke(repository, document)
        }
    assertEquals(IllegalArgumentException::class.java, invocationError.cause!!::class.java)
  }

  /**
   * Breaks if a chat whose eventId is not a string escapes as another error than
   * IllegalArgumentException, which the chat lists skip.
   */
  @Test
  fun documentToChat_rejectsNonStringEventId() {
    val chatId = "chat-1"
    val document = mockk<DocumentSnapshot>()
    every { document.exists() } returns true
    every { document.id } returns chatId
    every { document.get("eventId") } returns 42L
    val invocationError =
        assertThrows(InvocationTargetException::class.java) {
          converter.invoke(repository, document)
        }
    assertEquals(IllegalArgumentException::class.java, invocationError.cause!!::class.java)
    assertTrue(invocationError.cause!!.message!!.contains(chatId))
  }

  /** Breaks if getAllChats fails to return the list of chats from Firestore. */
  @Test
  fun getAllChats_returnsList() = runTest {
    val docSnap = mockk<DocumentSnapshot>()
    val querySnapshot =
        mockk<QuerySnapshot> {
          every { isEmpty } returns false
          every { metadata } returns mockk<SnapshotMetadata> { every { isFromCache } returns false }
          every { documents } returns listOf(docSnap)
        }
    every { db.collection(any()) } returns collectionRef
    every { collectionRef.get() } returns Tasks.forResult(querySnapshot)
    every { docSnap.exists() } returns true
    every { docSnap.id } returns "c1"
    every { docSnap.get("eventId") } returns "e1"
    every { docSnap.get("name") } returns "General"
    every { docSnap.get("members") } returns listOf("u1")
    every { docSnap.get("messages") } returns emptyList<Any>()
    every { docSnap.getString("chatId") } returns "c1"

    val chats = repository.getAllChats()
    assertEquals(1, chats.size)
    assertEquals("c1", chats[0].chatId)
  }

  @Test
  fun getChat_success() = runTest {
    val docSnap = mockk<DocumentSnapshot>()
    every { db.collection(any()) } returns collectionRef
    every { collectionRef.document("c1") } returns documentRef
    every { documentRef.get() } returns Tasks.forResult(docSnap)
    every { docSnap.exists() } returns true
    every { docSnap.id } returns "c1"
    every { docSnap.get("eventId") } returns "e1"
    every { docSnap.get("name") } returns "General"
    every { docSnap.get("members") } returns listOf("u1")
    every { docSnap.get("messages") } returns emptyList<Any>()
    every { docSnap.getString("chatId") } returns "c1"

    val res = repository.getChat("c1")
    assertEquals("c1", res.chatId)
  }

  @Test
  fun getChat_throwsWhenNonexistent() {
    val docSnap = mockk<DocumentSnapshot>()
    every { db.collection(any()) } returns collectionRef
    every { collectionRef.document("c1") } returns documentRef
    every { documentRef.get() } returns Tasks.forResult(docSnap)
    every { docSnap.exists() } returns false
    every { docSnap.id } returns "c1"

    assertThrows(NoSuchElementException::class.java) { runBlocking { repository.getChat("c1") } }
  }

  @Test
  fun editChat_rejectsMismatchedId() {
    assertThrows(IllegalArgumentException::class.java) {
      runBlocking { repository.editChat("c1", chat.copy(chatId = "c2")) }
    }
  }

  @Test
  fun addMessage_throwsChatDocumentFullExceptionOnInvalidArgument() {
    every { db.collection(any()) } returns collectionRef
    every { collectionRef.document(any()) } returns documentRef
    every { db.runTransaction<Any>(any()) } throws
        FirebaseFirestoreException("Full", FirebaseFirestoreException.Code.INVALID_ARGUMENT)

    val message = ChatMessage("m1", "u1", sentAt, MessageContent.Text("Hello"))
    assertThrows(ChatDocumentFullException::class.java) {
      runBlocking { repository.addMessage("c1", message) }
    }
  }

  @Test
  fun addMessage_rethrowsFirebaseFirestoreExceptionWhenOtherCode() {
    every { db.collection(any()) } returns collectionRef
    every { collectionRef.document(any()) } returns documentRef
    every { db.runTransaction<Any>(any()) } throws
        FirebaseFirestoreException("Aborted", FirebaseFirestoreException.Code.ABORTED)

    val message = ChatMessage("m1", "u1", sentAt, MessageContent.Text("Hello"))
    val ex =
        assertThrows(FirebaseFirestoreException::class.java) {
          runBlocking { repository.addMessage("c1", message) }
        }
    assertEquals(FirebaseFirestoreException.Code.ABORTED, ex.code)
  }

  /** Breaks if calling addMessage offline fails to add a ChatAction to pending changes store. */
  @Test
  fun addMessage_offline_queuesPendingChange() = runTest {
    val store = PendingChangesStore()
    val repo = ChatRepositoryFirebase(db, pendingChanges = { store }, isOnline = { false })
    val message = ChatMessage("m1", "u1", sentAt, MessageContent.Text("Offline message"))

    repo.addMessage("c1", message)

    val actions = store.waitingChatActions()
    assertEquals(1, actions.size)
    assertEquals("c1", actions[0].chatId)
    assertEquals("m1", actions[0].message.messageId)
    assertTrue(actions[0].message.isPending)
  }

  /** Breaks if getChat offline fails to merge waiting pending messages into the retrieved chat. */
  @Test
  fun getChat_offline_mergesWaitingMessages() = runTest {
    val store = PendingChangesStore()
    val pendingMessage =
        ChatMessage("m_pending", "u1", sentAt.plusMinutes(5), MessageContent.Text("Pending"))
    store.add(ChatAction(ChatActionType.SEND_MESSAGE, "c1", pendingMessage).toPendingChange())

    val docSnap = mockk<DocumentSnapshot>()
    every { db.collection(any()) } returns collectionRef
    every { collectionRef.document("c1") } returns documentRef
    every { documentRef.get(Source.CACHE) } returns Tasks.forResult(docSnap)
    every { docSnap.exists() } returns true
    every { docSnap.id } returns "c1"
    every { docSnap.get("eventId") } returns "e1"
    every { docSnap.get("name") } returns "General"
    every { docSnap.get("members") } returns listOf("u1")
    every { docSnap.get("messages") } returns emptyList<Any>()
    every { docSnap.getString("chatId") } returns "c1"

    val repo = ChatRepositoryFirebase(db, pendingChanges = { store }, isOnline = { false })
    val res = repo.getChat("c1")

    assertEquals(1, res.messages.size)
    assertEquals("m_pending", res.messages[0].messageId)
    assertTrue(res.messages[0].isPending)
  }
}
