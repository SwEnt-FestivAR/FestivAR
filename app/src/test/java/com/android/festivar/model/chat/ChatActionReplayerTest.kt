// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.model.chat

import com.android.festivar.model.datarepository.DataRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.images.ImageStorageLocal
import com.android.festivar.model.offline.ReplayResult
import com.android.festivar.model.task.TasksRepositoryLocal
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepositoryLocal
import io.mockk.mockk
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Unit tests verifying the rules of [ChatActionReplayer]. */
class ChatActionReplayerTest {
  private val sentAt = ZonedDateTime.of(2026, 11, 20, 16, 0, 0, 0, ZoneOffset.UTC)
  private val alice = User("alice", joinedEvents = listOf("e1"))
  private val bob = User("bob", joinedEvents = listOf("e1"))
  private val dave = User("dave")

  private val chat1 =
      Chat(
          chatId = "c1",
          eventId = "e1",
          name = "General",
          messages = listOf(ChatMessage("m1", "alice", sentAt, MessageContent.Text("Hello"))),
          members = listOf("alice", "bob"),
      )

  private val event1 =
      Event(
          eventId = "e1",
          ownerId = "alice",
          title = "Festival",
          members = listOf(alice, bob),
          roles = mapOf("alice" to Role.OWNER, "bob" to Role.STAFF),
          startDate = sentAt,
          endDate = sentAt.plusHours(5),
          chatIds = listOf("c1"),
      )

  private lateinit var chats: ChatRepositoryLocal
  private lateinit var events: EventsRepositoryLocal
  private lateinit var users: UsersRepositoryLocal
  private lateinit var data: DataRepository

  @Before
  fun setUp() {
    chats = ChatRepositoryLocal(listOf(chat1))
    events = EventsRepositoryLocal(listOf(event1))
    users = UsersRepositoryLocal(listOf(alice, bob, dave))
    data =
        DataRepositoryLocal(
            authRepository = mockk(),
            tasksRepository = TasksRepositoryLocal(),
            eventsRepository = events,
            usersRepository = users,
            chatRepository = chats,
            imageStorage = ImageStorageLocal(),
        )
  }

  private fun replayer(on: DataRepository = data) = ChatActionReplayer(on)

  /** Breaks if replaying a valid pending message fails to add it to the chat. */
  @Test
  fun replay_sendMessage_success() = runTest {
    val newMessage =
        ChatMessage("m2", "bob", sentAt.plusMinutes(1), MessageContent.Text("Hi Alice"))
    val action = ChatAction(ChatActionType.SEND_MESSAGE, "c1", newMessage)
    val result = replayer().replay(action.toPendingChange())

    assertEquals(ReplayResult.Applied, result)
    val updatedChat = chats.getChat("c1")
    assertEquals(2, updatedChat.messages.size)
    assertEquals("m2", updatedChat.messages[1].messageId)
  }

  /**
   * Breaks if replaying a message from an author who is no longer an event member is not refused.
   */
  @Test
  fun replay_refusesWhenAuthorNotMemberOfEvent() = runTest {
    val newMessage = ChatMessage("m2", "dave", sentAt.plusMinutes(1), MessageContent.Text("Hey"))
    val action = ChatAction(ChatActionType.SEND_MESSAGE, "c1", newMessage)
    val result = replayer().replay(action.toPendingChange())

    assertTrue(result is ReplayResult.Refused)
  }

  /** Breaks if replaying a message to a non-existent chat is not refused. */
  @Test
  fun replay_refusesWhenChatMissing() = runTest {
    val newMessage = ChatMessage("m2", "alice", sentAt.plusMinutes(1), MessageContent.Text("Hey"))
    val action = ChatAction(ChatActionType.SEND_MESSAGE, "c_missing", newMessage)
    val result = replayer().replay(action.toPendingChange())

    assertTrue(result is ReplayResult.Refused)
  }

  /**
   * Breaks if replaying a message from a user no longer in chat members is refused when members
   * list is non-empty.
   */
  @Test
  fun replay_refusesWhenAuthorRemovedFromChatMembers() = runTest {
    chats.removeMember("c1", "bob")
    val newMessage = ChatMessage("m2", "bob", sentAt.plusMinutes(1), MessageContent.Text("Hey"))
    val action = ChatAction(ChatActionType.SEND_MESSAGE, "c1", newMessage)
    val result = replayer().replay(action.toPendingChange())

    assertTrue(result is ReplayResult.Refused)
  }
}
