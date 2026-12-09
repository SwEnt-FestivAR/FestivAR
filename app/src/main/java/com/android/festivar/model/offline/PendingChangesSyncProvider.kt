// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.offline

import com.android.festivar.model.connectivity.ConnectivityRepository
import com.android.festivar.model.task.TaskPendingChangeReplayer
import com.google.firebase.Firebase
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
      replayers: () -> List<PendingChangeReplayer> = {
        listOf(TaskPendingChangeReplayer(Firebase.firestore))
      },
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

  /** Forgets the sync, so that a test can start its own; the scope it ran in stops it. */
  @Synchronized
  internal fun reset() {
    started = null
  }
}
