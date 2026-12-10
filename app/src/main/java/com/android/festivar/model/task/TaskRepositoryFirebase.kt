// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.model.task

import com.android.festivar.model.connectivity.ConnectivityRepositoryProvider
import com.android.festivar.model.event.EVENT_CREATIONS_COLLECTION
import com.android.festivar.model.event.withWaitingActions
import com.android.festivar.model.firestore.NotCachedException
import com.android.festivar.model.firestore.getOrThrowIfNotCached
import com.android.festivar.model.map.readStoredLocation
import com.android.festivar.model.offline.PendingChange
import com.android.festivar.model.offline.PendingChangeKind
import com.android.festivar.model.offline.PendingChangesStore
import com.android.festivar.model.offline.PendingChangesStoreProvider
import com.android.festivar.model.user.UsersRepositoryFirebase
import com.android.festivar.model.voicenote.VoiceNote
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import java.time.Duration
import java.time.ZonedDateTime
import java.util.UUID
import kotlin.collections.map
import kotlinx.coroutines.tasks.await

const val TASK_COLLECTION_PATH = "tasks"

/**
 * The tasks stored in Firestore.
 *
 * Offline, an edit is kept in the pending changes instead of being written, and sent on reconnect.
 * Until then, the task is read as the edit leaves it. A task created offline is read from its
 * action until it is sent.
 *
 * Offline only, a task is also read as the waiting [TaskAction]s leave it, and the tasks created
 * offline are listed with their event. Online, the actions are not read: an operation that writes
 * from the tasks it reads, such as quitting an event, must not send an action before the action
 * itself, nor list in an event a task the server does not have yet.
 *
 * @param db the Firestore instance of the tasks.
 * @param pendingChanges gives the store of the changes made offline; the one of the app by default.
 * @param isOnline tells whether the app is online; the connectivity of the app by default.
 */
