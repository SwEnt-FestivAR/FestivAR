// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar

import android.util.Log
import androidx.annotation.StringRes
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onChild
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.printToString
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.android.festivar.model.authentication.AuthRepositoryFirebase
import com.android.festivar.model.connectivity.ConnectivityRepositoryLocal
import com.android.festivar.model.connectivity.ConnectivityRepositoryProvider
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventRepositoryFirebase
import com.android.festivar.model.event.joinCodeOf
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.LocationRepository
import com.android.festivar.model.map.LocationRepositoryProvider
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.model.task.Priority
import com.android.festivar.model.task.Task
import com.android.festivar.model.task.TaskRepositoryFirebase
import com.android.festivar.model.user.UsersRepositoryFirebase
import com.android.festivar.model.user.UsersRepositoryProvider
import com.android.festivar.ui.authentication.login.LoginScreenTestTags
import com.android.festivar.ui.authentication.signup.SignUpScreenTestTags
import com.android.festivar.ui.components.datetime.pickDays
import com.android.festivar.ui.components.layout.BottomNavigationBarTestTags
import com.android.festivar.ui.components.layout.NavigationTab
import com.android.festivar.ui.event.details.EventDetailsScreenTestTags
import com.android.festivar.ui.event.join.JoinEventScreenTestTags
import com.android.festivar.ui.event.overview.EventsOverviewScreenTestTags
import com.android.festivar.ui.profile.ProfileScreenTestTags
import com.android.festivar.ui.task.TaskFormTags
import com.android.festivar.ui.task.details.TaskDetailsScreenTestTags
import com.android.festivar.ui.task.details.taskDetailsShow
import com.android.festivar.ui.task.edit.EditTaskScreenTestTags
import com.android.festivar.ui.task.mytasks.MyTasksScreenTestTags
import com.android.festivar.ui.task.overview.TaskOverviewScreenTestTags
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.firestore
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith

/**
 * The end-to-end journeys of task dispatch (epic E2) that `EndToEndTest` does not walk: a task
 * created with every field and then edited, the search and the chips of the task board, marking
 * done and deleting from My tasks, what each role may do, and the wrong input and cancelled actions
 * on the way. They run on the real [MainActivity] with the real Firebase repositories talking to
 * the emulators.
 *
 * The place search is a fake that finds [TASK_PLACE] whatever is typed, so no journey reaches the
 * real search service. The rule launches the activity before any `@Before`, so the emulators are
 * configured and the event and its tasks are seeded at class level, and everything is removed in
 * [cleanUp]. Each journey ends signed out so the next starts on the login screen.
 */
@RunWith(AndroidJUnit4::class)
class EndToEndTaskDispatchTest {
  /**
   * Keeps the app online whatever the network of the emulator, as joining an event and the delete
   * actions are offered online only. It runs before the activity starts, since the app reads the
   * connectivity state then.
   */
  @get:Rule(order = 0)
  val online =
      object : ExternalResource() {
        override fun before() {
          ConnectivityRepositoryProvider.repository = ConnectivityRepositoryLocal(online = true)
        }

        override fun after() = ConnectivityRepositoryProvider.reset()
      }

  @get:Rule(order = 1) val composeTestRule = createAndroidComposeRule<MainActivity>()

