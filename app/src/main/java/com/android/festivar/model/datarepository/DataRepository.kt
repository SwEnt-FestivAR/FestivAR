// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.model.datarepository

import android.util.Log
import com.android.festivar.model.audio.AudioRepository
import com.android.festivar.model.authentication.AuthRepository
import com.android.festivar.model.chat.CHAT_COLLECTION_PATH
import com.android.festivar.model.chat.Chat
import com.android.festivar.model.chat.ChatMessage
import com.android.festivar.model.chat.ChatRepository
import com.android.festivar.model.chat.MessageContent
import com.android.festivar.model.chat.waitingMessages
import com.android.festivar.model.event.EVENT_COLLECTION_PATH
import com.android.festivar.model.event.EVENT_CREATIONS_COLLECTION
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.model.event.MemberAction
import com.android.festivar.model.event.MemberActionType
import com.android.festivar.model.event.canKick
import com.android.festivar.model.event.isMemberActionWaitingOn
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.event.toCreation
import com.android.festivar.model.images.ImageStorage
import com.android.festivar.model.map.area.SiteArea
import com.android.festivar.model.map.area.SiteAreasRepository
import com.android.festivar.model.map.area.areaNameKey
import com.android.festivar.model.map.placedobject.PlacedObjectsRepository
import com.android.festivar.model.offline.PendingChangesStore
import com.android.festivar.model.task.TASK_COLLECTION_PATH
import com.android.festivar.model.task.Task
import com.android.festivar.model.task.TaskAction
import com.android.festivar.model.task.TaskActionType
import com.android.festivar.model.task.TasksRepository
import com.android.festivar.model.task.isActionWaitingOn
import com.android.festivar.model.task.toStoredData
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepository
import java.io.IOException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Coordinates the operations that span several repositories, so that [Event]s, [Task]s and [User]s
 * stay consistent with each other (for example an event member always lists the event in
 * [User.joinedEvents]).
 *
 * Every operation works in two phases:
 * 1. it reads the current data and computes every new version, so a rule broken by the model (for
 *    example a full task) fails before anything is written;
 * 2. it writes the new versions one by one, remembering how to undo each write. If a write fails,
 *    the writes already done are undone in reverse order, then the original exception is rethrown.
 *
 * The undo is not a transaction: it writes back the versions read in phase 1, so a change made by
 * someone else in the meantime can be overwritten. If an undo fails too, the data stays
 * inconsistent and a [DataInconsistencyException] is thrown.
 *
 * Offline, the task actions, kicks and role changes are checked on the data the phone has, then
 * kept in [pendingChanges]: they are done again on the latest data of the server on reconnect. They
 * are kept online too while an edit or the creation of their event waits, since an edit does not
 * send the fields they write, and an event created offline is not on the server yet. The other
 * writes of an event are refused then (see [checkEventCanBeWritten]).
 *
 * @property authRepository The repository handling the authentication.
 * @property tasksRepository The repository storing the [Task]s.
 * @property eventsRepository The repository storing the [Event]s.
 * @property usersRepository The repository storing the [User]s.
 * @property chatRepository The repository storing the chats, when configured.
 * @property placedObjectsRepository The repository storing the objects placed on the site of each
 *   event, when configured.
 * @property siteAreasRepository The repository storing the areas of the site of each event, when
 *   configured.
 * @property audioRepository The storage of the audio files, used to remove the voice notes of the
 *   [Task]s and the voice messages of the chats that are deleted.
 */
interface DataRepository {

  val authRepository: AuthRepository
  val tasksRepository: TasksRepository
  val eventsRepository: EventsRepository
  val usersRepository: UsersRepository
  val chatRepository: ChatRepository?
  val audioRepository: AudioRepository
  val imageStorage: ImageStorage
  val placedObjectsRepository: PlacedObjectsRepository?
  val siteAreasRepository: SiteAreasRepository?

  /** Where the actions made offline are kept until they are sent; null to always write at once. */
  val pendingChanges: PendingChangesStore?

  /** Whether the app is online, so that the actions are written at once. */
  fun isOnline(): Boolean

  /**
   * Keeps [action] in [pendingChanges] instead of doing it, if the app is offline or an action or
   * an edit of the same task still waits: so that the changes of a task are sent in the order they
   * were made, and the action is not written in part while the task waits behind an edit. An action
   * that writes the event [eventId] waits behind an edit or the creation of it too.
   *
   * @param eventId the event the action writes, or null if it writes only the task.
   * @return true if the action was kept, and must not be written now.
   */
  private suspend fun keptForLater(action: TaskAction, eventId: String?): Boolean {
    val store = pendingChanges ?: return false
    val waits =
        store.isActionWaitingOn(action.taskId) ||
            store.isWaiting(TASK_COLLECTION_PATH, action.taskId) ||
            (eventId != null && isEventChangeWaiting(eventId))
    if (isOnline() && !waits) return false
    store.add(action.toPendingChange())
    return true
  }

  /**
   * Keeps [action] in [pendingChanges] instead of doing it, if the app is offline or an action, an
   * edit or the creation of its event, a change of one of the [changedTasks] or an edit of one of
   * the [changedChats] it writes waits, so that it is sent after them.
   *
   * @return true if the action was kept, and must not be written now.
   */
  private suspend fun keptForLater(
      action: MemberAction,
      changedTasks: List<String>,
      changedChats: List<String> = emptyList(),
  ): Boolean {
    val store = pendingChanges ?: return false
    val waits =
        store.isMemberActionWaitingOn(action.eventId) ||
            isEventChangeWaiting(action.eventId) ||
            changedTasks.any { isTaskWaiting(it) } ||
            isChatEditWaiting(changedChats)
    if (isOnline() && !waits) return false
    store.add(action.toPendingChange())
    return true
  }

