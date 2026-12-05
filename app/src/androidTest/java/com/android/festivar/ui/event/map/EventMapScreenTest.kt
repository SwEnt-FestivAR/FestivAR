// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event.map

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.ui.components.map.FestivarMapTestTags
import com.android.festivar.ui.components.map.FullScreenMapTestTags
import com.android.festivar.ui.theme.AppTheme
import java.time.ZonedDateTime
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The stateful screen, with its ViewModel and a local repository. */
@RunWith(AndroidJUnit4::class)
class EventMapScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  private var backCalls = 0

  private fun event(location: Location?) =
      Event(
          eventId = "event-1",
          ownerId = "owner",
          title = "Festival",
          startDate = ZonedDateTime.now().plusDays(1),
          endDate = ZonedDateTime.now().plusDays(2),
          location = location,
      )

  private fun show(eventsRepository: EventsRepository) {
    val viewModel =
        EventMapViewModel(
            DataRepositoryLocal(
                authRepository = FakeAuthRepository(),
                eventsRepository = eventsRepository,
            ),
            "event-1",
        )
    composeTestRule.setContent { AppTheme { EventMapScreen(viewModel, onBack = { backCalls++ }) } }
  }

  private fun waitUntil(condition: () -> Boolean) =
      composeTestRule.waitUntil(timeoutMillis = 5_000, condition)

  private fun isOnScreen(tag: String) =
      composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

  /** Breaks if the screen does not load the event or does not show the map for its location. */
  @Test
  fun withALocation_showsTheMapAndTheBackButton() {
    show(EventsRepositoryLocal(listOf(event(Location("EPFL", GeoPosition(46.52, 6.56))))))

    waitUntil { isOnScreen(FestivarMapTestTags.MAP) }

    composeTestRule.onNodeWithTag(FullScreenMapTestTags.BACK_BUTTON).assertExists()
    assertEquals(0, backCalls)
  }

  /** Breaks if the back button of the screen does not call the back callback, once. */
  @Test
  fun backButton_callsOnBackOnce() {
    show(EventsRepositoryLocal(listOf(event(Location("EPFL", GeoPosition(46.52, 6.56))))))
    waitUntil { isOnScreen(FullScreenMapTestTags.BACK_BUTTON) }

    composeTestRule.onNodeWithTag(FullScreenMapTestTags.BACK_BUTTON).performClick()

    assertEquals(1, backCalls)
  }

  /** Breaks if the screen stays on a map of nowhere for an event without a location. */
  @Test
  fun withoutALocation_leavesWithoutShowingTheMap() {
    show(EventsRepositoryLocal(listOf(event(null))))

    waitUntil { backCalls > 0 }

    assertEquals(1, backCalls)
    composeTestRule.onNodeWithTag(FestivarMapTestTags.MAP).assertDoesNotExist()
  }

  /** Breaks if a failing load leaves the user on an empty screen instead of leaving it. */
  @Test
  fun whenTheEventCannotBeLoaded_leaves() {
    show(
        object : EventsRepository by EventsRepositoryLocal() {
          override suspend fun getEvent(eventId: String): Event {
            throw IllegalStateException("fetch failed")
          }
        }
    )

    waitUntil { backCalls > 0 }

    composeTestRule.onNodeWithTag(FestivarMapTestTags.MAP).assertDoesNotExist()
  }

  /**
   * Breaks if the screen leaves, or shows a map, before the event is loaded: there is no location
   * yet, which is not the same as having none.
   */
  @Test
  fun whileTheEventLoads_showsNothingAndStays() {
    val gate = CompletableDeferred<Unit>()
    val local = EventsRepositoryLocal(listOf(event(Location("EPFL", GeoPosition(46.52, 6.56)))))
    show(
        object : EventsRepository by local {
          override suspend fun getEvent(eventId: String): Event {
            gate.await()
            return local.getEvent(eventId)
          }
        }
    )
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(FestivarMapTestTags.MAP).assertDoesNotExist()
    assertEquals(0, backCalls)

    gate.complete(Unit)
    waitUntil { isOnScreen(FestivarMapTestTags.MAP) }
    assertEquals(0, backCalls)
  }
}
