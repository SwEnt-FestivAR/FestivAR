// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.model.datarepository

import com.android.festivar.model.authentication.AuthRepository
import com.android.festivar.model.chat.Chat
import com.android.festivar.model.chat.ChatMessage
import com.android.festivar.model.chat.ChatRepository
import com.android.festivar.model.chat.ChatRepositoryLocal
import com.android.festivar.model.chat.MessageContent
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.map.area.SiteArea
import com.android.festivar.model.map.area.SiteAreasRepository
import com.android.festivar.model.map.area.SiteAreasRepositoryLocal
import com.android.festivar.model.map.geometry.LocalPosition
import com.android.festivar.model.map.placedobject.PlacedObject
import com.android.festivar.model.map.placedobject.PlacedObjectKind
import com.android.festivar.model.map.placedobject.PlacedObjectsRepository
import com.android.festivar.model.map.placedobject.PlacedObjectsRepositoryLocal
import com.android.festivar.model.offline.PendingChangesStore
import com.android.festivar.model.task.Task
import com.android.festivar.model.task.TasksRepository
import com.android.festivar.model.task.TasksRepositoryLocal
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepository
import com.android.festivar.model.user.UsersRepositoryLocal
import com.android.festivar.model.voicenote.VoiceNote
import com.android.festivar.ui.task.details.FakeAudioRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.spyk
import java.io.IOException
import java.time.Duration
import java.time.ZonedDateTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Tests the operations of [DataRepository] through [DataRepositoryLocal].
 *
 * Every test starts from the same consistent data:
 * - `e1` has the members alice and bob, and the task `t1`, owned by alice and assigned to bob;
 * - `e2` has the member bob, and the task `t2`, owned by bob, assigned to bob and full;
 * - carla exists but is in no event and has no task.
 */
class DataRepositoryLocalTest {
  private lateinit var tasksRepository: TasksRepositoryLocal
  private lateinit var eventsRepository: EventsRepository
  private lateinit var usersRepository: UsersRepositoryLocal
  private lateinit var dataRepository: DataRepository
  private lateinit var audioRepository: FakeAudioRepository

  private val start = ZonedDateTime.parse("2026-07-01T14:00:00+02:00")

  private val alice = User("alice", joinedEvents = listOf("e1"), tasksAssigned = listOf("t1"))
  private val bob =
      User("bob", joinedEvents = listOf("e1", "e2"), tasksAssigned = listOf("t1", "t2"))
  private val carla = User("carla")

  private val t1 =
      Task(
          taskId = "t1",
          eventId = "e1",
          title = "Set up the stage",
          maxAssign = 2,
          assignees = listOf(bob),
          ownerId = "alice",
      )
  private val t2 =
      Task(
          taskId = "t2",
          eventId = "e2",
          title = "Sell tickets",
          assignees = listOf(bob),
          ownerId = "bob",
      )

  private val e1 =
      Event(
          eventId = "e1",
          ownerId = alice.uid,
          title = "Summer festival",
          members = listOf(alice, bob),
          tasks = listOf(t1),
          startDate = start,
          endDate = start.plusHours(10),
      )
  private val e2 =
      Event(
          eventId = "e2",
          ownerId = bob.uid,
          title = "Jazz night",
          members = listOf(bob),
          tasks = listOf(t2),
          startDate = start,
          endDate = start.plusHours(4),
      )

  /** `e1` once its ownership went to bob, so that alice can quit it. */
  private val e1WithBobAsOwner = e1.transferOwnership(alice.uid, bob.uid)

  /** `e1` once alice made bob a staff member, who can see and take tasks. */
  private val e1WithBobAsStaff = e1.setRole(alice.uid, bob.uid, Role.STAFF)

  /** A task of `e1` that is not stored yet, owned by bob and assigned to alice. */
  private val t3 =
      Task(
          taskId = "t3",
          eventId = "e1",
          title = "Clean up",
          assignees = listOf(alice),
          ownerId = "bob",
      )

  /** An event that is not stored yet, with the members alice and carla. */
  private val e3 =
      Event(
          eventId = "e3",
          ownerId = alice.uid,
          title = "Closing party",
          members = listOf(alice, carla),
          startDate = start,
          endDate = start.plusHours(3),
      )

  @Before
  fun setUp() {
    tasksRepository = TasksRepositoryLocal()
    eventsRepository = EventsRepositoryLocal(listOf(e1, e2))
    usersRepository = UsersRepositoryLocal(listOf(alice, bob, carla))
    runBlocking {
      tasksRepository.addTask(t1)
      tasksRepository.addTask(t2)
    }
    audioRepository = FakeAudioRepository()
    dataRepository = repositoryWith(usersRepository)
  }

  // ********************************* Helpers ********************************* //

  /** Everything stored, compared as sets because an undo may store an item back at the end. */
  private data class State(val events: Set<Event>, val tasks: Set<Task>, val users: Set<User>)

  private suspend fun snapshot() =
      State(
          listOf("e1", "e2", "e3")
              .mapNotNull { runCatching { eventsRepository.getEvent(it) }.getOrNull() }
              .toSet(),
          listOf("e1", "e2", "e3").flatMap { tasksRepository.getAllTasks(it) }.toSet(),
          listOf("alice", "bob", "carla")
              .mapNotNull { runCatching { usersRepository.getUser(it) }.getOrNull() }
              .toSet(),
      )

  private fun repositoryWith(
      users: UsersRepository = usersRepository,
      tasks: TasksRepository = tasksRepository,
      chatRepository: ChatRepository? = null,
      placedObjects: PlacedObjectsRepository? = PlacedObjectsRepositoryLocal(),
      areas: SiteAreasRepository? = SiteAreasRepositoryLocal(),
      online: Boolean = true,
  ) =
      DataRepositoryLocal(
          mockk<AuthRepository>(),
          tasks,
          eventsRepository,
          users,
          chatRepository,
          audioRepository = audioRepository,
          placedObjectsRepository = placedObjects,
          siteAreasRepository = areas,
          online = { online },
      )

  /** An object placed on the site of [eventId]. */
  private fun placedObject(objectId: String, eventId: String) =
      PlacedObject(
          objectId = objectId,
          eventId = eventId,
          name = "Main stage",
          kind = PlacedObjectKind.STAGE,
          position = LocalPosition(12.0, -4.0),
          widthMeters = 8.0,
          depthMeters = 6.0,
          heightMeters = 3.0,
          rotationDegrees = 90.0,
      )

  /** A placed objects repository that holds two objects of `e1` and one of `e2`. */
  private suspend fun placedObjectsOfBothEvents() =
      PlacedObjectsRepositoryLocal().apply {
        addObject(placedObject("o1", "e1"))
        addObject(placedObject("o2", "e1"))
        addObject(placedObject("o3", "e2"))
      }

  /** A [TasksRepository] that behaves like [delegate], except that every edit fails. */
  private class BrokenTasksRepository(private val delegate: TasksRepository) :
      TasksRepository by delegate {
    override suspend fun editTask(taskId: String, newValue: Task) {
      throw IOException("Connection lost while editing $taskId")
    }
  }

  /** A [TasksRepository] that behaves like [delegate], except that edits after [okEdits] fail. */
  private class TasksRepositoryFailingAfter(
      private val delegate: TasksRepository,
      private val okEdits: Int,
  ) : TasksRepository by delegate {
    private var edits = 0

    override suspend fun editTask(taskId: String, newValue: Task) {
      if (edits++ >= okEdits) throw IOException("Connection lost while editing $taskId")
      delegate.editTask(taskId, newValue)
    }
  }

  /** An events repository that behaves like [delegate], except event edits fail. */
  private class BrokenEventsRepository(private val delegate: EventsRepository) :
      EventsRepository by delegate {
    override suspend fun editEvent(eventId: String, newValue: Event) {
      throw IOException("Connection lost while editing event $eventId")
    }
  }

  /**
   * A [UsersRepository] that behaves like [delegate], except that editing [failingUid] fails like a
   * lost connection. If [staysBroken], every later edit fails too, including the undos.
   */
  private class BrokenUsersRepository(
      private val delegate: UsersRepository,
      private val failingUid: String,
      private val staysBroken: Boolean,
  ) : UsersRepository by delegate {
    private var broken = false

    override suspend fun editUser(uId: String, newValue: User) {
      if (uId == failingUid) broken = true
      if (uId == failingUid || (staysBroken && broken)) {
        throw IOException("Connection lost while editing $uId")
      }
      delegate.editUser(uId, newValue)
    }
  }

