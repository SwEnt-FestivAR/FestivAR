// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.task

import android.util.Log
import com.android.festivar.model.offline.PendingChange
import com.android.festivar.model.offline.PendingChangeReplayer
import com.android.festivar.model.offline.ReplayResult
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

private const val TAG = "TaskPendingChangeReplayer"

/**
 * Sends the task edits made offline, on reconnect.
 *
 * An edit is written only if no one changed the task since the phone had it: otherwise it would
 * erase their change. It is refused if the task was deleted or changed on the server, and counted
 * as written if the server already has it, as when the app stopped right after sending it.
 *
 * @param db the Firestore instance the edits are sent to.
 */
class TaskPendingChangeReplayer(private val db: FirebaseFirestore) : PendingChangeReplayer {
  override val collection = TASK_COLLECTION_PATH

  override suspend fun replay(change: PendingChange): ReplayResult {
    val document = db.collection(TASK_COLLECTION_PATH).document(change.documentId)
    val result = writeIfUnchanged(document, change)
    if (result == ReplayResult.Applied) refreshCache(document)
    return result
  }

  /** Writes [change] in [document] in a transaction, unless the task changed or was deleted. */
  private suspend fun writeIfUnchanged(
      document: DocumentReference,
      change: PendingChange,
  ): ReplayResult {
    return try {
      db.runTransaction { transaction ->
            val stored = transaction.get(document)
            val server = stored.data
            when {
              !stored.exists() || server == null -> ReplayResult.Refused("The task was deleted.")
              sameValues(server.filterKeys { it in change.data.keys }, change.data) ->
                  ReplayResult.Applied
              !sameValues(server, change.baseData) ->
                  ReplayResult.Refused("The task changed on the server.")
              else -> {
                transaction.update(document, change.data)
                ReplayResult.Applied
              }
            }
          }
          .await()
    } catch (e: FirebaseFirestoreException) {
      // A server out of reach is tried again later; any other failure never goes through.
      if (e.code in RETRIED_CODES) throw e
      ReplayResult.Refused("The task could not be written: ${e.code}.")
    }
  }

  /**
   * Reads [document] from the server, so that the phone keeps the task as written: a transaction
   * does not update the cache, and the edit no longer waits once sent, so the task would be read
   * offline as it was before. The edit is written already, so a failure here changes nothing.
   */
  private suspend fun refreshCache(document: DocumentReference) {
    try {
      document.get(Source.SERVER).await()
    } catch (e: Exception) {
      if (e is CancellationException) throw e
      Log.w(TAG, "The task ${document.id} could not be read back after it was written", e)
    }
  }

  private companion object {
    val RETRIED_CODES =
        setOf(
            FirebaseFirestoreException.Code.UNAVAILABLE,
            FirebaseFirestoreException.Code.DEADLINE_EXCEEDED,
            FirebaseFirestoreException.Code.ABORTED,
        )
  }
}

/**
 * Whether [a] and [b] hold the same values, as Firestore and the kept changes store them: numbers
 * are compared by value, since 2.0 is read back from the phone as 2, and a key missing from a map
 * is the same as a null value.
 */
internal fun sameValues(a: Any?, b: Any?): Boolean =
    when {
      a is Number && b is Number -> a.toDouble() == b.toDouble()
      a is Map<*, *> && b is Map<*, *> -> (a.keys + b.keys).all { sameValues(a[it], b[it]) }
      a is List<*> && b is List<*> -> a.size == b.size && a.indices.all { sameValues(a[it], b[it]) }
      else -> a == b
    }