  /**
   * Breaks if the create form lets a task go out with a blank title or a zero estimate, if going
   * back and keeping the form loses what was typed, if a field of the task (description, place,
   * day, priority, people needed, estimate) is lost between the form, Firestore and the details, or
   * if the edit form does not save a new title and priority while keeping the place.
   */
  @Test
  fun aTeamLeadCreatesATaskWithEveryFieldAndEditsIt() {
    try {
      signUp(CREATOR_EMAIL)
      joinTheSeededEvent()
      promoteTo(Role.TEAM_LEAD)
      openTheBoard()

      waitUntilTagExists(TaskOverviewScreenTestTags.ADD_TASK)
      composeTestRule.onNodeWithTag(TaskOverviewScreenTestTags.ADD_TASK).performClick()
      waitUntilTagExists(TaskFormTags.TITLE_FIELD)
      typeATitleAfterABlankOne(FULL_TASK_TITLE)
      keepTheFormAfterGoingBack()
      fillEveryOtherField()
      composeTestRule.onNodeWithTag(TaskFormTags.SUBMIT_BUTTON).assertIsEnabled().performClick()

      // Saving opens the details, which show every field
      waitUntil("the details of \"$FULL_TASK_TITLE\"", TIMEOUT) {
        composeTestRule.taskDetailsShow(FULL_TASK_TITLE)
      }
      assertThePriorityIs(R.string.priority_high)
      composeTestRule
          .onNodeWithTag(TaskDetailsScreenTestTags.PLACE)
          .assertTextEquals(string(R.string.details_location, TASK_PLACE.name))
      composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.WHEN).assertIsDisplayed()
      composeTestRule
          .onNodeWithTag(TaskDetailsScreenTestTags.DESCRIPTION)
          .performScrollTo()
          .assertTextEquals(TASK_NOTES)

      editTheTitleAndPriority()
      signOutFromTheProfile(CREATOR_EMAIL)

      asTheUser(CREATOR_EMAIL) {
        val task =
            TaskRepositoryFirebase(Firebase.firestore).getAllTasks(event.eventId).single {
              it.title == EDITED_TASK_TITLE
            }
        assertEquals("The priority is not the edited one", Priority.URGENT, task.priority)
        assertEquals("The place was lost", TASK_PLACE, task.location)
        assertEquals("The day was lost", LocalDate.now().plusDays(1), task.startTime?.toLocalDate())
        assertEquals("The people needed were lost", 2, task.maxAssign)
        assertEquals("The estimate was lost", Duration.ofMinutes(30), task.estimatedTime)
        assertEquals("The description was lost", TASK_NOTES, task.description)
      }
    } finally {
      Firebase.auth.signOut()
    }
  }

  /**
   * Breaks if the chips of the board do not sort the seeded tasks into open and done, if the search
   * does not find a task by its place, if a search that finds nothing does not say so, or if
   * closing the search does not bring every task back.
   */
  @Test
  fun aStaffMemberSearchesAndFiltersTheBoard() {
    try {
      signUp(SEARCHER_EMAIL)
      joinTheSeededEvent()
      promoteTo(Role.STAFF)
      openTheBoard()

      // Open, the chip the board starts on, lists the open tasks and not the done one
      waitUntilTextExists(FENCE_TASK_TITLE)
      waitUntilTextExists(CABLES_TASK_TITLE)
      composeTestRule.onNodeWithText(BADGES_TASK_TITLE).assertDoesNotExist()
      // Done lists the done one only
      composeTestRule.onNodeWithTag(TaskOverviewScreenTestTags.CHIP_DONE).performClick()
      waitUntilTextExists(BADGES_TASK_TITLE)
      waitUntilTextGone(FENCE_TASK_TITLE)
      composeTestRule.onNodeWithText(CABLES_TASK_TITLE).assertDoesNotExist()
      // All lists them all
      composeTestRule.onNodeWithTag(TaskOverviewScreenTestTags.CHIP_ALL).performClick()
      waitUntilTextExists(FENCE_TASK_TITLE)
      waitUntilTextExists(CABLES_TASK_TITLE)
      waitUntilTextExists(BADGES_TASK_TITLE)

      // The search finds the cables by their place, and a search for nothing says so
      composeTestRule.onNodeWithTag(TaskOverviewScreenTestTags.SEARCH).performClick()
      waitUntilTagExists(TaskOverviewScreenTestTags.SEARCH_FIELD)
      val search = composeTestRule.onNodeWithTag(TaskOverviewScreenTestTags.SEARCH_FIELD)
      search.performTextInput("backstage")
      waitUntilTextGone(FENCE_TASK_TITLE)
      composeTestRule.onNodeWithText(CABLES_TASK_TITLE).assertIsDisplayed()
      composeTestRule.onNodeWithText(BADGES_TASK_TITLE).assertDoesNotExist()
      search.performTextReplacement("qwxz")
      // The message, not the NO_RESULTS tag: an event with tasks shows it without that tag
      waitUntilTextExists(string(R.string.overview_no_results, "qwxz"))
      composeTestRule.onNodeWithText(CABLES_TASK_TITLE).assertDoesNotExist()

      // Closing the search clears it
      Espresso.closeSoftKeyboard()
      composeTestRule.onNodeWithTag(TaskOverviewScreenTestTags.SEARCH).performClick()
      waitUntilTagGone(TaskOverviewScreenTestTags.SEARCH_FIELD)
      waitUntilTextExists(FENCE_TASK_TITLE)
      waitUntilTextExists(CABLES_TASK_TITLE)
      waitUntilTextExists(BADGES_TASK_TITLE)

      signOutFromTheProfile(SEARCHER_EMAIL)
    } finally {
      Firebase.auth.signOut()
    }
  }

  /**
   * Breaks if a task taken from the board is not in My tasks, if declining the Mark done question
   * marks it done anyway, if confirming it from a task opened in My tasks does not mark it done, if
   * declining a deletion deletes, or if a task deleted from My tasks is still listed there when the
   * member comes back to it. It also breaks if, at the end, the stored tasks do not match.
   */
  @Test
  fun aTeamLeadCompletesATaskAndDeletesAnotherFromMyTasks() {
    try {
      signUp(MY_TASKS_EMAIL)
      joinTheSeededEvent()
      promoteTo(Role.TEAM_LEAD)
      openTheBoard()
      addATaskAndTakeIt(COMPLETED_TASK_TITLE)
      addATaskAndTakeIt(DELETED_TASK_TITLE)

      openFromMyTasks(COMPLETED_TASK_TITLE)
      markTheTaskDoneAfterDecliningOnce()
      Espresso.pressBack()
      waitUntilTagExists(MyTasksScreenTestTags.TITLE)

      openFromMyTasks(DELETED_TASK_TITLE)
      deleteTheTaskAfterDecliningOnce(DELETED_TASK_TITLE)
      // Deleting goes back to My tasks, which no longer lists the task
      waitUntilTagExists(MyTasksScreenTestTags.TITLE)
      waitUntilTextGone(DELETED_TASK_TITLE)
      composeTestRule.onNodeWithText(COMPLETED_TASK_TITLE).assertIsDisplayed()

      signOutFromTheProfile(MY_TASKS_EMAIL)

      asTheUser(MY_TASKS_EMAIL) { uid ->
        val tasks = TaskRepositoryFirebase(Firebase.firestore).getAllTasks(event.eventId)
        assertTrue(
            "The deleted task is still stored",
            tasks.none { it.title == DELETED_TASK_TITLE },
        )
        val done = tasks.single { it.title == COMPLETED_TASK_TITLE }
        assertTrue("The task is not stored as done", done.completed)
        assertTrue("The member is not on the done task", done.assignees.any { it.uid == uid })
      }
    } finally {
      Firebase.auth.signOut()
    }
  }

  /**
   * Breaks if a visitor is offered the tasks of the event, if a staff member gets the Add task
   * button or the menu of the organizer's task, if a team lead does not get both, with Edit and
   * Delete in that menu, or if going back to staff does not take them away again.
   */
  @Test
  fun whatAMemberCanDoFollowsTheirRole() {
    try {
      signUp(ROLES_EMAIL)
      joinTheSeededEvent()

      // A visitor sees the event and not its tasks
      composeTestRule
          .onNodeWithTag(EventDetailsScreenTestTags.SEE_TASKS_BUTTON)
          .assertDoesNotExist()

      promoteTo(Role.STAFF)
      assertTheOrganizersTaskOffers(canManage = false)

      promoteTo(Role.TEAM_LEAD)
      assertTheOrganizersTaskOffers(canManage = true)

      promoteTo(Role.STAFF)
      assertTheOrganizersTaskOffers(canManage = false)

      signOutFromTheProfile(ROLES_EMAIL)
    } finally {
      Firebase.auth.signOut()
    }
  }

  /**
   * From the event details, opens the board and the organizer's task: a role that may manage tasks
   * ([canManage]) gets the Add task button and the menu with Edit and Delete, others get neither.
   * Ends back on the event details.
   */
  private fun assertTheOrganizersTaskOffers(canManage: Boolean) {
    openTheBoard()
    waitUntilTextExists(FENCE_TASK_TITLE)
    val addTask = composeTestRule.onNodeWithTag(TaskOverviewScreenTestTags.ADD_TASK)
    if (canManage) {
      waitUntilTagExists(TaskOverviewScreenTestTags.ADD_TASK)
    } else {
      addTask.assertDoesNotExist()
    }
    composeTestRule.onNodeWithText(FENCE_TASK_TITLE).performClick()
    waitUntilTagExists(TaskDetailsScreenTestTags.TAKE_BUTTON)
    val menu = composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.MORE_ACTIONS_BUTTON)
    if (canManage) {
      waitUntilTagExists(TaskDetailsScreenTestTags.MORE_ACTIONS_BUTTON)
      menu.performClick()
      waitUntilTagExists(TaskDetailsScreenTestTags.EDIT_MENU_ITEM)
      composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.DELETE_MENU_ITEM).assertIsDisplayed()
      // Back closes the menu first, then leaves the task
      Espresso.pressBack()
      waitUntilTagGone(TaskDetailsScreenTestTags.EDIT_MENU_ITEM)
    } else {
      menu.assertDoesNotExist()
    }
    Espresso.pressBack()
    waitUntilTagExists(TaskOverviewScreenTestTags.TITLE)
    Espresso.pressBack()
    waitUntilTagExists(EventDetailsScreenTestTags.EVENT_NAME)
  }

  /**
   * In the create form, a title typed then erased is pointed out and keeps the button off; [title]
   * is then typed.
   */
  private fun typeATitleAfterABlankOne(title: String) {
    val field = composeTestRule.onNodeWithTag(TaskFormTags.TITLE_FIELD)
    field.performTextInput(title)
    field.performTextClearance()
    waitUntilTagExists(TaskFormTags.TITLE_ERROR)
    composeTestRule.onNodeWithTag(TaskFormTags.SUBMIT_BUTTON).assertIsNotEnabled()
    field.performTextInput(title)
    waitUntilTagGone(TaskFormTags.TITLE_ERROR)
  }

  /** Back from the filled create form asks first; keeping the form leaves the title typed. */
  private fun keepTheFormAfterGoingBack() {
    Espresso.closeSoftKeyboard()
    Espresso.pressBack()
    waitUntilTagExists(TaskFormTags.DISCARD_DIALOG)
    composeTestRule.onNodeWithTag(TaskFormTags.KEEP_EDITING_BUTTON).performClick()
    waitUntilTagGone(TaskFormTags.DISCARD_DIALOG)
    composeTestRule.onNodeWithTag(TaskFormTags.TITLE_FIELD).assertTextContains(FULL_TASK_TITLE)
  }

  /**
   * Fills the description, picks the place the fake search finds, tomorrow, the High priority and
   * two people, and an estimate that is refused at zero minutes before thirty are typed.
   */
  private fun fillEveryOtherField() {
    composeTestRule
        .onNodeWithTag(TaskFormTags.DESCRIPTION_FIELD)
        .performScrollTo()
        .performTextInput(TASK_NOTES)
    composeTestRule
        .onNodeWithTag(TaskFormTags.LOCATION_FIELD)
        .performScrollTo()
        .performClick()
        .performTextInput("stage")
    waitUntilTagExists(TaskFormTags.LOCATION_RESULT)
    composeTestRule.onAllNodesWithTag(TaskFormTags.LOCATION_RESULT).onFirst().performClick()
    waitUntilTagGone(TaskFormTags.LOCATION_RESULT)
    Espresso.closeSoftKeyboard()

    composeTestRule.pickDays(TaskFormTags.DATES_FIELD, LocalDate.now().plusDays(1))
    choosePriority(R.string.priority_high)
    composeTestRule
        .onNodeWithTag(TaskFormTags.MAX_ASSIGN_INCREASE_BUTTON)
        .performScrollTo()
        .performClick()

    val estimate = composeTestRule.onNodeWithTag(TaskFormTags.ESTIMATED_TIME_FIELD)
    estimate.performScrollTo().performTextInput("0")
    waitUntilTagExists(TaskFormTags.ESTIMATED_TIME_ERROR)
    composeTestRule.onNodeWithTag(TaskFormTags.SUBMIT_BUTTON).assertIsNotEnabled()
    estimate.performTextReplacement("30")
    waitUntilTagGone(TaskFormTags.ESTIMATED_TIME_ERROR)
    Espresso.closeSoftKeyboard()
  }

  /** Taps the chip [label] of the priority selector. */
  private fun choosePriority(@StringRes label: Int) {
    composeTestRule
        .onNode(
            hasText(string(label)) and hasAnyAncestor(hasTestTag(TaskFormTags.PRIORITY_SELECTOR))
        )
        .performScrollTo()
        .performClick()
  }

  /** The priority pill of the details reads [label]; the pill keeps its text on its child. */
  private fun assertThePriorityIs(@StringRes label: Int) {
    composeTestRule
        .onNodeWithTag(TaskDetailsScreenTestTags.PRIORITY_BADGE)
        .onChild()
        .assertTextEquals(string(label))
  }

  /**
   * From the details of the full task, opens the edit form, renames the task and makes it urgent;
   * saving returns to the details, which show both changes and still the place.
   */
  private fun editTheTitleAndPriority() {
    waitUntilTagExists(TaskDetailsScreenTestTags.MORE_ACTIONS_BUTTON)
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.MORE_ACTIONS_BUTTON).performClick()
    waitUntilTagExists(TaskDetailsScreenTestTags.EDIT_MENU_ITEM)
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.EDIT_MENU_ITEM).performClick()
    waitUntilTagExists(EditTaskScreenTestTags.SCREEN)
    waitUntil("the edit form to show \"$FULL_TASK_TITLE\"", TIMEOUT) {
      composeTestRule
          .onAllNodes(hasTestTag(TaskFormTags.TITLE_FIELD) and hasText(FULL_TASK_TITLE))
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    composeTestRule
        .onNodeWithTag(TaskFormTags.TITLE_FIELD)
        .performTextReplacement(EDITED_TASK_TITLE)
    Espresso.closeSoftKeyboard()
    choosePriority(R.string.priority_urgent)
    composeTestRule.onNodeWithTag(TaskFormTags.SUBMIT_BUTTON).assertIsEnabled().performClick()

    waitUntil("the details of \"$EDITED_TASK_TITLE\"", TIMEOUT) {
      composeTestRule.taskDetailsShow(EDITED_TASK_TITLE)
    }
    assertThePriorityIs(R.string.priority_urgent)
    composeTestRule
        .onNodeWithTag(TaskDetailsScreenTestTags.PLACE)
        .assertTextEquals(string(R.string.details_location, TASK_PLACE.name))
  }

  /**
   * From the board, adds the task [title], takes it on the details the save opens, and goes back to
   * the board.
   */
  private fun addATaskAndTakeIt(title: String) {
    waitUntilTagExists(TaskOverviewScreenTestTags.ADD_TASK)
    composeTestRule.onNodeWithTag(TaskOverviewScreenTestTags.ADD_TASK).performClick()
    waitUntilTagExists(TaskFormTags.TITLE_FIELD)
    composeTestRule.onNodeWithTag(TaskFormTags.TITLE_FIELD).performTextInput(title)
    // The create button sits in the bottom bar, outside the scrolling form
    Espresso.closeSoftKeyboard()
    composeTestRule.onNodeWithTag(TaskFormTags.SUBMIT_BUTTON).assertIsEnabled().performClick()
    waitUntil("the details of the task \"$title\"", TIMEOUT) {
      composeTestRule.taskDetailsShow(title)
    }
    waitUntilTagExists(TaskDetailsScreenTestTags.TAKE_BUTTON)
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.TAKE_BUTTON).performClick()
    waitUntilTagExists(TaskDetailsScreenTestTags.GIVE_BACK_BUTTON)
    Espresso.pressBack()
    waitUntilTagExists(TaskOverviewScreenTestTags.TITLE)
  }

  /** Opens My tasks from the bottom bar and the taken task [title] from there. */
  private fun openFromMyTasks(title: String) {
    composeTestRule
        .onNodeWithTag(BottomNavigationBarTestTags.getTestTagForTab(NavigationTab.MY_TASKS))
        .performClick()
    waitUntilTagExists(MyTasksScreenTestTags.TITLE)
    waitUntilTextExists(title)
    composeTestRule.onNodeWithText(title).performClick()
    waitUntil("the details of the task \"$title\"", TIMEOUT) {
      composeTestRule.taskDetailsShow(title)
    }
  }

  /** Mark done asks first: declining leaves the task to do, confirming marks it done. */
  private fun markTheTaskDoneAfterDecliningOnce() {
    waitUntilTagExists(TaskDetailsScreenTestTags.MARK_DONE_BUTTON)
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.MARK_DONE_BUTTON).performClick()
    waitUntilTagExists(TaskDetailsScreenTestTags.MARK_DONE_DIALOG)
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.MARK_DONE_DISMISS_BUTTON).performClick()
    waitUntilTagGone(TaskDetailsScreenTestTags.MARK_DONE_DIALOG)
    assertTheStatusIs(R.string.details_status_yours)

    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.MARK_DONE_BUTTON).performClick()
    waitUntilTagExists(TaskDetailsScreenTestTags.MARK_DONE_CONFIRM_BUTTON)
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.MARK_DONE_CONFIRM_BUTTON).performClick()
    waitUntilTagGone(TaskDetailsScreenTestTags.MARK_DONE_BUTTON)
    assertTheStatusIs(R.string.details_status_done)
  }

  /**
   * On the open task [title], declining the deletion leaves the task open; confirming leaves the
   * details.
   */
  private fun deleteTheTaskAfterDecliningOnce(title: String) {
    openTheDeleteConfirmation()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.DELETE_DISMISS_BUTTON).performClick()
    waitUntilTagGone(TaskDetailsScreenTestTags.DELETE_DIALOG)
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.TITLE).assertTextEquals(title)

    openTheDeleteConfirmation()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.DELETE_CONFIRM_BUTTON).performClick()
    waitUntilTagGone(TaskDetailsScreenTestTags.TITLE)
  }

  private fun openTheDeleteConfirmation() {
    waitUntilTagExists(TaskDetailsScreenTestTags.MORE_ACTIONS_BUTTON)
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.MORE_ACTIONS_BUTTON).performClick()
    waitUntilTagExists(TaskDetailsScreenTestTags.DELETE_MENU_ITEM)
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.DELETE_MENU_ITEM).performClick()
    waitUntilTagExists(TaskDetailsScreenTestTags.DELETE_DIALOG)
  }

  /** The status pill of the task details reads [status]; the pill keeps its text on its child. */
  private fun assertTheStatusIs(@StringRes status: Int) {
    composeTestRule
        .onNodeWithTag(TaskDetailsScreenTestTags.STATUS_BADGE)
        .onChild()
        .assertTextEquals(string(status))
  }

  /** Creates the account [email] from the login screen and lands on the events overview. */
  private fun signUp(email: String) {
    waitUntilTagExists(LoginScreenTestTags.TITLE)
    composeTestRule
        .onNodeWithTag(LoginScreenTestTags.CREATE_ACC_BUTTON)
        .performScrollTo()
        .performClick()

    waitUntilTagExists(SignUpScreenTestTags.EMAIL_FIELD)
    composeTestRule.onNodeWithTag(SignUpScreenTestTags.EMAIL_FIELD).performTextInput(email)
    composeTestRule.onNodeWithTag(SignUpScreenTestTags.PASS_FIELD).performTextInput(PASSWORD)
    composeTestRule
        .onNodeWithTag(SignUpScreenTestTags.PASS_CONFIRM_FIELD)
        .performTextInput(PASSWORD)
    // The keyboard covers the button, which sits in a scrolling column under the fields
    Espresso.closeSoftKeyboard()
    composeTestRule
        .onNodeWithTag(SignUpScreenTestTags.SIGNUP_BUTTON)
        .assertIsEnabled()
        .performScrollTo()
        .performClick()
    waitUntilTagExists(EventsOverviewScreenTestTags.TITLE)
  }

  /** From the events overview, opens the seeded event the member joined, on its details. */
  private fun openTheEventFromTheOverview() {
    waitUntilTagExists(EventsOverviewScreenTestTags.UPCOMING_CHIP)
    composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.UPCOMING_CHIP).performClick()
    val eventItem = EventsOverviewScreenTestTags.getTestTagForEventItem(event)
    waitUntilTagExists(eventItem)
    composeTestRule.onNodeWithTag(eventItem).performClick()
    waitUntilTagExists(EventDetailsScreenTestTags.EVENT_NAME)
  }

  /** From the events overview of a new member, joins the seeded event with its code. */
  private fun joinTheSeededEvent() {
    waitUntilTagExists(EventsOverviewScreenTestTags.JOIN_EVENT_BUTTON)
    composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.JOIN_EVENT_BUTTON).performClick()
    waitUntilTagExists(JoinEventScreenTestTags.TITLE)
    composeTestRule
        .onNodeWithTag(JoinEventScreenTestTags.CODE_INPUT)
        .performTextInput(joinCodeOf(event))
    waitUntilTagExists(JoinEventScreenTestTags.join(event.eventId))
    composeTestRule.onNodeWithTag(JoinEventScreenTestTags.join(event.eventId)).performClick()

    // The joined event opens on its details
    waitUntilTagExists(EventDetailsScreenTestTags.EVENT_NAME)
    composeTestRule
        .onNodeWithTag(EventDetailsScreenTestTags.EVENT_NAME)
        .assertTextEquals(event.title)
  }

  /**
   * Has the organizer give [role] to the signed-in member, then reopens the event from the overview
   * so its details follow the new role.
   */
  private fun promoteTo(role: Role) {
    runBlocking {
      val events = EventRepositoryFirebase(Firebase.firestore)
      val uid = checkNotNull(Firebase.auth.currentUser?.uid)
      val stored = events.getEvent(event.eventId)
      events.editEvent(event.eventId, stored.setRole(stored.ownerId, uid, role))
    }
    Espresso.pressBack()
    openTheEventFromTheOverview()
  }

  /**
   * From the event details, opens the task board of the event. Its title is waited for, not the Add
   * task button, which only a role that may create tasks gets.
   */
  private fun openTheBoard() {
    waitUntilTagExists(EventDetailsScreenTestTags.SEE_TASKS_BUTTON)
    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.SEE_TASKS_BUTTON).performClick()
    waitUntilTagExists(TaskOverviewScreenTestTags.TITLE)
  }

  /**
   * Opens the profile of [email] from the Profile tab of the bottom bar and signs out, back to the
   * login screen.
   */
  private fun signOutFromTheProfile(email: String) {
    composeTestRule
        .onNodeWithTag(BottomNavigationBarTestTags.getTestTagForTab(NavigationTab.PROFILE))
        .performClick()
    waitUntilTagExists(ProfileScreenTestTags.TITLE)
    // The sign out button only shows once the profile is loaded
    waitUntilTagExists(ProfileScreenTestTags.SIGN_OUT_BUTTON)
    composeTestRule.onNodeWithTag(ProfileScreenTestTags.EMAIL).assertTextEquals(email)
    composeTestRule.onNodeWithTag(ProfileScreenTestTags.SIGN_OUT_BUTTON).performClick()
    val continueText = string(R.string.action_continue_anyway)
    if (composeTestRule.onAllNodesWithText(continueText).fetchSemanticsNodes().isNotEmpty()) {
      composeTestRule.onNodeWithText(continueText).performClick()
    }
    waitUntilTagExists(LoginScreenTestTags.TITLE)
    composeTestRule.onNodeWithTag(LoginScreenTestTags.TITLE).assertIsDisplayed()
  }

  private fun string(@StringRes id: Int, vararg args: Any): String =
      InstrumentationRegistry.getInstrumentation().targetContext.getString(id, *args)

  private fun waitUntilTagExists(tag: String, timeout: Long = TIMEOUT) {
    waitUntil("the tag $tag to exist", timeout) {
      composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }
  }

  private fun waitUntilTagGone(tag: String, timeout: Long = TIMEOUT) {
    waitUntil("the tag $tag to be gone", timeout) {
      composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty()
    }
  }

  private fun waitUntilTextExists(text: String, timeout: Long = TIMEOUT) {
    waitUntil("the text \"$text\" to exist", timeout) {
      composeTestRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }
  }

  private fun waitUntilTextGone(text: String, timeout: Long = TIMEOUT) {
    waitUntil("the text \"$text\" to be gone", timeout) {
      composeTestRule.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty()
    }
  }

  /**
   * Waits until [condition] holds. On a timeout the failure says what was awaited and prints what
   * is on screen, so that a flaky run shows whether the app was still loading, showed an error or
   * never left the previous screen.
   */
  private fun waitUntil(what: String, timeout: Long, condition: () -> Boolean) {
    try {
      composeTestRule.waitUntil(timeoutMillis = timeout, condition = condition)
    } catch (e: ComposeTimeoutException) {
      val screen = composeTestRule.onAllNodes(isRoot()).printToString(maxDepth = Int.MAX_VALUE)
      throw AssertionError("Still waiting for $what after $timeout ms. On screen:\n$screen", e)
    }
  }

  companion object {
    private const val TAG = "EndToEndTaskDispatchTest"
    // A real sign up and the Firestore round trips are slower than the fake auth tests
    private const val TIMEOUT = 15_000L
    private const val PASSWORD = "Password123!"
    private const val EVENT_TITLE = "Task Dispatch Festival"
    private const val FULL_TASK_TITLE = "Rig the lights"
    private const val EDITED_TASK_TITLE = "Rig and test the lights"
    private const val TASK_NOTES = "Two ladders are in the van"
    private const val COMPLETED_TASK_TITLE = "Fill the water tanks"
    private const val DELETED_TASK_TITLE = "Tape the cables down"
    private const val FENCE_TASK_TITLE = "Paint the fence"
    private const val CABLES_TASK_TITLE = "Pack the cables"
    private const val BADGES_TASK_TITLE = "Print the badges"
    private val TASK_PLACE = Location("Main stage, north corner", GeoPosition(46.514, 6.6005))
    private val CABLES_PLACE = Location("Backstage door", GeoPosition(46.5139, 6.6009))
    private val CREATOR_EMAIL = "e2e-dispatch-creator-${UUID.randomUUID()}@festivar.test"
    private val SEARCHER_EMAIL = "e2e-dispatch-searcher-${UUID.randomUUID()}@festivar.test"
    private val MY_TASKS_EMAIL = "e2e-dispatch-my-tasks-${UUID.randomUUID()}@festivar.test"
    private val ROLES_EMAIL = "e2e-dispatch-roles-${UUID.randomUUID()}@festivar.test"
    private val OWNER_EMAIL = "e2e-dispatch-owner-${UUID.randomUUID()}@festivar.test"

    private lateinit var event: Event

    /** Runs [block] as a throwaway anonymous user, as the Firestore rules need a signed-in one. */
    private fun asAnonymousUser(block: suspend () -> Unit) = runBlocking {
      Firebase.auth.signInAnonymously().await()
      try {
        block()
      } finally {
        logged("delete the anonymous user") { Firebase.auth.currentUser?.delete()?.await() }
        Firebase.auth.signOut()
      }
    }

    /**
     * Signs in as the account [email] a journey created, straight through Firebase Auth so no
     * profile is recreated, and runs [block] with its uid; the uid comes from the sign in, not from
     * the test.
     */
    private fun asTheUser(email: String, block: suspend (uid: String) -> Unit) = runBlocking {
      val uid =
          checkNotNull(Firebase.auth.signInWithEmailAndPassword(email, PASSWORD).await().user?.uid)
      try {
        block(uid)
      } finally {
        Firebase.auth.signOut()
      }
    }

    /** Runs a cleanup step and logs a failure instead of hiding it, so residue can be traced. */
    private suspend fun logged(step: String, action: suspend () -> Unit) {
      runCatching { action() }.onFailure { Log.w(TAG, "Could not $step", it) }
    }

    /** Deletes the tasks of every event titled [EVENT_TITLE], then the events themselves. */
    private suspend fun deleteTheTestEvents() {
      val tasks = TaskRepositoryFirebase(Firebase.firestore)
      val snapshots = Firebase.firestore.collection("events").get().await()
      snapshots.documents
          .filter { it.getString("title") == EVENT_TITLE }
          .forEach { document ->
            runCatching { tasks.getAllTasks(document.id).forEach { tasks.deleteTask(it.taskId) } }
            document.reference.delete().await()
          }
    }

    @JvmStatic
    @BeforeClass
    fun seedTheEvent() {
      FirebaseEmulatorSetup.configure()
      // Another test class may have left a fake users repository or a signed in user behind
      UsersRepositoryProvider.reset()
      Firebase.auth.signOut()
      // The place search finds the same place whatever is typed, and never calls the real service
      LocationRepositoryProvider.repository = LocationRepository { listOf(TASK_PLACE) }

      // An earlier run that crashed may have left its event behind
      asAnonymousUser { logged("delete leftover test events") { deleteTheTestEvents() } }

      val owner = runBlocking {
        val users = UsersRepositoryFirebase(Firebase.firestore)
        val authRepository = AuthRepositoryFirebase(usersRepository = users)
        authRepository.signUpWithEmailAndPassword(OWNER_EMAIL, PASSWORD).getOrThrow().let {
          users.getUser(it.uid)
        }
      }
      val start = ZonedDateTime.now().plusDays(1)
      event =
          Event(
              eventId = "e2e-dispatch-${UUID.randomUUID()}",
              ownerId = owner.uid,
              title = EVENT_TITLE,
              members = listOf(owner),
              startDate = start,
              endDate = start.plusHours(5),
          )
      fun seededTask(title: String, location: Location? = null, completed: Boolean = false) =
          Task(
              taskId = "e2e-dispatch-task-${UUID.randomUUID()}",
              eventId = event.eventId,
              title = title,
              ownerId = owner.uid,
              location = location,
              completed = completed,
          )
      runBlocking {
        EventRepositoryFirebase(Firebase.firestore).addEvent(event)
        // Added by their owner, who is still signed in
        val tasks = TaskRepositoryFirebase(Firebase.firestore)
        tasks.addTask(seededTask(FENCE_TASK_TITLE))
        tasks.addTask(seededTask(CABLES_TASK_TITLE, location = CABLES_PLACE))
        tasks.addTask(seededTask(BADGES_TASK_TITLE, completed = true))
      }
      Firebase.auth.signOut()
      // Signed out, so the app starts on the login screen
    }

    @JvmStatic
    @AfterClass
    fun cleanUp() {
      LocationRepositoryProvider.reset()
      // Tasks and events go first, so nothing is left pointing at a deleted member
      asAnonymousUser { logged("delete the test events") { deleteTheTestEvents() } }
      // An Auth account can only be deleted by itself, so each member signs in once more
      for (email in
          listOf(CREATOR_EMAIL, SEARCHER_EMAIL, MY_TASKS_EMAIL, ROLES_EMAIL, OWNER_EMAIL)) {
        runCatching {
          asTheUser(email) { uid ->
            logged("delete the profile of $email") {
              UsersRepositoryFirebase(Firebase.firestore).deleteUser(uid)
            }
            logged("delete the account of $email") { Firebase.auth.currentUser?.delete()?.await() }
          }
        }
            .onFailure { Log.w(TAG, "$email could not sign in to clean up", it) }
      }
    }
  }
}
