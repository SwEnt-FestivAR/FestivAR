// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.task

import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.GeoPosition
import java.time.Duration
import java.time.ZoneId
import java.time.ZonedDateTime
import junit.framework.TestCase.assertEquals
import junit.framework.TestCase.assertNull
import junit.framework.TestCase.assertTrue
import junit.framework.TestCase.fail
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test

class TasksRepositoryLocalTest {
  private lateinit var tasksRepositoryLocal: TasksRepositoryLocal

  private val task =
      Task(
          ownerId = "owner-1",
          taskId = "1",
          eventId = "event1",
          title = "Task",
          description = "Do something",
          startTime = ZonedDateTime.of(2026, 7, 1, 14, 0, 0, 0, ZoneId.of("Europe/Zurich")),
          endTime = ZonedDateTime.of(2026, 7, 1, 16, 0, 0, 0, ZoneId.of("Europe/Zurich")),
          estimatedTime = Duration.ofHours(1),
          location = Location("EPFL", GeoPosition(46.5191, 6.5668)),
          priority = Priority.MEDIUM,
          maxAssign = 4,
      )

  @Before
  fun setUp() {
    tasksRepositoryLocal = TasksRepositoryLocal()
  }

  /** Breaks if the local repository drops the location when it adds, edits or reads a task. */
  @Test
  fun location_isKeptByAddAndEdit() = runTest {
    tasksRepositoryLocal.addTask(task)
    assertEquals(task.location, tasksRepositoryLocal.getTask(task.taskId).location)

    val vidy = Location("Vidy", GeoPosition(46.5137, 6.6012))
    tasksRepositoryLocal.editTask(task.taskId, task.copy(location = vidy))
    assertEquals(vidy, tasksRepositoryLocal.getTask(task.taskId).location)

    tasksRepositoryLocal.editTask(task.taskId, task.copy(location = null))
    assertNull(tasksRepositoryLocal.getTask(task.taskId).location)
  }

  /**
   * This test verifies that getNewUid generates a non-empty identifier, and that a second call to
   * getNewUid generates a different identifier.
   */
  @Test
  fun correctlyGeneratesNewUID() {
    val taskId = tasksRepositoryLocal.getNewUid()
    assertTrue(taskId.isNotEmpty())

    val anotherUid = tasksRepositoryLocal.getNewUid()
    assertTrue(taskId != anotherUid)
    assertTrue(anotherUid.isNotEmpty())
  }

  /**
   * This test verifies that addTask successfully adds a Task item to the local repository. It also
   * tests that getAllTasks and getTask successfully retrieve the tasks.
   */
  @Test
  fun addTask_succeeds() = runTest {
    tasksRepositoryLocal.addTask(task)

    // Verify that the Task was added
    val tasks = tasksRepositoryLocal.getAllTasks(task.eventId)
    assertTrue(tasks.contains(task)) // Ensure the task is present
    assertEquals(1, tasks.size) // Ensure only one task is present

    val retrievedTask = tasksRepositoryLocal.getTask(task.taskId)
    assertEquals(task, retrievedTask)
  }

  /**
   * This test verifies that addTask throws an IllegalArgumentException when a Task with the same
   * identifier already exists, even if the other fields are different, and that the repository is
   * not modified.
   */
  @Test
  fun addTask_fails_whenTaskIdAlreadyExists() = runTest {
    tasksRepositoryLocal.addTask(task)

    // Exactly the same task.
    assertThrows(IllegalArgumentException::class.java) {
      runBlocking { tasksRepositoryLocal.addTask(task) }
    }
    // Another task with the same identifier.
    assertThrows(IllegalArgumentException::class.java) {
      runBlocking { tasksRepositoryLocal.addTask(task.copy(title = "Duplicate")) }
    }

    // The repository still contains only the first task.
    assertEquals(listOf(task), tasksRepositoryLocal.getAllTasks(task.eventId))
  }