  /**
   * Whether an edit of one of the chats [chatIds] still waits to be sent: until then, the phone
   * shows their members as the edit leaves them, not as the server has them.
   */
  private fun isChatEditWaiting(chatIds: List<String>): Boolean {
    val store = pendingChanges ?: return false
    return chatIds.any { store.isWaiting(CHAT_COLLECTION_PATH, it) }
  }

  /** Whether a message of [userId] to one of the chats [chatIds] still waits to be sent. */
  private fun isMessageOfWaiting(userId: String, chatIds: List<String>): Boolean {
    val store = pendingChanges ?: return false
    return chatIds.any { chatId -> store.waitingMessages(chatId).any { it.authorId == userId } }
  }

  /** Whether an action or an edit of the task [taskId] still waits to be sent. */
  private fun isTaskWaiting(taskId: String): Boolean {
    val store = pendingChanges ?: return false
    return store.isActionWaitingOn(taskId) || store.isWaiting(TASK_COLLECTION_PATH, taskId)
  }

  /**
   * Whether an edit or the creation of the event [eventId] still waits to be sent: until then, the
   * server does not have the event as the phone shows it.
   */
  private fun isEventChangeWaiting(eventId: String): Boolean {
    val store = pendingChanges ?: return false
    return store.isWaiting(EVENT_COLLECTION_PATH, eventId) ||
        store.isWaiting(EVENT_CREATIONS_COLLECTION, eventId)
  }

  /**
   * Checks that the event [eventId] can be written at once, for the writes that cannot wait in
   * [pendingChanges]: offline, [EventsRepository.editEvent] keeps an edit, which does not send the
   * members, the tasks or the chats, and online an edit or the creation of the event may still
   * wait, which the write must not overtake. Without a store, the event is always written at once.
   *
   * @throws IllegalStateException if the app is offline or an edit or the creation of the event
   *   still waits. Nothing is written then.
   */
  private fun checkEventCanBeWritten(eventId: String) {
    if (pendingChanges == null) return
    check(isOnline()) { "This change of the event needs the connection." }
    check(!isEventChangeWaiting(eventId)) { "A change of this event is still being sent." }
  }

  /** The ids of the tasks that [old] and [new], in the same order, tell apart. */
  private fun changedTaskIds(old: List<Task>, new: List<Task>): List<String> =
      old.zip(new).filter { (before, after) -> before != after }.map { it.first.taskId }

  /**
   * Checks that no change of the tasks [old] and [new] tell apart is still waiting to be sent: such
   * a task waits behind it, and an edit does not send its assignees, so they would not be written.
   *
   * @throws IllegalStateException if a change of one of them still waits. Nothing is written then.
   */
  private fun checkNoChangeWaits(old: List<Task>, new: List<Task>) {
    check(changedTaskIds(old, new).none { isTaskWaiting(it) }) {
      "A change of a task of this event is still being sent."
    }
  }

  /**
   * Runs every undo, even if some fail, without being canceled by the calling coroutine.
   *
   * @param undoProcess The undos to run, in the order they must run (the last write first).
   * @param cause The exception that made the operation fail.
   * @throws DataInconsistencyException If any undo failed. Its cause is [cause] and the undo
   *   failures are added as suppressed exceptions.
   */
  private suspend fun rollback(undoProcess: List<suspend () -> Unit>, cause: Exception) =
      withContext(NonCancellable) {
        val failures = undoProcess.mapNotNull { undo -> runCatching { undo() }.exceptionOrNull() }
        if (failures.isNotEmpty()) {
          throw DataInconsistencyException("Operation failed and could not be fully undone", cause)
              .apply { failures.forEach(::addSuppressed) }
        }
      }

  /**
   * Stores a new [Task], adds it to its [Event] and to the [User.tasksAssigned] of its owner and of
   * each of its assignees.
   *
   * This function does not check that the owner and the assignees are members of the [Event]: the
   * caller is responsible for it.
   *
   * Offline, it is kept and done again on reconnect (see [pendingChanges]).
   *
   * @param task The new [Task]. Its [Task.eventId] must be an existing [Event].
   * @throws NoSuchElementException If the event, the owner or an assignee does not exist.
   * @throws IllegalArgumentException If the task already exists or is already in the event, or if
   *   its owner or one of its assignees already lists it in [User.tasksAssigned].
   * @throws DataInconsistencyException If a write failed and could not be fully undone.
   */
  suspend fun addTask(task: Task) {
    // Get the necessary objects.
    val event = eventsRepository.getEvent(task.eventId)
    val userIds = (listOf(task.ownerId) + task.assignees.map { it.uid }).distinct()
    val users = usersRepository.getListUsers(userIds)

    // Compute the new versions that have to be stored.
    val newEvent = event.addTask(task)
    val newUsers = users.map { it.addAssignedTask(task.taskId) }

    val creation = TaskAction(TaskActionType.CREATE, task.taskId, task.ownerId, task.toStoredData())
    if (keptForLater(creation, task.eventId)) return

    // Store the changes.
    val undoProcess = ArrayDeque<suspend () -> Unit>()
    try {
      tasksRepository.addTask(task)
      undoProcess.addFirst { tasksRepository.deleteTask(task.taskId) }

      eventsRepository.editEvent(event.eventId, newEvent)
      undoProcess.addFirst { eventsRepository.editEvent(event.eventId, event) }

      editUsers(users, newUsers, undoProcess)
    } catch (e: Exception) {
      rollback(undoProcess, e)
      throw e
    }
  }

