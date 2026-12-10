// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.task

import com.android.festivar.model.connectivity.ConnectivityRepositoryLocal
import com.android.festivar.model.connectivity.ConnectivityRepositoryProvider
import com.android.festivar.model.event.EVENT_CREATIONS_COLLECTION
import com.android.festivar.model.event.MemberAction
import com.android.festivar.model.event.MemberActionType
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
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.Transaction
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * [TaskRepositoryFirebase] with a fake Firestore whose answers are ready at once, for the cases the
 * Firebase emulator cannot give: data that Firestore would never hold, and calls that end without
 * waiting. The instrumented tests check the rest with the emulator.
 *
 * Under Robolectric, since the store turns the changes into JSON with the `org.json` of Android.
 */
@RunWith(RobolectricTestRunner::class)
class TaskRepositoryFirebaseFakeDbTest {
  private val db = mockk<FirebaseFirestore>(relaxed = true)
  private val tasks = mockk<CollectionReference>(relaxed = true)
  private val transaction = mockk<Transaction>(relaxed = true)
  private val store = PendingChangesStore()

  private val stored =
      mapOf<String, Any?>(
          "taskId" to "t1",
          "eventId" to "e1",
          "title" to "Stored",
          "ownerId" to "owner-1",
      )
  private val task = Task(taskId = "t1", eventId = "e1", title = "Stored", ownerId = "owner-1")

  @Before
  fun setUp() {
    // The reads ask the shared connectivity whether to read the cache only: online here.
    ConnectivityRepositoryProvider.repository = ConnectivityRepositoryLocal(online = true)
    every { db.collection(TASK_COLLECTION_PATH) } returns tasks
    every { db.runTransaction(any<Transaction.Function<Any?>>()) } answers
        {
          try {
            Tasks.forResult(firstArg<Transaction.Function<Any?>>().apply(transaction))
          } catch (e: Exception) {
            Tasks.forException(e)
          }
        }
  }

  @After
  fun tearDown() {
    ConnectivityRepositoryProvider.reset()
  }

  /** The document of task [id], holding [data], or no task if it is null. */
  private fun documentHolds(id: String, data: Map<String, Any?>?): DocumentSnapshot {
    val reference = mockk<DocumentReference>(relaxed = true)
    val snapshot = mockk<DocumentSnapshot>(relaxed = true)
    every { snapshot.id } returns id
    every { snapshot.exists() } returns (data != null)
    every { snapshot.data } returns data
    every { reference.get() } returns Tasks.forResult(snapshot)
    every { reference.get(any<Source>()) } returns Tasks.forResult(snapshot)
    every { tasks.document(id) } returns reference
    every { transaction.get(reference) } returns snapshot
    return snapshot
  }

  /** A user [uid] stored with no other field, for the users a task reads. */
  private fun userExists(uid: String) {
    val users = mockk<CollectionReference>(relaxed = true)
    val reference = mockk<DocumentReference>(relaxed = true)
    val snapshot = mockk<DocumentSnapshot>(relaxed = true)
    every { snapshot.id } returns uid
    every { snapshot.exists() } returns true
    every { snapshot.getString(any()) } returns null
    every { snapshot.get(any<String>()) } returns null
    every { reference.get() } returns Tasks.forResult(snapshot)
    every { reference.get(any<Source>()) } returns Tasks.forResult(snapshot)
    every { users.document(uid) } returns reference
    every { db.collection(USER_COLLECTION_PATH) } returns users
  }

  /** The query of the tasks of event [eventId] lists [documents]. */
  private fun eventLists(eventId: String, documents: List<DocumentSnapshot>) {
    val query = mockk<Query>(relaxed = true)
    val result = mockk<QuerySnapshot>(relaxed = true)
    every { tasks.whereEqualTo("eventId", eventId) } returns query
    every { query.get() } returns Tasks.forResult(result)
    every { query.get(any<Source>()) } returns Tasks.forResult(result)
    every { result.documents } returns documents
  }

  /** The tasks of event [eventId] are read as not cached, as Firestore does offline for none. */
  private fun nothingCachedFor(eventId: String) {
    val query = mockk<Query>(relaxed = true)
    val result = mockk<QuerySnapshot>(relaxed = true)
    every { tasks.whereEqualTo("eventId", eventId) } returns query
    every { query.get() } returns Tasks.forResult(result)
    every { query.get(any<Source>()) } returns Tasks.forResult(result)
    every { result.documents } returns emptyList()
    every { result.isEmpty } returns true
    every { result.metadata.isFromCache } returns true
  }

  /** The creation of [created], kept offline by its owner. */
  private suspend fun keepCreation(created: Task) {
    store.add(
        TaskAction(TaskActionType.CREATE, created.taskId, created.ownerId, created.toStoredData())
            .toPendingChange()
    )
  }

  private fun repository(online: Boolean = true) =
      TaskRepositoryFirebase(db, pendingChanges = { store }, isOnline = { online })

  private suspend inline fun <reified T : Throwable> assertThrows(block: () -> Unit) {
    try {
      block()
      fail("Expected ${T::class.java.simpleName}")
    } catch (e: Throwable) {
      assertTrue("Expected ${T::class.java.simpleName} but got $e", e is T)
    }
  }

