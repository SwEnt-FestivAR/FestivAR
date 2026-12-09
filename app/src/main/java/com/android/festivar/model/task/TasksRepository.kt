// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.task

import com.android.festivar.model.firestore.NotCachedException

/** Represents a repository that manages [Task] items. */
interface TasksRepository {

  /** Generates and returns a new unique identifier for a [Task] item. */
  fun getNewUid(): String

  /**
   * Retrieves all [Task] items belonging to an event from the repository.
   *
   * @param eventId The unique identifier of the [Event] whose tasks to retrieve.
   * @return A list of [Task] items belonging to the event.
   * @throws NotCachedException if the app is offline and the list was never loaded.
   */
  suspend fun getAllTasks(eventId: String): List<Task>

  /**
   * Retrieves a specific [Task] item by its unique identifier.
   *
   * Besides the exceptions documented below, implementations backed by a remote storage may throw
   * other exceptions when the storage cannot be reached or holds invalid data.
   *
   * @param taskId The unique identifier of the [Task] item to retrieve.
   * @return The [Task] item with the specified identifier.
   * @throws NoSuchElementException if the [Task] item is not found.
   * @throws NotCachedException if the app is offline and the [Task] item was never loaded.
   */
  suspend fun getTask(taskId: String): Task

  /**
   * Adds a new [Task] item to the repository.
   *
   * Besides the exceptions documented below, implementations backed by a remote storage may throw
   * other exceptions when the storage cannot be reached or holds invalid data.
   *
   * @param task The [Task] item to add. Its [Task.taskId] must not be used by another [Task] item.
   * @throws IllegalArgumentException if a [Task] item with the same identifier already exists.
   */
  suspend fun addTask(task: Task)

  /**
   * Edits an existing [Task] item in the repository.
   *
   * Besides the exceptions documented below, implementations backed by a remote storage may throw
   * other exceptions when the storage cannot be reached or holds invalid data.
   *
   * Offline, implementations backed by a remote storage keep the edit on the phone and return at
   * once; it is sent on reconnect, only if the task did not change in the meantime.
   *
   * @param taskId The unique identifier of the [Task] item to edit.
   * @param newValue The new value for the [Task] item. Its [Task.taskId] must be equal to [taskId].
   * @throws IllegalArgumentException if [newValue] does not have the same identifier as [taskId].
   * @throws NoSuchElementException if the [Task] item is not found.
   * @throws com.android.festivar.model.firestore.NotCachedException if the app is offline and the
   *   [Task] item was never loaded.
   */
  suspend fun editTask(taskId: String, newValue: Task)

  /**
   * Deletes a [Task] item from the repository.
   *
   * Besides the exceptions documented below, implementations backed by a remote storage may throw
   * other exceptions when the storage cannot be reached or holds invalid data.
   *
   * @param taskId The unique identifier of the [Task] item to delete.
   * @throws NoSuchElementException if the [Task] item is not found.
   */
  suspend fun deleteTask(taskId: String)
}
