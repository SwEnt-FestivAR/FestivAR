// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.task

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.authentication.AuthRepository
import com.android.festivar.model.connectivity.ConnectivityRepository
import com.android.festivar.model.datarepository.DataRepository
import com.android.festivar.model.datarepository.DataRepositoryFirebase
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventRepositoryFirebase
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.offline.PendingChangesStore
import com.android.festivar.model.offline.PendingChangesSync
import com.android.festivar.model.offline.PendingChangesSyncProvider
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
 * The task actions made offline, sent by the sync of the app once online again, against the
 * emulator: what only Firestore can break, the actions written in the task, its event and the
 * users, and the checks done again on the latest data of the server.
 *
 * Every test starts from `e1`, owned by alice, where bob and carla are staff, and its task `t1`,
 * owned by alice, open to one user and held by no one. Ids are unique because the emulator is
 * shared.
 */
@RunWith(AndroidJUnit4::class)
class TaskActionReplayerTest {
  private val runId = UUID.randomUUID().toString()
  private val alice = "alice-$runId"
  private val bob = "bob-$runId"
  private val carla = "carla-$runId"
  private val e1 = "e1-$runId"
  private val t1 = "t1-$runId"
  private val t2 = "t2-$runId"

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
  private val phone: DataRepository =
      repositoryOn(
          TaskRepositoryFirebase(db, pendingChanges = { store }, isOnline = { online.value }),
          UsersRepositoryFirebase(db, pendingChanges = { store }, isOnline = { online.value }),
          store,
      ) {
        online.value
      }

  /** The server as it is, written at once: what other users do meanwhile, and what is checked. */
  private val server: DataRepository = run {
    val none = PendingChangesStore()
    repositoryOn(
        TaskRepositoryFirebase(db, pendingChanges = { none }, isOnline = { true }),
        UsersRepositoryFirebase(db, pendingChanges = { none }, isOnline = { true }),
        none,
    ) {
      true
    }
  }

  private val task =
      Task(taskId = t1, eventId = e1, title = "Set up the stage", maxAssign = 1, ownerId = alice)

  @Before
  fun setUp() = runBlocking {
    Firebase.auth.signInAnonymously().await()
    online.value = true
    server.usersRepository.addUser(
        User(alice, joinedEvents = listOf(e1), tasksAssigned = listOf(t1))
    )
    server.usersRepository.addUser(User(bob, joinedEvents = listOf(e1)))
    server.usersRepository.addUser(User(carla, joinedEvents = listOf(e1)))
    server.tasksRepository.addTask(task)
    server.eventsRepository.addEvent(
        Event(
            eventId = e1,
            ownerId = alice,
            title = "Summer festival",
            members = listOf(User(alice), User(bob), User(carla)),
            roles = mapOf(alice to Role.OWNER, bob to Role.STAFF, carla to Role.STAFF),
            tasks = listOf(task),
            startDate = start,
            endDate = start.plusHours(10),
        )
    )
    // Read once online, so that the phone has them in its cache before going offline.
    phone.tasksRepository.getTask(t1)
    phone.eventsRepository.getEvent(e1)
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
    listOf(t1, t2).forEach { db.collection(TASK_COLLECTION_PATH).document(it).delete().await() }
    listOf(alice, bob, carla).forEach {
      db.collection(USER_COLLECTION_PATH).document(it).delete().await()
    }
    Firebase.auth.signOut()
  }

  // The authentication is not used by any operation.
  private fun repositoryOn(
      tasks: TaskRepositoryFirebase,
      users: UsersRepositoryFirebase,
      changes: PendingChangesStore,
      isOnline: () -> Boolean,
  ) =
      DataRepositoryFirebase(
          mockk<AuthRepository>(),
          tasks,
          EventRepositoryFirebase(db),
          users,
          pendingChangesStore = { changes },
          online = isOnline,
      )

  /** Goes online, and waits for the sync to send every action kept. */
  private suspend fun reconnect() {
    assertFalse("Nothing was kept offline", store.changes.value.isEmpty())
    online.value = true
    withTimeout(20_000) { store.changes.first { it.isEmpty() } }
  }

  private suspend fun assigneesOnTheServer(taskId: String = t1) =
      server.tasksRepository.getTask(taskId).assignees.map { it.uid }

  private suspend fun assignedTasksOf(uid: String) =
      server.usersRepository.getUser(uid).tasksAssigned

  /** Breaks if a take made offline is not written in the task, its event and the user. */
  @Test
  fun aTakeMadeOffline_isWrittenOnceOnline() = runBlocking {
    phone.joinTask(t1, bob)
    assertTrue(assigneesOnTheServer().isEmpty())

    reconnect()

    assertEquals(listOf(bob), assigneesOnTheServer())
    assertEquals(
        listOf(bob),
        server.eventsRepository
            .getEvent(e1)
            .tasks
            .single { it.taskId == t1 }
            .assignees
            .map { it.uid },
    )
    assertEquals(listOf(t1), assignedTasksOf(bob))
    assertTrue(sync.refused.value.isEmpty())
  }

  /** Breaks if a take is written while another user took the last place in the meantime. */
  @Test
  fun aTakeOnATaskFilledMeanwhile_isRefused() = runBlocking {
    phone.joinTask(t1, bob)
    server.joinTask(t1, carla)

    reconnect()

    assertEquals(listOf(carla), assigneesOnTheServer())
    assertTrue(assignedTasksOf(bob).isEmpty())
    assertEquals(1, sync.refused.value.size)
  }

  /** Breaks if a take is written while the user was made a visitor in the meantime. */
  @Test
  fun aTakeByAUserMadeVisitorMeanwhile_isRefused() = runBlocking {
    phone.joinTask(t1, bob)
    server.eventsRepository.editEvent(
        e1,
        server.eventsRepository.getEvent(e1).setRole(alice, bob, Role.VISITOR),
    )

    reconnect()

    assertTrue(assigneesOnTheServer().isEmpty())
    assertTrue(assignedTasksOf(bob).isEmpty())
    assertEquals(1, sync.refused.value.size)
  }

  /** Breaks if marking done and giving back made offline are not written once online. */
  @Test
  fun markDoneAndGiveBackMadeOffline_areWrittenOnceOnline() = runBlocking {
    online.value = true
    server.joinTask(t1, bob)
    phone.tasksRepository.getTask(t1)
    phone.usersRepository.getUser(bob)
    online.value = false

    phone.markTaskDone(t1, bob)
    phone.quitTask(t1, bob)
    reconnect()

    assertTrue(server.tasksRepository.getTask(t1).completed)
    assertTrue(assigneesOnTheServer().isEmpty())
    assertTrue(assignedTasksOf(bob).isEmpty())
    assertTrue(sync.refused.value.isEmpty())
  }

  /** Breaks if a task created offline is not written in its event, its owner and its assignees. */
  @Test
  fun aTaskCreatedOffline_isWrittenOnceOnline() = runBlocking {
    val created =
        Task(
            taskId = t2,
            eventId = e1,
            title = "Clean up",
            ownerId = alice,
            assignees = listOf(User(bob)),
        )
    phone.addTask(created)

    reconnect()

    assertEquals("Clean up", server.tasksRepository.getTask(t2).title)
    assertEquals(listOf(bob), assigneesOnTheServer(t2))
    assertTrue(server.eventsRepository.getEvent(e1).tasks.any { it.taskId == t2 })
    assertEquals(listOf(t1, t2), assignedTasksOf(alice))
    assertEquals(listOf(t2), assignedTasksOf(bob))
    assertTrue(sync.refused.value.isEmpty())
  }
}