  /**
   * Checks that [block] throws exactly [expected] (not a subclass, such as a
   * [DataInconsistencyException] for an [IllegalStateException]) and leaves every repository
   * unchanged.
   */
  private suspend fun <T : Throwable> assertFailsWithoutChanges(
      expected: Class<T>,
      block: suspend () -> Unit,
  ): T {
    val before = snapshot()
    val exception = assertThrows(expected) { runBlocking { block() } }
    assertEquals(expected, exception.javaClass)
    assertEquals(before, snapshot())
    return exception
  }

  /**
   * Runs [operation] while the edit of [failingUid] fails, and checks that the original exception
   * is rethrown and that every write already done is undone.
   */
  private suspend fun assertRollsBack(
      failingUid: String,
      operation: suspend DataRepository.() -> Unit,
  ) {
    dataRepository = repositoryWith(BrokenUsersRepository(usersRepository, failingUid, false))
    assertFailsWithoutChanges(IOException::class.java) { dataRepository.operation() }
  }

  /**
   * Runs [operation] while every task edit fails, a write done after the event's edit, and checks
   * that the original exception is rethrown and that the event's edit is undone.
   */
  private suspend fun assertRollsBackWhenTaskEditFails(
      operation: suspend DataRepository.() -> Unit
  ) {
    dataRepository = repositoryWith(tasks = BrokenTasksRepository(tasksRepository))
    assertFailsWithoutChanges(IOException::class.java) { dataRepository.operation() }
  }

  private suspend fun storeVoiceNoteOnT1() {
    val note = VoiceNote("v1", AUDIO_URL, Duration.ofSeconds(5), start, emptyList())
    tasksRepository.editTask("t1", t1.copy(voiceNote = note))
  }

  /** Adds to e1 a task t4 with a voice note, and returns the URL of its audio file. */
  private suspend fun addT4WithVoiceNote(): String {
    val t4 =
        t3.copy(
            taskId = "t4",
            voiceNote = VoiceNote("v4", T4_AUDIO_URL, Duration.ofSeconds(2), start, emptyList()),
        )
    tasksRepository.addTask(t4)
    eventsRepository.editEvent("e1", e1.addTask(t4))
    return T4_AUDIO_URL
  }

  private suspend fun assertUser(uid: String, joinedEvents: List<String>, tasks: List<String>) {
    val user = usersRepository.getUser(uid)
    assertEquals(joinedEvents, user.joinedEvents)
    assertEquals(tasks, user.tasksAssigned)
  }

  /** Checks the assignees of [taskId], both in the stored task and in its event's copy. */
  private suspend fun assertAssignees(taskId: String, expected: List<String>) {
    val task = tasksRepository.getTask(taskId)
    assertEquals(expected, task.assignees.map { it.uid })
    val copy = eventsRepository.getEvent(task.eventId).tasks.single { it.taskId == taskId }
    assertEquals(expected, copy.assignees.map { it.uid })
  }

  private suspend fun memberIds(eventId: String) =
      eventsRepository.getEvent(eventId).members.map { it.uid }

  private suspend fun taskIds(eventId: String) =
      eventsRepository.getEvent(eventId).tasks.map { it.taskId }

  // ********************************* Constructor ********************************* //

  /** Breaks if a DataRepositoryLocal built without repositories does not start with no data. */
  @Test
  fun defaultRepositories_startEmpty() = runTest {
    val repository = DataRepositoryLocal(mockk<AuthRepository>())

    assertTrue(runCatching { repository.eventsRepository.getEvent("e1") }.isFailure)
    assertTrue(repository.tasksRepository.getAllTasks("e1").isEmpty())
    assertTrue(runCatching { repository.usersRepository.getUser("alice") }.isFailure)
  }

  /** Breaks if DataRepositoryLocal stops defaulting to an in-memory placed objects repository. */
  @Test
  fun defaultPlacedObjectsRepository_isLocal() {
    val repository = DataRepositoryLocal(mockk<AuthRepository>())

    assertTrue(repository.placedObjectsRepository is PlacedObjectsRepositoryLocal)
  }

  // ********************************* addTask ********************************* //

  /**
   * Breaks if adding a task does not store it and link it to its event, owner and assignees, or
   * touches other users or events.
   */
  @Test
  fun addTask_storesTheTaskAndLinksItToItsEventOwnerAndAssignees() = runTest {
    dataRepository.addTask(t3)

    assertEquals(t3, tasksRepository.getTask("t3"))
    assertEquals(listOf("t1", "t3"), taskIds("e1"))
    assertAssignees("t3", listOf("alice"))
    assertUser("alice", listOf("e1"), listOf("t1", "t3"))
    assertUser("bob", listOf("e1", "e2"), listOf("t1", "t2", "t3"))
    assertUser("carla", emptyList(), emptyList())
    assertEquals(listOf("t2"), taskIds("e2"))
  }

  /** Breaks if a task whose owner is also assigned to it appears twice in the owner's tasks. */
  @Test
  fun addTask_withTheOwnerAlsoAssigned_linksItOnce() = runTest {
    dataRepository.addTask(t3.copy(assignees = listOf(bob)))

    assertUser("bob", listOf("e1", "e2"), listOf("t1", "t2", "t3"))
    assertUser("alice", listOf("e1"), listOf("t1"))
  }

  /**
   * Breaks if a task already in its event, already listed by a user or already stored is added
   * again, even partly.
   */
  @Test
  fun addTask_alreadyInTheEventListedOrStored_throwsAndChangesNothing() = runTest {
    assertFailsWithoutChanges(IllegalArgumentException::class.java) {
      dataRepository.addTask(t1.copy(title = "Duplicate"))
    }
    // bob, the owner, already lists t2.
    assertFailsWithoutChanges(IllegalArgumentException::class.java) {
      dataRepository.addTask(t2.copy(eventId = "e1"))
    }
    // Nobody lists t2 and e1 does not contain it, but the tasks repository does: the first write
    // fails, with nothing to undo.
    assertFailsWithoutChanges(IllegalArgumentException::class.java) {
      dataRepository.addTask(t2.copy(eventId = "e1", ownerId = "alice", assignees = listOf(alice)))
    }
  }

  /** Breaks if a task whose event, owner or assignee does not exist is added, even partly. */
  @Test
  fun addTask_unknownEventOrUser_throwsAndChangesNothing() = runTest {
    assertFailsWithoutChanges(NoSuchElementException::class.java) {
      dataRepository.addTask(t3.copy(eventId = "unknown"))
    }
    assertFailsWithoutChanges(NoSuchElementException::class.java) {
      dataRepository.addTask(t3.copy(ownerId = "unknown"))
    }
    assertFailsWithoutChanges(NoSuchElementException::class.java) {
      dataRepository.addTask(t3.copy(assignees = listOf(User("unknown"))))
    }
  }

  /** Breaks if a failed write while adding a task leaves the earlier writes in place. */
  @Test
  fun addTask_failingWrite_isUndone() = runTest {
    // bob, the owner, is edited before alice: the last write fails, then the first user's one.
    assertRollsBack("alice") { addTask(t3) }
    assertRollsBack("bob") { addTask(t3) }
  }

  // ********************************* deleteTask ********************************* //

  /**
   * Breaks if deleting a task leaves it in the repository, its event, its owner or its assignees,
   * or touches another task.
   */
  @Test
  fun deleteTask_removesTheTaskFromTheRepositoryItsEventOwnerAndAssignees() = runTest {
    dataRepository.deleteTask("t1")

    assertThrows(NoSuchElementException::class.java) {
      runBlocking { tasksRepository.getTask("t1") }
    }
    assertTrue(taskIds("e1").isEmpty())
    assertUser("alice", listOf("e1"), emptyList())
    assertUser("bob", listOf("e1", "e2"), listOf("t2"))
    assertEquals(t2, tasksRepository.getTask("t2"))
  }

  /** Breaks if deleting a task leaves its voice note in the storage. */
  @Test
  fun deleteTask_withVoiceNote_deletesItsAudioFile() = runTest {
    storeVoiceNoteOnT1()

    dataRepository.deleteTask("t1")

    assertEquals(listOf(AUDIO_URL), audioRepository.deletions)
  }

  /** Breaks if deleting a task without a voice note touches the storage. */
  @Test
  fun deleteTask_withoutVoiceNote_deletesNoAudioFile() = runTest {
    dataRepository.deleteTask("t1")

    assertTrue(audioRepository.deletions.isEmpty())
  }

  /** Breaks if a task is deleted although its audio file could not be deleted. */
  @Test
  fun deleteTask_audioFileNotDeletable_throwsAndChangesNothing() = runTest {
    storeVoiceNoteOnT1()
    audioRepository.deleteFailure = IOException("Storage unreachable")

    assertFailsWithoutChanges(IOException::class.java) { dataRepository.deleteTask("t1") }
  }

