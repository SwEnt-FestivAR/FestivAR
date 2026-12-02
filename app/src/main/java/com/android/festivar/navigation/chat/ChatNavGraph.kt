// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.chat

import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.android.festivar.model.datarepository.DataRepository
import com.android.festivar.navigation.AppScreens
import com.android.festivar.navigation.RequireSignedIn
import com.android.festivar.navigation.announcement.requireEventId
import com.android.festivar.ui.chat.overview.ChatsOverviewScreen
import com.android.festivar.ui.chat.overview.ChatsOverviewViewModel

/** The destinations of the chat feature. */
fun NavGraphBuilder.chatGraph(navController: NavHostController, dataRepository: DataRepository) {
  // Reached through AppScreens.chatsOverview(eventId). The route carries the id of the event whose
  // chats are shown.
  composable(
      route = "${AppScreens.ChatsOverview.name}/{eventId}",
      arguments = listOf(navArgument("eventId") { type = NavType.StringType }),
  ) { backStackEntry ->
    val eventId = requireEventId(backStackEntry)
    val navigator = ChatsOverviewNavigator(navController, backStackEntry)
    RequireSignedIn(navController, dataRepository) { firebaseUser ->
      // The create-chat and chat routes come with their screens, which are not on main yet.
      ChatsOverviewScreen(
          viewModel =
              viewModel { ChatsOverviewViewModel(eventId, dataRepository, firebaseUser.uid) },
          onBack = navigator.onBack,
          onCreateChat = {},
          onSelectChat = {},
      )
    }
  }
}
