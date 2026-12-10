// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored by: Gemini
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
package com.android.festivar.navigation.announcement

import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.announcement.Announcement
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.user.User
import com.android.festivar.navigation.AppScreens
import com.android.festivar.ui.announcement.create.CreateAnnouncementScreenTestTags as Tags
import com.android.festivar.ui.announcement.details.AnnouncementDetailsScreenTestTags as DetailsTags
import com.android.festivar.ui.announcement.edit.EditAnnouncementScreenTestTags as EditTags
import com.android.festivar.ui.announcement.feed.AnnouncementFeedScreenTestTags as FeedTags
import com.google.firebase.auth.FirebaseUser
import io.mockk.every
import io.mockk.mockk
import java.time.ZonedDateTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val EVENT_ID = "e1"
private const val USER_ID = "user-1"
private const val VISITOR_ID = "visitor-1"
private const val OWNER_ID = "owner"
private const val ANNOUNCEMENT_ID = "a1"
private const val DETAILS_ROUTE = "AnnouncementDetails/{eventId}/{announcementId}"
private const val PREVIOUS_SCREEN = "previous screen"
private const val LOGIN_SCREEN = "login screen"

/** Time between two taps of a double tap, well within the exit transition of the screen. */
private const val TAP_GAP_MILLIS = 100L

/**
 * Opens the Create announcement and the announcement feed routes from another screen, as the app
 * does, so that leaving them has somewhere to go back to.
 */
@RunWith(AndroidJUnit4::class)
class AnnouncementNavGraphTest {
  @get:Rule val composeTestRule = createComposeRule()

  /**
   * The event of the routes, where the signed-in user is a team lead, who may post, and the visitor
   * may not.
   */
  private val event =
      Event(
          eventId = EVENT_ID,
          ownerId = OWNER_ID,
          title = "Balelec",
          members = listOf(User(OWNER_ID), User(USER_ID), User(VISITOR_ID)),
          roles =
              mapOf(
                  OWNER_ID to Role.OWNER,
                  USER_ID to Role.TEAM_LEAD,
                  VISITOR_ID to Role.VISITOR,
              ),
          startDate = ZonedDateTime.now().plusDays(1),
          endDate = ZonedDateTime.now().plusDays(2),
      )

  // FAKE: a real repository that keeps the event in memory, read back by the test.
  private val repository = EventsRepositoryLocal(listOf(event))
  private val signedInUser = mockk<FirebaseUser> { every { uid } returns USER_ID }
  private val organizer = mockk<FirebaseUser> { every { uid } returns OWNER_ID }
  private val visitor = mockk<FirebaseUser> { every { uid } returns VISITOR_ID }
  private lateinit var navController: NavHostController

  /** Shows the announcement graph behind a previous screen, as [user]; null means signed out. */
  private fun showTheGraphAs(user: FirebaseUser?) {
    composeTestRule.setContent {
      navController = rememberNavController()
      NavHost(navController = navController, startDestination = PREVIOUS_SCREEN) {
        composable(PREVIOUS_SCREEN) { Text(PREVIOUS_SCREEN) }
        composable(AppScreens.Login.name) { Text(LOGIN_SCREEN) }
        announcementGraph(
            navController,
            DataRepositoryLocal(
                FakeAuthRepository(currentUser = user),
                eventsRepository = repository,
            ),
        )
      }
    }
  }

  /** Opens the route as [user]; null means that nobody is signed in. */
  private fun openTheRouteAs(user: FirebaseUser?) {
    showTheGraphAs(user)
    composeTestRule.runOnUiThread {
      navController.navigate(AppScreens.createAnnouncement(EVENT_ID))
    }
    composeTestRule.onNodeWithTag(Tags.TITLE).assertIsDisplayed()
  }

  /** Opens the feed of the event, from the previous screen. */
  private fun openTheFeed() {
    showTheGraphAs(signedInUser)
    composeTestRule.runOnUiThread { navController.navigate(AppScreens.announcementFeed(EVENT_ID)) }
    composeTestRule.onNodeWithTag(FeedTags.TITLE).assertIsDisplayed()
  }

