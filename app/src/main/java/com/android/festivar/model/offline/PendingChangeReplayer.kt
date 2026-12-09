// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.offline

/** What happened to a change sent on reconnect. */
sealed interface ReplayResult {
  /** The change was written. */
  data object Applied : ReplayResult

  /**
   * Nothing was written, and it never will be: the document changed or was deleted, or the change
   * is no longer possible.
   *
   * @param reason why, for the logs.
   */
  data class Refused(val reason: String) : ReplayResult
}

/**
 * Sends the changes made offline of one collection, each with its rule. Each repository knows the
 * rules of its own documents, so that the sync knows none of them.
 */
interface PendingChangeReplayer {
  /** The Firestore collection whose changes this sends. */
  val collection: String

  /**
   * Sends [change] with its rule. A change that can never be written is [ReplayResult.Refused].
   *
   * @throws Exception if the server cannot be reached: the change is sent again later.
   */
  suspend fun replay(change: PendingChange): ReplayResult
}
