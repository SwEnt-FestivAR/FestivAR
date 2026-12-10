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
import com.android.festivar.model.connectivity.ConnectivityRepositoryLocal
import com.android.festivar.model.connectivity.ConnectivityRepositoryProvider
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventRepositoryFirebase
import com.android.festivar.model.event.joinCodeOf
import com.android.festivar.model.map.LocationRepository
import com.android.festivar.model.map.LocationRepositoryProvider
import com.android.festivar.model.user.UsersRepositoryFirebase
import com.android.festivar.model.user.UsersRepositoryProvider
import com.android.festivar.ui.authentication.login.LoginScreenTestTags
import com.android.festivar.ui.authentication.signup.SignUpScreenTestTags
import com.android.festivar.ui.components.datetime.pickDays
import com.android.festivar.ui.components.layout.BottomNavigationBarTestTags
import com.android.festivar.ui.components.layout.NavigationTab
import com.android.festivar.ui.event.EventFormTestTags
import com.android.festivar.ui.event.details.EventDetailsScreenTestTags
import com.android.festivar.ui.event.edit.EditEventScreenTestTags
import com.android.festivar.ui.event.join.JoinEventScreenTestTags
import com.android.festivar.ui.event.overview.EventsOverviewScreenTestTags
import com.android.festivar.ui.profile.ProfileScreenTestTags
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
import org.junit.Assert.assertFalse
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith

/**
 * The end-to-end journeys of accounts and events (epic E1) that `EndToEndTest` does not walk: two
 * accounts taking turns on one phone, the edit and the deletion of an event, a wrong join code, the
 * chips of my events, the profile form, and the wrong input and cancelled actions on the way. They
 * run on the real [MainActivity] with the real Firebase repositories talking to the emulators.
 *
 * The rule launches the activity before any `@Before`, so the emulators are configured and the
 * event of another organizer is seeded at class level, and everything is removed in [cleanUp]. Each
 * journey ends signed out so the next starts on the login screen.
 */
@RunWith(AndroidJUnit4::class)
class EndToEndAccountsTest {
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
   * Breaks if a sign up goes through with a confirmation that differs from the password, if the
   * profile saves a name holding a digit, if a valid name and surname are not saved, if a wrong
   * password signs in, or if switching accounts on one phone mixes them up: the second account sees
   * the first one's names or misses its own event, or the first account, signing back in, no longer
   * finds the names it saved. It also breaks if the stored profile does not hold those names.
   */
  @Test
  fun twoAccountsTakeTurnsOnOnePhoneAndEachFindsItsOwnData() {
    try {
      signUpAfterAMismatchedConfirmation(MEMBER_EMAIL)
      editTheProfileAfterARefusedName()
      signOutFromTheProfile(MEMBER_EMAIL)

      // The organizer signs in on the same phone, after one wrong password
      logInAfterAWrongPassword(OWNER_EMAIL)
      showTheChip(EventsOverviewScreenTestTags.UPCOMING_CHIP)
      waitUntilTagExists(EventsOverviewScreenTestTags.getTestTagForEventItem(event))
      openTheProfile(OWNER_EMAIL)
      assertTheProfileNames(OWNER_NAME, OWNER_SURNAME)
      signOutFromTheProfile(OWNER_EMAIL)

      // The member signs back in and finds the names they saved
      logIn(MEMBER_EMAIL)
      openTheProfile(MEMBER_EMAIL)
      assertTheProfileNames(MEMBER_NAME, MEMBER_SURNAME)
      signOutFromTheProfile(MEMBER_EMAIL)

      asTheUser(MEMBER_EMAIL) { uid ->
        val stored = UsersRepositoryFirebase(Firebase.firestore).getUser(uid)
        assertEquals("The name is not stored", MEMBER_NAME, stored.name)
        assertEquals("The surname is not stored", MEMBER_SURNAME, stored.surname)
      }
    } finally {
      Firebase.auth.signOut()
    }
  }