  /** Breaks if a task stored with the removed estimated time no longer loads. */
  @Test
  fun getTask_readsATaskStoredWithTheRemovedEstimatedTime() = runTest {
    documentHolds("t1", stored + ("estimatedTime" to 3_600_000_000_000L))

    assertEquals(task, repository().getTask("t1"))
  }

  /** Breaks if adding, editing or deleting a task online does not write it in Firestore. */
  @Test
  fun writesOnline_goToFirestore() = runTest {
    documentHolds("t1", null)
    repository().addTask(task)
    verify(exactly = 1) { transaction.set(any<DocumentReference>(), any<Map<String, Any?>>()) }

    documentHolds("t1", stored)
    repository().editTask("t1", task.copy(title = "Edited"))
    verify(exactly = 1) { transaction.update(any<DocumentReference>(), any<Map<String, Any?>>()) }

    repository().deleteTask("t1")
    verify(exactly = 1) { transaction.delete(any()) }
    assertTrue(store.changes.value.isEmpty())
  }

  /**
   * Breaks if an edit made offline is written instead of kept with the task as the phone had it.
   */
  @Test
  fun editTask_offline_keepsTheEdit() = runTest {
    documentHolds("t1", stored)

    repository(online = false).editTask("t1", task.copy(title = "Edited"))

    val kept = store.changes.value.single()
    assertEquals("Edited", kept.data["title"])
    assertEquals(stored, kept.baseData)
    verify(exactly = 0) { transaction.update(any<DocumentReference>(), any<Map<String, Any?>>()) }
  }

  /** Breaks if an edit of a task the phone knows is deleted is kept offline. */
  @Test
  fun editTask_offline_taskKnownToBeDeleted_throws() = runTest {
    documentHolds("t1", null)

    assertThrows<NoSuchElementException> { repository(online = false).editTask("t1", task) }
    assertTrue(store.changes.value.isEmpty())
  }

  /** Breaks if a change of another collection, or of another task, is shown on this task. */
  @Test
  fun getTask_showsOnlyTheEditOfThisTask() = runTest {
    documentHolds("t1", stored)
    store.add(
        PendingChange("c1", "events", "t1", PendingChangeKind.EDIT, stored + ("title" to "Event"))
    )
    store.add(
        PendingChange(
            "c2",
            TASK_COLLECTION_PATH,
            "t2",
            PendingChangeKind.EDIT,
            stored + ("title" to "Other"),
        )
    )

    assertEquals(task, repository().getTask("t1"))

    store.add(
        PendingChange(
            "c3",
            TASK_COLLECTION_PATH,
            "t1",
            PendingChangeKind.EDIT,
            stored + ("title" to "Mine"),
        )
    )
    assertEquals(task.copy(title = "Mine"), repository().getTask("t1"))
  }

  /**
   * Breaks if the actions still waiting on a task are not shown on it offline, if an action on
   * another task is, or if they are shown online, where a write would send them before they are.
   */
  @Test
  fun getTask_showsTheWaitingActionsOfThisTask() = runTest {
    documentHolds("t1", stored + ("maxAssign" to 2L))
    userExists("user-2")
    store.add(TaskAction(TaskActionType.TAKE, "t1", "user-2").toPendingChange())
    store.add(TaskAction(TaskActionType.MARK_DONE, "t1", "user-2").toPendingChange())
    store.add(TaskAction(TaskActionType.TAKE, "t2", "user-3").toPendingChange())

    val read = repository(online = false).getTask("t1")

    assertEquals(listOf("user-2"), read.assignees.map { it.uid })
    assertTrue(read.completed)
    assertEquals(task.copy(maxAssign = 2), repository(online = true).getTask("t1"))
  }

  /** Breaks if a waiting kick of an assignee is not shown offline, or is shown online. */
  @Test
  fun getTask_showsTheWaitingKickOfAnAssigneeOfflineOnly() = runTest {
    documentHolds("t1", stored + ("maxAssign" to 2L) + ("assignees" to listOf("user-2")))
    userExists("user-2")
    store.add(MemberAction(MemberActionType.KICK, "e1", "owner-1", "user-2").toPendingChange())

    assertEquals(emptyList<String>(), repository(online = false).getTask("t1").assignees)
    assertEquals(
        listOf("user-2"),
        repository(online = true).getTask("t1").assignees.map { it.uid },
    )
  }

  /**
   * Breaks if a task is read with the assignees or the completion of an edit waiting for it, which
   * an edit does not send, instead of the ones stored.
   */
  @Test
  fun getTask_takesTheActionFieldsFromTheStoredTaskNotTheEdit() = runTest {
    documentHolds("t1", stored)
    store.add(
        PendingChange(
            "c1",
            TASK_COLLECTION_PATH,
            "t1",
            PendingChangeKind.EDIT,
            stored + mapOf("title" to "Mine", "completed" to true),
        )
    )

    assertEquals(task.copy(title = "Mine"), repository().getTask("t1"))
  }