  /**
   * Breaks if the audio file is deleted after the task, whose owner the storage rules must read.
   */
  @Test
  fun deleteTask_withVoiceNote_deletesTheAudioFileBeforeTheTask() = runTest {
    storeVoiceNoteOnT1()
    var taskStillStored = false
    audioRepository.onDelete = {
      taskStillStored = runBlocking { tasksRepository.getAllTasks("e1").any { it.taskId == "t1" } }
    }

    dataRepository.deleteTask("t1")

    assertTrue(taskStillStored)
  }

  /** Breaks if the file is deleted while the task still lists its voice note. */
  @Test
  fun deleteTask_withVoiceNote_storesTheTaskWithoutItBeforeDeletingTheFile() = runTest {
    storeVoiceNoteOnT1()
    var linkedWhenDeleting: Boolean? = null
    audioRepository.onDelete = {
      linkedWhenDeleting = runBlocking { tasksRepository.getTask("t1").voiceNote != null }
    }

    dataRepository.deleteTask("t1")

    assertEquals(false, linkedWhenDeleting)
  }

  /** Breaks if the file is deleted although the task could not be stored without its link. */
  @Test
  fun deleteTask_voiceNoteCannotBeUnlinked_deletesNoFileAndChangesNothing() = runTest {
    storeVoiceNoteOnT1()
    dataRepository = repositoryWith(tasks = BrokenTasksRepository(tasksRepository))

    assertFailsWithoutChanges(IOException::class.java) { dataRepository.deleteTask("t1") }

    assertTrue(audioRepository.deletions.isEmpty())
  }

  /** Breaks if the link is not given back when the file cannot be deleted. */
  @Test
  fun deleteTask_audioFileNotDeletable_givesTheVoiceNoteBack() = runTest {
    storeVoiceNoteOnT1()
    val withNote = tasksRepository.getTask("t1")
    audioRepository.deleteFailure = IOException("Storage unreachable")

    assertThrows(IOException::class.java) { runBlocking { dataRepository.deleteTask("t1") } }

    assertEquals(withNote, tasksRepository.getTask("t1"))
  }

  /** Breaks if a link that cannot be given back goes unreported. */
  @Test
  fun deleteTask_audioFileNotDeletableAndLinkNotGivenBack_throwsDataInconsistency() = runTest {
    storeVoiceNoteOnT1()
    audioRepository.deleteFailure = IOException("Storage unreachable")
    dataRepository = repositoryWith(tasks = TasksRepositoryFailingAfter(tasksRepository, 1))

    val exception =
        assertThrows(DataInconsistencyException::class.java) {
          runBlocking { dataRepository.deleteTask("t1") }
        }

    // The coroutines library may wrap the exception on its way out of runBlocking.
    val causes = generateSequence<Throwable>(exception) { it.cause }
    assertTrue(causes.any { it.message == "Storage unreachable" })
  }

  /** Breaks if a later failure restores a task that lists a voice note whose file is gone. */
  @Test
  fun deleteTask_laterWriteFails_restoresTheTaskWithoutItsVoiceNote() = runTest {
    storeVoiceNoteOnT1()
    dataRepository = repositoryWith(BrokenUsersRepository(usersRepository, "alice", false))

    assertThrows(IOException::class.java) { runBlocking { dataRepository.deleteTask("t1") } }

    assertEquals(t1, tasksRepository.getTask("t1"))
    assertEquals(listOf(AUDIO_URL), audioRepository.deletions)
  }

  /** Breaks if a task cannot be deleted once its owner no longer lists it in their tasks. */
  @Test
  fun deleteTask_ownerNoLongerListingIt_deletesItAnyway() = runTest {
    // alice, the owner of t1, loses it from her tasks when she quits e1.
    eventsRepository.editEvent("e1", e1WithBobAsOwner)
    dataRepository.quitEvent("e1", "alice")

    dataRepository.deleteTask("t1")

    assertTrue(taskIds("e1").isEmpty())
    assertUser("alice", emptyList(), emptyList())
    assertUser("bob", listOf("e1", "e2"), listOf("t2"))
  }

  /**
   * Breaks if an owner who also holds their task is written twice when it is deleted, once as an
   * assignee and once as its owner, or keeps it in their tasks.
   */
  @Test
  fun deleteTask_heldByItsOwner_removesItFromTheOwnerOnce() = runTest {
    dataRepository.joinTask("t1", "alice")
    val users = spyk(usersRepository)

    repositoryWith(users = users).deleteTask("t1")

    coVerify(exactly = 1) { users.editUser("alice", any()) }
    assertUser("alice", listOf("e1"), emptyList())
    assertUser("bob", listOf("e1", "e2"), listOf("t2"))
  }

  /** Breaks if deleting a task that does not exist does not throw or changes any data. */
  @Test
  fun deleteTask_unknownTask_throwsAndChangesNothing() = runTest {
    assertFailsWithoutChanges(NoSuchElementException::class.java) {
      dataRepository.deleteTask("unknown")
    }
  }

  /** Breaks if a failed write while deleting a task leaves the earlier writes in place. */
  @Test
  fun deleteTask_failingWrite_isUndone() = runTest {
    // The assignees are edited before the owner: the owner's write fails last.
    assertRollsBack("bob") { deleteTask("t1") }
    assertRollsBack("alice") { deleteTask("t1") }
  }

  // ********************************* deleteEvent (voice notes) *********************************
  // //

  /** Breaks if deleting an event leaves the voice notes of its tasks in the storage. */
  @Test
  fun deleteEvent_deletesTheAudioFilesOfItsTasks() = runTest {
    storeVoiceNoteOnT1()

    dataRepository.deleteEvent("e1")

    assertEquals(listOf(AUDIO_URL), audioRepository.deletions)
  }

  /** Breaks if the audio files are deleted after the event, whose tasks the storage rules read. */
  @Test
  fun deleteEvent_deletesTheAudioFilesBeforeTheEvent() = runTest {
    storeVoiceNoteOnT1()
    var eventStillStored = false
    audioRepository.onDelete = {
      eventStillStored = runBlocking { runCatching { eventsRepository.getEvent("e1") }.isSuccess }
    }

    dataRepository.deleteEvent("e1")

    assertTrue(eventStillStored)
  }

  /**
   * Breaks if tasks without a voice note get their storage touched, or one with a note is missed.
   */
  @Test
  fun deleteEvent_mixedTasks_deletesOnlyTheAudioFilesThatExist() = runTest {
    storeVoiceNoteOnT1()
    addT4WithVoiceNote()

    dataRepository.deleteEvent("e1")

    assertEquals(listOf(AUDIO_URL, T4_AUDIO_URL).sorted(), audioRepository.deletions.sorted())
  }

  /** Breaks if an event is deleted although an audio file of its tasks could not be deleted. */
  @Test
  fun deleteEvent_audioFileNotDeletable_throwsAndChangesNothing() = runTest {
    storeVoiceNoteOnT1()
    audioRepository.deleteFailure = IOException("Storage unreachable")

    assertFailsWithoutChanges(IOException::class.java) { dataRepository.deleteEvent("e1") }
  }

  /** Breaks if a task keeps a voice note whose file is gone, or loses one whose file exists. */
  @Test
  fun deleteEvent_secondAudioFileNotDeletable_leavesNoLinkToADeletedFile() = runTest {
    storeVoiceNoteOnT1()
    addT4WithVoiceNote()
    audioRepository.onDelete = {
      if (audioRepository.deletions.size == 1) throw IOException("Storage unreachable")
    }

    assertThrows(IOException::class.java) { runBlocking { dataRepository.deleteEvent("e1") } }

    assertEquals(1, audioRepository.deletions.size)
    val deleted = audioRepository.deletions.single()
    val urlsStillListed =
        listOf("t1", "t4").mapNotNull { tasksRepository.getTask(it).voiceNote?.audioUrl }
    assertEquals(listOf(AUDIO_URL, T4_AUDIO_URL).filter { it != deleted }, urlsStillListed)
    assertTrue(runCatching { eventsRepository.getEvent("e1") }.isSuccess)
  }

  // ********************************* chat voice messages ********************************* //

  private val textMessage = ChatMessage("m1", "alice", start, MessageContent.Text("Hello"))
  private val voiceMessage =
      ChatMessage(
          "m2",
          "alice",
          start.plusMinutes(1),
          MessageContent.Voice(
              VoiceNote("v9", CHAT_AUDIO_URL, Duration.ofSeconds(3), start, emptyList())
          ),
      )
  private val storedChat = Chat("chat-1", "e1", messages = listOf(textMessage, voiceMessage))

