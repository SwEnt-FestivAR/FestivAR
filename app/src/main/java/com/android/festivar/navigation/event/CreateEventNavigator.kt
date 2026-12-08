// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Fable 5.1 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.event

import androidx.navigation.NavHostController
import com.android.festivar.navigation.AppScreens

/** Where the create event screen can go: back to the overview, or to the event once it is saved. */
class CreateEventNavigator(private val navController: NavHostController) {
  val onBack: () -> Unit = {
    navController.popBackStack(AppScreens.EventsOverview.name, inclusive = false)
  }

  /** Opens the new event on top of the overview, so back from the event skips every form. */
  val onCreated: (eventId: String) -> Unit = { eventId ->
    navController.navigate(AppScreens.eventDetails(eventId)) {
      popUpTo(AppScreens.EventsOverview.name)
    }
  }
}