  /**
   * Deletes a [Task], removes it from its [Event] and from the [User.tasksAssigned] of its owner
   * and of each of its assignees. If the owner no longer lists the task (for example after
   * [quitTask] or [quitEvent]), their [User.tasksAssigned] is left unchanged.
   *
   * If the task has a voice note, it is removed first: the task is stored without it and its audio
   * file is deleted. If either fails, the other is undone and nothing else is deleted, so the task
   * keeps its voice note.
   *
   * A [Task] cannot be deleted offline: its audio file can only be deleted with a connection.
   *
   * @param taskId The identifier of the [Task] to delete.
   * @throws NoSuchElementException If the task, its event, its owner or an assignee does not exist.
   * @throws IllegalArgumentException If the event does not contain the task, or if an assignee who
   *   is not the owner does not list it in [User.tasksAssigned].
   * @throws IllegalStateException If the event cannot be written now (see
   *   [checkEventCanBeWritten]). Nothing is written then.
   * @throws java.io.IOException If the audio file of its voice note could not be deleted or the
   *   task could not be stored without it.
   * @throws DataInconsistencyException If a write failed and could not be fully undone.
   */
  suspend fun deleteTask(taskId: String) {
    checkOnline()

    // Get the necessary objects.
    val task = tasksRepository.getTask(taskId)
    val event = eventsRepository.getEvent(task.eventId)
    val userIds = task.assignees.map { it.uid }.distinct().filter { it != task.ownerId }
    val users = usersRepository.getListUsers(userIds)
    val ownerUserId = task.ownerId
    val ownerUser = usersRepository.getUser(ownerUserId)

    // Compute the new versions that have to be stored.
    val newEvent = event.removeTask(taskId)
    val newUsers = users.map { it.removeAssignedTask(taskId) }
    val newOwnerUser =
        if (ownerUser.tasksAssigned.contains(taskId)) {
          ownerUser.removeAssignedTask(taskId)
        } else {
          ownerUser
        }
    checkEventCanBeWritten(event.eventId)

    // Store the changes.
    checkNoVoiceNoteWaits(listOf(task))
    val unlinkedTask = removeVoiceNotes(listOf(task)).single()
    val undoProcess = ArrayDeque<suspend () -> Unit>()
    try {

      tasksRepository.deleteTask(taskId)
      undoProcess.addFirst { tasksRepository.addTask(unlinkedTask) }

      eventsRepository.editEvent(event.eventId, newEvent)
      undoProcess.addFirst { eventsRepository.editEvent(event.eventId, event) }

      editUsers(users, newUsers, undoProcess)

      usersRepository.editUser(ownerUserId, newOwnerUser)
      undoProcess.addFirst { usersRepository.editUser(ownerUserId, ownerUser) }
    } catch (e: Exception) {
      rollback(undoProcess, e)
      throw e
    }
  }

  /**
   * Removes the voice note of each of [tasks] that has one, one task after the other: the task is
   * stored without the voice note, then its audio file is deleted. Both must succeed: if the file
   * cannot be deleted, the task gets its voice note back and the failure is thrown.
   *
   * The task is unlinked first because the deletion of a file cannot be undone while a write can.
   * This runs before the tasks are deleted, because the storage rules read the task and its event
   * to check who may delete the file (see issue #302).
   *
   * Once a task is handled it stays handled: if a later step fails, its file is gone and it stays
   * without its voice note, so no task lists a voice note whose file is gone. Deleting a file that
   * is already gone is not an error, so deleting again is safe.
   *
   * @return The tasks as stored now, in the same order.
   * @throws java.io.IOException If a task cannot be stored, or if the storage cannot be reached or
   *   refuses a deletion.
   * @throws DataInconsistencyException If the voice note of a task could not be given back.
   */
  private suspend fun removeVoiceNotes(tasks: List<Task>): List<Task> = tasks.map { task ->
    val voiceNote = task.voiceNote ?: return@map task
    val unlinked = task.removeVoiceNote()
    // Not cancellable: a cancelled deletion may still reach the server, so giving the link back
    // then could point to a file that is gone.
    withContext(NonCancellable) {
      tasksRepository.editTask(task.taskId, unlinked)
      try {
        audioRepository.delete(voiceNote.audioUrl)
      } catch (e: Exception) {
        rollback(listOf { tasksRepository.editTask(task.taskId, task) }, e)
        throw e
      }
    }
    unlinked
  }

  /**
   * Refuses a deletion made offline: an audio file can only be deleted with a connection, and a
   * write kept for later would unlink it without deleting it.
   *
   * @throws java.io.IOException If the app is offline.
   */
  private fun checkOnline() {
    if (!isOnline()) throw IOException("Deleting needs a connection.")
  }

  /**
   * Checks that no change of a task of [tasks] with a voice note still waits to be sent: its voice
   * note would be unlinked later, while its audio file is deleted now.
   *
   * @throws IllegalStateException if one does. Nothing is written then.
   */
  private fun checkNoVoiceNoteWaits(tasks: List<Task>) {
    val withNote = tasks.filter { it.voiceNote != null }
    checkNoChangeWaits(withNote, withNote.map { it.removeVoiceNote() })
  }

  /**
   * Stores a new [Event] and adds it to the [User.joinedEvents] of each of its members.
   *
   * Offline, it is checked on the data the phone has, then kept in [pendingChanges]: the event, its
   * chats and its members are written on reconnect.
   *
   * @param event The new [Event]. It must not contain any task yet: tasks are added afterwards with
   *   [addTask].
   * @throws IllegalArgumentException If the event already contains tasks, if it already exists, or
   *   if a member has already joined it.
   * @throws NoSuchElementException If a member does not exist.
   * @throws DataInconsistencyException If a write failed and could not be fully undone.
   */
  suspend fun createEvent(event: Event) {
    require(event.tasks.isEmpty())

    // Get the necessary objects.
    val userIds = event.members.map { it.uid }
    val users = usersRepository.getListUsers(userIds)

    // Compute the new versions that have to be stored.
    val newUsers = users.map { it.addJoinedEvent(event.eventId) }

    val store = pendingChanges
    if (store != null && !isOnline()) {
      store.add(event.toCreation())
      return
    }

    // Store the changes.
    val undoProcess = ArrayDeque<suspend () -> Unit>()
    try {
      eventsRepository.addEvent(event)
      undoProcess.addFirst { eventsRepository.deleteEvent(event.eventId) }

      chatRepository?.let {
        for (chatId in event.chatIds) {
          it.addChat(Chat(chatId = chatId, eventId = event.eventId))
          undoProcess.addFirst { it.deleteChat(chatId) }
        }
      }

      editUsers(users, newUsers, undoProcess)
    } catch (e: Exception) {
      rollback(undoProcess, e)
      throw e
    }
  }