  /**
   * This test verifies that editTask successfully updates an existing Task item in the local
   * repository. It also checks that the old Task item is no longer present and the updated item is
   * present with the correct updated values.
   */
  @Test
  fun editTask_succeeds() = runTest {
    tasksRepositoryLocal.addTask(task)

    val updatedTask = task.copy(title = "Updated Task")

    tasksRepositoryLocal.editTask(task.taskId, updatedTask)

    // Verify that the Task was updated
    val tasks = tasksRepositoryLocal.getAllTasks(task.eventId)
    assertTrue(tasks.contains(updatedTask)) // Ensure the updated task is present
    assertTrue(!tasks.contains(task)) // Ensure the old task is not present
    assertEquals(1, tasks.size) // Ensure only one task is present
  }

  /**
   * This test verifies that editTask throws an exception when trying to update a Task item that
   * does not exist in the local repository.
   */
  @Test
  fun editTask_failsWhenTaskNotFound() {
    assertThrows(NoSuchElementException::class.java) {
      runTest { tasksRepositoryLocal.editTask(task.taskId, task) }
    }
  }

  /**
   * This test verifies that editTask throws an IllegalArgumentException when newValue does not have
   * the same identifier as taskId, and that no task is overwritten.
   */
  @Test
  fun editTask_fails_whenNewValueHasDifferentTaskId() = runTest {
    val task2 = task.copy(taskId = "2", title = "Second Task")
    tasksRepositoryLocal.addTask(task)
    tasksRepositoryLocal.addTask(task2)

    assertThrows(IllegalArgumentException::class.java) {
      runBlocking { tasksRepositoryLocal.editTask(task.taskId, task2.copy(title = "Overwrite")) }
    }

    assertEquals(listOf(task, task2), tasksRepositoryLocal.getAllTasks(task.eventId))
  }

  /**
   * This test verifies that deleteTask successfully removes a Task item from the local repository,
   * and that getTask then throws an exception for it.
   */
  @Test
  fun deleteTaskById_callsOnSuccess() = runTest {
    tasksRepositoryLocal.addTask(task)

    tasksRepositoryLocal.deleteTask(task.taskId)

    // Verify that the Task was deleted
    val tasks = tasksRepositoryLocal.getAllTasks(task.eventId)
    assertTrue(!tasks.contains(task)) // Ensure the task is not present
    assertEquals(0, tasks.size) // Ensure no tasks are present

    assertThrows(NoSuchElementException::class.java) {
      runBlocking { tasksRepositoryLocal.getTask(task.taskId) }
    }
  }

  /** This test verifies that deleteTask only removes the Task item with the given identifier. */
  @Test
  fun deleteTaskById_deletesTheCorrectTask() = runTest {
    val task2 = task.copy(taskId = "2", title = "Second Task")
    tasksRepositoryLocal.addTask(task)
    tasksRepositoryLocal.addTask(task2)

    tasksRepositoryLocal.deleteTask(task.taskId)

    // Verify that the correct Task was deleted
    val tasks = tasksRepositoryLocal.getAllTasks(task.eventId)
    assertTrue(!tasks.contains(task)) // Ensure the first task is not present
    assertTrue(tasks.contains(task2)) // Ensure the second task is still present
    assertTrue(tasks.size == 1) // Ensure that it has not created or duplicated an element
  }

  /**
   * This test verifies that deleteTask throws an exception when trying to delete a Task item that
   * does not exist in the local repository.
   */
  @Test
  fun deleteTaskById_callsOnFailure_whenTaskNotFound() {
    assertThrows(NoSuchElementException::class.java) {
      runBlocking { tasksRepositoryLocal.deleteTask("non-existent-id") }
    }
  }

  /**
   * This test verifies that getAllTasks returns an empty list if no further Task add were done in
   * the repository.
   */
  @Test
  fun getAllTasks_returnEmptyList_whenCalledAtBeginning() = runTest {
    val tasks = tasksRepositoryLocal.getAllTasks(task.eventId)
    assertTrue(tasks.isEmpty())
  }

  @Test
  fun getAllTasks_filtersByEventId() = runTest {
    val otherTask = task.copy(taskId = "2", eventId = "event2")
    tasksRepositoryLocal.addTask(task)
    tasksRepositoryLocal.addTask(otherTask)

    assertEquals(listOf(task), tasksRepositoryLocal.getAllTasks(task.eventId))
    assertEquals(listOf(otherTask), tasksRepositoryLocal.getAllTasks(otherTask.eventId))
  }

