// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.chat

import com.android.festivar.model.connectivity.ConnectivityRepositoryLocal
import com.android.festivar.model.connectivity.ConnectivityRepositoryProvider
import com.android.festivar.model.offline.PendingChange
import com.android.festivar.model.offline.PendingChangeKind
import com.android.festivar.model.offline.PendingChangesStore
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.Transaction
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * [ChatRepositoryFirebase] with a fake Firestore and the edits made offline in its store. `c1` is
 * stored in `e1`, named "General", with alice and one message. Under Robolectric for the JSON of
 * the store.
 */
@RunWith(RobolectricTestRunner::class)
class ChatRepositoryFirebaseFakeDbTest {
  private val db = mockk<FirebaseFirestore>(relaxed = true)
  private val chats = mockk<CollectionReference>(relaxed = true)
  private val c1Reference = mockk<DocumentReference>(relaxed = true)
  private val store = PendingChangesStore()

  private val sentAt = ZonedDateTime.of(2026, 11, 20, 16, 0, 0, 0, ZoneOffset.UTC)
  private val c1 =
      Chat(
          chatId = "c1",
          eventId = "e1",
          name = "General",
          messages = listOf(ChatMessage("m1", "alice", sentAt, MessageContent.Text("Hello"))),
          members = listOf("alice"),
      )

  /** The fields `c1` is stored with. */
  private val c1Fields =
      mapOf(
          "chatId" to "c1",
          "eventId" to "e1",
          "name" to "General",
          "members" to listOf("alice"),
          "messages" to c1.messages.map { it.toMap() },
      )

  private lateinit var c1Document: DocumentSnapshot

  @Before
  fun setUp() {
    // The reads ask the shared connectivity whether to read the cache only: online here.
    ConnectivityRepositoryProvider.repository = ConnectivityRepositoryLocal(online = true)
    every { db.collection(CHAT_COLLECTION_PATH) } returns chats
    c1Document = documentOf("c1", c1Fields)
    every { c1Reference.get() } returns Tasks.forResult(c1Document)
    every { c1Reference.get(any<Source>()) } returns Tasks.forResult(c1Document)
    every { chats.document("c1") } returns c1Reference
  }

  @After
  fun tearDown() {
    ConnectivityRepositoryProvider.reset()
  }

  private fun repository(online: Boolean) =
      ChatRepositoryFirebase(db, pendingChanges = { store }, isOnline = { online })

  /** A stored chat [id] with [fields], or one that does not exist if [fields] is null. */
  private fun documentOf(id: String, fields: Map<String, Any?>?): DocumentSnapshot {
    val document = mockk<DocumentSnapshot>(relaxed = true)
    every { document.id } returns id
    every { document.exists() } returns (fields != null)
    every { document.data } returns fields
    every { document.getString("chatId") } returns fields?.get("chatId") as? String
    every { document.get(any<String>()) } answers { fields?.get(firstArg()) }
    return document
  }

  /** An edit of the chat [chatId] waiting in the store, with [data] as its new fields. */
  private suspend fun editWaits(chatId: String, data: Map<String, Any?>) {
    store.add(
        PendingChange(
            id = "edit-$chatId",
            collection = CHAT_COLLECTION_PATH,
            documentId = chatId,
            kind = PendingChangeKind.EDIT,
            data = data,
            baseData = emptyMap(),
        )
    )
  }

  /** [query] reads [documents]. */
  private fun reads(query: Query, documents: List<DocumentSnapshot>) {
    val snapshot = mockk<QuerySnapshot>(relaxed = true)
    every { snapshot.documents } returns documents
    every { snapshot.isEmpty } returns documents.isEmpty()
    every { query.get() } returns Tasks.forResult(snapshot)
    every { query.get(any<Source>()) } returns Tasks.forResult(snapshot)
  }

  /**
   * Breaks if an edit made offline is written at once, or is not kept as the chat the phone has
   * with only its name and its members changed and without its messages, compared with that chat.
   */
  @Test
  fun editChat_offline_keepsTheNameAndTheMembersWithTheStoredChat() = runTest {
    repository(online = false)
        .editChat("c1", c1.copy(name = "Stage", members = listOf("alice", "bob")))

    verify(exactly = 0) { db.runTransaction(any<Transaction.Function<Any>>()) }
    val edit = store.changes.value.single()
    assertEquals(CHAT_COLLECTION_PATH, edit.collection)
    assertEquals("c1", edit.documentId)
    assertEquals(PendingChangeKind.EDIT, edit.kind)
    assertEquals(
        c1Fields - "messages" + mapOf("name" to "Stage", "members" to listOf("alice", "bob")),
        edit.data,
    )
    assertEquals(c1Fields, edit.baseData)
  }

  /**
   * Breaks if an edit made online while another edit of the chat waits is written before it, or is
   * kept instead of replacing the edit waiting.
   */
  @Test
  fun editChat_online_waitsBehindAnEditOfTheChat() = runTest {
    repository(online = false).editChat("c1", c1.copy(name = "Stage"))

    repository(online = true).editChat("c1", c1.copy(name = "Bar"))

    verify(exactly = 0) { db.runTransaction(any<Transaction.Function<Any>>()) }
    assertEquals("Bar", store.changes.value.single().data["name"])
  }

