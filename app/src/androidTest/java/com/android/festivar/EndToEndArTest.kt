// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.pm.PackageManager
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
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
import com.android.festivar.model.ar.ArAvailability
import com.android.festivar.model.ar.ArSupport
import com.android.festivar.model.ar.ArSupportProvider
import com.android.festivar.model.authentication.AuthRepositoryFirebase
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventRepositoryFirebase
import com.android.festivar.model.event.joinCodeOf
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.user.UsersRepositoryFirebase
import com.android.festivar.model.user.UsersRepositoryProvider
import com.android.festivar.ui.ar.ArEntryTestTags
import com.android.festivar.ui.ar.ArScreenTestTags
import com.android.festivar.ui.authentication.login.LoginScreenTestTags
import com.android.festivar.ui.authentication.signup.SignUpScreenTestTags
import com.android.festivar.ui.components.layout.BottomNavigationBarTestTags
import com.android.festivar.ui.components.layout.NavigationTab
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
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The end-to-end journey of the AR preview (epic E5), on the real [MainActivity] with the real
 * Firebase repositories talking to the emulators.
 *
 * ARCore cannot be counted on in an emulator, so the answer of the phone is set to "AR runs"
 * through [ArSupportProvider]. The camera permission is the real one: the journey answers the
 * system dialog itself, through the accessibility tree of the instrumentation, as UiAutomator
 * would. The app is installed fresh for each run, so the camera starts not granted. What the camera
 * shows is not checked, only that the AR screen opens and closes. The AR view is the real one:
 * where ARCore runs it draws the camera, elsewhere it shows its failure message, and both have the
 * back arrow.
 *
 * The rule launches the activity before any `@Before`, so the emulators are configured and the
 * event is seeded at class level, and everything is removed in [cleanUp].
 */
