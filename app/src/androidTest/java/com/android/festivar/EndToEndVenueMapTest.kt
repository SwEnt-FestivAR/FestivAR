// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar

import android.util.Log
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.printToString
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.android.festivar.model.authentication.AuthRepositoryFirebase
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventRepositoryFirebase
import com.android.festivar.model.event.joinCodeOf
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.LocationRepository
import com.android.festivar.model.map.LocationRepositoryProvider
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.model.task.Task
import com.android.festivar.model.task.TaskRepositoryFirebase
import com.android.festivar.model.user.UsersRepositoryFirebase
import com.android.festivar.model.user.UsersRepositoryProvider
import com.android.festivar.ui.authentication.login.LoginScreenTestTags
import com.android.festivar.ui.authentication.signup.SignUpScreenTestTags
import com.android.festivar.ui.components.layout.BottomNavigationBarTestTags
import com.android.festivar.ui.components.layout.NavigationTab
import com.android.festivar.ui.components.map.MapCardTestTags
import com.android.festivar.ui.event.details.EventDetailsScreenTestTags
import com.android.festivar.ui.event.edit.EditEventScreenTestTags
import com.android.festivar.ui.event.join.JoinEventScreenTestTags
import com.android.festivar.ui.event.overview.EventsOverviewScreenTestTags
import com.android.festivar.ui.profile.ProfileScreenTestTags
import com.android.festivar.ui.task.create.CreateTaskScreenTestTags
import com.android.festivar.ui.task.details.TaskDetailsScreenTestTags
import com.android.festivar.ui.task.details.TaskMapCardTestTags
import com.android.festivar.ui.task.overview.TaskOverviewScreenTestTags
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.firestore
import java.io.IOException
import java.time.ZonedDateTime
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The end-to-end journeys of the venue map (epic E3), on the real [MainActivity] with the real
 * Firebase repositories talking to the emulators.
 *
 * What main offers of the epic today: an event and a task stored with a place show it on their
 * details, as a line of text and a map card, and editing them without touching the place keeps it.
 * The forms do not search places yet, so the place is seeded in [seedTheEvent] the way the search
 * will store it. The place search is replaced by a fake that fails, so no journey can reach the
 * real Nominatim service whatever screen ends up calling it.
 *
 * The rule launches the activity before any `@Before`, so the emulators are configured and the
 * event is seeded at class level, and everything is removed in [cleanUp]. Each journey ends signed
 * out so the next starts on the login screen.
 */
