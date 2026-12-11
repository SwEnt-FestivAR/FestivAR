package com.android.festivar.ui.event.details

// Co-authored-by: Copilot App
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>

import android.annotation.SuppressLint
import androidx.annotation.StringRes
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onChild
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.android.festivar.R
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.announcement.Announcement
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.model.task.Task
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepositoryLocal
import com.android.festivar.ui.components.map.MapCardTestTags
import com.android.festivar.ui.components.offline.LocalIsOnline
import com.android.festivar.ui.components.offline.OfflineReason
import com.android.festivar.ui.components.offline.OfflineTestTags
import com.android.festivar.ui.components.states.RefreshableListTestTags
import com.android.festivar.ui.components.states.assertFailedReloadKeeps
import io.mockk.mockk
import io.mockk.verify
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Like the ids the repository generates; its join code, 3F9A1C, is no task count. */
private const val EVENT_ID = "3f9a1c2e-7b4d-4e8a-9c15-d2a6b0f84e37"

@RunWith(AndroidJUnit4::class)
class EventDetailsScreenTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val eventStartDate: ZonedDateTime =
      ZonedDateTime.of(2026, 10, 16, 10, 0, 0, 0, ZoneId.of("Europe/Zurich"))
  private val eventEndDate: ZonedDateTime =
      ZonedDateTime.of(2026, 10, 18, 18, 0, 0, 0, ZoneId.of("Europe/Zurich"))

  private val tasksListSize = 10

  private val eventSameMonth =
      Event(
          eventId = EVENT_ID,
          ownerId = "user",
          title = "Fête de l'Asso 2026",
          members = listOf(User(uid = "user", name = "Sami K.")),
          startDate = eventStartDate,
          endDate = eventEndDate,
          location = Location("Parc de Vidy, Lausanne", GeoPosition(46.5137, 6.6012)),
          tasks =
              List(
                  size = tasksListSize,
                  init = { index ->
                    Task(
                        taskId = index.toString(),
                        eventId = EVENT_ID,
                        title = "Task $index",
                        ownerId = "user",
                        completed = index % 2 == 0,
                    )
                  },
              ),
      )

  private val eventSameDay =
      eventSameMonth.copy(endDate = eventEndDate.withDayOfMonth(eventStartDate.dayOfMonth))
  private val eventDifferentMonth =
      eventSameMonth.copy(endDate = eventStartDate.plusMonths(1).withHour(18))
  private val eventDifferentYear =
      eventSameMonth.copy(endDate = eventStartDate.plusYears(1).withHour(18))
  private val eventNoTasks = eventSameMonth.copy(tasks = emptyList())

  /** Breaks if the screen does not show the event's information, open tasks and controls. */
  @Test
  fun displaysEventDataAndTaggedElements() {
    val event = eventSameMonth

    setContent(event)

    listOf(
            EventDetailsScreenTestTags.BACK_BUTTON,
            EventDetailsScreenTestTags.EVENT_NAME,
            EventDetailsScreenTestTags.OPEN_TASKS_STAT,
            EventDetailsScreenTestTags.STATUS_CHIP,
            EventDetailsScreenTestTags.SUBTITLE,
            EventDetailsScreenTestTags.SEE_TASKS_BUTTON,
        )
        .forEach { tag -> composeTestRule.onNodeWithTag(tag).assertIsDisplayed() }

    composeTestRule.onNodeWithText(event.title).assertIsDisplayed()
    composeTestRule.onNodeWithText("${tasksListSize / 2}").assertIsDisplayed()
    composeTestRule.onNodeWithText("of $tasksListSize").assertIsDisplayed()
    composeTestRule.onNodeWithText("tasks still open").assertIsDisplayed()
  }

  /** Breaks if the map card is missing from the screen, or is not clickable. */
  @Test
  fun mapCardIsDisplayedAndClickable() {
    setContent(eventSameMonth)

    composeTestRule.onNodeWithTag(MapCardTestTags.CARD).performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag(MapCardTestTags.CARD).assertHasClickAction()
  }

  /** Breaks if tapping the map card does not call the map callback, once. */
  @Test
  fun tappingTheMapCardCallsOnMapClickedOnce() {
    var mapClicks = 0
    setContent(eventSameMonth, onMapClicked = { mapClicks++ })

    // The icon is merged into the clickable card, so only the unmerged tree has it as a node.
    composeTestRule
        .onNodeWithTag(MapCardTestTags.OPEN_MAP, useUnmergedTree = true)
        .performScrollTo()
    composeTestRule.onNodeWithTag(MapCardTestTags.OPEN_MAP, useUnmergedTree = true).performClick()

    assertEquals(1, mapClicks)
  }

  /** Breaks if a member without any right does not see the map card. */
  @Test
  fun mapCardShowsToAMemberWithoutRights() {
    val event =
        Event(
            eventId = EVENT_ID,
            ownerId = "owner",
            title = "Fête de l'Asso 2026",
            members =
                listOf(User(uid = "owner", name = "Olivia"), User(uid = "user", name = "Sami")),
            startDate = eventStartDate,
            endDate = eventEndDate,
            location = eventSameMonth.location,
        )

    setContent(event, currentUserId = "user")

    composeTestRule.onNodeWithTag(MapCardTestTags.CARD).performScrollTo().assertIsDisplayed()
  }

  /** Breaks if a member without any right cannot open the full map from the map card. */
  @Test
  fun aMemberWithoutRightsCanOpenTheFullMap() {
    var mapClicks = 0
    val event =
        Event(
            eventId = EVENT_ID,
            ownerId = "owner",
            title = "Fête de l'Asso 2026",
            members = listOf(User(uid = "owner"), User(uid = "user")),
            startDate = eventStartDate,
            endDate = eventEndDate,
            location = eventSameMonth.location,
        )
    setContent(event, currentUserId = "user", onMapClicked = { mapClicks++ })

    // The icon is merged into the clickable card, so only the unmerged tree has it as a node.
    composeTestRule
        .onNodeWithTag(MapCardTestTags.OPEN_MAP, useUnmergedTree = true)
        .performScrollTo()
    composeTestRule.onNodeWithTag(MapCardTestTags.OPEN_MAP, useUnmergedTree = true).performClick()

    assertEquals(1, mapClicks)
  }

  /** Breaks if an event without a position still shows a map card. */
  @Test
  fun mapCardIsAbsentWithoutALocation() {
    setContent(eventSameMonth.copy(location = null))

    composeTestRule.onNodeWithTag(MapCardTestTags.CARD).assertDoesNotExist()
    // The icon is merged into the clickable card, so only the unmerged tree has it as a node.
    composeTestRule
        .onNodeWithTag(MapCardTestTags.OPEN_MAP, useUnmergedTree = true)
        .assertDoesNotExist()
  }

  /** Breaks if the dates and the place are not on one line under the title. */
  @Test
  fun subtitleShowsDatesAndPlace() {
    setContent(eventSameMonth)

    composeTestRule
        .onNodeWithTag(EventDetailsScreenTestTags.SUBTITLE)
        .assertTextEquals("Fri 16 Oct, 10:00 to Sun 18 Oct, 18:00 · Parc de Vidy, Lausanne")
  }

  /**
   * Breaks if a long place is cut short instead of wrapping, since this is the only place it shows.
   */
  @Test
  fun subtitleShowsTheWholeLongPlace() {
    val place =
        "Main entrance, north-western courtyard beside the temporary festival information tent"
    setContent(eventSameMonth.copy(location = Location(place, GeoPosition(46.5191, 6.5668))))

    composeTestRule
        .onNodeWithTag(EventDetailsScreenTestTags.SUBTITLE)
        .assertTextEquals("Fri 16 Oct, 10:00 to Sun 18 Oct, 18:00 · $place")

    val layouts = mutableListOf<TextLayoutResult>()
    composeTestRule
        .onNodeWithTag(EventDetailsScreenTestTags.SUBTITLE)
        .fetchSemanticsNode()
        .config[SemanticsActions.GetTextLayoutResult]
        .action
        ?.invoke(layouts)

    assertTrue(layouts.single().lineCount > 1)
    assertTrue((0 until layouts.single().lineCount).none { layouts.single().isLineEllipsized(it) })
  }

  /** Breaks if an event without a place shows a dangling separator or a placeholder. */
  @Test
  fun subtitleShowsOnlyDatesWithoutPlace() {
    setContent(eventSameMonth.copy(location = null))

    composeTestRule
        .onNodeWithTag(EventDetailsScreenTestTags.SUBTITLE)
        .assertTextEquals("Fri 16 Oct, 10:00 to Sun 18 Oct, 18:00")
  }

  /** Breaks if the description is not shown as plain text under the subtitle. */
  @Test
  fun descriptionShowsUnderSubtitle() {
    setContent(eventSameMonth.copy(description = "Bring a jacket."))

    composeTestRule
        .onNodeWithTag(EventDetailsScreenTestTags.DESCRIPTION)
        .assertTextEquals("Bring a jacket.")
    val subtitleBottom =
        composeTestRule
            .onNodeWithTag(EventDetailsScreenTestTags.SUBTITLE)
            .getUnclippedBoundsInRoot()
            .bottom
    val descriptionTop =
        composeTestRule
            .onNodeWithTag(EventDetailsScreenTestTags.DESCRIPTION)
            .getUnclippedBoundsInRoot()
            .top
    val statTop =
        composeTestRule
            .onNodeWithTag(EventDetailsScreenTestTags.OPEN_TASKS_STAT)
            .getUnclippedBoundsInRoot()
            .top
    assertTrue(descriptionTop >= subtitleBottom)
    assertTrue(descriptionTop < statTop)
  }

  /** Breaks if an event without a description still shows an empty description block. */
  @Test
  fun descriptionIsAbsentWhenBlank() {
    setContent(eventSameMonth.copy(description = "  "))

    composeTestRule.onAllNodesWithTag(EventDetailsScreenTestTags.DESCRIPTION).assertCountEquals(0)
  }

  /** Breaks if a long description is cut off instead of reachable by scrolling. */
  @Test
  fun longDescriptionIsFullyReadableByScrolling() {
    val text = (1..80).joinToString(" ") { "Line$it of the long description." }
    setContent(eventSameMonth.copy(description = text))

    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.DESCRIPTION).assertTextEquals(text)
    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.JOIN_CODE_ROW).performScrollTo()
    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.JOIN_CODE_ROW).assertIsDisplayed()
  }

  /** Breaks if an open event does not show the Open chip. */
  @Test
  fun statusChipShowsOpenForOpenEvent() {
    setContent(eventSameMonth)
    composeTestRule
        .onNodeWithTag(EventDetailsScreenTestTags.STATUS_CHIP)
        .onChild()
        .assertTextEquals("Open")
  }

  /** Breaks if a closed event does not show the Closed chip. */
  @Test
  fun statusChipShowsClosedForClosedEvent() {
    setContent(eventSameMonth.copy(closed = true))
    composeTestRule
        .onNodeWithTag(EventDetailsScreenTestTags.STATUS_CHIP)
        .onChild()
        .assertTextEquals("Closed")
  }

  /** Breaks if an event ending on its start day does not show its start and end times. */
  @Test
  fun displaysSameDayEventDate() {
    setContent(eventSameDay)
    composeTestRule
        .onNodeWithTag(EventDetailsScreenTestTags.SUBTITLE)
        .assertTextEquals("Fri 16 Oct, 10:00 to 18:00 · Parc de Vidy, Lausanne")
  }

  /** Breaks if an event over two months omits its start or end times. */
  @Test
  fun displaysDifferentMonthEventDate() {
    setContent(eventDifferentMonth)
    composeTestRule
        .onNodeWithTag(EventDetailsScreenTestTags.SUBTITLE)
        .assertTextEquals("Fri 16 Oct, 10:00 to Mon 16 Nov, 18:00 · Parc de Vidy, Lausanne")
  }

  /** Breaks if an event over two years omits its start or end times. */
  @Test
  fun displaysDifferentYearEventDate() {
    setContent(eventDifferentYear)
    composeTestRule
        .onNodeWithTag(EventDetailsScreenTestTags.SUBTITLE)
        .assertTextEquals(
            "Fri 16 Oct 2026, 10:00 to Sat 16 Oct 2027, 18:00 · Parc de Vidy, Lausanne"
        )
  }

  /** Breaks if an event without tasks does not show zero of zero open tasks. */
  @Test
  fun displaysNoTasksEventStatistics() {
    setContent(eventNoTasks)
    composeTestRule.onNodeWithText("0").assertIsDisplayed()
    composeTestRule.onNodeWithText("of 0").assertIsDisplayed()
  }

  /**
   * Breaks if a failed fetch does not show the error, or leaves the event or its actions visible.
   */
  @Test
  fun displaysErrorWhenEventCannotBeFetched() {
    setContentFailingToFetch()

    composeTestRule.onNodeWithTag(RefreshableListTestTags.ERROR_MESSAGE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.ANNOUNCEMENTS_ROW).assertDoesNotExist()
    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.BACK_BUTTON).assertIsDisplayed()
    assertTrue(
        composeTestRule
            .onAllNodesWithTag(EventDetailsScreenTestTags.EVENT_NAME)
            .fetchSemanticsNodes()
            .isEmpty()
    )
    assertTrue(
        composeTestRule
            .onAllNodesWithTag(EventDetailsScreenTestTags.SEE_TASKS_BUTTON)
            .fetchSemanticsNodes()
            .isEmpty()
    )
  }

  /** Breaks if swiping down does not reload, or a failed reload hides the event or the retry. */
  @Test
  fun swipingDownReloadsAndAFailureKeepsTheEventWithARetry() {
    val stored = EventsRepositoryLocal(listOf(eventSameMonth))
    var loads = 0
    var fails = false
    val repository =
        object : EventsRepository by stored {
          override suspend fun getEvent(eventId: String): Event {
            loads++
            check(!fails) { "fetch failed" }
            return stored.getEvent(eventId)
          }
        }
    setContent(eventSameMonth, dataRepository = dataRepositoryWith(repository))
    composeTestRule.assertFailedReloadKeeps(
        contentTag = EventDetailsScreenTestTags.EVENT_NAME,
        loads = { loads },
        setFails = { fails = it },
    )
  }

  /** Breaks if See tasks does not call its callback exactly once. */
  @Test
  fun clickingSeeTasksButtonCallsOnTasksButtonClicked() {
    val onTasksButtonClicked = mockk<() -> Unit>(relaxed = true)
    val event = eventSameMonth

    setContent(event, onTasksButtonClicked = onTasksButtonClicked)

    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.SEE_TASKS_BUTTON).performClick()

    verify(exactly = 1) { onTasksButtonClicked() }
  }

  /**
   * Breaks if the announcements row shows anything but its label, such as the title of an
   * announcement, since Figma shows the label alone.
   */
  @Test
  fun announcementsRowShowsOnlyItsLabel() {
    val announcement =
        Announcement(
            announcementId = "a1",
            title = "Stage B is closed",
            authorId = "user",
            updatedAt = eventStartDate,
        )

    setContent(eventSameMonth.copy(announcements = listOf(announcement)))

    composeTestRule
        .onNodeWithTag(EventDetailsScreenTestTags.ANNOUNCEMENTS_ROW)
        .assertIsDisplayed()
        .assertTextEquals("Announcements")
    composeTestRule.onNodeWithText(announcement.title).assertDoesNotExist()
  }

  /** Breaks if the event details lose the way into AR, or label it as something else. */
  @Test
  fun theArRowIsShownUnderTheAnnouncements() {
    setContent(eventSameMonth)

    composeTestRule
        .onNodeWithTag(EventDetailsScreenTestTags.AR_ROW)
        .performScrollTo()
        .assertIsDisplayed()
        .assertTextEquals("AR view")
  }

  /**
   * Breaks if the AR row calls nothing, calls twice, or does not pass the title of the event, which
   * the AR view shows at its top.
   */
  @Test
  fun clickingTheArRowCallsOnArClickedWithTheTitleOfTheEvent() {
    val titles = mutableListOf<String>()

    setContent(eventSameMonth, onArClicked = { titles += it })

    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.AR_ROW).performClick()

    assertEquals(listOf(eventSameMonth.title), titles)
  }

  /** Breaks if clicking the announcements row does not invoke the callback exactly once. */
  @Test
  fun clickingAnnouncementsRowCallsOnAnnouncementsClicked() {
    val onAnnouncementsClicked = mockk<() -> Unit>(relaxed = true)

    setContent(eventSameMonth, onAnnouncementsClicked = onAnnouncementsClicked)

    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.ANNOUNCEMENTS_ROW).performClick()

    verify(exactly = 1) { onAnnouncementsClicked() }
  }

  /** Breaks if the chats row is hidden from a staff member or its click does not call back once. */
  @Test
  fun staffSeesTheChatsRowAndClickingItCallsOnChatsClicked() {
    val staff = User(uid = "staff", name = "Stan S.")
    val event = eventSameMonth.addMember(staff).setRole("user", staff.uid, Role.STAFF)
    var clicks = 0
    setContent(event, staff.uid, onChatsClicked = { clicks++ })

    composeTestRule
        .onNodeWithTag(EventDetailsScreenTestTags.CHATS_ROW)
        .performScrollTo()
        .assertIsDisplayed()
        .performClick()

    assertEquals(1, clicks)
  }

  /**
   * Breaks if the screen does not reload when it comes back to the front, or does not leave once
   * the reload finds that the current user was kicked meanwhile.
   */
  @Test
  fun aMemberKickedWhileAwayLeavesWhenTheScreenComesBack() {
    val member = User(uid = "member", name = "Mia M.")
    val repository = EventsRepositoryLocal(listOf(eventSameMonth.addMember(member)))
    val lifecycleOwner = TestLifecycleOwner()
    composeTestRule.runOnUiThread { lifecycleOwner.registry.currentState = Lifecycle.State.RESUMED }
    var kicks = 0
    setContent(
        eventSameMonth,
        member.uid,
        dataRepository = dataRepositoryWith(repository),
        onKicked = { kicks++ },
        lifecycleOwner = lifecycleOwner,
    )
    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.EVENT_NAME).assertIsDisplayed()
    assertEquals(0, kicks)

    // The member is kicked while another screen is in front, then comes back to the details
    composeTestRule.runOnUiThread { lifecycleOwner.registry.currentState = Lifecycle.State.CREATED }
    runBlocking { repository.editEvent(EVENT_ID, eventSameMonth) }
    composeTestRule.runOnUiThread { lifecycleOwner.registry.currentState = Lifecycle.State.RESUMED }

    composeTestRule.waitUntil { kicks > 0 }
    composeTestRule.waitForIdle()
    assertEquals(1, kicks)
  }

  /**
   * Breaks if the announcements row is not below the join code row and above the Members card, for
   * instance back above the join code.
   */
  @Test
  fun announcementsRowSitsBetweenTheJoinCodeAndTheMembers() {
    setContent(eventSameMonth)

    val joinCode = composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.JOIN_CODE_ROW)
    val announcements = composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.ANNOUNCEMENTS_ROW)
    val members = composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.MEMBERS_CARD)
    val joinCodeBottom = joinCode.getUnclippedBoundsInRoot().bottom
    val announcementsBounds = announcements.getUnclippedBoundsInRoot()
    val membersTop = members.getUnclippedBoundsInRoot().top

    assertTrue(announcementsBounds.top >= joinCodeBottom)
    assertTrue(announcementsBounds.bottom <= membersTop)
  }

  /** Breaks if Back does not call onBack exactly once. */
  @Test
  fun clickingBackButtonCallsOnBack() {
    val onBack = mockk<() -> Unit>(relaxed = true)
    val event = eventSameMonth

    setContent(event, onBack = onBack)

    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.BACK_BUTTON).performClick()

    verify(exactly = 1) { onBack() }
  }

  private fun dataRepositoryWith(
      eventsRepository: EventsRepository,
      users: List<User> = emptyList(),
  ) =
      DataRepositoryLocal(
          authRepository = FakeAuthRepository(),
          eventsRepository = eventsRepository,
          usersRepository = UsersRepositoryLocal(users),
      )

  /**
   * Breaks if the code is not the first six letters or digits of the id, uppercased, with the
   * dashes of the id skipped, or if its label is missing.
   */
  @Test
  fun displaysJoinCodeWithItsLabel() {
    setContent(eventSameMonth.copy(eventId = "vidy-26-abc"))

    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.JOIN_CODE_ROW).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(EventDetailsScreenTestTags.JOIN_CODE_VALUE, useUnmergedTree = true)
        .assertIsDisplayed()
        .assertTextEquals("VIDY26")
    composeTestRule.onNodeWithText(joinCodeLabel(), useUnmergedTree = true).assertIsDisplayed()
  }

  /** Breaks if the label and the code sit on different lines. */
  @Test
  fun joinCodeSitsOnOneLineWithItsLabel() {
    setContent(eventSameMonth)

    val label =
        composeTestRule
            .onNodeWithText(joinCodeLabel(), useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
    val code =
        composeTestRule
            .onNodeWithTag(EventDetailsScreenTestTags.JOIN_CODE_VALUE, useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
    assertTrue(label.top < code.bottom && code.top < label.bottom)
    assertTrue(label.right <= code.left)
  }

  /** Breaks if the join code row, or anything in it other than the share button, can be clicked. */
  @Test
  fun joinCodeRowOnlyClickIsTheShareButton() {
    setContent(eventSameMonth)

    composeTestRule
        .onNodeWithTag(EventDetailsScreenTestTags.JOIN_CODE_ROW)
        .assertIsDisplayed()
        .assertHasNoClickAction()
    composeTestRule
        .onAllNodes(
            hasClickAction() and
                hasAnyAncestor(hasTestTag(EventDetailsScreenTestTags.JOIN_CODE_ROW)),
            useUnmergedTree = true,
        )
        .assertCountEquals(1)
    composeTestRule
        .onNodeWithTag(EventDetailsScreenTestTags.JOIN_CODE_SHARE_BUTTON, useUnmergedTree = true)
        .assert(hasClickAction())
  }

  /** Breaks if the organizer does not see the share button of the join code. */
  @Test
  fun organizerSeesTheShareButton() {
    setContent(eventSameMonth)

    composeTestRule
        .onNodeWithTag(EventDetailsScreenTestTags.JOIN_CODE_SHARE_BUTTON, useUnmergedTree = true)
        .performScrollTo()
        .assertIsDisplayed()
  }

  /** Breaks if a volunteer (a visitor) does not see the share button of the join code. */
  @Test
  fun volunteerSeesTheShareButton() {
    val volunteer = User(uid = "volunteer", name = "Vera V.")
    setContent(eventSameMonth.addMember(volunteer), volunteer.uid)

    composeTestRule
        .onNodeWithTag(EventDetailsScreenTestTags.JOIN_CODE_SHARE_BUTTON, useUnmergedTree = true)
        .performScrollTo()
        .assertIsDisplayed()
  }

  /** Breaks if a screen reader cannot say what the share button of the join code does. */
  @Test
  fun shareButtonHasAContentDescription() {
    setContent(eventSameMonth)

    composeTestRule
        .onNodeWithTag(EventDetailsScreenTestTags.JOIN_CODE_SHARE_BUTTON)
        .assertContentDescriptionEquals(string(R.string.event_details_share_join_code))
  }

  /** Breaks if a screen reader no longer reads the join code row as its label then its code. */
  @Test
  fun joinCodeRowIsReadAsOneItem() {
    setContent(eventSameMonth)

    composeTestRule
        .onNodeWithTag(EventDetailsScreenTestTags.JOIN_CODE_ROW)
        .assertTextEquals(joinCodeLabel(), "3F9A1C")
  }

  /** Breaks if the organizer cannot open the menu with Edit event and Delete event. */
  @Test
  fun ownerSeesMenuWithEditAndDelete() {
    setContent(eventSameMonth)

    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.MORE_ACTIONS_BUTTON).performClick()

    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.EDIT_MENU_ITEM).assertIsDisplayed()
    composeTestRule.onNodeWithText(string(R.string.event_details_edit_event)).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(EventDetailsScreenTestTags.DELETE_MENU_ITEM)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.event_details_delete_event))
  }

  /**
   * Breaks if confirming does not delete the event and then leave, or if the menu stays usable
   * while the deletion runs.
   */
  @Test
  fun confirmingDeletionDeletesTheEventThenLeaves() {
    val gate = CompletableDeferred<Unit>()
    val deleted = mutableListOf<String>()
    var leaves = 0
    setContent(
        eventSameMonth,
        dataRepository =
            deletingWith {
              deleted += it
              gate.await()
            },
        onEventDeleted = { leaves++ },
    )

    openDeleteDialog()
    composeTestRule.onNodeWithText("Delete Fête de l'Asso 2026?").assertIsDisplayed()
    composeTestRule
        .onNodeWithText(string(R.string.event_details_delete_confirmation_message))
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.DELETE_CONFIRM_BUTTON).performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.DELETE_DIALOG).assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(EventDetailsScreenTestTags.MORE_ACTIONS_BUTTON)
        .assertDoesNotExist()
    assertEquals(listOf(EVENT_ID), deleted)
    assertEquals(0, leaves)

    gate.complete(Unit)
    composeTestRule.waitUntil(timeoutMillis = 5_000) { leaves == 1 }
  }

  /** Breaks if Keep it deletes the event or leaves the dialog open. */
  @Test
  fun keepItClosesTheDialogAndDeletesNothing() {
    val deleted = mutableListOf<String>()
    var leaves = 0
    setContent(
        eventSameMonth,
        dataRepository = deletingWith { deleted += it },
        onEventDeleted = { leaves++ },
    )

    openDeleteDialog()
    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.DELETE_DISMISS_BUTTON).performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.DELETE_DIALOG).assertDoesNotExist()
    assertTrue(deleted.isEmpty())
    assertEquals(0, leaves)
  }

  /** Breaks if a failed deletion shows no error, hides the event or leaves the screen. */
  @Test
  fun failedDeletionShowsAnErrorAndKeepsTheEvent() {
    var leaves = 0
    setContent(
        eventSameMonth,
        dataRepository = deletingWith { throw IllegalStateException("delete failed") },
        onEventDeleted = { leaves++ },
    )

    openDeleteDialog()
    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.DELETE_CONFIRM_BUTTON).performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.ACTION_ERROR).assertIsDisplayed()
    composeTestRule.onNodeWithText(string(R.string.event_details_delete_error)).assertIsDisplayed()
    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.EVENT_NAME).assertIsDisplayed()
    assertEquals(0, leaves)
  }

  /**
   * Breaks if a member who can edit the event without owning it is offered Delete event, or is not
   * offered Leave event in its place.
   */
  @Test
  fun staffManagerSeesMenuWithoutDelete() {
    val manager = User(uid = "manager", name = "Mona M.")
    val event = eventSameMonth.addMember(manager)
    setContent(event.copy(roles = event.roles + (manager.uid to Role.STAFF_MANAGER)), manager.uid)

    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.MORE_ACTIONS_BUTTON).performClick()

    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.EDIT_MENU_ITEM).assertIsDisplayed()
    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.DELETE_MENU_ITEM).assertDoesNotExist()
    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.LEAVE_MENU_ITEM).assertIsDisplayed()
  }

  /** Breaks if a volunteer (a visitor) gets the chats row. */
  @Test
  fun volunteerSeesNoChats() {
    val volunteer = User(uid = "volunteer", name = "Vera V.")
    setContent(eventSameMonth.addMember(volunteer), volunteer.uid)

    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.CHATS_ROW).assertDoesNotExist()
  }

  /** Breaks if a visitor is offered the "AR view" row, which their role does not allow. */
  @Test
  fun aVisitorHasNoArRow() {
    val visitor = User(uid = "visitor", name = "Vera V.")
    val event = eventSameMonth.addMember(visitor)
    setContent(event.copy(roles = event.roles + (visitor.uid to Role.VISITOR)), visitor.uid)

    composeTestRule
        .onNodeWithTag(EventDetailsScreenTestTags.ANNOUNCEMENTS_ROW)
        .performScrollTo()
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.AR_ROW).assertDoesNotExist()
  }

  /** Breaks if a staff member, the lowest role allowed to see AR, loses the "AR view" row. */
  @Test
  fun aStaffMemberHasTheArRow() {
    val staff = User(uid = "staff", name = "Sam S.")
    val event = eventSameMonth.addMember(staff)
    setContent(event.copy(roles = event.roles + (staff.uid to Role.STAFF)), staff.uid)

    composeTestRule
        .onNodeWithTag(EventDetailsScreenTestTags.AR_ROW)
        .performScrollTo()
        .assertIsDisplayed()
  }

  /** Breaks if the menu button shows while the event failed to load. */
  @Test
  fun noMenuWhenEventCannotBeFetched() {
    setContentFailingToFetch()

    composeTestRule
        .onNodeWithTag(EventDetailsScreenTestTags.MORE_ACTIONS_BUTTON)
        .assertDoesNotExist()
  }

  /**
   * Breaks if an event that cannot be found does not make the screen leave, or makes it leave
   * twice.
   */
  @Test
  fun anEventThatCannotBeFoundLeavesThroughOnEventGone() {
    var gone = 0
    setContent(
        eventSameMonth,
        dataRepository = dataRepositoryWith(EventsRepositoryLocal()),
        onEventGone = { gone++ },
    )

    composeTestRule.waitUntil { gone > 0 }
    composeTestRule.waitForIdle()
    assertEquals(1, gone)
  }

  /**
   * Breaks if a member without the edit right has no way to leave, leaving skips the confirmation,
   * or Stay leaves anyway.
   */
  @Test
  fun aMemberWhoCannotDeleteIsAskedBeforeLeavingFromTheMenu() {
    val visitor = User(uid = "visitor", name = "Vera V.", joinedEvents = listOf(EVENT_ID))
    val event = eventSameMonth.addMember(visitor)
    var left = 0
    setContent(
        event,
        visitor.uid,
        dataRepository = dataRepositoryWith(EventsRepositoryLocal(listOf(event)), listOf(visitor)),
        onEventLeft = { left++ },
    )

    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.MORE_ACTIONS_BUTTON).performClick()
    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.EDIT_MENU_ITEM).assertDoesNotExist()
    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.DELETE_MENU_ITEM).assertDoesNotExist()
    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.LEAVE_MENU_ITEM).performClick()
    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.LEAVE_DIALOG).assertIsDisplayed()
    composeTestRule.onNodeWithText("Leave Fête de l'Asso 2026?").assertIsDisplayed()

    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.LEAVE_DISMISS_BUTTON).performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.LEAVE_DIALOG).assertDoesNotExist()
    assertEquals(0, left)
  }

  /** Breaks if Edit event does not call the edit callback and close the menu. */
  @Test
  fun editMenuItemCallsOnEditAndClosesMenu() {
    var edits = 0
    setContent(eventSameMonth, onEditClicked = { edits++ })

    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.MORE_ACTIONS_BUTTON).performClick()
    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.EDIT_MENU_ITEM).performClick()

    assertEquals(1, edits)
    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.EDIT_MENU_ITEM).assertDoesNotExist()
  }

  private fun openDeleteDialog() {
    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.MORE_ACTIONS_BUTTON).performClick()
    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.DELETE_MENU_ITEM).performClick()
    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.DELETE_DIALOG).assertIsDisplayed()
  }

  /** A repository holding [eventSameMonth] that runs [onDelete] instead of deleting the event. */
  private fun deletingWith(onDelete: suspend (String) -> Unit): DataRepository {
    val base = dataRepositoryWith(EventsRepositoryLocal(listOf(eventSameMonth)))
    return object : DataRepository by base {
      override suspend fun deleteEvent(eventId: String) = onDelete(eventId)
    }
  }

  /** The label of the join code row, in capitals as the screen shows it. */
  private fun joinCodeLabel(): String = string(R.string.event_details_join_code).uppercase()

  private fun string(@StringRes id: Int): String =
      InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

  @SuppressLint("ViewModelConstructorInComposable")
  private fun setContentFailingToFetch() {
    composeTestRule.setContent {
      EventDetailsScreen(
          viewModel =
              EventDetailsViewModel(
                  dataRepositoryWith(
                      object : EventsRepository by EventsRepositoryLocal() {
                        override suspend fun getEvent(eventId: String): Event {
                          throw IllegalStateException("fetch failed")
                        }
                      }
                  ),
                  eventId = "missing",
                  currentUserId = "user",
              ),
          onTasksButtonClicked = {},
          onAnnouncementsClicked = {},
          onChatsClicked = {},
          onEditClicked = {},
          onBack = {},
      )
    }
    composeTestRule.waitForIdle()
  }

  /**
   * Breaks if, offline, the AR view row can be tapped, the Announcements or Chats rows are greyed
   * out, or the AR row stays disabled once back online.
   */
  @Test
  fun offlineTheArRowIsGreyedOutAndComesBackOnline() {
    val titles = mutableListOf<String>()
    var announcements = 0
    val online = mutableStateOf(false)
    setContent(
        eventSameMonth,
        onArClicked = { titles += it },
        onAnnouncementsClicked = { announcements++ },
        online = online,
    )
    val ar = composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.AR_ROW)

    ar.performScrollTo().assertIsNotEnabled().performClick()
    assertEquals(emptyList<String>(), titles)
    composeTestRule
        .onNodeWithTag(EventDetailsScreenTestTags.ANNOUNCEMENTS_ROW)
        .performScrollTo()
        .assertIsEnabled()
        .performClick()
    assertEquals(1, announcements)
    composeTestRule
        .onNodeWithTag(EventDetailsScreenTestTags.CHATS_ROW)
        .performScrollTo()
        .assertIsEnabled()
    composeTestRule
        .onNodeWithTag(OfflineTestTags.reason(OfflineReason.NEEDS_SERVER))
        .assertDoesNotExist()

    online.value = true
    ar.performScrollTo().assertIsEnabled().performClick()
    assertEquals(listOf(eventSameMonth.title), titles)
  }

  private fun setContent(
      event: Event,
      currentUserId: String = event.ownerId,
      onTasksButtonClicked: () -> Unit = {},
      onAnnouncementsClicked: () -> Unit = {},
      onEditClicked: () -> Unit = {},
      onBack: () -> Unit = {},
      dataRepository: DataRepository = dataRepositoryWith(EventsRepositoryLocal(listOf(event))),
      onEventDeleted: () -> Unit = {},
      onChatsClicked: () -> Unit = {},
      onMapClicked: () -> Unit = {},
      onKicked: () -> Unit = {},
      onEventGone: () -> Unit = {},
      onEventLeft: () -> Unit = {},
      lifecycleOwner: LifecycleOwner? = null,
      onArClicked: (String) -> Unit = {},
      online: State<Boolean> = mutableStateOf(true),
  ) {
    // Built once, so that flipping [online] recomposes the screen without a new ViewModel.
    val viewModel = EventDetailsViewModel(dataRepository, event.eventId, currentUserId)
    composeTestRule.setContent {
      CompositionLocalProvider(
          LocalLifecycleOwner provides (lifecycleOwner ?: LocalLifecycleOwner.current),
          LocalIsOnline provides online.value,
      ) {
        EventDetailsScreen(
            viewModel = viewModel,
            onTasksButtonClicked = onTasksButtonClicked,
            onAnnouncementsClicked = onAnnouncementsClicked,
            onChatsClicked = onChatsClicked,
            onEditClicked = onEditClicked,
            onMapClicked = onMapClicked,
            onBack = onBack,
            onEventDeleted = onEventDeleted,
            onKicked = onKicked,
            onEventGone = onEventGone,
            onEventLeft = onEventLeft,
            onArClicked = onArClicked,
        )
      }
    }
    composeTestRule.waitForIdle()
  }

  /** A [LifecycleOwner] whose state the test moves itself, e.g. to send the screen to the back. */
  private class TestLifecycleOwner : LifecycleOwner {
    val registry = LifecycleRegistry.createUnsafe(this)
    override val lifecycle: Lifecycle
      get() = registry
  }
}
