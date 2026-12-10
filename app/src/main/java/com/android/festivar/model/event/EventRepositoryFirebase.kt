// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Gemini
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.model.event

import android.util.Log
import com.android.festivar.model.connectivity.ConnectivityRepositoryProvider
import com.android.festivar.model.event.announcement.Announcement
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.firestore.NotCachedException
import com.android.festivar.model.firestore.getOrThrowIfNotCached
import com.android.festivar.model.map.readStoredLocation
import com.android.festivar.model.offline.PendingChange
import com.android.festivar.model.offline.PendingChangeKind
import com.android.festivar.model.offline.PendingChangesStore
import com.android.festivar.model.offline.PendingChangesStoreProvider
import com.android.festivar.model.task.TaskRepositoryFirebase
import com.android.festivar.model.user.UsersRepositoryFirebase
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import java.time.ZonedDateTime
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

const val EVENT_COLLECTION_PATH = "events"
private const val TAG = "EventRepositoryFirebase"
private const val ANNOUNCEMENTS_FIELD = "announcements"
private const val ROLES_FIELD = "roles"
private const val LOCATION_FIELD = "location"

/**
 * The fields of an event that only actions change: joining, leaving, kicking, roles, tasks, chats
 * and announcements. An edit neither sends nor compares them, so that it does not undo an action
 * written since, and is not refused because of one. The old `chatId` of the events stored before
 * `chatIds` is left the same way: nothing writes it anymore, so an edit kept after another one is
 * sent, which no longer holds it, is not refused because of it.
 */
val EVENT_ACTION_FIELDS =
    setOf("members", ROLES_FIELD, "tasks", "chatIds", "chatId", ANNOUNCEMENTS_FIELD)

/**
 * The [EventsRepository] stored in Firestore. An event is read with the edit still waiting for it
 * in [pendingChanges], and offline its tasks and members are read with the actions still waiting
 * too (see [withMemberActions]). Offline, an edit is kept there until it is sent.
 *
 * @param pendingChanges where the actions made offline wait; the store of the app by default.
 * @param isOnline tells whether the app is online; the connectivity of the app by default.
 */
