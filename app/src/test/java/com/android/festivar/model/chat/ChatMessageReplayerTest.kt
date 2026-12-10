// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.chat

import com.android.festivar.model.authentication.AuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.offline.PendingChangesStore
import com.android.festivar.model.offline.ReplayResult
import com.android.festivar.model.user.User
import io.mockk.mockk
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * [ChatMessageReplayer] on the server as [DataRepositoryLocal] fakes it, under Robolectric for the
 * logs. `e1` is owned by alice, with bob as staff and carol as a visitor; its general chat `e1` has
 * everyone, and its chat `c2` has alice only.
 */
@RunWith(RobolectricTestRunner::class)
class ChatMessageReplayerTest {
  private val start = ZonedDateTime.parse("2026-07-01T14:00:00+02:00")
  private val sentAt = ZonedDateTime.of(2026, 7, 1, 15, 0, 0, 0, ZoneOffset.UTC)

  private val e1 =
      Event(
              eventId = "e1",
              chatIds = listOf("e1", "c2"),
              ownerId = "alice",
              title = "Summer festival",
              members = listOf(User("alice"), User("bob"), User("carol")),
              startDate = start,
              endDate = start.plusHours(10),
          )
          .let { it.copy(roles = it.roles + ("bob" to Role.STAFF)) }

  private lateinit var events: EventsRepositoryLocal
  private lateinit var chats: ChatRepositoryLocal

  @Before
  fun setUp() {
    events = EventsRepositoryLocal(listOf(e1))
    chats =
        ChatRepositoryLocal(
            listOf(
                Chat(chatId = "e1", eventId = "e1", members = listOf("alice", "bob", "carol")),
                Chat(chatId = "c2", eventId = "e1", name = "Stage", members = listOf("alice")),
            )
        )
  }

  private fun replayer(chatRepository: ChatRepository = chats) =
      ChatMessageReplayer(
          DataRepositoryLocal(
              mockk<AuthRepository>(),
              eventsRepository = events,
              chatRepository = chatRepository,
              pendingChanges = PendingChangesStore(),
              online = { true },
          )
      )

  /** A message of [authorId] sent offline to the chat [chatId]. */
  private fun sent(chatId: String, authorId: String, id: String = "m1") =
      WaitingMessage(chatId, ChatMessage(id, authorId, sentAt, MessageContent.Text("Hello")))
          .toPendingChange()

  /** Breaks if a message written offline is not sent on reconnect. */
  @Test
  fun replay_sendsTheMessage() = runTest {
    assertEquals(ReplayResult.Applied, replayer().replay(sent("e1", "bob")))

    assertEquals(listOf("m1"), chats.getChat("e1").messages.map { it.messageId })
  }

  /**
   * Breaks if a message the server already has, as when the app stopped right after sending it, is
   * refused or sent twice.
   */
  @Test
  fun replay_aMessageTheServerHas_countsAsSent() = runTest {
    val change = sent("e1", "bob")
    replayer().replay(change)

    assertEquals(ReplayResult.Applied, replayer().replay(change))
    assertEquals(1, chats.getChat("e1").messages.size)
  }

  /**
   * Breaks if a message is sent while its author can no longer write in the chat: not a member of
   * the chat, a role that cannot see the chats, or kicked out of the event.
   */
  @Test
  fun replay_anAuthorWhoCanNoLongerWrite_isRefused() = runTest {
    val notAMember = replayer().replay(sent("c2", "bob", id = "m1"))
    val aVisitor = replayer().replay(sent("e1", "carol", id = "m2"))
    events.editEvent("e1", e1.removeMember("bob"))
    val kicked = replayer().replay(sent("e1", "bob", id = "m3"))

    assertTrue(notAMember is ReplayResult.Refused)
    assertTrue(aVisitor is ReplayResult.Refused)
    assertTrue(kicked is ReplayResult.Refused)
    assertTrue(chats.getChat("e1").messages.isEmpty())
    assertTrue(chats.getChat("c2").messages.isEmpty())
  }

  /**
   * Breaks if a member who is not in the members of the general chat of the event cannot write in
   * it, as the chat screen allows.
   */
  @Test
  fun replay_theGeneralChat_doesNotNeedToListTheAuthor() = runTest {
    chats.editChat("e1", chats.getChat("e1").copy(members = listOf("alice")))

    assertEquals(ReplayResult.Applied, replayer().replay(sent("e1", "bob")))
    assertEquals(listOf("m1"), chats.getChat("e1").messages.map { it.messageId })
  }

  /** Breaks if a message is sent to a chat that its event no longer lists. */
  @Test
  fun replay_aChatTheEventNoLongerLists_isRefused() = runTest {
    events.editEvent("e1", e1.copy(chatIds = listOf("e1")))

    assertTrue(replayer().replay(sent("c2", "alice")) is ReplayResult.Refused)
    assertTrue(chats.getChat("c2").messages.isEmpty())
  }

  /** Breaks if a message to a chat deleted meanwhile is sent or stops the sync. */
  @Test
  fun replay_aChatDeletedMeanwhile_isRefused() = runTest {
    chats.deleteChat("c2")

    assertTrue(replayer().replay(sent("c2", "alice")) is ReplayResult.Refused)
  }

  /** Breaks if a message to a full chat is sent again forever, stopping the sync on it. */
  @Test
  fun replay_aFullChat_isRefused() = runTest {
    val full =
        object : ChatRepository by chats {
          override suspend fun addMessage(chatId: String, message: ChatMessage) {
            throw ChatDocumentFullException(IllegalStateException("Full"))
          }
        }

    assertTrue(replayer(full).replay(sent("e1", "bob")) is ReplayResult.Refused)
  }

  /** Breaks if a change whose message cannot be read is sent instead of refused. */
  @Test
  fun replay_aMessageThatCannotBeRead_isRefused() = runTest {
    val change = sent("e1", "bob")

    val result = replayer().replay(change.copy(data = change.data - "message"))

    assertTrue(result is ReplayResult.Refused)
    assertTrue(chats.getChat("e1").messages.isEmpty())
  }
}