class TaskRepositoryFirebase(
    private val db: FirebaseFirestore,
    private val pendingChanges: () -> PendingChangesStore = { PendingChangesStoreProvider.store },
    private val isOnline: () -> Boolean = {
      ConnectivityRepositoryProvider.repository.isOnline.value
    },
) : TasksRepository {

  private val userRepo by lazy { UsersRepositoryFirebase(db, pendingChanges, isOnline) }

  private val taskCollection
    get() = db.collection(TASK_COLLECTION_PATH)

  override fun getNewUid(): String {
    return UUID.randomUUID().toString()
  }

  override suspend fun getAllTasks(eventId: String): List<Task> {
    val stored =
        try {
          taskCollection.whereEqualTo("eventId", eventId).getOrThrowIfNotCached().documents.map {
            documentToTask(it)
          }
        } catch (e: NotCachedException) {
          // An event created offline has no task in the cache, only the ones created offline.
          if (!pendingChanges().isWaiting(EVENT_CREATIONS_COLLECTION, eventId)) throw e
          emptyList()
        }
    if (isOnline()) return stored
    val storedIds = stored.map { it.taskId }.toSet()
    val created =
        waitingCreations()
            .filter { (id, fields) -> fields["eventId"] == eventId && id !in storedIds }
            .map { (id, fields) -> readWithWaitingChanges(id, fields) }
    return stored + created
  }

  override suspend fun getTask(taskId: String): Task {
    waitingCreations()[taskId]?.let {
      return readWithWaitingChanges(taskId, it)
    }
    val document = taskCollection.document(taskId).getOrThrowIfNotCached()
    if (!document.exists()) {
      throw NoSuchElementException("Task '$taskId' does not exist.")
    }
    return documentToTask(document)
  }

  /**
   * The stored fields of the tasks created offline and still waiting, by task, in the order they
   * were made. Only a creation holds the fields of its task.
   */
  private fun waitingCreations(): Map<String, Map<String, Any?>> = buildMap {
    for (action in pendingChanges().waitingTaskActions()) {
      val fields = action.task ?: continue
      put(action.taskId, fields)
    }
  }

  /**
   * Task [id] stored with [stored], as the edit still waiting for it leaves it, and offline the
   * actions too: so that a change made offline is shown at once, before it is sent. The fields the
   * actions change ([TASK_ACTION_FIELDS]) are not taken from the edit, which does not send them.
   */
  private suspend fun readWithWaitingChanges(id: String, stored: Map<String, Any?>): Task {
    val store = pendingChanges()
    val edit =
        store.changes.value.firstOrNull {
          it.collection == TASK_COLLECTION_PATH && it.documentId == id
        }
    val data =
        if (edit == null) stored
        else edit.data - TASK_ACTION_FIELDS + stored.filterKeys { it in TASK_ACTION_FIELDS }
    val task = dataToTask(id, data)
    return if (isOnline()) task else task.withWaitingActions(store, userRepo::getUser)
  }

  override suspend fun addTask(task: Task) {
    val document = taskCollection.document(task.taskId)
    db.runTransaction { transaction ->
          require(!transaction.get(document).exists()) {
            "A Task with taskId '${task.taskId}' already exists."
          }
          transaction.set(document, task.toStoredData())
        }
        .await()
  }

  override suspend fun editTask(
      taskId: String,
      newValue: Task,
  ) {
    require(taskId == newValue.taskId) { "The edited Task must keep its existing taskId." }
    // While an edit or an action of the task waits, the edit waits behind it, so that they are
    // sent in order: an edit written at once would send the assignees of an action not sent yet,
    // and a task created offline does not exist on the server yet.
    if (
        !isOnline() ||
            pendingChanges().isWaiting(TASK_COLLECTION_PATH, taskId) ||
            pendingChanges().isActionWaitingOn(taskId)
    ) {
      keepEdit(taskId, newValue)
      return
    }
    val document = taskCollection.document(taskId)
    db.runTransaction { transaction ->
          if (!transaction.get(document).exists()) {
            throw NoSuchElementException("Task '$taskId' does not exist.")
          }

          transaction.update(document, newValue.toStoredData())
        }
        .await()
  }

  /**
   * Keeps the edit of task [taskId] until it is sent, with the task as the phone has it, so that it
   * is sent only if no one changed the task since. A task created offline is compared with the task
   * as it is created. Returns once it is kept, without the server.
   *
   * @throws NoSuchElementException if the task does not exist.
   * @throws NotCachedException if the app is offline and the task was never loaded.
   */
  private suspend fun keepEdit(taskId: String, newValue: Task) {
    val base =
        waitingCreations()[taskId]
            ?: taskCollection.document(taskId).getOrThrowIfNotCached().let { stored ->
              if (!stored.exists()) throw NoSuchElementException("Task '$taskId' does not exist.")
              stored.data
            }
    pendingChanges()
        .add(
            PendingChange(
                id = UUID.randomUUID().toString(),
                collection = TASK_COLLECTION_PATH,
                documentId = taskId,
                kind = PendingChangeKind.EDIT,
                data = newValue.toStoredData(),
                // Not used when an edit of the task already waits: the store keeps the base of
                // that one, the task as the phone had it before the first edit.
                baseData = base,
            )
        )
  }

  override suspend fun deleteTask(taskId: String) {
    val document = taskCollection.document(taskId)
    db.runTransaction { transaction ->
          if (!transaction.get(document).exists()) {
            throw NoSuchElementException("Task '$taskId' does not exist.")
          }

          transaction.delete(document)
        }
        .await()
  }

  /** The task of [document], as the changes still waiting for it leave it. */
  private suspend fun documentToTask(document: DocumentSnapshot): Task {
    // A document that does not exist has no data.
    val data = checkNotNull(document.data) { "Task '${document.id}' does not exist." }
    return readWithWaitingChanges(document.id, data)
  }

  /**
   * Task [id] rebuilt from its stored [fields], as they are kept with the creation of a task made
   * offline, without the changes still waiting.
   */
  internal suspend fun readStoredTask(id: String, fields: Map<String, Any?>): Task =
      dataToTask(id, fields)

  /**
   * Rebuilds task [id] from its stored [data], the fields of its document. A change waiting to be
   * sent holds the same fields, so it is read the same way.
   */
  private suspend fun dataToTask(id: String, data: Map<String, Any?>): Task {
    val ass =
        (data["assignees"] as? List<*>).orEmpty().map { value ->
          val userId =
              value as? String ?: throw IllegalArgumentException("Invalid member data: $value")
          userRepo.getUser(userId)
        }

    val takenAt =
        (data["takenAt"] as? Map<*, *>).orEmpty().entries.associate { (uid, time) ->
          require(uid is String && time is String) { "Invalid takenAt data: $uid=$time" }
          uid to ZonedDateTime.parse(time)
        }

    // A task without a pin has no spot field.
    val spot =
        (data["spot"] as? Map<*, *>)?.let {
          TaskSpot(
              structureId = it["structureId"] as? String,
              x = (it["x"] as? Number)?.toDouble(),
              y = (it["y"] as? Number)?.toDouble(),
          )
        }

    return Task(
        taskId = data["taskId"] as? String ?: id,
        eventId = (data["eventId"] as? String).required("eventId", id),
        title = (data["title"] as? String).required("title", id),
        description = data["description"] as? String ?: "",
        startTime = (data["startTime"] as? String)?.let(ZonedDateTime::parse),
        endTime = (data["endTime"] as? String)?.let(ZonedDateTime::parse),
        estimatedTime = (data["estimatedTime"] as? Number)?.toLong()?.let(Duration::ofNanos),
        location = readStoredLocation(data["location"], "task $id"),
        priority = (data["priority"] as? String)?.let(Priority::valueOf) ?: Priority.NONE,
        maxAssign = (data["maxAssign"] as? Number)?.toInt() ?: 1,
        assignees = ass,
        takenAt = takenAt,
        spot = spot,
        completed = data["completed"] as? Boolean ?: false,
        // Tasks saved before owners existed have no ownerId. They are deleted from Firestore, so a
        // missing one is an error, not a case to handle.
        ownerId = (data["ownerId"] as? String).required("ownerId", id),
        voiceNote = data["voiceNote"]?.let { readVoiceNote(it, id) },
    )
  }

  /** Rebuilds the stored voice note of task [taskId], or fails with an error naming the task. */
  private fun readVoiceNote(value: Any, taskId: String): VoiceNote {
    val invalid = "Invalid voice note data for task $taskId"
    val map = value as? Map<*, *> ?: throw IllegalArgumentException("$invalid.")
    return try {
      VoiceNote.fromMap(map)
    } catch (e: IllegalArgumentException) {
      throw IllegalArgumentException("$invalid: ${e.message}", e)
    }
  }

  private fun String?.required(field: String, documentId: String): String {
    return this ?: error("Task '$documentId' has missing $field")
  }
}

/**
 * The fields [this] task is stored with in Firestore. They hold only strings, numbers, booleans,
 * lists and maps, so that they can also be kept in a pending change.
 */
internal fun Task.toStoredData(): Map<String, Any?> =
    mapOf(
        "taskId" to taskId,
        "eventId" to eventId,
        "title" to title,
        "description" to description,
        "startTime" to startTime?.toString(),
        "endTime" to endTime?.toString(),
        "estimatedTime" to estimatedTime?.toNanos(),
        "location" to location?.toMap(),
        "priority" to priority.name,
        "maxAssign" to maxAssign,
        "assignees" to assignees.map { user -> user.uid },
        "takenAt" to takenAt.mapValues { it.value.toString() },
        "spot" to spot?.let { mapOf("structureId" to it.structureId, "x" to it.x, "y" to it.y) },
        "completed" to completed,
        "ownerId" to ownerId,
        "voiceNote" to voiceNote?.toMap(),
    )
