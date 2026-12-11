// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Fable 5.1 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
package com.android.festivar.navigation.event

import android.os.Bundle
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.android.festivar.model.datarepository.DataRepository
import com.android.festivar.navigation.AppScreens
import com.android.festivar.navigation.RequireSignedIn
import com.android.festivar.ui.ar.ArRoute
import com.android.festivar.ui.event.create.CreateEventScreen
import com.android.festivar.ui.event.create.CreateEventViewModel
import com.android.festivar.ui.event.details.EventDetailsScreen
import com.android.festivar.ui.event.details.EventDetailsViewModel
import com.android.festivar.ui.event.edit.EditEventScreen
import com.android.festivar.ui.event.edit.EditEventViewModel
import com.android.festivar.ui.event.join.JoinEventScreen
import com.android.festivar.ui.event.join.JoinEventViewModel
import com.android.festivar.ui.event.location.EventLocationScreen
import com.android.festivar.ui.event.location.EventLocationViewModel
import com.android.festivar.ui.event.map.EventMapScreen
import com.android.festivar.ui.event.map.EventMapViewModel
import com.android.festivar.ui.event.overview.EventsOverviewNotice
import com.android.festivar.ui.event.overview.EventsOverviewScreen
import com.android.festivar.ui.event.overview.EventsOverviewViewModel

internal fun requireEventId(eventId: String): String {
  require(eventId.isNotBlank()) { "eventId must not be blank" }
  return eventId
}

/** The text argument [name] of a destination, empty when the route was opened without it. */
internal fun Bundle?.textArgument(name: String): String = this?.getString(name).orEmpty()

