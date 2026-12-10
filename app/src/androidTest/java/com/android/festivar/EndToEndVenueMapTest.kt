// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
package com.android.festivar

import android.util.Log
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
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
import com.android.festivar.model.chat.ChatRepositoryFirebase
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
import com.android.festivar.model.task.Task
import com.android.festivar.model.task.TaskRepositoryFirebase
import com.android.festivar.model.user.UsersRepositoryFirebase
import com.android.festivar.model.user.UsersRepositoryProvider
import com.android.festivar.ui.authentication.login.LoginScreenTestTags
import com.android.festivar.ui.authentication.signup.SignUpScreenTestTags
import com.android.festivar.ui.components.datetime.pickDays
import com.android.festivar.ui.components.layout.BottomNavigationBarTestTags
import com.android.festivar.ui.components.layout.NavigationTab
import com.android.festivar.ui.components.map.FullScreenMapTestTags
import com.android.festivar.ui.components.map.MapCardTestTags
import com.android.festivar.ui.event.EventFormTestTags
import com.android.festivar.ui.event.details.EventDetailsScreenTestTags
import com.android.festivar.ui.event.join.JoinEventScreenTestTags
import com.android.festivar.ui.event.map.EventMapTestTags
import com.android.festivar.ui.event.overview.EventsOverviewScreenTestTags
import com.android.festivar.ui.profile.ProfileScreenTestTags
import com.android.festivar.ui.task.TaskFormTags
import com.android.festivar.ui.task.details.TaskDetailsScreenTestTags
import com.android.festivar.ui.task.details.TaskMapCardTestTags
import com.android.festivar.ui.task.details.taskDetailsShow
import com.android.festivar.ui.task.overview.TaskOverviewScreenTestTags
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.firestore
import java.io.IOException
import java.time.LocalDate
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
 * An organizer types the place of a new event and of a new task, meets a failed search and a search
 * that finds nothing on the way, and finds both places on the details and on the event map. A staff
 * member sees the places the organizer stored, and an edit that leaves a place alone keeps it. The
 * place search is replaced by one with fixed answers, so no journey reaches Nominatim.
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

      openTaskFromTheBoard(placedTask)
      assertTheTaskShowsItsPlace()

      // A task stored without a place has neither the line nor the map
      Espresso.pressBack()
      waitUntilTagExists(TaskOverviewScreenTestTags.TITLE)
      openTaskFromTheBoard(unplacedTask)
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
      waitUntilTagExists(EventFormTestTags.LOCATION_FIELD)
      composeTestRule
          .onNodeWithTag(EventFormTestTags.LOCATION_FIELD)
          .assertTextContains(EVENT_PLACE.name)
      composeTestRule
          .onNodeWithTag(EventFormTestTags.DESCRIPTION_FIELD)
          .performScrollTo()
          .performTextInput(EVENT_NOTES)
      Espresso.closeSoftKeyboard()
      composeTestRule
          .onNodeWithTag(EventFormTestTags.SUBMIT_BUTTON)
          .assertIsEnabled()
          .performClick()
      waitUntilTagExists(EventDetailsScreenTestTags.DESCRIPTION)
      composeTestRule
          .onNodeWithTag(EventDetailsScreenTestTags.DESCRIPTION)
          .assertTextEquals(EVENT_NOTES)
      assertTheEventShowsItsPlace()

      // The same for a task: its form shows the place, and the save keeps it
      openTheBoard()
      openTaskFromTheBoard(placedTask)
      waitUntilTagExists(TaskDetailsScreenTestTags.MORE_ACTIONS_BUTTON)
      composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.MORE_ACTIONS_BUTTON).performClick()
      waitUntilTagExists(TaskDetailsScreenTestTags.EDIT_MENU_ITEM)
      composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.EDIT_MENU_ITEM).performClick()
      waitUntilTagExists(TaskFormTags.LOCATION_FIELD)
      composeTestRule.onNodeWithTag(TaskFormTags.LOCATION_FIELD).assertTextContains(TASK_PLACE.name)
      composeTestRule
          .onNodeWithTag(TaskFormTags.DESCRIPTION_FIELD)
          .performScrollTo()
          .performTextInput(TASK_NOTES)
      Espresso.closeSoftKeyboard()
      composeTestRule.onNodeWithTag(TaskFormTags.SUBMIT_BUTTON).assertIsEnabled().performClick()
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

  /**
   * Breaks if the event form does not say that a place search failed or found nothing, if a place
   * typed and chosen in the event or the task form is not saved with its name and position, if the
   * event details do not show it and open the event map from their map card, if the task details do
   * not show the chosen place, or if the event map does not offer the task chips once a task of the
   * event has a place.
   */
  @Test
  fun theOrganizerPlacesANewEventAndATaskByTypingTheirPlace() {
    try {
      logIn(EVENT_OWNER_EMAIL)
      // The owner already has the seeded event, so Create sits in the menu of the floating button
      waitUntilTagExists(EventsOverviewScreenTestTags.EVENT_ACTIONS_BUTTON)
      composeTestRule
          .onNodeWithTag(EventsOverviewScreenTestTags.EVENT_ACTIONS_BUTTON)
          .performClick()
      waitUntilTagExists(EventsOverviewScreenTestTags.CREATE_EVENT_BUTTON)
      composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.CREATE_EVENT_BUTTON).performClick()
      waitUntilTagExists(EventFormTestTags.NAME_FIELD)
      composeTestRule
          .onNodeWithTag(EventFormTestTags.NAME_FIELD)
          .performTextInput(CREATED_EVENT_TITLE)
      Espresso.closeSoftKeyboard()
      val today = LocalDate.now()
      composeTestRule.pickDays(EventFormTestTags.DATES_FIELD, today.plusDays(1), today.plusDays(2))

      val locationField = composeTestRule.onNodeWithTag(EventFormTestTags.LOCATION_FIELD)
      locationField.performScrollTo().performTextInput(FAILED_QUERY)
      assertSearchMessage(EventFormTestTags.LOCATION_ERROR, R.string.location_search_error_title)
      composeTestRule.onNodeWithTag(EventFormTestTags.LOCATION_RESULT).assertDoesNotExist()

      locationField.performTextReplacement(EMPTY_QUERY)
      assertSearchMessage(
          EventFormTestTags.LOCATION_NO_RESULT,
          R.string.location_search_no_result_title,
      )
      composeTestRule.onNodeWithTag(EventFormTestTags.LOCATION_ERROR).assertDoesNotExist()

      chooseThePlace(locationField, EventFormTestTags.LOCATION_RESULT, EVENT_QUERY, SEARCHED_PLACE)
      composeTestRule.onNodeWithTag(EventFormTestTags.LOCATION_NO_RESULT).assertDoesNotExist()

      Espresso.closeSoftKeyboard()
      composeTestRule
          .onNodeWithTag(EventFormTestTags.SUBMIT_BUTTON)
          .assertIsEnabled()
          .performClick()
      waitUntilTagExists(EventDetailsScreenTestTags.EVENT_NAME)
      composeTestRule
          .onNodeWithTag(EventDetailsScreenTestTags.EVENT_NAME)
          .assertTextEquals(CREATED_EVENT_TITLE)
      assertTheEventShowsItsPlace(SEARCHED_PLACE)

      // The map card opens the event map, loaded once its back button shows; no task has a place
      // yet, so it offers no task chips
      openTheEventMap()
      composeTestRule.onNodeWithTag(EventMapTestTags.CHIP_ALL).assertDoesNotExist()
      leaveTheEventMap()

      // A task gets its place the same way, and its details show it
      openTheBoard()
      waitUntilTagExists(TaskOverviewScreenTestTags.ADD_TASK)
      composeTestRule.onNodeWithTag(TaskOverviewScreenTestTags.ADD_TASK).performClick()
      waitUntilTagExists(TaskFormTags.TITLE_FIELD)
      composeTestRule.onNodeWithTag(TaskFormTags.TITLE_FIELD).performTextInput(CREATED_TASK_TITLE)
      chooseThePlace(
          composeTestRule.onNodeWithTag(TaskFormTags.LOCATION_FIELD).performScrollTo(),
          TaskFormTags.LOCATION_RESULT,
          TASK_QUERY,
          SEARCHED_TASK_PLACE,
      )
      // The create button sits in the bottom bar, outside the scrolling form
      Espresso.closeSoftKeyboard()
      composeTestRule.onNodeWithTag(TaskFormTags.SUBMIT_BUTTON).assertIsEnabled().performClick()
      waitUntil("the details of the task $CREATED_TASK_TITLE", TIMEOUT) {
        composeTestRule.taskDetailsShow(CREATED_TASK_TITLE)
      }
      assertTheTaskShowsItsPlace(SEARCHED_TASK_PLACE)

      // Back on the event, its map now offers the chips of the tasks placed on it
      Espresso.pressBack()
      waitUntilTagExists(TaskOverviewScreenTestTags.TITLE)
      Espresso.pressBack()
      waitUntilTagExists(EventDetailsScreenTestTags.EVENT_NAME)
      openTheEventMap()
      waitUntilTagExists(EventMapTestTags.CHIP_ALL)
      leaveTheEventMap()

      // Both places are stored with the name and the position that the search gave
      val ownerId = checkNotNull(Firebase.auth.currentUser?.uid)
      runBlocking {
        val saved =
            EventRepositoryFirebase(Firebase.firestore).getEventsForUser(ownerId).single {
              it.title == CREATED_EVENT_TITLE
            }
        assertEquals("The event lost its place", SEARCHED_PLACE, saved.location)
        val task =
            TaskRepositoryFirebase(Firebase.firestore).getAllTasks(saved.eventId).single {
              it.title == CREATED_TASK_TITLE
            }
        assertEquals("The task lost its place", SEARCHED_TASK_PLACE, task.location)
      }
    } finally {
      Firebase.auth.signOut()
    }
  }

  /**
   * Types [query] in the location field [field], waits for the result [place] tagged [resultTag]
   * and chooses it, which writes its name in the field.
   */
  private fun chooseThePlace(
      field: SemanticsNodeInteraction,
      resultTag: String,
      query: String,
      place: Location,
  ) {
    // Typing focuses the field, and the results only show under a focused field
    field.performTextClearance()
    field.performTextInput(query)
    val result = hasTestTag(resultTag) and hasText(place.name)
    waitUntil("the place ${place.name} to be found", TIMEOUT) {
      composeTestRule.onAllNodes(result).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNode(result).performClick()
    field.assertTextContains(place.name)
  }

  /**
   * From the event details, opens the full-screen event map from the map card. Its back button only
   * shows once the event is loaded with a place, as loading and errors have their own screens.
   */
  private fun openTheEventMap() {
    composeTestRule.onNodeWithTag(MapCardTestTags.CARD).performScrollTo().performClick()
    waitUntilTagExists(FullScreenMapTestTags.BACK_BUTTON)
  }

  /** Leaves the event map with its back button, back to the event details. */
  private fun leaveTheEventMap() {
    composeTestRule.onNodeWithTag(FullScreenMapTestTags.BACK_BUTTON).performClick()
    waitUntilTagExists(EventDetailsScreenTestTags.EVENT_NAME)
  }

  /** Waits for the message [tag] under the location field and checks that it reads [textId]. */
  private fun assertSearchMessage(tag: String, textId: Int) {
    waitUntilTagExists(tag)
    val text = InstrumentationRegistry.getInstrumentation().targetContext.getString(textId)
    composeTestRule.onNode(hasTestTag(tag) and hasAnyDescendant(hasText(text))).assertIsDisplayed()
  }

  /** The event details name the place of the event after its dates and draw its map card. */
  private fun assertTheEventShowsItsPlace(place: Location = EVENT_PLACE) {
    waitUntilTagExists(EventDetailsScreenTestTags.SUBTITLE)
    composeTestRule
        .onNodeWithTag(EventDetailsScreenTestTags.SUBTITLE)
        .assertTextContains(place.name, substring = true)
    composeTestRule.onNodeWithTag(MapCardTestTags.CARD).performScrollTo().assertIsDisplayed()
  }

  /** The task details show the place line, and the map card with the address under it. */
  private fun assertTheTaskShowsItsPlace(place: Location = TASK_PLACE) {
    val line =
        InstrumentationRegistry.getInstrumentation()
            .targetContext
            .getString(R.string.details_location, place.name)
    waitUntilTagExists(TaskDetailsScreenTestTags.PLACE)
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.PLACE).assertTextEquals(line)
    composeTestRule.onNodeWithTag(MapCardTestTags.CARD).performScrollTo().assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(TaskMapCardTestTags.ADDRESS)
        .performScrollTo()
        .assertTextEquals(place.name)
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
   *
   * The write is sent by the member's own session, with the owner only named as the actor. That
   * passes because `firestore.rules` lets any signed-in user write. Once the rules check roles, it
   * has to be sent by the owner's session: signing the owner in here would sign the member out of
   * the running app, so the promotion will need its own step then.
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

  private fun openTaskFromTheBoard(task: Task) {
    val row = TaskOverviewScreenTestTags.row(task.taskId)
    waitUntilTagExists(row)
    composeTestRule.onNodeWithTag(row).performClick()
    waitUntil("the details of the task " + task.title, TIMEOUT) {
      composeTestRule.taskDetailsShow(task.title)
    }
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
    private const val FAILED_QUERY = "Search unavailable"
    private const val EMPTY_QUERY = "Made-up venue"
    private const val EVENT_QUERY = "Esplanade"
    private const val TASK_QUERY = "Info desk"
    private val SEEDED_EVENT_ID = "e2e-map-" + UUID.randomUUID()
    private val CREATED_EVENT_TITLE = "Esplanade Festival " + UUID.randomUUID().toString().take(8)
    private const val CREATED_TASK_TITLE = "Staff the info desk"
    private val SEARCHED_PLACE =
        Location("Esplanade de Montbenon, Lausanne", GeoPosition(46.5199, 6.6266))
    private val SEARCHED_TASK_PLACE =
        Location("Info desk, Esplanade de Montbenon", GeoPosition(46.5203, 6.6259))
    private val EVENT_PLACE = Location("Parc de Vidy, Lausanne, Vaud", GeoPosition(46.5137, 6.6012))
    private val TASK_PLACE = Location("Main stage, north corner", GeoPosition(46.514, 6.6005))
    private val MEMBER_EMAIL = "e2e-map-member-${UUID.randomUUID()}@festivar.test"
    private val EVENT_OWNER_EMAIL = "e2e-map-owner-${UUID.randomUUID()}@festivar.test"

    private lateinit var event: Event

    /** The task the organizer seeded with a place. */
    private lateinit var placedTask: Task

    /** The task the organizer seeded without a place. */
    private lateinit var unplacedTask: Task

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

    /**
     * Deletes the events of this run that [ownerId] owns: the seeded one and the one created
     * through the form, with their tasks and their chats.
     */
    private suspend fun deleteTheTestEvents(ownerId: String) {
      val tasks = TaskRepositoryFirebase(Firebase.firestore)
      val chats = ChatRepositoryFirebase(Firebase.firestore)
      val snapshots =
          Firebase.firestore.collection("events").whereEqualTo("ownerId", ownerId).get().await()
      snapshots.documents
          .filter { it.id == SEEDED_EVENT_ID || it.getString("title") == CREATED_EVENT_TITLE }
          .forEach { document ->
            logged("delete tasks of " + document.id) {
              tasks.getAllTasks(document.id).forEach { task ->
                logged("delete task " + task.taskId) { tasks.deleteTask(task.taskId) }
              }
            }
            // Creating an event through the form also creates its default chat
            logged("delete the chats of " + document.id) {
              chats.getChatsForEvent(document.id).forEach { chats.deleteChat(it.chatId) }
            }
            logged("delete event " + document.id) { document.reference.delete().await() }
          }
    }

    @JvmStatic
    @BeforeClass
    fun seedTheEvent() {
      FirebaseEmulatorSetup.configure()
      // Another test class may have left a fake users repository or a signed in user behind
      UsersRepositoryProvider.reset()
      Firebase.auth.signOut()
      ConnectivityRepositoryProvider.repository = ConnectivityRepositoryLocal(online = true)
      // No journey may reach the real place search: it gets fixed answers instead
      LocationRepositoryProvider.repository = LocationRepository { query ->
        when (query.trim()) {
          FAILED_QUERY -> throw IOException("Place search unavailable")
          EVENT_QUERY -> listOf(SEARCHED_PLACE)
          TASK_QUERY -> listOf(SEARCHED_TASK_PLACE)
          else -> emptyList()
        }
      }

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
              eventId = SEEDED_EVENT_ID,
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
      unplacedTask =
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
      try {
        // An Auth account can only be deleted by itself.
        for (email in listOf(EVENT_OWNER_EMAIL, MEMBER_EMAIL)) {
          runCatching {
            asTheUser(email) { uid ->
              if (email == EVENT_OWNER_EMAIL) {
                logged("delete the test events") { deleteTheTestEvents(uid) }
              }
              logged("delete the profile of $email") {
                UsersRepositoryFirebase(Firebase.firestore).deleteUser(uid)
              }
              logged("delete the account of $email") {
                Firebase.auth.currentUser?.delete()?.await()
              }
            }
          }
              .onFailure { Log.w(TAG, "$email could not sign in to clean up", it) }
        }
      } finally {
        LocationRepositoryProvider.reset()
        ConnectivityRepositoryProvider.reset()
        Firebase.auth.signOut()
      }
    }
  }
}