class EventRepositoryFirebase(
    private val db: FirebaseFirestore,
    private val pendingChanges: () -> PendingChangesStore = { PendingChangesStoreProvider.store },
    private val isOnline: () -> Boolean = {
      ConnectivityRepositoryProvider.repository.isOnline.value
    },
) : EventsRepository {

  private val eventCollection
    get() = db.collection(EVENT_COLLECTION_PATH)

  private val taskRepository by lazy { TaskRepositoryFirebase(db, pendingChanges, isOnline) }
  private val userRepo by lazy { UsersRepositoryFirebase(db, pendingChanges, isOnline) }

  override fun getNewUid(): String {
    return UUID.randomUUID().toString()
  }

  override suspend fun getEvent(eventId: String): Event {
    waitingCreations()[eventId]?.let {
      return readWithWaitingEdit(eventId, it)
    }
    val document = eventCollection.document(eventId).getOrThrowIfNotCached()
    if (!document.exists()) {
      throw NoSuchElementException("Event '$eventId' does not exist.")
    }
    return documentToEvent(document)
  }

  override suspend fun getEventsForUser(userId: String): List<Event> {
    val created =
        waitingCreations().filterValues { userId in (it["members"] as? List<*>).orEmpty() }
    // Only the query: a member or a task of one event that is not cached fails the whole list, as
    // when no event was created offline, instead of hiding all the stored events.
    val documents =
        try {
          eventCollection.whereArrayContains("members", userId).getOrThrowIfNotCached().documents
        } catch (e: NotCachedException) {
          // Offline, a user whose only events were created offline has none in the cache.
          if (created.isEmpty()) throw e else emptyList()
        }
    val stored = documents.mapNotNull { readOrSkip(it.id) { documentToEvent(it) } }
    // A creation just written may still wait: its event is then shown once, as stored.
    val storedIds = stored.map { it.eventId }.toSet()
    val notStoredYet = created.filterKeys { it !in storedIds }
    return stored +
        notStoredYet.mapNotNull { (id, fields) ->
          readOrSkip(id) { readWithWaitingEdit(id, fields) }
        }
  }

  /**
   * The event [id] given by [read], or null if it cannot be read: a malformed or damaged event
   * yields no event instead of emptying the list. A cancellation and a failure of the storage
   * itself, offline included, are rethrown: they are not about this one event.
   */
  private suspend fun readOrSkip(id: String, read: suspend () -> Event): Event? =
      try {
        read()
      } catch (e: Exception) {
        if (
            e is CancellationException || e is FirebaseFirestoreException || e is NotCachedException
        )
            throw e
        Log.w(TAG, "Skipping event $id that could not be read", e)
        null
      }

  /**
   * The stored fields of the events created offline and still waiting, by event, in the order they
   * were made. A creation is read like a stored event, so that its waiting edit and, offline, the
   * actions on its members are shown too.
   */
  private fun waitingCreations(): Map<String, Map<String, Any?>> =
      pendingChanges()
          .changes
          .value
          .filter { it.collection == EVENT_CREATIONS_COLLECTION }
          .associate { it.documentId to it.data }

  /**
   * Firestore stores the code on each document, so a change to [joinCodeOf] or [JOIN_CODE_LENGTH]
   * makes every stored code stale and needs a backfill of the existing events.
   */
  override suspend fun getEventsByJoinCode(code: String): List<Event> {
    // A malformed document yields no event instead of failing the whole lookup. Cancellation is
    // rethrown, so a lookup canceled while it reads members or tasks never returns a partial list.
    return eventCollection.whereEqualTo("joinCode", code).get().await().documents.mapNotNull {
      try {
        documentToEvent(it)
      } catch (e: Exception) {
        if (e is CancellationException) throw e
        Log.w(TAG, "Skipping event ${it.id} that could not be read", e)
        null
      }
    }
  }

  override suspend fun addEvent(event: Event) {
    val document = eventCollection.document(event.eventId)
    db.runTransaction { transaction ->
          require(!transaction.get(document).exists()) {
            "An Event with eventId '${event.eventId}' already exists."
          }
          transaction.set(document, event.toStoredData())
        }
        .await()
  }

  override suspend fun editEvent(eventId: String, newValue: Event) {
    require(eventId == newValue.eventId) { "The edited Event must keep its existing eventId" }
    // While an edit or the creation of the event waits, the edit waits behind it, so that they are
    // sent in order: an event created offline does not exist on the server yet.
    if (
        !isOnline() ||
            pendingChanges().isWaiting(EVENT_COLLECTION_PATH, eventId) ||
            eventId in waitingCreations()
    ) {
      keepEdit(eventId, newValue)
      return
    }
    val document = eventCollection.document(eventId)
    db.runTransaction { transaction ->
          if (!transaction.get(document).exists()) {
            throw NoSuchElementException("Event '$eventId' does not exist.")
          }
          transaction.update(document, newValue.toStoredData())
        }
        .await()
  }

  /**
   * Keeps the edit of event [eventId] until it is sent, with the event as the phone has it, so that
   * it is sent only if no one changed the event since. An event created offline is compared with
   * the event as it is created. The [EVENT_ACTION_FIELDS] are not kept: they change only through
   * the actions, which a caller must keep or refuse themselves. Returns once it is kept, without
   * the server.
   *
   * @throws NoSuchElementException if the event does not exist.
   * @throws com.android.festivar.model.firestore.NotCachedException if the app is offline and the
   *   event was never loaded.
   */
  private suspend fun keepEdit(eventId: String, newValue: Event) {
    val base =
        waitingCreations()[eventId]
            ?: eventCollection.document(eventId).getOrThrowIfNotCached().let { stored ->
              if (!stored.exists()) throw NoSuchElementException("Event '$eventId' does not exist.")
              stored.data
            }
    pendingChanges()
        .add(
            PendingChange(
                id = UUID.randomUUID().toString(),
                collection = EVENT_COLLECTION_PATH,
                documentId = eventId,
                kind = PendingChangeKind.EDIT,
                data = newValue.toStoredData() - EVENT_ACTION_FIELDS,
                // Not used when an edit of the event already waits: the store keeps the base of
                // that one, the event as the phone had it before the first edit.
                baseData = base,
            )
        )
  }

  override suspend fun deleteEvent(eventId: String) {
    val document = eventCollection.document(eventId)
    db.runTransaction { transaction ->
          if (!transaction.get(document).exists()) {
            throw NoSuchElementException("Event '$eventId' does not exist.")
          }
          transaction.delete(document)
        }
        .await()
  }

  override suspend fun addAnnouncement(eventId: String, announcement: Announcement) {
    updateAnnouncements(eventId) { it.withAnnouncement(announcement) }
  }

  override suspend fun editAnnouncement(eventId: String, announcement: Announcement) {
    updateAnnouncements(eventId) { it.withEditedAnnouncement(announcement) }
  }

  override suspend fun setAnnouncementPinned(
      eventId: String,
      announcementId: String,
      pinned: Boolean,
  ): Announcement {
    val document = eventCollection.document(eventId)
    return db.runTransaction { transaction ->
          val snapshot = transaction.get(document)
          if (!snapshot.exists()) {
            throw NoSuchElementException("Event '$eventId' does not exist.")
          }
          val announcements = readAnnouncements(eventId, snapshot.get(ANNOUNCEMENTS_FIELD))
          val current =
              announcements.announcementOrNull(announcementId)
                  ?: throw IllegalArgumentException("This announcement is not in the event.")
          val updated = current.copy(pinned = pinned)
          transaction.update(
              document,
              ANNOUNCEMENTS_FIELD,
              announcements.withEditedAnnouncement(updated).map { it.toMap() },
          )
          updated
        }
        .await()
  }

  override suspend fun deleteAnnouncement(eventId: String, announcementId: String) {
    updateAnnouncements(eventId) { it.withoutAnnouncement(announcementId) }
  }

  /** In one transaction, so that two concurrent changes cannot overwrite each other. */
  private suspend fun updateAnnouncements(
      eventId: String,
      change: (List<Announcement>) -> List<Announcement>,
  ) {
    val document = eventCollection.document(eventId)
    db.runTransaction { transaction ->
          val snapshot = transaction.get(document)
          if (!snapshot.exists()) {
            throw NoSuchElementException("Event '$eventId' does not exist.")
          }
          val announcements = change(readAnnouncements(eventId, snapshot.get(ANNOUNCEMENTS_FIELD)))
          transaction.update(document, ANNOUNCEMENTS_FIELD, announcements.map { it.toMap() })
        }
        .await()
  }

  /**
   * An event saved before announcements were stored has none. Any other non-list value is refused,
   * so that a transaction never overwrites data it could not read.
   *
   * @param eventId The stored event.
   * @param stored The value of its announcements field.
   */
  private fun readAnnouncements(eventId: String, stored: Any?): List<Announcement> {
    val invalid = "Invalid announcement data for event $eventId"
    if (stored == null) return emptyList()
    val list = stored as? List<*> ?: throw IllegalArgumentException("$invalid.")
    return list.map { value ->
      val map = value as? Map<*, *> ?: throw IllegalArgumentException("$invalid.")
      try {
        Announcement.fromMap(map)
      } catch (e: IllegalArgumentException) {
        throw IllegalArgumentException("$invalid: ${e.message}", e)
      }
    }
  }

  /**
   * Reads the roles exactly as they are stored. An absent or null field reads as no role at all,
   * while any other invalid value is refused, so that an event is never read with made-up roles.
   *
   * @param eventId The stored event.
   * @param stored The value of its roles field.
   * @return The stored roles, by user id.
   * @throws IllegalArgumentException If the stored roles are not a map from a user id to the name
   *   of a [Role].
   */
  private fun readRoles(eventId: String, stored: Any?): Map<String, Role> {
    if (stored == null) return emptyMap()
    val invalid = "Invalid role data for event $eventId"
    val map = stored as? Map<*, *> ?: throw IllegalArgumentException("$invalid.")
    return map.entries.associate { (userId, role) ->
      require(userId is String && role is String) { "$invalid: $userId=$role." }
      val storedRole =
          Role.entries.firstOrNull { it.name == role }
              ?: throw IllegalArgumentException("$invalid: unknown role '$role'.")
      userId to storedRole
    }
  }

  /**
   * TEMPORARY, while the database still holds events written before roles existed or by an older
   * version of the app, which changed `members` without `roles`. Repairs the stored roles so that
   * they match the members again, instead of making the event unreadable:
   * - the owner always gets the [Role.OWNER];
   * - a member without a role, or with the [Role.OWNER] without being the owner, gets the
   *   [DEFAULT_ROLE];
   * - the role of a user who is not a member anymore is dropped.
   *
   * To remove it once the database is cleared: delete this function and read the roles with
   * `readRoles(id, data[ROLES_FIELD])` alone in [dataToEvent]. A stored event whose roles do not
   * match its members is then refused by [Event].
   *
   * @param stored The roles as stored, from [readRoles].
   * @param ownerId The [Event.ownerId] of the stored event.
   * @param memberIds The [com.android.festivar.model.user.User.uid] of every member of the event.
   * @return One role for each member, with the [Role.OWNER] for the owner alone.
   */
  private fun repairRoles(
      stored: Map<String, Role>,
      ownerId: String,
      memberIds: List<String>,
  ): Map<String, Role> {
    return memberIds.associateWith { userId ->
      if (userId == ownerId) Role.OWNER
      else stored[userId]?.takeIf { it != Role.OWNER } ?: DEFAULT_ROLE
    }
  }

  /**
   * Reads a task or a member the event [eventId] lists. One that no longer exists makes the event
   * unreadable, so it is rethrown as an [IllegalStateException]: a [NoSuchElementException] means
   * the event itself does not exist, and a caller that leaves a deleted event must not leave one
   * that is only damaged.
   */
  private suspend fun <T> readStored(eventId: String, what: String, read: suspend () -> T): T =
      try {
        read()
      } catch (e: NoSuchElementException) {
        throw IllegalStateException("Event '$eventId' lists a $what that does not exist.", e)
      }

  private suspend fun documentToEvent(document: DocumentSnapshot): Event {
    // A document that does not exist has no data.
    val data = checkNotNull(document.data) { "Event '${document.id}' does not exist." }
    return readWithWaitingEdit(document.id, data)
  }

  /**
   * Event [id] stored with [stored], as the edit still waiting for it leaves it, and offline the
   * actions on its members too: so that a change made offline is shown at once, before it is sent.
   * The [EVENT_ACTION_FIELDS] are not taken from the edit, which does not send them. The other
   * stored fields stay, as the old `chatId` an edit does not write.
   */
  private suspend fun readWithWaitingEdit(id: String, stored: Map<String, Any?>): Event {
    val store = pendingChanges()
    val edit =
        store.changes.value.firstOrNull {
          it.collection == EVENT_COLLECTION_PATH && it.documentId == id
        }
    val data = if (edit == null) stored else stored + (edit.data - EVENT_ACTION_FIELDS)
    val event = dataToEvent(id, data)
    return if (isOnline()) event else event.withMemberActions(store.waitingMemberActions())
  }

  /**
   * Event [id] rebuilt from its stored [fields], as they are kept with the creation of an event
   * made offline, without the changes still waiting.
   */
  internal suspend fun readStoredEvent(id: String, fields: Map<String, Any?>): Event =
      dataToEvent(id, fields)

  /** The event [id] stored with [data], with its tasks and members read from their repositories. */
  private suspend fun dataToEvent(id: String, data: Map<String, Any?>): Event {
    val ownerId =
        data["ownerId"] as? String ?: throw IllegalArgumentException("Event '$id' has no owner")
    val tasks =
        (data["tasks"] as? List<*>).orEmpty().map { value ->
          val taskId =
              value as? String ?: throw IllegalArgumentException("Invalid task data: $value")
          readStored(id, "task $taskId") { taskRepository.getTask(taskId) }
        }

    val members =
        (data["members"] as? List<*>)?.map { value ->
          val userId =
              value as? String ?: throw IllegalArgumentException("Invalid member data: $value")
          readStored(id, "member $userId") { userRepo.getUser(userId) }
        } ?: listOf(readStored(id, "owner $ownerId") { userRepo.getUser(ownerId) })

    return Event(
        eventId = data["eventId"] as? String ?: id,
        chatIds =
            data["chatIds"]?.let { stored ->
              (stored as? List<*>)?.map { value ->
                value as? String ?: throw IllegalArgumentException("Invalid chatId data: $value")
              }
            } ?: listOf(data["chatId"] as? String ?: id),
        ownerId = ownerId,
        title =
            data["title"] as? String
                ?: throw IllegalArgumentException("Event '$id' has missing title"),
        description = data["description"] as? String ?: "",
        members = members,
        // TEMPORARY repair, see repairRoles: `roles = readRoles(id, data[ROLES_FIELD])` once it is
        // removed.
        roles = repairRoles(readRoles(id, data[ROLES_FIELD]), ownerId, members.map { it.uid }),
        startDate = ZonedDateTime.parse(data["startDate"] as? String),
        endDate = ZonedDateTime.parse(data["endDate"] as? String),
        location = readStoredLocation(data[LOCATION_FIELD], "event $id"),
        tasks = tasks,
        closed = data["closed"] as? Boolean ?: false,
        announcements = readAnnouncements(id, data[ANNOUNCEMENTS_FIELD]),
        imageUrl = data["imageUrl"] as? String ?: "",
    )
  }
}