  /** Stores [storedChat] in e1 and makes the data repository use it. */
  private suspend fun useChatWithVoiceMessage(): ChatRepositoryLocal {
    val chats = ChatRepositoryLocal(listOf(storedChat))
    eventsRepository.editEvent("e1", e1.copy(chatIds = listOf("chat-1")))
    dataRepository = repositoryWith(chatRepository = chats)
    return chats
  }

  /** Breaks if the audio file of a voice message is deleted while the message still links it. */
  @Test
  fun deleteMessage_voiceMessage_deletesTheMessageThenItsAudioFile() = runTest {
    val chats = useChatWithVoiceMessage()
    var messagesWhenDeleting: List<ChatMessage>? = null
    audioRepository.onDelete = {
      messagesWhenDeleting = runBlocking { chats.getChat("chat-1").messages }
    }

    dataRepository.deleteMessage("chat-1", "m2")

    assertEquals(listOf(textMessage), messagesWhenDeleting)
    assertEquals(listOf(CHAT_AUDIO_URL), audioRepository.deletions)
  }

  /** Breaks if deleting a text message touches the storage. */
  @Test
  fun deleteMessage_textMessage_deletesNoAudioFile() = runTest {
    val chats = useChatWithVoiceMessage()

    dataRepository.deleteMessage("chat-1", "m1")

    assertEquals(listOf(voiceMessage), chats.getChat("chat-1").messages)
    assertTrue(audioRepository.deletions.isEmpty())
  }

  /** Breaks if a voice message is lost although its audio file could not be deleted. */
  @Test
  fun deleteMessage_audioFileNotDeletable_putsTheMessageBack() = runTest {
    val chats = useChatWithVoiceMessage()
    audioRepository.deleteFailure = IOException("Storage unreachable")

    assertThrows(IOException::class.java) {
      runBlocking { dataRepository.deleteMessage("chat-1", "m2") }
    }

    assertEquals(storedChat, chats.getChat("chat-1"))
  }

  /** Breaks if deleting a chat leaves the audio of its voice messages in the storage. */
  @Test
  fun deleteChat_deletesTheAudioFilesOfItsVoiceMessages() = runTest {
    useChatWithVoiceMessage()

    dataRepository.deleteChat("chat-1")

    assertEquals(listOf(CHAT_AUDIO_URL), audioRepository.deletions)
  }

  /** Breaks if a file that cannot be deleted fails a deletion that is already done. */
  @Test
  fun deleteChat_audioFileNotDeletable_stillDeletesTheChatAndTheOtherFiles() = runTest {
    val second =
        ChatMessage(
            "m3",
            "alice",
            start.plusMinutes(2),
            MessageContent.Voice(
                VoiceNote("v8", T4_AUDIO_URL, Duration.ofSeconds(3), start, emptyList())
            ),
        )
    val chats = useChatWithVoiceMessage()
    chats.addMessage("chat-1", second)
    audioRepository.onDelete = {
      if (it == CHAT_AUDIO_URL) throw IOException("Storage unreachable")
    }

    dataRepository.deleteChat("chat-1")

    assertEquals(listOf(T4_AUDIO_URL), audioRepository.deletions)
    assertTrue(runCatching { chats.getChat("chat-1") }.isFailure)
  }

  /** Breaks if deleting an event leaves the audio of its chats, or deletes it before the chat. */
  @Test
  fun deleteEvent_deletesTheAudioFilesOfItsChatsAfterTheChats() = runTest {
    val chats = useChatWithVoiceMessage()
    var chatLeftWhenDeleting: Boolean? = null
    audioRepository.onDelete = {
      chatLeftWhenDeleting = runBlocking { runCatching { chats.getChat("chat-1") }.isSuccess }
    }

    dataRepository.deleteEvent("e1")

    assertEquals(listOf(CHAT_AUDIO_URL), audioRepository.deletions)
    assertEquals(false, chatLeftWhenDeleting)
  }

  /** Breaks if a failed event deletion loses a chat message or deletes its audio file. */
  @Test
  fun deleteEvent_laterWriteFails_restoresTheChatAndKeepsItsFiles() = runTest {
    val chats = useChatWithVoiceMessage()
    dataRepository =
        repositoryWith(
            users = BrokenUsersRepository(usersRepository, "bob", staysBroken = false),
            chatRepository = chats,
        )

    assertThrows(IOException::class.java) { runBlocking { dataRepository.deleteEvent("e1") } }

    assertEquals(storedChat, chats.getChat("chat-1"))
    assertTrue(audioRepository.deletions.isEmpty())
  }

  /** Breaks if a message is lost, or a file deleted, when the chat cannot be deleted. */
  @Test
  fun deleteChat_laterWriteFails_keepsTheMessagesAndTheirFiles() = runTest {
    val chats = useChatWithVoiceMessage()
    dataRepository =
        DataRepositoryLocal(
            mockk<AuthRepository>(),
            tasksRepository,
            BrokenEventsRepository(eventsRepository),
            usersRepository,
            chats,
            audioRepository = audioRepository,
        )

    assertThrows(IOException::class.java) { runBlocking { dataRepository.deleteChat("chat-1") } }

    assertEquals(storedChat, chats.getChat("chat-1"))
    assertTrue(audioRepository.deletions.isEmpty())
  }

  /** Breaks if something is deleted or written while the app is offline. */
  @Test
  fun deletions_offline_throwAndChangeNothing() = runTest {
    storeVoiceNoteOnT1()
    val chats = useChatWithVoiceMessage()
    dataRepository = repositoryWith(chatRepository = chats, online = false)

    assertFailsWithoutChanges(IOException::class.java) { dataRepository.deleteTask("t1") }
    assertFailsWithoutChanges(IOException::class.java) { dataRepository.deleteEvent("e1") }
    assertFailsWithoutChanges(IOException::class.java) { dataRepository.deleteChat("chat-1") }
    assertFailsWithoutChanges(IOException::class.java) {
      dataRepository.deleteMessage("chat-1", "m2")
    }

    assertEquals(storedChat, chats.getChat("chat-1"))
    assertTrue(audioRepository.deletions.isEmpty())
  }

  /** Breaks if a file is deleted while the unlink of its note would only be sent later. */
  @Test
  fun deleteTask_changeOfTheTaskStillWaiting_throwsAndChangesNothing() = runTest {
    storeVoiceNoteOnT1()
    // A mock: the real store writes JSON, which a plain unit test cannot.
    val waiting = mockk<PendingChangesStore>()
    every { waiting.changes } returns MutableStateFlow(emptyList())
    every { waiting.isWaiting(any(), any()) } returns false
    every { waiting.isWaiting(any(), "t1") } returns true
    dataRepository =
        DataRepositoryLocal(
            mockk<AuthRepository>(),
            tasksRepository,
            eventsRepository,
            usersRepository,
            audioRepository = audioRepository,
            pendingChanges = waiting,
        )

    assertFailsWithoutChanges(IllegalStateException::class.java) { dataRepository.deleteTask("t1") }

    assertTrue(audioRepository.deletions.isEmpty())
  }

  /** Breaks if cancelling a deletion gives back a link to a file that is being deleted. */
  @OptIn(ExperimentalCoroutinesApi::class)
  @Test
  fun deleteTask_cancelledWhileDeletingTheFile_stillDeletesItAndKeepsItUnlinked() = runTest {
    storeVoiceNoteOnT1()
    val gate = CompletableDeferred<Unit>()
    audioRepository.deleteGate = gate

    val deletion = launch { dataRepository.deleteTask("t1") }
    advanceUntilIdle()
    deletion.cancel()
    gate.complete(Unit)
    deletion.join()

    assertEquals(listOf(AUDIO_URL), audioRepository.deletions)
    // The task is deleted or kept without its note, but never linked to the deleted file.
    assertEquals(null, runCatching { tasksRepository.getTask("t1") }.getOrNull()?.voiceNote)
  }

  // ********************************* createEvent ********************************* //

  /**
   * Breaks if creating an event does not store it and add it to its members, or touches a user who
   * is not a member.
   */
  @Test
  fun createEvent_storesTheEventAndAddsItToItsMembers() = runTest {
    dataRepository.createEvent(e3)

    assertEquals(e3, eventsRepository.getEvent("e3"))
    assertUser("alice", listOf("e1", "e3"), listOf("t1"))
    assertUser("carla", listOf("e3"), emptyList())
    assertUser("bob", listOf("e1", "e2"), listOf("t1", "t2"))
  }

