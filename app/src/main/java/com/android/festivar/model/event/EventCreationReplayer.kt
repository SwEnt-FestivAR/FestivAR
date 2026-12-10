// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.event

import com.android.festivar.model.datarepository.DataRepository
import com.android.festivar.model.offline.PendingChange
import com.android.festivar.model.offline.PendingChangeReplayer
import com.android.festivar.model.offline.ReplayResult
import com.android.festivar.model.offline.replayAction

private const val TAG = "EventCreationReplayer"

/**
 * Sends the events created offline, on reconnect: each one is created on the server with its chats,
 * and added to the joined events of its members, as [DataRepository.createEvent] does online. It is
 * refused if it is no longer possible, as when a member was deleted or has already joined it.
 *
 * An event the server already has, as when the app stopped right after sending it, counts as
 * created without being created again.
 *
 * @param data creates the events. It must read and write the server as it is, without the changes
 *   still waiting: otherwise it would keep the creation again instead of writing it.
 * @param readStoredEvent rebuilds an event from the fields its creation keeps.
 */
class EventCreationReplayer(
    private val data: DataRepository,
    private val readStoredEvent: suspend (id: String, fields: Map<String, Any?>) -> Event,
) : PendingChangeReplayer {
  override val collection = EVENT_CREATIONS_COLLECTION

  override suspend fun replay(change: PendingChange): ReplayResult =
      replayAction(
          TAG,
          change,
          gone = "A member of the event",
          read = { it },
          apply = ::create,
          refreshCache = ::refreshCache,
      )

  /** Creates the event kept by [creation], unless the server already has it. */
  private suspend fun create(creation: PendingChange): ReplayResult {
    if (exists(creation.documentId)) return ReplayResult.Applied
    data.createEvent(readStoredEvent(creation.documentId, creation.data))
    return ReplayResult.Applied
  }

  /** Whether the event [eventId] is stored on the server. */
  private suspend fun exists(eventId: String): Boolean =
      try {
        data.eventsRepository.getEvent(eventId)
        true
      } catch (_: NoSuchElementException) {
        false
      }

  /**
   * Reads the event and its members again from the server, so that the phone keeps them as written:
   * a transaction does not update the cache, so they would be read offline as they were before.
   */
  private suspend fun refreshCache(creation: PendingChange) {
    val event = data.eventsRepository.getEvent(creation.documentId)
    data.usersRepository.getListUsers(event.members.map { it.uid })
  }
}
