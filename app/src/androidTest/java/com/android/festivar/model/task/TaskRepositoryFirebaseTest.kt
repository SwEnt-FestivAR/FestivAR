// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.task

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.FirebaseEmulatorSetup
import com.android.festivar.model.firestore.NotCachedException
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.model.offline.PendingChange
import com.android.festivar.model.offline.PendingChangeKind
import com.android.festivar.model.offline.PendingChangesStore
import com.android.festivar.model.offline.ReplayResult
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepositoryFirebase
import com.android.festivar.model.voicenote.VoiceNote
import com.android.festivar.whileOffline
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.firestore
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
  private lateinit var repository: TaskRepositoryFirebase
  private lateinit var task: Task

  @Before
  fun setUp() {
    FirebaseEmulatorSetup.configure()
    runBlocking {
      Firebase.auth.signInAnonymously().await()
      val userRepo = UsersRepositoryFirebase(Firebase.firestore)
      userRepo.addUser(User("user-1"))
      userRepo.addUser(User("user-2"))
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
      runCatching { userRepo.deleteUser("user-1") }
      runCatching { userRepo.deleteUser("user-2") }
      Firebase.auth.signOut()
    }
  }

  /** Breaks if getNewUid returns an empty id or the same id twice. */
  @Test
  fun getNewUid_returnsNonEmptyUniqueIds() {
    val first = repository.getNewUid()
    val second = repository.getNewUid()

    assertTrue(first.isNotEmpty())
    assertNotEquals(first, second)
  }

  /** Breaks if a field of the task is not written, or is written in another format. */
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

  /** Breaks if missing times or estimate are not written as null. */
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

  /** Breaks if a task written to Firestore is not read back the same. */
  @Test
  fun documentToTask_deserializesStoredTask() = runBlocking {
    val data = invokeToFirestoreData(task)
    val document = Firebase.firestore.collection(TASK_COLLECTION_PATH).document(task.taskId)
    document.set(data).await()

    assertEquals(task, invokeDocumentToTask(document.get().await()))
  }

  /** Breaks if a document missing optional fields is not read with their default values. */
  @Test
  fun documentToTask_usesDefaultsForMissingOptionalFields() = runBlocking {
    val documentId = "task-${UUID.randomUUID()}"
    val document = Firebase.firestore.collection(TASK_COLLECTION_PATH).document(documentId)
    document
        .set(
            mapOf(
                "eventId" to "event-2",
                "title" to "Minimal task",
                "assignees" to listOf("user-2"),
                "ownerId" to "owner-1",
                "voiceNote" to null,
            )
        )
        .await()

    try {
      assertEquals(
          Task(
              ownerId = "owner-1",
              taskId = documentId,
              eventId = "event-2",
              title = "Minimal task",
              assignees = listOf(User("user-2")),
          ),
          invokeDocumentToTask(document.get().await()),
      )
    } finally {
      document.delete().await()
    }
  }

  /** Breaks if takenAt is not written, or comes back with another instant or zone. */
  @Test
  fun takenAt_survivesTheRoundTrip() = runBlocking {
    val at = ZonedDateTime.parse("2037-05-12T09:12:00+02:00[Europe/Zurich]")
    val taken = task.copy(assignees = emptyList()).addAssignee(User("user-1"), at)
    repository.addTask(taken)

    val stored = repository.getTask(taken.taskId).takenAt.getValue("user-1")

    assertEquals(at.toInstant(), stored.toInstant())
    assertEquals(at.zone, stored.zone)
    assertEquals(taken, repository.getTask(taken.taskId))
  }

  /**
   * Breaks if a takenAt entry that is not a uid to ISO string pair loads silently instead of
   * failing.
   */
  @Test
  fun documentToTask_withABadTakenAtEntry_fails() = runBlocking {
    val documentId = "task-${UUID.randomUUID()}"
    val document = Firebase.firestore.collection(TASK_COLLECTION_PATH).document(documentId)
    document
        .set(
            mapOf(
                "eventId" to "event-2",
                "title" to "Old task",
                "assignees" to listOf("user-2"),
                "takenAt" to mapOf("user-2" to 1234),
                "ownerId" to "owner-1",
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

  /** Breaks if the structure of a spot is not written, or comes back changed. */
  @Test
  fun spotOnAStructure_survivesTheRoundTrip() = runBlocking {
    val pinned = task.copy(spot = TaskSpot.onStructure("stage"))
    repository.addTask(pinned)

    assertEquals(pinned, repository.getTask(pinned.taskId))
  }

  /** Breaks if the coordinates of a free point are not written, or lose their sign or decimals. */
  @Test
  fun spotAtAFreePoint_survivesTheRoundTrip() = runBlocking {
    val pinned = task.copy(spot = TaskSpot.at(2.5, -7.0))
    repository.addTask(pinned)

    assertEquals(TaskSpot.at(2.5, -7.0), repository.getTask(pinned.taskId).spot)
  }

  /** Breaks if a document without an owner loads instead of failing with a clear message. */
  @Test
  fun documentToTask_failsWhenTheOwnerIsMissing() = runBlocking {
    val documentId = "task-${UUID.randomUUID()}"
    val document = Firebase.firestore.collection(TASK_COLLECTION_PATH).document(documentId)
    document.set(mapOf("eventId" to "event-2", "title" to "Old task")).await()

    try {
      val failure = runCatching { invokeDocumentToTask(document.get().await()) }.exceptionOrNull()

      // The method is called through reflection, so the real error is wrapped.
      val cause = (failure as? java.lang.reflect.InvocationTargetException)?.cause ?: failure
      assertTrue(cause is IllegalStateException)
      assertEquals("Task '$documentId' has missing ownerId", cause?.message)
    } finally {
      document.delete().await()
    }
  }

  /** Breaks if getAllTasks misses a stored task of the event. */
  @Test
  fun getAllTasks_returnsStoredTasks() = runBlocking {
    repository.addTask(task)

    assertEquals(listOf(task), repository.getAllTasks(task.eventId))
  }

  /** Breaks if getAllTasks returns tasks for an event without any. */
  @Test
  fun getAllTasks_returnsEmptyListWhenNoTasksExist() = runBlocking {
    assertTrue(repository.getAllTasks(task.eventId).isEmpty())
  }

  /** Breaks if getAllTasks returns a task of another event. */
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

  /** Breaks if getTask does not return the task stored under its id. */
  @Test
  fun getTask_returnsTaskById() = runBlocking {
    repository.addTask(task)

    assertEquals(task, repository.getTask(task.taskId))
  }

  /** Breaks if getTask does not throw for an unknown id. */
  @Test
  fun getTask_throwsWhenTaskDoesNotExist() = runBlocking {
    assertThrows { repository.getTask(task.taskId) }
  }

  /** Breaks if addTask does not store the task, or accepts an id already stored. */
  @Test
  fun addTask_storesTaskAndThrowsWhenTaskIdAlreadyExists() = runBlocking {
    repository.addTask(task)

    assertEquals(task, repository.getTask(task.taskId))

    assertThrows { repository.addTask(task) }
  }

  /** Breaks if editTask does not replace the stored task. */
  @Test
  fun editTask_updatesExistingTask() = runBlocking {
    repository.addTask(task)
    val updatedTask = task.copy(title = "Updated task", completed = true)

    repository.editTask(task.taskId, updatedTask)

    assertEquals(updatedTask, repository.getTask(task.taskId))
  }

  /** Breaks if editTask accepts a new value with another id. */
  @Test
  fun editTask_throwsWhenTaskIdDiffers() = runBlocking {
    assertThrows { repository.editTask(task.taskId, task.copy(taskId = "other-task")) }
  }

  /** Breaks if editTask does not throw NoSuchElementException for an unknown id. */
  @Test
  fun editTask_throwsWhenTaskDoesNotExist() = runBlocking {
    assertThrowsOfType<NoSuchElementException> { repository.editTask(task.taskId, task) }
  }

  /** Breaks if editing an unknown task creates it. */
  @Test
  fun editTask_doesNotCreateTaskWhenTaskDoesNotExist() = runBlocking {
    assertThrowsOfType<NoSuchElementException> { repository.editTask(task.taskId, task) }

    assertThrowsOfType<NoSuchElementException> { repository.getTask(task.taskId) }
  }

  /** Breaks if deleteTask keeps the task. */
  @Test
  fun deleteTask_removesTask() = runBlocking {
    repository.addTask(task)

    repository.deleteTask(task.taskId)

    assertThrows { repository.getTask(task.taskId) }
  }

  /** Breaks if deleteTask does not throw NoSuchElementException for an unknown id. */
  @Test
  fun deleteTask_throwsWhenTaskDoesNotExist() = runBlocking {
    assertThrowsOfType<NoSuchElementException> { repository.deleteTask(task.taskId) }
  }

  /** Breaks if deleting a task already deleted does not throw NoSuchElementException. */
  @Test
  fun deleteTask_throwsWhenTaskWasAlreadyDeleted() = runBlocking {
    repository.addTask(task)
    repository.deleteTask(task.taskId)

    assertThrowsOfType<NoSuchElementException> { repository.deleteTask(task.taskId) }
  }

  /** Breaks if two concurrent deletes of the same task both succeed. */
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

  /** Breaks if a task read online cannot be read again offline. */
  @Test
  fun getTask_offline_returnsTheTaskReadBefore() = runBlocking {
    repository.addTask(task)
    repository.getTask(task.taskId)

    assertEquals(task, whileOffline { repository.getTask(task.taskId) })
  }

  /** Breaks if a task never read fails offline with another error than not cached. */
  @Test
  fun getTask_offline_throwsNotCachedForATaskNeverRead() = runBlocking {
    whileOffline { assertThrowsOfType<NotCachedException> { repository.getTask(task.taskId) } }
  }

  /** Breaks if the tasks of an event read online cannot be read again offline. */
  @Test
  fun getAllTasks_offline_returnsTheTasksReadBefore() = runBlocking {
    // An event of its own, so that no task cached by another test is listed with it.
    task = task.copy(eventId = "event-${UUID.randomUUID()}")
    repository.addTask(task)
    repository.getAllTasks(task.eventId)

    assertEquals(listOf(task), whileOffline { repository.getAllTasks(task.eventId) })
  }

  /** Breaks if the tasks of an event never read are shown offline as an empty list. */
  @Test
  fun getAllTasks_offline_throwsNotCachedForAnEventNeverRead() = runBlocking {
    whileOffline {
      assertThrowsOfType<NotCachedException> {
        repository.getAllTasks("event-${UUID.randomUUID()}")
      }
    }
  }

  /** A repository that counts as offline, with its own pending changes [store]. */
  private fun offlineRepository(store: PendingChangesStore) =
      TaskRepositoryFirebase(Firebase.firestore, pendingChanges = { store }, isOnline = { false })

  /** The task as the server holds it, read past the cache. */
  private suspend fun serverData(taskId: String): Map<String, Any?>? =
      Firebase.firestore
          .collection(TASK_COLLECTION_PATH)
          .document(taskId)
          .get(Source.SERVER)
          .await()
          .data

  /**
   * Breaks if an edit made offline is written instead of kept, or is kept without its data or the
   * task as the phone had it.
   */
  @Test
  fun editTask_offline_keepsTheEditWithTheCachedTask() = runBlocking {
    repository.addTask(task)
    repository.getTask(task.taskId)
    val before = serverData(task.taskId)
    val store = PendingChangesStore()
    val edited = task.copy(title = "Edited offline")

    whileOffline { offlineRepository(store).editTask(task.taskId, edited) }

    val kept = store.changes.value.single()
    assertEquals(TASK_COLLECTION_PATH, kept.collection)
    assertEquals(task.taskId, kept.documentId)
    assertEquals(PendingChangeKind.EDIT, kept.kind)
    assertEquals(invokeToFirestoreData(edited), kept.data)
    assertEquals(before, kept.baseData)
    assertEquals(before, serverData(task.taskId))
  }

  /**
   * Breaks if a second edit made offline is kept apart from the first, or loses the task as the
   * phone had it before the first one.
   */
  @Test
  fun editTask_offline_twice_keepsOneEditOnTheFirstBase() = runBlocking {
    repository.addTask(task)
    repository.getTask(task.taskId)
    val before = serverData(task.taskId)
    val store = PendingChangesStore()
    val last = task.copy(title = "Second edit")

    whileOffline {
      offlineRepository(store).editTask(task.taskId, task.copy(title = "First edit"))
      offlineRepository(store).editTask(task.taskId, last)
    }

    val kept = store.changes.value.single()
    assertEquals(invokeToFirestoreData(last), kept.data)
    assertEquals(before, kept.baseData)
  }

  /**
   * Breaks if an edit made online while an edit of the task waits is written before the waiting
   * one, instead of being kept behind it.
   */
  @Test
  fun editTask_online_whileAnEditWaits_keepsItBehind() = runBlocking {
    repository.addTask(task)
    repository.getTask(task.taskId)
    val before = serverData(task.taskId)
    val store = PendingChangesStore()
    whileOffline {
      offlineRepository(store).editTask(task.taskId, task.copy(title = "Offline edit"))
    }
    val online =
        TaskRepositoryFirebase(Firebase.firestore, pendingChanges = { store }, isOnline = { true })
    val last = task.copy(title = "Online edit")

    online.editTask(task.taskId, last)

    assertEquals(invokeToFirestoreData(last), store.changes.value.single().data)
    assertEquals(before, serverData(task.taskId))
  }

  /** Breaks if an edit made online with nothing waiting is kept instead of written. */
  @Test
  fun editTask_online_withNothingWaiting_writesAtOnce() = runBlocking {
    repository.addTask(task)
    val store = PendingChangesStore()
    val online =
        TaskRepositoryFirebase(Firebase.firestore, pendingChanges = { store }, isOnline = { true })
    val edited = task.copy(title = "Online edit")

    online.editTask(task.taskId, edited)

    assertTrue(store.changes.value.isEmpty())
    assertEquals(edited, repository.getTask(task.taskId))
  }

  /** Breaks if an edit of a task never loaded is kept offline without its base. */
  @Test
  fun editTask_offline_throwsNotCachedForATaskNeverRead() = runBlocking {
    val store = PendingChangesStore()

    whileOffline {
      assertThrowsOfType<NotCachedException> {
        offlineRepository(store).editTask(task.taskId, task)
      }
    }
    assertTrue(store.changes.value.isEmpty())
  }

  /** Breaks if an edit of a task known to be deleted is kept offline, or creates it later. */
  @Test
  fun editTask_offline_throwsForATaskKnownToBeDeleted() = runBlocking {
    repository.addTask(task)
    repository.deleteTask(task.taskId)
    // Read once deleted, so that the cache knows it no longer exists.
    assertThrowsOfType<NoSuchElementException> { repository.getTask(task.taskId) }
    val store = PendingChangesStore()

    whileOffline {
      assertThrowsOfType<NoSuchElementException> {
        offlineRepository(store).editTask(task.taskId, task)
      }
    }
    assertTrue(store.changes.value.isEmpty())
  }

  /** Breaks if a task edited offline is read back offline as it was before the edit. */
  @Test
  fun getTask_offline_showsTheEditMadeOffline() = runBlocking {
    repository.addTask(task)
    repository.getTask(task.taskId)
    val offline = offlineRepository(PendingChangesStore())
    val edited = task.copy(title = "Edited offline", completed = true)

    val read = whileOffline {
      offline.editTask(task.taskId, edited)
      offline.getTask(task.taskId)
    }

    assertEquals(edited, read)
  }

  /**
   * Breaks if the tasks of an event read offline do not show the edit made offline, or show it on
   * another task of the event.
   */
  @Test
  fun getAllTasks_offline_showsTheEditMadeOfflineOnItsTaskOnly() = runBlocking {
    // An event of its own, so that no task cached by another test is listed with it.
    task = task.copy(eventId = "event-${UUID.randomUUID()}")
    val other = newTask().copy(eventId = task.eventId, title = "Other task")
    repository.addTask(task)
    repository.addTask(other)
    try {
      repository.getAllTasks(task.eventId)
      val offline = offlineRepository(PendingChangesStore())
      val edited = task.copy(title = "Edited offline")

      val read = whileOffline {
        offline.editTask(task.taskId, edited)
        offline.getAllTasks(task.eventId)
      }

      assertEquals(setOf(edited, other), read.toSet())
    } finally {
      Firebase.firestore.collection(TASK_COLLECTION_PATH).document(other.taskId).delete().await()
    }
  }

  /**
   * Breaks if, once online again, a task is read as the server has it while its edit made offline
   * is not sent yet.
   */
  @Test
  fun getTask_online_showsTheEditStillWaiting() = runBlocking {
    repository.addTask(task)
    repository.getTask(task.taskId)
    val store = PendingChangesStore()
    val edited = task.copy(title = "Edited offline")
    whileOffline { offlineRepository(store).editTask(task.taskId, edited) }
    val online =
        TaskRepositoryFirebase(Firebase.firestore, pendingChanges = { store }, isOnline = { true })

    assertEquals(edited, online.getTask(task.taskId))
    assertEquals(task, repository.getTask(task.taskId))
  }

  /** Adds the task, then keeps [edited] offline, as the app does, and returns the kept edit. */
  private suspend fun keptEdit(edited: Task): PendingChange {
    repository.addTask(task)
    repository.getTask(task.taskId)
    val store = PendingChangesStore()
    whileOffline { offlineRepository(store).editTask(task.taskId, edited) }
    return store.changes.value.single()
  }

  private val replayer by lazy { TaskPendingChangeReplayer(Firebase.firestore) }

  /** Breaks if an edit made offline is not written on reconnect when no one changed the task. */
  @Test
  fun replay_unchangedTask_writesTheEdit() = runBlocking {
    val edited = task.copy(title = "Edited offline")
    val change = keptEdit(edited)

    assertEquals(ReplayResult.Applied, replayer.replay(change))
    assertEquals(edited, repository.getTask(task.taskId))
  }

  /** Breaks if, once an edit is sent, the phone reads the task offline as it was before it. */
  @Test
  fun replay_thenOffline_readsTheTaskAsWritten() = runBlocking {
    val edited = task.copy(title = "Edited offline")
    val change = keptEdit(edited)

    replayer.replay(change)

    assertEquals(edited, whileOffline { repository.getTask(task.taskId) })
  }

  /** Breaks if an edit made offline erases a change someone made on the server since. */
  @Test
  fun replay_taskChangedOnTheServer_refusesTheEdit() = runBlocking {
    val change = keptEdit(task.copy(title = "Edited offline"))
    val other = task.copy(title = "Edited by someone else")
    repository.editTask(task.taskId, other)

    assertTrue(replayer.replay(change) is ReplayResult.Refused)
    assertEquals(other, repository.getTask(task.taskId))
  }

  /** Breaks if an edit made offline brings back a task deleted since. */
  @Test
  fun replay_deletedTask_refusesTheEdit() = runBlocking {
    val change = keptEdit(task.copy(title = "Edited offline"))
    repository.deleteTask(task.taskId)

    assertTrue(replayer.replay(change) is ReplayResult.Refused)
    assertNull(serverData(task.taskId))
  }

  /** Breaks if an edit the server already has, as when it is sent twice, is refused. */
  @Test
  fun replay_editTheServerAlreadyHas_countsAsWritten() = runBlocking {
    val change = keptEdit(task.copy(title = "Edited offline"))
    replayer.replay(change)

    assertEquals(ReplayResult.Applied, replayer.replay(change))
  }

  /** Breaks if an edit sent while the server is out of reach is refused instead of retried. */
  @Test
  fun replay_offline_throwsSoTheEditIsSentLater() = runBlocking {
    val change = keptEdit(task.copy(title = "Edited offline"))

    whileOffline { assertThrows { replayer.replay(change) } }
    assertEquals(ReplayResult.Applied, replayer.replay(change))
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
          ownerId = "owner-1",
          taskId = "task-${UUID.randomUUID()}",
          eventId = "event-1",
          title = "Task",
          description = "Description",
          startTime = ZonedDateTime.of(2026, 7, 1, 14, 0, 0, 0, ZoneId.of("Europe/Zurich")),
          endTime = ZonedDateTime.of(2026, 7, 1, 16, 0, 0, 0, ZoneId.of("Europe/Zurich")),
          estimatedTime = Duration.ofHours(1),
          location = Location("EPFL", GeoPosition(46.5191, 6.5668)),
          priority = Priority.MEDIUM,
          maxAssign = 2,
          assignees = listOf(User("user-1")),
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