@RunWith(AndroidJUnit4::class)
class EndToEndArTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<MainActivity>()

  /**
   * Breaks if the event details stop offering the AR view to a staff member, if a refused camera
   * lets the member into AR, is taken as refused for good after a first refusal, or leaves the
   * member stuck, or if the AR view does not open once the camera is allowed or does not return to
   * the event.
   */
  @Test
  fun aStaffMemberRefusesTheCameraThenAllowsItAndOpensTheArViewAndComesBack() {
    try {
      signUp(MEMBER_EMAIL)
      joinTheSeededEvent()
      promoteTo(Role.STAFF)
      check(!cameraGranted()) { "The app kept the camera from an earlier install" }

      // The camera is refused: the member stays on the request, which still offers the dialog,
      // and "Not now" leads back to the event
      openTheArView()
      answerTheCameraDialog(DENY_BUTTON)
      composeTestRule.onNodeWithTag(ArEntryTestTags.PERMISSION_TITLE).assertIsDisplayed()
      composeTestRule
          .onNodeWithTag(ArEntryTestTags.ALLOW_CAMERA)
          .assertTextEquals(text(R.string.ar_allow_camera))
      composeTestRule.onNodeWithTag(ArScreenTestTags.BACK).assertDoesNotExist()
      composeTestRule.onNodeWithTag(ArEntryTestTags.NOT_NOW).performClick()
      waitUntilTagExists(EventDetailsScreenTestTags.EVENT_NAME)
      composeTestRule
          .onNodeWithTag(EventDetailsScreenTestTags.EVENT_NAME)
          .assertTextEquals(event.title)

      // The second time the camera is allowed: the AR view opens, and its arrow comes back
      openTheArView()
      answerTheCameraDialog(ALLOW_BUTTON)
      // The AR view draws every frame, so Compose is never idle while it shows: the screen is
      // read and left through the accessibility tree, like the system dialog
      val back = waitForTheArScreen()
      assertTrue("The camera was not granted", cameraGranted())
      // The arrow is the label or the clickable node that holds it
      val clickable = generateSequence(back) { it.parent }.firstOrNull { it.isClickable }
      assertTrue("The back arrow did not take the click", clickable?.performAction(CLICK) == true)
      pollUntil("the event details after the AR view") {
        nodeWith(it, text(R.string.event_details_ar))
      }
      waitUntilTagExists(EventDetailsScreenTestTags.EVENT_NAME)
      composeTestRule
          .onNodeWithTag(EventDetailsScreenTestTags.EVENT_NAME)
          .assertTextEquals(event.title)

      signOutFromTheProfile(MEMBER_EMAIL)
    } finally {
      Firebase.auth.signOut()
    }
  }

  /** From the event details, taps the AR view row and waits for the camera request. */
  private fun openTheArView() {
    composeTestRule
        .onNodeWithTag(EventDetailsScreenTestTags.AR_ROW)
        .performScrollTo()
        .performClick()
    waitUntilTagExists(ArEntryTestTags.PERMISSION_TITLE)
    composeTestRule.onNodeWithTag(ArEntryTestTags.ALLOW_CAMERA).performClick()
  }

  /**
   * Clicks the button [buttonId] of the system camera dialog and waits for the dialog to close. The
   * dialog belongs to another app, so it is found in the accessibility tree, by the ids of the
   * permission controller.
   */
  private fun answerTheCameraDialog(buttonId: String) {
    val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    // Without this flag the tree does not report the ids of the views
    automation.serviceInfo =
        automation.serviceInfo.apply {
          flags = flags or AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
        }
    val button =
        pollUntil("the system camera dialog with $buttonId") {
          it.findAccessibilityNodeInfosByViewId(buttonId).firstOrNull()
        }
    assertTrue("The dialog did not take the click", button.performAction(CLICK))
    pollUntil("the system camera dialog to close") {
      it.findAccessibilityNodeInfosByViewId(buttonId).isEmpty()
    }
  }

  /**
   * Waits for the AR screen and returns its back arrow. The screen is told from the camera request,
   * which has a back arrow too, by its pill with the name of the event, or by its message when the
   * AR session cannot run, as on an emulator without ARCore.
   */
  private fun waitForTheArScreen(): AccessibilityNodeInfo =
      pollUntil("the AR screen") { root ->
        val arShows =
            nodeWith(root, EVENT_TITLE) != null ||
                nodeWith(root, text(R.string.ar_failed_title)) != null
        val requestShows = nodeWith(root, text(R.string.ar_allow_camera)) != null
        nodeWith(root, text(R.string.ar_back)).takeIf { arShows && !requestShows }
      }

  /**
   * The first node under [node] whose text or description is [label]. The search of the framework
   * by text does not reach the nodes of Compose, so the tree is walked here.
   */
  private fun nodeWith(node: AccessibilityNodeInfo?, label: String): AccessibilityNodeInfo? {
    if (node == null) return null
    if (node.text?.toString() == label || node.contentDescription?.toString() == label) return node
    return (0 until node.childCount).firstNotNullOfOrNull { nodeWith(node.getChild(it), label) }
  }

  /**
   * Reads the window in front until [find] gives a result that is neither `null` nor `false`, and
   * returns it. It never waits for Compose to be idle, so it works over the system dialog and over
   * the AR view. The test rule owns the clock of Compose, which draws no frame unless the test
   * asks, so each turn moves it on by one frame. On a timeout the failure says what was awaited and
   * prints the window in front.
   */
  private fun <T : Any> pollUntil(what: String, find: (AccessibilityNodeInfo) -> T?): T {
    val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    val deadline = SystemClock.uptimeMillis() + TIMEOUT
    while (true) {
      composeTestRule.mainClock.advanceTimeByFrame()
      val root = automation.rootInActiveWindow
      val found = root?.let(find)
      if (found != null && found != false) return found
      if (SystemClock.uptimeMillis() > deadline) {
        throw AssertionError("Still waiting for $what after $TIMEOUT ms. In front:\n${dump(root)}")
      }
      // The tree has no change listener to wait on, so it is read again after a short pause
      SystemClock.sleep(POLL_MILLIS)
    }
  }

  /** The texts, descriptions and ids of [node] and of what it holds, one node a line, indented. */
  private fun dump(node: AccessibilityNodeInfo?, depth: Int = 0): String {
    if (node == null) return ""
    val line =
        "  ".repeat(depth) +
            "${node.className} text=${node.text} description=${node.contentDescription} " +
            "id=${node.viewIdResourceName}\n"
    return line + (0 until node.childCount).joinToString("") { dump(node.getChild(it), depth + 1) }
  }

  private fun cameraGranted(): Boolean {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    return context.checkSelfPermission(Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED
  }

  private fun text(id: Int): String =
      InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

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
    private const val TAG = "EndToEndArTest"
    // A real sign up and the Firestore round trips are slower than the fake auth tests
    private const val TIMEOUT = 15_000L
    private const val PASSWORD = "Password123!"
    private const val EVENT_TITLE = "AR Festival"
    private const val CLICK = AccessibilityNodeInfo.ACTION_CLICK
    private const val POLL_MILLIS = 100L
    /** "Don't allow" in the system camera dialog. */
    private const val DENY_BUTTON = "com.android.permissioncontroller:id/permission_deny_button"
    /** "While using the app" in the system camera dialog. */
    private const val ALLOW_BUTTON =
        "com.android.permissioncontroller:id/permission_allow_foreground_only_button"
    private val MEMBER_EMAIL = "e2e-ar-member-${UUID.randomUUID()}@festivar.test"
    private val EVENT_OWNER_EMAIL = "e2e-ar-owner-${UUID.randomUUID()}@festivar.test"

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

    /** Deletes every event titled [EVENT_TITLE]. */
    private suspend fun deleteTheTestEvents() {
      Firebase.firestore
          .collection("events")
          .get()
          .await()
          .documents
          .filter { it.getString("title") == EVENT_TITLE }
          .forEach { it.reference.delete().await() }
    }

    @JvmStatic
    @BeforeClass
    fun seedTheEvent() {
      FirebaseEmulatorSetup.configure()
      // Another test class may have left a fake users repository or a signed in user behind
      UsersRepositoryProvider.reset()
      Firebase.auth.signOut()
      // The phone says AR runs, whatever ARCore says, and the camera is left to the journey
      ArSupportProvider.override = ArSupport { ArAvailability.SUPPORTED }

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
              eventId = "e2e-ar-${UUID.randomUUID()}",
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
      ArSupportProvider.override = null
      // The event goes first, so nothing is left pointing at a deleted member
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
