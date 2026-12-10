// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.event

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.FirebaseEmulatorSetup
import com.android.festivar.model.authentication.AuthRepository
import com.android.festivar.model.chat.CHAT_COLLECTION_PATH
import com.android.festivar.model.chat.ChatRepositoryFirebase
import com.android.festivar.model.connectivity.ConnectivityRepository
import com.android.festivar.model.connectivity.ConnectivityRepositoryLocal
import com.android.festivar.model.connectivity.ConnectivityRepositoryProvider
import com.android.festivar.model.datarepository.DataRepository
import com.android.festivar.model.datarepository.DataRepositoryFirebase
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.GeoPosition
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
 * The events created offline, sent by the sync of the app once online again, against the emulator:
 * what only Firestore can break, the creation read back from what the store kept, and the edit made
 * after it, compared with the event as the server then has it.
 *
 * Every test starts from alice and bob, stored with no event. Ids are unique because the emulator
 * is shared.
 */
@RunWith(AndroidJUnit4::class)
class EventCreationReplayerTest {
  private val runId = UUID.randomUUID().toString()
  private val alice = "alice-$runId"
  private val bob = "bob-$runId"
  private val e2 = "e2-$runId"

  private val start = ZonedDateTime.parse("2026-07-01T14:00:00+02:00")
  private val db = Firebase.firestore

  private val online = MutableStateFlow(false)
  private val connectivity =
      object : ConnectivityRepository {
        override val isOnline: StateFlow<Boolean> = online
      }
  private val store = PendingChangesStore()
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private lateinit var sync: PendingChangesSync

  /** The app as the user sees it: it keeps the changes in [store] while [online] is false. */
  private val phone: DataRepository = repositoryOn(store) { online.value }

  /** The server as it is, written at once: what other users do meanwhile, and what is checked. */
  private val server: DataRepository = repositoryOn(PendingChangesStore()) { true }

  /** `e2`, created by alice with bob, somewhere whose position is stored as numbers. */
  private val created
    get() =
        Event(
            eventId = e2,
            ownerId = alice,
            title = "Night market",
            members = listOf(User(alice), User(bob)),
            startDate = start,
            endDate = start.plusHours(4),
            location = Location("Esplanade", GeoPosition(46.5, 6.0)),
        )

  @Before
  fun setUp() = runBlocking {
    FirebaseEmulatorSetup.configure()
    // The replay reads with the app connectivity: keep it online, whatever the emulator.
    ConnectivityRepositoryProvider.repository = ConnectivityRepositoryLocal(online = true)
    Firebase.auth.signInAnonymously().await()
    online.value = true
    server.usersRepository.addUser(User(alice))
    server.usersRepository.addUser(User(bob))
    // Read once online, so that the phone has them in its cache before going offline.
    phone.usersRepository.getListUsers(listOf(alice, bob))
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
    db.collection("events").document(e2).delete().await()
    db.collection(CHAT_COLLECTION_PATH).document(e2).delete().await()
    listOf(alice, bob).forEach { db.collection(USER_COLLECTION_PATH).document(it).delete().await() }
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
          chatRepository = ChatRepositoryFirebase(db),
          placedObjectsRepository = null,
          pendingChangesStore = { changes },
          online = isOnline,
      )

  /** Goes online, and waits for the sync to send every change kept. */
  private suspend fun reconnect() {
    assertFalse("Nothing was kept offline", store.changes.value.isEmpty())
    online.value = true
    withTimeout(20_000) { store.changes.first { it.isEmpty() } }
  }

  /** Whether the event [eventId] is stored on the server. */
  private suspend fun isOnTheServer(eventId: String): Boolean =
      db.collection("events").document(eventId).get().await().exists()

  /**
   * Breaks if an event created offline is not written once online with its chat and in the joined
   * events of its members, or if an edit made after it is refused instead of written.
   */
  @Test
  fun anEventCreatedThenEditedOffline_isWrittenOnceOnline() = runBlocking {
    phone.createEvent(created)
    phone.eventsRepository.editEvent(e2, created.copy(title = "Night fair"))
    assertFalse(isOnTheServer(e2))
    assertEquals("Night fair", phone.eventsRepository.getEvent(e2).title)

    reconnect()

    assertTrue(sync.refused.value.isEmpty())
    // The members are compared by their fields only: they have joined the event since.
    assertEquals(
        created.copy(title = "Night fair").toStoredData(),
        server.eventsRepository.getEvent(e2).toStoredData(),
    )
    assertEquals(listOf(e2), server.chatRepository!!.getChatsForEvent(e2).map { it.chatId })
    assertEquals(listOf(e2), server.usersRepository.getUser(alice).joinedEvents)
    assertEquals(listOf(e2), server.usersRepository.getUser(bob).joinedEvents)
  }

  /**
   * Breaks if an event created offline is written while one of its members was deleted meanwhile,
   * or if the creation refused leaves part of it written.
   */
  @Test
  fun anEventWhoseMemberWasDeletedMeanwhile_isRefused() = runBlocking {
    phone.createEvent(created)
    server.usersRepository.deleteUser(bob)

    reconnect()

    // The sync forgets a refused change just before it lists it as refused.
    withTimeout(5_000) { sync.refused.first { it.isNotEmpty() } }
    assertEquals(1, sync.refused.value.size)
    assertFalse(isOnTheServer(e2))
    assertTrue(server.usersRepository.getUser(alice).joinedEvents.isEmpty())
  }
}
