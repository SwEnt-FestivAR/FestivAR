// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.user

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
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.firestore
import java.util.UUID
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UsersRepositoryFirebaseTest {
  private lateinit var repository: UsersRepositoryFirebase
  private lateinit var user: User
  private val createdUids = mutableSetOf<String>()

  @Before
  fun setUp() {
    FirebaseEmulatorSetup.configure()
    runBlocking { Firebase.auth.signInAnonymously().await() }
    user =
        User(
            uid = "user-${UUID.randomUUID()}",
            name = "Sara",
            surname = "Keller",
            email = "sara@example.com",
            joinedEvents = listOf("event-1", "event-2"),
            tasksAssigned = listOf("task-1"),
        )
    createdUids.clear()
    createdUids.add(user.uid)
    repository = UsersRepositoryFirebase(Firebase.firestore)
  }

  @After
  fun tearDown() {
    runBlocking {
      createdUids.forEach { uid ->
        Firebase.firestore.collection(USER_COLLECTION_PATH).document(uid).delete().await()
      }
      Firebase.auth.signOut()
    }
  }

  /** Breaks if getNewUid does not return a Firestore document id, or returns the same id twice. */
  @Test
  fun getNewUid_returnsUniqueFirestoreDocumentIds() {
    val first = repository.getNewUid()
    val second = repository.getNewUid()

    assertEquals(first, Firebase.firestore.collection(USER_COLLECTION_PATH).document(first).id)
    assertEquals(second, Firebase.firestore.collection(USER_COLLECTION_PATH).document(second).id)
    assertNotEquals(first, second)
  }

  /** Breaks if the stored data includes the uid or loses a field of the user. */
  @Test
  fun toFirestoreData_doesNotStoreUidAndSerializesUserFields() {
    val data = invokeToFirestoreData(user)

    assertFalse(data.containsKey("uid"))
    assertEquals(user.name, data["name"])
    assertEquals(user.surname, data["surname"])
    assertEquals(user.email, data["email"])
    assertEquals(user.joinedEvents, data["joinedEvents"])
    assertEquals(user.tasksAssigned, data["tasksAssigned"])
  }

  /**
   * Breaks if a user read from Firestore does not take its uid from the document id, or loses a
   * field.
   */
  @Test
  fun documentToUser_usesDocumentIdAsUid() = runBlocking {
    val document = Firebase.firestore.collection(USER_COLLECTION_PATH).document(user.uid)
    document.set(invokeToFirestoreData(user)).await()

    assertEquals(user, invokeDocumentToUser(document.get().await()))
  }

  /** Breaks if a document missing fields is not read with their default values. */
  @Test
  fun documentToUser_usesDefaultsForMissingFields() = runBlocking {
    val documentId = repository.getNewUid()
    createdUids.add(documentId)
    val document = Firebase.firestore.collection(USER_COLLECTION_PATH).document(documentId)
    document.set(mapOf("name" to "Alex")).await()

    assertEquals(
        User(uid = documentId, name = "Alex"),
        invokeDocumentToUser(document.get().await()),
    )
  }

  /** Breaks if getUser does not return the user stored under its uid. */
  @Test
  fun getUser_returnsUserByDocumentId() = runBlocking {
    repository.addUser(user)

    assertEquals(user, repository.getUser(user.uid))
  }

  /** Breaks if getUser does not throw NoSuchElementException for an unknown uid. */
  @Test
  fun getUser_throwsWhenUserDoesNotExist() = runBlocking {
    assertThrows<NoSuchElementException> { repository.getUser(user.uid) }
  }

  /**
   * Breaks if getListUsers does not return the requested users in the requested order, repeats
   * included.
   */
  @Test
  fun getListUsers_returnsRequestedUsersInInputOrder() = runBlocking {
    val anotherUser = user.copy(uid = repository.getNewUid())
    createdUids.add(anotherUser.uid)
    repository.addUser(user)
    repository.addUser(anotherUser)

    assertEquals(
        listOf(anotherUser, user, anotherUser),
        repository.getListUsers(listOf(anotherUser.uid, user.uid, anotherUser.uid)),
    )
  }

  /** Breaks if getListUsers fails or loses users past the Firestore query limit of 30. */
  @Test
  fun getListUsers_chunksRequestsOverFirestoreQueryLimit() = runBlocking {
    val users = (1..31).map { user.copy(uid = repository.getNewUid()) }
    createdUids.addAll(users.map(User::uid))
    users.forEach { repository.addUser(it) }

    assertEquals(users, repository.getListUsers(users.map(User::uid)))
  }

  /** Breaks if getListUsers with no uid returns users or fails. */
  @Test
  fun getListUsers_returnsEmptyListForEmptyInput() = runBlocking {
    assertTrue(repository.getListUsers(emptyList()).isEmpty())
  }

  /** Breaks if getListUsers does not throw NoSuchElementException when one uid is unknown. */
  @Test
  fun getListUsers_throwsWhenAUserDoesNotExist() = runBlocking {
    repository.addUser(user)

    assertThrows<NoSuchElementException> {
      repository.getListUsers(listOf(user.uid, "missing-${UUID.randomUUID()}"))
    }
  }

  /** Breaks if addUser does not store the user, or accepts a uid already stored. */
  @Test
  fun addUser_storesUserAndThrowsWhenUidAlreadyExists() = runBlocking {
    repository.addUser(user)

    assertEquals(user, repository.getUser(user.uid))
    assertThrows<IllegalArgumentException> { repository.addUser(user) }
  }

  /** Breaks if editUser does not replace the stored user. */
  @Test
  fun editUser_updatesExistingUser() = runBlocking {
    repository.addUser(user)
    val updatedUser = user.copy(name = "Updated Sara", tasksAssigned = listOf("task-2"))

    repository.editUser(user.uid, updatedUser)

    assertEquals(updatedUser, repository.getUser(user.uid))
  }

  /** Breaks if editUser accepts a new value with another uid. */
  @Test
  fun editUser_throwsWhenUidDiffers() = runBlocking {
    assertThrows<IllegalArgumentException> {
      repository.editUser(user.uid, user.copy(uid = "other"))
    }
  }

  /** Breaks if editUser does not throw NoSuchElementException for an unknown uid. */
  @Test
  fun editUser_throwsWhenUserDoesNotExist() = runBlocking {
    assertThrows<NoSuchElementException> { repository.editUser(user.uid, user) }
  }

  /** Breaks if deleteUser keeps the user. */
  @Test
  fun deleteUser_removesUser() = runBlocking {
    repository.addUser(user)

    repository.deleteUser(user.uid)

    assertThrows<NoSuchElementException> { repository.getUser(user.uid) }
  }

  /** Breaks if deleteUser does not throw NoSuchElementException for an unknown uid. */
  @Test
  fun deleteUser_throwsWhenUserDoesNotExist() = runBlocking {
    assertThrows<NoSuchElementException> { repository.deleteUser(user.uid) }
  }

  /** Breaks if two concurrent deletes of the same user both succeed. */
  @Test
  fun deleteUser_concurrentDeletesOnlySucceedOnce() = runBlocking {
    repository.addUser(user)

    val results =
        listOf(
                async { runCatching { repository.deleteUser(user.uid) } },
                async { runCatching { repository.deleteUser(user.uid) } },
            )
            .awaitAll()

    assertEquals(1, results.count { it.isSuccess })
    assertTrue(results.single { it.isFailure }.exceptionOrNull() is NoSuchElementException)
  }

  /** Breaks if a user read online cannot be read again offline. */
  @Test
  fun getUser_offline_returnsTheUserReadBefore() = runBlocking {
    repository.addUser(user)
    repository.getUser(user.uid)

    assertEquals(user, whileOffline { repository.getUser(user.uid) })
  }

  /** Breaks if a user never read fails offline with another error than not cached. */
  @Test
  fun getUser_offline_throwsNotCachedForAUserNeverRead() = runBlocking {
    whileOffline { assertThrows<NotCachedException> { repository.getUser(user.uid) } }
  }

  /** Breaks if users read online cannot be read again offline. */
  @Test
  fun getListUsers_offline_returnsTheUsersReadBefore() = runBlocking {
    repository.addUser(user)
    repository.getListUsers(listOf(user.uid))

    assertEquals(listOf(user), whileOffline { repository.getListUsers(listOf(user.uid)) })
  }

  /** Breaks if users never read are said not to exist offline instead of not cached. */
  @Test
  fun getListUsers_offline_throwsNotCachedForUsersNeverRead() = runBlocking {
    whileOffline { assertThrows<NotCachedException> { repository.getListUsers(listOf(user.uid)) } }
  }

  private suspend inline fun <reified T : Throwable> assertThrows(
      crossinline block: suspend () -> Unit,
  ) {
    var thrown: Throwable? = null
    try {
      block()
    } catch (exception: Exception) {
      thrown = exception
    }
    assertTrue("Expected ${T::class.java.simpleName}", thrown is T)
  }

  private val replayer by lazy {
    EditReplayer(Firebase.firestore, USER_COLLECTION_PATH, USER_ACTION_FIELDS, "user")
  }

  /** The edit of [user] into [edited] made offline, with [user] stored and read before. */
  private suspend fun keptEdit(edited: User): PendingChange {
    repository.addUser(user)
    repository.getUser(user.uid)
    val store = PendingChangesStore()
    whileOffline {
      UsersRepositoryFirebase(Firebase.firestore, pendingChanges = { store }, isOnline = { false })
          .editUser(user.uid, edited)
    }
    return store.changes.value.single()
  }

  /**
   * Breaks if a profile edit made offline is not written on reconnect, or writes back the joined
   * events the phone had over an event joined since.
   */
  @Test
  fun replay_profileEdit_writesTheNamesAndKeepsTheServerLists() = runBlocking {
    val change = keptEdit(user.copy(name = "Sarah", surname = "Kellerman"))
    val joined = user.joinedEvents + "event-3"
    repository.editUser(user.uid, user.copy(joinedEvents = joined))

    assertEquals(ReplayResult.Applied, replayer.replay(change))
    assertEquals(
        user.copy(name = "Sarah", surname = "Kellerman", joinedEvents = joined),
        repository.getUser(user.uid),
    )
  }

  /** Breaks if a profile edit made offline erases a name changed on the server since. */
  @Test
  fun replay_userChangedOnTheServer_refusesTheEdit() = runBlocking {
    val change = keptEdit(user.copy(name = "Sarah"))
    repository.editUser(user.uid, user.copy(name = "Sasha"))

    assertTrue(replayer.replay(change) is ReplayResult.Refused)
    assertEquals("Sasha", repository.getUser(user.uid).name)
  }

  @Suppress("UNCHECKED_CAST")
  private fun invokeToFirestoreData(user: User): Map<String, Any?> {
    val method =
        UsersRepositoryFirebase::class.java.getDeclaredMethod("toFirestoreData", User::class.java)
    method.isAccessible = true
    return method.invoke(repository, user) as Map<String, Any?>
  }

  private fun invokeDocumentToUser(document: DocumentSnapshot): User {
    val method =
        UsersRepositoryFirebase::class
            .java
            .getDeclaredMethod(
                "documentToUser",
                DocumentSnapshot::class.java,
            )
    method.isAccessible = true
    return method.invoke(repository, document) as User
  }
}
