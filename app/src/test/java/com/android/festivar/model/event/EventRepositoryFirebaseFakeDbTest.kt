// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.event

import com.android.festivar.model.connectivity.ConnectivityRepositoryLocal
import com.android.festivar.model.connectivity.ConnectivityRepositoryProvider
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.firestore.NotCachedException
import com.android.festivar.model.offline.PendingChange
import com.android.festivar.model.offline.PendingChangeKind
import com.android.festivar.model.offline.PendingChangesStore
import com.android.festivar.model.user.USER_COLLECTION_PATH
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.Transaction
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * [EventRepositoryFirebase] with a fake Firestore, under Robolectric for the JSON of the store.
 * `e1` is stored owned by alice, with bob as staff and no task.
 */
@RunWith(RobolectricTestRunner::class)
class EventRepositoryFirebaseFakeDbTest {
  private val db = mockk<FirebaseFirestore>(relaxed = true)
  private val events = mockk<CollectionReference>(relaxed = true)
  private val users = mockk<CollectionReference>(relaxed = true)
  private val store = PendingChangesStore()

  @Before
  fun setUp() {
    // The reads ask the shared connectivity whether to read the cache only: online here.
    ConnectivityRepositoryProvider.repository = ConnectivityRepositoryLocal(online = true)
    every { db.collection("events") } returns events
    every { db.collection(USER_COLLECTION_PATH) } returns users
    eventIsStored()
    userExists("alice")
    userExists("bob")
  }

  @After
  fun tearDown() {
    ConnectivityRepositoryProvider.reset()
  }

  /** The fields `e1` is stored with, as [eventIsStored] last stored it. */
  private var storedFields = emptyMap<String, Any?>()

  /** The document of `e1`, as [eventIsStored] last stored it. */
  private lateinit var storedDocument: DocumentSnapshot

  /** Stores `e1` with [extra] too: any field not given here reads as absent. */
  private fun eventIsStored(extra: Map<String, Any?> = emptyMap()) {
    val fields =
        mapOf<String, Any?>(
            "eventId" to "e1",
            "ownerId" to "alice",
            "title" to "Summer festival",
            "members" to listOf("alice", "bob"),
            "roles" to mapOf("alice" to "OWNER", "bob" to "STAFF"),
            "tasks" to emptyList<String>(),
            "startDate" to "2026-07-01T14:00+02:00",
            "endDate" to "2026-07-02T00:00+02:00",
        ) + extra
    val snapshot = mockk<DocumentSnapshot>(relaxed = true)
    every { snapshot.id } returns "e1"
    every { snapshot.exists() } returns true
    every { snapshot.data } returns fields
    storedFields = fields
    storedDocument = snapshot
    stores(events, "e1", snapshot)
  }

  /** A user [uid] stored with no other field, for the members an event reads. */
  private fun userExists(uid: String) {
    val snapshot = mockk<DocumentSnapshot>(relaxed = true)
    every { snapshot.id } returns uid
    every { snapshot.exists() } returns true
    every { snapshot.getString(any()) } returns null
    every { snapshot.get(any<String>()) } returns null
    stores(users, uid, snapshot)
  }

  private fun stores(collection: CollectionReference, id: String, snapshot: DocumentSnapshot) {
    val reference = mockk<DocumentReference>(relaxed = true)
    every { reference.get() } returns Tasks.forResult(snapshot)
    every { reference.get(any<Source>()) } returns Tasks.forResult(snapshot)
    every { collection.document(id) } returns reference
  }

  /**
   * The events of [userId] read from the cache are [documents]: none is read as not cached, as
   * Firestore does offline.
   */
  private fun eventsOf(userId: String, documents: List<DocumentSnapshot>) {
    val snapshot = mockk<QuerySnapshot>(relaxed = true)
    every { snapshot.documents } returns documents
    every { snapshot.isEmpty } returns documents.isEmpty()
    every { snapshot.metadata.isFromCache } returns true
    val query = mockk<Query>(relaxed = true)
    every { query.get() } returns Tasks.forResult(snapshot)
    every { query.get(any<Source>()) } returns Tasks.forResult(snapshot)
    every { events.whereArrayContains("members", userId) } returns query
  }

  private fun repository(online: Boolean) =
      EventRepositoryFirebase(db, pendingChanges = { store }, isOnline = { online })

  /** Breaks if a waiting kick or role change is not shown offline, or is shown online. */
  @Test
  fun getEvent_showsTheWaitingMemberActionsOfflineOnly() = runTest {
    val stored = repository(online = true).getEvent("e1")
    assertEquals(mapOf("alice" to Role.OWNER, "bob" to Role.STAFF), stored.roles)

    store.add(
        MemberAction(MemberActionType.CHANGE_ROLE, "e1", "alice", "bob", Role.TEAM_LEAD)
            .toPendingChange()
    )
    assertEquals(Role.TEAM_LEAD, repository(online = false).getEvent("e1").roles["bob"])

    store.add(MemberAction(MemberActionType.KICK, "e1", "alice", "bob").toPendingChange())
    assertEquals(stored.removeMember("bob"), repository(online = false).getEvent("e1"))
    assertEquals(stored, repository(online = true).getEvent("e1"))
  }