  /**
   * Stores an announcement, opens its details as the organizer from the previous screen, then opens
   * its edit with the edit button.
   */
  private fun openTheEditFromTheDetails() {
    val announcement =
        Announcement(
            announcementId = ANNOUNCEMENT_ID,
            title = "Stage B is closed",
            authorId = USER_ID,
            content = "Strong wind.",
            updatedAt = ZonedDateTime.now().minusHours(1),
        )
    runBlocking { repository.addAnnouncement(EVENT_ID, announcement) }
    showTheGraphAs(organizer)
    composeTestRule.runOnUiThread {
      navController.navigate(AppScreens.announcementDetails(EVENT_ID, ANNOUNCEMENT_ID))
    }
    composeTestRule.onNodeWithTag(DetailsTags.EDIT_BUTTON).performClick()
    composeTestRule.onNodeWithTag(EditTags.TITLE_FIELD).assertIsDisplayed()
  }

  /** Fails unless the details are on top, with only the previous screen under them. */
  private fun assertTheDetailsAreBackOnTop() {
    composeTestRule.runOnIdle {
      assertEquals(DETAILS_ROUTE, navController.currentDestination?.route)
      assertEquals(PREVIOUS_SCREEN, navController.previousBackStackEntry?.destination?.route)
    }
    composeTestRule.onNodeWithTag(EditTags.TITLE_FIELD).assertDoesNotExist()
  }

  private fun fillTheForm() {
    composeTestRule.onNodeWithTag(Tags.TITLE_FIELD).performTextInput("Stage B is closed")
    composeTestRule.onNodeWithTag(Tags.DESCRIPTION_FIELD).performTextInput("Strong wind.")
  }

  /** Fails unless the route was popped: a navigate() to the previous screen would keep an entry. */
  private fun assertThePreviousScreenIsAloneOnTheBackStack() {
    composeTestRule.runOnIdle {
      assertEquals(PREVIOUS_SCREEN, navController.currentDestination?.route)
      assertNull(navController.previousBackStackEntry)
    }
    composeTestRule.onNodeWithText(PREVIOUS_SCREEN).assertIsDisplayed()
  }

  /**
   * Breaks if the event id of the route or the signed-in user does not reach the view model, or if
   * publishing does not pop the route, for example by navigating to the previous screen instead.
   */
  @Test
  fun publishingSavesInTheEventOfTheRouteAsTheUserAndGoesBack() {
    openTheRouteAs(signedInUser)
    fillTheForm()
    composeTestRule.onNodeWithTag(Tags.PUBLISH_BUTTON).performClick()

    assertThePreviousScreenIsAloneOnTheBackStack()
    composeTestRule.onNodeWithTag(Tags.TITLE).assertDoesNotExist()
    val saved = runBlocking { repository.getEvent(EVENT_ID).announcements.single() }
    assertEquals(USER_ID, saved.authorId)
  }

  /** Breaks if a signed-out user can still open the Create announcement screen. */
  @Test
  fun aSignedOutUserOpeningTheRouteIsSentToTheLogin() {
    showTheGraphAs(null)
    composeTestRule.runOnUiThread {
      navController.navigate(AppScreens.createAnnouncement(EVENT_ID))
    }

    composeTestRule.onNodeWithText(LOGIN_SCREEN).assertIsDisplayed()
    composeTestRule.onNodeWithTag(Tags.TITLE).assertDoesNotExist()
    composeTestRule.runOnIdle {
      assertEquals(AppScreens.Login.name, navController.currentDestination?.route)
    }
  }