  /**
   * Deletes an [Event], all its [Task]s, its chats, the objects placed on its site and the areas of
   * the site, then removes the event from the [User.joinedEvents] of each member and its tasks from
   * their [User.tasksAssigned].
   *
   * Only the members are updated: a user assigned to one of the tasks without being a member of the
   * event keeps the deleted task in [User.tasksAssigned].
   *
   * The voice notes of the tasks are removed first, as in [deleteTask]. The audio files of the
   * chats are removed last, as in [deleteChat]. An [Event] cannot be deleted offline.
   *
   * @param eventId The identifier of the [Event] to delete.
   * @throws NoSuchElementException If the event does not exist.
   * @throws IllegalStateException If the event lists a task or a member that does not exist.
   * @throws IllegalArgumentException If a member does not list the event in [User.joinedEvents].
   * @throws java.io.IOException If the audio file of a voice note could not be deleted or its task
   *   could not be stored without it. The tasks handled before it stay without their voice note.
   * @throws DataInconsistencyException If a write failed and could not be fully undone.
   */
  suspend fun deleteEvent(eventId: String) {
    checkOnline()

    // Get the necessary objects.
    val event = eventsRepository.getEvent(eventId)
    val tasks = tasksRepository.getAllTasks(eventId)
    val userIds = event.members.map { it.uid }
    val users = usersRepository.getListUsers(userIds)
    val placedObjects = placedObjectsRepository?.getObjects(eventId).orEmpty()
    val areas = siteAreasRepository?.getAreas(eventId).orEmpty()

    // Compute the new versions that have to be stored.
    val newUsers = users.map {
      var newIt = it
      for (task in tasks) {
        if (newIt.tasksAssigned.contains(task.taskId)) {
          newIt = newIt.removeAssignedTask(task.taskId)
        }
      }
      newIt = newIt.removeJoinedEvent(eventId)
      newIt
    }

    // Store the changes.
    checkNoVoiceNoteWaits(tasks)
    val unlinkedTasks = removeVoiceNotes(tasks)
    val deletedChats = mutableListOf<Chat>()
    val undoProcess = ArrayDeque<suspend () -> Unit>()
    try {

      for (task in unlinkedTasks) {
        tasksRepository.deleteTask(task.taskId)
        undoProcess.addFirst { tasksRepository.addTask(task) }
      }

      chatRepository?.let {
        for (chatId in event.chatIds) {
          try {
            val chat = it.getChat(chatId)
            it.deleteChat(chatId)
            undoProcess.addFirst { it.addChat(chat) }
            deletedChats.add(chat)
          } catch (_: NoSuchElementException) {
            // Events stored before chatIds existed may have no linked chat.
          }
        }
      }

      placedObjectsRepository?.let {
        for (placedObject in placedObjects) {
          it.deleteObject(eventId, placedObject.objectId)
          undoProcess.addFirst { it.addObject(placedObject) }
        }
      }

      siteAreasRepository?.let {
        for (area in areas) {
          it.deleteArea(eventId, area.areaId)
          undoProcess.addFirst { it.addArea(area) }
        }
      }

      // Deleted after its tasks, chats, objects and areas: the Firestore rules read the role of
      // the member in the event to let them delete these.
      eventsRepository.deleteEvent(eventId)
      undoProcess.addFirst { eventsRepository.addEvent(event) }

      editUsers(users, newUsers, undoProcess)
    } catch (e: Exception) {
      rollback(undoProcess, e)
      throw e
    }
    deleteVoiceMessageFiles(deletedChats)
  }

  /**
   * Stores a new area of the site of an event. Two areas of one event never share a name, compared
   * by [SiteArea.nameKey]. The check is made here, where every writer of areas passes, on the areas
   * stored now: Firestore cannot query in a transaction, so two phones adding the same name at the
   * same moment can still both succeed.
   *
   * @param area The new area.
   * @throws IllegalStateException If no areas repository is configured.
   * @throws IllegalArgumentException If the event already has an area of that name or identifier.
   */
  suspend fun addArea(area: SiteArea) {
    val repository = checkNotNull(siteAreasRepository) { "No areas repository is configured." }
    checkAreaNameFree(repository.getAreas(area.eventId), area.name, areaId = area.areaId)
    repository.addArea(area)
  }

  /**
   * Gives an area a new name, which no other area of the event has, as for [addArea]. The area may
   * keep its own name with another case.
   *
   * @throws IllegalStateException If no areas repository is configured.
   * @throws IllegalArgumentException If another area of the event has that name, or if [name]
   *   breaks the rules of [SiteArea].
   * @throws NoSuchElementException If the event has no area [areaId].
   */
  suspend fun renameArea(eventId: String, areaId: String, name: String) {
    val repository = checkNotNull(siteAreasRepository) { "No areas repository is configured." }
    checkAreaNameFree(repository.getAreas(eventId), name, areaId = areaId)
    repository.renameArea(eventId, areaId, name)
  }

