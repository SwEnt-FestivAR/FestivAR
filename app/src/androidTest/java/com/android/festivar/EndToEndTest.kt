// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Fable 5.1 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Gemini <noreply@google.com>
package com.android.festivar

import android.util.Log
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onChild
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
import com.android.festivar.model.connectivity.ConnectivityRepositoryLocal
import com.android.festivar.model.connectivity.ConnectivityRepositoryProvider
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventRepositoryFirebase
import com.android.festivar.model.event.joinCodeOf
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.map.LocationRepository
import com.android.festivar.model.map.LocationRepositoryProvider
import com.android.festivar.model.task.Task
import com.android.festivar.model.task.TaskRepositoryFirebase
import com.android.festivar.model.user.UsersRepositoryFirebase
import com.android.festivar.model.user.UsersRepositoryProvider
import com.android.festivar.model.voicenote.VoiceNote
import com.android.festivar.ui.authentication.login.LoginScreenTestTags
import com.android.festivar.ui.authentication.signup.SignUpScreenTestTags
import com.android.festivar.ui.components.datetime.pickDays
import com.android.festivar.ui.components.layout.BottomNavigationBarTestTags
import com.android.festivar.ui.components.layout.NavigationSubScreen
import com.android.festivar.ui.components.layout.NavigationTab
import com.android.festivar.ui.components.people.PeopleCardTestTags
import com.android.festivar.ui.event.create.CreateEventScreenTestTags
import com.android.festivar.ui.event.details.EventDetailsScreenTestTags
import com.android.festivar.ui.event.join.JoinEventScreenTestTags
import com.android.festivar.ui.event.overview.EventsOverviewScreenTestTags
import com.android.festivar.ui.profile.ProfileScreenTestTags
import com.android.festivar.ui.task.create.CreateTaskScreenTestTags
import com.android.festivar.ui.task.details.TaskDetailsScreenTestTags
import com.android.festivar.ui.task.mytasks.MyTasksScreenTestTags
import com.android.festivar.ui.task.overview.TaskOverviewScreenTestTags
import com.android.festivar.ui.voicenote.VoiceNoteRecordTestTags
import com.android.festivar.ui.voicenote.VoiceNoteTestTags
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
 * The end-to-end journeys of the app, on the real [MainActivity] with the real
 * `AuthRepositoryFirebase` and the real Firestore repositories, all talking to the Firebase
 * emulators: no fake repository and no start destination override.
 *
 * The flow of the M2 journeys in one sentence: a first new member signs up, joins the seeded event
 * by its code, reads its join code, opens the task board with the bottom bar, adds two tasks and
 * deletes one after declining once; a second adds a task, checks its empty voice note, takes it,
 * finds it in My tasks and gives it back; and a third opens the organizer's voice-note task
 * read-only, takes it, marks it done and finds it still done after logging back in.
 *
 * The member journey: sign up, join a seeded event by its code, open it, see its tasks, add one,
 * take it, sign out. The organizer journey: sign up, create an event, find it in the overview, open
 * it. The rule launches the activity before any `@Before`, so the emulators are configured and the
 * event is seeded in the class level [seedTheEvent], and everything the journeys created is removed
 * in [cleanUp]. Each journey ends signed out so the next starts on the login screen.
 */
