// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.chat

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.FirebaseEmulatorSetup
import com.android.festivar.model.authentication.AuthRepository
import com.android.festivar.model.connectivity.ConnectivityRepository
import com.android.festivar.model.connectivity.ConnectivityRepositoryLocal
import com.android.festivar.model.connectivity.ConnectivityRepositoryProvider
import com.android.festivar.model.datarepository.DataRepository
import com.android.festivar.model.datarepository.DataRepositoryFirebase
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventRepositoryFirebase
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.offline.PendingChangesStore
import com.android.festivar.model.offline.PendingChangesSync
import com.android.festivar.model.offline.PendingChangesSyncProvider
import com.android.festivar.model.task.TaskRepositoryFirebase
import com.android.festivar.model.user.USER_COLLECTION_PATH
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepositoryFirebase
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.firestore
import io.mockk.mockk
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Messages sent offline, shown on the phone and sent by the sync once online, against the emulator.
 * `e1` is owned by alice, with bob as staff; its general chat has both of them. Ids are unique
 * because the emulator is shared.
 */
@RunWith(AndroidJUnit4::class)
class ChatMessageReplayerTest {
  private val runId = UUID.randomUUID().toString()
  private val alice = "alice-$runId"
  private val bob = "bob-$runId"
  private val e1 = "e1-$runId"

  private val start = ZonedDateTime.parse("2026-07-01T14:00:00+02:00")
  private val sentAt = ZonedDateTime.of(2026, 7, 1, 15, 0, 0, 0, ZoneOffset.UTC)
  private val db = Firebase.firestore

  private val online = MutableStateFlow(false)
  private val connectivity =
      object : ConnectivityRepository {
        override val isOnline: StateFlow<Boolean> = online
      }
  private val store = PendingChangesStore()
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private lateinit var sync: PendingChangesSync

  /** The app as the user sees it: it keeps the messages in [store] while [online] is false. */
  private val phone: DataRepository = repositoryOn(store) { online.value }

  /** The server as it is, written at once: what other users do meanwhile, and what is checked. */
  private val server: DataRepository = repositoryOn(PendingChangesStore()) { true }

  @Before
  fun setUp() = runBlocking {
    FirebaseEmulatorSetup.configure()
    ConnectivityRepositoryProvider.repository = ConnectivityRepositoryLocal(online = true)
    Firebase.auth.signInAnonymously().await()
    online.value = true
    server.usersRepository.addUser(User(alice, joinedEvents = listOf(e1)))
    server.usersRepository.addUser(User(bob, joinedEvents = listOf(e1)))
    server.eventsRepository.addEvent(
        Event(
            eventId = e1,
            ownerId = alice,
            title = "Summer festival",
            chatIds = listOf(e1),
            members = listOf(User(alice), User(bob)),
            roles = mapOf(alice to Role.OWNER, bob to Role.STAFF),
            startDate = start,
            endDate = start.plusHours(10),
        )
    )
    chats(server).addChat(Chat(chatId = e1, eventId = e1, members = listOf(alice, bob)))
    // Read once online, so that the phone has them in its cache before going offline.
    phone.eventsRepository.getEvent(e1)
    chats(phone).getChat(e1)
    online.value = false
    sync =
        PendingChangesSync(store, connectivity, PendingChangesSyncProvider.replayersOf(db), scope)
    sync.start()
    Unit
  }

  // Deleting a document that does not exist does nothing, so whatever a test left is removed.
  @After
  fun tearDown() = runBlocking {
    scope.cancel()
    db.collection("events").document(e1).delete().await()
    db.collection(CHAT_COLLECTION_PATH).document(e1).delete().await()
    listOf(alice, bob).forEach {
      db.collection(USER_COLLECTION_PATH).document(it).delete().await()
    }
    Firebase.auth.signOut()
    ConnectivityRepositoryProvider.reset()
  }

  // The authentication is not used by any operation.
  private fun repositoryOn(changes: PendingChangesStore, isOnline: () -> Boolean) =
      DataRepositoryFirebase(
          mockk<AuthRepository>(),
          TaskRepositoryFirebase(db, pendingChanges = { changes }, isOnline = isOnline),
          EventRepositoryFirebase(db, pendingChanges = { changes }, isOnline = isOnline),
          UsersRepositoryFirebase(db, pendingChanges = { changes }, isOnline = isOnline),
          ChatRepositoryFirebase(db, pendingChanges = { changes }, isOnline = isOnline),
          pendingChangesStore = { changes },
          online = isOnline,
      )

  private fun chats(data: DataRepository) = checkNotNull(data.chatRepository)

  /** A text message of [authorId], sent [minutes] after [sentAt]. */
  private fun message(id: String, authorId: String, minutes: Long = 0) =
      ChatMessage(id, authorId, sentAt.plusMinutes(minutes), MessageContent.Text("Hello $id"))

  /** Goes online, and waits for the sync to send every message kept. */
  private suspend fun reconnect() {
    assertFalse("Nothing was kept offline", store.changes.value.isEmpty())
    online.value = true
    withTimeout(20_000) { store.changes.first { it.isEmpty() } }
  }

  private suspend fun messagesOnTheServer() =
      chats(server).getChat(e1).messages.map { it.messageId }

  /** Breaks if messages sent offline are not shown at once, or not written in order once online. */
  @Test
  fun messagesSentOffline_areShownAtOnceAndWrittenInOrderOnline() = runBlocking {
    chats(phone).addMessage(e1, message("m1", bob))
    chats(phone).addMessage(e1, message("m2", bob, minutes = 1))

    assertEquals(listOf("m1", "m2"), chats(phone).getChat(e1).messages.map { it.messageId })
    assertTrue(messagesOnTheServer().isEmpty())

    reconnect()

    assertEquals(listOf("m1", "m2"), messagesOnTheServer())
    assertTrue(sync.refused.value.isEmpty())
  }

  /** Breaks if a message is written while its author was kicked out of the event meanwhile. */
  @Test
  fun aMessageOfAMemberKickedMeanwhile_isRefused() = runBlocking {
    chats(phone).addMessage(e1, message("m1", bob))
    server.kickMember(e1, alice, bob)

    reconnect()

    assertTrue(messagesOnTheServer().isEmpty())
    val refused = sync.refused.value
    assertEquals(1, refused.size)
    // Refused for the right, not for another failure of the replay.
    assertTrue(refused.single().reason, "can no longer write" in refused.single().reason)
  }
}