  /** An edit of `e1` waiting in the store, with [data] as its new fields. */
  private suspend fun editWaits(data: Map<String, Any?>) {
    store.add(
        PendingChange(
            id = "edit",
            collection = "events",
            documentId = "e1",
            kind = PendingChangeKind.EDIT,
            data = data,
            baseData = emptyMap(),
        )
    )
  }

  /**
   * Breaks if a waiting edit is not shown, online or offline, or if it replaces the members, the
   * roles, the tasks, the chats or the announcements of the server, which only actions change.
   */
  @Test
  fun getEvent_showsTheWaitingEditWithoutItsActionFields() = runTest {
    val stored = repository(online = true).getEvent("e1")
    editWaits(
        mapOf(
            "title" to "Winter festival",
            "description" to "Snow",
            "members" to listOf("alice"),
            "roles" to mapOf("alice" to "OWNER"),
            "tasks" to listOf("t1"),
            "chatIds" to listOf("other"),
            "announcements" to listOf(mapOf("id" to "a1")),
        )
    )

    val expected = stored.copy(title = "Winter festival", description = "Snow")
    assertEquals(expected, repository(online = true).getEvent("e1"))
    assertEquals(expected, repository(online = false).getEvent("e1"))
  }

  /** Breaks if, offline, a waiting edit hides a waiting kick, or the other way round. */
  @Test
  fun getEvent_offline_showsAWaitingEditAndAWaitingKickTogether() = runTest {
    val stored = repository(online = true).getEvent("e1")
    editWaits(mapOf("title" to "Winter festival"))
    store.add(MemberAction(MemberActionType.KICK, "e1", "alice", "bob").toPendingChange())

    assertEquals(
        stored.copy(title = "Winter festival").removeMember("bob"),
        repository(online = false).getEvent("e1"),
    )
  }

  /** Breaks if a waiting edit drops a stored field it does not write, as the old `chatId`. */
  @Test
  fun getEvent_waitingEdit_keepsTheStoredFieldsItDoesNotWrite() = runTest {
    eventIsStored(extra = mapOf("chatId" to "old-chat"))
    editWaits(mapOf("title" to "Winter festival"))

    assertEquals(listOf("old-chat"), repository(online = true).getEvent("e1").chatIds)
  }

  /** Breaks if an edit waiting for another event is shown on this one. */
  @Test
  fun getEvent_anEditOfAnotherEvent_isNotShown() = runTest {
    val stored = repository(online = true).getEvent("e1")
    store.add(
        PendingChange(
            id = "edit",
            collection = "events",
            documentId = "e2",
            kind = PendingChangeKind.EDIT,
            data = mapOf("title" to "Winter festival"),
            baseData = emptyMap(),
        )
    )

    assertEquals(stored, repository(online = true).getEvent("e1"))
  }

  /**
   * Breaks if an edit made offline is written at once, or is kept with the fields only actions
   * change, or without the event as the phone had it.
   */
  @Test
  fun editEvent_offline_keepsTheEditWithoutItsActionFields() = runTest {
    val stored = repository(online = true).getEvent("e1")

    repository(online = false)
        .editEvent("e1", stored.copy(title = "Winter festival").removeMember("bob"))

    verify(exactly = 0) { db.runTransaction(any<Transaction.Function<Any>>()) }
    val kept = store.changes.value.single()
    assertEquals("events", kept.collection)
    assertEquals("e1", kept.documentId)
    assertEquals(PendingChangeKind.EDIT, kept.kind)
    assertEquals("Winter festival", kept.data["title"])
    assertEquals(emptySet<String>(), kept.data.keys intersect EVENT_ACTION_FIELDS)
    assertEquals(storedFields, kept.baseData)
    assertEquals(stored.copy(title = "Winter festival"), repository(online = false).getEvent("e1"))
  }

  /**
   * Breaks if an edit made online while another edit of the event waits is written before it, or
   * replaces the event as the phone had it before the first edit.
   */
  @Test
  fun editEvent_online_waitsBehindAnEditOfTheEvent() = runTest {
    val stored = repository(online = true).getEvent("e1")
    repository(online = false).editEvent("e1", stored.copy(title = "Winter festival"))
    eventIsStored(extra = mapOf("title" to "Changed since"))

    repository(online = true).editEvent("e1", stored.copy(description = "Snow"))

    verify(exactly = 0) { db.runTransaction(any<Transaction.Function<Any>>()) }
    val kept = store.changes.value.single()
    assertEquals("Snow", kept.data["description"])
    assertEquals("Summer festival", kept.baseData?.get("title"))
  }