  /**
   * This test verifies that getTask throws an exception when trying to get a Task from an empty
   * repository.
   */
  @Test
  fun getTaskById_callsOnFailure_whenRepositoryEmpty() {
    assertThrows(NoSuchElementException::class.java) {
      runBlocking { tasksRepositoryLocal.getTask("") }
    }
  }

  // **************************************************************************************//

  /** Number of tasks used by the tests below that fill the repository with many tasks. */
  private val manyTasksCount = 50

  /** Builds the i-th test task: a copy of [task] with a unique identifier and title. */
  private fun taskNumber(i: Int): Task = task.copy(taskId = "task$i", title = "Task $i")

  /** Adds [manyTasksCount] different tasks to the repository and returns them, in order. */
  private suspend fun addManyTasks(): List<Task> {
    val tasks = (0 until manyTasksCount).map { taskNumber(it) }
    for (t in tasks) {
      tasksRepositoryLocal.addTask(t)
    }
    return tasks
  }

  /**
   * Fails the test if [block] does not throw a [NoSuchElementException]. Any other exception is not
   * caught, so it also fails the test. Usable inside `runTest`.
   */
  private suspend fun assertThrowsSuspend(block: suspend () -> Unit) {
    try {
      block()
    } catch (e: NoSuchElementException) {
      return
    }
    fail("A NoSuchElementException was expected but none was thrown.")
  }

  /**
   * This test verifies that getAllTasks returns all the added tasks, in the order they were added.
   */
  @Test
  fun getAllTasks_manyTasks_returnsAllTasksInOrder() = runTest {
    val tasks = addManyTasks()
    assertEquals(tasks, tasksRepositoryLocal.getAllTasks(task.eventId))
  }

  /**
   * This test verifies that getTask returns the right task for every identifier in a full
   * repository.
   */
  @Test
  fun getTask_manyTasks_returnsEachCorrectTask() = runTest {
    val tasks = addManyTasks()
    for (t in tasks) {
      assertEquals(t, tasksRepositoryLocal.getTask(t.taskId))
    }
  }

  /**
   * This test verifies that getTask throws for many unknown identifiers, even when the repository
   * is full.
   */
  @Test
  fun getTask_manyTasks_failsForUnknownIds() = runTest {
    addManyTasks()
    for (i in manyTasksCount until manyTasksCount * 2) {
      assertThrowsSuspend { tasksRepositoryLocal.getTask("task$i") }
    }
    assertThrowsSuspend { tasksRepositoryLocal.getTask("") }
    assertThrowsSuspend { tasksRepositoryLocal.getTask("unknown") }
    assertThrowsSuspend { tasksRepositoryLocal.getTask("task1\n") }
    assertThrowsSuspend { tasksRepositoryLocal.getTask("task1\r\n") }
  }

  /**
   * This test verifies that editTask throws for unknown identifiers and leaves the repository
   * unchanged.
   */
  @Test
  fun editTask_manyTasks_failsForUnknownIdsAndChangesNothing() = runTest {
    val tasks = addManyTasks()
    for (i in manyTasksCount until manyTasksCount * 2) {
      assertThrowsSuspend { tasksRepositoryLocal.editTask("task$i", taskNumber(i)) }
    }
    assertEquals(tasks, tasksRepositoryLocal.getAllTasks(task.eventId))
  }

  /**
   * This test verifies that deleteTask throws for unknown or already deleted identifiers and
   * changes nothing.
   */
  @Test
  fun deleteTask_manyTasks_failsForUnknownOrAlreadyDeletedIds() = runTest {
    val tasks = addManyTasks()
    for (i in manyTasksCount until manyTasksCount * 2) {
      assertThrowsSuspend { tasksRepositoryLocal.deleteTask("task$i") }
    }
    assertEquals(tasks, tasksRepositoryLocal.getAllTasks(task.eventId))

    tasksRepositoryLocal.deleteTask(tasks[0].taskId)
    assertThrowsSuspend { tasksRepositoryLocal.deleteTask(tasks[0].taskId) }
  }
}