  /**
   * Breaks if a task created offline cannot be read before it is sent, offline or online, where its
   * screen may still be open.
   */
  @Test
  fun getTask_ofATaskCreatedOffline_isReadFromItsCreation() = runTest {
    val created = task.copy(taskId = "t2", title = "Created offline")
    keepCreation(created)

    assertEquals(created, repository(online = false).getTask("t2"))
    assertEquals(created, repository(online = true).getTask("t2"))
  }

  /**
   * Breaks if the tasks of an event read offline miss a task created offline in it, list one of
   * another event, or list twice a task already stored; or if they list it online, where quitting
   * the event would write it in the event before it exists.
   */
  @Test
  fun getAllTasks_listsTheTasksCreatedOfflineInTheEvent() = runTest {
    eventLists("e1", listOf(documentHolds("t1", stored)))
    val created = task.copy(taskId = "t2", title = "Created offline")
    keepCreation(created)
    keepCreation(task.copy(taskId = "t3", eventId = "e2"))
    keepCreation(task)

    assertEquals(listOf(task, created), repository(online = false).getAllTasks("e1"))
    assertEquals(listOf(task), repository(online = true).getAllTasks("e1"))
  }

  /**
   * Breaks if an edit of a task created offline is written before the task exists on the server, or
   * is kept without the task as it is created.
   */
  @Test
  fun editTask_ofATaskCreatedOffline_waitsBehindItsCreation() = runTest {
    val created = task.copy(taskId = "t2", title = "Created offline")
    keepCreation(created)

    repository(online = true).editTask("t2", created.copy(title = "Edited"))

    val kept = store.changes.value.last()
    assertEquals(PendingChangeKind.EDIT, kept.kind)
    assertEquals("Edited", kept.data["title"])
    assertEquals(created.toStoredData(), kept.baseData)
    verify(exactly = 0) { transaction.update(any<DocumentReference>(), any<Map<String, Any?>>()) }
  }

  /**
   * Breaks if an edit made online while an action on its task waits is written at once, sending the
   * assignees of the action before the action itself.
   */
  @Test
  fun editTask_online_whileAnActionWaits_waitsBehindIt() = runTest {
    documentHolds("t1", stored)
    store.add(TaskAction(TaskActionType.TAKE, "t1", "user-2").toPendingChange())

    repository(online = true).editTask("t1", task.copy(title = "Edited"))

    val kept = store.changes.value.last()
    assertEquals(PendingChangeKind.EDIT, kept.kind)
    assertEquals("Edited", kept.data["title"])
    assertEquals(stored, kept.baseData)
    verify(exactly = 0) { transaction.update(any<DocumentReference>(), any<Map<String, Any?>>()) }
  }

  /** Breaks if a listed task with no data is read as an empty task instead of failing. */
  @Test
  fun getAllTasks_taskWithoutData_throws() = runTest {
    val query = mockk<Query>(relaxed = true)
    val result = mockk<QuerySnapshot>(relaxed = true)
    every { tasks.whereEqualTo("eventId", "e1") } returns query
    every { query.get() } returns Tasks.forResult(result)
    every { query.get(any<Source>()) } returns Tasks.forResult(result)
    every { result.documents } returns listOf(documentHolds("t1", null))

    assertThrows<IllegalStateException> { repository().getAllTasks("e1") }
  }

  /** Breaks if a task with a missing or invalid field is read instead of failing. */
  @Test
  fun getTask_invalidData_throws() = runTest {
    val missing = listOf("eventId", "title").map { stored - it }
    for (data in missing + (stored + ("eventId" to 5L))) {
      documentHolds("t1", data)
      assertThrows<IllegalStateException> { repository().getTask("t1") }
    }

    val invalid =
        listOf(
            stored + ("assignees" to listOf(5L)),
            stored + ("takenAt" to mapOf(5L to "2026-07-01T10:00Z")),
            stored + ("takenAt" to mapOf("user-1" to 5L)),
            stored + ("voiceNote" to "not a note"),
            stored + ("voiceNote" to mapOf("id" to "note-1")),
        )
    for (data in invalid) {
      documentHolds("t1", data)
      assertThrows<IllegalArgumentException> { repository().getTask("t1") }
    }
  }

  /**
   * Breaks if, offline, the tasks of an event created offline give an error instead of the tasks
   * created in it, or if the tasks of another event not cached stop giving the error.
   */
  @Test
  fun getAllTasks_offline_anEventCreatedOffline_listsItsTasksCreatedOffline() = runTest {
    nothingCachedFor("e2")
    nothingCachedFor("e3")
    userExists("owner-1")
    store.add(
        PendingChange("c", EVENT_CREATIONS_COLLECTION, "e2", PendingChangeKind.ACTION, mapOf())
    )

    assertEquals(emptyList<Task>(), repository(online = false).getAllTasks("e2"))
    val created = Task(taskId = "t2", eventId = "e2", title = "Clean up", ownerId = "owner-1")
    keepCreation(created)
    assertEquals(listOf(created), repository(online = false).getAllTasks("e2"))
    assertThrows<NotCachedException> { repository(online = false).getAllTasks("e3") }
  }
}