  /** Breaks if event creation does not add every chat linked to the event. */
  @Test
  fun createEvent_addsEveryLinkedChat() = runTest {
    val chatRepository = mockk<ChatRepository>()
    val event = e3.copy(chatIds = listOf("chat-1", "chat-2"))
    dataRepository = repositoryWith(chatRepository = chatRepository)
    coEvery { chatRepository.addChat(any()) } returns Unit

    dataRepository.createEvent(event)

    coVerify(exactly = 1) { chatRepository.addChat(Chat(chatId = "chat-1", eventId = "e3")) }
    coVerify(exactly = 1) { chatRepository.addChat(Chat(chatId = "chat-2", eventId = "e3")) }
  }

  /** Breaks if an event that already has tasks is created, even partly. */
  @Test
  fun createEvent_withTasks_throwsAndChangesNothing() = runTest {
    assertFailsWithoutChanges(IllegalArgumentException::class.java) {
      dataRepository.createEvent(e3.copy(tasks = listOf(t3.copy(eventId = "e3"))))
    }
  }

  /** Breaks if an event whose id is already used is created, even partly. */
  @Test
  fun createEvent_existingId_throwsAndChangesNothing() = runTest {
    assertFailsWithoutChanges(IllegalArgumentException::class.java) {
      dataRepository.createEvent(e3.copy(eventId = "e1", members = listOf(carla)))
    }
  }

  /** Breaks if an event with a member who does not exist is created, even partly. */
  @Test
  fun createEvent_unknownMember_throwsAndChangesNothing() = runTest {
    assertFailsWithoutChanges(NoSuchElementException::class.java) {
      dataRepository.createEvent(e3.removeMember(carla.uid).addMember(User("unknown")))
    }
  }

  /** Breaks if a failed write while creating an event leaves the earlier writes in place. */
  @Test
  fun createEvent_failingWrite_isUndone() = runTest { assertRollsBack("carla") { createEvent(e3) } }

  // ********************************* deleteEvent ********************************* //

  /**
   * Breaks if deleting an event leaves the event or its tasks, keeps them linked to its members, or
   * touches another event.
   */
  @Test
  fun deleteEvent_removesTheEventItsTasksAndUnlinksItsMembers() = runTest {
    dataRepository.deleteEvent("e1")

    assertThrows(NoSuchElementException::class.java) {
      runBlocking { eventsRepository.getEvent("e1") }
    }
    assertTrue(tasksRepository.getAllTasks("e1").isEmpty())
    assertUser("alice", emptyList(), emptyList())
    assertUser("bob", listOf("e2"), listOf("t2"))
    assertEquals(e2, eventsRepository.getEvent("e2"))
    assertEquals(t2, tasksRepository.getTask("t2"))
  }

  /**
   * Breaks if deleting an event keeps one of its tasks, or removes a task from an assignee who is
   * not a member of the event.
   */
  @Test
  fun deleteEvent_withAnAssigneeNotMember_deletesEveryTaskButTheAssigneeKeepsIt() = runTest {
    dataRepository.addTask(t3.copy(assignees = listOf(carla)))

    dataRepository.deleteEvent("e1")

    assertTrue(tasksRepository.getAllTasks("e1").isEmpty())
    assertUser("alice", emptyList(), emptyList())
    assertUser("bob", listOf("e2"), listOf("t2"))
    assertUser("carla", emptyList(), listOf("t3"))
  }

  /** Breaks if deleting an event that does not exist does not throw or changes any data. */
  @Test
  fun deleteEvent_unknownEvent_throwsAndChangesNothing() = runTest {
    assertFailsWithoutChanges(NoSuchElementException::class.java) {
      dataRepository.deleteEvent("unknown")
    }
  }

  /** Breaks if a failed write while deleting an event leaves the earlier writes in place. */
  @Test
  fun deleteEvent_failingWrite_isUndone() = runTest { assertRollsBack("bob") { deleteEvent("e1") } }

  /** Breaks if creating a chat does not store it and link it to its owning event. */
  @Test
  fun createChat_addsTheChatIdToItsEvent() = runTest {
    val chat = Chat("chat-1", "e1", members = listOf(alice.uid, bob.uid))
    val chatRepository = mockk<ChatRepository>()
    dataRepository = repositoryWith(chatRepository = chatRepository)
    coEvery { chatRepository.addChat(chat) } returns Unit

    dataRepository.createChat(chat)

    assertEquals(listOf("e1", "chat-1"), eventsRepository.getEvent("e1").chatIds)
    coVerify(exactly = 1) { chatRepository.addChat(chat) }
  }

  /** Breaks if a failed event update leaves a newly created chat behind. */
  @Test
  fun createChat_failingEventWrite_isUndone() = runTest {
    val chat = Chat("chat-1", "e1", members = listOf(alice.uid, bob.uid))
    val chatRepository = mockk<ChatRepository>()
    eventsRepository = BrokenEventsRepository(EventsRepositoryLocal(listOf(e1, e2)))
    dataRepository = repositoryWith(chatRepository = chatRepository)
    coEvery { chatRepository.addChat(chat) } returns Unit
    coEvery { chatRepository.deleteChat(chat.chatId) } returns Unit

    val exception =
        assertThrows(IOException::class.java) { runBlocking { dataRepository.createChat(chat) } }

    assertEquals("Connection lost while editing event e1", exception.message)
    assertEquals(e1.chatIds, eventsRepository.getEvent("e1").chatIds)
    coVerify(exactly = 1) { chatRepository.addChat(chat) }
    coVerify(exactly = 1) { chatRepository.deleteChat(chat.chatId) }
  }

  /** Breaks if creating a chat accepts a user outside its event. */
  @Test
  fun createChat_rejectsNonMemberBeforeWriting() = runTest {
    val chat = Chat("chat-1", "e1", members = listOf(alice.uid, "outside-event"))
    val chatRepository = mockk<ChatRepository>()
    dataRepository = repositoryWith(chatRepository = chatRepository)

    val exception =
        assertThrows(IllegalArgumentException::class.java) {
          runBlocking { dataRepository.createChat(chat) }
        }

    assertEquals("Every chat member must belong to its event.", exception.message)
    assertEquals(e1.chatIds, eventsRepository.getEvent("e1").chatIds)
    coVerify(exactly = 0) { chatRepository.addChat(any()) }
  }

  /** Breaks if deleting a chat changes another event or leaves its identifier on its own event. */
  @Test
  fun deleteChat_removesTheChatIdFromItsEvent() = runTest {
    val chatRepository = mockk<ChatRepository>()
    val chat = Chat("chat-1", "e1")
    val event = e1.copy(chatIds = listOf("chat-1", "chat-2"))
    eventsRepository = EventsRepositoryLocal(listOf(event, e2))
    dataRepository = repositoryWith(chatRepository = chatRepository)

    coEvery { chatRepository.getChat("chat-1") } returns chat
    coEvery { chatRepository.deleteChat("chat-1") } returns Unit

    dataRepository.deleteChat("chat-1")

    assertEquals(listOf("chat-2"), eventsRepository.getEvent("e1").chatIds)
    assertEquals(e2, eventsRepository.getEvent("e2"))
    coVerify(exactly = 1) { chatRepository.deleteChat("chat-1") }
  }

  /** Breaks if deleteChat does not restore the chat when updating the event fails. */
  @Test
  fun deleteChat_failingEventWrite_isUndone() = runTest {
    val chat = Chat("chat-1", "e1")
    val event = e1.copy(chatIds = listOf("chat-1", "chat-2"))
    val chatRepository = mockk<ChatRepository>()
    eventsRepository = BrokenEventsRepository(EventsRepositoryLocal(listOf(event, e2)))
    dataRepository = repositoryWith(chatRepository = chatRepository)
    coEvery { chatRepository.getChat("chat-1") } returns chat
    coEvery { chatRepository.deleteChat("chat-1") } returns Unit
    coEvery { chatRepository.addChat(chat) } returns Unit

    val exception =
        assertThrows(IOException::class.java) {
          runBlocking { dataRepository.deleteChat("chat-1") }
        }

    assertEquals("Connection lost while editing event e1", exception.message)
    assertEquals(listOf("chat-1", "chat-2"), eventsRepository.getEvent("e1").chatIds)
    coVerify(exactly = 1) { chatRepository.deleteChat("chat-1") }
    coVerify(exactly = 1) { chatRepository.addChat(chat) }
  }

  /** Breaks if deleteChat is available without a configured chat repository. */
  @Test
  fun deleteChat_withoutRepository_throwsIllegalStateException() = runTest {
    val exception =
        assertThrows(IllegalStateException::class.java) {
          runBlocking { dataRepository.deleteChat("chat-1") }
        }

    assertEquals("Chat repository is not configured.", exception.message)
  }

