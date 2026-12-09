// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.user

import com.android.festivar.model.connectivity.ConnectivityRepositoryLocal
import com.android.festivar.model.connectivity.ConnectivityRepositoryProvider
import com.android.festivar.model.offline.PendingChangesStore
import com.android.festivar.model.task.TaskAction
import com.android.festivar.model.task.TaskActionType
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Source
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * [UsersRepositoryFirebase] with a fake Firestore whose answers are ready at once, for how the task
 * actions made offline are shown on the users.
 *
 * Under Robolectric, since the store turns the changes into JSON with the `org.json` of Android.
 */
@RunWith(RobolectricTestRunner::class)
class UsersRepositoryFirebaseFakeDbTest {
  private val db = mockk<FirebaseFirestore>(relaxed = true)
  private val users = mockk<CollectionReference>(relaxed = true)
  private val store = PendingChangesStore()

  @Before
  fun setUp() = runTest {
    // The reads ask the shared connectivity whether to read the cache only: online here.
    ConnectivityRepositoryProvider.repository = ConnectivityRepositoryLocal(online = true)
    every { db.collection(USER_COLLECTION_PATH) } returns users

    // alice holds t1; she gives it back and takes t2 offline, and bob takes t3.
    val alice = mockk<DocumentSnapshot>(relaxed = true)
    every { alice.id } returns "alice"
    every { alice.exists() } returns true
    every { alice.getString(any()) } returns null
    every { alice.get(any<String>()) } returns null
    every { alice.get("tasksAssigned") } returns listOf("t1")
    val reference = mockk<DocumentReference>(relaxed = true)
    every { reference.get() } returns Tasks.forResult(alice)
    every { reference.get(any<Source>()) } returns Tasks.forResult(alice)
    every { users.document("alice") } returns reference

    val query = mockk<Query>(relaxed = true)
    val result = mockk<QuerySnapshot>(relaxed = true)
    every { users.whereIn(any<FieldPath>(), listOf("alice")) } returns query
    every { query.get() } returns Tasks.forResult(result)
    every { query.get(any<Source>()) } returns Tasks.forResult(result)
    every { result.documents } returns listOf(alice)

    store.add(TaskAction(TaskActionType.GIVE_BACK, "t1", "alice").toPendingChange())
    store.add(TaskAction(TaskActionType.TAKE, "t2", "alice").toPendingChange())
    store.add(TaskAction(TaskActionType.TAKE, "t3", "bob").toPendingChange())
  }

  @After
  fun tearDown() {
    ConnectivityRepositoryProvider.reset()
  }

  private fun repository(online: Boolean) =
      UsersRepositoryFirebase(db, pendingChanges = { store }, isOnline = { online })

  /** Breaks if a user read offline does not list the tasks their waiting actions leave them. */
  @Test
  fun offline_aUserListsTheTasksOfTheirWaitingActions() = runTest {
    val repository = repository(online = false)

    assertEquals(listOf("t2"), repository.getUser("alice").tasksAssigned)
    assertEquals(listOf("t2"), repository.getListUsers(listOf("alice")).single().tasksAssigned)
  }

  /**
   * Breaks if a user read online holds the waiting actions, which a write of the user would then
   * send before the actions themselves.
   */
  @Test
  fun online_aUserIsReadAsStored() = runTest {
    val repository = repository(online = true)

    assertEquals(listOf("t1"), repository.getUser("alice").tasksAssigned)
    assertEquals(listOf("t1"), repository.getListUsers(listOf("alice")).single().tasksAssigned)
  }
}
