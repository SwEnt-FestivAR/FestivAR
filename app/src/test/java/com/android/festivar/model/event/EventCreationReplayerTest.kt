// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.event

import com.android.festivar.model.authentication.AuthRepository
import com.android.festivar.model.chat.ChatRepositoryLocal
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.offline.PendingChangesStore
import com.android.festivar.model.offline.ReplayResult
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepositoryLocal
import io.mockk.mockk
import java.time.ZonedDateTime
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * [EventCreationReplayer] on the server as [DataRepositoryLocal] fakes it, under Robolectric for
 * the logs. `e2` was created offline by alice, with bob.
 */
@RunWith(RobolectricTestRunner::class)
class EventCreationReplayerTest {
  private val start = ZonedDateTime.parse("2026-07-01T14:00:00+02:00")
  private val alice = User("alice")
  private val bob = User("bob")

  private val e2 =
      Event(
          eventId = "e2",
          ownerId = alice.uid,
          title = "Night market",
          members = listOf(alice, bob),
          startDate = start,
          endDate = start.plusHours(4),
      )

  private lateinit var events: EventsRepositoryLocal
  private lateinit var users: UsersRepositoryLocal
  private lateinit var chats: ChatRepositoryLocal

  /** The fields each creation was read from, in order. */
  private val read = mutableListOf<Map<String, Any?>>()

  @Before
  fun setUp() {
    events = EventsRepositoryLocal()
    users = UsersRepositoryLocal(listOf(alice, bob))
    chats = ChatRepositoryLocal()
  }

  /** The replayer, reading back [event] from the fields of a creation. */
  private fun replayer(event: Event = e2) =
      EventCreationReplayer(
          DataRepositoryLocal(
              mockk<AuthRepository>(),
              eventsRepository = events,
              usersRepository = users,
              chatRepository = chats,
              pendingChanges = PendingChangesStore(),
              online = { true },
          ),
          readStoredEvent = { id, fields ->
            read += fields
            assertEquals(event.eventId, id)
            event
          },
      )

  /**
   * Breaks if an event created offline is not created on reconnect from the fields its creation
   * kept, with its chat and in the joined events of its members.
   */
  @Test
  fun replay_createsTheEventItsChatsAndItsMembers() = runTest {
    val result = replayer().replay(e2.toCreation())

    assertEquals(ReplayResult.Applied, result)
    assertEquals(listOf(e2.toStoredData()), read)
    assertEquals(e2, events.getEvent("e2"))
    assertEquals(e2.chatIds, chats.getChatsForEvent("e2").map { it.chatId })
    assertEquals(listOf("e2"), users.getUser("alice").joinedEvents)
    assertEquals(listOf("e2"), users.getUser("bob").joinedEvents)
  }

  /**
   * Breaks if a creation the server already has, as when the app stopped right after sending it, is
   * refused or created again.
   */
  @Test
  fun replay_anEventTheServerHas_countsAsCreated() = runTest {
    events.addEvent(e2)

    assertEquals(ReplayResult.Applied, replayer().replay(e2.toCreation()))
    assertTrue(read.isEmpty())
    assertEquals(emptyList<String>(), users.getUser("alice").joinedEvents)
  }

  /**
   * Breaks if a creation no longer possible is not refused, or leaves part of the event written.
   */
  @Test
  fun replay_aCreationNoLongerPossible_isRefusedAndNothingIsWritten() = runTest {
    // Carol does not exist.
    val unknownMember =
        Event(
            eventId = "e2",
            ownerId = alice.uid,
            title = "Night market",
            members = listOf(alice, User("carol")),
            startDate = start,
            endDate = start.plusHours(4),
        )
    // Bob has joined an event with this id since.
    users.editUser("bob", bob.copy(joinedEvents = listOf("e2")))

    val gone = replayer(unknownMember).replay(unknownMember.toCreation())
    val joined = replayer().replay(e2.toCreation())

    assertTrue(gone is ReplayResult.Refused)
    assertTrue(joined is ReplayResult.Refused)
    assertThrows(NoSuchElementException::class.java) { runBlocking { events.getEvent("e2") } }
    assertEquals(emptyList<String>(), users.getUser("alice").joinedEvents)
  }
}
