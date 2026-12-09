// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.user

import com.android.festivar.model.firestore.NotCachedException

/** Represents a repository that manages [User] items. */
interface UsersRepository {

  /** Generates and returns a new unique identifier for a [User] item. */
  fun getNewUid(): String

  /**
   * Retrieves a specific [User] item by its unique identifier.
   *
   * Besides the exceptions documented below, implementations backed by a remote storage may throw
   * other exceptions when the storage cannot be reached or holds invalid data.
   *
   * @param uId The unique identifier of the [User] item to retrieve.
   * @return The [User] item with the specified identifier.
   * @throws NoSuchElementException if the [User] item is not found.
   * @throws NotCachedException if the app is offline and the [User] item was never loaded.
   */
  suspend fun getUser(uId: String): User

  /**
   * Retrieves all [User] items whose [User.uid] correspond to the ones located in the given
   * parameter list. Allows to get multiple users without external n calls to [getUser].
   *
   * @param uIds The list of unique identifier of the [User] we want to get.
   * @return The list of requested users.
   * @throws NoSuchElementException if one [User] item is not found.
   * @throws NotCachedException if the app is offline and one [User] item was never loaded.
   */
  suspend fun getListUsers(uIds: List<String>): List<User>

  /**
   * Adds a new [User] item to the repository.
   *
   * Besides the exceptions documented below, implementations backed by a remote storage may throw
   * other exceptions when the storage cannot be reached or holds invalid data.
   *
   * @param user The [User] item to add. Its [User.uid] must not be used by another [User] item.
   * @throws IllegalArgumentException if a [User] item with the same identifier already exists.
   */
  suspend fun addUser(user: User)

  /**
   * Edits an existing [User] item in the repository.
   *
   * Besides the exceptions documented below, implementations backed by a remote storage may throw
   * other exceptions when the storage cannot be reached or holds invalid data.
   *
   * @param uId The unique identifier of the [User] item to edit.
   * @param newValue The new value for the [User] item. Its [User.uid] must be equal to [uId].
   * @throws IllegalArgumentException if [newValue] does not have the same identifier as [uId].
   * @throws NoSuchElementException if the [User] item is not found.
   */
  suspend fun editUser(uId: String, newValue: User)

  /**
   * Deletes a [User] item from the repository.
   *
   * Besides the exceptions documented below, implementations backed by a remote storage may throw
   * other exceptions when the storage cannot be reached or holds invalid data.
   *
   * @param uId The unique identifier of the [User] item to delete.
   * @throws NoSuchElementException if the [User] item is not found.
   */
  suspend fun deleteUser(uId: String)
}
