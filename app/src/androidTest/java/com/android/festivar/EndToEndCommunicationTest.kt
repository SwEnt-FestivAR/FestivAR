// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
package com.android.festivar

import android.util.Log
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.printToString
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.android.festivar.model.authentication.AuthRepositoryFirebase
import com.android.festivar.model.chat.ChatRepositoryFirebase
import com.android.festivar.model.chat.MessageContent
import com.android.festivar.model.connectivity.ConnectivityRepositoryLocal
import com.android.festivar.model.connectivity.ConnectivityRepositoryProvider
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventRepositoryFirebase
import com.android.festivar.model.event.joinCodeOf
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.user.UsersRepositoryFirebase
import com.android.festivar.model.user.UsersRepositoryProvider
import com.android.festivar.ui.announcement.create.CreateAnnouncementScreenTestTags
import com.android.festivar.ui.announcement.details.AnnouncementDetailsScreenTestTags
import com.android.festivar.ui.announcement.edit.EditAnnouncementScreenTestTags
import com.android.festivar.ui.announcement.feed.AnnouncementFeedScreenTestTags
import com.android.festivar.ui.authentication.login.LoginScreenTestTags
import com.android.festivar.ui.authentication.signup.SignUpScreenTestTags
import com.android.festivar.ui.chat.ChatFormTestTags
import com.android.festivar.ui.chat.ChatScreenTestTags
import com.android.festivar.ui.chat.overview.ChatsOverviewScreenTestTags
import com.android.festivar.ui.components.layout.BottomNavigationBarTestTags
import com.android.festivar.ui.components.layout.NavigationTab
import com.android.festivar.ui.components.states.EmptyStateTestTags
import com.android.festivar.ui.event.details.EventDetailsScreenTestTags
import com.android.festivar.ui.event.join.JoinEventScreenTestTags
import com.android.festivar.ui.event.overview.EventsOverviewScreenTestTags
import com.android.festivar.ui.profile.ProfileScreenTestTags
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.firestore
import java.time.ZonedDateTime
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.ClassRule
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith

/**
 * The end-to-end journeys of communication (epic E6), on the real [MainActivity] with the real
 * Firebase repositories talking to the emulators.
 *
 * Each journey has two members of the seeded event with different roles: one writes, the other
 * reads, and each checks an action the role of one offers and the role of the other does not.
 *
 * The rule launches the activity before any `@Before`, so the emulators are configured and the
 * event is seeded at class level, and everything is removed in [cleanUp]: the chats, the event with
 * its announcements, then the accounts. Each journey ends signed out so the next starts on the
 * login screen.
 */
