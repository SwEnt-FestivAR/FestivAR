package com.android.festivar.navigation.event

// Co-authored-by: Copilot App
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>

import androidx.navigation.NavHostController
import com.android.festivar.navigation.AppScreens

class EventDetailsNavigator(private val navController: NavHostController) {
  /** Back to the overview, which reloads on entry, so an event the user left is gone. */
  private val backToOverview: () -> Unit = {
    navController.popBackStack(AppScreens.EventsOverview.name, inclusive = false)
  }

  val onBack: () -> Unit = { navController.popBackStack() }
  /** Back to the overview, which reloads on entry, so the deleted event is gone. */
  val onEventDeleted: () -> Unit = backToOverview
  /** Back to the overview, like [onEventDeleted], since the user is no longer a member. */
  val onKicked: () -> Unit = backToOverview
  val onTasksButtonClicked: (String) -> Unit = { eventId ->
    navController.navigate(AppScreens.taskOverview(eventId))
  }
  val onAnnouncementsClicked: (String) -> Unit = { eventId ->
    navController.navigate(AppScreens.announcementFeed(eventId))
  }
  val onChatsClicked: (String) -> Unit = { eventId ->
    navController.navigate(AppScreens.chatsOverview(eventId))
  }
  val onMapClicked: (String) -> Unit = { eventId ->
    navController.navigate(AppScreens.eventMap(eventId))
  }
  /** Opens the position screen of the event, once even if "Set position" is tapped twice. */
  val onSetPositionClicked: (String) -> Unit = { eventId ->
    navController.navigate(AppScreens.eventLocation(eventId)) { launchSingleTop = true }
  }
  val onEdit: (String) -> Unit = { eventId ->
    navController.navigate(AppScreens.editEvent(eventId))
  }
  /** Opens the AR view of the event, which shows the title of the event at its top. */
  val onArClicked: (eventId: String, title: String) -> Unit = { eventId, title ->
    navController.navigate(AppScreens.ar(eventId, title))
  }
}
