package com.android.festivar.navigation.event

// Co-authored-by: Copilot App
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import com.android.festivar.navigation.AppScreens
import com.android.festivar.ui.event.overview.EventsOverviewNotice

/** Key, in the saved state of the Events overview entry, of the [EventsOverviewNotice] to show. */
const val EVENTS_OVERVIEW_NOTICE_KEY = "eventsOverviewNotice"

/**
 * Navigation out of the Event details.
 *
 * @param backStackEntry The details' own entry. Going back and opening another screen act only
 *   while it is the current one, since taps still arrive during the exit transition.
 */
class EventDetailsNavigator(
    private val navController: NavHostController,
    private val backStackEntry: NavBackStackEntry,
) {
  /** Runs [action] only while this entry is the current destination. */
  private fun whileCurrent(action: () -> Unit) {
    if (navController.currentBackStackEntry == backStackEntry) action()
  }

  /** Back to the overview, which reloads on entry, so an event the user left is gone. */
  private fun backToOverview(): Boolean =
      navController.popBackStack(AppScreens.EventsOverview.name, inclusive = false)

  /** Back to the overview like [backToOverview], then hands it [notice] to show once. */
  private fun backToOverviewWith(notice: EventsOverviewNotice) {
    if (backToOverview()) {
      navController.currentBackStackEntry?.savedStateHandle?.set(EVENTS_OVERVIEW_NOTICE_KEY, notice)
    }
  }

  /** Goes back only while this entry is the current destination. */
  val onBack: () -> Unit = { whileCurrent { navController.popBackStack() } }
  /** Back to the overview, which reloads on entry, so the deleted event is gone. */
  val onEventDeleted: () -> Unit = { backToOverview() }
  /** Back to the overview, like [onEventDeleted], once the user has left the event. */
  val onEventLeft: () -> Unit = { backToOverview() }
  /** Back to the overview with the notice that the user was removed from the event. */
  val onKicked: () -> Unit = { backToOverviewWith(EventsOverviewNotice.REMOVED_FROM_EVENT) }
  /** Back to the overview with the notice that the event no longer exists. */
  val onEventGone: () -> Unit = { backToOverviewWith(EventsOverviewNotice.EVENT_GONE) }
  val onTasksButtonClicked: (String) -> Unit = { eventId ->
    whileCurrent { navController.navigate(AppScreens.taskOverview(eventId)) }
  }
  val onAnnouncementsClicked: (String) -> Unit = { eventId ->
    whileCurrent { navController.navigate(AppScreens.announcementFeed(eventId)) }
  }
  val onChatsClicked: (String) -> Unit = { eventId ->
    whileCurrent { navController.navigate(AppScreens.chatsOverview(eventId)) }
  }
  val onMapClicked: (String) -> Unit = { eventId ->
    whileCurrent { navController.navigate(AppScreens.eventMap(eventId)) }
  }
  /** Opens the position screen of the event, once even if "Set position" is tapped twice. */
  val onSetPositionClicked: (String) -> Unit = { eventId ->
    navController.navigate(AppScreens.eventLocation(eventId)) { launchSingleTop = true }
  }
  val onEdit: (String) -> Unit = { eventId ->
    whileCurrent { navController.navigate(AppScreens.editEvent(eventId)) }
  }
  /** Opens the AR view of the event, which shows the title of the event at its top. */
  val onArClicked: (eventId: String, title: String) -> Unit = { eventId, title ->
    whileCurrent { navController.navigate(AppScreens.ar(eventId, title)) }
  }
}