  /**
   * Deletes an area of an event and every object placed in it, so that no object is left in an area
   * that no longer exists. If a write fails, the objects already deleted are put back.
   *
   * @throws IllegalStateException If no areas repository is configured.
   * @throws NoSuchElementException If the event has no area [areaId]. Nothing is deleted then.
   * @throws DataInconsistencyException If a write failed and could not be fully undone.
   */
  suspend fun deleteArea(eventId: String, areaId: String) {
    val repository = checkNotNull(siteAreasRepository) { "No areas repository is configured." }
    if (repository.getAreas(eventId).none { it.areaId == areaId }) {
      throw NoSuchElementException("Area '$areaId' does not exist in event '$eventId'.")
    }
    val objects =
        placedObjectsRepository?.getObjects(eventId).orEmpty().filter { it.areaId == areaId }

    val undoProcess = ArrayDeque<suspend () -> Unit>()
    try {
      placedObjectsRepository?.let {
        for (placedObject in objects) {
          it.deleteObject(eventId, placedObject.objectId)
          undoProcess.addFirst { it.addObject(placedObject) }
        }
      }
      repository.deleteArea(eventId, areaId)
    } catch (e: Exception) {
      rollback(undoProcess, e)
      throw e
    }
  }

  /**
   * Checks that no area of [areas] but [areaId] has the name [name], compared by
   * [SiteArea.nameKey].
   *
   * @throws IllegalArgumentException If one has.
   */
  private fun checkAreaNameFree(areas: List<SiteArea>, name: String, areaId: String) {
    val key = areaNameKey(name)
    require(areas.none { it.areaId != areaId && it.nameKey == key }) {
      "The event already has an area named '$name'."
    }
  }

  /**
   * Stores a new [Chat] and adds its identifier to the owning [Event].
   *
   * Every chat member must belong to the event.
   *
   * @param chat The chat to create. Its event must already exist.
   * @throws IllegalStateException If no chat repository is configured, or if the event cannot be
   *   written now (see [checkEventCanBeWritten]).
   * @throws NoSuchElementException If the event does not exist.
   * @throws IllegalArgumentException If a member is not in the event or the chat ID is already
   *   linked.
   * @throws DataInconsistencyException If a write fails and cannot be undone.
   */
  suspend fun createChat(chat: Chat) {
    val repository =
        chatRepository ?: throw IllegalStateException("Chat repository is not configured.")
    val event = eventsRepository.getEvent(chat.eventId)
    require(chat.members.all { memberId -> event.members.any { it.uid == memberId } }) {
      "Every chat member must belong to its event."
    }
    val newEvent = event.addChatId(chat.chatId)
    checkEventCanBeWritten(event.eventId)

    val undoProcess = ArrayDeque<suspend () -> Unit>()
    try {
      repository.addChat(chat)
      undoProcess.addFirst { repository.deleteChat(chat.chatId) }

      eventsRepository.editEvent(event.eventId, newEvent)
      undoProcess.addFirst { eventsRepository.editEvent(event.eventId, event) }
    } catch (e: Exception) {
      rollback(undoProcess, e)
      throw e
    }
  }

  /**
   * Deletes a message of a chat. For a voice message, the message is deleted first, then its audio
   * file: if the file cannot be deleted, the message is put back and the failure is thrown. The
   * message goes first because the deletion of a file cannot be undone. A voice message cannot be
   * deleted offline.
   *
   * @param chatId The identifier of the chat.
   * @param messageId The identifier of the message to delete.
   * @throws IllegalStateException If no chat repository is configured.
   * @throws IllegalArgumentException If the message is not in the chat.
   * @throws NoSuchElementException If the chat does not exist.
   * @throws java.io.IOException If the app is offline or the audio file of the voice message could
   *   not be deleted.
   * @throws DataInconsistencyException If the message could not be put back.
   */
  suspend fun deleteMessage(chatId: String, messageId: String) {
    val repository =
        chatRepository ?: throw IllegalStateException("Chat repository is not configured.")

    val message = repository.getChat(chatId).messages.firstOrNull { it.messageId == messageId }
    val content = message?.content
    if (content is MessageContent.Voice) {
      checkOnline()
      removeVoiceMessage(repository, chatId, message, content)
    } else {
      repository.deleteMessage(chatId, messageId)
    }
  }

  /** Deletes the voice message [message], then its audio file, or neither (see [deleteMessage]). */
  private suspend fun removeVoiceMessage(
      repository: ChatRepository,
      chatId: String,
      message: ChatMessage,
      content: MessageContent.Voice,
  ) =
      // Not cancellable, as in [removeVoiceNotes].
      withContext(NonCancellable) {
        repository.deleteMessage(chatId, message.messageId)
        try {
          audioRepository.delete(content.voiceNote.audioUrl)
        } catch (e: Exception) {
          rollback(listOf { repository.addMessage(chatId, message) }, e)
          throw e
        }
      }

  /**
   * Deletes the audio files of the voice messages of [chats], once the chats are deleted. A file
   * that cannot be deleted is left in the storage and does not fail the operation: the chats are
   * already gone, so nothing links to it.
   */
  private suspend fun deleteVoiceMessageFiles(chats: List<Chat>) =
      withContext(NonCancellable) {
        chats
            .flatMap { it.messages }
            .mapNotNull { (it.content as? MessageContent.Voice)?.voiceNote?.audioUrl }
            .forEach { url ->
              try {
                audioRepository.delete(url)
              } catch (e: Exception) {
                // Neither the URL nor the error is logged: a download URL carries an access token.
                Log.w(
                    "DataRepository",
                    "Could not delete the audio of a deleted chat (${e.javaClass.simpleName})",
                )
              }
            }
      }