@RunWith(AndroidJUnit4::class)
class EndToEndTest {
  /**
   * Keeps the app online whatever the network of the emulator, so that the delete actions can be
   * tapped. It runs before the activity starts, since the app reads the connectivity state then.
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
   * Breaks if a new member, on the real app and the Firebase emulators, cannot walk the whole
   * journey: sign up and land on the empty events overview with its Join button, type the join code
   * of the seeded event and join it, land on its details with its title, open its tasks as a team
   * lead, add a task through the create form, land on the details of the new task and take it so
   * that Give back shows, go back to the overview and find the taken task under the Mine chip, go
   * back through the details to the events and find the event under the upcoming chip, sign out
   * from the profile, sign back in through the login form and find the event again. It also breaks
   * if the join or the task are not stored: the event does not list the member, the member does not
   * list the event, or the task does not belong to the event with the member on it.
   */
  @Test
  fun aNewMemberSignsUpJoinsAnEventByItsCodeAddsATaskTakesItAndSignsOut() {
    try {
      signUp(MEMBER_EMAIL)

      // A new member has no event yet, so the overview shows its empty state with the join button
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
      promoteTo(Role.TEAM_LEAD)

      // Its tasks: none yet, so the member adds one and saving opens its details
      composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.SEE_TASKS_BUTTON).performClick()
      waitUntilTagExists(TaskOverviewScreenTestTags.ADD_TASK)
      composeTestRule.onNodeWithTag(TaskOverviewScreenTestTags.ADD_TASK).performClick()
      waitUntilTagExists(CreateTaskScreenTestTags.TITLE_FIELD)
      composeTestRule
          .onNodeWithTag(CreateTaskScreenTestTags.TITLE_FIELD)
          .performTextInput(TASK_TITLE)
      // The create button sits in the bottom bar, outside the scrolling form
      Espresso.closeSoftKeyboard()
      composeTestRule
          .onNodeWithTag(CreateTaskScreenTestTags.CREATE_BUTTON)
          .assertIsEnabled()
          .performClick()

      // The new task is already open on its details, and taking it offers to give it back
      waitUntilTagExists(TaskDetailsScreenTestTags.TAKE_BUTTON)
      composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.TAKE_BUTTON).performClick()
      waitUntilTagExists(TaskDetailsScreenTestTags.GIVE_BACK_BUTTON)