/** Where the events created offline wait, by event, until they are created on the server. */
const val EVENT_CREATIONS_COLLECTION = "event-creations"

/**
 * The creation of [this] event, kept until it is sent: it holds the stored fields of the event, and
 * is done again on reconnect with its chats and its members.
 */
internal fun Event.toCreation(): PendingChange =
    PendingChange(
        id = UUID.randomUUID().toString(),
        collection = EVENT_CREATIONS_COLLECTION,
        documentId = eventId,
        kind = PendingChangeKind.ACTION,
        data = toStoredData(),
    )

/**
 * The fields [this] event is stored with in Firestore. They hold only strings, numbers, booleans,
 * lists and maps, so that they can also be kept in a pending change.
 */
internal fun Event.toStoredData(): Map<String, Any?> =
    mapOf(
        "eventId" to eventId,
        "chatIds" to chatIds,
        "ownerId" to ownerId,
        "title" to title,
        "description" to description,
        "members" to members.map { it.uid },
        ROLES_FIELD to roles.mapValues { it.value.name },
        "startDate" to startDate.toString(),
        "endDate" to endDate.toString(),
        LOCATION_FIELD to location?.toMap(),
        "tasks" to tasks.map { it.taskId },
        "closed" to closed,
        // Stored so a join can be a single query instead of a download of the whole collection
        "joinCode" to joinCodeOf(this),
        ANNOUNCEMENTS_FIELD to announcements.map { it.toMap() },
        "imageUrl" to imageUrl,
    )