/** The destinations of the event feature. */
fun NavGraphBuilder.eventGraph(navController: NavHostController, dataRepository: DataRepository) {
  composable(route = AppScreens.EventsOverview.name) { backStackEntry ->
    val navigator = EventsOverviewNavigator(navController)
    // Set by the details when the user was removed or the event is gone, cleared once dismissed or
    // once the user leaves the overview
    val savedState = backStackEntry.savedStateHandle
    val notice by
        savedState
            .getStateFlow<EventsOverviewNotice?>(EVENTS_OVERVIEW_NOTICE_KEY, null)
            .collectAsState()
    // Forgotten once another screen is in front, so the notice is not there again on the way back.
    // A rotation disposes this too, but the overview is then still the current entry and keeps it.
    DisposableEffect(backStackEntry) {
      onDispose {
        if (navController.currentBackStackEntry != backStackEntry) {
          savedState[EVENTS_OVERVIEW_NOTICE_KEY] = null
        }
      }
    }
    RequireSignedIn(navController, dataRepository) { firebaseUser ->
      EventsOverviewScreen(
          eventsOverviewViewModel =
              viewModel {
                EventsOverviewViewModel(
                    dataRepository = dataRepository,
                    uId = firebaseUser.uid,
                    isAnonymous = {
                      dataRepository.authRepository.currentUser?.isAnonymous == true
                    },
                )
              },
          onSelectEvent = navigator.onSelectEvent,
          onJoinEvent = navigator.onJoinEvent,
          onAddEvent = navigator.onAddEvent,
          notice = notice,
          onNoticeDismissed = { savedState[EVENTS_OVERVIEW_NOTICE_KEY] = null },
      )
    }
  }
  composable(route = AppScreens.CreateEvent.name) { backStackEntry ->
    val navigator = CreateEventNavigator(navController, backStackEntry)
    RequireSignedIn(navController, dataRepository) { firebaseUser ->
      CreateEventScreen(
          viewModel =
              viewModel {
                CreateEventViewModel(
                    dataRepository = dataRepository,
                    userId = firebaseUser.uid,
                    isAnonymous = {
                      dataRepository.authRepository.currentUser?.isAnonymous == true
                    },
                )
              },
          onBack = navigator.onBack,
          onCreated = navigator.onCreated,
      )
    }
  }
  // Reached through AppScreens.eventDetails(eventId)
  composable(
      route = "${AppScreens.EventDetails.name}/{eventId}",
      arguments = listOf(navArgument("eventId") { type = NavType.StringType }),
  ) { backStackEntry ->
    val eventId = backStackEntry.arguments?.getString("eventId") ?: ""
    require(eventId.isNotBlank()) { "eventId must not be blank" }
    val navigator = EventDetailsNavigator(navController, backStackEntry)
    RequireSignedIn(navController, dataRepository) { firebaseUser ->
      // Keyed by user: the view model knows who the owner is, so another sign-in needs a new one
      EventDetailsScreen(
          viewModel(key = "$eventId:${firebaseUser.uid}") {
            EventDetailsViewModel(dataRepository, eventId, firebaseUser.uid)
          },
          onBack = navigator.onBack,
          onTasksButtonClicked = { navigator.onTasksButtonClicked(eventId) },
          onAnnouncementsClicked = { navigator.onAnnouncementsClicked(eventId) },
          onChatsClicked = { navigator.onChatsClicked(eventId) },
          onMapClicked = { navigator.onMapClicked(eventId) },
          onSetPositionClicked = { navigator.onSetPositionClicked(eventId) },
          onEditClicked = { navigator.onEdit(eventId) },
          onEventDeleted = navigator.onEventDeleted,
          onKicked = navigator.onKicked,
          onEventGone = navigator.onEventGone,
          onEventLeft = navigator.onEventLeft,
          onArClicked = { title -> navigator.onArClicked(eventId, title) },
      )
    }
  }
  // Reached through AppScreens.eventMap(eventId), from the map card of the details
  composable(
      route = "${AppScreens.EventMap.name}/{eventId}",
      arguments = listOf(navArgument("eventId") { type = NavType.StringType }),
  ) { backStackEntry ->
    val eventId = requireEventId(backStackEntry.arguments.textArgument("eventId"))
    val navigator = EventMapsNavigator(navController, backStackEntry)
    RequireSignedIn(navController, dataRepository) { firebaseUser ->
      // Keyed by user: what the map shows depends on their role in the event
      EventMapScreen(
          viewModel(key = "$eventId:${firebaseUser.uid}") {
            EventMapViewModel(dataRepository, eventId, firebaseUser.uid)
          },
          onBack = navigator.onBack,
          onOpenTask = navigator.onOpenTask,
      )
    }
  }
  // Reached through AppScreens.eventLocation(eventId), to place the event on the map.
  composable(
      route = "${AppScreens.EventLocation.name}/{eventId}",
      arguments = listOf(navArgument("eventId") { type = NavType.StringType }),
  ) { backStackEntry ->
    val navigator = EventMapsNavigator(navController, backStackEntry)
    RequireSignedIn(navController, dataRepository) { firebaseUser ->
      // Checked once signed in, so a signed-out user on a blank route still reaches the login
      val eventId = requireEventId(backStackEntry.arguments.textArgument("eventId"))
      EventLocationScreen(
          viewModel =
              viewModel(key = "$eventId:${firebaseUser.uid}") {
                EventLocationViewModel(eventId, firebaseUser.uid, dataRepository)
              },
          onBack = navigator.onBack,
          onSaved = navigator.onBack,
      )
    }
  }
  composable(
      route = "${AppScreens.EditEvent.name}/{eventId}",
      arguments = listOf(navArgument("eventId") { type = NavType.StringType }),
  ) { backStackEntry ->
    val eventId = requireEventId(backStackEntry.arguments?.getString("eventId") ?: "")
    val navigator = EditEventNavigator(navController, eventId)
    RequireSignedIn(navController, dataRepository) { firebaseUser ->
      EditEventScreen(
          eventId = eventId,
          viewModel = viewModel { EditEventViewModel(dataRepository, userId = firebaseUser.uid) },
          onBack = navigator.onBack,
          onSaved = navigator.onSaved,
      )
    }
  }
  composable(route = AppScreens.JoinEvent.name) {
    val navigator = JoinEventNavigator(navController)
    RequireSignedIn(navController, dataRepository) { firebaseUser ->
      // The ViewModel reads the stored profile back by uid before it writes, so the uid is enough
      JoinEventScreen(
          viewModel = viewModel { JoinEventViewModel(firebaseUser.uid, dataRepository) },
          onBack = navigator.onBack,
          onOpenEvent = navigator.onOpenEvent,
      )
    }
  }

  // Reached through AppScreens.ar(eventId, title)
  composable(
      route = "${AppScreens.Ar.name}/{eventId}?title={title}",
      arguments =
          listOf(
              navArgument("eventId") { type = NavType.StringType },
              navArgument("title") {
                type = NavType.StringType
                defaultValue = ""
              },
          ),
  ) { backStackEntry ->
    val eventId = requireEventId(backStackEntry.arguments.textArgument("eventId"))
    val title = backStackEntry.arguments.textArgument("title")
    val navigator = ArNavigator(navController, backStackEntry)
    RequireSignedIn(navController, dataRepository) { firebaseUser ->
      // No map is offered from here: the event has no map screen to open yet.
      ArRoute(
          eventId = eventId,
          userId = firebaseUser.uid,
          dataRepository = dataRepository,
          title = title,
          onBack = navigator.onBack,
          onOpenMap = null,
      )
    }
  }
}
