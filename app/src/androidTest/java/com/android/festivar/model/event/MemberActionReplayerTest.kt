// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.event

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.FirebaseEmulatorSetup
import com.android.festivar.model.authentication.AuthRepository
import com.android.festivar.model.connectivity.ConnectivityRepository
import com.android.festivar.model.connectivity.ConnectivityRepositoryLocal
import com.android.festivar.model.connectivity.ConnectivityRepositoryProvider
import com.android.festivar.model.datarepository.DataRepository
import com.android.festivar.model.datarepository.DataRepositoryFirebase
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.offline.PendingChangesStore
import com.android.festivar.model.offline.PendingChangesSync
import com.android.festivar.model.offline.PendingChangesSyncProvider
import com.android.festivar.model.task.TASK_COLLECTION_PATH
import com.android.festivar.model.task.Task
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
 * Kicks and role changes made offline, shown on the phone and sent by the sync once online, against
 * the emulator. `e1` is owned by alice, with carla as admin and bob as staff, who holds its task
 * `t1`, open to one user. Ids are unique because the emulator is shared.
 */
@RunWith(AndroidJUnit4::class)
class MemberActionReplayerTest {
  private val runId = UUID.randomUUID().toString()
  private val alice = "alice-$runId"
  private val bob = "bob-$runId"
  private val carla = "carla-$runId"
  private val e1 = "e1-$runId"
  private val t1 = "t1-$runId"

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

  /** The app as the user sees it: it keeps the actions in [store] while [online] is false. */
  private val phone: DataRepository = repositoryOn(store) { online.value }

  /** The server as it is, written at once: what other users do meanwhile, and what is checked. */
  private val server: DataRepository = repositoryOn(PendingChangesStore()) { true }

  private val task =
      Task(
          taskId = t1,
          eventId = e1,
          title = "Set up the stage",
          maxAssign = 1,
          assignees = listOf(User(bob)),
          ownerId = alice,
      )

