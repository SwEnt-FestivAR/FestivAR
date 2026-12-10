// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.offline

import com.android.festivar.model.chat.CHAT_ACTION_FIELDS
import com.android.festivar.model.chat.CHAT_COLLECTION_PATH
import com.android.festivar.model.chat.ChatMessageReplayer
import com.android.festivar.model.chat.ChatRepositoryFirebase
import com.android.festivar.model.connectivity.ConnectivityRepository
import com.android.festivar.model.datarepository.DataRepositoryFirebase
import com.android.festivar.model.event.EVENT_ACTION_FIELDS
import com.android.festivar.model.event.EVENT_COLLECTION_PATH
import com.android.festivar.model.event.EventCreationReplayer
import com.android.festivar.model.event.EventRepositoryFirebase
import com.android.festivar.model.event.MemberActionReplayer
import com.android.festivar.model.task.TASK_ACTION_FIELDS
import com.android.festivar.model.task.TASK_COLLECTION_PATH
import com.android.festivar.model.task.TaskActionReplayer
import com.android.festivar.model.task.TaskRepositoryFirebase
import com.android.festivar.model.user.USER_ACTION_FIELDS
import com.android.festivar.model.user.USER_COLLECTION_PATH
import com.android.festivar.model.user.UsersRepositoryFirebase
import com.google.firebase.Firebase
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Starts the one sync of the app, which sends the changes made offline for as long as the app runs.
 * MainActivity starts it once the network is followed; the next calls give back the same sync, so
 * that a change is never sent twice at once.
 */
object PendingChangesSyncProvider {
  @Volatile private var started: PendingChangesSync? = null

  /** The sync, once [start] was called; null before. */
  val sync: PendingChangesSync?
    get() = started

  /**
   * Starts the sync, unless it already runs.
   *
   * @param connectivity says when the app is online.
   * @param store the changes waiting, shared by every repository.
   * @param replayers sends the changes of each collection; built only on the first call.
   * @param scope where the sync runs: as long as the app does, so that it outlives the screens.
   * @return the sync that runs.
   */
  @Synchronized
  fun start(
      connectivity: ConnectivityRepository,
      store: PendingChangesStore = PendingChangesStoreProvider.store,
      replayers: () -> List<PendingChangeReplayer> = { replayersOf(Firebase.firestore) },
      scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
  ): PendingChangesSync {
    started?.let {
      return it
    }
    return PendingChangesSync(store, connectivity, replayers(), scope).also {
      it.start()
      started = it
    }
  }

  /**
   * The replayers of the app on [db]: the task, event, user and chat edits, and the event
   * creations, the task and member actions and the messages done on the server as it is. Their
   * repositories have no change waiting and are always online, so that an action replayed is not
   * read as already done, and is written at once. They all use [db], the chats too: a kick reads
   * them, and the app-wide chat repository may hold another instance.
   */
  internal fun replayersOf(db: FirebaseFirestore): List<PendingChangeReplayer> {
    val none = PendingChangesStore()
    val tasks = TaskRepositoryFirebase(db, pendingChanges = { none }, isOnline = { true })
    val events = EventRepositoryFirebase(db, pendingChanges = { none }, isOnline = { true })
    val server =
        DataRepositoryFirebase(
            tasksRepository = tasks,
            eventsRepository = events,
            usersRepository =
                UsersRepositoryFirebase(db, pendingChanges = { none }, isOnline = { true }),
            chatRepository =
                ChatRepositoryFirebase(db, pendingChanges = { none }, isOnline = { true }),
            pendingChangesStore = { none },
            online = { true },
        )
    return listOf(
        EditReplayer(db, TASK_COLLECTION_PATH, TASK_ACTION_FIELDS, "task"),
        EditReplayer(db, EVENT_COLLECTION_PATH, EVENT_ACTION_FIELDS, "event"),
        EditReplayer(db, USER_COLLECTION_PATH, USER_ACTION_FIELDS, "user"),
        EditReplayer(db, CHAT_COLLECTION_PATH, CHAT_ACTION_FIELDS, "chat"),
        EventCreationReplayer(server, events::readStoredEvent),
        TaskActionReplayer(server, tasks::readStoredTask),
        MemberActionReplayer(server),
        ChatMessageReplayer(server),
    )
  }

  /** Forgets the sync, so that a test can start its own; the scope it ran in stops it. */
  @Synchronized
  internal fun reset() {
    started = null
  }
}
