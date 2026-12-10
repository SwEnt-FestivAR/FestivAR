// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.chat

import android.util.Log
import com.android.festivar.model.chat.Chat
import com.android.festivar.model.chat.ChatMessage
import com.android.festivar.model.chat.ChatRepository
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepository
import java.time.Clock
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/**
 * Fetches the chats with these [ids] in parallel. A chat that is missing, e.g. one deleted while
 * still listed in its event, or that cannot be read (an [IllegalArgumentException] of the
 * repository, e.g. malformed data), is left out instead of failing the fetch. Any other failure
 * fails the fetch.
 *
 * @param ids The unique identifiers of the chats to fetch.
 * @param eventId The identifier of the event listing the chats, for the log of a missing chat.
 * @param logTag The tag of the caller, for the log of a missing chat.
 */
internal suspend fun ChatRepository.getChatsSkippingMissing(
    ids: List<String>,
    eventId: String,
    logTag: String,
): List<Chat> = coroutineScope {
  ids.map { id ->
        async {
          try {
            getChat(id)
          } catch (e: NoSuchElementException) {
            Log.w(logTag, "The chat $id of event $eventId is missing", e)
            null
          } catch (e: IllegalArgumentException) {
            Log.w(logTag, "The chat $id of event $eventId cannot be read", e)
            null
          }
        }
      }
      .awaitAll()
      .filterNotNull()
}

/**
 * Fetches the stored users with these [ids] in parallel, by their uid. A user who no longer exists,
 * e.g. one who deleted their account after writing, is left out instead of failing the fetch. Any
 * other failure fails the fetch.
 *
 * @param ids The uids of the authors to fetch.
 * @param logTag The tag of the caller, for the log of a missing user.
 */
internal suspend fun UsersRepository.getAuthorsSkippingMissing(
    ids: List<String>,
    logTag: String,
): Map<String, User> = coroutineScope {
  ids.map { id ->
        async {
          try {
            getUser(id)
          } catch (e: NoSuchElementException) {
            Log.w(logTag, "The author $id of a last message no longer exists", e)
            null
          }
        }
      }
      .awaitAll()
      .filterNotNull()
      .associateBy { it.uid }
}

/** This message with its `sentAt` put in the time zone of [clock], for display. */
internal fun ChatMessage.inZoneOf(clock: Clock): ChatMessage =
    copy(sentAt = sentAt.withZoneSameInstant(clock.zone))