  /** Breaks if deleting an event with no chat IDs tries to delete a chat. */
  @Test
  fun deleteEvent_withNoChatIds_doesNotAccessChatRepository() = runTest {
    val chatRepository = mockk<ChatRepository>()
    eventsRepository = EventsRepositoryLocal(listOf(e1.copy(chatIds = emptyList()), e2))
    dataRepository = repositoryWith(chatRepository = chatRepository)

    dataRepository.deleteEvent("e1")

    assertThrows(NoSuchElementException::class.java) {
      runBlocking { eventsRepository.getEvent("e1") }
    }
    coVerify(exactly = 0) { chatRepository.getChat(any()) }
    coVerify(exactly = 0) { chatRepository.deleteChat(any()) }
  }

  /** Breaks if deleting an event does not delete every chat linked to it. */
  @Test
  fun deleteEvent_deletesEveryLinkedChat() = runTest {
    val chatRepository = mockk<ChatRepository>()
    val event = e1.copy(chatIds = listOf("chat-1", "chat-2"))
    val chats = listOf(Chat("chat-1", "e1"), Chat("chat-2", "e1"))
    eventsRepository = EventsRepositoryLocal(listOf(event, e2))
    dataRepository = repositoryWith(chatRepository = chatRepository)

    chats.forEach { chat ->
      coEvery { chatRepository.getChat(chat.chatId) } returns chat
      coEvery { chatRepository.deleteChat(chat.chatId) } returns Unit
    }

    dataRepository.deleteEvent("e1")

    coVerify(exactly = 1) { chatRepository.deleteChat("chat-1") }
    coVerify(exactly = 1) { chatRepository.deleteChat("chat-2") }
  }

  /**
   * Breaks if deleting an event leaves an object placed on its site, or deletes an object of
   * another event.
   */
  @Test
  fun deleteEvent_deletesTheObjectsPlacedOnItsSiteOnly() = runTest {
    val placedObjects = placedObjectsOfBothEvents()
    dataRepository = repositoryWith(placedObjects = placedObjects)

    dataRepository.deleteEvent("e1")

    assertTrue(placedObjects.getObjects("e1").isEmpty())
    assertEquals(listOf(placedObject("o3", "e2")), placedObjects.getObjects("e2"))
  }

  /**
   * Breaks if a write that fails after the placed objects were deleted does not put them back with
   * the event and its tasks.
   */
  @Test
  fun deleteEvent_failingWrite_putsThePlacedObjectsBack() = runTest {
    val placedObjects = placedObjectsOfBothEvents()
    dataRepository =
        repositoryWith(
            users = BrokenUsersRepository(usersRepository, "bob", false),
            placedObjects = placedObjects,
        )

    assertFailsWithoutChanges(IOException::class.java) { dataRepository.deleteEvent("e1") }

    assertEquals(
        setOf(placedObject("o1", "e1"), placedObject("o2", "e1")),
        placedObjects.getObjects("e1").toSet(),
    )
    assertEquals(listOf(placedObject("o3", "e2")), placedObjects.getObjects("e2"))
  }

  /** An areas repository that holds two areas of `e1` and one of `e2`. */
  private suspend fun areasOfBothEvents() =
      SiteAreasRepositoryLocal().apply {
        addArea(SiteArea("a1", "e1", "Hall"))
        addArea(SiteArea("a2", "e1", "Courtyard"))
        addArea(SiteArea("a3", "e2", "Hall"))
      }

  /** Breaks if deleting an event leaves one of its areas, or deletes an area of another event. */
  @Test
  fun deleteEvent_deletesTheAreasOfItsSiteOnly() = runTest {
    val areas = areasOfBothEvents()
    dataRepository = repositoryWith(areas = areas)

    dataRepository.deleteEvent("e1")

    assertTrue(areas.getAreas("e1").isEmpty())
    assertEquals(listOf(SiteArea("a3", "e2", "Hall")), areas.getAreas("e2"))
  }

  /** Breaks if a write that fails after the areas were deleted does not put them back. */
  @Test
  fun deleteEvent_failingWrite_putsTheAreasBack() = runTest {
    val areas = areasOfBothEvents()
    dataRepository =
        repositoryWith(users = BrokenUsersRepository(usersRepository, "bob", false), areas = areas)

    assertFailsWithoutChanges(IOException::class.java) { dataRepository.deleteEvent("e1") }

    assertEquals(
        setOf(SiteArea("a1", "e1", "Hall"), SiteArea("a2", "e1", "Courtyard")),
        areas.getAreas("e1").toSet(),
    )
  }

  /** Breaks if deleting an event needs an areas repository to be configured. */
  @Test
  fun deleteEvent_withoutAnAreasRepository_stillDeletesTheEvent() = runTest {
    dataRepository = repositoryWith(areas = null)

    dataRepository.deleteEvent("e1")

    assertThrows(NoSuchElementException::class.java) {
      runBlocking { eventsRepository.getEvent("e1") }
    }
  }

  /** Breaks if deleting an event needs a placed objects repository to be configured. */
  @Test
  fun deleteEvent_withoutAPlacedObjectsRepository_stillDeletesTheEvent() = runTest {
    dataRepository = repositoryWith(placedObjects = null)

    dataRepository.deleteEvent("e1")

    assertThrows(NoSuchElementException::class.java) {
      runBlocking { eventsRepository.getEvent("e1") }
    }
    assertTrue(tasksRepository.getAllTasks("e1").isEmpty())
  }

  // ********************************* joinEvent ********************************* //

  /** Breaks if joining an event does not add the user to its members and the event to the user. */
  @Test
  fun joinEvent_addsTheUserToTheMembersAndTheEventToTheUser() = runTest {
    dataRepository.joinEvent("e1", "carla")

    assertEquals(listOf("alice", "bob", "carla"), memberIds("e1"))
    assertUser("carla", listOf("e1"), emptyList())
  }

  /** Breaks if a member can join the same event again, even partly. */
  @Test
  fun joinEvent_alreadyMember_throwsAndChangesNothing() = runTest {
    assertFailsWithoutChanges(IllegalArgumentException::class.java) {
      dataRepository.joinEvent("e1", "bob")
    }
  }

  /** Breaks if joining with an unknown event or user does not throw or changes any data. */
  @Test
  fun joinEvent_unknownEventOrUser_throwsAndChangesNothing() = runTest {
    assertFailsWithoutChanges(NoSuchElementException::class.java) {
      dataRepository.joinEvent("unknown", "carla")
    }
    assertFailsWithoutChanges(NoSuchElementException::class.java) {
      dataRepository.joinEvent("e1", "unknown")
    }
  }

  /** Breaks if a failed write while joining an event leaves the earlier writes in place. */
  @Test
  fun joinEvent_failingWrite_isUndone() = runTest {
    assertRollsBack("carla") { joinEvent("e1", "carla") }
  }

  // ********************************* quitEvent ********************************* //

  /**
   * Breaks if quitting an event leaves the user in its members or its tasks, or also removes them
   * from another event.
   */
  @Test
  fun quitEvent_removesTheUserFromTheMembersAndTheTasksOfThatEventOnly() = runTest {
    dataRepository.quitEvent("e1", "bob")

    assertEquals(listOf("alice"), memberIds("e1"))
    assertAssignees("t1", emptyList())
    assertUser("bob", listOf("e2"), listOf("t2"))
    assertEquals(listOf("bob"), memberIds("e2"))
    assertAssignees("t2", listOf("bob"))
  }

  /** Breaks if leaving an event leaves the user in its private chat. */
  @Test
  fun quitEvent_removesUserFromEventChats() = runTest {
    val chat = Chat("c1", "e1", members = listOf("alice", "bob"))
    val chats = ChatRepositoryLocal(listOf(chat))
    dataRepository = repositoryWith(chatRepository = chats)

    dataRepository.quitEvent("e1", "bob")

    assertEquals(listOf("alice"), chats.getChat("c1").members)
  }

  /** Breaks if kicked users remain in event chats or a failed quit fails to restore chat access. */
  @Test
  fun kickAndFailedQuitUpdateChatMembershipSafely() = runTest {
    val chat = Chat("c1", "e1", members = listOf("alice", "bob"))
    val chats = ChatRepositoryLocal(listOf(chat))
    dataRepository = repositoryWith(chatRepository = chats)

    dataRepository.kickMember("e1", "alice", "bob")

    assertEquals(listOf("alice"), chats.getChat("c1").members)

    dataRepository.joinEvent("e1", "bob")
    chats.addMember("c1", "bob")
    dataRepository =
        repositoryWith(
            users = BrokenUsersRepository(usersRepository, "bob", false),
            chatRepository = chats,
        )
    assertThrows(IOException::class.java) { runBlocking { dataRepository.quitEvent("e1", "bob") } }

    assertEquals(listOf("alice", "bob"), chats.getChat("c1").members)
  }