  /**
   * Deletes a chat and removes its identifier from the event that owns it.
   *
   * The audio files of its voice messages are deleted once the chat is: no message is lost if the
   * deletion fails, and a file that cannot be deleted is left in the storage. A chat cannot be
   * deleted offline.
   *
   * @param chatId The identifier of the chat to delete.
   * @throws IllegalStateException If no chat repository is configured, or if the event cannot be
   *   written now (see [checkEventCanBeWritten]).
   * @throws NoSuchElementException If the chat or its event does not exist.
   * @throws java.io.IOException If the app is offline.
   * @throws DataInconsistencyException If a write failed and could not be fully undone.
   */
  suspend fun deleteChat(chatId: String) {
    checkOnline()
    val repository =
        chatRepository ?: throw IllegalStateException("Chat repository is not configured.")

    val chat = repository.getChat(chatId)
    val event = eventsRepository.getEvent(chat.eventId)
    val newEvent = event.removeChatId(chatId)
    checkEventCanBeWritten(event.eventId)

    val undoProcess = ArrayDeque<suspend () -> Unit>()
    try {
      repository.deleteChat(chatId)
      undoProcess.addFirst { repository.addChat(chat) }

      eventsRepository.editEvent(event.eventId, newEvent)
      undoProcess.addFirst { eventsRepository.editEvent(event.eventId, event) }
    } catch (e: Exception) {
      rollback(undoProcess, e)
      throw e
    }
    deleteVoiceMessageFiles(listOf(chat))
  }

  /**
   * Adds a [User] to the members of an [Event] and the event to the user's [User.joinedEvents].
   *
   * @param eventId The identifier of the [Event] to join.
   * @param userId The [User.uid] of the user joining it.
   * @throws NoSuchElementException If the event or the user does not exist.
   * @throws IllegalArgumentException If the user is already a member of the event.
   * @throws IllegalStateException If the event cannot be written now (see
   *   [checkEventCanBeWritten]). Nothing is written then.
   * @throws DataInconsistencyException If a write failed and could not be fully undone.
   */
  suspend fun joinEvent(eventId: String, userId: String) {

    // Get the necessary objects.
    val event = eventsRepository.getEvent(eventId)
    val user = usersRepository.getUser(userId)

    // Compute the new versions that have to be stored.
    val newUser = user.addJoinedEvent(eventId)
    val newEvent = event.addMember(newUser)
    checkEventCanBeWritten(eventId)

    // Store the changes.
    val undoProcess = ArrayDeque<suspend () -> Unit>()
    try {

      eventsRepository.editEvent(eventId, newEvent)
      undoProcess.addFirst { eventsRepository.editEvent(eventId, event) }

      usersRepository.editUser(userId, newUser)
      undoProcess.addFirst { usersRepository.editUser(userId, user) }
    } catch (e: Exception) {
      rollback(undoProcess, e)
      throw e
    }
  }

  /**
   * Removes a [User] from the members of an [Event], its [Chat]s and the assignees of each of its
   * [Task]s, then removes the event from the user's [User.joinedEvents] and its tasks from
   * [User.tasksAssigned].
   *
   * The user stays the owner of the tasks they created: [Task.ownerId] is not changed, but these
   * tasks are still removed from their [User.tasksAssigned].
   *
   * The [Event.tasks] of the stored event are replaced by the tasks stored in [tasksRepository].
   *
   * @param eventId The identifier of the [Event] to quit.
   * @param userId The [User.uid] of the user quitting it.
   * @throws NoSuchElementException If the event or the user does not exist.
   * @throws IllegalArgumentException If the user is not a member of the event or is its owner.
   * @throws IllegalStateException If a change of a task the user is assigned to, an edit of a chat
   *   of the event or a message of the user to one of its chats is still waiting to be sent, or if
   *   the event cannot be written now (see [checkEventCanBeWritten]). Nothing is written then.
   * @throws DataInconsistencyException If a write failed and could not be fully undone.
   */
  suspend fun quitEvent(eventId: String, userId: String) {
    val event = eventsRepository.getEvent(eventId)
    // Read first, so that a user who does not exist is told apart from one who is not a member.
    val user = usersRepository.getUser(userId)
    leaveEvent(event, userId, kick = null, user)
  }

  /**
   * Removes [userId] from [event], as [quitEvent] and [kickMember] describe. [kick] is null when
   * they quit. Unless given, [user] is read only once the kick is known to be written now.
   */
  private suspend fun leaveEvent(
      event: Event,
      userId: String,
      kick: MemberAction?,
      user: User? = null,
  ) {
    val eventId = event.eventId

    // Get the tasks and compute their new versions, which checks the member before any write.
    val tasks = tasksRepository.getAllTasks(eventId)
    val newTasks = tasks.map {
      if (it.assignees.map { it2 -> it2.uid }.contains(userId)) {
        it.removeAssignee(userId)
      } else {
        it
      }
    }
    val newEvent = event.copy(tasks = newTasks).removeMember(userId)
    // The member leaves every chat of the event they are in: a chat edit still waiting would show
    // members the server does not have yet.
    if (kick == null) {
      checkNoChangeWaits(tasks, newTasks)
      checkEventCanBeWritten(eventId)
      check(!isChatEditWaiting(event.chatIds)) {
        "A change of a chat of this event is still being sent."
      }
      // Sent after the member left, these messages would be refused.
      check(!isMessageOfWaiting(userId, event.chatIds)) {
        "A message to a chat of this event is still being sent."
      }
    } else if (keptForLater(kick, changedTaskIds(tasks, newTasks), event.chatIds)) return

    // Read the rest only now, since the phone may not have it offline.
    val leaving = user ?: usersRepository.getUser(userId)
    val chats = chatRepository?.getChatsForEvent(eventId)?.filter { userId in it.members }.orEmpty()
    var newUser = leaving.removeJoinedEvent(eventId)
    for (task in tasks) {
      if (newUser.tasksAssigned.contains(task.taskId)) {
        newUser = newUser.removeAssignedTask(task.taskId)
      }
    }

    // Store the changes.
    val undoProcess = ArrayDeque<suspend () -> Unit>()
    try {

      eventsRepository.editEvent(eventId, newEvent)
      undoProcess.addFirst { eventsRepository.editEvent(eventId, event) }

      editTasksAndUser(tasks, newTasks, leaving, newUser, undoProcess)

      chatRepository?.let { repository ->
        for (chat in chats) {
          repository.removeMember(chat.chatId, userId)
          undoProcess.addFirst { repository.addMember(chat.chatId, userId) }
        }
      }
    } catch (e: Exception) {
      rollback(undoProcess, e)
      throw e
    }
  }