@RunWith(AndroidJUnit4::class)
class EndToEndVenueMapTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<MainActivity>()

  /**
   * Breaks if the place of an event or a task is lost between Firestore and the screen, if the
   * event details stop naming the place or drawing its map card, if the task details stop showing
   * the place line and the map card with its address, or if a task without a place still draws a
   * map.
   */
  @Test
  fun aStaffMemberSeesTheEventAtItsPlaceAndATaskAtItsSpot() {
    try {
      signUp(MEMBER_EMAIL)
      joinTheSeededEvent()

      assertTheEventShowsItsPlace()

      // A staff member sees the tasks of the event
      promoteTo(Role.STAFF)
      openTheBoard()

      waitUntilTextExists(PLACED_TASK_TITLE)
      composeTestRule.onNodeWithText(PLACED_TASK_TITLE).performClick()
      assertTheTaskShowsItsPlace()

      // A task stored without a place has neither the line nor the map
      Espresso.pressBack()
      waitUntilTagExists(TaskOverviewScreenTestTags.TITLE)
      waitUntilTextExists(UNPLACED_TASK_TITLE)
      composeTestRule.onNodeWithText(UNPLACED_TASK_TITLE).performClick()
      waitUntilTagExists(TaskDetailsScreenTestTags.TITLE)
      composeTestRule
          .onNodeWithTag(TaskDetailsScreenTestTags.TITLE)
          .assertTextEquals(UNPLACED_TASK_TITLE)
      composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.PLACE).assertDoesNotExist()
      composeTestRule.onNodeWithTag(MapCardTestTags.CARD).assertDoesNotExist()

      signOutFromTheProfile(MEMBER_EMAIL)
    } finally {
      Firebase.auth.signOut()
    }
  }

  /**
   * Breaks if saving the edit form of an event or of a task drops a place the organizer did not
   * touch, if the forms do not show the stored place, or if the details stop showing the place
   * after a save.
   */
  @Test
  fun theOrganizerEditsTheEventAndATaskAndBothKeepTheirPlace() {
    try {
      logIn(EVENT_OWNER_EMAIL)
      openTheEventFromTheOverview()
      assertTheEventShowsItsPlace()

      // The edit form shows the stored place, and a save that leaves it alone keeps it
      composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.MORE_ACTIONS_BUTTON).performClick()
      waitUntilTagExists(EventDetailsScreenTestTags.EDIT_MENU_ITEM)
      composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.EDIT_MENU_ITEM).performClick()
      waitUntilTagExists(EditEventScreenTestTags.LOCATION_FIELD)
      composeTestRule
          .onNodeWithTag(EditEventScreenTestTags.LOCATION_FIELD)
          .assertTextContains(EVENT_PLACE.name)
      composeTestRule
          .onNodeWithTag(EditEventScreenTestTags.DESCRIPTION_FIELD)
          .performScrollTo()
          .performTextInput(EVENT_NOTES)
      Espresso.closeSoftKeyboard()
      composeTestRule
          .onNodeWithTag(EditEventScreenTestTags.SAVE_BUTTON)
          .assertIsEnabled()
          .performClick()
      waitUntilTagExists(EventDetailsScreenTestTags.DESCRIPTION)
      composeTestRule
          .onNodeWithTag(EventDetailsScreenTestTags.DESCRIPTION)
          .assertTextEquals(EVENT_NOTES)
      assertTheEventShowsItsPlace()

      // The same for a task: its form shows the place, and the save keeps it
      openTheBoard()
      waitUntilTextExists(PLACED_TASK_TITLE)
      composeTestRule.onNodeWithText(PLACED_TASK_TITLE).performClick()
      waitUntilTagExists(TaskDetailsScreenTestTags.MORE_ACTIONS_BUTTON)
      composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.MORE_ACTIONS_BUTTON).performClick()
      waitUntilTagExists(TaskDetailsScreenTestTags.EDIT_MENU_ITEM)
      composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.EDIT_MENU_ITEM).performClick()
      waitUntilTagExists(CreateTaskScreenTestTags.LOCATION_FIELD)
      composeTestRule
          .onNodeWithTag(CreateTaskScreenTestTags.LOCATION_FIELD)
          .assertTextContains(TASK_PLACE.name)
      composeTestRule
          .onNodeWithTag(CreateTaskScreenTestTags.DESCRIPTION_FIELD)
          .performTextInput(TASK_NOTES)
      Espresso.closeSoftKeyboard()
      composeTestRule
          .onNodeWithTag(CreateTaskScreenTestTags.CREATE_BUTTON)
          .assertIsEnabled()
          .performClick()
      waitUntilTagExists(TaskDetailsScreenTestTags.DESCRIPTION)
      composeTestRule
          .onNodeWithTag(TaskDetailsScreenTestTags.DESCRIPTION)
          .assertTextEquals(TASK_NOTES)
      assertTheTaskShowsItsPlace()

      signOutFromTheProfile(EVENT_OWNER_EMAIL)

      // Both places are stored as they were seeded
      asTheUser(EVENT_OWNER_EMAIL) {
        val storedEvent = EventRepositoryFirebase(Firebase.firestore).getEvent(event.eventId)
        assertEquals("The event lost its place", EVENT_PLACE, storedEvent.location)
        assertEquals(EVENT_NOTES, storedEvent.description)
        val storedTask = TaskRepositoryFirebase(Firebase.firestore).getTask(placedTask.taskId)
        assertEquals("The task lost its place", TASK_PLACE, storedTask.location)
        assertEquals(TASK_NOTES, storedTask.description)
      }
    } finally {
      Firebase.auth.signOut()
    }
  }

  /** The event details name the place of the event after its dates and draw its map card. */
  private fun assertTheEventShowsItsPlace() {
    waitUntilTagExists(EventDetailsScreenTestTags.SUBTITLE)
    composeTestRule
        .onNodeWithTag(EventDetailsScreenTestTags.SUBTITLE)
        .assertTextContains(EVENT_PLACE.name, substring = true)
    composeTestRule.onNodeWithTag(MapCardTestTags.CARD).performScrollTo().assertIsDisplayed()
  }

  /** The task details show the place line, and the map card with the address under it. */
  private fun assertTheTaskShowsItsPlace() {
    val line =
        InstrumentationRegistry.getInstrumentation()
            .targetContext
            .getString(R.string.details_location, TASK_PLACE.name)
    waitUntilTagExists(TaskDetailsScreenTestTags.PLACE)
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.PLACE).assertTextEquals(line)
    composeTestRule.onNodeWithTag(MapCardTestTags.CARD).performScrollTo().assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(TaskMapCardTestTags.ADDRESS)
        .performScrollTo()
        .assertTextEquals(TASK_PLACE.name)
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

  /** Signs in as the existing account [email] from the login form, to the events overview. */
  private fun logIn(email: String) {
    waitUntilTagExists(LoginScreenTestTags.TITLE)
    composeTestRule.onNodeWithTag(LoginScreenTestTags.EMAIL_INPUT).performTextInput(email)
    composeTestRule.onNodeWithTag(LoginScreenTestTags.PASSWORD_INPUT).performTextInput(PASSWORD)
    Espresso.closeSoftKeyboard()
    composeTestRule.onNodeWithTag(LoginScreenTestTags.LOGIN_BUTTON).assertIsEnabled().performClick()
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
   * Has the organizer give [role] to the signed-in member, who joined as a visitor that does not
   * see the tasks, then reopens the event from the overview so its details follow the new role.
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
    val continueText =
        InstrumentationRegistry.getInstrumentation()
            .targetContext
            .getString(R.string.action_continue_anyway)
    if (composeTestRule.onAllNodesWithText(continueText).fetchSemanticsNodes().isNotEmpty()) {
      composeTestRule.onNodeWithText(continueText).performClick()
    }
    waitUntilTagExists(LoginScreenTestTags.TITLE)
    composeTestRule.onNodeWithTag(LoginScreenTestTags.TITLE).assertIsDisplayed()
  }

  private fun waitUntilTagExists(tag: String, timeout: Long = TIMEOUT) {
    waitUntil("the tag $tag to exist", timeout) {
      composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }
  }

  private fun waitUntilTextExists(text: String, timeout: Long = TIMEOUT) {
    waitUntil("the text \"$text\" to exist", timeout) {
      composeTestRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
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
    private const val TAG = "EndToEndVenueMapTest"
    // A real sign up and the Firestore round trips are slower than the fake auth tests
    private const val TIMEOUT = 15_000L
    private const val PASSWORD = "Password123!"
    private const val EVENT_TITLE = "Venue Map Festival"
    private const val PLACED_TASK_TITLE = "Check the stage lights"
    private const val UNPLACED_TASK_TITLE = "Count the badges"
    private const val EVENT_NOTES = "Bring water"
    private const val TASK_NOTES = "Bring the spare gels"
    private val EVENT_PLACE = Location("Parc de Vidy, Lausanne, Vaud", GeoPosition(46.5137, 6.6012))
    private val TASK_PLACE = Location("Main stage, north corner", GeoPosition(46.514, 6.6005))
    private val MEMBER_EMAIL = "e2e-map-member-${UUID.randomUUID()}@festivar.test"
    private val EVENT_OWNER_EMAIL = "e2e-map-owner-${UUID.randomUUID()}@festivar.test"

    private lateinit var event: Event

    /** The task the organizer seeded with a place. */
    private lateinit var placedTask: Task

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
      // No journey may reach the real place search: any screen that asks gets an error
      LocationRepositoryProvider.repository = LocationRepository {
        throw IOException("The place search is not called from an end-to-end test")
      }

      // An earlier run that crashed may have left its event behind
      asAnonymousUser { logged("delete leftover test events") { deleteTheTestEvents() } }

      val owner = runBlocking {
        val users = UsersRepositoryFirebase(Firebase.firestore)
        val authRepository = AuthRepositoryFirebase(usersRepository = users)
        authRepository.signUpWithEmailAndPassword(EVENT_OWNER_EMAIL, PASSWORD).getOrThrow().let {
          users.getUser(it.uid)
        }
      }
      val start = ZonedDateTime.now().plusDays(1)
      event =
          Event(
              eventId = "e2e-map-${UUID.randomUUID()}",
              ownerId = owner.uid,
              title = EVENT_TITLE,
              members = listOf(owner),
              startDate = start,
              endDate = start.plusHours(5),
              location = EVENT_PLACE,
          )
      placedTask =
          Task(
              taskId = "e2e-map-task-${UUID.randomUUID()}",
              eventId = event.eventId,
              title = PLACED_TASK_TITLE,
              ownerId = owner.uid,
              location = TASK_PLACE,
          )
      val unplacedTask =
          Task(
              taskId = "e2e-map-task-${UUID.randomUUID()}",
              eventId = event.eventId,
              title = UNPLACED_TASK_TITLE,
              ownerId = owner.uid,
          )
      runBlocking {
        EventRepositoryFirebase(Firebase.firestore).addEvent(event)
        // Added by their owner, who is still signed in
        val tasks = TaskRepositoryFirebase(Firebase.firestore)
        tasks.addTask(placedTask)
        tasks.addTask(unplacedTask)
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
      for (email in listOf(MEMBER_EMAIL, EVENT_OWNER_EMAIL)) {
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