  @Before
  fun setUp() = runBlocking {
    FirebaseEmulatorSetup.configure()
    // The replay reads the chats with the app connectivity: keep it online, whatever the emulator.
    ConnectivityRepositoryProvider.repository = ConnectivityRepositoryLocal(online = true)
    Firebase.auth.signInAnonymously().await()
    online.value = true
    server.usersRepository.addUser(User(alice, joinedEvents = listOf(e1)))
    server.usersRepository.addUser(User(bob, joinedEvents = listOf(e1), tasksAssigned = listOf(t1)))
    server.usersRepository.addUser(User(carla, joinedEvents = listOf(e1)))
    server.tasksRepository.addTask(task)
    server.eventsRepository.addEvent(
        Event(
            eventId = e1,
            ownerId = alice,
            title = "Summer festival",
            members = listOf(User(alice), User(bob), User(carla)),
            roles = mapOf(alice to Role.OWNER, bob to Role.STAFF, carla to Role.ADMIN),
            tasks = listOf(task),
            startDate = start,
            endDate = start.plusHours(10),
        )
    )
    // Read once online, so that the phone has them in its cache before going offline.
    phone.eventsRepository.getEvent(e1)
    phone.tasksRepository.getAllTasks(e1)
    phone.usersRepository.getListUsers(listOf(alice, bob, carla))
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
    db.collection(TASK_COLLECTION_PATH).document(t1).delete().await()
    listOf(alice, bob, carla).forEach {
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
          pendingChangesStore = { changes },
          online = isOnline,
      )

  /** Goes online, and waits for the sync to send every action kept. */
  private suspend fun reconnect() {
    assertFalse("Nothing was kept offline", store.changes.value.isEmpty())
    online.value = true
    withTimeout(20_000) { store.changes.first { it.isEmpty() } }
  }

  private suspend fun rolesOnTheServer() = server.eventsRepository.getEvent(e1).roles

  private suspend fun assigneesOnTheServer() =
      server.tasksRepository.getTask(t1).assignees.map { it.uid }

  /**
   * What the server holds and what the sync did, to tell in the message of a failed check why a
   * kick was not written, since only the CI fails it. Nothing read here can make the test fail.
   */
  private suspend fun stateOnTheServer(): String {
    val event = runCatching { rolesOnTheServer() }
    val task = runCatching { assigneesOnTheServer() }
    val member = runCatching { server.usersRepository.getUser(bob) }
    return "roles on the server: ${event.getOrElse { "unreadable ($it)" }}; " +
        "assignees on the server: ${task.getOrElse { "unreadable ($it)" }}; " +
        "member on the server: joinedEvents=${member.map { it.joinedEvents }.getOrElse { "unreadable ($it)" }}, " +
        "tasksAssigned=${member.map { it.tasksAssigned }.getOrElse { "unreadable ($it)" }}; " +
        "waiting: ${store.changes.value.map { "${it.collection}/${it.id}" }}; " +
        "refused: ${sync.refused.value.map { "${it.change.collection}/${it.change.id}: ${it.reason}" }}"
  }

  /** Breaks if a kick made offline is not shown at once, or not written once online. */
  @Test
  fun aKickMadeOffline_isShownAtOnceAndWrittenOnceOnline() = runBlocking {
    phone.kickMember(e1, carla, bob)

    assertFalse(bob in phone.eventsRepository.getEvent(e1).roles)
    assertTrue(phone.tasksRepository.getTask(t1).assignees.isEmpty())
    assertTrue(bob in rolesOnTheServer())
    val before = "Before the reconnect: ${stateOnTheServer()}"

    reconnect()

    val info = "$before. After it: ${stateOnTheServer()}"
    assertFalse(info, bob in rolesOnTheServer())
    assertTrue(info, assigneesOnTheServer().isEmpty())
    val kicked = server.usersRepository.getUser(bob)
    assertTrue(info, kicked.joinedEvents.isEmpty())
    assertTrue(info, kicked.tasksAssigned.isEmpty())
    assertTrue(info, sync.refused.value.isEmpty())
  }

  /** Breaks if a member made visitor offline does not get the role and lose their task online. */
  @Test
  fun aRoleChangeMadeOffline_isWrittenOnceOnline() = runBlocking {
    phone.changeRole(e1, carla, bob, Role.VISITOR)
    assertEquals(Role.VISITOR, phone.eventsRepository.getEvent(e1).roles[bob])

    reconnect()

    assertEquals(Role.VISITOR, rolesOnTheServer()[bob])
    assertTrue(assigneesOnTheServer().isEmpty())
    assertTrue(server.usersRepository.getUser(bob).tasksAssigned.isEmpty())
    assertTrue(sync.refused.value.isEmpty())
  }

  /** Breaks if a kick is written while the member who made it lost the right to kick meanwhile. */
  @Test
  fun aKickByAMemberDemotedMeanwhile_isRefused() = runBlocking {
    phone.kickMember(e1, carla, bob)
    server.changeRole(e1, alice, carla, Role.STAFF_MANAGER)

    reconnect()

    assertTrue(bob in rolesOnTheServer())
    assertEquals(listOf(bob), assigneesOnTheServer())
    assertEquals(1, sync.refused.value.size)
  }

  /** Breaks if a take made offline after a kick is not shown, or not sent after the kick. */
  @Test
  fun aTakeAfterAKick_isShownAndSentAfterIt() = runBlocking {
    phone.kickMember(e1, carla, bob)
    phone.joinTask(t1, carla)
    assertEquals(listOf(carla), phone.tasksRepository.getTask(t1).assignees.map { it.uid })
    val before = "Before the reconnect: ${stateOnTheServer()}"

    reconnect()

    val info = "$before. After it: ${stateOnTheServer()}"
    assertEquals(info, listOf(carla), assigneesOnTheServer())
    assertFalse(info, bob in rolesOnTheServer())
    assertTrue(info, sync.refused.value.isEmpty())
  }
}