  /**
   * Kicks a member out of an [Event], with exactly the same cleanup as [quitEvent]: the member is
   * removed from the members, the roles and the assignees of each [Task] of the event, and the
   * event and its tasks are removed from their [User].
   *
   * Before any write, it checks with [Event.canKick] that [actorId] is allowed to kick [userId]:
   * their [com.android.festivar.model.event.role.Role] must have the permission to kick and be
   * strictly above the one of [userId]. The Firestore rules check it again on the server.
   *
   * Offline, or behind a waiting action on the event or change of the tasks of [userId] or edit of
   * a chat of the event, the kick is kept in [pendingChanges] once checked on the data the phone
   * has (see [MemberAction]).
   *
   * @param eventId The identifier of the [Event].
   * @param actorId The [User.uid] of the member who kicks.
   * @param userId The [User.uid] of the member who is kicked.
   * @throws NoSuchElementException If the event or the user does not exist.
   * @throws IllegalArgumentException If [actorId] or [userId] is not a member of the event, or if
   *   [actorId] is not allowed to kick [userId]. Nothing is written then.
   * @throws DataInconsistencyException If a write failed and could not be fully undone.
   */
  suspend fun kickMember(eventId: String, actorId: String, userId: String) {
    val event = eventsRepository.getEvent(eventId)
    require(event.canKick(actorId, userId)) { "This member cannot kick this user." }
    leaveEvent(event, userId, MemberAction(MemberActionType.KICK, eventId, actorId, userId))
  }

  /**
   * Gives [newRole] to the member [userId] of an [Event].
   *
   * If [newRole] cannot hold tasks ([Role.canHoldTasks]), the member is also removed from the
   * assignees of every [Task] of the event, in [tasksRepository] and in [Event.tasks], and the
   * tasks they were assigned to are removed from their [User.tasksAssigned]. The tasks they own
   * without being assigned stay listed, and [Task.ownerId] is never changed. Otherwise only
   * [Event.roles] is written.
   *
   * The [Event.tasks] of the stored event are replaced by the tasks stored in [tasksRepository].
   *
   * Offline, or behind a waiting action on the event or change of the tasks it writes, the change
   * is kept in [pendingChanges] once checked on the data the phone has (see [MemberAction]).
   *
   * @param eventId The identifier of the [Event].
   * @param actorId The [User.uid] of the member who changes the role.
   * @param userId The [User.uid] of the member whose role is changed.
   * @param newRole The [Role] that [userId] gets.
   * @throws NoSuchElementException If the event or the user does not exist.
   * @throws IllegalArgumentException If [actorId] or [userId] is not a member of the event, or if
   *   [actorId] is not allowed to give [newRole] to [userId]. Nothing is written then.
   * @throws DataInconsistencyException If a write failed and could not be fully undone.
   */
  suspend fun changeRole(eventId: String, actorId: String, userId: String, newRole: Role) {

    // Get the event and check the permission before any write.
    val event = eventsRepository.getEvent(eventId)
    val eventWithRole = event.setRole(actorId, userId, newRole)
    val action = MemberAction(MemberActionType.CHANGE_ROLE, eventId, actorId, userId, newRole)

    if (newRole.canHoldTasks) {
      if (keptForLater(action, emptyList())) return
      eventsRepository.editEvent(eventId, eventWithRole)
      return
    }

    // Compute the new versions of the tasks that have to be stored.
    val tasks = tasksRepository.getAllTasks(eventId)
    val newTasks = tasks.map { task ->
      if (task.assignees.any { it.uid == userId }) task.removeAssignee(userId) else task
    }
    if (keptForLater(action, changedTaskIds(tasks, newTasks))) return

    // Read the user only now, since the phone may not have it offline.
    val user = usersRepository.getUser(userId)
    val newEvent = eventWithRole.copy(tasks = newTasks)
    var newUser = user
    for ((old, new) in tasks.zip(newTasks)) {
      if (old != new && newUser.tasksAssigned.contains(old.taskId)) {
        newUser = newUser.removeAssignedTask(old.taskId)
      }
    }

    // Store the changes.
    val undoProcess = ArrayDeque<suspend () -> Unit>()
    try {

      eventsRepository.editEvent(eventId, newEvent)
      undoProcess.addFirst { eventsRepository.editEvent(eventId, event) }

      editTasksAndUser(tasks, newTasks, user, newUser, undoProcess)
    } catch (e: Exception) {
      rollback(undoProcess, e)
      throw e
    }
  }

  /**
   * Adds a [User] to the assignees of a [Task], in the task and in its [Event], and the task to the
   * user's [User.tasksAssigned]. If the user already lists the task (for example its owner), their
   * [User.tasksAssigned] is left unchanged.
   *
   * This function does not check that the user is a member of the [Event] the [Task] belongs to:
   * the caller is responsible for it.
   *
   * Offline, it is kept and done again on reconnect (see [pendingChanges]).
   *
   * @param taskId The identifier of the [Task] to join.
   * @param userId The [User.uid] of the user joining it.
   * @throws NoSuchElementException If the task, its event or the user does not exist.
   * @throws IllegalStateException If the task is completed or already full.
   * @throws IllegalArgumentException If the user is already assigned to the task.
   * @throws DataInconsistencyException If a write failed and could not be fully undone.
   */
  suspend fun joinTask(taskId: String, userId: String) {

    // Get the necessary objects.
    val task = tasksRepository.getTask(taskId)
    val user = usersRepository.getUser(userId)
    val event = eventsRepository.getEvent(task.eventId)

    // Compute the new versions that have to be stored.
    val newTask = task.addAssignee(user)
    val newUser =
        if (!user.tasksAssigned.contains(task.taskId)) {
          user.addAssignedTask(taskId)
        } else {
          user
        }

    val newEvent = event.copy(tasks = event.tasks.map { if (it.taskId == taskId) newTask else it })

    if (keptForLater(TaskAction(TaskActionType.TAKE, taskId, userId), task.eventId)) return

    // Store the changes.
    changeAssignment(event, newEvent, task, newTask, user, newUser)
  }