  /** Breaks if the edit of a chat that does not exist is kept offline instead of refused. */
  @Test
  fun editChat_offline_aChatThatDoesNotExist_throwsAndIsNotKept() {
    val missing = mockk<DocumentReference>(relaxed = true)
    val nothing = documentOf("c9", null)
    every { missing.get() } returns Tasks.forResult(nothing)
    every { missing.get(any<Source>()) } returns Tasks.forResult(nothing)
    every { chats.document("c9") } returns missing

    assertThrows(NoSuchElementException::class.java) {
      runBlocking { repository(online = false).editChat("c9", c1.copy(chatId = "c9")) }
    }
    assertTrue(store.changes.value.isEmpty())
  }

  /**
   * Breaks if a waiting edit is not shown in every read, or if it hides the messages of the server,
   * which only the actions change.
   */
  @Test
  fun aWaitingEdit_isShownInEveryRead() = runTest {
    editWaits("c1", mapOf("name" to "Stage", "members" to listOf("alice", "bob")))
    val edited = c1.copy(name = "Stage", members = listOf("alice", "bob"))
    val ofE1 = mockk<Query>(relaxed = true)
    reads(ofE1, listOf(c1Document))
    every { chats.whereEqualTo("eventId", "e1") } returns ofE1
    reads(chats, listOf(c1Document))
    val repository = repository(online = false)

    assertEquals(edited, repository.getChat("c1"))
    assertEquals(listOf(edited), repository.getChatsForEvent("e1"))
    assertEquals(listOf(edited), repository.getAllChats())
  }

  /** Breaks if the waiting edit of another chat is shown on this one. */
  @Test
  fun aWaitingEditOfAnotherChat_isNotShown() = runTest {
    editWaits("c2", mapOf("name" to "Stage", "members" to listOf("bob")))

    assertEquals(c1, repository(online = true).getChat("c1"))
  }

  /** Breaks if a waiting edit without a field clears it instead of keeping the stored one. */
  @Test
  fun aWaitingEditWithoutSomeFields_keepsTheStoredOnes() = runTest {
    editWaits("c1", mapOf("name" to "Stage"))

    assertEquals(c1.copy(name = "Stage"), repository(online = true).getChat("c1"))
  }

  /**
   * Breaks if a message sent online writes the edit still waiting with it, before the edit is sent
   * and checked against the server.
   */
  @Test
  fun addMessage_online_doesNotWriteTheWaitingEdit() = runTest {
    editWaits("c1", mapOf("name" to "Stage", "members" to listOf("alice", "bob")))
    val transaction = mockk<Transaction>(relaxed = true)
    val write = slot<Transaction.Function<Any>>()
    every { db.runTransaction(capture(write)) } returns Tasks.forResult(null)
    every { transaction.get(c1Reference) } returns c1Document
    val message = ChatMessage("m2", "alice", sentAt.plusMinutes(1), MessageContent.Text("Hi"))

    repository(online = true).addMessage("c1", message)
    write.captured.apply(transaction)

    val written = slot<Map<String, Any>>()
    verify { transaction.update(c1Reference, capture(written)) }
    val fields = written.captured
    assertEquals("General", fields["name"])
    assertEquals(listOf("alice"), fields["members"])
    assertEquals(2, (fields["messages"] as List<*>).size)
  }

  /** A message of alice sent a minute after `m1`. */
  private val m2 = ChatMessage("m2", "alice", sentAt.plusMinutes(1), MessageContent.Text("Hi"))

  /**
   * Breaks if a message sent offline is written at once, is not kept, or is not shown at once in
   * the chat after the messages of the server.
   */
  @Test
  fun addMessage_offline_keepsTheMessageAndShowsIt() = runTest {
    repository(online = false).addMessage("c1", m2)

    verify(exactly = 0) { db.runTransaction(any<Transaction.Function<Any>>()) }
    assertEquals(
        listOf(WaitingMessage("c1", m2)),
        store.changes.value.map { WaitingMessage.fromPendingChange(it) },
    )
    assertEquals(c1.messages + m2, repository(online = false).getChat("c1").messages)
  }

  /**
   * Breaks if a message sent online is written while a message of the chat sent offline still
   * waits, which it would overtake.
   */
  @Test
  fun addMessage_online_waitsBehindAMessageOfTheChat() = runTest {
    repository(online = false).addMessage("c1", m2)
    val m3 = ChatMessage("m3", "alice", sentAt.plusMinutes(2), MessageContent.Text("Hey"))

    repository(online = true).addMessage("c1", m3)

    verify(exactly = 0) { db.runTransaction(any<Transaction.Function<Any>>()) }
    assertEquals(listOf(m2, m3), store.waitingMessages("c1"))
  }

  /** Breaks if a message whose id is already in the chat is kept offline instead of refused. */
  @Test
  fun addMessage_offline_aDuplicatedId_throwsAndIsNotKept() {
    assertThrows(IllegalArgumentException::class.java) {
      runBlocking { repository(online = false).addMessage("c1", m2.copy(messageId = "m1")) }
    }
    assertTrue(store.changes.value.isEmpty())
  }

  /** Breaks if a message just sent, while it still waits, is shown twice. */
  @Test
  fun aWaitingMessageAlreadyStored_isShownOnce() = runTest {
    store.add(WaitingMessage("c1", c1.messages.single()).toPendingChange())

    assertEquals(c1, repository(online = true).getChat("c1"))
  }
}