  /**
   * Breaks if an organizer cannot create an event after going back once and choosing to keep
   * editing, if an edit can be saved with a blank name, if discarding an edit still saves it, if a
   * real rename does not reach the details and the overview, if declining the deletion deletes the
   * event, or if confirming it does not take the organizer back to an overview without it. It also
   * breaks if, at the end, the event is still stored or still listed among the organizer's events.
   */
  @Test
  fun anOrganizerCreatesAnEventRenamesItAndDeletesIt() {
    try {
      signUp(ORGANIZER_EMAIL)
      createAnEventAfterKeepingTheFormOnce()
      val organizerId = checkNotNull(Firebase.auth.currentUser?.uid)
      val created = runBlocking {
        EventRepositoryFirebase(Firebase.firestore).getEventsForUser(organizerId).single {
          it.title == CREATED_EVENT_TITLE
        }
      }

      discardAnEditOfTheName()
      renameTheEvent(EDITED_EVENT_TITLE)

      // The overview lists the event under its new name
      Espresso.pressBack()
      showTheChip(EventsOverviewScreenTestTags.UPCOMING_CHIP)
      val item = EventsOverviewScreenTestTags.getTestTagForEventItem(created)
      waitUntilTagExists(item)
      composeTestRule.onNodeWithTag(item).assertTextContains(EDITED_EVENT_TITLE, substring = true)
      composeTestRule.onNodeWithTag(item).performClick()
      waitUntilTagExists(EventDetailsScreenTestTags.EVENT_NAME)

      deleteTheEventAfterDecliningOnce()
      waitUntilTagGone(item)
      signOutFromTheProfile(ORGANIZER_EMAIL)

      asTheUser(ORGANIZER_EMAIL) { uid ->
        val document =
            Firebase.firestore.collection("events").document(created.eventId).get().await()
        assertFalse("The deleted event is still stored", document.exists())
        val user = UsersRepositoryFirebase(Firebase.firestore).getUser(uid)
        assertFalse(
            "The organizer still lists the deleted event",
            created.eventId in user.joinedEvents,
        )
      }
    } finally {
      Firebase.auth.signOut()
    }
  }

  /**
   * Breaks if a code that matches no event offers something to join or does not say so, if leaving
   * the join screen does not leave the overview as it was, if the right code typed over a wrong one
   * is not looked up, if the joined event is not under the upcoming chip only, or if typing the
   * code of an event the member already joined offers to join it again instead of opening it. It
   * also breaks if the event ends up listing the member more than once.
   */
  @Test
  fun aMemberTypesAWrongCodeJoinsByTheRightOneAndBrowsesTheirEvents() {
    try {
      signUp(JOINER_EMAIL)

      // A wrong code finds nothing, and Back returns to the overview still empty
      waitUntilTagExists(EventsOverviewScreenTestTags.JOIN_EVENT_BUTTON)
      composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.JOIN_EVENT_BUTTON).performClick()
      typeAWrongCode()
      Espresso.closeSoftKeyboard()
      Espresso.pressBack()
      waitUntilTagGone(JoinEventScreenTestTags.TITLE)
      waitUntilTagExists(EventsOverviewScreenTestTags.JOIN_EVENT_BUTTON)

      // The right code, typed over a wrong one, joins the event
      composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.JOIN_EVENT_BUTTON).performClick()
      typeAWrongCode()
      composeTestRule
          .onNodeWithTag(JoinEventScreenTestTags.CODE_INPUT)
          .performTextReplacement(joinCodeOf(event))
      waitUntilTagGone(JoinEventScreenTestTags.NOT_FOUND)
      waitUntilTagExists(JoinEventScreenTestTags.join(event.eventId))
      composeTestRule.onNodeWithTag(JoinEventScreenTestTags.join(event.eventId)).performClick()
      waitUntilTagExists(EventDetailsScreenTestTags.EVENT_NAME)
      composeTestRule
          .onNodeWithTag(EventDetailsScreenTestTags.EVENT_NAME)
          .assertTextEquals(event.title)

      // My events: the event starts tomorrow, so it is upcoming and neither ongoing nor past
      Espresso.pressBack()
      val item = EventsOverviewScreenTestTags.getTestTagForEventItem(event)
      showTheChip(EventsOverviewScreenTestTags.UPCOMING_CHIP)
      waitUntilTagExists(item)
      showTheChip(EventsOverviewScreenTestTags.ONGOING_CHIP)
      waitUntilTextExists(string(R.string.events_overview_no_ongoing))
      composeTestRule.onNodeWithTag(item).assertDoesNotExist()
      showTheChip(EventsOverviewScreenTestTags.PAST_CHIP)
      waitUntilTextExists(string(R.string.events_overview_no_past))
      composeTestRule.onNodeWithTag(item).assertDoesNotExist()

