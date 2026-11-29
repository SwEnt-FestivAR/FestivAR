// Co-authored-by: Gemini
package com.android.festivar.model.task

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.FirebaseEmulatorSetup
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.firestore
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TaskFirestoreRulesTest {

  private lateinit var taskId: String
  private lateinit var ownerUid: String

  @Before
  fun setUp() {
    FirebaseEmulatorSetup.configure()
    runBlocking {
      val authResult = Firebase.auth.signInAnonymously().await()
      ownerUid = authResult.user!!.uid
    }
    taskId = "rule-task-${UUID.randomUUID()}"
  }

  @After
  fun tearDown() {
    runBlocking {
      runCatching {
        Firebase.firestore.collection(TASK_COLLECTION_PATH).document(taskId).delete().await()
      }
      Firebase.auth.signOut()
    }
  }

  private suspend fun signInAsAnotherUser(): String {
    Firebase.auth.signOut()
    val authResult = Firebase.auth.signInAnonymously().await()
    return authResult.user!!.uid
  }

  private fun taskData(ownerId: String): Map<String, Any?> =
      mapOf(
          "taskId" to taskId,
          "eventId" to "event-1",
          "title" to "Original Task",
          "description" to "Description",
          "maxAssign" to 2,
          "assignees" to listOf(ownerId),
          "takenAt" to mapOf(ownerId to "2026-07-01T10:00:00Z"),
          "completed" to false,
          "ownerId" to ownerId,
      )

  /** Breaks if the Firestore rules reject task creation when ownerId matches the signed-in user. */
  @Test
  fun createTask_withMatchingOwnerId_succeeds() = runBlocking {
    val document = Firebase.firestore.collection(TASK_COLLECTION_PATH).document(taskId)
    document.set(taskData(ownerUid)).await()

    val snapshot = document.get().await()
    assertEquals(ownerUid, snapshot.getString("ownerId"))
  }

  /**
   * Breaks if the Firestore rules allow creating a task with an ownerId different from the
   * signed-in user.
   */
  @Test
  fun createTask_withDifferentOwnerId_fails() = runBlocking {
    val document = Firebase.firestore.collection(TASK_COLLECTION_PATH).document(taskId)
    val exception =
        assertThrows(FirebaseFirestoreException::class.java) {
          runBlocking { document.set(taskData("fake-owner-id")).await() }
        }
    assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, exception.code)
  }

  /** Breaks if the Firestore rules stop letting the task owner update task details. */
  @Test
  fun updateTask_byOwner_keepingOwnerId_succeeds() = runBlocking {
    val document = Firebase.firestore.collection(TASK_COLLECTION_PATH).document(taskId)
    document.set(taskData(ownerUid)).await()

    val updatedData = taskData(ownerUid) + ("title" to "Updated Title")
    document.set(updatedData).await()

    val snapshot = document.get().await()
    assertEquals("Updated Title", snapshot.getString("title"))
  }

  /** Breaks if the Firestore rules allow the task owner to change the task ownerId. */
  @Test
  fun updateTask_byOwner_changingOwnerId_fails() = runBlocking {
    val document = Firebase.firestore.collection(TASK_COLLECTION_PATH).document(taskId)
    document.set(taskData(ownerUid)).await()

    val exception =
        assertThrows(FirebaseFirestoreException::class.java) {
          runBlocking { document.update("ownerId", "new-owner-id").await() }
        }
    assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, exception.code)
  }

  /** Breaks if the Firestore rules stop letting a non-owner update assignees or takenAt. */
  @Test
  fun updateTask_byNonOwner_updatingOnlyMemberFields_succeeds() = runBlocking {
    val document = Firebase.firestore.collection(TASK_COLLECTION_PATH).document(taskId)
    document.set(taskData(ownerUid)).await()

    val otherUid = signInAsAnotherUser()

    val memberUpdate =
        mapOf(
            "assignees" to listOf(ownerUid, otherUid),
            "takenAt" to
                mapOf(ownerUid to "2026-07-01T10:00:00Z", otherUid to "2026-07-01T11:00:00Z"),
        )
    document.update(memberUpdate).await()

    val snapshot = document.get().await()
    @Suppress("UNCHECKED_CAST") val assignees = snapshot["assignees"] as List<String>
    assertEquals(listOf(ownerUid, otherUid), assignees)
  }

  /** Breaks if the Firestore rules stop letting a non-owner mark a task as completed. */
  @Test
  fun updateTask_byNonOwner_markingCompleted_succeeds() = runBlocking {
    val document = Firebase.firestore.collection(TASK_COLLECTION_PATH).document(taskId)
    document.set(taskData(ownerUid)).await()

    signInAsAnotherUser()

    document.update("completed", true).await()

    val snapshot = document.get().await()
    assertEquals(true, snapshot.getBoolean("completed"))
  }

  /** Breaks if the Firestore rules allow a non-owner to update restricted fields like title. */
  @Test
  fun updateTask_byNonOwner_updatingRestrictedFields_fails() = runBlocking {
    val document = Firebase.firestore.collection(TASK_COLLECTION_PATH).document(taskId)
    document.set(taskData(ownerUid)).await()

    signInAsAnotherUser()

    val exception =
        assertThrows(FirebaseFirestoreException::class.java) {
          runBlocking { document.update("title", "Hacked Title").await() }
        }
    assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, exception.code)
  }

  /** Breaks if the Firestore rules allow a non-owner to change ownerId to their own uid. */
  @Test
  fun updateTask_byNonOwner_tryingToSetOwnerIdToSelf_fails() = runBlocking {
    val document = Firebase.firestore.collection(TASK_COLLECTION_PATH).document(taskId)
    document.set(taskData(ownerUid)).await()

    val otherUid = signInAsAnotherUser()

    val exception =
        assertThrows(FirebaseFirestoreException::class.java) {
          runBlocking { document.update("ownerId", otherUid).await() }
        }
    assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, exception.code)
  }

  /** Breaks if the Firestore rules stop letting the task owner delete their task. */
  @Test
  fun deleteTask_byOwner_succeeds() = runBlocking {
    val document = Firebase.firestore.collection(TASK_COLLECTION_PATH).document(taskId)
    document.set(taskData(ownerUid)).await()

    document.delete().await()

    val snapshot = document.get().await()
    assertEquals(false, snapshot.exists())
  }

  /** Breaks if the Firestore rules allow a non-owner to delete a task. */
  @Test
  fun deleteTask_byNonOwner_fails() = runBlocking {
    val document = Firebase.firestore.collection(TASK_COLLECTION_PATH).document(taskId)
    document.set(taskData(ownerUid)).await()

    signInAsAnotherUser()

    val exception =
        assertThrows(FirebaseFirestoreException::class.java) {
          runBlocking { document.delete().await() }
        }
    assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, exception.code)
  }

  /** Breaks if deleting a non-existent task fails with a permission error. */
  @Test
  fun deleteTask_nonExistentTask_succeeds(): Unit = runBlocking {
    val document = Firebase.firestore.collection(TASK_COLLECTION_PATH).document(taskId)
    document.delete().await()
  }

  private companion object {
    @JvmStatic
    @BeforeClass
    fun configureFirestoreEmulator() {
      FirebaseEmulatorSetup.configure()
    }
  }
}
