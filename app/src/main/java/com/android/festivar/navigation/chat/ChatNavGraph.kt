// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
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
import com.android.festivar.ui.chat.create.CreateChatScreen
import com.android.festivar.ui.chat.create.CreateChatViewModel
import com.android.festivar.ui.chat.overview.ChatsOverviewScreen
import com.android.festivar.ui.chat.overview.ChatsOverviewViewModel

/** The destinations linking an event's chat overview to chat creation. */
fun NavGraphBuilder.chatGraph(
    navController: NavHostController,
    dataRepository: DataRepository,
) {
  composable(
      route = "${AppScreens.ChatsOverview.name}/{eventId}",
      arguments = listOf(navArgument("eventId") { type = NavType.StringType }),
  ) { backStackEntry ->
    val eventId =
        requireNotNull(backStackEntry.arguments?.getString("eventId")) {
          "eventId argument is required"
        }
    require(eventId.isNotBlank()) { "eventId must not be blank" }
    val navigator = ChatsNavigator(navController)
    RequireSignedIn(navController, dataRepository) { firebaseUser ->
      ChatsOverviewScreen(
          viewModel =
              viewModel(key = "$eventId:${firebaseUser.uid}") {
                ChatsOverviewViewModel(eventId, dataRepository, firebaseUser.uid)
              },
          onBack = navigator.onBack,
          onCreateChat = { navigator.onCreateChat(eventId) },
      )
    }
  }
  composable(
      route = "${AppScreens.CreateChat.name}/{eventId}",
      arguments = listOf(navArgument("eventId") { type = NavType.StringType }),
  ) { backStackEntry ->
    val eventId =
        requireNotNull(backStackEntry.arguments?.getString("eventId")) {
          "eventId argument is required"
        }
    require(eventId.isNotBlank()) { "eventId must not be blank" }
    val navigator = ChatsNavigator(navController)
    RequireSignedIn(navController, dataRepository) { firebaseUser ->
      CreateChatScreen(
          viewModel =
              viewModel(key = "$eventId:${firebaseUser.uid}") {
                CreateChatViewModel(eventId, firebaseUser.uid, dataRepository)
              },
          onBack = navigator.onBack,
          onChatCreated = navigator.onBack,
      )
    }
  }
}