      // The same code again says the member is in, and its button opens the event
      composeTestRule
          .onNodeWithTag(EventsOverviewScreenTestTags.EVENT_ACTIONS_BUTTON)
          .performClick()
      waitUntilTagExists(EventsOverviewScreenTestTags.JOIN_EVENT_BUTTON)
      composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.JOIN_EVENT_BUTTON).performClick()
      waitUntilTagExists(JoinEventScreenTestTags.CODE_INPUT)
      composeTestRule
          .onNodeWithTag(JoinEventScreenTestTags.CODE_INPUT)
          .performTextInput(joinCodeOf(event))
      waitUntilTagExists(JoinEventScreenTestTags.alreadyMember(event.eventId))
      composeTestRule.onNodeWithTag(JoinEventScreenTestTags.join(event.eventId)).performClick()
      waitUntilTagExists(EventDetailsScreenTestTags.EVENT_NAME)
      composeTestRule
          .onNodeWithTag(EventDetailsScreenTestTags.EVENT_NAME)
          .assertTextEquals(event.title)

      signOutFromTheProfile(JOINER_EMAIL)

      asTheUser(JOINER_EMAIL) { uid ->
        val stored = EventRepositoryFirebase(Firebase.firestore).getEvent(event.eventId)
        assertEquals(
            "The member is listed more than once",
            1,
            stored.members.count { it.uid == uid },
        )
      }
    } finally {
      Firebase.auth.signOut()
    }
  }

  /**
   * On the sign up form, a confirmation that differs from the password is pointed out and keeps the
   * button off; the right confirmation creates the account [email] and lands on the overview.
   */
  private fun signUpAfterAMismatchedConfirmation(email: String) {
    waitUntilTagExists(LoginScreenTestTags.TITLE)
    composeTestRule
        .onNodeWithTag(LoginScreenTestTags.CREATE_ACC_BUTTON)
        .performScrollTo()
        .performClick()
    waitUntilTagExists(SignUpScreenTestTags.EMAIL_FIELD)
    composeTestRule.onNodeWithTag(SignUpScreenTestTags.EMAIL_FIELD).performTextInput(email)
    composeTestRule.onNodeWithTag(SignUpScreenTestTags.PASS_FIELD).performTextInput(PASSWORD)
    val confirmation = composeTestRule.onNodeWithTag(SignUpScreenTestTags.PASS_CONFIRM_FIELD)
    confirmation.performTextInput(WRONG_PASSWORD)
    Espresso.closeSoftKeyboard()
    waitUntilTagExists(SignUpScreenTestTags.PASSWORD_MISMATCH_ERROR)
    composeTestRule
        .onNodeWithTag(SignUpScreenTestTags.SIGNUP_BUTTON)
        .performScrollTo()
        .assertIsNotEnabled()

    confirmation.performTextReplacement(PASSWORD)
    Espresso.closeSoftKeyboard()
    waitUntilTagGone(SignUpScreenTestTags.PASSWORD_MISMATCH_ERROR)
    composeTestRule
        .onNodeWithTag(SignUpScreenTestTags.SIGNUP_BUTTON)
        .assertIsEnabled()
        .performScrollTo()
        .performClick()
    waitUntilTagExists(EventsOverviewScreenTestTags.TITLE)
  }

  /**
   * On the profile of the new member, a name with a digit is refused and cannot be saved; the right
   * name and surname are saved, which the button says.
   */
  private fun editTheProfileAfterARefusedName() {
    openTheProfile(MEMBER_EMAIL)
    val name = composeTestRule.onNodeWithTag(ProfileScreenTestTags.NAME_FIELD)
    val save = composeTestRule.onNodeWithTag(ProfileScreenTestTags.SAVE_BUTTON)
    // The profile scrolls only when it does not fit, so the fields are not scrolled to
    name.performTextReplacement("${MEMBER_NAME}2")
    waitUntilTagExists(ProfileScreenTestTags.NAME_ERROR)
    save.assertIsNotEnabled()

    name.performTextReplacement(MEMBER_NAME)
    waitUntilTagGone(ProfileScreenTestTags.NAME_ERROR)
    composeTestRule
        .onNodeWithTag(ProfileScreenTestTags.SURNAME_FIELD)
        .performTextReplacement(MEMBER_SURNAME)
    Espresso.closeSoftKeyboard()
    save.assertIsEnabled().performClick()
    waitUntilTextExists(string(R.string.profile_saved))
  }

  /** The profile fields show [name] and [surname]. */
  private fun assertTheProfileNames(name: String, surname: String) {
    composeTestRule.onNodeWithTag(ProfileScreenTestTags.NAME_FIELD).assertTextContains(name)
    composeTestRule.onNodeWithTag(ProfileScreenTestTags.SURNAME_FIELD).assertTextContains(surname)
  }

  /**
   * Signs in as [email] from the login form after a wrong password, which shows an error and stays
   * on the login screen.
   */
  private fun logInAfterAWrongPassword(email: String) {
    waitUntilTagExists(LoginScreenTestTags.TITLE)
    composeTestRule.onNodeWithTag(LoginScreenTestTags.EMAIL_INPUT).performTextInput(email)
    val password = composeTestRule.onNodeWithTag(LoginScreenTestTags.PASSWORD_INPUT)
    password.performTextInput(WRONG_PASSWORD)
    Espresso.closeSoftKeyboard()
    composeTestRule.onNodeWithTag(LoginScreenTestTags.LOGIN_BUTTON).performClick()
    waitUntilTagExists(LoginScreenTestTags.ERROR_MESSAGE)
    composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.TITLE).assertDoesNotExist()

    password.performTextReplacement(PASSWORD)
    Espresso.closeSoftKeyboard()
    composeTestRule.onNodeWithTag(LoginScreenTestTags.LOGIN_BUTTON).assertIsEnabled().performClick()
    waitUntilTagExists(EventsOverviewScreenTestTags.TITLE)
  }

  /**
   * From the empty overview, opens Create and types the name, goes back and keeps editing, which
   * leaves the name typed, then picks tomorrow and creates the event, which opens on its details.
   */
  private fun createAnEventAfterKeepingTheFormOnce() {
    waitUntilTagExists(EventsOverviewScreenTestTags.CREATE_EVENT_BUTTON)
    composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.CREATE_EVENT_BUTTON).performClick()
    waitUntilTagExists(EventFormTestTags.NAME_FIELD)
    composeTestRule
        .onNodeWithTag(EventFormTestTags.NAME_FIELD)
        .performTextInput(CREATED_EVENT_TITLE)
    Espresso.closeSoftKeyboard()
    Espresso.pressBack()
    waitUntilTagExists(EventFormTestTags.DISCARD_DIALOG)
    composeTestRule.onNodeWithTag(EventFormTestTags.KEEP_EDITING_BUTTON).performClick()
    waitUntilTagGone(EventFormTestTags.DISCARD_DIALOG)
    composeTestRule
        .onNodeWithTag(EventFormTestTags.NAME_FIELD)
        .assertTextContains(CREATED_EVENT_TITLE)

    // The real clock is needed: the event must be upcoming to show under that chip
    val tomorrow = LocalDate.now().plusDays(1)
    composeTestRule.pickDays(EventFormTestTags.DATES_FIELD, tomorrow, tomorrow.plusDays(1))
    composeTestRule.onNodeWithTag(EventFormTestTags.SUBMIT_BUTTON).assertIsEnabled().performClick()
    waitUntilTagExists(EventDetailsScreenTestTags.EVENT_NAME)
    composeTestRule
        .onNodeWithTag(EventDetailsScreenTestTags.EVENT_NAME)
        .assertTextEquals(CREATED_EVENT_TITLE)
  }

  /** From the event details, opens the edit form and waits for the event to be loaded in it. */
  private fun openTheEditForm(currentTitle: String) {
    waitUntilTagExists(EventDetailsScreenTestTags.MORE_ACTIONS_BUTTON)
    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.MORE_ACTIONS_BUTTON).performClick()
    waitUntilTagExists(EventDetailsScreenTestTags.EDIT_MENU_ITEM)
    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.EDIT_MENU_ITEM).performClick()
    waitUntilTagExists(EditEventScreenTestTags.SCREEN)
    waitUntil("the edit form to show \"$currentTitle\"", TIMEOUT) {
      composeTestRule
          .onAllNodes(hasTestTag(EventFormTestTags.NAME_FIELD) and hasText(currentTitle))
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
  }

  /** Changes the name in the edit form, goes back and discards: the details keep the old name. */
  private fun discardAnEditOfTheName() {
    openTheEditForm(CREATED_EVENT_TITLE)
    composeTestRule
        .onNodeWithTag(EventFormTestTags.NAME_FIELD)
        .performTextReplacement(DISCARDED_EVENT_TITLE)
    Espresso.closeSoftKeyboard()
    Espresso.pressBack()
    waitUntilTagExists(EventFormTestTags.DISCARD_DIALOG)
    composeTestRule.onNodeWithTag(EventFormTestTags.DISCARD_BUTTON).performClick()
    waitUntilTagExists(EventDetailsScreenTestTags.EVENT_NAME)
    composeTestRule
        .onNodeWithTag(EventDetailsScreenTestTags.EVENT_NAME)
        .assertTextEquals(CREATED_EVENT_TITLE)
  }

  /**
   * In the edit form, a blank name is pointed out and cannot be saved; [title] is saved and the
   * details show it.
   */
  private fun renameTheEvent(title: String) {
    openTheEditForm(CREATED_EVENT_TITLE)
    val name = composeTestRule.onNodeWithTag(EventFormTestTags.NAME_FIELD)
    name.performTextClearance()
    waitUntilTagExists(EventFormTestTags.NAME_ERROR)
    composeTestRule.onNodeWithTag(EventFormTestTags.SUBMIT_BUTTON).assertIsNotEnabled()

    name.performTextInput(title)
    Espresso.closeSoftKeyboard()
    waitUntilTagGone(EventFormTestTags.NAME_ERROR)
    composeTestRule.onNodeWithTag(EventFormTestTags.SUBMIT_BUTTON).assertIsEnabled().performClick()
    waitUntil("the details to show \"$title\"", TIMEOUT) {
      composeTestRule
          .onAllNodes(hasTestTag(EventDetailsScreenTestTags.EVENT_NAME) and hasText(title))
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
  }

  /**
   * On the details of the organizer's event, declining the deletion leaves the event open;
   * confirming it returns to the overview.
   */
  private fun deleteTheEventAfterDecliningOnce() {
    openTheEventDeleteConfirmation()
    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.DELETE_DISMISS_BUTTON).performClick()
    waitUntilTagGone(EventDetailsScreenTestTags.DELETE_DIALOG)
    composeTestRule
        .onNodeWithTag(EventDetailsScreenTestTags.EVENT_NAME)
        .assertTextEquals(EDITED_EVENT_TITLE)

    openTheEventDeleteConfirmation()
    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.DELETE_CONFIRM_BUTTON).performClick()
    waitUntilTagExists(EventsOverviewScreenTestTags.TITLE)
  }

  private fun openTheEventDeleteConfirmation() {
    waitUntilTagExists(EventDetailsScreenTestTags.MORE_ACTIONS_BUTTON)
    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.MORE_ACTIONS_BUTTON).performClick()
    waitUntilTagExists(EventDetailsScreenTestTags.DELETE_MENU_ITEM)
    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.DELETE_MENU_ITEM).performClick()
    waitUntilTagExists(EventDetailsScreenTestTags.DELETE_DIALOG)
  }

  /** On the join screen, a code that matches no event says so and offers nothing to join. */
  private fun typeAWrongCode() {
    waitUntilTagExists(JoinEventScreenTestTags.CODE_INPUT)
    composeTestRule.onNodeWithTag(JoinEventScreenTestTags.CODE_INPUT).performTextInput(WRONG_CODE)
    waitUntilTagExists(JoinEventScreenTestTags.NOT_FOUND)
    composeTestRule.onNodeWithTag(JoinEventScreenTestTags.join(event.eventId)).assertDoesNotExist()
  }

  /** Selects the chip [chipTag] of the events overview. */
  private fun showTheChip(chipTag: String) {
    waitUntilTagExists(chipTag)
    composeTestRule.onNodeWithTag(chipTag).performClick()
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

  /** Opens the profile from the Profile tab and checks that it belongs to [email]. */
  private fun openTheProfile(email: String) {
    composeTestRule
        .onNodeWithTag(BottomNavigationBarTestTags.getTestTagForTab(NavigationTab.PROFILE))
        .performClick()
    waitUntilTagExists(ProfileScreenTestTags.TITLE)
    // The sign out button only shows once the profile is loaded
    waitUntilTagExists(ProfileScreenTestTags.SIGN_OUT_BUTTON)
    composeTestRule.onNodeWithTag(ProfileScreenTestTags.EMAIL).assertTextEquals(email)
  }

  /** Opens the profile of [email] and signs out, back to the login screen. */
  private fun signOutFromTheProfile(email: String) {
    openTheProfile(email)
    composeTestRule.onNodeWithTag(ProfileScreenTestTags.SIGN_OUT_BUTTON).performClick()
    val continueText = string(R.string.action_continue_anyway)
    if (composeTestRule.onAllNodesWithText(continueText).fetchSemanticsNodes().isNotEmpty()) {
      composeTestRule.onNodeWithText(continueText).performClick()
    }
    waitUntilTagExists(LoginScreenTestTags.TITLE)
    composeTestRule.onNodeWithTag(LoginScreenTestTags.TITLE).assertIsDisplayed()
  }

  private fun string(@StringRes id: Int): String =
      InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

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
    private const val TAG = "EndToEndAccountsTest"
    // A real sign up and the Firestore round trips are slower than the fake auth tests
    private const val TIMEOUT = 15_000L
    private const val PASSWORD = "Password123!"
    private const val WRONG_PASSWORD = "Password124!"
    // No event id starts with these letters once upper cased: ids are UUIDs or start with "e2e"
    private const val WRONG_CODE = "ZZZZZZ"
    private const val EVENT_TITLE = "Accounts Festival"
    private const val CREATED_EVENT_TITLE = "Ouchy Picnic"
    private const val DISCARDED_EVENT_TITLE = "Ouchy Brunch"
    private const val EDITED_EVENT_TITLE = "Ouchy Picnic and Swim"
    private const val OWNER_NAME = "Ada"
    private const val OWNER_SURNAME = "Organizer"
    private const val MEMBER_NAME = "Camille"
    private const val MEMBER_SURNAME = "Rochat"
    private val TEST_EVENT_TITLES =
        setOf(EVENT_TITLE, CREATED_EVENT_TITLE, DISCARDED_EVENT_TITLE, EDITED_EVENT_TITLE)
    private val MEMBER_EMAIL = "e2e-accounts-member-${UUID.randomUUID()}@festivar.test"
    private val ORGANIZER_EMAIL = "e2e-accounts-organizer-${UUID.randomUUID()}@festivar.test"
    private val JOINER_EMAIL = "e2e-accounts-joiner-${UUID.randomUUID()}@festivar.test"
    private val OWNER_EMAIL = "e2e-accounts-owner-${UUID.randomUUID()}@festivar.test"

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

    /** Deletes every event with one of the titles of this class. */
    private suspend fun deleteTheTestEvents() {
      val events = EventRepositoryFirebase(Firebase.firestore)
      Firebase.firestore
          .collection("events")
          .get()
          .await()
          .documents
          .filter { it.getString("title") in TEST_EVENT_TITLES }
          .forEach { events.deleteEvent(it.id) }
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

      // An earlier run that crashed may have left its events behind
      asAnonymousUser { logged("delete leftover test events") { deleteTheTestEvents() } }

      val owner = runBlocking {
        val users = UsersRepositoryFirebase(Firebase.firestore)
        val authRepository = AuthRepositoryFirebase(usersRepository = users)
        val firebaseUser =
            authRepository.signUpWithEmailAndPassword(OWNER_EMAIL, PASSWORD).getOrThrow()
        val named = users.getUser(firebaseUser.uid).copy(name = OWNER_NAME, surname = OWNER_SURNAME)
        users.editUser(named.uid, named)
        named
      }
      val start = ZonedDateTime.now().plusDays(1)
      event =
          Event(
              eventId = "e2e-accounts-${UUID.randomUUID()}",
              ownerId = owner.uid,
              title = EVENT_TITLE,
              members = listOf(owner),
              startDate = start,
              endDate = start.plusHours(5),
          )
      runBlocking { EventRepositoryFirebase(Firebase.firestore).addEvent(event) }
      Firebase.auth.signOut()
      // Signed out, so the app starts on the login screen
    }

    @JvmStatic
    @AfterClass
    fun cleanUp() {
      LocationRepositoryProvider.reset()
      // Events go first, so nothing is left pointing at a deleted member
      asAnonymousUser { logged("delete the test events") { deleteTheTestEvents() } }
      // An Auth account can only be deleted by itself, so each member signs in once more
      for (email in listOf(MEMBER_EMAIL, ORGANIZER_EMAIL, JOINER_EMAIL, OWNER_EMAIL)) {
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