@RunWith(AndroidJUnit4::class)
class EndToEndCommunicationTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<MainActivity>()

  /**
   * Breaks if a team lead cannot publish or edit their announcement, if the feed or the details do
   * not show what was published or edited, if another member does not see it, or if a visitor is
   * offered to publish, edit, or pin it.
   */
  @Test
  fun aTeamLeadPublishesAndEditsAnAnnouncementThatAVisitorReadsButCannotChange() {
    try {
      // A team lead publishes an announcement and finds it in the feed
      signUp(AUTHOR_EMAIL)
      joinTheSeededEvent()
      promoteTo(Role.TEAM_LEAD)
      openTheAnnouncements()
      waitUntilTagExists(AnnouncementFeedScreenTestTags.ADD_ANNOUNCEMENT_FAB)
      composeTestRule
          .onNodeWithTag(AnnouncementFeedScreenTestTags.ADD_ANNOUNCEMENT_FAB)
          .performClick()
      waitUntilTagExists(CreateAnnouncementScreenTestTags.TITLE_FIELD)
      composeTestRule
          .onNodeWithTag(CreateAnnouncementScreenTestTags.TITLE_FIELD)
          .performTextInput(ANNOUNCEMENT_TITLE)
      composeTestRule
          .onNodeWithTag(CreateAnnouncementScreenTestTags.DESCRIPTION_FIELD)
          .performTextInput(ANNOUNCEMENT_CONTENT)
      Espresso.closeSoftKeyboard()
      composeTestRule
          .onNodeWithTag(CreateAnnouncementScreenTestTags.PUBLISH_BUTTON)
          .assertIsEnabled()
          .performClick()
      waitUntilTagExists(AnnouncementFeedScreenTestTags.TITLE)
      waitUntilTextExists(ANNOUNCEMENT_TITLE)

      // Its details are the author's to edit; the edit is shown on the details and in the feed
      composeTestRule.onNodeWithText(ANNOUNCEMENT_TITLE).performClick()
      waitUntilTagExists(AnnouncementDetailsScreenTestTags.EDIT_BUTTON)
      composeTestRule
          .onNodeWithTag(AnnouncementDetailsScreenTestTags.DESCRIPTION)
          .assertTextEquals(ANNOUNCEMENT_CONTENT)
      composeTestRule.onNodeWithTag(AnnouncementDetailsScreenTestTags.EDIT_BUTTON).performClick()
      waitUntilTagExists(EditAnnouncementScreenTestTags.TITLE_FIELD)
      composeTestRule
          .onNodeWithTag(EditAnnouncementScreenTestTags.TITLE_FIELD)
          .performTextReplacement(EDITED_ANNOUNCEMENT_TITLE)
      Espresso.closeSoftKeyboard()
      composeTestRule
          .onNodeWithTag(EditAnnouncementScreenTestTags.SAVE_BUTTON)
          .assertIsEnabled()
          .performClick()
      waitUntilTagExists(AnnouncementDetailsScreenTestTags.TITLE)
      waitUntil("the edited title on the details", TIMEOUT) {
        composeTestRule
            .onAllNodesWithText(EDITED_ANNOUNCEMENT_TITLE)
            .fetchSemanticsNodes()
            .isNotEmpty()
      }
      composeTestRule
          .onNodeWithTag(AnnouncementDetailsScreenTestTags.TITLE)
          .assertTextEquals(EDITED_ANNOUNCEMENT_TITLE)
      composeTestRule.onNodeWithTag(AnnouncementDetailsScreenTestTags.BACK_BUTTON).performClick()
      waitUntilTagExists(AnnouncementFeedScreenTestTags.TITLE)
      waitUntilTextExists(EDITED_ANNOUNCEMENT_TITLE)
      composeTestRule.onNodeWithText(ANNOUNCEMENT_TITLE).assertDoesNotExist()
      composeTestRule.onNodeWithTag(AnnouncementFeedScreenTestTags.BACK_BUTTON).performClick()
      waitUntilTagExists(EventDetailsScreenTestTags.EVENT_NAME)
      signOutFromTheProfile(AUTHOR_EMAIL)

      // A visitor of the same event reads the edited announcement without authoring actions
      signUp(READER_EMAIL)
      joinTheSeededEvent()
      openTheAnnouncements()
      waitUntilTextExists(EDITED_ANNOUNCEMENT_TITLE)
      composeTestRule
          .onNodeWithTag(AnnouncementFeedScreenTestTags.ADD_ANNOUNCEMENT_FAB)
          .assertDoesNotExist()
      composeTestRule.onNodeWithText(EDITED_ANNOUNCEMENT_TITLE).performClick()
      waitUntilTagExists(AnnouncementDetailsScreenTestTags.DESCRIPTION)
      composeTestRule
          .onNodeWithTag(AnnouncementDetailsScreenTestTags.DESCRIPTION)
          .assertTextEquals(ANNOUNCEMENT_CONTENT)
      composeTestRule
          .onNodeWithTag(AnnouncementDetailsScreenTestTags.EDIT_BUTTON)
          .assertDoesNotExist()
      composeTestRule
          .onNodeWithTag(AnnouncementDetailsScreenTestTags.PIN_BUTTON)
          .assertDoesNotExist()
      composeTestRule.onNodeWithTag(AnnouncementDetailsScreenTestTags.BACK_BUTTON).performClick()
      waitUntilTagExists(AnnouncementFeedScreenTestTags.TITLE)
      composeTestRule.onNodeWithTag(AnnouncementFeedScreenTestTags.BACK_BUTTON).performClick()
      waitUntilTagExists(EventDetailsScreenTestTags.EVENT_NAME)
      signOutFromTheProfile(READER_EMAIL)

      // One announcement is stored, edited, by its author
      asTheUser(AUTHOR_EMAIL) { uid ->
        val stored = EventRepositoryFirebase(Firebase.firestore).getEvent(event.eventId)
        val announcement = stored.announcements.single()
        assertEquals(EDITED_ANNOUNCEMENT_TITLE, announcement.title)
        assertEquals(ANNOUNCEMENT_CONTENT, announcement.content)
        assertEquals("The announcement changed author", uid, announcement.authorId)
      }
    } finally {
      Firebase.auth.signOut()
    }
  }

  /**
   * Breaks if a staff manager cannot create a chat with another member, if a sent message is not
   * shown or not stored, if the other member does not find the chat or cannot read the message, or
   * if a staff member is offered to create a chat.
   */
  @Test
  fun aStaffManagerCreatesAChatAndAStaffMemberReadsTheMessage() {
    try {
      // A staff member sees the chats of the event but may not create one
      signUp(STAFF_EMAIL)
      val staffUid = checkNotNull(Firebase.auth.currentUser?.uid)
      joinTheSeededEvent()
      promoteTo(Role.STAFF)
      openTheChats()
      // The empty list comes with the permissions of the member, so the button is decided by then
      waitUntilTagExists(EmptyStateTestTags.TITLE)
      val emptyTitle =
          InstrumentationRegistry.getInstrumentation()
              .targetContext
              .getString(R.string.chats_overview_empty_title)
      composeTestRule.onNodeWithTag(EmptyStateTestTags.TITLE).assertTextEquals(emptyTitle)
      composeTestRule
          .onNodeWithTag(ChatsOverviewScreenTestTags.CREATE_CHAT_FAB)
          .assertDoesNotExist()
      composeTestRule.onNodeWithTag(ChatsOverviewScreenTestTags.BACK_BUTTON).performClick()
      waitUntilTagExists(EventDetailsScreenTestTags.EVENT_NAME)
      signOutFromTheProfile(STAFF_EMAIL)

      // A staff manager creates a chat with the staff member and sends a message
      signUp(MANAGER_EMAIL)
      joinTheSeededEvent()
      promoteTo(Role.STAFF_MANAGER)
      openTheChats()
      waitUntilTagExists(ChatsOverviewScreenTestTags.CREATE_CHAT_FAB)
      composeTestRule.onNodeWithTag(ChatsOverviewScreenTestTags.CREATE_CHAT_FAB).performClick()
      waitUntilTagExists(ChatFormTestTags.NAME_FIELD)
      composeTestRule.onNodeWithTag(ChatFormTestTags.NAME_FIELD).performTextInput(CHAT_NAME)
      Espresso.closeSoftKeyboard()
      chooseTheMember(staffUid)
      composeTestRule.onNodeWithTag(ChatFormTestTags.SUBMIT).assertIsEnabled().performClick()
      waitUntilTagExists(ChatsOverviewScreenTestTags.TITLE)
      waitUntilTextExists(CHAT_NAME)
      composeTestRule.onNodeWithText(CHAT_NAME).performClick()
      // The field takes input once the chat is loaded
      waitUntil("the message field to be enabled", TIMEOUT) {
        composeTestRule
            .onAllNodes(hasTestTag(ChatScreenTestTags.INPUT_FIELD) and isEnabled())
            .fetchSemanticsNodes()
            .isNotEmpty()
      }
      composeTestRule.onNodeWithTag(ChatScreenTestTags.INPUT_FIELD).performTextInput(MESSAGE)
      composeTestRule.onNodeWithTag(ChatScreenTestTags.SEND_BUTTON).performClick()
      assertMessageIsShownInTheChat()
      Espresso.closeSoftKeyboard()
      leaveTheChatToTheEvent()
      signOutFromTheProfile(MANAGER_EMAIL)

      // The staff member finds the chat and reads the message
      logIn(STAFF_EMAIL)
      openTheEventFromTheOverview()
      openTheChats()
      waitUntilTextExists(CHAT_NAME)
      composeTestRule.onNodeWithText(CHAT_NAME).performClick()
      assertMessageIsShownInTheChat()
      leaveTheChatToTheEvent()
      signOutFromTheProfile(STAFF_EMAIL)

      // The chat holds both members and the one message of the manager
      asTheUser(MANAGER_EMAIL) { managerUid ->
        val chat =
            ChatRepositoryFirebase(Firebase.firestore).getChatsForEvent(event.eventId).single {
              it.name == CHAT_NAME
            }
        assertEquals(setOf(managerUid, staffUid), chat.members.toSet())
        val message = chat.messages.single()
        assertEquals("The message has the wrong author", managerUid, message.authorId)
        assertTrue(
            "The message is not the text sent",
            (message.content as? MessageContent.Text)?.text == MESSAGE,
        )
      }
    } finally {
      Firebase.auth.signOut()
    }
  }

  /** From the event details, opens the announcement feed of the event. */
  private fun openTheAnnouncements() {
    waitUntilTagExists(EventDetailsScreenTestTags.ANNOUNCEMENTS_ROW)
    composeTestRule
        .onNodeWithTag(EventDetailsScreenTestTags.ANNOUNCEMENTS_ROW)
        .performScrollTo()
        .performClick()
    waitUntilTagExists(AnnouncementFeedScreenTestTags.TITLE)
  }

  /** From the event details, opens the chats of the event, which only a staff member sees. */
  private fun openTheChats() {
    waitUntilTagExists(EventDetailsScreenTestTags.CHATS_ROW)
    composeTestRule
        .onNodeWithTag(EventDetailsScreenTestTags.CHATS_ROW)
        .performScrollTo()
        .performClick()
    waitUntilTagExists(ChatsOverviewScreenTestTags.TITLE)
  }

  /** Checks the conversation transcript, where the sent text must appear. */
  private fun assertMessageIsShownInTheChat() {
    val sentMessage =
        hasText(MESSAGE) and hasAnyAncestor(hasTestTag(ChatScreenTestTags.MESSAGE_LIST))
    waitUntil("the message in the conversation", TIMEOUT) {
      composeTestRule.onAllNodes(sentMessage).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNode(sentMessage).assertIsDisplayed()
  }

  /** On the create chat form, picks the member [uid] in the members sheet and closes it. */
  private fun chooseTheMember(uid: String) {
    val row = "${ChatFormTestTags.MEMBER_ROW_PREFIX}$uid"
    // The picker is enabled once the members of the event are loaded
    waitUntil("the members picker to be enabled", TIMEOUT) {
      composeTestRule
          .onAllNodes(hasTestTag(ChatFormTestTags.MEMBERS_PICKER) and isEnabled())
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    composeTestRule.onNodeWithTag(ChatFormTestTags.MEMBERS_PICKER).performClick()
    waitUntilTagExists(row)
    composeTestRule.onNodeWithTag(row).performClick()
    val done =
        InstrumentationRegistry.getInstrumentation()
            .targetContext
            .getString(R.string.chat_form_done)
    composeTestRule.onNodeWithText(done).performClick()
    waitUntilTagGone(ChatFormTestTags.MEMBER_SHEET)
  }

  /** From a chat, goes back through the chats overview to the event details. */
  private fun leaveTheChatToTheEvent() {
    composeTestRule.onNodeWithTag(ChatScreenTestTags.BACK_BUTTON).performClick()
    waitUntilTagExists(ChatsOverviewScreenTestTags.TITLE)
    composeTestRule.onNodeWithTag(ChatsOverviewScreenTestTags.BACK_BUTTON).performClick()
    waitUntilTagExists(EventDetailsScreenTestTags.EVENT_NAME)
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
    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.BACK_BUTTON).performClick()
    openTheEventFromTheOverview()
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
    /**
     * Keeps the app online whatever the network of the emulator, since the Firebase emulators are
     * reachable even when Android has no validated internet. It runs before the activity starts,
     * since the app reads the connectivity state then.
     */
    @ClassRule
    @JvmField
    val online =
        object : ExternalResource() {
          override fun before() {
            ConnectivityRepositoryProvider.repository = ConnectivityRepositoryLocal(online = true)
          }

          override fun after() = ConnectivityRepositoryProvider.reset()
        }

    private const val TAG = "EndToEndCommunicationTest"
    // A real sign up and the Firestore round trips are slower than the fake auth tests
    private const val TIMEOUT = 15_000L
    private const val PASSWORD = "Password123!"
    private const val EVENT_TITLE = "Communication Festival"
    private const val ANNOUNCEMENT_TITLE = "Gates open at six"
    private const val EDITED_ANNOUNCEMENT_TITLE = "Gates open at seven"
    private const val ANNOUNCEMENT_CONTENT = "Bring your badge to the north gate."
    private const val CHAT_NAME = "Stage crew"
    private const val MESSAGE = "Meet at the stage at noon"
    private val EVENT_ID = "e2e-com-${UUID.randomUUID()}"
    private val AUTHOR_EMAIL = "e2e-com-author-${UUID.randomUUID()}@festivar.test"
    private val READER_EMAIL = "e2e-com-reader-${UUID.randomUUID()}@festivar.test"
    private val MANAGER_EMAIL = "e2e-com-manager-${UUID.randomUUID()}@festivar.test"
    private val STAFF_EMAIL = "e2e-com-staff-${UUID.randomUUID()}@festivar.test"
    private val EVENT_OWNER_EMAIL = "e2e-com-owner-${UUID.randomUUID()}@festivar.test"
    private val ALL_EMAILS =
        listOf(EVENT_OWNER_EMAIL, AUTHOR_EMAIL, READER_EMAIL, MANAGER_EMAIL, STAFF_EMAIL)

    private lateinit var event: Event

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

    /** Deletes the chats belonging to this fixture, then its event and embedded announcements. */
    private suspend fun deleteTheTestEvent() {
      val chats = ChatRepositoryFirebase(Firebase.firestore)
      logged("delete the chats of $EVENT_ID") {
        chats.getChatsForEvent(EVENT_ID).forEach { chats.deleteChat(it.chatId) }
      }
      Firebase.firestore.collection("events").document(EVENT_ID).delete().await()
    }

    @JvmStatic
    @BeforeClass
    fun seedTheEvent() {
      FirebaseEmulatorSetup.configure()
      // Another test class may have left a fake users repository or a signed in user behind
      UsersRepositoryProvider.reset()
      Firebase.auth.signOut()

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
              eventId = EVENT_ID,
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
      // The owner removes the event and chats before the fixture accounts are removed.
      for (email in ALL_EMAILS) {
        runCatching {
          asTheUser(email) { uid ->
            if (email == EVENT_OWNER_EMAIL) {
              logged("delete the test event $EVENT_ID") { deleteTheTestEvent() }
            }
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