      // Back to the overview: the taken task is full, so it left the Open chip and is found under
      // Mine. Then back through the details to the events, where the event is now listed under the
      // upcoming chip; the keyboard is closed first, or back would only dismiss it
      Espresso.closeSoftKeyboard()
      Espresso.pressBack()
      waitUntilTagExists(TaskOverviewScreenTestTags.TITLE)
      composeTestRule.onNodeWithTag(TaskOverviewScreenTestTags.CHIP_MINE).performClick()
      waitUntilTextExists(TASK_TITLE)
      Espresso.pressBack()
      waitUntilTagExists(EventDetailsScreenTestTags.EVENT_NAME)
      Espresso.pressBack()
      waitUntilTagExists(EventsOverviewScreenTestTags.UPCOMING_CHIP)
      composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.UPCOMING_CHIP).performClick()
      waitUntilTagExists(EventsOverviewScreenTestTags.getTestTagForEventItem(event))

      signOutFromTheProfile(MEMBER_EMAIL)

      // Signing back in through the login form lists the joined event again
      logIn(MEMBER_EMAIL)
      composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.UPCOMING_CHIP).performClick()
      waitUntilTagExists(EventsOverviewScreenTestTags.getTestTagForEventItem(event))
      signOutFromTheProfile(MEMBER_EMAIL)

      // The join and the task are stored: the event lists the member, the member lists the event,
      // and the task belongs to the event with the member on it
      asTheUser(MEMBER_EMAIL) { uid ->
        val stored = EventRepositoryFirebase(Firebase.firestore).getEvent(event.eventId)
        assertTrue("The event does not list the new member", stored.members.any { it.uid == uid })
        val user = UsersRepositoryFirebase(Firebase.firestore).getUser(uid)
        assertTrue("The member does not list the joined event", event.eventId in user.joinedEvents)
        val tasks = TaskRepositoryFirebase(Firebase.firestore).getAllTasks(event.eventId)
        val task = tasks.single { it.title == TASK_TITLE }
        assertTrue("The task is not taken by the member", task.assignees.any { it.uid == uid })
      }
    } finally {
      Firebase.auth.signOut()
    }
  }

  /**
   * Breaks if a first new member, who signs up and joins the seeded event, does not see on its
   * details the join code they typed, cannot open its task board with the bottom bar (Events nested
   * under the tasks disc, with the right tab highlighted), cannot add two tasks from the board, or
   * cannot delete one of them through the owner menu: the creator of a task gets no Delete,
   * declining the confirmation deletes anyway, or confirming does not return to a board without it.
   * It also breaks if, at the end, the deleted task is still listed or stored, or the task the
   * member kept is no longer stored free.
   */
  @Test
  fun aMemberReadsTheJoinCodeOpensTheBoardAndDeletesATaskTheyAdded() {
    try {
      signUp(BOARD_MEMBER_EMAIL)
      joinTheSeededEvent()

      // Every member sees the join code of the event they joined, the one they typed
      composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.JOIN_CODE_ROW).assertIsDisplayed()
      composeTestRule
          .onNodeWithTag(EventDetailsScreenTestTags.JOIN_CODE_VALUE, useUnmergedTree = true)
          .assertTextEquals(joinCodeOf(event))

      promoteTo(Role.TEAM_LEAD)
      openTheBoard()
      assertTheBoardBar()

      // Other journeys leave their own tasks here, so the board is not assumed empty
      addTaskFromTheBoard(BOARD_TASK_TITLE)
      addTaskFromTheBoard(DELETED_TASK_TITLE)
      deleteTheTaskAfterDecliningOnce(DELETED_TASK_TITLE)
      composeTestRule.onNodeWithText(BOARD_TASK_TITLE).assertIsDisplayed()

      signOutFromTheProfile(BOARD_MEMBER_EMAIL)

      // The deleted task is gone, and the one the member kept is still there and free
      asTheUser(BOARD_MEMBER_EMAIL) {
        val tasks = TaskRepositoryFirebase(Firebase.firestore).getAllTasks(event.eventId)
        assertTrue(
            "The deleted task is still stored",
            tasks.none { it.title == DELETED_TASK_TITLE },
        )
        val kept = tasks.single { it.title == BOARD_TASK_TITLE }
        assertTrue("The kept task has an assignee", kept.assignees.isEmpty())
      }
    } finally {
      Firebase.auth.signOut()
    }
  }

  /**
   * Breaks if a second new member, who signs up, joins the seeded event, adds a task and opens it,
   * does not find the app wired with its voice note services (an empty voice note section with the
   * record bar ready), sees the bottom bar follow them wrongly from the board to the task and to My
   * tasks, cannot take the task and see themselves under On this task, does not find the taken task
   * in My tasks or cannot open it from there, or cannot give it back after keeping it once with the
   * On this task section gone. It also breaks if, at the end, the task still has an assignee or a
   * voice note nobody recorded, or the member no longer lists the joined event.
   */
  @Test
  fun aMemberTakesATaskFindsItInMyTasksAndGivesItBack() {
    try {
      signUp(M2_MEMBER_EMAIL)
      joinTheSeededEvent()
      promoteTo(Role.TEAM_LEAD)
      openTheBoard()
      addTaskFromTheBoard(M2_TASK_TITLE)

      composeTestRule.onNodeWithText(M2_TASK_TITLE).performClick()
      waitUntilTagExists(TaskDetailsScreenTestTags.TAKE_BUTTON)
      assertTheBarNests(NavigationTab.EVENTS, NavigationSubScreen.TASK_DETAILS)
      assertTheOwnVoiceNoteIsEmptyAndReadyToRecord()

      takeTheTaskAndSeeOnThisTask()
      openTheTaskFromMyTasks(M2_TASK_TITLE)
      giveTheTaskBackAfterKeepingItOnce()

      signOutFromTheProfile(M2_MEMBER_EMAIL)

      // The task is free again and carries no voice note, and the member still lists the event
      asTheUser(M2_MEMBER_EMAIL) { uid ->
        val tasks = TaskRepositoryFirebase(Firebase.firestore).getAllTasks(event.eventId)
        val task = tasks.single { it.title == M2_TASK_TITLE }
        assertTrue("The task still has an assignee", task.assignees.isEmpty())
        assertTrue("The task has a voice note nobody recorded", task.voiceNote == null)
        val user = UsersRepositoryFirebase(Firebase.firestore).getUser(uid)
        assertTrue("The member does not list the joined event", event.eventId in user.joinedEvents)
      }
    } finally {
      Firebase.auth.signOut()
    }
  }

  /**
   * Breaks if a third new member, who joins the seeded event as staff, gets the Add task button, or
   * opens the organizer's task and does not find it open, read-only (no edit or delete menu) and
   * with the organizer's voice note to listen to but not to delete or record over. It also breaks
   * if they cannot take the task and mark it done, if the stored task is not done with the
   * volunteer on it, has another owner or a changed voice note, or if after signing back in the
   * task is not under the Done chip of the board, still done and without Mark done.
   */
  @Test
  fun aVolunteerOpensTheOrganizersVoiceNoteTakesTheTaskAndMarksItDone() {
    try {
      signUp(VOLUNTEER_EMAIL)
      joinTheSeededEvent()
      promoteTo(Role.STAFF)
      openTheBoard()

      // A staff member sees the tasks but may not create one
      waitUntilTextExists(SEEDED_TASK_TITLE)
      composeTestRule.onNodeWithTag(TaskOverviewScreenTestTags.ADD_TASK).assertDoesNotExist()
      composeTestRule.onNodeWithText(SEEDED_TASK_TITLE).performClick()
      waitUntilTagExists(TaskDetailsScreenTestTags.TAKE_BUTTON)
      assertTheBarNests(NavigationTab.EVENTS, NavigationSubScreen.TASK_DETAILS)
      assertTheStatusIs(R.string.details_status_open)
      assertTheTaskCannotBeEdited()
      assertTheVoiceNoteIsTheOrganizersToListenTo()

      takeTheTaskAndMarkItDone()

      signOutFromTheProfile(VOLUNTEER_EMAIL)

      // The task is done and taken by the volunteer, and the organizer's voice note is untouched
      asTheUser(VOLUNTEER_EMAIL) { uid ->
        val task = TaskRepositoryFirebase(Firebase.firestore).getTask(seededTask.taskId)
        assertTrue("The task is not stored as done", task.completed)
        assertTrue("The volunteer is not on the task", task.assignees.any { it.uid == uid })
        // The time of the note is not compared: it is stored as text and read back
        assertEquals("The voice note changed", seededTask.voiceNote?.id, task.voiceNote?.id)
        assertEquals(seededTask.voiceNote?.audioUrl, task.voiceNote?.audioUrl)
        assertEquals(seededTask.voiceNote?.duration, task.voiceNote?.duration)
        assertEquals("The task changed owner", seededTask.ownerId, task.ownerId)
      }

      // A new session finds the same state: the Done chip of the board lists the task as done
      logIn(VOLUNTEER_EMAIL)
      openTheEventFromTheOverview()
      openTheBoard()
      composeTestRule.onNodeWithTag(TaskOverviewScreenTestTags.CHIP_DONE).performClick()
      waitUntilTextExists(SEEDED_TASK_TITLE)
      composeTestRule.onNodeWithText(SEEDED_TASK_TITLE).performClick()
      waitUntilTagExists(TaskDetailsScreenTestTags.STATUS_BADGE)
      assertTheStatusIs(R.string.details_status_done)
      composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.MARK_DONE_BUTTON).assertDoesNotExist()
      signOutFromTheProfile(VOLUNTEER_EMAIL)
    } finally {
      Firebase.auth.signOut()
    }
  }

  /**
   * Breaks if a new organizer, on the real app and the Firebase emulators, cannot sign up, open
   * Create from the empty events overview, fill the name, the days of tomorrow and the day after
   * and the place, and create the event, or if the saved event does not return to the overview
   * listed under the upcoming chip, does not open on its details with its title, or back from them
   * does not return to the overview. It also breaks if, after signing out, the stored event does
   * not list its creator as a member.
   */
  @Test
  fun aNewOrganizerSignsUpCreatesAnEventAndFindsIt() {
    try {
      signUp(ORGANIZER_EMAIL)

      waitUntilTagExists(EventsOverviewScreenTestTags.CREATE_EVENT_BUTTON)
      composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.CREATE_EVENT_BUTTON).performClick()
      waitUntilTagExists(CreateEventScreenTestTags.NAME_FIELD)
      composeTestRule
          .onNodeWithTag(CreateEventScreenTestTags.NAME_FIELD)
          .performTextInput(CREATED_EVENT_TITLE)
      Espresso.closeSoftKeyboard()
      // The real clock is needed: the event must be upcoming to show in the lists checked below
      val today = LocalDate.now()
      composeTestRule.pickDays(
          CreateEventScreenTestTags.DATES_FIELD,
          today.plusDays(1),
          today.plusDays(2),
      )
      composeTestRule
          .onNodeWithTag(CreateEventScreenTestTags.LOCATION_FIELD)
          .performTextInput("Vidy")
      Espresso.closeSoftKeyboard()
      composeTestRule.onNodeWithTag(CreateEventScreenTestTags.CREATE_BUTTON).performClick()

      // A saved event returns to the overview and is listed under the upcoming chip
      waitUntilTagExists(EventsOverviewScreenTestTags.UPCOMING_CHIP)
      composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.UPCOMING_CHIP).performClick()
      waitUntilTextExists(CREATED_EVENT_TITLE)
      composeTestRule.onNodeWithText(CREATED_EVENT_TITLE).performClick()
      waitUntilTagExists(EventDetailsScreenTestTags.EVENT_NAME)
      composeTestRule
          .onNodeWithTag(EventDetailsScreenTestTags.EVENT_NAME)
          .assertTextEquals(CREATED_EVENT_TITLE)
      Espresso.pressBack()
      waitUntilTagExists(EventsOverviewScreenTestTags.TITLE)

      signOutFromTheProfile(ORGANIZER_EMAIL)

      // The organizer is the first member of the event they created
      asTheUser(ORGANIZER_EMAIL) { uid ->
        val created =
            EventRepositoryFirebase(Firebase.firestore).getEventsForUser(uid).single {
              it.title == CREATED_EVENT_TITLE
            }
        assertTrue("The creator is not a member", created.members.any { it.uid == uid })
      }
    } finally {
      Firebase.auth.signOut()
    }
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

  /**
   * Opens the task [title] of the board, deletes it through the owner menu after declining once:
   * declining leaves the task open, confirming returns to the board, which no longer lists it.
   */
  private fun deleteTheTaskAfterDecliningOnce(title: String) {
    composeTestRule.onNodeWithText(title).performClick()
    openTheDeleteConfirmation()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.DELETE_DISMISS_BUTTON).performClick()
    waitUntilTagGone(TaskDetailsScreenTestTags.DELETE_DIALOG)
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.TITLE).assertTextEquals(title)

    openTheDeleteConfirmation()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.DELETE_CONFIRM_BUTTON).performClick()
    waitUntilTagExists(TaskOverviewScreenTestTags.ADD_TASK)
    waitUntilTextGone(title)
  }

  /** On the details of a task its owner opened, asks to delete it and waits for the dialog. */
  private fun openTheDeleteConfirmation() {
    waitUntilTagExists(TaskDetailsScreenTestTags.MORE_ACTIONS_BUTTON)
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.MORE_ACTIONS_BUTTON).performClick()
    waitUntilTagExists(TaskDetailsScreenTestTags.DELETE_MENU_ITEM)
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.DELETE_MENU_ITEM).performClick()
    waitUntilTagExists(TaskDetailsScreenTestTags.DELETE_DIALOG)
  }

  /**
   * On a task the member added, the voice note is theirs to record: the app is wired with its real
   * voice note services, so the section is empty with the record bar ready. Nothing is recorded, as
   * a microphone on an emulator is not reliable.
   */
  private fun assertTheOwnVoiceNoteIsEmptyAndReadyToRecord() {
    waitUntilTagExists(VoiceNoteRecordTestTags.RECORD_BAR)
    composeTestRule
        .onNodeWithTag(VoiceNoteTestTags.VOICE_NOTE_EMPTY)
        .performScrollTo()
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(VoiceNoteRecordTestTags.RECORD_BAR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(VoiceNoteRecordTestTags.VOICE_NOTE_RECORD).assertIsDisplayed()
    composeTestRule.onNodeWithTag(VoiceNoteTestTags.VOICE_NOTE_PLAY).assertDoesNotExist()
  }

  /** A volunteer has no menu to edit or delete the task. */
  private fun assertTheTaskCannotBeEdited() {
    composeTestRule
        .onNodeWithTag(TaskDetailsScreenTestTags.MORE_ACTIONS_BUTTON)
        .assertDoesNotExist()
  }

  /**
   * On a task of the organizer, the voice note is credited to the organizer and can be played, but
   * not deleted, and the owner's empty row and record bar are absent.
   */
  private fun assertTheVoiceNoteIsTheOrganizersToListenTo() {
    // The author line is "<name> · <date>", read from the same string the app formats
    val credit =
        InstrumentationRegistry.getInstrumentation()
            .targetContext
            .getString(R.string.voice_note_author_other, "$OWNER_NAME $OWNER_SURNAME", "")
    waitUntilTagExists(VoiceNoteTestTags.VOICE_NOTE_AUTHOR)
    composeTestRule
        .onNodeWithTag(VoiceNoteTestTags.VOICE_NOTE_AUTHOR)
        .performScrollTo()
        .assertTextContains(credit, substring = true)
    composeTestRule
        .onNodeWithTag(VoiceNoteTestTags.VOICE_NOTE_PLAY)
        .performScrollTo()
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(VoiceNoteTestTags.VOICE_NOTE_DELETE).assertDoesNotExist()
    composeTestRule.onNodeWithTag(VoiceNoteTestTags.VOICE_NOTE_EMPTY).assertDoesNotExist()
    composeTestRule.onNodeWithTag(VoiceNoteRecordTestTags.RECORD_BAR).assertDoesNotExist()
  }

  /** Takes the open task, which then offers to give it back and shows the member on it. */
  private fun takeTheTaskAndSeeOnThisTask() {
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.TAKE_BUTTON).performClick()
    waitUntilTagExists(TaskDetailsScreenTestTags.GIVE_BACK_BUTTON)
    composeTestRule
        .onNodeWithTag(TaskDetailsScreenTestTags.ON_THIS_TASK_SECTION)
        .performScrollTo()
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(PeopleCardTestTags.COUNT, useUnmergedTree = true)
        .performScrollTo()
        .assertTextEquals("1 person")
  }

  /** Takes the open task and marks it done: the Done status replaces the actions. */
  private fun takeTheTaskAndMarkItDone() {
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.TAKE_BUTTON).performClick()
    waitUntilTagExists(TaskDetailsScreenTestTags.MARK_DONE_BUTTON)
    assertTheStatusIs(R.string.details_status_yours)
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.MARK_DONE_BUTTON).performClick()
    waitUntilTagExists(TaskDetailsScreenTestTags.MARK_DONE_CONFIRM_BUTTON)
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.MARK_DONE_CONFIRM_BUTTON).performClick()
    waitUntilTagGone(TaskDetailsScreenTestTags.MARK_DONE_BUTTON)
    assertTheStatusIs(R.string.details_status_done)
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.GIVE_BACK_BUTTON).assertDoesNotExist()
  }

  /** My tasks lists the taken task [title], and opening it from there keeps the bar on My tasks. */
  private fun openTheTaskFromMyTasks(title: String) {
    val myTasksTab = BottomNavigationBarTestTags.getTestTagForTab(NavigationTab.MY_TASKS)
    composeTestRule.onNodeWithTag(myTasksTab).performClick()
    waitUntilTagExists(MyTasksScreenTestTags.TITLE)
    composeTestRule.onNodeWithTag(myTasksTab).assertIsSelected()
    waitUntilTextExists(title)
    composeTestRule.onNodeWithText(title).performClick()
    waitUntilTagExists(TaskDetailsScreenTestTags.GIVE_BACK_BUTTON)
    assertTheBarNests(NavigationTab.MY_TASKS, NavigationSubScreen.TASK_DETAILS)
  }

  /** Giving back asks first: keeping the task leaves it taken, confirming frees it. */
  private fun giveTheTaskBackAfterKeepingItOnce() {
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.GIVE_BACK_BUTTON).performClick()
    waitUntilTagExists(TaskDetailsScreenTestTags.GIVE_BACK_DIALOG)
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.GIVE_BACK_KEEP_BUTTON).performClick()
    waitUntilTagGone(TaskDetailsScreenTestTags.GIVE_BACK_DIALOG)
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.GIVE_BACK_BUTTON).assertIsDisplayed()

    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.GIVE_BACK_BUTTON).performClick()
    waitUntilTagExists(TaskDetailsScreenTestTags.GIVE_BACK_CONFIRM_BUTTON)
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.GIVE_BACK_CONFIRM_BUTTON).performClick()
    waitUntilTagExists(TaskDetailsScreenTestTags.TAKE_BUTTON)
    composeTestRule
        .onNodeWithTag(TaskDetailsScreenTestTags.ON_THIS_TASK_SECTION)
        .assertDoesNotExist()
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
   * The status badge of the task details reads the string [status]. The pill does not merge its
   * label, so the text is on its child, as in the screen tests.
   */
  private fun assertTheStatusIs(@StringRes status: Int) {
    val text = InstrumentationRegistry.getInstrumentation().targetContext.getString(status)
    composeTestRule
        .onNodeWithTag(TaskDetailsScreenTestTags.STATUS_BADGE)
        .onChild()
        .assertTextEquals(text)
  }

  /**
   * From the board, adds the task [title] through the create form, goes back from the details it
   * opens and waits for the task to be listed on the board.
   */
  private fun addTaskFromTheBoard(title: String) {
    // The button shows once the board has read the role of the member in the event
    waitUntilTagExists(TaskOverviewScreenTestTags.ADD_TASK)
    composeTestRule.onNodeWithTag(TaskOverviewScreenTestTags.ADD_TASK).performClick()
    waitUntilTagExists(CreateTaskScreenTestTags.TITLE_FIELD)
    composeTestRule.onNodeWithTag(CreateTaskScreenTestTags.TITLE_FIELD).performTextInput(title)
    // The create button sits in the bottom bar, outside the scrolling form
    Espresso.closeSoftKeyboard()
    composeTestRule
        .onNodeWithTag(CreateTaskScreenTestTags.CREATE_BUTTON)
        .assertIsEnabled()
        .performClick()
    // Saving opens the details of the new task; the tag is waited on, with its text, because the
    // form's field holds the same text while the form leaves
    waitUntil("the details of the task \"$title\"", TIMEOUT) {
      composeTestRule.onAllNodesWithTag(TaskDetailsScreenTestTags.TITLE).fetchSemanticsNodes().any {
        it.config.getOrNull(SemanticsProperties.Text)?.joinToString("") == title
      }
    }
    Espresso.pressBack()
    waitUntilTagExists(TaskOverviewScreenTestTags.TITLE)
    waitUntilTextExists(title)
  }

  /** On the board, the bar nests the Events tab under the tasks disc. */
  private fun assertTheBoardBar() {
    composeTestRule
        .onNodeWithTag(BottomNavigationBarTestTags.BOTTOM_NAVIGATION_BAR)
        .assertIsDisplayed()
    assertTheBarNests(NavigationTab.EVENTS, NavigationSubScreen.EVENT_TASKS)
  }

  /** The bar shows [subScreen]'s disc on [tab], which is the only selected tab. */
  private fun assertTheBarNests(tab: NavigationTab, subScreen: NavigationSubScreen) {
    composeTestRule
        .onNodeWithTag(
            BottomNavigationBarTestTags.getTestTagForSubScreen(subScreen),
            useUnmergedTree = true,
        )
        .assertIsDisplayed()
    for (other in NavigationTab.entries) {
      val node = composeTestRule.onNodeWithTag(BottomNavigationBarTestTags.getTestTagForTab(other))
      if (other == tab) node.assertIsSelected() else node.assertIsNotSelected()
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

  private fun waitUntilTagGone(tag: String, timeout: Long = TIMEOUT) {
    waitUntil("the tag $tag to be gone", timeout) {
      composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty()
    }
  }

  private fun waitUntilTextGone(text: String, timeout: Long = TIMEOUT) {
    waitUntil("the text \"$text\" to be gone", timeout) {
      composeTestRule.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty()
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
    private const val TAG = "EndToEndTest"
    // A real sign up and the Firestore round trips are slower than the fake auth tests
    private const val TIMEOUT = 15_000L
    private const val PASSWORD = "Password123!"
    private const val TASK_TITLE = "Hang the banner"
    private const val M2_TASK_TITLE = "Stack the chairs"
    private const val BOARD_TASK_TITLE = "Set up the stage"
    private const val DELETED_TASK_TITLE = "Fold the flags"
    private const val SEEDED_TASK_TITLE = "Carry the speakers"
    private const val OWNER_NAME = "Ada"
    private const val OWNER_SURNAME = "Organizer"
    private const val CREATED_EVENT_TITLE = "Vidy Afterparty"
    private val MEMBER_EMAIL = "e2e-member-${UUID.randomUUID()}@festivar.test"
    private val BOARD_MEMBER_EMAIL = "e2e-board-member-${UUID.randomUUID()}@festivar.test"
    private val M2_MEMBER_EMAIL = "e2e-m2-member-${UUID.randomUUID()}@festivar.test"
    private val VOLUNTEER_EMAIL = "e2e-volunteer-${UUID.randomUUID()}@festivar.test"
    private val ORGANIZER_EMAIL = "e2e-organizer-${UUID.randomUUID()}@festivar.test"
    private val EVENT_OWNER_EMAIL = "e2e-event-owner-${UUID.randomUUID()}@festivar.test"

    private lateinit var event: Event

    /** The task the organizer seeded on the event, with a voice note, for the volunteer. */
    private lateinit var seededTask: Task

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

    @JvmStatic
    @BeforeClass
    fun seedTheEvent() {
      FirebaseEmulatorSetup.configure()
      // Another test class may have left a fake users repository or a signed in user behind
      UsersRepositoryProvider.reset()
      // The journeys type in a location: no real search, which would need the network
      LocationRepositoryProvider.repository = LocationRepository { emptyList() }
      Firebase.auth.signOut()

      // Clean up any potential leftover test accounts or events from previous runs
      asAnonymousUser {
        val tasks = TaskRepositoryFirebase(Firebase.firestore)
        logged("delete leftover test events") {
          val snapshots = Firebase.firestore.collection("events").get().await()
          snapshots.documents
              .filter { it.getString("title") in setOf("Vidy Festival", CREATED_EVENT_TITLE) }
              .forEach { document ->
                // By event id, as a seeded task is not listed in the tasks of its event
                runCatching {
                  tasks.getAllTasks(document.id).forEach { tasks.deleteTask(it.taskId) }
                }
                document.reference.delete().await()
              }
        }
      }
      for (email in
          listOf(
              MEMBER_EMAIL,
              BOARD_MEMBER_EMAIL,
              M2_MEMBER_EMAIL,
              VOLUNTEER_EMAIL,
              ORGANIZER_EMAIL,
              EVENT_OWNER_EMAIL,
          )) {
        runCatching {
          asTheUser(email) { uid ->
            logged("delete leftover profile of $email") {
              UsersRepositoryFirebase(Firebase.firestore).deleteUser(uid)
            }
            logged("delete leftover account of $email") {
              Firebase.auth.currentUser?.delete()?.await()
            }
          }
        }
      }
      Firebase.auth.signOut()

      val owner = runBlocking {
        val users = UsersRepositoryFirebase(Firebase.firestore)
        val authRepository = AuthRepositoryFirebase(usersRepository = users)
        val firebaseUser =
            authRepository.signUpWithEmailAndPassword(EVENT_OWNER_EMAIL, PASSWORD).getOrThrow()
        // The volunteer sees this name next to the voice note
        val named = users.getUser(firebaseUser.uid).copy(name = OWNER_NAME, surname = OWNER_SURNAME)
        users.editUser(named.uid, named)
        named
      }
      val start = ZonedDateTime.now().plusDays(1)
      event =
          Event(
              eventId = "e2e-${UUID.randomUUID()}",
              ownerId = owner.uid,
              title = "Vidy Festival",
              members = listOf(owner),
              startDate = start,
              endDate = start.plusHours(5),
          )
      seededTask =
          Task(
              taskId = "e2e-task-${UUID.randomUUID()}",
              eventId = event.eventId,
              title = SEEDED_TASK_TITLE,
              ownerId = owner.uid,
              voiceNote =
                  VoiceNote(
                      id = "e2e-voice-note-${UUID.randomUUID()}",
                      audioUrl = "https://example.com/e2e-voice-note.m4a",
                      duration = Duration.ofSeconds(12),
                      createdAt = ZonedDateTime.now(),
                      waveform = listOf(0.25f, 0.5f, 1f),
                  ),
          )
      runBlocking {
        EventRepositoryFirebase(Firebase.firestore).addEvent(event)
        // Added by its owner, who is still signed in
        TaskRepositoryFirebase(Firebase.firestore).addTask(seededTask)
      }
      Firebase.auth.signOut()
      // Signed out, so the app starts on the login screen
    }

    @JvmStatic
    @AfterClass
    fun cleanUp() {
      LocationRepositoryProvider.reset()
      // Tasks and events go first, so nothing is left pointing at a deleted member
      asAnonymousUser {
        val events = EventRepositoryFirebase(Firebase.firestore)
        val tasks = TaskRepositoryFirebase(Firebase.firestore)
        logged("delete the seeded event's tasks") {
          tasks.getAllTasks(event.eventId).forEach { tasks.deleteTask(it.taskId) }
        }
        logged("delete the seeded event") { events.deleteEvent(event.eventId) }
        logged("delete the created event") {
          Firebase.firestore
              .collection("events")
              .whereEqualTo("title", CREATED_EVENT_TITLE)
              .get()
              .await()
              .documents
              .forEach { events.deleteEvent(it.id) }
        }
      }
      // An Auth account can only be deleted by itself, so each member signs in once more
      for (email in
          listOf(
              MEMBER_EMAIL,
              BOARD_MEMBER_EMAIL,
              M2_MEMBER_EMAIL,
              VOLUNTEER_EMAIL,
              ORGANIZER_EMAIL,
              EVENT_OWNER_EMAIL,
          )) {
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
