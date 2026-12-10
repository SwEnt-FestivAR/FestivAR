// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.offline

import android.util.Log
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

private const val TAG = "EditReplayer"

/**
 * Sends the edits of the documents of [collection] made offline, on reconnect.
 *
 * An edit is written only if no one changed the document since the phone had it: otherwise it would
 * erase their change. It is refused if the document was deleted or changed on the server, and
 * counted as written if the server already has it, as when the app stopped right after sending it.
 *
 * The [actionFields] are neither compared nor written: they change only through the actions, done
 * on the latest data of the server. So an edit is not refused because of an action, made by someone
 * else or offline before it.
 *
 * @param db the Firestore instance the edits are sent to.
 * @param collection the collection of the edited documents.
 * @param actionFields the fields only the actions change.
 * @param what the name of a document of [collection] in the reasons and the logs, as "task".
 */
class EditReplayer(
    private val db: FirebaseFirestore,
    override val collection: String,
    private val actionFields: Set<String>,
    private val what: String,
) : PendingChangeReplayer {

  override suspend fun replay(change: PendingChange): ReplayResult {
    val document = db.collection(collection).document(change.documentId)
    val result = writeIfUnchanged(document, change)
    if (result == ReplayResult.Applied) refreshCache(document)
    return result
  }

  /** Writes [change] in [document] in a transaction, unless the document changed or was deleted. */
  private suspend fun writeIfUnchanged(
      document: DocumentReference,
      change: PendingChange,
  ): ReplayResult {
    return try {
      db.runTransaction { transaction ->
            // A document that no longer exists has no data.
            val server = transaction.get(document).data?.minus(actionFields)
            val data = change.data - actionFields
            when {
              server == null -> ReplayResult.Refused("The $what was deleted.")
              sameValues(server.filterKeys { it in data.keys }, data) -> ReplayResult.Applied
              !sameValues(server, change.baseData?.minus(actionFields)) ->
                  ReplayResult.Refused("The $what changed on the server.")
              else -> {
                transaction.update(document, data)
                ReplayResult.Applied
              }
            }
          }
          .await()
    } catch (e: FirebaseFirestoreException) {
      // A server out of reach is tried again later; any other failure never goes through.
      when (e.code) {
        FirebaseFirestoreException.Code.UNAVAILABLE,
        FirebaseFirestoreException.Code.DEADLINE_EXCEEDED,
        FirebaseFirestoreException.Code.ABORTED -> throw e
        else -> ReplayResult.Refused("The $what could not be written: ${e.code}.")
      }
    }
  }

  /**
   * Reads [document] from the server, so that the phone keeps it as written: a transaction does not
   * update the cache, and the edit no longer waits once sent, so the document would be read offline
   * as it was before. The edit is written already, so a failure here changes nothing.
   */
  private suspend fun refreshCache(document: DocumentReference) {
    try {
      document.get(Source.SERVER).await()
    } catch (e: Exception) {
      if (e is CancellationException) throw e
      Log.w(TAG, "The $what ${document.id} could not be read back after it was written", e)
    }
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
