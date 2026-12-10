// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.chat

import com.android.festivar.model.offline.PendingChange
import com.android.festivar.model.offline.PendingChangeKind
import com.android.festivar.model.offline.PendingChangesStore
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The messages sent offline, as the store keeps them, under Robolectric for its JSON. */
@RunWith(RobolectricTestRunner::class)
class WaitingMessageTest {
  private val sentAt = ZonedDateTime.of(2026, 11, 20, 16, 0, 0, 0, ZoneOffset.UTC)
  private val hello = ChatMessage("m1", "alice", sentAt, MessageContent.Text("Hello"))
  private val hi = ChatMessage("m2", "bob", sentAt.plusMinutes(1), MessageContent.Text("Hi"))

  /** Breaks if a message kept is not read back as it was sent, to the same chat. */
  @Test
  fun aMessageKept_isReadBackAsItWasSent() {
    val change = WaitingMessage("c1", hello).toPendingChange()

    assertEquals(CHAT_MESSAGES_COLLECTION, change.collection)
    assertEquals(PendingChangeKind.ACTION, change.kind)
    assertEquals(WaitingMessage("c1", hello), WaitingMessage.fromPendingChange(change))
  }

  /** Breaks if two messages are kept as the same document, which the store would merge. */
  @Test
  fun twoMessages_areNeverMerged() {
    val first = WaitingMessage("c1", hello).toPendingChange()
    val second = WaitingMessage("c1", hi).toPendingChange()

    assertNotEquals(first.documentId, second.documentId)
    assertEquals(first.id, first.documentId)
  }

  /** Breaks if a change that keeps no message is read as one instead of refused. */
  @Test
  fun aChangeThatKeepsNoMessage_isRefused() {
    val kept = WaitingMessage("c1", hello).toPendingChange()

    val refused =
        listOf(
            kept.copy(collection = CHAT_COLLECTION_PATH),
            kept.copy(kind = PendingChangeKind.EDIT),
            kept.copy(data = kept.data - "chatId"),
            kept.copy(data = kept.data - "message"),
        )
    for (change in refused) {
      assertThrows(IllegalArgumentException::class.java) {
        WaitingMessage.fromPendingChange(change)
      }
    }
  }

  /** Breaks if the waiting messages of a chat are not listed in order, or list another change. */
  @Test
  fun waitingMessages_listsTheMessagesOfTheChatInOrder() = runTest {
    val store = PendingChangesStore()
    store.add(WaitingMessage("c1", hello).toPendingChange())
    store.add(WaitingMessage("c2", hello).toPendingChange())
    store.add(
        PendingChange("edit", CHAT_COLLECTION_PATH, "c1", PendingChangeKind.EDIT, mapOf())
    )
    store.add(WaitingMessage("c1", hi).toPendingChange())

    assertEquals(listOf(hello, hi), store.waitingMessages("c1"))
    assertEquals(emptyList<ChatMessage>(), store.waitingMessages("c3"))
  }
}
