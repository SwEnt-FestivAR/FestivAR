// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.chat

import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.android.festivar.model.datarepository.DataRepository
import com.android.festivar.navigation.AppScreens
import com.android.festivar.navigation.RequireSignedIn
import com.android.festivar.navigation.announcement.requireEventId
import com.android.festivar.ui.chat.ChatScreen
import com.android.festivar.ui.chat.ChatViewModel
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
      ChatsOverviewScreen(
          viewModel =
              viewModel { ChatsOverviewViewModel(eventId, dataRepository, firebaseUser.uid) },
          onBack = navigator.onBack,
          onCreateChat = {},
          onSelectChat = { chatId -> navController.navigate(AppScreens.chat(chatId)) },
      )
    }
  }

  // Reached through AppScreens.chat(chatId). The route carries the id of the chat being viewed.
  composable(
      route = "${AppScreens.Chat.name}/{chatId}",
      arguments = listOf(navArgument("chatId") { type = NavType.StringType }),
  ) { backStackEntry ->
    val chatId = requireChatId(backStackEntry)
    RequireSignedIn(navController, dataRepository) { firebaseUser ->
      ChatScreen(
          viewModel = viewModel { ChatViewModel(chatId, dataRepository, firebaseUser.uid) },
          onBack = { navController.popBackStack() },
      )
    }
  }
}

internal fun requireChatId(chatId: String?): String =
    requireNotNull(chatId) { "chatId argument is required" }

internal fun requireChatId(backStackEntry: NavBackStackEntry): String =
    requireChatId(backStackEntry.arguments?.getString("chatId"))
