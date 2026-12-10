// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.announcement.feed

import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.android.festivar.R
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.announcement.Announcement
import com.android.festivar.model.event.announcement.AnnouncementPriority
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.user.User
import com.android.festivar.ui.components.offline.LocalIsOnline
import com.android.festivar.ui.components.offline.OfflineReason
import com.android.festivar.ui.components.offline.OfflineTestTags
import com.android.festivar.ui.components.states.EmptyStateTestTags
import com.android.festivar.ui.components.states.RefreshableListTestTags
import com.android.festivar.ui.components.states.assertFailedReloadKeeps
import com.android.festivar.ui.theme.AppTheme
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private const val EVENT_ID = "e1"
private const val OWNER_ID = "u0"
private const val MEMBER_ID = "member"
private const val SCREEN = "screen"

class AnnouncementFeedScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val zone = ZoneId.of("Europe/Zurich")

  /** The day of the Figma, a Saturday. */
  private val today = LocalDate.of(2026, 10, 17)
  private val yesterday = today.minusDays(1)

  private fun at(date: LocalDate, hour: Int, minute: Int = 0): ZonedDateTime =
      date.atTime(hour, minute).atZone(zone)

  // The six announcements of the Figma frame 3329:8730. The Figma cuts off the text of the last
  // one, an info of yesterday morning, so its texts are made up.
  private val pinned =
      Announcement(
          announcementId = "pinned",
          title = "Gates and opening hours",
          authorId = "u0",
          content =
              "Main gate opens at 10:00, north gate at 12:00. Last entry is 23:00 on both days.",
          updatedAt = at(yesterday, 9),
          pinned = true,
      )
  private val urgent =
      Announcement(
          announcementId = "urgent",
          title = "Stage B is closed",
          authorId = "u0",
          content = "Strong wind on the hill. Send everyone to the north gate until 16:00.",
          priority = AnnouncementPriority.URGENT,
          updatedAt = at(today, 14, 2),
      )
  private val warning =
      Announcement(
          announcementId = "warning",
          title = "Headliner moved to 21:30",
          authorId = "u0",
          content = "The band's van is late. Doors stay at 19:00, the main set starts later.",
          priority = AnnouncementPriority.WARNING,
          updatedAt = at(today, 11, 30),
      )
  private val water =
      Announcement(
          announcementId = "water",
          title = "Free water at the info tent",
          authorId = "u0",
          content = "Refill points are open by the info tent and next to the food trucks all day.",
          updatedAt = at(today, 9, 15),
      )
  private val lostAndFound =
      Announcement(
          announcementId = "lost",
          title = "Lost and found",
          authorId = "u0",
          content =
              "A blue backpack was left at the entrance. Come to the info tent if it's yours.",
          updatedAt = at(yesterday, 16, 5),
      )
  private val shuttle =
      Announcement(
          announcementId = "shuttle",
          title = "Night shuttle to the station",
          authorId = "u0",
          content = "Shuttles leave the north gate every 20 minutes after midnight.",
          updatedAt = at(yesterday, 10),
      )

  /** The feed of the Figma, as the ViewModel sorts it. */
  private val figmaState =
      AnnouncementFeedUIState(
          pinnedAnnouncements = listOf(pinned),
          sections =
              listOf(
                  AnnouncementFeedSection(today, listOf(urgent, warning, water)),
                  AnnouncementFeedSection(yesterday, listOf(lostAndFound, shuttle)),
              ),
      )

  /** The two container colours the add button may have, read from the theme under test. */
  private class ColorSchemeSnapshot(val primary: Color, val greyedOut: Color)

  /** What the content reports back through its callbacks. */
  private class Callbacks {
    val filters = mutableListOf<AnnouncementFilter>()
    val selected = mutableListOf<Announcement>()
    var refreshes = 0
    var backs = 0
    var adds = 0
  }

  /**
   * Shows [AnnouncementFeedContent] with [uiState], relative to [today]. A [tall] content lays out
   * the whole Figma feed at once, to compare the positions of all its rows.
   */
  private fun setContent(
      uiState: AnnouncementFeedUIState,
      canAddAnnouncement: Boolean = true,
      tall: Boolean = false,
      online: State<Boolean> = mutableStateOf(true),
      onTheme: (ColorSchemeSnapshot) -> Unit = {},
  ): Callbacks {
    val callbacks = Callbacks()
    composeTestRule.setContent {
      CompositionLocalProvider(LocalIsOnline provides online.value) {
        AppTheme {
          val scheme = MaterialTheme.colorScheme
          onTheme(ColorSchemeSnapshot(scheme.primary, scheme.surfaceContainerHighest))
          Box(if (tall) Modifier.requiredHeight(1400.dp) else Modifier) {
            AnnouncementFeedContent(
                uiState = uiState,
                canAddAnnouncement = canAddAnnouncement,
                today = today,
                onSelectFilter = { callbacks.filters += it },
                onRefresh = { callbacks.refreshes++ },
                onBack = { callbacks.backs++ },
                onAddAnnouncement = { callbacks.adds++ },
                onSelectAnnouncement = { callbacks.selected += it },
            )
          }
        }
      }
    }
    return callbacks
  }

  /** The texts of the row of [announcement], in reading order. */
  private fun rowTexts(announcement: Announcement): List<String> =
      composeTestRule
          .onNodeWithTag(AnnouncementFeedScreenTestTags.announcementRow(announcement))
          .fetchSemanticsNode()
          .config[SemanticsProperties.Text]
          .map { it.text }

  private fun top(tag: String): Float =
      composeTestRule.onNodeWithTag(tag).getUnclippedBoundsInRoot().top.value

  /**
   * Breaks if a chip is missing, out of reading order (All first, then by priority, on one line or
   * wrapped onto two depending on the screen's width), shows a wrong count, is not the one marked
   * selected, or reports another filter than its own when tapped.
   */
  @Test
  fun chipsShowEachFilterAllFirstAndReportTheTappedOne() {
    val callbacks = setContent(figmaState)

    val expected =
        listOf(
            AnnouncementFilter.ALL to ("All" to "6"),
            AnnouncementFilter.URGENT to ("Urgent" to "1"),
            AnnouncementFilter.WARNING to ("Warning" to "1"),
            AnnouncementFilter.INFO to ("Info" to "4"),
        )
    val bounds = expected.map { (filter, labelAndCount) ->
      val (label, count) = labelAndCount
      val tag = AnnouncementFeedScreenTestTags.filterChip(filter)
      composeTestRule
          .onNode(hasTestTag(tag).and(hasText(label)).and(hasText(count)))
          .assertIsDisplayed()
      composeTestRule.onNodeWithTag(tag).getUnclippedBoundsInRoot()
    }
    assertEquals(bounds.sortedWith(compareBy({ it.top }, { it.left })), bounds)
    expected.forEach { (filter, _) ->
      val chip = composeTestRule.onNodeWithTag(AnnouncementFeedScreenTestTags.filterChip(filter))
      if (filter == AnnouncementFilter.ALL) chip.assertIsSelected() else chip.assertIsNotSelected()
      chip.performClick()
    }
    assertEquals(expected.map { it.first }, callbacks.filters)
  }

  /**
   * Breaks if the chips don't use their short French labels, or if on a screen too narrow for them
   * they go past its edge instead of wrapping onto a second line.
   */
  @Test
  fun frenchChipsWrapOntoASecondLineOnANarrowScreen() {
    composeTestRule.setContent {
      val configuration =
          Configuration(LocalConfiguration.current).apply { setLocale(Locale.FRENCH) }
      val context = LocalContext.current.createConfigurationContext(configuration)
      CompositionLocalProvider(
          LocalConfiguration provides configuration,
          LocalContext provides context,
          LocalResources provides context.resources,
      ) {
        AppTheme {
          Box(Modifier.requiredWidth(200.dp).testTag(SCREEN)) {
            AnnouncementFeedContent(
                uiState = figmaState,
                canAddAnnouncement = true,
                today = today,
            )
          }
        }
      }
    }

    composeTestRule
        .onNode(
            hasTestTag(AnnouncementFeedScreenTestTags.filterChip(AnnouncementFilter.WARNING))
                .and(hasText("Alerte"))
        )
        .assertExists()
    val chips = chipsInsideTheScreen()
    val all = chips.getValue(AnnouncementFilter.ALL)
    val info = chips.getValue(AnnouncementFilter.INFO)
    assertTrue("Info at ${info.top} is not below All at ${all.top}", info.top >= all.bottom)
  }

  /** The bounds of each filter chip, by filter, after checking that none ends past [SCREEN]. */
  private fun chipsInsideTheScreen(): Map<AnnouncementFilter, DpRect> {
    val screen = composeTestRule.onNodeWithTag(SCREEN).getUnclippedBoundsInRoot()
    return AnnouncementFilter.entries.associateWith {
      val chip =
          composeTestRule
              .onNodeWithTag(AnnouncementFeedScreenTestTags.filterChip(it))
              .getUnclippedBoundsInRoot()
      assertTrue("$it ends at ${chip.right}, past ${screen.right}", chip.right <= screen.right)
      chip
    }
  }

  /**
   * Breaks if the pinned announcements are not on top under their header, if the days are not each
   * under their own header, newest first, or if a row loses its priority, time, title or content. A
   * pinned row shows its weekday (no date header is above it), a day's row only its time.
   */
  @Test
  fun pinnedComeFirstThenEachDayUnderItsHeaderWithItsRows() {
    setContent(figmaState, tall = true)

    val tags = AnnouncementFeedScreenTestTags
    val order =
        listOf(
            tags.PINNED_HEADER,
            tags.announcementRow(pinned),
            tags.dateHeader(today),
            tags.announcementRow(urgent),
            tags.announcementRow(warning),
            tags.announcementRow(water),
            tags.dateHeader(yesterday),
            tags.announcementRow(lostAndFound),
            tags.announcementRow(shuttle),
        )
    val tops = order.map { top(it) }
    assertEquals(tops.sorted(), tops)
    composeTestRule.onNodeWithTag(tags.PINNED_HEADER).assertTextEquals("PINNED")
    composeTestRule.onNodeWithTag(tags.dateHeader(today)).assertTextEquals("TODAY · SAT 17 OCT")
    composeTestRule
        .onNodeWithTag(tags.dateHeader(yesterday))
        .assertTextEquals("YESTERDAY · FRI 16 OCT")
    assertEquals(listOf("Info", "Fri 09:00", pinned.title, pinned.content), rowTexts(pinned))
    assertEquals(listOf("Urgent", "14:02", urgent.title, urgent.content), rowTexts(urgent))
    assertEquals(listOf("Warning", "11:30", warning.title, warning.content), rowTexts(warning))
  }

  /**
   * Breaks if a day before yesterday gets a "Today" or "Yesterday" prefix instead of its date only,
   * or if an announcement without content still shows an empty content line.
   */
  @Test
  fun olderDayShowsOnlyItsDateAndABlankContentIsHidden() {
    val older = today.minusDays(2)
    val withoutContent = water.copy(content = "  ", updatedAt = at(older, 9))
    setContent(
        AnnouncementFeedUIState(
            sections = listOf(AnnouncementFeedSection(older, listOf(withoutContent)))
        )
    )

    composeTestRule
        .onNodeWithTag(AnnouncementFeedScreenTestTags.dateHeader(older))
        .assertTextEquals("THU 15 OCT")
    assertEquals(listOf("Info", "09:00", water.title), rowTexts(withoutContent))
  }

  /**
   * Breaks if a tap on a row reports another announcement, or if the back arrow or the add button
   * is not connected to its callback.
   */
  @Test
  fun rowBackAndAddCallTheirCallbacks() {
    val callbacks = setContent(figmaState)

    composeTestRule
        .onNodeWithTag(AnnouncementFeedScreenTestTags.announcementRow(urgent))
        .performClick()
    composeTestRule.onNodeWithTag(AnnouncementFeedScreenTestTags.BACK_BUTTON).performClick()
    composeTestRule
        .onNode(
            hasTestTag(AnnouncementFeedScreenTestTags.ADD_ANNOUNCEMENT_FAB)
                .and(hasAnyDescendant(hasText("Add announcement"))),
            useUnmergedTree = true,
        )
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(AnnouncementFeedScreenTestTags.ADD_ANNOUNCEMENT_FAB)
        .performClick()

    assertEquals(listOf(urgent), callbacks.selected)
    assertEquals(1, callbacks.backs)
    assertEquals(1, callbacks.adds)
  }

  /**
   * Breaks if Add announcement can be tapped, is not greyed out or is not reported as disabled
   * while offline, or stays disabled once the connection is back.
   */
  @Test
  fun offlineTheAddButtonIsGreyedOutAndDoesNothingUntilBackOnline() {
    val online = mutableStateOf(false)
    lateinit var colors: ColorSchemeSnapshot
    val callbacks = setContent(figmaState, online = online, onTheme = { colors = it })
    val fab = composeTestRule.onNodeWithTag(AnnouncementFeedScreenTestTags.ADD_ANNOUNCEMENT_FAB)

    fab.assertIsDisplayed().assertIsNotEnabled().performClick()
    assertEquals(0, callbacks.adds)
    assertCloseTo(colors.greyedOut, fabColor())
    composeTestRule
        .onNodeWithTag(OfflineTestTags.reason(OfflineReason.NEEDS_SERVER))
        .assertDoesNotExist()

    online.value = true
    // The colour is read before the tap: a tap leaves a ripple of the content colour over the
    // button, which fades on its own clock and tints a picture taken too early.
    fab.assertIsEnabled()
    assertCloseTo(colors.primary, fabColor())
    fab.performClick()
    assertEquals(1, callbacks.adds)
  }

  /** The colour of the add button, left of its icon and inside its pill. */
  private fun fabColor(): Color {
    val image =
        composeTestRule
            .onNodeWithTag(AnnouncementFeedScreenTestTags.ADD_ANNOUNCEMENT_FAB)
            .captureToImage()
    val density = composeTestRule.density.density
    return image.toPixelMap().let { it[(8 * density).toInt(), it.height / 2] }
  }

  private fun assertCloseTo(expected: Color, actual: Color) {
    val e = expected.convert(ColorSpaces.Srgb)
    val a = actual.convert(ColorSpaces.Srgb)
    val gap = maxOf(abs(e.red - a.red), abs(e.green - a.green), abs(e.blue - a.blue))
    assertTrue("Expected $e but was $a", gap < 0.03f)
  }

  /**
   * Breaks if the add button depends on the state of the feed instead of canAddAnnouncement only.
   */
  @Test
  fun addButtonFollowsCanAddAnnouncementInEveryState() {
    var uiState by mutableStateOf(figmaState)
    var canAdd by mutableStateOf(true)
    composeTestRule.setContent {
      AppTheme { AnnouncementFeedContent(uiState = uiState, canAddAnnouncement = canAdd) }
    }
    val states =
        listOf(
            figmaState,
            AnnouncementFeedUIState(isLoading = true),
            AnnouncementFeedUIState(),
            AnnouncementFeedUIState(errorMsg = R.string.announcement_feed_load_failed),
            figmaState.copy(errorMsg = R.string.announcement_feed_load_failed),
            AnnouncementFeedUIState(
                pinnedAnnouncements = listOf(pinned),
                selectedFilter = AnnouncementFilter.URGENT,
            ),
        )
    val fab = composeTestRule.onNodeWithTag(AnnouncementFeedScreenTestTags.ADD_ANNOUNCEMENT_FAB)

    listOf(true, false).forEach { allowed ->
      canAdd = allowed
      states.forEach {
        uiState = it
        if (allowed) fab.assertIsDisplayed() else fab.assertDoesNotExist()
      }
    }
  }

  /**
   * Breaks if the feed shows another empty state than its own or offers buttons in it (only the add
   * button, which follows canAddAnnouncement, may add an announcement), if a filter without
   * announcements does not show its message, or if the error is not worded from its string resource
   * or its Retry does not refresh the feed.
   */
  @Test
  fun emptyFilterEmptyAndErrorStatesShowTheFeedsTexts() {
    var uiState by mutableStateOf(AnnouncementFeedUIState())
    var refreshes = 0
    composeTestRule.setContent {
      AppTheme {
        AnnouncementFeedContent(
            uiState = uiState,
            canAddAnnouncement = false,
            onRefresh = { refreshes++ },
        )
      }
    }

    composeTestRule
        .onNodeWithTag(EmptyStateTestTags.TITLE)
        .assertIsDisplayed()
        .assertTextEquals("No announcements yet")
    composeTestRule
        .onNodeWithText("Organizers post updates about the event here.")
        .assertIsDisplayed()
    // The back arrow and the four chips
    composeTestRule.onAllNodes(hasClickAction()).assertCountEquals(5)

    uiState = figmaState.copy(sections = emptyList(), selectedFilter = AnnouncementFilter.URGENT)
    composeTestRule
        .onNodeWithTag(RefreshableListTestTags.FILTER_EMPTY)
        .assertIsDisplayed()
        .assertTextEquals("Nothing here. Try another filter.")

    uiState = AnnouncementFeedUIState(errorMsg = R.string.announcement_feed_load_failed)
    composeTestRule
        .onNodeWithTag(RefreshableListTestTags.ERROR_MESSAGE)
        .assertIsDisplayed()
        .assertTextEquals("Unable to load the announcements.")
    composeTestRule.onNodeWithTag(RefreshableListTestTags.RETRY).performClick()
    assertEquals(1, refreshes)
  }

  /**
   * An [EventsRepositoryLocal] that counts the fetches of the event, and waits for [gate] to be
   * completed before answering while it is set, and throws while [fails] is set.
   */
  private class CountingRepository(
      event: Event,
      @Volatile var gate: CompletableDeferred<Unit>? = null,
      private val local: EventsRepository = EventsRepositoryLocal(listOf(event)),
  ) : EventsRepository by local {
    val fetches = AtomicInteger()
    @Volatile var fails = false

    override suspend fun getEvent(eventId: String): Event {
      fetches.incrementAndGet()
      gate?.await()
      check(!fails) { "fetch failed" }
      return local.getEvent(eventId)
    }
  }

  /** A [LifecycleOwner] whose state the test moves itself, e.g. to send the screen to the back. */
  private class TestLifecycleOwner : LifecycleOwner {
    val registry = LifecycleRegistry.createUnsafe(this)
    override val lifecycle: Lifecycle
      get() = registry
  }

  private fun figmaEvent() =
      Event(
          eventId = EVENT_ID,
          ownerId = OWNER_ID,
          title = "Balelec",
          startDate = at(yesterday, 8),
          endDate = at(today.plusDays(1), 4),
          announcements = listOf(shuttle, water, pinned, urgent, lostAndFound, warning),
      )

  /** The Figma event, where [MEMBER_ID] is a member with [role] beside the owner. */
  private fun figmaEventWithMember(role: Role) =
      figmaEvent()
          .copy(
              members = listOf(User(OWNER_ID), User(MEMBER_ID)),
              roles = mapOf(OWNER_ID to Role.OWNER, MEMBER_ID to role),
          )

  /**
   * Shows the [AnnouncementFeedScreen] of a ViewModel reading [repository] as [userId], in
   * [lifecycleOwner].
   *
   * @return How many times the screen asked to go back.
   */
  private fun setScreen(
      repository: EventsRepository,
      lifecycleOwner: LifecycleOwner? = null,
      userId: String = OWNER_ID,
      online: State<Boolean> = mutableStateOf(true),
  ): AtomicInteger {
    val backs = AtomicInteger()
    val viewModel =
        AnnouncementFeedViewModel(
            eventId = EVENT_ID,
            dataRepository =
                DataRepositoryLocal(FakeAuthRepository(), eventsRepository = repository),
            userId = userId,
            clock = Clock.fixed(at(today, 15).toInstant(), zone),
        )
    composeTestRule.setContent {
      CompositionLocalProvider(
          LocalLifecycleOwner provides (lifecycleOwner ?: LocalLifecycleOwner.current),
          LocalIsOnline provides online.value,
      ) {
        AppTheme {
          AnnouncementFeedScreen(
              viewModel = viewModel,
              onBack = { backs.incrementAndGet() },
              onAddAnnouncement = {},
          )
        }
      }
    }
    return backs
  }

  /** Breaks if the add button ignores the role, e.g. shown to staff or hidden from a team lead. */
  @Test
  fun addButtonIsShownOnlyToARoleAllowedToCreateAnnouncements() {
    val repository = EventsRepositoryLocal(listOf(figmaEventWithMember(Role.STAFF)))
    val lifecycleOwner = TestLifecycleOwner()
    composeTestRule.runOnUiThread { lifecycleOwner.registry.currentState = Lifecycle.State.RESUMED }
    setScreen(repository, lifecycleOwner, userId = MEMBER_ID)
    val tags = AnnouncementFeedScreenTestTags

    composeTestRule.onNodeWithTag(tags.announcementRow(pinned)).assertIsDisplayed()
    composeTestRule.onNodeWithTag(tags.ADD_ANNOUNCEMENT_FAB).assertDoesNotExist()

    // The member is promoted while another screen is in front, then comes back to the feed
    composeTestRule.runOnUiThread { lifecycleOwner.registry.currentState = Lifecycle.State.CREATED }
    runBlocking { repository.editEvent(EVENT_ID, figmaEventWithMember(Role.TEAM_LEAD)) }
    composeTestRule.runOnUiThread { lifecycleOwner.registry.currentState = Lifecycle.State.RESUMED }

    composeTestRule.onNodeWithTag(tags.ADD_ANNOUNCEMENT_FAB).assertIsDisplayed()
  }

  /** Breaks if a user who is not a member of the event stays on the feed, or leaves it twice. */
  @Test
  fun aUserWhoIsNotAMemberLeavesTheFeedOnce() {
    val backs = setScreen(EventsRepositoryLocal(listOf(figmaEvent())), userId = "stranger")

    composeTestRule.waitUntil { backs.get() > 0 }
    composeTestRule.waitForIdle()
    assertEquals(1, backs.get())
  }

  /**
   * Breaks if the feed is not fetched again when the connection comes back, is fetched when it goes
   * away, or is fetched twice when the screen opens.
   */
  @Test
  fun backOnlineTheFeedIsFetchedAgainOnce() {
    val repository = CountingRepository(figmaEvent())
    val online = mutableStateOf(true)
    setScreen(repository, online = online)
    composeTestRule
        .onNodeWithTag(AnnouncementFeedScreenTestTags.announcementRow(pinned))
        .assertIsDisplayed()
    composeTestRule.waitForIdle()
    assertEquals(1, repository.fetches.get())

    online.value = false
    composeTestRule.waitForIdle()
    assertEquals(1, repository.fetches.get())

    online.value = true
    composeTestRule.waitUntil { repository.fetches.get() == 2 }
    composeTestRule.waitForIdle()
    assertEquals(2, repository.fetches.get())
  }

  /** Breaks if the screen leaves while the event loads or after a failed fetch, before any role. */
  @Test
  fun theScreenStaysWhileLoadingAndAfterAFailedFetch() {
    val gate = CompletableDeferred<Unit>()
    val repository =
        object : EventsRepository by EventsRepositoryLocal() {
          override suspend fun getEvent(eventId: String): Event {
            gate.await()
            throw IllegalStateException("fetch failed")
          }
        }
    val backs = setScreen(repository)

    composeTestRule.onNodeWithTag(RefreshableListTestTags.LOADING).assertIsDisplayed()
    assertEquals(0, backs.get())

    gate.complete(Unit)

    composeTestRule.onNodeWithTag(RefreshableListTestTags.ERROR_MESSAGE).assertIsDisplayed()
    assertEquals(0, backs.get())
  }

  /**
   * Breaks if the screen does not fetch when it comes to the front, e.g. coming back from adding an
   * announcement, fetches while behind another screen, hides the progress of the first fetch, or if
   * a chip does not reach the ViewModel, so the feed is never filtered.
   */
  @Test
  fun screenFetchesEachTimeItComesToTheFrontAndFiltersWithTheChips() {
    val gate = CompletableDeferred<Unit>()
    val repository = CountingRepository(figmaEvent(), gate = gate)
    val lifecycleOwner = TestLifecycleOwner()
    composeTestRule.runOnUiThread { lifecycleOwner.registry.currentState = Lifecycle.State.RESUMED }
    setScreen(repository, lifecycleOwner)
    val tags = AnnouncementFeedScreenTestTags

    composeTestRule.onNodeWithTag(RefreshableListTestTags.LOADING).assertIsDisplayed()
    gate.complete(Unit)
    composeTestRule.onNodeWithTag(tags.announcementRow(pinned)).assertIsDisplayed()
    assertEquals(1, repository.fetches.get())

    // Another screen comes to the front, where an urgent announcement is added
    composeTestRule.runOnUiThread { lifecycleOwner.registry.currentState = Lifecycle.State.CREATED }
    val added =
        urgent.copy(
            announcementId = "added",
            title = "Storm warning",
            updatedAt = at(today, 14, 30),
        )
    runBlocking { repository.addAnnouncement(EVENT_ID, added) }
    composeTestRule.waitForIdle()
    assertEquals(1, repository.fetches.get())

    composeTestRule.runOnUiThread { lifecycleOwner.registry.currentState = Lifecycle.State.RESUMED }

    val urgentChip = tags.filterChip(AnnouncementFilter.URGENT)
    composeTestRule.onNode(hasTestTag(urgentChip).and(hasText("2"))).assertIsDisplayed()
    assertEquals(2, repository.fetches.get())

    composeTestRule.onNodeWithTag(urgentChip).performClick()

    composeTestRule.onNodeWithTag(urgentChip).assertIsSelected()
    composeTestRule.onNodeWithTag(tags.announcementRow(added)).assertIsDisplayed()
    composeTestRule.onNodeWithTag(tags.announcementRow(urgent)).assertIsDisplayed()
    composeTestRule.onNodeWithTag(tags.announcementRow(warning)).assertDoesNotExist()
    composeTestRule.onNodeWithTag(tags.PINNED_HEADER).assertDoesNotExist()
    // Yesterday only has info announcements
    composeTestRule.onNodeWithTag(tags.dateHeader(yesterday)).assertDoesNotExist()
  }

  /** Breaks if swiping down does not reload the feed, or a failed reload drops it. */
  @Test
  fun aFailedSwipeReloadKeepsTheAnnouncements() {
    val repository = CountingRepository(figmaEvent())
    setScreen(repository)

    composeTestRule.assertFailedReloadKeeps(
        contentTag = AnnouncementFeedScreenTestTags.announcementRow(pinned),
        loads = { repository.fetches.get() },
        setFails = { repository.fails = it },
    )
  }
}
