// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.user

import com.android.festivar.model.connectivity.ConnectivityRepositoryProvider
import com.android.festivar.model.firestore.getOrThrowIfNotCached
import com.android.festivar.model.offline.PendingChangesStore
import com.android.festivar.model.offline.PendingChangesStoreProvider
import com.android.festivar.model.task.waitingTaskActions
import com.android.festivar.model.task.withTaskActions
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

const val USER_COLLECTION_PATH = "users"
private const val FIRESTORE_IN_QUERY_LIMIT = 30

/**
 * The users stored in Firestore.
 *
 * Offline, a user is read as the task actions still waiting leave their tasks, so that a task
 * taken, given back or created offline is listed at once. Online, the users are read as stored, so
 * that a user written back never holds an action that is not sent yet.
 *
 * @param db the Firestore instance of the users.
 * @param pendingChanges gives the store of the changes made offline; the one of the app by default.
 * @param isOnline tells whether the app is online; the connectivity of the app by default.
 */
class UsersRepositoryFirebase(
    private val db: FirebaseFirestore,
    private val pendingChanges: () -> PendingChangesStore = { PendingChangesStoreProvider.store },
    private val isOnline: () -> Boolean = {
      ConnectivityRepositoryProvider.repository.isOnline.value
    },
) : UsersRepository {
  private val userCollection
    get() = db.collection(USER_COLLECTION_PATH)

  override fun getNewUid(): String {
    return userCollection.document().id
  }

  override suspend fun getUser(uId: String): User {
    val document = userCollection.document(uId).getOrThrowIfNotCached()
    if (!document.exists()) {
      throw NoSuchElementException("User '$uId' does not exist.")
    }
    return withWaitingActions(documentToUser(document))
  }

  /** [user] as the task actions still waiting leave it while the app is offline. */
  private fun withWaitingActions(user: User): User =
      if (isOnline()) user else user.withTaskActions(pendingChanges().waitingTaskActions())

  /**
   * The FIRESTORE_IN_QUERY_LIMIT just limits how many requests are sent at once, not how many
   * request you can send in total
   */
  override suspend fun getListUsers(uIds: List<String>): List<User> {
    if (uIds.isEmpty()) return emptyList()

    val usersByUid =
        uIds
            .distinct()
            .chunked(FIRESTORE_IN_QUERY_LIMIT)
            .flatMap { uidChunk ->
              userCollection
                  .whereIn(FieldPath.documentId(), uidChunk)
                  .getOrThrowIfNotCached()
                  .documents
                  .map(::documentToUser)
            }
            .associateBy(User::uid)

    return uIds.map { uid ->
      withWaitingActions(
          usersByUid[uid] ?: throw NoSuchElementException("User '$uid' does not exist.")
      )
    }
  }

  override suspend fun addUser(user: User) {
    val document = userCollection.document(user.uid)
    db.runTransaction { transaction ->
          require(!transaction.get(document).exists()) {
            "A User with uid '${user.uid}' already exists."
          }
          transaction.set(document, toFirestoreData(user))
        }
        .await()
  }

  override suspend fun editUser(uId: String, newValue: User) {
    require(uId == newValue.uid) { "The edited User must keep its existing uid." }
    val document = userCollection.document(uId)
    db.runTransaction { transaction ->
          if (!transaction.get(document).exists()) {
            throw NoSuchElementException("User '$uId' does not exist.")
          }
          transaction.update(document, toFirestoreData(newValue))
        }
        .await()
  }

  override suspend fun deleteUser(uId: String) {
    val document = userCollection.document(uId)
    db.runTransaction { transaction ->
          if (!transaction.get(document).exists()) {
            throw NoSuchElementException("User '$uId' does not exist.")
          }
          transaction.delete(document)
        }
        .await()
  }

  private fun toFirestoreData(user: User): Map<String, Any?> {
    return mapOf(
        "name" to user.name,
        "surname" to user.surname,
        "email" to user.email,
        "joinedEvents" to user.joinedEvents,
        "tasksAssigned" to user.tasksAssigned,
        "profilePictureUrl" to user.profilePictureUrl,
    )
  }

  private fun documentToUser(document: DocumentSnapshot): User {
    check(document.exists()) { "User '${document.id}' does not exist." }
    return User(
        uid = document.id,
        name = document.getString("name") ?: "",
        surname = document.getString("surname") ?: "",
        email = document.getString("email") ?: "",
        joinedEvents = document.stringList("joinedEvents"),
        tasksAssigned = document.stringList("tasksAssigned"),
        profilePictureUrl = document.getString("profilePictureUrl"),
    )
  }

  private fun DocumentSnapshot.stringList(field: String): List<String> {
    return (get(field) as? List<*>).orEmpty().map { value ->
      value as? String ?: error("User '$id' has invalid $field.")
    }
  }
}
