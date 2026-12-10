// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Gemini <noreply@google.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
package com.android.festivar.navigation.event

import android.content.Context
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.core.os.bundleOf
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.R
import com.android.festivar.model.ar.ArAvailability
import com.android.festivar.model.ar.ArSupport
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.chat.Chat
import com.android.festivar.model.chat.ChatRepositoryLocal
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.model.map.geometry.LocalPosition
import com.android.festivar.model.map.placedobject.PlacedObject
import com.android.festivar.model.map.placedobject.PlacedObjectKind
import com.android.festivar.model.map.placedobject.PlacedObjectsRepositoryLocal
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepositoryLocal
import com.android.festivar.navigation.AppScreens
import com.android.festivar.navigation.chat.chatGraph
import com.android.festivar.ui.ar.ArEntryTestTags
import com.android.festivar.ui.ar.ArEntryViewModel
import com.android.festivar.ui.ar.ArViewModel
import com.android.festivar.ui.chat.ChatScreenTestTags
import com.android.festivar.ui.components.datetime.DateTimeRange
import com.android.festivar.ui.components.map.FullScreenMapTestTags
import com.android.festivar.ui.components.map.MapCardTestTags
import com.android.festivar.ui.components.map.MapStateScreenTestTags
import com.android.festivar.ui.event.EventFormTestTags
import com.android.festivar.ui.event.create.CreateEventScreenTestTags
import com.android.festivar.ui.event.create.CreateEventViewModel
import com.android.festivar.ui.event.details.EventDetailsScreenTestTags
import com.android.festivar.ui.event.edit.EditEventScreenTestTags
import com.android.festivar.ui.event.overview.EventsOverviewScreenTestTags
import com.android.festivar.ui.theme.AppTheme
import com.google.firebase.auth.FirebaseUser
import io.mockk.every
import io.mockk.mockk
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EventNavGraphTest {
  @get:Rule val composeTestRule = createComposeRule()

  /**
   * Breaks if the AR route and `AppScreens.ar` no longer agree on the event or on the title (a
   * title argument named otherwise in the route, or a title that does not come back as it was
   * typed), so the AR view opens without the name of its event, or if the back arrow of the AR
   * destination does not return to the event details.
   */
  @Test
  fun arRoute_receivesTheEventAndItsDecodedTitleAndBackReturnsToDetails() {
    val eventId = "event-123"
    val title = "Fête de l'Asso & co/2026"
    val event =
        Event(
            eventId = eventId,
            ownerId = "owner-1",
            title = title,
            startDate = ZonedDateTime.now().plusDays(1),
            endDate = ZonedDateTime.now().plusDays(2),
        )
    val dataRepository =
        DataRepositoryLocal(
            authRepository =
                FakeAuthRepository(
                    currentUser = mockk<FirebaseUser> { every { uid } returns "owner-1" }
                ),
            eventsRepository = EventsRepositoryLocal(listOf(event)),
        )
    lateinit var navController: NavHostController

    composeTestRule.setContent {
      AppTheme {
        navController = rememberNavController()
        NavHost(navController, startDestination = AppScreens.eventDetails(eventId)) {
          eventGraph(navController, dataRepository)
        }
      }
    }
    composeTestRule.runOnIdle {
      navController.navigate(AppScreens.ar(eventId, title))
      // The checks of the way in are answered here, before the destination is drawn: the real
      // ones ask ARCore, which a unit test does not have.
      val arEntry = viewModelFactory {
        initializer { ArEntryViewModel(ArSupport { ArAvailability.UNSUPPORTED }) }
      }
      ViewModelProvider(checkNotNull(navController.currentBackStackEntry), arEntry)[
          ArEntryViewModel::class.java]
    }
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule
          .onAllNodesWithTag(ArEntryTestTags.UNAVAILABLE_TITLE)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }

    val arguments = navController.currentBackStackEntry?.arguments
    assertEquals(eventId, arguments?.getString("eventId"))
    assertEquals(title, arguments?.getString("title"))

    composeTestRule.onNodeWithTag(ArEntryTestTags.BACK).performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      navController.currentBackStackEntry?.destination?.route ==
          "${AppScreens.EventDetails.name}/{eventId}"
    }
  }

  /**
   * Breaks if the AR destination does not build its view model for the event it was opened on and
   * for the signed-in user: the objects of the event would not be drawn, or the owner could not
   * edit them.
   */
  @Test
  fun arRoute_buildsTheViewModelOfItsEventForTheSignedInUser() {
    val eventId = "event-123"
    val event =
        Event(
            eventId = eventId,
            ownerId = "owner-1",
            title = "Summer festival",
            startDate = ZonedDateTime.now().plusDays(1),
            endDate = ZonedDateTime.now().plusDays(2),
        )
    val stage =
        PlacedObject(
            "stage",
            eventId,
            "Main stage",
            PlacedObjectKind.STAGE,
            LocalPosition(0.0, 5.0),
            6.0,
            4.0,
            1.0,
            0.0,
        )
    val objects = PlacedObjectsRepositoryLocal()
    runBlocking { objects.addObject(stage) }
    val dataRepository =
        DataRepositoryLocal(
            authRepository =
                FakeAuthRepository(
                    currentUser = mockk<FirebaseUser> { every { uid } returns "owner-1" }
                ),
            eventsRepository = EventsRepositoryLocal(listOf(event)),
            placedObjectsRepository = objects,
        )
    lateinit var navController: NavHostController
    composeTestRule.setContent {
      AppTheme {
        navController = rememberNavController()
        NavHost(navController, startDestination = AppScreens.eventDetails(eventId)) {
          eventGraph(navController, dataRepository)
        }
      }
    }
    composeTestRule.runOnIdle {
      navController.navigate(AppScreens.ar(eventId, event.title))
      // The checks of the way in answer here: the real ones ask ARCore, which is not here.
      val arEntry = viewModelFactory {
        initializer { ArEntryViewModel(ArSupport { ArAvailability.UNSUPPORTED }) }
      }
      ViewModelProvider(checkNotNull(navController.currentBackStackEntry), arEntry)[
          ArEntryViewModel::class.java]
    }
    composeTestRule.waitForIdle()

    // The view model the destination built, read back from its entry: a factory that fails
    // proves none is built here.
    val arViewModel =
        ViewModelProvider(
            checkNotNull(navController.currentBackStackEntry),
            viewModelFactory { initializer<ArViewModel> { error("not built by the route") } },
        )[ArViewModel::class.java]
    val screen = CoroutineScope(Dispatchers.Main).launch { arViewModel.uiState.collect {} }
    composeTestRule.waitForIdle()
    val state = arViewModel.uiState.value
    assertEquals(listOf(stage), state.objects)
    assertTrue(state.canEditLayout)
    screen.cancel()
  }

  /**
   * Breaks if reading a text argument crashes, or gives something else than an empty text, when the
   * destination was opened without it.
   */
  @Test
  fun textArgument_isEmptyWithoutArgumentsOrWithoutThatOne() {
    assertEquals("", null.textArgument("title"))
    assertEquals("", bundleOf("eventId" to "e1").textArgument("title"))
    assertEquals("Balelec", bundleOf("title" to "Balelec").textArgument("title"))
  }

  /**
   * Breaks if the Edit event route does not load the event of its argument, or back does not return
   * to that event's details.
   */
  @Test
  fun editEventRoute_loadsEventFromArgumentAndBackReturnsToDetails() {
    val eventId = "event-123"
    val event =
        Event(
            eventId = eventId,
            ownerId = "owner-1",
            title = "Festival from route",
            startDate = ZonedDateTime.now().plusDays(1),
            endDate = ZonedDateTime.now().plusDays(2),
        )
    val dataRepository =
        DataRepositoryLocal(
            authRepository =
                FakeAuthRepository(
                    currentUser = mockk<FirebaseUser> { every { uid } returns "owner-1" }
                ),
            eventsRepository = EventsRepositoryLocal(listOf(event)),
        )
    lateinit var navController: NavHostController

    composeTestRule.setContent {
      AppTheme {
        navController = rememberNavController()
        NavHost(navController, startDestination = AppScreens.eventDetails(eventId)) {
          eventGraph(navController, dataRepository)
        }
      }
    }
    composeTestRule.runOnIdle { navController.navigate(AppScreens.editEvent(eventId)) }
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule
          .onAllNodesWithTag(EventFormTestTags.NAME_FIELD)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }

    assertEquals(
        eventId,
        navController.currentBackStackEntry?.arguments?.getString("eventId"),
    )
    val nameField = composeTestRule.onNodeWithTag(EventFormTestTags.NAME_FIELD)
    assertEquals(
        event.title,
        nameField.fetchSemanticsNode().config[SemanticsProperties.EditableText].text,
    )
    composeTestRule.onNodeWithTag(EventFormTestTags.BACK_BUTTON).performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      navController.currentBackStackEntry?.destination?.route ==
          "${AppScreens.EventDetails.name}/{eventId}"
    }

    assertEquals(eventId, navController.currentBackStackEntry?.arguments?.getString("eventId"))
  }

  /** Breaks if a member whose role cannot edit the event is not sent back to the event details. */
  @Test
  fun editEventRoute_memberWithoutEditRightReturnsToDetails() {
    val eventId = "event-123"
    val staffId = "staff-1"
    val event =
        Event(
                eventId = eventId,
                ownerId = "owner-1",
                title = "Festival",
                startDate = ZonedDateTime.now().plusDays(1),
                endDate = ZonedDateTime.now().plusDays(2),
            )
            .addMember(User(uid = staffId))
            .let { it.setRole(it.ownerId, staffId, Role.STAFF) }
    val dataRepository =
        DataRepositoryLocal(
            authRepository =
                FakeAuthRepository(
                    currentUser = mockk<FirebaseUser> { every { uid } returns staffId }
                ),
            eventsRepository = EventsRepositoryLocal(listOf(event)),
        )
    lateinit var navController: NavHostController

    composeTestRule.setContent {
      AppTheme {
        navController = rememberNavController()
        NavHost(navController, startDestination = AppScreens.eventDetails(eventId)) {
          eventGraph(navController, dataRepository)
        }
      }
    }
    composeTestRule.runOnIdle { navController.navigate(AppScreens.editEvent(eventId)) }
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      navController.currentBackStackEntry?.destination?.route ==
          "${AppScreens.EventDetails.name}/{eventId}"
    }

    assertEquals(eventId, navController.currentBackStackEntry?.arguments?.getString("eventId"))
    composeTestRule.onNodeWithTag(EditEventScreenTestTags.SCREEN).assertDoesNotExist()
  }

  /** Breaks if deleting the event from its details does not delete it and go back to the list. */
  @Test
  fun eventDetailsRoute_deletingReturnsToTheEventsOverview() {
    val eventsRepository =
        redMenuActionFromTheDetails(
            "owner-1",
            EventDetailsScreenTestTags.DELETE_MENU_ITEM,
            EventDetailsScreenTestTags.DELETE_CONFIRM_BUTTON,
        )

    assertThrows(NoSuchElementException::class.java) {
      runBlocking { eventsRepository.getEvent("event-123") }
    }
  }

  /**
   * Breaks if the graph does not pass `onEventLeft` to the details, or reports a leave like a
   * removal, so the member who left is told they were removed.
   */
  @Test
  fun eventDetailsRoute_leavingReturnsToTheEventsOverviewWithoutANotice() {
    redMenuActionFromTheDetails(
        "member-1",
        EventDetailsScreenTestTags.LEAVE_MENU_ITEM,
        EventDetailsScreenTestTags.LEAVE_CONFIRM_BUTTON,
    )

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.NOTICE).assertDoesNotExist()
  }

  /**
   * Breaks if a removed member, or the visitor of a deleted event, is sent back without a word or
   * with the other's sentence, or if the notice cannot be dismissed, or a notice left undismissed
   * is still there when the user comes back from another screen.
   */
  @Test
  fun eventDetailsRoute_aUserOutOfTheEventReturnsToTheOverviewWithItsNotice() {
    val owner = User(uid = "owner-1", joinedEvents = listOf("event-123"))
    val outsider = User(uid = "user-1")
    val event =
        Event(
            eventId = "event-123",
            ownerId = owner.uid,
            title = "Festival",
            members = listOf(owner),
            startDate = ZonedDateTime.now().plusDays(1),
            endDate = ZonedDateTime.now().plusDays(2),
        )
    val navController = setOverviewGraph(event, outsider.uid, listOf(owner, outsider))

    composeTestRule.runOnIdle { navController.navigate(AppScreens.eventDetails("missing")) }
    awaitNotice(shown = true)
    composeTestRule.onNodeWithText(string(R.string.events_overview_notice_gone)).assertIsDisplayed()

    composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.NOTICE_DISMISS).performClick()
    awaitNotice(shown = false)

    composeTestRule.runOnIdle { navController.navigate(AppScreens.eventDetails(event.eventId)) }
    awaitNotice(shown = true)
    composeTestRule
        .onNodeWithText(string(R.string.events_overview_notice_removed))
        .assertIsDisplayed()

    composeTestRule.runOnIdle { navController.navigate(AppScreens.CreateEvent.name) }
    awaitTag(EventFormTestTags.NAME_FIELD)
    composeTestRule.waitForIdle()
    composeTestRule.runOnIdle { navController.popBackStack() }
    awaitTag(EventsOverviewScreenTestTags.TITLE)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.NOTICE).assertDoesNotExist()
  }

  /** Breaks if a blank event id is accepted by the Edit event route. */
  @Test
  fun editEventRoute_rejectsBlankEventId() {
    assertThrows(IllegalArgumentException::class.java) { requireEventId(" ") }
  }

  /** Breaks if saving the Edit event route does not return to that event's details. */
  @Test
  fun editEventRoute_savingReturnsToDetails() {
    val eventId = "event-123"
    val event =
        Event(
            eventId = eventId,
            ownerId = "owner-1",
            title = "Festival",
            startDate = ZonedDateTime.now().plusDays(1),
            endDate = ZonedDateTime.now().plusDays(2),
        )
    val firebaseUser = mockk<FirebaseUser> { every { uid } returns event.ownerId }
    val dataRepository =
        DataRepositoryLocal(
            authRepository = FakeAuthRepository(currentUser = firebaseUser),
            eventsRepository = EventsRepositoryLocal(listOf(event)),
        )
    lateinit var navController: NavHostController

    composeTestRule.setContent {
      AppTheme {
        navController = rememberNavController()
        NavHost(navController, startDestination = AppScreens.eventDetails(eventId)) {
          eventGraph(navController, dataRepository)
        }
      }
    }
    composeTestRule.runOnIdle { navController.navigate(AppScreens.editEvent(eventId)) }
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule
          .onAllNodesWithTag(EventFormTestTags.NAME_FIELD)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }

    composeTestRule.onNodeWithTag(EventFormTestTags.NAME_FIELD).performTextClearance()
    composeTestRule.onNodeWithTag(EventFormTestTags.NAME_FIELD).performTextInput("Updated festival")
    composeTestRule.onNodeWithTag(EventFormTestTags.SUBMIT_BUTTON).performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      navController.currentBackStackEntry?.destination?.route ==
          "${AppScreens.EventDetails.name}/{eventId}"
    }

    assertEquals(eventId, navController.currentBackStackEntry?.arguments?.getString("eventId"))
  }

  /** Breaks if the create event route lets an anonymous account stay on the form. */
  @Test
  fun createEventRoute_anonymousAccountReturnsToOverview() {
    val navController = openCreateEventRoute(isAnonymous = true)

    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      navController.currentBackStackEntry?.destination?.route == AppScreens.EventsOverview.name
    }

    composeTestRule.onNodeWithTag(CreateEventScreenTestTags.SCREEN).assertDoesNotExist()
  }

  /** Breaks if the create event route sends a signed-up account back to the overview. */
  @Test
  fun createEventRoute_signedUpAccountStaysOnForm() {
    val navController = openCreateEventRoute(isAnonymous = false)

    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule
          .onAllNodesWithTag(EventFormTestTags.NAME_FIELD)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }

    assertEquals(
        AppScreens.CreateEvent.name,
        navController.currentBackStackEntry?.destination?.route,
    )
  }

  /**
   * Breaks if saving on the create route does not open the details of the event that was just
   * stored (it still pops to the overview, or opens another id).
   */
  @Test
  fun createEventRoute_savingOpensTheDetailsOfTheNewEvent() {
    val dataRepository = signedUpRepository(isAnonymous = false)
    val navController = openCreateEventRoute(isAnonymous = false, dataRepository = dataRepository)

    saveTheForm(navController)
    waitForRoute(navController, AppScreens.EventDetails)

    val stored = runBlocking { dataRepository.eventsRepository.getEventsForUser("user-1") }
    assertEquals(1, stored.size)
    assertEquals(
        stored.single().eventId,
        navController.currentBackStackEntry?.arguments?.getString("eventId"),
    )
  }

  /**
   * Breaks if the create form stays on the back stack after the save, so back from the new event
   * returns to the form instead of the overview.
   */
  @Test
  fun createEventRoute_backFromTheNewEventReturnsToTheOverviewNotTheForm() {
    val navController = openCreateEventRoute(isAnonymous = false)

    saveTheForm(navController)
    waitForRoute(navController, AppScreens.EventDetails)

    assertEquals(
        AppScreens.EventsOverview.name,
        navController.previousBackStackEntry?.destination?.route,
    )
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule
          .onAllNodesWithTag(EventDetailsScreenTestTags.BACK_BUTTON)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.BACK_BUTTON).performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      navController.currentBackStackEntry?.destination?.route == AppScreens.EventsOverview.name
    }

    composeTestRule.onNodeWithTag(EventFormTestTags.NAME_FIELD).assertDoesNotExist()
  }

  /**
   * Breaks if a form opened twice by a double tap on Create leaves its first copy under the new
   * event, so back from the details returns to an empty form.
   */
  @Test
  fun createEventRoute_aFormOpenedTwiceLeavesNoFormUnderTheNewEvent() {
    val navController = openCreateEventRoute(isAnonymous = false)
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule
          .onAllNodesWithTag(EventFormTestTags.NAME_FIELD)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    composeTestRule.runOnIdle { navController.navigate(AppScreens.CreateEvent.name) }
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      navController.previousBackStackEntry?.destination?.route == AppScreens.CreateEvent.name
    }

    saveTheForm(navController)
    waitForRoute(navController, AppScreens.EventDetails)

    assertEquals(
        AppScreens.EventsOverview.name,
        navController.previousBackStackEntry?.destination?.route,
    )
  }

  /**
   * Breaks if the chat route does not show the chat screen, or its back button does not return to
   * the events overview.
   */
  @Test
  fun chatRoute_opensChatScreenAndBackPopsStack() {
    val uid = "user-1"
    val chatId = "chat-1"
    val chat = Chat(chatId = chatId, eventId = "event-1", members = listOf(uid))
    val startDate = ZonedDateTime.parse("2026-01-01T10:00:00Z")
    val event =
        Event(
            eventId = "event-1",
            ownerId = uid,
            title = "Festival",
            startDate = startDate,
            endDate = startDate.plusHours(1),
            chatIds = listOf(chatId),
        )
    val firebaseUser =
        mockk<FirebaseUser> {
          every { this@mockk.uid } returns uid
          every { this@mockk.isAnonymous } returns false
        }
    val dataRepository =
        DataRepositoryLocal(
            authRepository = FakeAuthRepository(currentUser = firebaseUser),
            eventsRepository = EventsRepositoryLocal(listOf(event)),
            usersRepository = UsersRepositoryLocal(listOf(User(uid = uid))),
            chatRepository = ChatRepositoryLocal(listOf(chat)),
        )
    lateinit var navController: NavHostController

    composeTestRule.setContent {
      AppTheme {
        navController = rememberNavController()
        NavHost(navController, startDestination = AppScreens.EventsOverview.name) {
          eventGraph(navController, dataRepository)
          chatGraph(navController, dataRepository)
        }
      }
    }
    composeTestRule.runOnIdle { navController.navigate(AppScreens.chat("event-1", chatId)) }
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule
          .onAllNodesWithTag(ChatScreenTestTags.SCREEN)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    composeTestRule.onNodeWithTag(ChatScreenTestTags.BACK_BUTTON).performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      navController.currentBackStackEntry?.destination?.route == AppScreens.EventsOverview.name
    }
  }

  private fun signedUpRepository(isAnonymous: Boolean): DataRepositoryLocal {
    val uid = "user-1"
    val firebaseUser =
        mockk<FirebaseUser> {
          every { this@mockk.uid } returns uid
          every { this@mockk.isAnonymous } returns isAnonymous
        }
    return DataRepositoryLocal(
        authRepository = FakeAuthRepository(currentUser = firebaseUser),
        usersRepository = UsersRepositoryLocal(listOf(User(uid = uid))),
    )
  }

  /**
   * Starts on the events overview, signed in with an account that is anonymous or not, and opens
   * the create event route on top of it, as the "Create" button does.
   */
  private fun openCreateEventRoute(
      isAnonymous: Boolean,
      dataRepository: DataRepositoryLocal = signedUpRepository(isAnonymous),
  ): NavHostController {
    lateinit var navController: NavHostController

    composeTestRule.setContent {
      AppTheme {
        navController = rememberNavController()
        NavHost(navController, startDestination = AppScreens.EventsOverview.name) {
          eventGraph(navController, dataRepository)
        }
      }
    }
    composeTestRule.runOnIdle { navController.navigate(AppScreens.CreateEvent.name) }
    return navController
  }

  private fun string(id: Int) = ApplicationProvider.getApplicationContext<Context>().getString(id)

  private fun awaitTag(tag: String) {
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }
  }

  private fun awaitNotice(shown: Boolean) {
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule
          .onAllNodesWithTag(EventsOverviewScreenTestTags.NOTICE)
          .fetchSemanticsNodes()
          .isNotEmpty() == shown
    }
  }

  /** The graph from the events overview, signed in as [userId], with [users] stored. */
  private fun setOverviewGraph(
      event: Event,
      userId: String,
      users: List<User>,
      eventsRepository: EventsRepositoryLocal = EventsRepositoryLocal(listOf(event)),
  ): NavHostController {
    val dataRepository =
        DataRepositoryLocal(
            authRepository =
                FakeAuthRepository(
                    currentUser =
                        mockk<FirebaseUser> {
                          every { uid } returns userId
                          every { isAnonymous } returns false
                        }
                ),
            eventsRepository = eventsRepository,
            usersRepository = UsersRepositoryLocal(users),
        )
    lateinit var navController: NavHostController
    composeTestRule.setContent {
      AppTheme {
        navController = rememberNavController()
        NavHost(navController, startDestination = AppScreens.EventsOverview.name) {
          eventGraph(navController, dataRepository)
        }
      }
    }
    return navController
  }

  /**
   * Opens the details of an event owned by "owner-1" with the member "member-1", signed in as
   * [userId], taps [menuItem] then [confirmButton], and waits for the overview. Returns the events.
   */
  private fun redMenuActionFromTheDetails(
      userId: String,
      menuItem: String,
      confirmButton: String,
  ): EventsRepositoryLocal {
    val eventId = "event-123"
    val owner = User(uid = "owner-1", joinedEvents = listOf(eventId))
    val member = User(uid = "member-1", joinedEvents = listOf(eventId))
    val event =
        Event(
                eventId = eventId,
                ownerId = owner.uid,
                title = "Festival",
                members = listOf(owner),
                startDate = ZonedDateTime.now().plusDays(1),
                endDate = ZonedDateTime.now().plusDays(2),
            )
            .addMember(member)
    val eventsRepository = EventsRepositoryLocal(listOf(event))
    val navController = setOverviewGraph(event, userId, listOf(owner, member), eventsRepository)

    composeTestRule.runOnIdle { navController.navigate(AppScreens.eventDetails(eventId)) }
    awaitTag(EventDetailsScreenTestTags.MORE_ACTIONS_BUTTON)
    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.MORE_ACTIONS_BUTTON).performClick()
    composeTestRule.onNodeWithTag(menuItem).performClick()
    composeTestRule.onNodeWithTag(confirmButton).performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      navController.currentBackStackEntry?.destination?.route == AppScreens.EventsOverview.name
    }
    return eventsRepository
  }

  /** Fills a valid form through the view model the create route built, and taps "Create". */
  private fun saveTheForm(navController: NavHostController) {
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule
          .onAllNodesWithTag(EventFormTestTags.NAME_FIELD)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    // The view model the route built, read back from its entry: a factory that fails proves none
    // is built here.
    val viewModel =
        ViewModelProvider(
            checkNotNull(navController.currentBackStackEntry),
            viewModelFactory {
              initializer<CreateEventViewModel> { error("not built by the route") }
            },
        )[CreateEventViewModel::class.java]
    composeTestRule.runOnIdle {
      viewModel.updateName("Summer festival")
      viewModel.updateRange(
          DateTimeRange(
              startDate = LocalDate.now().plusWeeks(1),
              endDate = LocalDate.now().plusWeeks(2),
          )
      )
    }
    composeTestRule.onNodeWithTag(EventFormTestTags.SUBMIT_BUTTON).performClick()
  }

  private fun locatedEvent(eventId: String, ownerId: String, location: Location?) =
      Event(
          eventId = eventId,
          ownerId = ownerId,
          title = "Festival",
          startDate = ZonedDateTime.now().plusDays(1),
          endDate = ZonedDateTime.now().plusDays(2),
          location = location,
      )

  private fun setEventGraph(event: Event, userId: String): NavHostController {
    val dataRepository =
        DataRepositoryLocal(
            authRepository =
                FakeAuthRepository(
                    currentUser = mockk<FirebaseUser> { every { uid } returns userId }
                ),
            eventsRepository = EventsRepositoryLocal(listOf(event)),
        )
    lateinit var navController: NavHostController
    composeTestRule.setContent {
      AppTheme {
        navController = rememberNavController()
        NavHost(navController, startDestination = AppScreens.eventDetails(event.eventId)) {
          eventGraph(navController, dataRepository)
        }
      }
    }
    return navController
  }

  private fun waitForRoute(navController: NavHostController, screen: AppScreens) {
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      navController.currentBackStackEntry?.destination?.route == "${screen.name}/{eventId}"
    }
  }

  /**
   * Breaks if tapping the map card of an event with a location does not open the full map, or if
   * its back button does not return to the details of that event.
   */
  @Test
  fun mapCard_opensTheFullMapAndBackReturnsToTheDetails() {
    val event = locatedEvent("event-123", "owner-1", Location("EPFL", GeoPosition(46.52, 6.56)))
    val navController = setEventGraph(event, "owner-1")
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      // The icon is merged into the clickable card, so only the unmerged tree has it as a node.
      composeTestRule
          .onAllNodesWithTag(MapCardTestTags.OPEN_MAP, useUnmergedTree = true)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }

    composeTestRule.onNodeWithTag(MapCardTestTags.OPEN_MAP, useUnmergedTree = true).performClick()
    waitForRoute(navController, AppScreens.EventMap)

    assertEquals("event-123", navController.currentBackStackEntry?.arguments?.getString("eventId"))
    composeTestRule.onNodeWithTag(FullScreenMapTestTags.BACK_BUTTON).performClick()
    waitForRoute(navController, AppScreens.EventDetails)
  }

  /** Breaks if a member who is not the organizer cannot open the full map. */
  @Test
  fun mapCard_opensTheFullMapForAMember() {
    val event =
        locatedEvent("event-123", "owner-1", Location("EPFL", GeoPosition(46.52, 6.56)))
            .addMember(User(uid = "member-1"))
    val navController = setEventGraph(event, "member-1")
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      // The icon is merged into the clickable card, so only the unmerged tree has it as a node.
      composeTestRule
          .onAllNodesWithTag(MapCardTestTags.OPEN_MAP, useUnmergedTree = true)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }

    composeTestRule.onNodeWithTag(MapCardTestTags.OPEN_MAP, useUnmergedTree = true).performClick()
    waitForRoute(navController, AppScreens.EventMap)

    composeTestRule.onNodeWithTag(FullScreenMapTestTags.BACK_BUTTON).assertExists()
  }

  /**
   * Breaks if the map route of an event without a location shows a map of nowhere, or leaves
   * without a word instead of explaining, and keeps the user from going back to the details.
   */
  @Test
  fun eventMapRoute_withoutLocationExplainsAndBackReturnsToTheDetails() {
    val event = locatedEvent("event-123", "owner-1", null)
    val navController = setEventGraph(event, "owner-1")
    composeTestRule.runOnIdle { navController.navigate(AppScreens.eventMap("event-123")) }
    waitForRoute(navController, AppScreens.EventMap)

    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule
          .onAllNodesWithTag(MapStateScreenTestTags.ERROR)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    composeTestRule.onNodeWithTag(FullScreenMapTestTags.BACK_BUTTON).assertDoesNotExist()
    composeTestRule.onNodeWithTag(MapStateScreenTestTags.BACK_BUTTON).performClick()

    waitForRoute(navController, AppScreens.EventDetails)
  }
}
