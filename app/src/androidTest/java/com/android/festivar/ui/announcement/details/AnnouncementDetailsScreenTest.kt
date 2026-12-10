// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.announcement.details

import android.content.ActivityNotFoundException
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.R
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.announcement.Announcement
import com.android.festivar.model.event.announcement.AnnouncementPriority
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepositoryLocal
import com.android.festivar.ui.announcement.details.AnnouncementDetailsScreenTestTags as Tags
import com.android.festivar.ui.components.offline.LocalIsOnline
import com.android.festivar.ui.components.offline.OfflineReason
import com.android.festivar.ui.components.offline.OfflineTestTags
import com.android.festivar.ui.components.states.RefreshableListTestTags
import com.android.festivar.ui.components.states.assertFailedReloadKeeps
import com.android.festivar.ui.theme.AppTheme
import java.time.ZonedDateTime
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val OWNER_ID = "owner-1"
private const val VISITOR_ID = "visitor-1"

@RunWith(AndroidJUnit4::class)
class AnnouncementDetailsScreenTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private val postedAt = ZonedDateTime.parse("2026-10-17T14:02:00+02:00")
  private val announcement =
      Announcement(
          announcementId = "announcement-1",
          title = "Stage B is closed",
          authorId = "author-1",
          content = "Strong wind on the hill.",
          priority = AnnouncementPriority.URGENT,
          updatedAt = postedAt,
          links = listOf("https://vidyfest.ch/map"),
      )
  private val events =
      EventsRepositoryLocal(
          listOf(
              Event(
                  eventId = "event-1",
                  title = "Vidyfest",
                  ownerId = OWNER_ID,
                  // VISITOR_ID gets the default role, VISITOR
                  members = listOf(User(uid = OWNER_ID), User(uid = VISITOR_ID)),
                  startDate = postedAt.minusHours(1),
                  endDate = postedAt.plusHours(2),
                  announcements = listOf(announcement),
              )
          )
      )

  /**
   * Breaks if a detail of the announcement is not shown, or the pin button does not save the pin
   * and switch its label each way.
   */
  @Test
  fun showsDetailsAndSwitchesPinButtonAfterSaving() {
    val viewModel =
        AnnouncementDetailsViewModel(
            eventId = "event-1",
            announcementId = announcement.announcementId,
            userId = OWNER_ID,
            dataRepository =
                DataRepositoryLocal(
                    authRepository = FakeAuthRepository(),
                    eventsRepository = events,
                    usersRepository =
                        UsersRepositoryLocal(
                            listOf(User(uid = "author-1", name = "Marie", surname = "Dupont"))
                        ),
                ),
        )
    composeTestRule.setContent { AppTheme { AnnouncementDetailsScreen(viewModel = viewModel) } }

    composeTestRule.waitUntil(5_000) {
      composeTestRule.onAllNodesWithTag(Tags.TITLE).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag(Tags.PRIORITY_BADGE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(Tags.TITLE).assertTextContains(announcement.title)
    composeTestRule.onNodeWithTag(Tags.POSTED_AT).assertIsDisplayed()
    composeTestRule.onNodeWithTag(Tags.END_TIME).assertIsDisplayed()
    composeTestRule.onNodeWithTag(Tags.AUTHOR).assertTextContains("Posted by Marie Dupont")
    composeTestRule.onNodeWithTag(Tags.DESCRIPTION).assertTextContains(announcement.content)
    composeTestRule
        .onNodeWithTag(Tags.link(announcement.links.single()))
        .performScrollTo()
        .assertIsDisplayed()

    composeTestRule.onNodeWithTag(Tags.PIN_BUTTON).assertIsEnabled().performClick()
    composeTestRule
        .onNodeWithText(
            composeTestRule.activity.getString(R.string.announcement_details_unpin_from_top)
        )
        .assertIsDisplayed()
    assertTrue(runBlocking { events.getEvent("event-1").announcements.single().pinned })

    composeTestRule.onNodeWithTag(Tags.PIN_BUTTON).performClick()
    composeTestRule
        .onNodeWithText(
            composeTestRule.activity.getString(R.string.announcement_details_pin_to_top)
        )
        .assertIsDisplayed()
    assertFalse(runBlocking { events.getEvent("event-1").announcements.single().pinned })
  }

  /** Breaks if a failed first load shows no error, or its retry does not reload. */
  @Test
  fun showsLoadingErrorAndRetriesWhenAnnouncementIsUnavailable() {
    var retryCount = 0
    composeTestRule.setContent {
      AppTheme {
        AnnouncementDetailsContent(
            state = AnnouncementDetailsUiState(isLoading = false, hasLoadError = true),
            onRefresh = { retryCount++ },
        )
      }
    }

    composeTestRule
        .onNodeWithTag(RefreshableListTestTags.ERROR_MESSAGE)
        .assertTextContains(
            composeTestRule.activity.getString(R.string.announcement_details_load_failed)
        )
    composeTestRule.onNodeWithTag(RefreshableListTestTags.RETRY).performClick()
    assertEquals(1, retryCount)
    composeTestRule.onNodeWithTag(Tags.PIN_BUTTON).assertDoesNotExist()
  }

  /**
   * Breaks if an unknown author does not get the fallback name, empty optional details are shown,
   * or Back does not call onBack.
   */
  @Test
  fun showsFallbackAuthorAndHidesEmptyOptionalDetails() {
    val announcement = announcement.copy(priority = AnnouncementPriority.INFO)
    var backCount = 0
    composeTestRule.setContent {
      AppTheme {
        AnnouncementDetailsContent(
            state =
                AnnouncementDetailsUiState(
                    announcement = announcement.copy(content = "", links = emptyList()),
                    authorNameRes = R.string.announcement_details_user_fetch_failed,
                    isLoading = false,
                ),
            onBack = { backCount++ },
        )
      }
    }

    composeTestRule
        .onNodeWithTag(Tags.AUTHOR)
        .assertTextContains(
            composeTestRule.activity.getString(
                R.string.announcement_details_posted_by,
                composeTestRule.activity.getString(R.string.announcement_details_user_fetch_failed),
            )
        )
    composeTestRule.onNodeWithTag(Tags.END_TIME).assertDoesNotExist()
    composeTestRule.onNodeWithTag(Tags.DESCRIPTION).assertDoesNotExist()
    composeTestRule.onNodeWithTag(Tags.link("https://vidyfest.ch/map")).assertDoesNotExist()
    composeTestRule.onNodeWithTag(Tags.BACK_BUTTON).performClick()
    assertEquals(1, backCount)
  }

  /**
   * Breaks if a refresh hides the details already shown or shows the spinner, empty details are
   * shown, or Pin is enabled without an author.
   */
  @Test
  fun showsExistingDetailsWhileRefreshingAndDisablesPinWithoutAuthor() {
    composeTestRule.setContent {
      AppTheme {
        AnnouncementDetailsContent(
            state =
                AnnouncementDetailsUiState(
                    announcement = announcement.copy(content = "", links = emptyList()),
                    isLoading = true,
                    permissions = AnnouncementDetailsPermissions(canPin = true),
                )
        )
      }
    }

    composeTestRule.onNodeWithTag(Tags.TITLE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(RefreshableListTestTags.LOADING).assertDoesNotExist()
    composeTestRule.onNodeWithTag(Tags.AUTHOR).assertDoesNotExist()
    composeTestRule.onNodeWithTag(Tags.DESCRIPTION).assertDoesNotExist()
    composeTestRule.onNodeWithTag(Tags.link("https://vidyfest.ch/map")).assertDoesNotExist()
    composeTestRule.onNodeWithTag(Tags.PIN_BUTTON).assertIsNotEnabled()
  }

  /**
   * Breaks if a loaded announcement shows Retry with a save error, shows a blank author or content,
   * or an http link does not open or show without its scheme.
   */
  @Test
  fun opensHttpLinkAndHidesBlankAuthorAndRetryForLoadedAnnouncement() {
    val link = "http://vidyfest.ch/map"
    var openedLink: String? = null
    composeTestRule.setContent {
      AppTheme {
        AnnouncementDetailsContent(
            state =
                AnnouncementDetailsUiState(
                    announcement =
                        announcement.copy(
                            content = " ",
                            links = listOf(link),
                            priority = AnnouncementPriority.WARNING,
                        ),
                    authorName = "",
                    errorMsg = R.string.announcement_details_save_failed,
                    isLoading = false,
                ),
            onOpenLink = { openedLink = it },
        )
      }
    }

    composeTestRule.onNodeWithTag(Tags.ERROR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(RefreshableListTestTags.RETRY).assertDoesNotExist()
    composeTestRule.onNodeWithTag(Tags.AUTHOR).assertDoesNotExist()
    composeTestRule.onNodeWithTag(Tags.DESCRIPTION).assertDoesNotExist()
    composeTestRule.onNodeWithTag(Tags.link(link)).performScrollTo().performClick()
    assertEquals(link, openedLink)
    composeTestRule.onNodeWithText("vidyfest.ch/map").assertIsDisplayed()
  }

  /** Breaks if a link that no app can open, an invalid one or a refused one crashes the screen. */
  @Test
  fun failedUriLaunchDoesNotCrashTheScreen() {
    var openAttempts = 0
    val viewModel =
        AnnouncementDetailsViewModel(
            eventId = "event-1",
            announcementId = announcement.announcementId,
            userId = OWNER_ID,
            dataRepository =
                DataRepositoryLocal(
                    authRepository = FakeAuthRepository(),
                    eventsRepository = events,
                    usersRepository = UsersRepositoryLocal(emptyList()),
                ),
        )
    composeTestRule.setContent {
      CompositionLocalProvider(
          LocalUriHandler provides
              object : UriHandler {
                override fun openUri(uri: String) {
                  when (openAttempts++) {
                    0 -> throw ActivityNotFoundException("No application can open $uri")
                    1 -> throw IllegalArgumentException("Invalid URI: $uri")
                    2 -> throw SecurityException("Cannot open $uri")
                    else -> Unit
                  }
                }
              }
      ) {
        AppTheme { AnnouncementDetailsScreen(viewModel = viewModel) }
      }
    }

    composeTestRule.waitUntil(5_000) {
      composeTestRule.onAllNodesWithTag(Tags.TITLE).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag(Tags.BACK_BUTTON).performClick()
    repeat(3) {
      composeTestRule
          .onNodeWithTag(Tags.link(announcement.links.single()))
          .performScrollTo()
          .performClick()
    }
    composeTestRule
        .onNodeWithTag(Tags.link(announcement.links.single()))
        .performScrollTo()
        .performClick()
    assertEquals(4, openAttempts)
    composeTestRule.onNodeWithTag(Tags.link(announcement.links.single())).assertIsDisplayed()
  }

  /** Breaks if the screen ignores its modifier, or Back does not call onBack once. */
  @Test
  fun screenUsesModifierAndBackCallback() {
    var backCount = 0
    val viewModel =
        AnnouncementDetailsViewModel(
            eventId = "event-1",
            announcementId = announcement.announcementId,
            userId = OWNER_ID,
            dataRepository =
                DataRepositoryLocal(
                    authRepository = FakeAuthRepository(),
                    eventsRepository = events,
                    usersRepository = UsersRepositoryLocal(emptyList()),
                ),
        )
    composeTestRule.setContent {
      AppTheme {
        AnnouncementDetailsScreen(
            modifier = Modifier.testTag("announcementDetailsRoot"),
            viewModel = viewModel,
            onBack = { backCount++ },
        )
      }
    }

    composeTestRule.waitUntil(5_000) {
      composeTestRule.onAllNodesWithTag(Tags.TITLE).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("announcementDetailsRoot").assertIsDisplayed()
    composeTestRule.onNodeWithTag(Tags.BACK_BUTTON).performClick()
    assertEquals(1, backCount)
  }

  /** Breaks if the default actions of the content crash or change what is shown. */
  @Test
  fun defaultContentActionsAreNoOps() {
    val uiState =
        mutableStateOf(
            AnnouncementDetailsUiState(
                announcement = announcement,
                isLoading = false,
                permissions = AnnouncementDetailsPermissions(canPin = true),
            )
        )
    composeTestRule.setContent { AppTheme { AnnouncementDetailsContent(state = uiState.value) } }

    composeTestRule.onNodeWithTag(Tags.BACK_BUTTON).performClick()
    composeTestRule.onNodeWithTag(Tags.PIN_BUTTON).performClick()
    composeTestRule
        .onNodeWithTag(Tags.link(announcement.links.single()))
        .performScrollTo()
        .performClick()
    composeTestRule
        .onNodeWithText(
            composeTestRule.activity.getString(R.string.announcement_details_pin_to_top)
        )
        .assertIsDisplayed()

    composeTestRule.runOnIdle {
      uiState.value = AnnouncementDetailsUiState(isLoading = false, hasLoadError = true)
    }
    composeTestRule.onNodeWithTag(RefreshableListTestTags.RETRY).performClick()
    composeTestRule.onNodeWithTag(RefreshableListTestTags.ERROR_MESSAGE).assertIsDisplayed()
  }

  /** Breaks if swiping down does not reload, or a failed reload hides the details or the retry. */
  @Test
  fun swipingDownReloadsAndAFailureKeepsTheDetailsWithARetry() {
    val repository = CountingEvents(events)
    val viewModel = viewModelFor(OWNER_ID, repository)
    composeTestRule.setContent { AppTheme { AnnouncementDetailsScreen(viewModel = viewModel) } }
    composeTestRule.waitUntil(5_000) {
      composeTestRule.onAllNodesWithTag(Tags.TITLE).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.assertFailedReloadKeeps(
        contentTag = Tags.TITLE,
        loads = { repository.loads.get() },
        setFails = { repository.fails = it },
    )
  }

  /**
   * Breaks if the edit button is drawn for a user who cannot edit, is missing for one who can, or
   * does not call onEdit when tapped.
   */
  @Test
  fun editButtonIsShownOnlyToAUserWhoCanEditAndCallsOnEdit() {
    var edits = 0
    val canEdit = mutableStateOf(false)
    composeTestRule.setContent {
      AppTheme {
        AnnouncementDetailsContent(
            state =
                AnnouncementDetailsUiState(
                    announcement = announcement,
                    isLoading = false,
                    permissions =
                        AnnouncementDetailsPermissions(canEditAnnouncement = canEdit.value),
                ),
            onEdit = { edits++ },
        )
      }
    }

    composeTestRule.onNodeWithTag(Tags.TITLE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(Tags.EDIT_BUTTON).assertDoesNotExist()

    canEdit.value = true

    composeTestRule.onNodeWithTag(Tags.EDIT_BUTTON).assertIsDisplayed().performClick()
    assertEquals(1, edits)
  }

  /** Breaks if the preview loses the title, author, description or link of the announcement. */
  @Test
  fun previewRendersRepresentativeAnnouncementDetails() {
    composeTestRule.setContent { AnnouncementDetailsContentPreview() }

    composeTestRule.onNodeWithTag(Tags.TITLE).assertTextContains("Stage B is closed")
    composeTestRule.onNodeWithTag(Tags.AUTHOR).assertTextContains("Marie Dupont", substring = true)
    composeTestRule
        .onNodeWithTag(Tags.DESCRIPTION)
        .assertTextContains("Strong wind on the hill.", substring = true)
    composeTestRule
        .onNodeWithTag(Tags.link("https://vidyfest.ch/map"))
        .performScrollTo()
        .assertIsDisplayed()
  }

  /** Breaks if the pin button is shown to a user whose role may not pin. */
  @Test
  fun hidesThePinButtonFromAUserWhoCannotPin() {
    composeTestRule.setContent {
      AppTheme {
        AnnouncementDetailsContent(
            state =
                AnnouncementDetailsUiState(
                    announcement = announcement,
                    isLoading = false,
                    permissions = AnnouncementDetailsPermissions(canPin = false),
                )
        )
      }
    }

    composeTestRule.onNodeWithTag(Tags.TITLE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(Tags.PIN_BUTTON).assertDoesNotExist()
  }

  /**
   * Breaks if the screen shows a visitor the pin or the edit button, or sends them back from the
   * announcement.
   */
  @Test
  fun visitorSeesTheAnnouncementWithoutThePinButton() {
    var backCount = 0
    composeTestRule.setContent {
      AppTheme {
        AnnouncementDetailsScreen(
            viewModel = viewModelFor(VISITOR_ID),
            onBack = { backCount++ },
        )
      }
    }

    composeTestRule.waitUntil(5_000) {
      composeTestRule.onAllNodesWithTag(Tags.TITLE).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag(Tags.PIN_BUTTON).assertDoesNotExist()
    composeTestRule.onNodeWithTag(Tags.EDIT_BUTTON).assertDoesNotExist()
    assertEquals(0, backCount)
  }

  /**
   * Breaks if the screen does not show the owner the edit button, or tapping it does not call
   * onEdit.
   */
  @Test
  fun ownerSeesTheEditButtonThatCallsOnEdit() {
    var edits = 0
    composeTestRule.setContent {
      AppTheme {
        AnnouncementDetailsScreen(viewModel = viewModelFor(OWNER_ID), onEdit = { edits++ })
      }
    }

    composeTestRule.waitUntil(5_000) {
      composeTestRule.onAllNodesWithTag(Tags.EDIT_BUTTON).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag(Tags.EDIT_BUTTON).performClick()
    assertEquals(1, edits)
  }

  /** Breaks if a user who is not a member of the event stays on the screen. */
  @Test
  fun aNonMemberLeavesTheScreenWithoutSeeingTheAnnouncement() {
    var backCount = 0
    composeTestRule.setContent {
      AppTheme {
        AnnouncementDetailsScreen(
            viewModel = viewModelFor("stranger"),
            onBack = { backCount++ },
        )
      }
    }

    composeTestRule.waitUntil(5_000) { backCount > 0 }
    assertEquals(1, backCount)
    composeTestRule.onNodeWithTag(Tags.TITLE).assertDoesNotExist()
    composeTestRule.onNodeWithTag(Tags.PIN_BUTTON).assertDoesNotExist()
  }

  /**
   * Breaks if the edit or pin button can be tapped offline, the pin button does not say it needs a
   * connection, or either stays disabled once back online.
   */
  @Test
  fun offlineEditAndPinAreGreyedOutWithTheReasonUnderPinOnly() {
    var edits = 0
    var pins = 0
    val online = mutableStateOf(false)
    composeTestRule.setContent {
      CompositionLocalProvider(LocalIsOnline provides online.value) {
        AppTheme {
          AnnouncementDetailsContent(
              state =
                  AnnouncementDetailsUiState(
                      announcement = announcement,
                      isLoading = false,
                      permissions =
                          AnnouncementDetailsPermissions(
                              canPin = true,
                              canEditAnnouncement = true,
                          ),
                  ),
              onEdit = { edits++ },
              onTogglePin = { pins++ },
          )
        }
      }
    }
    val reason =
        composeTestRule.onAllNodesWithTag(OfflineTestTags.reason(OfflineReason.NEEDS_SERVER))

    composeTestRule.onNodeWithTag(Tags.EDIT_BUTTON).assertIsNotEnabled().performClick()
    composeTestRule.onNodeWithTag(Tags.PIN_BUTTON).assertIsNotEnabled().performClick()
    reason.assertCountEquals(1)
    assertEquals(0, edits + pins)

    online.value = true

    composeTestRule.onNodeWithTag(Tags.EDIT_BUTTON).assertIsEnabled().performClick()
    composeTestRule.onNodeWithTag(Tags.PIN_BUTTON).assertIsEnabled().performClick()
    reason.assertCountEquals(0)
    assertEquals(1, edits)
    assertEquals(1, pins)
  }

  /**
   * Breaks if the details are not loaded again when the connection comes back, are loaded when it
   * goes away, or are loaded twice when the screen opens.
   */
  @Test
  fun backOnlineTheDetailsAreLoadedAgainOnce() {
    val repository = CountingEvents(events)
    val online = mutableStateOf(true)
    val viewModel = viewModelFor(OWNER_ID, repository)
    composeTestRule.setContent {
      CompositionLocalProvider(LocalIsOnline provides online.value) {
        AppTheme { AnnouncementDetailsScreen(viewModel = viewModel) }
      }
    }
    composeTestRule.waitUntil(5_000) {
      composeTestRule.onAllNodesWithTag(Tags.TITLE).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.waitForIdle()
    assertEquals(1, repository.loads.get())

    online.value = false
    composeTestRule.waitForIdle()
    assertEquals(1, repository.loads.get())

    online.value = true
    composeTestRule.waitUntil(5_000) { repository.loads.get() == 2 }
    composeTestRule.waitForIdle()
    assertEquals(2, repository.loads.get())
  }

  /** An [EventsRepository] that counts the fetches of the event and fails them while [fails]. */
  private class CountingEvents(private val events: EventsRepository) : EventsRepository by events {
    val loads = AtomicInteger()
    @Volatile var fails = false

    override suspend fun getEvent(eventId: String): Event {
      loads.incrementAndGet()
      check(!fails) { "fetch failed" }
      return events.getEvent(eventId)
    }
  }

  /** Builds a ViewModel that shows [announcement] to the user [userId]. */
  private fun viewModelFor(userId: String, repository: EventsRepository = events) =
      AnnouncementDetailsViewModel(
          eventId = "event-1",
          announcementId = announcement.announcementId,
          userId = userId,
          dataRepository =
              DataRepositoryLocal(
                  authRepository = FakeAuthRepository(),
                  eventsRepository = repository,
                  usersRepository = UsersRepositoryLocal(emptyList()),
              ),
      )
}
