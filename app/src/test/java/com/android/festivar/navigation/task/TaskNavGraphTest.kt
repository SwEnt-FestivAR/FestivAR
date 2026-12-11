// Co-authored-by: Copilot App
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
package com.android.festivar.navigation.task

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.authentication.AuthRepository
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.model.task.Task
import com.android.festivar.model.task.TasksRepositoryLocal
import com.android.festivar.model.task.TasksRepositoryProvider
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepositoryLocal
import com.android.festivar.navigation.AppScreens
import com.android.festivar.navigation.TaskOrigin
import com.android.festivar.ui.components.map.FullScreenMapTestTags
import com.android.festivar.ui.components.map.MapCardTestTags
import com.android.festivar.ui.components.map.MapStateScreenTestTags
import com.android.festivar.ui.components.states.EmptyStateCardTestTags
import com.android.festivar.ui.task.TaskFormTags
import com.android.festivar.ui.task.details.FakeAudioRepository
import com.android.festivar.ui.task.details.FakeVoicePlayer
import com.android.festivar.ui.task.details.FakeVoiceRecorder
import com.android.festivar.ui.task.details.TaskDetailsScreenTestTags
import com.android.festivar.ui.task.details.VoiceNoteServices
import com.android.festivar.ui.task.location.TaskLocationScreenTestTags
import com.android.festivar.ui.task.mytasks.MyTasksScreenTestTags
import com.android.festivar.ui.theme.AppTheme
import com.android.festivar.ui.voicenote.VoiceNoteRecordTestTags
import com.google.firebase.auth.FirebaseUser
import io.mockk.every
import io.mockk.mockk
import java.time.ZonedDateTime
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

// How long a test waits for the screen or the back stack to settle
private const val UI_TIMEOUT_MS = 5_000L

/**
 * The create and edit task routes, opened through the navigation graph with a fake signed-in user:
 * a new task opens its details and back skips the form.
 */
