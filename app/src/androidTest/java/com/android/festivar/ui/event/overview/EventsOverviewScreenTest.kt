// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.ui.event.overview

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.model.task.Task
import com.android.festivar.model.user.User
import com.android.festivar.ui.components.offline.LocalIsOnline
import com.android.festivar.ui.components.offline.OfflineReason
import com.android.festivar.ui.components.offline.OfflineTestTags
import com.android.festivar.ui.components.states.EmptyStateTestTags
import com.android.festivar.ui.components.states.RefreshableListTestTags
import com.android.festivar.ui.components.states.assertFailedReloadKeeps
import com.android.festivar.ui.theme.AppTheme
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EventsOverviewScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  /**
   * An [EventsRepositoryLocal] serving [events]. It throws [error] on every fetch of the events of
   * a user while it is set, waits for [gate] to be completed before answering when it is set, and
   * counts the [fetches].
   */
  private class EventsRepositoryImpl(
      events: List<Event> = listOf(),
      @Volatile var error: Exception? = null,
      @Volatile var gate: CompletableDeferred<Unit>? = null,
      private val local: EventsRepository = EventsRepositoryLocal(events),
  ) : EventsRepository by local {
    val fetches = AtomicInteger()

    override suspend fun getEventsForUser(userId: String): List<Event> {
      fetches.incrementAndGet()
      gate?.await()
      error?.let { throw it }
      return local.getEventsForUser(userId)
    }
  }

  /** A [LifecycleOwner] whose state the test moves itself, e.g. to send the screen to the back. */
  private class TestLifecycleOwner : LifecycleOwner {
    val registry = LifecycleRegistry.createUnsafe(this)
    override val lifecycle: Lifecycle
      get() = registry
  }

  private fun getDate(year: Int, month: Int, day: Int, hour: Int = 0): ZonedDateTime {
    return ZonedDateTime.of(year, month, day, hour, 0, 0, 0, ZoneId.of("Europe/Zurich"))
  }

  /** The fixed current time of every test: 17/10/2026 at 18:00. */
  private val now = getDate(2026, 10, 17, hour = 18)

  /** The signed-in user of every test, member of every event. */
  private val sara = User(uid = "u1", name = "Sara", surname = "Keller")
  private val marc = User(uid = "u2", name = "Marc", surname = "Dubois")
  private val alice = User(uid = "u3", name = "Alice", surname = "Lambert")
  private val bob = User(uid = "u4", name = "Bob", surname = "Morel")

  private val ongoingEvent =
      Event(
          eventId = "0",
          ownerId = sara.uid,
          title = "Fête de l'Asso",
          description = "The yearly party of the association",
          members = listOf(sara, marc, alice, bob),
          startDate = getDate(2026, 10, 17, hour = 16),
          endDate = getDate(2026, 10, 17, hour = 23),
          location = Location("Esplanade EPFL", GeoPosition(46.5191, 6.5668)),
          tasks =
              listOf(
                  Task(ownerId = "owner-1", taskId = "t1", eventId = "0", title = "Set up the bar"),
                  Task(
                      ownerId = "owner-1",
                      taskId = "t2",
                      eventId = "0",
                      title = "Sound check",
                      completed = true,
                  ),
                  Task(ownerId = "owner-1", taskId = "t3", eventId = "0", title = "Clean up"),
              ),
      )

  private val upcomingEvent =
      Event(
          eventId = "1",
          ownerId = sara.uid,
          title = "Soirée Jazz",
          description = "A jazz concert at Satellite",
          members = listOf(sara),
          startDate = getDate(2026, 10, 19, hour = 20),
          endDate = getDate(2026, 10, 20, hour = 1),
          location = Location("Satellite", GeoPosition(46.5191, 6.5668)),
          tasks =
              listOf(
                  Task(ownerId = "owner-1", taskId = "t4", eventId = "1", title = "Book the band")
              ),
      )

  private val pastEvent =
      Event(
          eventId = "2",
          ownerId = sara.uid,
          title = "Balélec",
          description = "The EPFL music festival",
          members = listOf(sara),
          startDate = getDate(2026, 5, 8, hour = 17),
          endDate = getDate(2026, 5, 9, hour = 5),
          closed = true,
      )

  private fun createViewModel(withRepository: EventsRepository): EventsOverviewViewModel {
    return EventsOverviewViewModel(
        dataRepository =
            DataRepositoryLocal(FakeAuthRepository(), eventsRepository = withRepository),
        uId = sara.uid,
        now = { now },
    )
  }

  private fun setContent(
      withRepository: EventsRepository,
      onSelectEvent: (Event) -> Unit = {},
      onJoinEvent: () -> Unit = {},
      onAddEvent: () -> Unit = {},
      viewModel: EventsOverviewViewModel = createViewModel(withRepository),
      lifecycleOwner: LifecycleOwner? = null,
      online: State<Boolean> = mutableStateOf(true),
  ): EventsOverviewViewModel {
    composeTestRule.setContent {
      // Without a lifecycleOwner, the screen follows the activity of the test, already resumed
      CompositionLocalProvider(
          LocalLifecycleOwner provides (lifecycleOwner ?: LocalLifecycleOwner.current),
          LocalIsOnline provides online.value,
      ) {
        AppTheme {
          EventsOverviewScreen(
              eventsOverviewViewModel = viewModel,
              onSelectEvent = onSelectEvent,
              onJoinEvent = onJoinEvent,
              onAddEvent = onAddEvent,
          )
        }
      }
    }
    return viewModel
  }

  /** Shows [EventsOverviewContent] alone, with the given [uiState]. */
  private fun setContent(
      uiState: EventsOverviewUIState,
      onJoinEvent: () -> Unit = {},
      onAddEvent: () -> Unit = {},
      online: State<Boolean> = mutableStateOf(true),
  ) {
    composeTestRule.setContent {
      CompositionLocalProvider(LocalIsOnline provides online.value) {
        AppTheme {
          EventsOverviewContent(
              uiState = uiState,
              onJoinEvent = onJoinEvent,
              onAddEvent = onAddEvent,
          )
        }
      }
    }
  }

  /** Asserts that neither the "Join" nor the "Create" button is in the screen. */
  private fun assertJoinAndCreateButtonsDoNotExist() {
    composeTestRule
        .onNodeWithTag(EventsOverviewScreenTestTags.JOIN_EVENT_BUTTON)
        .assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(EventsOverviewScreenTestTags.CREATE_EVENT_BUTTON)
        .assertDoesNotExist()
  }

  /**
   * Asserts that [event]'s item contains a descendant matching [matcher], looking at the unmerged
   * tree so that each text of the card can be matched on its own.
   */
  private fun onEventItem(event: Event, matcher: SemanticsMatcher) {
    composeTestRule
        .onNode(
            hasTestTag(EventsOverviewScreenTestTags.getTestTagForEventItem(event))
                .and(hasAnyDescendant(matcher)),
            useUnmergedTree = true,
        )
        .assertIsDisplayed()
  }

  /**
   * Breaks if the title, a chip, the list or the + button is not shown, or Join and Create show
   * before + is tapped.
   */
  @Test
  fun displaysAllComponents() {
    setContent(withRepository = EventsRepositoryImpl(listOf(ongoingEvent)))

    composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.TITLE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.ONGOING_CHIP).assertIsDisplayed()
    composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.UPCOMING_CHIP).assertIsDisplayed()
    composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.PAST_CHIP).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(EventsOverviewScreenTestTags.EVENT_ACTIONS_BUTTON)
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.EVENT_LIST).assertIsDisplayed()
    assertJoinAndCreateButtonsDoNotExist()
    composeTestRule.onNodeWithTag(EmptyStateTestTags.TITLE).assertDoesNotExist()
  }

  /** Breaks if a chip does not show the number of events of its category. */
  @Test
  fun chipsShowTheNumberOfEventsOfTheirCategory() {
    val laterUpcoming =
        upcomingEvent.copy(
            eventId = "3",
            startDate = getDate(2026, 12, 1),
            endDate = getDate(2026, 12, 2),
        )
    setContent(
        withRepository =
            EventsRepositoryImpl(listOf(ongoingEvent, upcomingEvent, laterUpcoming, pastEvent))
    )

    composeTestRule
        .onNode(hasTestTag(EventsOverviewScreenTestTags.ONGOING_CHIP).and(hasText("1")))
        .assertIsDisplayed()
    composeTestRule
        .onNode(hasTestTag(EventsOverviewScreenTestTags.UPCOMING_CHIP).and(hasText("2")))
        .assertIsDisplayed()
    composeTestRule
        .onNode(hasTestTag(EventsOverviewScreenTestTags.PAST_CHIP).and(hasText("1")))
        .assertIsDisplayed()
  }

  /** Breaks if, without ongoing events, the first category with events is not shown by default. */
  @Test
  fun firstCategoryWithEventsIsShownByDefault() {
    setContent(withRepository = EventsRepositoryImpl(listOf(upcomingEvent, pastEvent)))

    onEventItem(upcomingEvent, hasText(upcomingEvent.title))
    composeTestRule
        .onNodeWithTag(EventsOverviewScreenTestTags.getTestTagForEventItem(pastEvent))
        .assertDoesNotExist()
    composeTestRule.onNodeWithTag(RefreshableListTestTags.FILTER_EMPTY).assertDoesNotExist()
  }

  /** Breaks if the ongoing events are not the ones shown by default. */
  @Test
  fun ongoingEventsAreShownByDefault() {
    setContent(
        withRepository = EventsRepositoryImpl(listOf(ongoingEvent, upcomingEvent, pastEvent))
    )

    onEventItem(ongoingEvent, hasText(ongoingEvent.title))
    composeTestRule
        .onNodeWithTag(EventsOverviewScreenTestTags.getTestTagForEventItem(upcomingEvent))
        .assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(EventsOverviewScreenTestTags.getTestTagForEventItem(pastEvent))
        .assertDoesNotExist()
  }

  /** Breaks if the upcoming chip does not show only the upcoming events. */
  @Test
  fun upcomingChipShowsUpcomingEvents() {
    setContent(
        withRepository = EventsRepositoryImpl(listOf(ongoingEvent, upcomingEvent, pastEvent))
    )

    composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.UPCOMING_CHIP).performClick()

    onEventItem(upcomingEvent, hasText(upcomingEvent.title))
    composeTestRule
        .onNodeWithTag(EventsOverviewScreenTestTags.getTestTagForEventItem(ongoingEvent))
        .assertDoesNotExist()
  }

  /** Breaks if the past chip does not show only the past events. */
  @Test
  fun pastChipShowsPastEvents() {
    setContent(
        withRepository = EventsRepositoryImpl(listOf(ongoingEvent, upcomingEvent, pastEvent))
    )

    composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.PAST_CHIP).performClick()

    onEventItem(pastEvent, hasText(pastEvent.title))
    composeTestRule
        .onNodeWithTag(EventsOverviewScreenTestTags.getTestTagForEventItem(ongoingEvent))
        .assertDoesNotExist()
  }

  /**
   * Breaks if an empty ongoing or upcoming category does not show its own message, shows the empty
   * state, or hides the + button.
   */
  @Test
  fun emptyOngoingAndUpcomingCategoriesShowAMessage() {
    setContent(withRepository = EventsRepositoryImpl(listOf(pastEvent)))
    val message = composeTestRule.onNodeWithTag(RefreshableListTestTags.FILTER_EMPTY)

    // The past events are shown first, as the only category with events
    composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.ONGOING_CHIP).performClick()
    message.assertIsDisplayed().assertTextEquals("You have no ongoing event.")
    composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.UPCOMING_CHIP).performClick()
    message.assertIsDisplayed().assertTextEquals("You have no upcoming event.")

    composeTestRule.onNodeWithTag(EmptyStateTestTags.TITLE).assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(EventsOverviewScreenTestTags.EVENT_ACTIONS_BUTTON)
        .assertIsDisplayed()
  }

  /** Breaks if an empty past category does not show its own message. */
  @Test
  fun emptyPastCategoryShowsAMessage() {
    setContent(withRepository = EventsRepositoryImpl(listOf(ongoingEvent)))

    composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.PAST_CHIP).performClick()

    composeTestRule
        .onNodeWithTag(RefreshableListTestTags.FILTER_EMPTY)
        .assertIsDisplayed()
        .assertTextEquals("You have no past event.")
  }

  /**
   * Breaks if a user without events does not get the empty state with Join and Create, or still
   * gets the + button.
   */
  @Test
  fun emptyStateIsShownWhenTheUserHasNoEvent() {
    setContent(withRepository = EventsRepositoryImpl())

    composeTestRule
        .onNodeWithTag(EmptyStateTestTags.TITLE)
        .assertIsDisplayed()
        .assertTextEquals("No events yet")
    composeTestRule.onNodeWithText("Join or create an event.").assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(EventsOverviewScreenTestTags.JOIN_EVENT_BUTTON)
        .assertIsDisplayed()
        .assertTextEquals("Join")
    composeTestRule
        .onNodeWithTag(EventsOverviewScreenTestTags.CREATE_EVENT_BUTTON)
        .assertIsDisplayed()
        .assertTextEquals("Create")

    composeTestRule
        .onNodeWithTag(EventsOverviewScreenTestTags.EVENT_ACTIONS_BUTTON)
        .assertDoesNotExist()
  }

  /** Breaks if an event ending on its start day does not show this day only, then its location. */
  @Test
  fun sameDayEventShowsItsDayAndLocation() {
    setContent(withRepository = EventsRepositoryImpl(listOf(ongoingEvent)))

    onEventItem(ongoingEvent, hasText("Sat 17 Oct · Esplanade EPFL", substring = false))
  }

  /**
   * Breaks if an event over days of one month does not show the month once, or an event without
   * location shows one.
   */
  @Test
  fun multiDayEventShowsEndDayAndNoLocationIfBlank() {
    setContent(withRepository = EventsRepositoryImpl(listOf(pastEvent)))
    composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.PAST_CHIP).performClick()

    onEventItem(pastEvent, hasText("Fri 8 to Sat 9 May", substring = false))
  }

  /** Breaks if an event ending in another month does not show both months. */
  @Test
  fun eventEndingInAnotherMonthShowsBothMonths() {
    val event =
        upcomingEvent.copy(
            startDate = getDate(2026, 10, 31, hour = 20),
            endDate = getDate(2026, 11, 1, hour = 4),
        )
    setContent(withRepository = EventsRepositoryImpl(listOf(event)))
    composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.UPCOMING_CHIP).performClick()

    onEventItem(event, hasText("Sat 31 Oct to Sun 1 Nov · Satellite", substring = false))
  }

  /** Breaks if an event ending in another year does not show both years. */
  @Test
  fun eventEndingInAnotherYearShowsBothYears() {
    val event =
        upcomingEvent.copy(
            startDate = getDate(2026, 12, 31, hour = 20),
            endDate = getDate(2027, 1, 2, hour = 4),
        )
    setContent(withRepository = EventsRepositoryImpl(listOf(event)))
    composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.UPCOMING_CHIP).performClick()

    onEventItem(event, hasText("Thu 31 Dec 2026 to Sat 2 Jan 2027 · Satellite", substring = false))
  }

  /** Breaks if switching the filter keeps the previous scroll instead of starting at the top. */
  @Test
  fun switchingFilterStartsBackAtTheTopOfTheList() {
    val ongoingEvents = (1..30).map { i -> ongoingEvent.copy(eventId = "ongoing$i") }
    val upcomingEvents = (1..30).map { i -> upcomingEvent.copy(eventId = "upcoming$i") }
    setContent(withRepository = EventsRepositoryImpl(ongoingEvents + upcomingEvents))

    val lastOngoingTag = EventsOverviewScreenTestTags.getTestTagForEventItem(ongoingEvents.last())
    composeTestRule
        .onNodeWithTag(EventsOverviewScreenTestTags.EVENT_LIST)
        .performScrollToNode(hasTestTag(lastOngoingTag))
    composeTestRule.onNodeWithTag(lastOngoingTag).assertIsDisplayed()

    composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.UPCOMING_CHIP).performClick()

    composeTestRule
        .onNodeWithTag(EventsOverviewScreenTestTags.getTestTagForEventItem(upcomingEvents.first()))
        .assertIsDisplayed()
  }

  /** Breaks if the spinner is not shown until the events are fetched, or stays after. */
  @Test
  fun loadingIndicatorIsShownUntilEventsAreFetched() {
    val gate = CompletableDeferred<Unit>()
    setContent(withRepository = EventsRepositoryImpl(listOf(ongoingEvent), gate = gate))

    composeTestRule.onNodeWithTag(RefreshableListTestTags.LOADING).assertIsDisplayed()

    gate.complete(Unit)
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(RefreshableListTestTags.LOADING).assertDoesNotExist()
    onEventItem(ongoingEvent, hasText(ongoingEvent.title))
  }

  /**
   * Breaks if a failed first fetch does not show our sentence alone, without the text of the
   * exception, hides the + button, or Retry does not fetch and show the events.
   */
  @Test
  fun fetchFailureShowsTheErrorUntilARetrySucceeds() {
    val repository =
        EventsRepositoryImpl(listOf(ongoingEvent), error = RuntimeException("Network down"))
    setContent(withRepository = repository)

    composeTestRule
        .onNodeWithTag(RefreshableListTestTags.ERROR_MESSAGE)
        .assertIsDisplayed()
        .assertTextEquals("Failed to load events.")
    composeTestRule
        .onNodeWithTag(EventsOverviewScreenTestTags.EVENT_ACTIONS_BUTTON)
        .assertIsDisplayed()

    repository.error = null
    composeTestRule.onNodeWithTag(RefreshableListTestTags.RETRY).performClick()

    onEventItem(ongoingEvent, hasText(ongoingEvent.title))
    composeTestRule.onNodeWithTag(RefreshableListTestTags.ERROR_STATE).assertDoesNotExist()
    assertEquals(2, repository.fetches.get())
  }

  /** Breaks if pulling the empty state down does not fetch the events again. */
  @Test
  fun pullingTheEmptyStateDownFetchesTheEventsAgain() {
    val repository = EventsRepositoryImpl()
    setContent(withRepository = repository)
    composeTestRule.onNodeWithTag(EmptyStateTestTags.TITLE).assertIsDisplayed()

    runBlocking { repository.addEvent(ongoingEvent) }
    composeTestRule.onNodeWithTag(RefreshableListTestTags.PULL_TO_REFRESH).performTouchInput {
      swipeDown()
    }

    composeTestRule.waitUntil { repository.fetches.get() == 2 }
    onEventItem(ongoingEvent, hasText(ongoingEvent.title))
    composeTestRule.onNodeWithTag(EmptyStateTestTags.TITLE).assertDoesNotExist()
  }

  /**
   * Breaks if the events are not fetched again when the screen comes back to the front, or are
   * fetched while it is behind.
   */
  @Test
  fun eventsAreFetchedAgainWhenTheScreenIsResumed() {
    val repository = EventsRepositoryImpl(listOf(ongoingEvent))
    val lifecycleOwner = TestLifecycleOwner()
    composeTestRule.runOnUiThread { lifecycleOwner.registry.currentState = Lifecycle.State.RESUMED }
    setContent(withRepository = repository, lifecycleOwner = lifecycleOwner)
    onEventItem(ongoingEvent, hasText(ongoingEvent.title))
    assertEquals(1, repository.fetches.get())

    // Another screen comes to the front, where the user joins an event
    composeTestRule.runOnUiThread { lifecycleOwner.registry.currentState = Lifecycle.State.CREATED }
    runBlocking { repository.addEvent(upcomingEvent) }
    composeTestRule.waitForIdle()
    assertEquals(1, repository.fetches.get())

    composeTestRule.runOnUiThread { lifecycleOwner.registry.currentState = Lifecycle.State.RESUMED }

    composeTestRule
        .onNode(hasTestTag(EventsOverviewScreenTestTags.UPCOMING_CHIP).and(hasText("1")))
        .assertIsDisplayed()
    assertEquals(2, repository.fetches.get())
  }

  /** Breaks if tapping an event card does not give that event to onSelectEvent. */
  @Test
  fun clickingAnEventCallsOnSelectEvent() {
    var selected: Event? = null
    setContent(
        withRepository = EventsRepositoryImpl(listOf(ongoingEvent)),
        onSelectEvent = { selected = it },
    )

    composeTestRule
        .onNodeWithTag(EventsOverviewScreenTestTags.getTestTagForEventItem(ongoingEvent))
        .performClick()

    assertEquals(ongoingEvent, selected)
  }

  /**
   * Breaks if the + button does not turn into Close showing Join and Create, or a second tap does
   * not hide them.
   */
  @Test
  fun actionsButtonShowsThenHidesJoinAndCreateButtons() {
    setContent(withRepository = EventsRepositoryImpl(listOf(ongoingEvent)))
    val actionsButton =
        composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.EVENT_ACTIONS_BUTTON)

    actionsButton.assert(hasContentDescription("Join or create an event"))
    assertJoinAndCreateButtonsDoNotExist()

    actionsButton.performClick()

    actionsButton.assertIsDisplayed().assert(hasContentDescription("Close"))
    composeTestRule
        .onNodeWithTag(EventsOverviewScreenTestTags.JOIN_EVENT_BUTTON)
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(EventsOverviewScreenTestTags.CREATE_EVENT_BUTTON)
        .assertIsDisplayed()

    actionsButton.performClick()

    actionsButton.assert(hasContentDescription("Join or create an event"))
    assertJoinAndCreateButtonsDoNotExist()
  }

  /** Breaks if the back button does not hide Join and Create, or leaves the screen instead. */
  @Test
  fun backButtonHidesJoinAndCreateButtons() {
    setContent(withRepository = EventsRepositoryImpl(listOf(ongoingEvent)))
    composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.EVENT_ACTIONS_BUTTON).performClick()
    composeTestRule
        .onNodeWithTag(EventsOverviewScreenTestTags.JOIN_EVENT_BUTTON)
        .assertIsDisplayed()

    Espresso.pressBack()

    assertJoinAndCreateButtonsDoNotExist()
    // The back button only closed the menu: the screen is still there
    composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.TITLE).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(EventsOverviewScreenTestTags.EVENT_ACTIONS_BUTTON)
        .assert(hasContentDescription("Join or create an event"))
  }

  /**
   * Breaks if Join under the + button does not call only onJoinEvent, or the buttons stay shown.
   */
  @Test
  fun clickingJoinButtonCallsOnJoinEventAndHidesTheButtons() {
    var joins = 0
    var adds = 0
    setContent(
        withRepository = EventsRepositoryImpl(listOf(ongoingEvent)),
        onJoinEvent = { joins++ },
        onAddEvent = { adds++ },
    )

    composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.EVENT_ACTIONS_BUTTON).performClick()
    composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.JOIN_EVENT_BUTTON).performClick()

    assertEquals(1, joins)
    assertEquals(0, adds)
    assertJoinAndCreateButtonsDoNotExist()
  }

  /**
   * Breaks if Create under the + button does not call only onAddEvent, or the buttons stay shown.
   */
  @Test
  fun clickingCreateButtonCallsOnAddEventAndHidesTheButtons() {
    var joins = 0
    var adds = 0
    setContent(
        withRepository = EventsRepositoryImpl(listOf(ongoingEvent)),
        onJoinEvent = { joins++ },
        onAddEvent = { adds++ },
    )

    composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.EVENT_ACTIONS_BUTTON).performClick()
    composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.CREATE_EVENT_BUTTON).performClick()

    assertEquals(0, joins)
    assertEquals(1, adds)
    assertJoinAndCreateButtonsDoNotExist()
  }

  /** Breaks if Join of the empty state does not call only onJoinEvent. */
  @Test
  fun clickingJoinButtonOfTheEmptyStateCallsOnJoinEvent() {
    var joins = 0
    var adds = 0
    setContent(
        withRepository = EventsRepositoryImpl(),
        onJoinEvent = { joins++ },
        onAddEvent = { adds++ },
    )

    composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.JOIN_EVENT_BUTTON).performClick()

    assertEquals(1, joins)
    assertEquals(0, adds)
  }

  /** Breaks if Create of the empty state does not call only onAddEvent. */
  @Test
  fun clickingCreateButtonOfTheEmptyStateCallsOnAddEvent() {
    var joins = 0
    var adds = 0
    setContent(
        withRepository = EventsRepositoryImpl(),
        onJoinEvent = { joins++ },
        onAddEvent = { adds++ },
    )

    composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.CREATE_EVENT_BUTTON).performClick()

    assertEquals(0, joins)
    assertEquals(1, adds)
  }

  /** Breaks if an event that has an image URL is not listed on the overview with its title. */
  @Test
  fun eventItem_displaysImageWhenImageUrlIsPresent() {
    val eventWithImage =
        upcomingEvent.copy(imageUrl = "android.resource://com.android.festivar/drawable/app_logo")
    setContent(withRepository = EventsRepositoryImpl(listOf(eventWithImage)))

    composeTestRule.onNodeWithText("Soirée Jazz").assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(EventsOverviewScreenTestTags.getTestTagForEventItem(eventWithImage))
        .assertIsDisplayed()
  }

  /**
   * Breaks if the "+" button, or its description, still offers to create an event to an anonymous
   * account.
   */
  @Test
  fun actionsButtonOfAnAnonymousAccountShowsOnlyTheJoinButton() {
    setContent(EventsOverviewUIState(ongoingEvents = listOf(ongoingEvent), canCreateEvent = false))
    val actionsButton =
        composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.EVENT_ACTIONS_BUTTON)

    actionsButton.assert(hasContentDescription("Join an event"))
    actionsButton.performClick()

    composeTestRule
        .onNodeWithTag(EventsOverviewScreenTestTags.JOIN_EVENT_BUTTON)
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(EventsOverviewScreenTestTags.CREATE_EVENT_BUTTON)
        .assertDoesNotExist()
  }

  /**
   * Breaks if the empty state, its button or its subtitle, still offers to create an event to an
   * anonymous account.
   */
  @Test
  fun emptyStateOfAnAnonymousAccountShowsOnlyTheJoinButton() {
    setContent(EventsOverviewUIState(canCreateEvent = false))

    composeTestRule.onNodeWithText("Join an event.").assertIsDisplayed()
    composeTestRule.onNodeWithText("Join or create an event.").assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(EventsOverviewScreenTestTags.JOIN_EVENT_BUTTON)
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(EventsOverviewScreenTestTags.CREATE_EVENT_BUTTON)
        .assertDoesNotExist()
  }

  /** Breaks if an anonymous account without events gets no account-upgrade hint. */
  @Test
  fun anonymousAccountSeesUpgradeHintWithNoEvents() {
    setContent(EventsOverviewUIState(canCreateEvent = false))

    composeTestRule
        .onNodeWithTag(EventsOverviewScreenTestTags.CONNECT_ACCOUNT_HINT)
        .assertIsDisplayed()
  }

  /** Breaks if an anonymous account with events gets no account-upgrade hint. */
  @Test
  fun anonymousAccountSeesUpgradeHintWithEvents() {
    setContent(EventsOverviewUIState(ongoingEvents = listOf(ongoingEvent), canCreateEvent = false))

    composeTestRule
        .onNodeWithTag(EventsOverviewScreenTestTags.CONNECT_ACCOUNT_HINT)
        .assertIsDisplayed()
  }

  /** Breaks if an account user sees an unnecessary account-upgrade hint. */
  @Test
  fun accountUserDoesNotSeeUpgradeHint() {
    setContent(EventsOverviewUIState(ongoingEvents = listOf(ongoingEvent)))

    composeTestRule
        .onNodeWithTag(EventsOverviewScreenTestTags.CONNECT_ACCOUNT_HINT)
        .assertDoesNotExist()
  }

  /** Breaks if swiping down does not reload the events, or a failed reload drops them. */
  @Test
  fun aFailedSwipeReloadKeepsTheEvents() {
    val repository = EventsRepositoryImpl(listOf(ongoingEvent))
    setContent(withRepository = repository)

    composeTestRule.assertFailedReloadKeeps(
        contentTag = EventsOverviewScreenTestTags.getTestTagForEventItem(ongoingEvent),
        loads = { repository.fetches.get() },
        setFails = { repository.error = if (it) RuntimeException("Network down") else null },
    )
  }

  /**
   * Breaks if, offline, the empty state's Join can be tapped or has no message, Create is greyed
   * out, or Join stays disabled once back online.
   */
  @Test
  fun offlineTheEmptyStateJoinIsGreyedOutWithItsMessageUntilBackOnline() {
    var joins = 0
    var adds = 0
    val online = mutableStateOf(false)
    setContent(
        EventsOverviewUIState(),
        onJoinEvent = { joins++ },
        onAddEvent = { adds++ },
        online = online,
    )
    val join = composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.JOIN_EVENT_BUTTON)
    val create = composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.CREATE_EVENT_BUTTON)
    val message = OfflineTestTags.reason(OfflineReason.NEEDS_SERVER)

    join.assertIsNotEnabled().performClick()
    assertEquals(0, joins)
    composeTestRule.onAllNodesWithTag(message).assertCountEquals(1)
    composeTestRule.onNodeWithTag(message).assertIsDisplayed()
    create.assertIsEnabled().performClick()
    assertEquals(1, adds)

    online.value = true
    composeTestRule.onNodeWithTag(message).assertDoesNotExist()
    join.assertIsEnabled().performClick()
    assertEquals(1, joins)
  }

  /**
   * Breaks if, offline, the floating menu's Join can be tapped or is not reported as disabled,
   * Create or the round button are greyed out, or Join stays disabled once back online.
   */
  @Test
  fun offlineTheFloatingMenuJoinIsGreyedOutUntilBackOnline() {
    var joins = 0
    val online = mutableStateOf(false)
    setContent(
        EventsOverviewUIState(ongoingEvents = listOf(ongoingEvent)),
        onJoinEvent = { joins++ },
        online = online,
    )

    composeTestRule
        .onNodeWithTag(EventsOverviewScreenTestTags.EVENT_ACTIONS_BUTTON)
        .assertIsEnabled()
        .performClick()
    val join = composeTestRule.onNodeWithTag(EventsOverviewScreenTestTags.JOIN_EVENT_BUTTON)
    join.assertIsNotEnabled().performClick()
    assertEquals(0, joins)
    join.assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(OfflineTestTags.reason(OfflineReason.NEEDS_SERVER))
        .assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(EventsOverviewScreenTestTags.CREATE_EVENT_BUTTON)
        .assertIsEnabled()

    online.value = true
    join.assertIsEnabled().performClick()
    assertEquals(1, joins)
  }

  /**
   * Breaks if the overview does not fetch its events again when the connection comes back, or
   * fetches them when it drops or twice on opening.
   */
  @Test
  fun theEventsAreFetchedAgainWhenTheConnectionComesBack() {
    val repository = EventsRepositoryImpl(listOf(ongoingEvent))
    val online = mutableStateOf(true)
    setContent(withRepository = repository, online = online)
    onEventItem(ongoingEvent, hasText(ongoingEvent.title))
    assertEquals(1, repository.fetches.get())

    online.value = false
    composeTestRule.waitForIdle()
    assertEquals(1, repository.fetches.get())
    runBlocking { repository.addEvent(upcomingEvent) }

    online.value = true
    composeTestRule
        .onNode(hasTestTag(EventsOverviewScreenTestTags.UPCOMING_CHIP).and(hasText("1")))
        .assertIsDisplayed()
    assertEquals(2, repository.fetches.get())
  }
}
