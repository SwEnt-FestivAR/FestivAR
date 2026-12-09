// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.offline

import android.util.Log
import com.android.festivar.model.datarepository.DataInconsistencyException
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException

/**
 * Sends the action kept by [change], as the replayers of actions do: it is read with [read], done
 * with [apply], then [refreshCache] reads back what it wrote, once it is written.
 *
 * An action that cannot be read is refused, so that it does not stop the sync at each reconnect. A
 * server out of reach is tried again later; any other failure is refused, since it would never go
 * through: an action written in part and not undone, as sending it again could do it twice, or one
 * that is no longer possible.
 *
 * @param tag the tag of the logs.
 * @param gone what may no longer exist, to tell why the action is refused.
 * @throws FirebaseFirestoreException if the server cannot be reached: the action is sent later.
 */
suspend fun <A> replayAction(
    tag: String,
    change: PendingChange,
    gone: String,
    read: (PendingChange) -> A,
    apply: suspend (A) -> ReplayResult,
    refreshCache: suspend (A) -> Unit,
): ReplayResult {
  val action =
      try {
        read(change)
      } catch (e: IllegalArgumentException) {
        Log.e(tag, "The action ${change.id} cannot be read", e)
        return ReplayResult.Refused("The action cannot be read: ${e.message}")
      }
  val result =
      try {
        apply(action)
      } catch (e: FirebaseFirestoreException) {
        when (e.code) {
          FirebaseFirestoreException.Code.UNAVAILABLE,
          FirebaseFirestoreException.Code.DEADLINE_EXCEEDED,
          FirebaseFirestoreException.Code.ABORTED -> throw e
          else -> ReplayResult.Refused("The action could not be written: ${e.code}.")
        }
      } catch (e: DataInconsistencyException) {
        Log.e(tag, "The action ${change.id} was written in part", e)
        ReplayResult.Refused("The action was written in part.")
      } catch (e: NoSuchElementException) {
        ReplayResult.Refused("$gone no longer exists: ${e.message}")
      } catch (e: IllegalArgumentException) {
        ReplayResult.Refused("The action is no longer possible: ${e.message}")
      } catch (e: IllegalStateException) {
        ReplayResult.Refused("The action is no longer possible: ${e.message}")
      }
  if (result == ReplayResult.Applied) {
    // The action is written already, so a failure here changes nothing.
    try {
      refreshCache(action)
    } catch (e: Exception) {
      if (e is CancellationException) throw e
      Log.w(tag, "What the action ${change.id} wrote could not be read back", e)
    }
  }
  return result
}