@RunWith(AndroidJUnit4::class)
class TaskNavGraphTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val overviewRoute = "${AppScreens.TaskOverview.name}/{eventId}"
  private val detailsRoute = "${AppScreens.TaskDetails.name}/{taskId}?from={from}"

  private val repository = TasksRepositoryLocal()

  @Before
  fun setUp() {
    TasksRepositoryProvider.repository = repository
  }

  @After
  fun tearDown() {
    TasksRepositoryProvider.reset()
  }

  // The create route saves through the data repository, which also adds the task to its event and
  // to its owner: both must exist, and the task lands in the same [repository] as the edit route.
  private fun dataRepository(
      authRepository: AuthRepository,
      ownerTasks: List<String> = emptyList(),
  ): DataRepositoryLocal {
    val owner = User("owner-1", joinedEvents = listOf("event-1"), tasksAssigned = ownerTasks)
    val start = ZonedDateTime.now().plusDays(1)
    val event =
        Event(
            eventId = "event-1",
            ownerId = owner.uid,
            title = "Summer festival",
            members = listOf(owner),
            startDate = start,
            endDate = start.plusDays(2),
        )
    return DataRepositoryLocal(
        authRepository = authRepository,
        tasksRepository = repository,
        eventsRepository = EventsRepositoryLocal(listOf(event)),
        usersRepository = UsersRepositoryLocal(listOf(owner)),
    )
  }

  private fun openCreateTaskRoute(authRepository: AuthRepository) {
    composeTestRule.setContent {
      AppTheme {
        val navController = rememberNavController()
        NavHost(navController, startDestination = AppScreens.createTask("event-1")) {
          taskGraph(navController, dataRepository(authRepository))
        }
      }
    }
    composeTestRule.onNodeWithTag(TaskFormTags.TITLE_FIELD).performTextInput("Run power to stage")
    composeTestRule.onNodeWithTag(TaskFormTags.SUBMIT_BUTTON).performClick()
  }

  /** Breaks if creating a task from the route does not assign the signed-in user as its owner. */
  @Test
  fun createTaskRoute_makesTheSignedInUserTheOwnerOfTheTask() {
    // Relaxed: the details that open after the save read the user's name and email too
    val user = mockk<FirebaseUser>(relaxed = true) { every { uid } returns "owner-1" }
    openCreateTaskRoute(FakeAuthRepository(currentUser = user))
    composeTestRule.waitUntil(timeoutMillis = UI_TIMEOUT_MS) {
      runBlocking { repository.getAllTasks("event-1") }.isNotEmpty()
    }

    val saved = runBlocking { repository.getAllTasks("event-1") }.single()
    assertEquals("owner-1", saved.ownerId)
    assertEquals("event-1", saved.eventId)
  }

  /** Breaks if a signed-out user can still open the Create task screen. */
  @Test
  fun createTaskRoute_withNobodySignedIn_sendsTheUserToTheLogin() {
    lateinit var navController: NavHostController
    val authRepository = FakeAuthRepository(currentUser = null)
    composeTestRule.setContent {
      AppTheme {
        navController = rememberNavController()
        NavHost(navController, startDestination = AppScreens.createTask("event-1")) {
          composable(AppScreens.Login.name) {}
          taskGraph(navController, dataRepository(authRepository))
        }
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(TaskFormTags.TITLE_FIELD).assertDoesNotExist()
    assertEquals(AppScreens.Login.name, navController.currentDestination?.route)
  }

  /**
   * Breaks if signing out on the Create task screen leaves the form on screen, so it can be saved.
   */
  @Test
  fun createTaskRoute_whenTheUserSignsOutOnTheScreen_sendsTheUserToTheLoginAndRemovesTheForm() {
    lateinit var navController: NavHostController
    val authRepository =
        FakeAuthRepository(
            currentUser = mockk<FirebaseUser>(relaxed = true) { every { uid } returns "owner-1" }
        )
    composeTestRule.setContent {
      AppTheme {
        navController = rememberNavController()
        NavHost(navController, startDestination = AppScreens.createTask("event-1")) {
          composable(AppScreens.Login.name) {}
          taskGraph(navController, dataRepository(authRepository))
        }
      }
    }
    composeTestRule.onNodeWithTag(TaskFormTags.TITLE_FIELD).performTextInput("Run power to stage")

    composeTestRule.runOnUiThread { authRepository.setCurrentUser(null) }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(TaskFormTags.TITLE_FIELD).assertDoesNotExist()
    assertEquals(AppScreens.Login.name, navController.currentDestination?.route)
    composeTestRule.onNodeWithTag(TaskFormTags.SUBMIT_BUTTON).assertDoesNotExist()
  }

  // The [route] is opened on top of [start], a blank "start" screen by default, to see where
  // leaving goes back to.
  private fun openOnTopOfStart(
      route: String,
      authRepository: AuthRepository,
      ownerTasks: List<String> = emptyList(),
      voiceNoteServices: () -> VoiceNoteServices? = { null },
      start: String = "start",
  ): NavHostController {
    lateinit var navController: NavHostController
    composeTestRule.setContent {
      AppTheme {
        navController = rememberNavController()
        NavHost(navController, startDestination = start) {
          composable("start") {}
          taskGraph(navController, dataRepository(authRepository, ownerTasks), voiceNoteServices)
        }
      }
    }
    composeTestRule.runOnIdle { navController.navigate(route) }
    composeTestRule.waitForIdle()
    return navController
  }

  private fun signedInAs(userId: String): AuthRepository {
    // Relaxed: the task details read the user's name and email too
    val user = mockk<FirebaseUser>(relaxed = true) { every { uid } returns userId }
    return FakeAuthRepository(currentUser = user)
  }

  private fun hasRecordButton() =
      composeTestRule
          .onAllNodesWithTag(VoiceNoteRecordTestTags.VOICE_NOTE_RECORD)
          .fetchSemanticsNodes()
          .isNotEmpty()

  private fun openDetailsOfATaskOfTheUser(voiceNoteServices: () -> VoiceNoteServices?) {
    runBlocking {
      repository.addTask(
          Task(taskId = "task-1", eventId = "event-1", title = "Run power", ownerId = "owner-1")
      )
    }
    // The details read the name and the email of the user too
    val user =
        mockk<FirebaseUser> {
          every { uid } returns "owner-1"
          every { displayName } returns "Owner"
          every { email } returns "owner@festivar.ch"
        }
    val auth = FakeAuthRepository(currentUser = user)
    openOnTopOfStart(AppScreens.taskDetails("task-1"), auth, voiceNoteServices = voiceNoteServices)
    composeTestRule.waitUntil(timeoutMillis = UI_TIMEOUT_MS) {
      composeTestRule
          .onAllNodesWithTag(TaskDetailsScreenTestTags.TITLE)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
  }

  // The details of a task of "event-1", opened as [userId], who is a member of the event.
  private fun openDetailsOf(task: Task, userId: String): NavHostController {
    runBlocking { repository.addTask(task) }
    val user =
        mockk<FirebaseUser> {
          every { uid } returns userId
          every { displayName } returns "Member"
          every { email } returns "member@festivar.ch"
        }
    val owner = User("owner-1", joinedEvents = listOf("event-1"))
    val member = User("member-1", joinedEvents = listOf("event-1"))
    val start = ZonedDateTime.now().plusDays(1)
    val event =
        Event(
                eventId = "event-1",
                ownerId = owner.uid,
                title = "Summer festival",
                members = listOf(owner),
                startDate = start,
                endDate = start.plusDays(2),
            )
            // A visitor cannot see tasks: the member is staff, who can
            .addMember(member)
            .let { it.copy(roles = it.roles + (member.uid to Role.STAFF)) }
    val dataRepository =
        DataRepositoryLocal(
            authRepository = FakeAuthRepository(currentUser = user),
            tasksRepository = repository,
            eventsRepository = EventsRepositoryLocal(listOf(event)),
            usersRepository = UsersRepositoryLocal(listOf(owner, member)),
        )
    lateinit var navController: NavHostController
    composeTestRule.setContent {
      AppTheme {
        navController = rememberNavController()
        NavHost(navController, startDestination = AppScreens.taskDetails(task.taskId)) {
          taskGraph(navController, dataRepository)
        }
      }
    }
    return navController
  }

  private fun waitForTaskMapRoute(navController: NavHostController) {
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      navController.currentBackStackEntry?.destination?.route ==
          "${AppScreens.TaskMap.name}/{taskId}"
    }
  }

  private fun waitForTaskDetailsRoute(navController: NavHostController) {
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      navController.currentBackStackEntry?.destination?.route ==
          "${AppScreens.TaskDetails.name}/{taskId}?from={from}"
    }
  }

  private fun locatedTask(location: Location?) =
      Task(
          taskId = "task-1",
          eventId = "event-1",
          title = "Run power",
          ownerId = "owner-1",
          location = location,
      )

  private fun tapTheMapOfTheCard() {
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      // The icon is merged into the clickable card, so only the unmerged tree has it as a node.
      composeTestRule
          .onAllNodesWithTag(MapCardTestTags.OPEN_MAP, useUnmergedTree = true)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    composeTestRule.onNodeWithTag(MapCardTestTags.OPEN_MAP, useUnmergedTree = true).performClick()
  }

  /**
   * Breaks if tapping the map card of a task with a location does not open the full map of that
   * task, or if its back button does not return to the details of the task.
   */
  @Test
  fun mapCard_opensTheFullMapAndBackReturnsToTheDetails() {
    val navController =
        openDetailsOf(locatedTask(Location("Stage", GeoPosition(46.52, 6.56))), "owner-1")

    tapTheMapOfTheCard()
    waitForTaskMapRoute(navController)

    assertEquals("task-1", navController.currentBackStackEntry?.arguments?.getString("taskId"))
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule
          .onAllNodesWithTag(FullScreenMapTestTags.BACK_BUTTON)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    composeTestRule.onNodeWithTag(FullScreenMapTestTags.BACK_BUTTON).performClick()
    waitForTaskDetailsRoute(navController)
  }

  /** Breaks if double tapping the back button of the full map also leaves the task details. */
  @Test
  fun taskMapRoute_doubleTapBackPopsOnlyOnce() {
    val navController =
        openDetailsOf(locatedTask(Location("Stage", GeoPosition(46.52, 6.56))), "owner-1")
    tapTheMapOfTheCard()
    waitForTaskMapRoute(navController)
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule
          .onAllNodesWithTag(FullScreenMapTestTags.BACK_BUTTON)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    composeTestRule.waitForIdle()

    composeTestRule.mainClock.autoAdvance = false
    composeTestRule.onNodeWithTag(FullScreenMapTestTags.BACK_BUTTON).performClick()
    composeTestRule.mainClock.advanceTimeBy(100L)
    composeTestRule.onNodeWithTag(FullScreenMapTestTags.BACK_BUTTON).performClick()
    composeTestRule.mainClock.autoAdvance = true
    composeTestRule.waitForIdle()

    assertEquals(
        "${AppScreens.TaskDetails.name}/{taskId}?from={from}",
        navController.currentBackStackEntry?.destination?.route,
    )
  }

  /** Breaks if a member who is not the owner of the task cannot open the full map. */
  @Test
  fun mapCard_opensTheFullMapForAMemberWhoIsNotTheOwner() {
    val navController =
        openDetailsOf(locatedTask(Location("Stage", GeoPosition(46.52, 6.56))), "member-1")

    tapTheMapOfTheCard()
    waitForTaskMapRoute(navController)

    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule
          .onAllNodesWithTag(FullScreenMapTestTags.BACK_BUTTON)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
  }

  /**
   * Breaks if "Pin it" on the details of a task without a location does not open the position
   * screen of that task, or if its back button does not return to the details.
   */
  @Test
  fun pinIt_opensTheTaskLocationScreenAndBackReturnsToTheDetails() {
    val navController = openDetailsOf(locatedTask(null), "owner-1")
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule
          .onAllNodesWithTag(EmptyStateCardTestTags.ACTION)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }

    composeTestRule.onNodeWithTag(EmptyStateCardTestTags.ACTION).performClick()

    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule
          .onAllNodesWithTag(TaskLocationScreenTestTags.BACK)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    assertEquals(
        "${AppScreens.TaskLocation.name}/{taskId}",
        navController.currentBackStackEntry?.destination?.route,
    )
    assertEquals("task-1", navController.currentBackStackEntry?.arguments?.getString("taskId"))
    composeTestRule.onNodeWithTag(TaskLocationScreenTestTags.BACK).performClick()
    waitForTaskDetailsRoute(navController)
  }

  /**
   * Breaks if the map route of a task without a location shows a map of nowhere, or leaves without
   * a word instead of explaining, and keeps the user from going back to the details.
   */
  @Test
  fun taskMapRoute_withoutLocationExplainsAndBackReturnsToTheDetails() {
    val navController = openDetailsOf(locatedTask(null), "owner-1")
    composeTestRule.waitForIdle()
    composeTestRule.runOnIdle { navController.navigate(AppScreens.taskMap("task-1")) }
    waitForTaskMapRoute(navController)

    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule
          .onAllNodesWithTag(MapStateScreenTestTags.ERROR)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    composeTestRule.onNodeWithTag(FullScreenMapTestTags.BACK_BUTTON).assertDoesNotExist()
    composeTestRule.onNodeWithTag(MapStateScreenTestTags.BACK_BUTTON).performClick()

    waitForTaskDetailsRoute(navController)
  }

  /** Breaks if the details route does not give its screen the services of the voice note. */
  @Test
  fun taskDetailsRoute_givesTheVoiceNoteItsServices() {
    var built = 0
    openDetailsOfATaskOfTheUser {
      built++
      VoiceNoteServices(FakeVoiceRecorder(), FakeAudioRepository(), FakeVoicePlayer())
    }

    composeTestRule.waitUntil(timeoutMillis = UI_TIMEOUT_MS) { hasRecordButton() }
    assertEquals(1, built)
  }

  /** Breaks if the owner can record on a route that was given no services. */
  @Test
  fun taskDetailsRoute_withoutServices_hasNoRecordButton() {
    openDetailsOfATaskOfTheUser { null }

    assertTrue(!hasRecordButton())
  }

  /** Breaks if back from the form does not return to the task overview that opened it. */
  @Test
  fun createTaskRoute_backButton_returnsToTheTaskOverview() {
    val navController = openCreateTaskFromTheOverview()

    composeTestRule.onNodeWithTag(TaskFormTags.BACK_BUTTON).performClick()
    composeTestRule.waitForIdle()

    assertEquals(overviewRoute, navController.currentBackStackEntry?.destination?.route)
    composeTestRule.onNodeWithTag(TaskFormTags.TITLE_FIELD).assertDoesNotExist()
  }

  /**
   * Breaks if back from a form opened twice by a double tap on Add task shows the other copy of the
   * form instead of the task overview.
   */
  @Test
  fun createTaskRoute_backFromAFormOpenedTwice_landsOnTheOverview() {
    val navController = openCreateTaskTwiceFromTheOverview()

    composeTestRule.onNodeWithTag(TaskFormTags.BACK_BUTTON).performClick()
    composeTestRule.waitForIdle()

    assertEquals(overviewRoute, navController.currentBackStackEntry?.destination?.route)
    composeTestRule.onNodeWithTag(TaskFormTags.TITLE_FIELD).assertDoesNotExist()
  }

  // The form opened twice, as a double tap on Add task does: [overview, form, form].
  private fun openCreateTaskTwiceFromTheOverview(): NavHostController {
    val navController = openCreateTaskFromTheOverview()
    composeTestRule.runOnIdle { navController.navigate(AppScreens.createTask("event-1")) }
    composeTestRule.waitUntil(timeoutMillis = UI_TIMEOUT_MS) {
      navController.previousBackStackEntry?.destination?.route ==
          "${AppScreens.CreateTask.name}/{eventId}"
    }
    return navController
  }

  // The form opened from the real task overview of the event, as Add task does: [overview, form].
  private fun openCreateTaskFromTheOverview(): NavHostController {
    val navController =
        openOnTopOfStart(
            AppScreens.createTask("event-1"),
            signedInAs("owner-1"),
            start = AppScreens.taskOverview("event-1"),
        )
    composeTestRule.waitUntil(timeoutMillis = UI_TIMEOUT_MS) {
      composeTestRule.onAllNodesWithTag(TaskFormTags.TITLE_FIELD).fetchSemanticsNodes().isNotEmpty()
    }
    return navController
  }

  // Creates a task on the form opened from the overview, and waits for the details that open.
  private fun createATaskAndWaitForItsDetails(
      navController: NavHostController = openCreateTaskFromTheOverview()
  ): NavHostController {
    composeTestRule.onNodeWithTag(TaskFormTags.TITLE_FIELD).performTextInput("Run power to stage")
    composeTestRule.onNodeWithTag(TaskFormTags.SUBMIT_BUTTON).performClick()
    composeTestRule.waitUntil(timeoutMillis = UI_TIMEOUT_MS) {
      navController.currentBackStackEntry?.destination?.route == detailsRoute
    }
    composeTestRule.waitUntil(timeoutMillis = UI_TIMEOUT_MS) {
      composeTestRule
          .onAllNodesWithTag(TaskDetailsScreenTestTags.TITLE)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    return navController
  }

  /**
   * Breaks if saving a new task does not open the details of the task that was stored (it returns
   * to the previous screen, or opens the details with another id).
   */
  @Test
  fun createTaskRoute_afterTheTaskIsCreated_opensTheDetailsOfThatTask() {
    val navController = createATaskAndWaitForItsDetails()

    val saved = runBlocking { repository.getAllTasks("event-1") }.single()
    val arguments = navController.currentBackStackEntry?.arguments
    assertEquals(saved.taskId, arguments?.getString("taskId"))
    assertEquals(TaskOrigin.EVENT.name, arguments?.getString("from"))
    assertEquals("owner-1", saved.ownerId)
    composeTestRule
        .onNodeWithTag(TaskDetailsScreenTestTags.TITLE)
        .assertTextEquals("Run power to stage")
  }

  // Checks that the entry under the details is the task overview, and that going back lands on it
  // with no form left, whatever [goBack] does.
  private fun assertBackFromTheDetailsLandsOnTheOverview(
      navController: NavHostController,
      goBack: () -> Unit,
  ) {
    assertEquals(overviewRoute, navController.previousBackStackEntry?.destination?.route)

    goBack()
    composeTestRule.waitForIdle()

    assertEquals(overviewRoute, navController.currentBackStackEntry?.destination?.route)
    composeTestRule.onNodeWithTag(TaskFormTags.TITLE_FIELD).assertDoesNotExist()
  }

  /**
   * Breaks if back from the details of a new task returns to the form, or does not land on the task
   * overview.
   */
  @Test
  fun createTaskRoute_backFromTheDetailsOfTheNewTask_landsOnTheOverviewNotTheForm() {
    val navController = createATaskAndWaitForItsDetails()

    assertBackFromTheDetailsLandsOnTheOverview(navController) {
      composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.BACK_BUTTON).performClick()
    }
  }

  /**
   * Breaks if the system back from the details of a new task returns to the form, or does not land
   * on the task overview.
   */
  @Test
  fun createTaskRoute_systemBackFromTheDetailsOfTheNewTask_landsOnTheOverviewNotTheForm() {
    val navController = createATaskAndWaitForItsDetails()

    assertBackFromTheDetailsLandsOnTheOverview(navController) { Espresso.pressBack() }
  }

  /**
   * Breaks if a form opened twice by a double tap on Add task leaves a copy of it under the details
   * of the new task, so back from the details returns to an empty form.
   */
  @Test
  fun createTaskRoute_aFormOpenedTwiceLeavesNoFormUnderTheNewTask() {
    val navController = openCreateTaskTwiceFromTheOverview()

    createATaskAndWaitForItsDetails(navController)

    assertBackFromTheDetailsLandsOnTheOverview(navController) {
      composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.BACK_BUTTON).performClick()
    }
  }

  // Opens the edit of task "t1", owned by the signed-in "owner-1", once its form is loaded.
  private fun openEditTaskOnTopOfStart(): NavHostController {
    runBlocking { repository.addTask(Task("t1", "event-1", "Old title", ownerId = "owner-1")) }
    val navController = openOnTopOfStart(AppScreens.editTask("t1"), signedInAs("owner-1"))
    composeTestRule.waitUntil(timeoutMillis = UI_TIMEOUT_MS) {
      composeTestRule.onAllNodesWithTag(TaskFormTags.TITLE_FIELD).fetchSemanticsNodes().isNotEmpty()
    }
    return navController
  }

  /**
   * Breaks if saving the edit route does not store the new title of task t1, or does not go back to
   * the previous screen.
   */
  @Test
  fun editTaskRoute_afterTheEditIsSaved_returnsToThePreviousScreen() {
    val navController = openEditTaskOnTopOfStart()

    composeTestRule.onNodeWithTag(TaskFormTags.TITLE_FIELD).performTextReplacement("New title")
    composeTestRule.onNodeWithTag(TaskFormTags.SUBMIT_BUTTON).performClick()
    composeTestRule.waitUntil(timeoutMillis = UI_TIMEOUT_MS) {
      navController.currentBackStackEntry?.destination?.route == "start"
    }
    assertEquals("New title", runBlocking { repository.getTask("t1") }.title)
  }

  /**
   * Breaks if the details route opened from My tasks does not show the task, or loses its MY_TASKS
   * origin argument.
   */
  @Test
  fun taskDetailsRoute_fromMyTasks_opensTheDetailsAndKeepsTheOrigin() {
    runBlocking { repository.addTask(Task("t1", "event-1", "Old title", ownerId = "owner-1")) }
    val user = mockk<FirebaseUser>(relaxed = true) { every { uid } returns "owner-1" }
    val authRepository = FakeAuthRepository(currentUser = user)
    lateinit var navController: NavHostController
    composeTestRule.setContent {
      AppTheme {
        navController = rememberNavController()
        NavHost(
            navController,
            startDestination = AppScreens.taskDetails("t1", TaskOrigin.MY_TASKS),
        ) {
          // The details read the event of the task, where the user's role lets them see it.
          taskGraph(navController, dataRepository(authRepository))
        }
      }
    }

    composeTestRule.waitUntil(timeoutMillis = UI_TIMEOUT_MS) {
      composeTestRule
          .onAllNodesWithTag(TaskDetailsScreenTestTags.TITLE)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    assertEquals(
        TaskOrigin.MY_TASKS.name,
        navController.currentBackStackEntry?.arguments?.getString("from"),
    )
  }

  /** Breaks if a signed-out task details route does not use its navigator to reach login. */
  @Test
  fun taskDetailsRoute_withNobodySignedIn_sendsTheUserToLogin() {
    val authRepository = FakeAuthRepository(currentUser = null)
    lateinit var navController: NavHostController
    composeTestRule.setContent {
      AppTheme {
        navController = rememberNavController()
        NavHost(navController, startDestination = "start") {
          composable("start") {}
          composable(AppScreens.Login.name) {}
          taskGraph(navController, dataRepository(authRepository))
        }
      }
    }

    composeTestRule.runOnIdle { navController.navigate(AppScreens.taskDetails("task-1")) }
    composeTestRule.waitForIdle()

    assertEquals(AppScreens.Login.name, navController.currentDestination?.route)
    assertTrue(navController.previousBackStackEntry == null)
  }

  /**
   * Breaks if back from an unchanged edit form does not return to the previous screen, or saves the
   * task.
   */
  @Test
  fun editTaskRoute_back_returnsToThePreviousScreen() {
    val navController = openEditTaskOnTopOfStart()

    composeTestRule.onNodeWithTag(TaskFormTags.BACK_BUTTON).performClick()
    composeTestRule.waitForIdle()

    assertEquals("start", navController.currentBackStackEntry?.destination?.route)
    assertEquals("Old title", runBlocking { repository.getTask("t1") }.title)
  }

  /**
   * Breaks if the My tasks route stops showing the signed-in user's tasks, if a tapped row stops
   * opening the details of that task as opened from My tasks, or if the arrow or the system back of
   * the details stops returning to My tasks.
   */
  @Test
  fun myTasksRoute_aRowOpensItsTaskDetailsAndBackReturns() {
    val owner = User("owner-1")
    runBlocking {
      repository.addTask(
          Task(
              "t1",
              "event-1",
              "Run power to stage",
              assignees = listOf(owner),
              ownerId = owner.uid,
          )
      )
    }
    // Relaxed: the task details read the user's name and email too
    val user = mockk<FirebaseUser>(relaxed = true) { every { uid } returns owner.uid }
    val navController =
        openOnTopOfStart(
            AppScreens.MyTasks.name,
            FakeAuthRepository(currentUser = user),
            ownerTasks = listOf("t1"),
        )
    val route = { navController.currentBackStackEntry?.destination?.route }
    // Waits for the row, taps it, and checks the details of t1 opened
    val openTheTask = {
      composeTestRule.waitUntil(timeoutMillis = UI_TIMEOUT_MS) {
        composeTestRule
            .onAllNodesWithTag(MyTasksScreenTestTags.row("t1"))
            .fetchSemanticsNodes()
            .isNotEmpty()
      }
      composeTestRule.onNodeWithTag(MyTasksScreenTestTags.row("t1")).performClick()
      composeTestRule.waitForIdle()
      assertEquals(detailsRoute, route())
      val arguments = navController.currentBackStackEntry?.arguments
      assertEquals("t1", arguments?.getString("taskId"))
      assertEquals(TaskOrigin.MY_TASKS.name, arguments?.getString("from"))
    }

    openTheTask()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.BACK_BUTTON).performClick()
    composeTestRule.waitForIdle()
    assertEquals(AppScreens.MyTasks.name, route())

    openTheTask()
    Espresso.pressBack()
    composeTestRule.waitForIdle()
    assertEquals(AppScreens.MyTasks.name, route())
  }

  // The details of task "t1" of the signed-in "owner-1", under a tester that can rebuild them from
  // their saved state as a rotation does, then the edit form opened from their menu.
  private fun editTaskOpenedFromItsDetails():
      Pair<StateRestorationTester, () -> NavHostController> {
    runBlocking { repository.addTask(Task("t1", "event-1", "Old title", ownerId = "owner-1")) }
    val dataRepository = dataRepository(signedInAs("owner-1"))
    val tester = StateRestorationTester(composeTestRule)
    lateinit var navController: NavHostController
    tester.setContent {
      AppTheme {
        navController = rememberNavController()
        NavHost(navController, startDestination = AppScreens.taskDetails("t1")) {
          taskGraph(navController, dataRepository)
        }
      }
    }
    composeTestRule.waitUntil(timeoutMillis = UI_TIMEOUT_MS) {
      composeTestRule
          .onAllNodesWithTag(TaskDetailsScreenTestTags.MORE_ACTIONS_BUTTON)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.MORE_ACTIONS_BUTTON).performClick()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.EDIT_MENU_ITEM).performClick()
    composeTestRule.waitUntil(timeoutMillis = UI_TIMEOUT_MS) {
      composeTestRule.onAllNodesWithTag(TaskFormTags.TITLE_FIELD).fetchSemanticsNodes().isNotEmpty()
    }
    return tester to { navController }
  }

  private fun savedNoticeCount() =
      composeTestRule
          .onAllNodesWithTag(TaskDetailsScreenTestTags.SAVED_NOTICE)
          .fetchSemanticsNodes()
          .size

  private fun saveANewTitleAndWaitForTheNotice() {
    composeTestRule.onNodeWithTag(TaskFormTags.TITLE_FIELD).performTextReplacement("New title")
    composeTestRule.onNodeWithTag(TaskFormTags.SUBMIT_BUTTON).performClick()
    composeTestRule.waitUntil(timeoutMillis = UI_TIMEOUT_MS) { savedNoticeCount() == 1 }
  }

  /**
   * Breaks if saving the edit form no longer says "Task saved" on the task details it returns to,
   * for instance if the edit route passes back the plain pop of the form as its onSaved again.
   */
  @Test
  fun editTaskRoute_afterTheEditIsSaved_theDetailsSayTheTaskWasSaved() {
    val (_, navController) = editTaskOpenedFromItsDetails()

    saveANewTitleAndWaitForTheNotice()

    composeTestRule
        .onNodeWithTag(TaskDetailsScreenTestTags.SAVED_NOTICE)
        .assert(hasAnyDescendant(hasText("Task saved")))
    assertEquals(detailsRoute, navController().currentBackStackEntry?.destination?.route)
  }

  /**
   * Breaks if the details keep the saved flag of their entry once the notice is shown: a rotation
   * rebuilds the screen from that saved state, and the notice would show a second time.
   */
  @Test
  fun editTaskRoute_theSavedNoticeIsNotShownAgainAfterARotation() {
    val (tester, _) = editTaskOpenedFromItsDetails()
    saveANewTitleAndWaitForTheNotice()

    tester.emulateSavedInstanceStateRestore()
    composeTestRule.waitForIdle()

    assertEquals(0, savedNoticeCount())
  }

  /**
   * Breaks if the saved notice shows again when the user comes back to the details from another
   * screen, here the edit form left without saving, or if leaving the form without saving says the
   * task was saved.
   */
  @Test
  fun editTaskRoute_leftWithoutSaving_theDetailsSayNothing() {
    val (_, navController) = editTaskOpenedFromItsDetails()
    saveANewTitleAndWaitForTheNotice()
    composeTestRule.waitUntil(timeoutMillis = UI_TIMEOUT_MS * 2) { savedNoticeCount() == 0 }

    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.MORE_ACTIONS_BUTTON).performClick()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.EDIT_MENU_ITEM).performClick()
    composeTestRule.waitUntil(timeoutMillis = UI_TIMEOUT_MS) {
      composeTestRule.onAllNodesWithTag(TaskFormTags.BACK_BUTTON).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag(TaskFormTags.BACK_BUTTON).performClick()
    composeTestRule.waitForIdle()

    assertEquals(detailsRoute, navController().currentBackStackEntry?.destination?.route)
    assertEquals(0, savedNoticeCount())
  }
}