  /**
   * Removes a [User] from the assignees of a [Task], in the task and in its [Event], and the task
   * from the user's [User.tasksAssigned], even if the user is its owner.
   *
   * Offline, it is kept and done again on reconnect (see [pendingChanges]).
   *
   * @param taskId The identifier of the [Task] to quit.
   * @param userId The [User.uid] of the user quitting it.
   * @throws NoSuchElementException If the task, its event or the user does not exist.
   * @throws IllegalArgumentException If the user is not assigned to the task or does not list it in
   *   [User.tasksAssigned].
   * @throws DataInconsistencyException If a write failed and could not be fully undone.
   */
  suspend fun quitTask(taskId: String, userId: String) {

    // Get the necessary objects.
    val task = tasksRepository.getTask(taskId)
    val user = usersRepository.getUser(userId)
    val event = eventsRepository.getEvent(task.eventId)

    // Compute the new versions that have to be stored.
    val newTask = task.removeAssignee(userId)
    val newUser = user.removeAssignedTask(taskId)
    val newEvent = event.copy(tasks = event.tasks.map { if (it.taskId == taskId) newTask else it })

    if (keptForLater(TaskAction(TaskActionType.GIVE_BACK, taskId, userId), task.eventId)) return

    // Store the changes.
    changeAssignment(event, newEvent, task, newTask, user, newUser)
  }

  /**
   * Marks a [Task] done on its latest stored version, so that only [Task.completed] changes and
   * what others changed in the meantime is kept. A task already done is not written again. Offline,
   * it is kept and done again on reconnect (see [pendingChanges]).
   *
   * This function does not check that the user may mark the task done: the caller is responsible
   * for it.
   *
   * @param taskId The identifier of the [Task] to mark done.
   * @param userId The [User.uid] of the user marking it done.
   * @throws NoSuchElementException If the task does not exist.
   */
  suspend fun markTaskDone(taskId: String, userId: String) {
    val task = tasksRepository.getTask(taskId)
    // Only the task is written, so a change of its event does not hold it back.
    if (keptForLater(TaskAction(TaskActionType.MARK_DONE, taskId, userId), eventId = null)) return
    if (!task.completed) tasksRepository.editTask(taskId, task.complete())
  }

  /**
   * Stores the new versions of an [Event], one of its [Task]s and a [User] after the user joined or
   * quit the task. If a write fails, the writes already done are undone, then the original
   * exception is rethrown.
   *
   * @param event The current version of the event, read before any write.
   * @param newEvent The new version of the event, with [newTask] in place of [task].
   * @param task The current version of the task, read before any write.
   * @param newTask The new version of the task.
   * @param user The current version of the user, read before any write.
   * @param newUser The new version of the user.
   * @throws DataInconsistencyException If a write failed and could not be fully undone.
   */
  private suspend fun changeAssignment(
      event: Event,
      newEvent: Event,
      task: Task,
      newTask: Task,
      user: User,
      newUser: User,
  ) {
    val undoProcess = ArrayDeque<suspend () -> Unit>()
    try {
      eventsRepository.editEvent(event.eventId, newEvent)
      undoProcess.addFirst { eventsRepository.editEvent(event.eventId, event) }

      tasksRepository.editTask(task.taskId, newTask)
      undoProcess.addFirst { tasksRepository.editTask(task.taskId, task) }

      usersRepository.editUser(user.uid, newUser)
      undoProcess.addFirst { usersRepository.editUser(user.uid, user) }
    } catch (e: Exception) {
      rollback(undoProcess, e)
      throw e
    }
  }

  /**
   * Stores the new version of each [Task] that changed, then the new version of a [User], and
   * remembers how to undo each write, in the same way as the other writes of an operation.
   *
   * @param tasks The current versions of the tasks, read before any write.
   * @param newTasks The new versions of the tasks, in the same order as [tasks]. A task equal to
   *   its current version is not written.
   * @param user The current version of the user, read before any write.
   * @param newUser The new version of the user.
   * @param undoProcess The undos of the operation, to which the undo of each write is added.
   */
  private suspend fun editTasksAndUser(
      tasks: List<Task>,
      newTasks: List<Task>,
      user: User,
      newUser: User,
      undoProcess: ArrayDeque<suspend () -> Unit>,
  ) {
    for ((old, new) in tasks.zip(newTasks)) {
      if (old != new) {
        tasksRepository.editTask(new.taskId, new)
        undoProcess.addFirst { tasksRepository.editTask(old.taskId, old) }
      }
    }

    usersRepository.editUser(user.uid, newUser)
    undoProcess.addFirst { usersRepository.editUser(user.uid, user) }
  }

  /**
   * Stores the new version of each [User] and remembers how to undo each write, in the same way as
   * the other writes of an operation.
   *
   * @param users The current versions of the users, read before any write.
   * @param newUsers The new versions to store, in the same order as [users].
   * @param undoProcess The undos of the operation, to which the undo of each user write is added.
   */
  private suspend fun editUsers(
      users: List<User>,
      newUsers: List<User>,
      undoProcess: ArrayDeque<suspend () -> Unit>,
  ) {
    for ((old, new) in users.zip(newUsers)) {
      usersRepository.editUser(new.uid, new)
      undoProcess.addFirst { usersRepository.editUser(old.uid, old) }
    }
  }
}

/**
 * Thrown when an operation spanning several repositories failed midway, leaving the stored data
 * inconsistent (for example an event lists a member whose user does not list the event).
 */
class DataInconsistencyException(message: String, cause: Throwable? = null) :
    IllegalStateException(message, cause)