  /** Breaks if a member assigned to no task changes the event's tasks when quitting it. */
  @Test
  fun quitEvent_notAssignedToItsTasks_leavesTheTasksUnchanged() = runTest {
    dataRepository.joinEvent("e1", "carla")

    dataRepository.quitEvent("e1", "carla")

    assertEquals(listOf("alice", "bob"), memberIds("e1"))
    assertEquals(t1, tasksRepository.getTask("t1"))
    assertAssignees("t1", listOf("bob"))
    assertUser("carla", emptyList(), emptyList())
  }

  /**
   * Breaks if a member who quits loses the ownership of their tasks, or keeps them in their tasks.
   */
  @Test
  fun quitEvent_byATaskOwner_keepsTheOwnerButRemovesTheTaskFromTheirTasks() = runTest {
    eventsRepository.editEvent("e1", e1WithBobAsOwner)
    dataRepository.quitEvent("e1", "alice")

    assertEquals(listOf("bob"), memberIds("e1"))
    assertEquals(listOf("t1"), taskIds("e1"))
    assertEquals("alice", tasksRepository.getTask("t1").ownerId)
    assertUser("alice", emptyList(), emptyList())
  }

  /** Breaks if an event owner can quit or is removed from the event's membership. */
  @Test
  fun quitEvent_byTheEventOwner_throwsAndKeepsTheOwnerAsMember() = runTest {
    assertThrows(IllegalArgumentException::class.java) {
      runBlocking { dataRepository.quitEvent("e1", "alice") }
    }

    assertEquals(listOf("alice", "bob"), memberIds("e1"))
    assertUser("alice", listOf("e1"), listOf("t1"))
  }

  /** Breaks if a user who is not a member can quit the event, even partly. */
  @Test
  fun quitEvent_notMember_throwsAndChangesNothing() = runTest {
    assertFailsWithoutChanges(IllegalArgumentException::class.java) {
      dataRepository.quitEvent("e1", "carla")
    }
  }

  /** Breaks if quitting with an unknown event or user does not throw or changes any data. */
  @Test
  fun quitEvent_unknownEventOrUser_throwsAndChangesNothing() = runTest {
    assertFailsWithoutChanges(NoSuchElementException::class.java) {
      dataRepository.quitEvent("unknown", "bob")
    }
    assertFailsWithoutChanges(NoSuchElementException::class.java) {
      dataRepository.quitEvent("e1", "unknown")
    }
  }

  /**
   * Breaks if a failed user or task write while quitting an event leaves the earlier writes in
   * place.
   */
  @Test
  fun quitEvent_failingWrite_isUndone() = runTest {
    assertRollsBack("bob") { quitEvent("e1", "bob") }
    assertRollsBackWhenTaskEditFails { quitEvent("e1", "bob") }
  }

  // ********************************* kickMember ********************************* //

  /** Breaks if a kick does not clean up like quitEvent, or leaves the role of the kicked member. */
  @Test
  fun kickMember_removesTheMemberAndTheirRoleLikeQuitEvent() = runTest {
    dataRepository.kickMember("e1", "alice", "bob")

    assertEquals(listOf("alice"), memberIds("e1"))
    assertEquals(setOf("alice"), eventsRepository.getEvent("e1").roles.keys)
    assertAssignees("t1", emptyList())
    assertUser("bob", listOf("e2"), listOf("t2"))
  }

  /** Breaks if the owner of an event can be kicked out of it, even by an admin. */
  @Test
  fun kickMember_theEventOwner_throwsAndChangesNothing() = runTest {
    // bob owns e1 and alice is its admin, who has the permission to kick.
    eventsRepository.editEvent("e1", e1WithBobAsOwner)

    assertFailsWithoutChanges(IllegalArgumentException::class.java) {
      dataRepository.kickMember("e1", "alice", "bob")
    }
  }

  /** Breaks if a member whose role cannot kick is still able to kick a lower member. */
  @Test
  fun kickMember_byAMemberWithoutThePermission_throwsAndChangesNothing() = runTest {
    // bob is a staff manager, above carla but without the permission to kick.
    dataRepository.joinEvent("e1", "carla")
    val event = eventsRepository.getEvent("e1")
    eventsRepository.editEvent("e1", event.setRole("alice", "bob", Role.STAFF_MANAGER))

    assertFailsWithoutChanges(IllegalArgumentException::class.java) {
      dataRepository.kickMember("e1", "bob", "carla")
    }
  }

  // ********************************* changeRole ********************************* //

  /**
   * Breaks if a member demoted to visitor keeps the new role from being saved, stays assigned to a
   * task of the event or keeps it in their tasks, or also loses a task of another event.
   */
  @Test
  fun changeRole_toVisitor_unassignsTheMemberFromTheTasksOfThatEventOnly() = runTest {
    eventsRepository.editEvent("e1", e1WithBobAsStaff)

    dataRepository.changeRole("e1", "alice", "bob", Role.VISITOR)

    assertEquals(Role.VISITOR, eventsRepository.getEvent("e1").roleOf("bob"))
    assertEquals(listOf("alice", "bob"), memberIds("e1"))
    assertAssignees("t1", emptyList())
    assertUser("bob", listOf("e1", "e2"), listOf("t2"))
    assertAssignees("t2", listOf("bob"))
  }

  /**
   * Breaks if a demoted member loses the ownership of their tasks, or if a task they own without
   * being assigned to it leaves their tasks.
   */
  @Test
  fun changeRole_toVisitor_keepsTheOwnedTasksButRemovesTheAssignedOnes() = runTest {
    // bob owns e1 and alice is its admin; alice owns t1 and is assigned to t3, owned by bob.
    eventsRepository.editEvent("e1", e1WithBobAsOwner)
    dataRepository.addTask(t3)

    dataRepository.changeRole("e1", "bob", "alice", Role.VISITOR)

    assertAssignees("t3", emptyList())
    assertAssignees("t1", listOf("bob"))
    assertEquals("bob", tasksRepository.getTask("t3").ownerId)
    assertEquals("alice", tasksRepository.getTask("t1").ownerId)
    assertUser("alice", listOf("e1"), listOf("t1"))
  }

  /**
   * Breaks if a role that keeps the task permissions, a promotion or a demotion between staff
   * roles, writes anything else than the role, e.g. unassigns the member from their tasks.
   */
  @Test
  fun changeRole_keepingTheTaskPermissions_onlyWritesTheRole() = runTest {
    // Every task or user write fails, so the role must be the only write.
    dataRepository =
        repositoryWith(
            BrokenUsersRepository(usersRepository, "bob", false),
            BrokenTasksRepository(tasksRepository),
        )

    // bob, a visitor assigned to t1, is promoted to team lead, then demoted to staff.
    listOf(Role.TEAM_LEAD, Role.STAFF).forEach { role ->
      val before = snapshot()
      val event = eventsRepository.getEvent("e1")

      dataRepository.changeRole("e1", "alice", "bob", role)

      assertEquals(event.setRole("alice", "bob", role), eventsRepository.getEvent("e1"))
      assertEquals(before.tasks, snapshot().tasks)
      assertEquals(before.users, snapshot().users)
    }
  }

  /**
   * Breaks if a member can give a role their own role does not allow, e.g. a staff member demoting
   * the owner, someone changing their own role or giving the ownership, or if such an attempt
   * writes anything.
   */
  @Test
  fun changeRole_notAllowed_throwsAndChangesNothing() = runTest {
    eventsRepository.editEvent("e1", e1WithBobAsStaff)

    listOf(
            Triple("bob", "alice", Role.VISITOR),
            Triple("alice", "alice", Role.VISITOR),
            Triple("alice", "bob", Role.OWNER),
            Triple("alice", "carla", Role.VISITOR),
        )
        .forEach { (actorId, userId, role) ->
          assertFailsWithoutChanges(IllegalArgumentException::class.java) {
            dataRepository.changeRole("e1", actorId, userId, role)
          }
        }
  }

  /** Breaks if changing a role in an unknown event does not throw or changes any data. */
  @Test
  fun changeRole_unknownEvent_throwsAndChangesNothing() = runTest {
    assertFailsWithoutChanges(NoSuchElementException::class.java) {
      dataRepository.changeRole("unknown", "alice", "bob", Role.STAFF)
    }
  }

  /**
   * Breaks if a failed task or user write while demoting a member leaves the earlier writes, the
   * new role included, in place.
   */
  @Test
  fun changeRole_toVisitor_failingWrite_isUndone() = runTest {
    eventsRepository.editEvent("e1", e1WithBobAsStaff)

    assertRollsBack("bob") { changeRole("e1", "alice", "bob", Role.VISITOR) }
    assertRollsBackWhenTaskEditFails { changeRole("e1", "alice", "bob", Role.VISITOR) }
  }