  /** Breaks if an edit of an event that does not exist is kept offline. */
  @Test
  fun editEvent_offline_anEventThatDoesNotExist_throwsAndIsNotKept() = runTest {
    val stored = repository(online = true).getEvent("e1")
    val missing = mockk<DocumentSnapshot>(relaxed = true)
    every { missing.exists() } returns false
    stores(events, "e9", missing)

    assertThrows(NoSuchElementException::class.java) {
      runBlocking { repository(online = false).editEvent("e9", stored.copy(eventId = "e9")) }
    }
    assertEquals(emptyList<PendingChange>(), store.changes.value)
  }

  /** `e2`, created offline by alice with bob, like `e1`, and not stored yet. */
  private suspend fun createdOffline(): Event {
    val created =
        repository(online = true)
            .getEvent("e1")
            .copy(eventId = "e2", title = "Night market", chatIds = listOf("e2"))
    store.add(created.toCreation())
    return created
  }

  /** Breaks if an event created offline cannot be read before it is sent, online or offline. */
  @Test
  fun getEvent_anEventCreatedOffline_isShownBeforeItIsSent() = runTest {
    val created = createdOffline()

    assertEquals(created, repository(online = false).getEvent("e2"))
    assertEquals(created, repository(online = true).getEvent("e2"))
  }

  /**
   * Breaks if the events of a user leave out the ones they created offline, or show twice one whose
   * creation was just written.
   */
  @Test
  fun getEventsForUser_addsTheEventsCreatedOfflineOnce() = runTest {
    val stored = repository(online = true).getEvent("e1")
    val created = createdOffline()
    // The creation of e1 was written, and is not forgotten yet.
    store.add(stored.toCreation())
    eventsOf("alice", listOf(storedDocument))

    assertEquals(listOf(stored, created), repository(online = false).getEventsForUser("alice"))
  }

  /**
   * Breaks if, offline, a user whose only events were created offline gets an error instead of
   * them, or if one who has none gets an empty list instead of the error.
   */
  @Test
  fun getEventsForUser_withNothingCached_showsOnlyTheEventsCreatedOffline() = runTest {
    val created = createdOffline()
    eventsOf("alice", emptyList())
    eventsOf("carol", emptyList())

    assertEquals(listOf(created), repository(online = false).getEventsForUser("alice"))
    assertThrows(NotCachedException::class.java) {
      runBlocking { repository(online = false).getEventsForUser("carol") }
    }
  }

  /**
   * Breaks if, while an event created offline waits, a member of a stored event that is not cached
   * hides all the stored events instead of failing the list.
   */
  @Test
  fun getEventsForUser_aMemberNotCached_failsTheListEvenWithAnEventCreatedOffline() = runTest {
    createdOffline()
    // Since then, dave joined e1, and was never loaded: offline, Firestore fails his document as
    // unavailable. The event created offline, without him, can still be read.
    eventIsStored(
        mapOf(
            "members" to listOf("alice", "bob", "dave"),
            "roles" to mapOf("alice" to "OWNER", "bob" to "STAFF", "dave" to "STAFF"),
        )
    )
    eventsOf("alice", listOf(storedDocument))
    val dave = mockk<DocumentReference>(relaxed = true)
    val unavailable =
        FirebaseFirestoreException("offline", FirebaseFirestoreException.Code.UNAVAILABLE)
    every { dave.get() } returns Tasks.forException(unavailable)
    every { dave.get(any<Source>()) } returns Tasks.forException(unavailable)
    every { users.document("dave") } returns dave

    assertThrows(NotCachedException::class.java) {
      runBlocking { repository(online = false).getEventsForUser("alice") }
    }
  }

  /** Breaks if an event created offline that cannot be read empties the list of its user. */
  @Test
  fun getEventsForUser_anEventCreatedOfflineThatCannotBeRead_isLeftOut() = runTest {
    val stored = repository(online = true).getEvent("e1")
    eventsOf("alice", listOf(storedDocument))
    // A creation with no owner cannot be read as an event.
    store.add(
        PendingChange(
            id = "c3",
            collection = EVENT_CREATIONS_COLLECTION,
            documentId = "e3",
            kind = PendingChangeKind.ACTION,
            data = mapOf("members" to listOf("alice")),
        )
    )

    assertEquals(listOf(stored), repository(online = false).getEventsForUser("alice"))
  }

  /**
   * Breaks if an edit of an event created offline fails without the cache, is written before the
   * event exists on the server, or is not compared with the event as it is created.
   */
  @Test
  fun editEvent_anEventCreatedOffline_waitsBehindItsCreation() = runTest {
    val created = createdOffline()

    repository(online = false).editEvent("e2", created.copy(title = "Night fair"))
    repository(online = true).editEvent("e2", created.copy(description = "Food"))

    verify(exactly = 0) { db.runTransaction(any<Transaction.Function<Any>>()) }
    val (creation, edit) = store.changes.value
    assertEquals(EVENT_CREATIONS_COLLECTION, creation.collection)
    assertEquals("e2", edit.documentId)
    assertEquals(creation.data, edit.baseData)
    assertEquals(created.copy(description = "Food"), repository(online = false).getEvent("e2"))
  }
}
