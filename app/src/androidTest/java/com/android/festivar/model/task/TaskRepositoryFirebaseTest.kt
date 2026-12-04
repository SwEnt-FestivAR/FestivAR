// Co-authored-by: Gemini
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.task

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.FirebaseEmulatorSetup
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepositoryFirebase
import com.android.festivar.model.voicenote.VoiceNote
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.firestore
import io.mockk.every
import io.mockk.mockk
import java.time.Duration
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID
import kotlin.coroutines.intrinsics.suspendCoroutineUninterceptedOrReturn
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TaskRepositoryFirebaseTest {
  private val runId = UUID.randomUUID().toString()
  private val user1 = "user-1-$runId"
  private val user2 = "user-2-$runId"
  private lateinit var repository: TaskRepositoryFirebase
  private lateinit var task: Task

  @Before
  fun setUp() {
    FirebaseEmulatorSetup.configure()
    runBlocking {
      Firebase.auth.signInAnonymously().await()
      val userRepo = UsersRepositoryFirebase(Firebase.firestore)
      userRepo.addUser(User(user1))
      userRepo.addUser(User(user2))
    }
    task = newTask()
    repository = TaskRepositoryFirebase(Firebase.firestore)
  }

  @After
  fun tearDown() {
    runBlocking {
      if (::task.isInitialized) {
        Firebase.firestore.collection(TASK_COLLECTION_PATH).document(task.taskId).delete().await()
      }
      val userRepo = UsersRepositoryFirebase(Firebase.firestore)
      runCatching { userRepo.deleteUser(user1) }
      runCatching { userRepo.deleteUser(user2) }
      Firebase.auth.signOut()
    }
  }

  @Test
  fun getNewUid_returnsNonEmptyUniqueIds() {
    val first = repository.getNewUid()
    val second = repository.getNewUid()

    assertTrue(first.isNotEmpty())
    assertNotEquals(first, second)
  }

  @Test
  fun toFirestoreData_serializesTaskFields() {
    val data = invokeToFirestoreData(task)

    assertEquals(task.taskId, data["taskId"])
    assertEquals(task.eventId, data["eventId"])
    assertEquals(task.title, data["title"])
    assertEquals(task.description, data["description"])
    assertEquals(task.startTime.toString(), data["startTime"])
    assertEquals(task.endTime.toString(), data["endTime"])
    assertEquals(task.estimatedTime!!.toNanos(), data["estimatedTime"])
    assertEquals(task.location?.toMap(), data["location"])
    assertEquals(task.priority.name, data["priority"])
    assertEquals(task.maxAssign, data["maxAssign"])
    assertEquals(task.assignees.map { it.uid }, data["assignees"])
    assertEquals(task.completed, data["completed"])
  }

  @Test
  fun toFirestoreData_serializesOptionalFieldsAsNull() {
    val taskWithoutOptionalFields =
        task.copy(startTime = null, endTime = null, estimatedTime = null)

    val data = invokeToFirestoreData(taskWithoutOptionalFields)

    assertNull(data["startTime"])
    assertNull(data["endTime"])
    assertNull(data["estimatedTime"])
  }

  /**
   * Breaks if a task's voice note is not written to its document, or is written when the task has
   * none.
   */
  @Test
  fun toFirestoreData_serializesTheVoiceNote() {
    val note = voiceNote()

    val stored =
        mapOf(
            "id" to "note-1",
            "audioUrl" to "https://example.com/note-1.m4a",
            "duration" to 14_000_000_000L,
            "createdAt" to "2026-07-01T10:00+02:00[Europe/Zurich]",
            "waveform" to listOf(0.25, 0.5, 1.0),
        )

    assertEquals(stored, invokeToFirestoreData(task.copy(voiceNote = note))["voiceNote"])
    assertNull(invokeToFirestoreData(task)["voiceNote"])
  }

  /** Breaks if a stored voice note is not read back with the task. */
  @Test
  fun documentToTask_deserializesTheStoredVoiceNote() = runBlocking {
    val withNote = task.copy(voiceNote = voiceNote())
    val document = Firebase.firestore.collection(TASK_COLLECTION_PATH).document(task.taskId)
    document.set(invokeToFirestoreData(withNote)).await()

    assertEquals(withNote, invokeDocumentToTask(document.get().await()))
  }

  /** Breaks if adding or removing a voice note by editing a task is lost when it is read again. */
  @Test
  fun editTask_keepsTheVoiceNote_afterReadingTheTaskAgain() = runBlocking {
    repository.addTask(task)
    val withNote = task.copy(voiceNote = voiceNote())

    repository.editTask(task.taskId, withNote)
    assertEquals(withNote, repository.getTask(task.taskId))

    repository.editTask(task.taskId, task)
    assertNull(repository.getTask(task.taskId).voiceNote)
  }

  /** Breaks if a corrupt stored voice note no longer fails with an error naming its task. */
  @Test
  fun getTask_namesTheTask_whenTheStoredVoiceNoteIsInvalid() = runBlocking {
    val document = Firebase.firestore.collection(TASK_COLLECTION_PATH).document(task.taskId)
    document.set(invokeToFirestoreData(task) + ("voiceNote" to "text")).await()

    val error =
        assertThrows(IllegalArgumentException::class.java) {
          runBlocking { repository.getTask(task.taskId) }
        }
    assertEquals("Invalid voice note data for task ${task.taskId}.", error.message)
  }

  @Test
  fun documentToTask_deserializesStoredTask() = runBlocking {
    val data = invokeToFirestoreData(task)
    val document = Firebase.firestore.collection(TASK_COLLECTION_PATH).document(task.taskId)
    document.set(data).await()

    assertEquals(task, invokeDocumentToTask(document.get().await()))
  }

  @Test
  fun documentToTask_usesDefaultsForMissingOptionalFields() = runBlocking {
    val documentId = "task-${UUID.randomUUID()}"
    val currentUid = Firebase.auth.currentUser!!.uid
    val document = Firebase.firestore.collection(TASK_COLLECTION_PATH).document(documentId)
    document
        .set(
            mapOf(
                "eventId" to "event-2",
                "title" to "Minimal task",
                "assignees" to listOf(user2),
                "ownerId" to currentUid,
                "voiceNote" to null,
            )
        )
        .await()

    try {
      assertEquals(
          Task(
              ownerId = currentUid,
              taskId = documentId,
              eventId = "event-2",
              title = "Minimal task",
              assignees = listOf(User(user2)),
          ),
          invokeDocumentToTask(document.get().await()),
      )
    } finally {
      document.delete().await()
    }
  }

  // Breaks if takenAt is not written, or comes back with another instant or zone.
  @Test
  fun takenAt_survivesTheRoundTrip() = runBlocking {
    val at = ZonedDateTime.parse("2037-05-12T09:12:00+02:00[Europe/Zurich]")
    val taken = task.copy(assignees = emptyList()).addAssignee(User(user1), at)
    repository.addTask(taken)

    val stored = repository.getTask(taken.taskId).takenAt.getValue(user1)

    assertEquals(at.toInstant(), stored.toInstant())
    assertEquals(at.zone, stored.zone)
    assertEquals(taken, repository.getTask(taken.taskId))
  }

  // Breaks if a takenAt entry that is not a uid to ISO string pair loads silently instead of
  // failing.
  @Test
  fun documentToTask_withABadTakenAtEntry_fails() = runBlocking {
    val documentId = "task-${UUID.randomUUID()}"
    val currentUid = Firebase.auth.currentUser!!.uid
    val document = Firebase.firestore.collection(TASK_COLLECTION_PATH).document(documentId)
    document
        .set(
            mapOf(
                "eventId" to "event-2",
                "title" to "Old task",
                "assignees" to listOf(user2),
                "takenAt" to mapOf(user2 to 1234),
                "ownerId" to currentUid,
            )
        )
        .await()

    try {
      val snapshot = document.get().await()
      assertThrowsOfType<IllegalArgumentException> { invokeDocumentToTask(snapshot) }
    } finally {
      document.delete().await()
    }
  }

  /** Breaks if the location of a task is not saved with its coordinates and read back. */
  @Test
  fun location_isSavedAndReadBack() = runBlocking {
    repository.addTask(task)

    assertEquals(task.location, repository.getTask(task.taskId).location)
  }

  /** Breaks if editing a task to no location keeps the place it had before. */
  @Test
  fun location_isClearedByAnEditWithoutLocation() = runBlocking {
    repository.addTask(task)

    repository.editTask(task.taskId, task.copy(location = null))

    assertNull(repository.getTask(task.taskId).location)
  }

  /** Breaks if a task saved with a text location, before the coordinates, stops loading. */
  @Test
  fun location_savedAsTextReadsAsNoLocation() = runBlocking {
    repository.addTask(task)
    Firebase.firestore
        .collection(TASK_COLLECTION_PATH)
        .document(task.taskId)
        .update("location", "EPFL")
        .await()

    assertNull(repository.getTask(task.taskId).location)
  }

  /** Breaks if a task without a location is written with a value other than `null`. */
  @Test
  fun toFirestoreData_serializesNoLocationAsNull() {
    assertNull(invokeToFirestoreData(task.copy(location = null))["location"])
  }

  // Breaks if the structure of a spot is not written, or comes back changed.
  @Test
  fun spotOnAStructure_survivesTheRoundTrip() = runBlocking {
    val pinned = task.copy(spot = TaskSpot.onStructure("stage"))
    repository.addTask(pinned)

    assertEquals(pinned, repository.getTask(pinned.taskId))
  }

  // Breaks if the coordinates of a free point are not written, or lose their sign or decimals.
  @Test
  fun spotAtAFreePoint_survivesTheRoundTrip() = runBlocking {
    val pinned = task.copy(spot = TaskSpot.at(2.5, -7.0))
    repository.addTask(pinned)

    assertEquals(TaskSpot.at(2.5, -7.0), repository.getTask(pinned.taskId).spot)
  }

  /** Breaks if a stored task without an ownerId is accepted. */
  @Test
  fun documentToTask_failsWhenTheOwnerIsMissing() = runBlocking {
    val snapshot = mockk<DocumentSnapshot>(relaxed = true)
    every { snapshot.exists() } returns true
    every { snapshot.id } returns "task-1"
    every { snapshot.getString(any()) } returns null
    every { snapshot.getString("eventId") } returns "event-2"
    every { snapshot.getString("title") } returns "Old task"
    every { snapshot.getString("ownerId") } returns null
    every { snapshot.get(any<String>()) } returns null
    every { snapshot.get("assignees") } returns emptyList<String>()

    val failure = runCatching { invokeDocumentToTask(snapshot) }.exceptionOrNull()

    // The method is called through reflection, so the real error is wrapped.
    val cause = generateSequence(failure) { it.cause }.firstOrNull { it is IllegalStateException }
    assertEquals("Task 'task-1' has missing ownerId", cause?.message)
  }

  @Test
  fun getAllTasks_returnsStoredTasks() = runBlocking {
    repository.addTask(task)

    assertEquals(listOf(task), repository.getAllTasks(task.eventId))
  }

  @Test
  fun getAllTasks_returnsEmptyListWhenNoTasksExist() = runBlocking {
    assertTrue(repository.getAllTasks(task.eventId).isEmpty())
  }

  @Test
  fun getAllTasks_filtersByEventId() = runBlocking {
    val otherTask = task.copy(taskId = "task-${UUID.randomUUID()}", eventId = "event-2")
    repository.addTask(task)
    repository.addTask(otherTask)

    try {
      assertEquals(listOf(task), repository.getAllTasks(task.eventId))
    } finally {
      Firebase.firestore
          .collection(TASK_COLLECTION_PATH)
          .document(otherTask.taskId)
          .delete()
          .await()
    }
  }

  @Test
  fun getTask_returnsTaskById() = runBlocking {
    repository.addTask(task)

    assertEquals(task, repository.getTask(task.taskId))
  }

  @Test
  fun getTask_throwsWhenTaskDoesNotExist() = runBlocking {
    assertThrows { repository.getTask(task.taskId) }
  }

  @Test
  fun addTask_storesTaskAndThrowsWhenTaskIdAlreadyExists() = runBlocking {
    repository.addTask(task)

    assertEquals(task, repository.getTask(task.taskId))

    assertThrows { repository.addTask(task) }
  }

  @Test
  fun editTask_updatesExistingTask() = runBlocking {
    repository.addTask(task)
    val updatedTask = task.copy(title = "Updated task", completed = true)

    repository.editTask(task.taskId, updatedTask)

    assertEquals(updatedTask, repository.getTask(task.taskId))
  }

  @Test
  fun editTask_throwsWhenTaskIdDiffers() = runBlocking {
    assertThrows { repository.editTask(task.taskId, task.copy(taskId = "other-task")) }
  }

  @Test
  fun editTask_throwsWhenTaskDoesNotExist() = runBlocking {
    assertThrowsOfType<NoSuchElementException> { repository.editTask(task.taskId, task) }
  }

  @Test
  fun editTask_doesNotCreateTaskWhenTaskDoesNotExist() = runBlocking {
    assertThrowsOfType<NoSuchElementException> { repository.editTask(task.taskId, task) }

    assertThrowsOfType<NoSuchElementException> { repository.getTask(task.taskId) }
  }

  @Test
  fun deleteTask_removesTask() = runBlocking {
    repository.addTask(task)

    repository.deleteTask(task.taskId)

    assertThrows { repository.getTask(task.taskId) }
  }

  @Test
  fun deleteTask_throwsWhenTaskDoesNotExist() = runBlocking {
    assertThrowsOfType<NoSuchElementException> { repository.deleteTask(task.taskId) }
  }

  @Test
  fun deleteTask_throwsWhenTaskWasAlreadyDeleted() = runBlocking {
    repository.addTask(task)
    repository.deleteTask(task.taskId)

    assertThrowsOfType<NoSuchElementException> { repository.deleteTask(task.taskId) }
  }

  @Test
  fun deleteTask_concurrentDeletesOnlySucceedOnce() = runBlocking {
    repository.addTask(task)

    val results =
        listOf(
                async { runCatching { repository.deleteTask(task.taskId) } },
                async { runCatching { repository.deleteTask(task.taskId) } },
            )
            .awaitAll()

    assertEquals(1, results.count { it.isSuccess })
    assertTrue(results.single { it.isFailure }.exceptionOrNull() is NoSuchElementException)
  }

  private fun voiceNote() =
      VoiceNote(
          id = "note-1",
          audioUrl = "https://example.com/note-1.m4a",
          duration = Duration.ofSeconds(14),
          createdAt = ZonedDateTime.of(2026, 7, 1, 10, 0, 0, 0, ZoneId.of("Europe/Zurich")),
          waveform = listOf(0.25f, 0.5f, 1f),
      )

  private fun newTask(): Task =
      Task(
          ownerId = Firebase.auth.currentUser?.uid ?: "owner-1",
          taskId = "task-${UUID.randomUUID()}",
          eventId = "event-1-$runId",
          title = "Task",
          description = "Description",
          startTime = ZonedDateTime.of(2026, 7, 1, 14, 0, 0, 0, ZoneId.of("Europe/Zurich")),
          endTime = ZonedDateTime.of(2026, 7, 1, 16, 0, 0, 0, ZoneId.of("Europe/Zurich")),
          estimatedTime = Duration.ofHours(1),
          location = Location("EPFL", GeoPosition(46.5191, 6.5668)),
          priority = Priority.MEDIUM,
          maxAssign = 2,
          assignees = listOf(User(user1)),
          completed = false,
      )

  private suspend fun assertThrows(block: suspend () -> Unit) {
    var thrown = false
    try {
      block()
    } catch (_: Exception) {
      thrown = true
    }
    assertTrue("Expected an exception", thrown)
  }

  private suspend inline fun <reified T : Throwable> assertThrowsOfType(
      crossinline block: suspend () -> Unit,
  ) {
    var thrown: Throwable? = null
    try {
      block()
    } catch (exception: Exception) {
      thrown = exception
    }
    assertTrue("Expected ${T::class.java.simpleName} but got $thrown", thrown is T)
  }

  @Suppress("UNCHECKED_CAST")
  private fun invokeToFirestoreData(task: Task): Map<String, Any?> {
    val method =
        TaskRepositoryFirebase::class.java.getDeclaredMethod("toFirestoreData", Task::class.java)
    method.isAccessible = true
    return method.invoke(repository, task) as Map<String, Any?>
  }

  private suspend fun invokeDocumentToTaskSuspend(document: DocumentSnapshot): Task {
    val method =
        TaskRepositoryFirebase::class.java.declaredMethods.first { it.name == "documentToTask" }
    method.isAccessible = true
    return suspendCoroutineUninterceptedOrReturn<Task> { cont ->
      method.invoke(repository, document, cont)
    }
  }

  private fun invokeDocumentToTask(document: DocumentSnapshot): Task {
    return runBlocking { invokeDocumentToTaskSuspend(document) }
  }

  private companion object {
    @JvmStatic
    @BeforeClass
    fun configureFirestoreEmulator() {
      FirebaseEmulatorSetup.configure()
    }
  }
}