  /**
   * Breaks if a demotion whose task write fails and whose event undo fails too is not reported as a
   * DataInconsistencyException.
   */
  @Test
  fun changeRole_toVisitor_failingUndo_throwsDataInconsistencyException() = runTest {
    eventsRepository.editEvent("e1", e1WithBobAsStaff)
    val stored = eventsRepository
    var edits = 0
    // The first edit, the demotion, succeeds; its undo fails.
    eventsRepository =
        object : EventsRepository by stored {
          override suspend fun editEvent(eventId: String, newValue: Event) {
            if (edits++ > 0) throw IOException("Connection lost while undoing $eventId")
            stored.editEvent(eventId, newValue)
          }
        }
    dataRepository = repositoryWith(tasks = BrokenTasksRepository(tasksRepository))

    val thrown = runCatching { dataRepository.changeRole("e1", "alice", "bob", Role.VISITOR) }

    assertTrue(thrown.exceptionOrNull() is DataInconsistencyException)
  }

  // ********************************* joinTask ********************************* //

  /**
   * Breaks if joining a task does not add the user to its assignees, in the task and its event's
   * copy, and the task to the user.
   */
  @Test
  fun joinTask_addsTheUserToTheAssigneesAndTheTaskToTheUser() = runTest {
    dataRepository.joinTask("t1", "carla")

    assertAssignees("t1", listOf("bob", "carla"))
    assertUser("carla", emptyList(), listOf("t1"))
  }

  /** Breaks if an owner joining their own task gets it twice in their tasks. */
  @Test
  fun joinTask_byItsOwner_keepsTheTaskOnceInTheOwnerTasks() = runTest {
    dataRepository.joinTask("t1", "alice")

    assertAssignees("t1", listOf("bob", "alice"))
    assertUser("alice", listOf("e1"), listOf("t1"))
  }

  /** Breaks if an owner who quit their own task does not get it back in their tasks on rejoin. */
  @Test
  fun joinTask_byItsOwnerAfterQuittingIt_addsTheTaskBackToTheOwner() = runTest {
    dataRepository.joinTask("t1", "alice")
    dataRepository.quitTask("t1", "alice")
    assertUser("alice", listOf("e1"), emptyList())

    dataRepository.joinTask("t1", "alice")

    assertAssignees("t1", listOf("bob", "alice"))
    assertUser("alice", listOf("e1"), listOf("t1"))
  }

  /** Breaks if joining a task moves it to another position in its event's tasks. */
  @Test
  fun joinTask_keepsThePositionOfTheTaskInItsEvent() = runTest {
    dataRepository.addTask(t3)

    dataRepository.joinTask("t1", "carla")

    assertEquals(listOf("t1", "t3"), taskIds("e1"))
  }

  /** Breaks if a user can join a task that is already full, even partly. */
  @Test
  fun joinTask_fullTask_throwsAndChangesNothing() = runTest {
    assertFailsWithoutChanges(IllegalStateException::class.java) {
      dataRepository.joinTask("t2", "carla")
    }
  }

  /** Breaks if an assignee can join the same task again, even partly. */
  @Test
  fun joinTask_alreadyAssigned_throwsAndChangesNothing() = runTest {
    assertFailsWithoutChanges(IllegalArgumentException::class.java) {
      dataRepository.joinTask("t1", "bob")
    }
  }

  /** Breaks if joining with an unknown task or user does not throw or changes any data. */
  @Test
  fun joinTask_unknownTaskOrUser_throwsAndChangesNothing() = runTest {
    assertFailsWithoutChanges(NoSuchElementException::class.java) {
      dataRepository.joinTask("unknown", "carla")
    }
    assertFailsWithoutChanges(NoSuchElementException::class.java) {
      dataRepository.joinTask("t1", "unknown")
    }
  }

  /**
   * Breaks if a failed user or task write while joining a task leaves the earlier writes in place.
   */
  @Test
  fun joinTask_failingWrite_isUndone() = runTest {
    assertRollsBack("carla") { joinTask("t1", "carla") }
    assertRollsBackWhenTaskEditFails { joinTask("t1", "carla") }
  }

  // ********************************* quitTask ********************************* //

  /**
   * Breaks if quitting a task leaves the user in its assignees, in the task or its event's copy, or
   * the task in the user's tasks.
   */
  @Test
  fun quitTask_removesTheUserFromTheAssigneesAndTheTaskFromTheUser() = runTest {
    dataRepository.quitTask("t1", "bob")

    assertAssignees("t1", emptyList())
    assertUser("bob", listOf("e1", "e2"), listOf("t2"))
  }

  /** Breaks if quitting a task moves it to another position in its event's tasks. */
  @Test
  fun quitTask_keepsThePositionOfTheTaskInItsEvent() = runTest {
    dataRepository.addTask(t3)

    dataRepository.quitTask("t1", "bob")

    assertEquals(listOf("t1", "t3"), taskIds("e1"))
  }

  /** Breaks if a user who is not assigned can quit the task, even partly. */
  @Test
  fun quitTask_notAssigned_throwsAndChangesNothing() = runTest {
    assertFailsWithoutChanges(IllegalArgumentException::class.java) {
      dataRepository.quitTask("t1", "carla")
    }
  }

  /** Breaks if quitting with an unknown task or user does not throw or changes any data. */
  @Test
  fun quitTask_unknownTaskOrUser_throwsAndChangesNothing() = runTest {
    assertFailsWithoutChanges(NoSuchElementException::class.java) {
      dataRepository.quitTask("unknown", "bob")
    }
    assertFailsWithoutChanges(NoSuchElementException::class.java) {
      dataRepository.quitTask("t1", "unknown")
    }
  }

  /**
   * Breaks if a failed user or task write while quitting a task leaves the earlier writes in place.
   */
  @Test
  fun quitTask_failingWrite_isUndone() = runTest {
    assertRollsBack("bob") { quitTask("t1", "bob") }
    assertRollsBackWhenTaskEditFails { quitTask("t1", "bob") }
  }

  // ********************************* markTaskDone ********************************* //

  /**
   * Breaks if marking a task done writes back the task as the caller had it instead of the latest
   * one, or does not complete it.
   */
  @Test
  fun markTaskDone_completesTheLatestTask() = runTest {
    tasksRepository.editTask("t1", t1.copy(description = "Changed by someone else"))

    dataRepository.markTaskDone("t1", "bob")

    assertEquals(
        t1.copy(description = "Changed by someone else", completed = true),
        tasksRepository.getTask("t1"),
    )
  }

  /** Breaks if a task already done is written again. */
  @Test
  fun markTaskDone_doesNotWriteATaskAlreadyDone() = runTest {
    val tasks = mockk<TasksRepository>()
    coEvery { tasks.getTask("t1") } returns t1.copy(completed = true)

    repositoryWith(tasks = tasks).markTaskDone("t1", "bob")

    coVerify(exactly = 0) { tasks.editTask(any(), any()) }
  }

  /** Breaks if marking a task that does not exist does not throw. */
  @Test
  fun markTaskDone_ofAMissingTask_throws() = runTest {
    assertFailsWithoutChanges(NoSuchElementException::class.java) {
      dataRepository.markTaskDone("missing", "bob")
    }
  }

  // ********************************* Rollback ********************************* //

  /**
   * Breaks if an undo that fails stops the other undos or is not reported as a
   * DataInconsistencyException carrying both failures.
   */
  @Test
  fun failingUndo_throwsDataInconsistencyExceptionAfterRunningTheOtherUndos() = runTest {
    dataRepository = repositoryWith(BrokenUsersRepository(usersRepository, "alice", true))

    val thrown = runCatching { dataRepository.addTask(t3) }.exceptionOrNull()

    assertTrue(thrown is DataInconsistencyException)
    // When assertions are enabled, as in tests, the coroutines stack trace recovery can rethrow a
    // copy of the exception thrown in withContext, whose cause is the original one.
    val exception = thrown!!.cause as? DataInconsistencyException ?: thrown
    assertTrue(exception.cause is IOException)
    assertEquals(1, exception.suppressed.size)
    assertTrue(exception.suppressed.single() is IOException)
    assertTrue(tasksRepository.getAllTasks("e1").none { it.taskId == "t3" })
    assertEquals(e1, eventsRepository.getEvent("e1"))
  }

  private companion object {
    const val AUDIO_URL = "https://fake/t1/1.m4a"
    const val T4_AUDIO_URL = "https://fake/t4/1.m4a"
    const val CHAT_AUDIO_URL = "https://fake/chat-1/1.m4a"
  }
}