  /**
   * Breaks if the route lets a member whose role cannot create announcements stay on the form, or
   * leaves it by navigating to the previous screen instead of popping the route.
   */
  @Test
  fun aVisitorOpeningTheRouteGoesBackToThePreviousScreen() {
    showTheGraphAs(visitor)
    composeTestRule.runOnUiThread {
      navController.navigate(AppScreens.createAnnouncement(EVENT_ID))
    }

    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      navController.currentDestination?.route == PREVIOUS_SCREEN
    }
    assertThePreviousScreenIsAloneOnTheBackStack()
    composeTestRule.onNodeWithTag(Tags.TITLE).assertDoesNotExist()
  }

  /**
   * Breaks if the back arrow of the screen is not connected to the back stack, or if it does not
   * pop the route, for example by navigating to the previous screen instead.
   */
  @Test
  fun backGoesToThePreviousScreenWithoutSaving() {
    openTheRouteAs(signedInUser)
    composeTestRule.onNodeWithTag(Tags.BACK_BUTTON).performClick()

    assertThePreviousScreenIsAloneOnTheBackStack()
    val announcements = runBlocking { repository.getEvent(EVENT_ID).announcements }
    assertEquals(0, announcements.size)
  }

  /**
   * Breaks if a second tap on the arrow during the exit transition pops again, which empties the
   * back stack here and leaves a blank screen.
   */
  @Test
  fun twoTapsOnBackBeforeTheTransitionEndsLeaveOnlyOnce() {
    openTheRouteAs(signedInUser)
    composeTestRule.mainClock.autoAdvance = false
    composeTestRule.onNodeWithTag(Tags.BACK_BUTTON).performClick()
    composeTestRule.mainClock.advanceTimeBy(TAP_GAP_MILLIS)
    composeTestRule.onNodeWithTag(Tags.BACK_BUTTON).performClick()
    composeTestRule.mainClock.autoAdvance = true

    assertThePreviousScreenIsAloneOnTheBackStack()
  }

  /**
   * Breaks if a tap on the arrow just after publishing pops again: publishing reaches the same pop
   * through onPublished, so guarding only the arrow would leave this case open.
   */
  @Test
  fun aTapOnBackJustAfterPublishingLeavesOnlyOnce() {
    openTheRouteAs(signedInUser)
    fillTheForm()

    composeTestRule.mainClock.autoAdvance = false
    composeTestRule.onNodeWithTag(Tags.PUBLISH_BUTTON).performClick()
    composeTestRule.mainClock.advanceTimeUntil {
      navController.currentDestination?.route == PREVIOUS_SCREEN
    }
    composeTestRule.onNodeWithTag(Tags.BACK_BUTTON).performClick()
    composeTestRule.mainClock.autoAdvance = true

    assertThePreviousScreenIsAloneOnTheBackStack()
    val announcements = runBlocking { repository.getEvent(EVENT_ID).announcements }
    assertEquals(1, announcements.size)
  }

  /**
   * Breaks if the event id of the feed route does not reach its view model, which would then show
   * the announcements of no event, or of another one, or if "Add announcement" does not open the
   * Create announcement route of the same event on top of the feed (e.g. by replacing it).
   */
  @Test
  fun feedShowsItsEventAndAddOpensCreateAnnouncementOnTop() {
    val announcement =
        Announcement(
            announcementId = "a1",
            title = "Stage B is closed",
            authorId = USER_ID,
            updatedAt = ZonedDateTime.now(),
        )
    runBlocking { repository.addAnnouncement(EVENT_ID, announcement) }

    openTheFeed()

    composeTestRule.onNodeWithTag(FeedTags.announcementRow(announcement)).assertIsDisplayed()

    composeTestRule.onNodeWithTag(FeedTags.ADD_ANNOUNCEMENT_FAB).performClick()

    composeTestRule.onNodeWithTag(Tags.TITLE).assertIsDisplayed()
    composeTestRule.runOnIdle {
      assertEquals(EVENT_ID, navController.currentBackStackEntry?.arguments?.getString("eventId"))
      assertEquals(
          "${AppScreens.AnnouncementFeed.name}/{eventId}",
          navController.previousBackStackEntry?.destination?.route,
      )
    }
  }

  /**
   * Breaks if two taps on "Add announcement" handled before the next frame stack two Create
   * announcement screens, so publishing leaves the user on a second, empty form.
   */
  @Test
  fun twoTapsOnAddInTheSameFrameOpenCreateAnnouncementOnce() {
    openTheFeed()
    composeTestRule.mainClock.autoAdvance = false
    composeTestRule.onNodeWithTag(FeedTags.ADD_ANNOUNCEMENT_FAB).performClick()
    composeTestRule.onNodeWithTag(FeedTags.ADD_ANNOUNCEMENT_FAB).performClick()
    composeTestRule.mainClock.autoAdvance = true

    composeTestRule.onNodeWithTag(Tags.TITLE).assertIsDisplayed()
    composeTestRule.runOnIdle {
      assertEquals(
          "${AppScreens.AnnouncementFeed.name}/{eventId}",
          navController.previousBackStackEntry?.destination?.route,
      )
    }
  }

  /**
   * Breaks if the feed's back arrow does not pop the feed, or pops again on a second tap during the
   * exit transition, which empties the back stack here and leaves a blank screen.
   */
  @Test
  fun twoTapsOnTheFeedsBackLeaveTheFeedOnlyOnce() {
    openTheFeed()
    composeTestRule.mainClock.autoAdvance = false
    composeTestRule.onNodeWithTag(FeedTags.BACK_BUTTON).performClick()
    composeTestRule.mainClock.advanceTimeBy(TAP_GAP_MILLIS)
    composeTestRule.onNodeWithTag(FeedTags.BACK_BUTTON).performClick()
    composeTestRule.mainClock.autoAdvance = true

    assertThePreviousScreenIsAloneOnTheBackStack()
    composeTestRule.onNodeWithTag(FeedTags.TITLE).assertDoesNotExist()
  }

  /**
   * Breaks if the details route does not open the details, if their back arrow does not pop them,
   * or pops again on a second tap during the exit transition, which empties the back stack here.
   */
  @Test
  fun twoTapsOnTheDetailsBackLeaveTheDetailsOnlyOnce() {
    addTheAnnouncement()
    showTheGraphAs(signedInUser)
    composeTestRule.runOnUiThread {
      navController.navigate(AppScreens.announcementDetails(EVENT_ID, "a1"))
    }
    composeTestRule.onNodeWithTag(DetailsTags.TITLE).assertIsDisplayed()

    composeTestRule.mainClock.autoAdvance = false
    composeTestRule.onNodeWithTag(DetailsTags.BACK_BUTTON).performClick()
    composeTestRule.mainClock.advanceTimeBy(TAP_GAP_MILLIS)
    composeTestRule.onNodeWithTag(DetailsTags.BACK_BUTTON).performClick()
    composeTestRule.mainClock.autoAdvance = true

    assertThePreviousScreenIsAloneOnTheBackStack()
  }

  /**
   * Breaks if selecting an announcement in the feed does not navigate to its announcement details
   * screen.
   */
  @Test
  fun selectingAnnouncementInFeedNavigatesToDetails() {
    val announcement =
        Announcement(
            announcementId = "a1",
            title = "Stage B is closed",
            authorId = USER_ID,
            updatedAt = ZonedDateTime.now(),
        )
    runBlocking { repository.addAnnouncement(EVENT_ID, announcement) }

    openTheFeed()

    composeTestRule.onNodeWithTag(FeedTags.announcementRow(announcement)).performClick()

    composeTestRule.onNodeWithTag(DetailsTags.TITLE).assertIsDisplayed()
    composeTestRule.runOnIdle {
      assertEquals(EVENT_ID, navController.currentBackStackEntry?.arguments?.getString("eventId"))
      assertEquals(
          "a1",
          navController.currentBackStackEntry?.arguments?.getString("announcementId"),
      )
      assertEquals(
          "${AppScreens.AnnouncementFeed.name}/{eventId}",
          navController.previousBackStackEntry?.destination?.route,
      )
    }
  }

  /** Breaks if a signed-out user can still open the announcement details screen. */
  @Test
  fun aSignedOutUserOpeningTheDetailsIsSentToTheLogin() {
    addTheAnnouncement()
    showTheGraphAs(null)
    composeTestRule.runOnUiThread {
      navController.navigate(AppScreens.announcementDetails(EVENT_ID, "a1"))
    }

    composeTestRule.onNodeWithText(LOGIN_SCREEN).assertIsDisplayed()
    composeTestRule.onNodeWithTag(DetailsTags.TITLE).assertDoesNotExist()
    composeTestRule.runOnIdle {
      assertEquals(AppScreens.Login.name, navController.currentDestination?.route)
    }
  }

  /**
   * Breaks if the edit button of the details does not open the edit on top of the details, if the
   * ids of the route or the signed-in user do not reach the edit view model (the form then stays
   * empty or the save is refused), or if saving does not pop back to details that show the edit.
   */
  @Test
  fun theOrganizerEditsFromTheDetailsAndComesBackToTheEditedDetails() {
    openTheEditFromTheDetails()
    composeTestRule.runOnIdle {
      assertEquals(DETAILS_ROUTE, navController.previousBackStackEntry?.destination?.route)
    }

    composeTestRule.onNodeWithTag(EditTags.TITLE_FIELD).performTextReplacement("Stage B is open")
    composeTestRule.onNodeWithTag(EditTags.SAVE_BUTTON).performClick()

    composeTestRule.onNodeWithTag(DetailsTags.TITLE).assertTextEquals("Stage B is open")
    assertTheDetailsAreBackOnTop()
    val saved = runBlocking { repository.getEvent(EVENT_ID).announcements.single() }
    assertEquals("Stage B is open", saved.title)
  }

  /**
   * Breaks if the back arrow of the edit does not pop it, or pops again on a second tap during the
   * exit transition, which would leave the details too.
   */
  @Test
  fun twoTapsOnTheEditsBackLeaveOnlyTheEdit() {
    openTheEditFromTheDetails()
    composeTestRule.mainClock.autoAdvance = false
    composeTestRule.onNodeWithTag(EditTags.BACK_BUTTON).performClick()
    composeTestRule.mainClock.advanceTimeBy(TAP_GAP_MILLIS)
    composeTestRule.onNodeWithTag(EditTags.BACK_BUTTON).performClick()
    composeTestRule.mainClock.autoAdvance = true

    assertTheDetailsAreBackOnTop()
    composeTestRule.onNodeWithTag(DetailsTags.TITLE).assertTextEquals("Stage B is closed")
  }

  /** Breaks if a signed-out user can still open the Edit announcement screen. */
  @Test
  fun aSignedOutUserOpeningTheEditRouteIsSentToTheLogin() {
    showTheGraphAs(null)
    composeTestRule.runOnUiThread {
      navController.navigate(AppScreens.editAnnouncement(EVENT_ID, ANNOUNCEMENT_ID))
    }

    composeTestRule.onNodeWithText(LOGIN_SCREEN).assertIsDisplayed()
    composeTestRule.onNodeWithTag(EditTags.TITLE).assertDoesNotExist()
    composeTestRule.runOnIdle {
      assertEquals(AppScreens.Login.name, navController.currentDestination?.route)
    }
  }

  /** Breaks if a signed-out user can still open the announcement feed. */
  @Test
  fun aSignedOutUserOpeningTheFeedIsSentToTheLogin() {
    showTheGraphAs(null)
    composeTestRule.runOnUiThread { navController.navigate(AppScreens.announcementFeed(EVENT_ID)) }

    composeTestRule.onNodeWithText(LOGIN_SCREEN).assertIsDisplayed()
    composeTestRule.onNodeWithTag(FeedTags.TITLE).assertDoesNotExist()
    composeTestRule.runOnIdle {
      assertEquals(AppScreens.Login.name, navController.currentDestination?.route)
    }
  }

  /** Breaks if a user who is not a member of the event stays on its feed, or leaves it twice. */
  @Test
  fun aUserWhoIsNotAMemberIsSentBackFromTheFeed() {
    runBlocking {
      repository.editEvent(
          EVENT_ID,
          event.copy(members = listOf(User(OWNER_ID)), roles = mapOf(OWNER_ID to Role.OWNER)),
      )
    }
    showTheGraphAs(signedInUser)
    composeTestRule.runOnUiThread { navController.navigate(AppScreens.announcementFeed(EVENT_ID)) }

    assertThePreviousScreenIsAloneOnTheBackStack()
    composeTestRule.onNodeWithTag(FeedTags.TITLE).assertDoesNotExist()
  }

  /** Breaks if the signed-in user's uid does not reach the view model, or a non-member stays. */
  @Test
  fun aNonMemberOpeningTheDetailsGoesBackToThePreviousScreen() {
    addTheAnnouncement()
    showTheGraphAs(mockk { every { uid } returns "stranger" })
    composeTestRule.runOnUiThread {
      navController.navigate(AppScreens.announcementDetails(EVENT_ID, "a1"))
    }

    assertThePreviousScreenIsAloneOnTheBackStack()
    composeTestRule.onNodeWithTag(DetailsTags.TITLE).assertDoesNotExist()
  }

  /** Adds the announcement "a1", written by the signed-in user, to the event. */
  private fun addTheAnnouncement() {
    val announcement =
        Announcement(
            announcementId = "a1",
            title = "Stage B is closed",
            authorId = USER_ID,
            updatedAt = ZonedDateTime.now(),
        )
    runBlocking { repository.addAnnouncement(EVENT_ID, announcement) }
  }
}
