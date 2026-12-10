// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Gemini <noreply@google.com>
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
import com.android.festivar.ui.chat.create.CreateChatScreen
import com.android.festivar.ui.chat.create.CreateChatViewModel
import com.android.festivar.ui.chat.details.ChatDetailsScreen
import com.android.festivar.ui.chat.details.ChatDetailsViewModel
import com.android.festivar.ui.chat.edit.EditChatScreen
import com.android.festivar.ui.chat.edit.EditChatViewModel
import com.android.festivar.ui.chat.mychats.MyChatsScreen
import com.android.festivar.ui.chat.mychats.MyChatsViewModel
import com.android.festivar.ui.chat.overview.ChatsOverviewScreen
import com.android.festivar.ui.chat.overview.ChatsOverviewViewModel
import com.android.festivar.ui.task.details.VoiceNoteServices

/** The destinations of the chat feature. */
fun NavGraphBuilder.chatGraph(
    navController: NavHostController,
    dataRepository: DataRepository,
    voiceNoteServices: () -> VoiceNoteServices? = { null },
) {
  // Every event the signed-in user can chat in. Its tab on the bottom bar opens it.
  composable(AppScreens.MyChats.name) { backStackEntry ->
    val navigator = MyChatsNavigator(navController, backStackEntry)
    RequireSignedIn(navController, dataRepository) { firebaseUser ->
      MyChatsScreen(
          viewModel =
              viewModel(key = firebaseUser.uid) {
                MyChatsViewModel(dataRepository, firebaseUser.uid)
              },
          onSelectEvent = navigator.onSelectEvent,
      )
    }
  }

  // Reached through AppScreens.chatsOverview(eventId). The route carries the id of the event whose
  // chats are shown.
  composable(
      route = "${AppScreens.ChatsOverview.name}/{eventId}",
      arguments = listOf(navArgument("eventId") { type = NavType.StringType }),
  ) { backStackEntry ->
    val eventId = requireNonBlankChatEventId(requireEventId(backStackEntry))
    val navigator = ChatsOverviewNavigator(navController, backStackEntry, eventId)
    RequireSignedIn(navController, dataRepository) { firebaseUser ->
      ChatsOverviewScreen(
          viewModel =
              viewModel { ChatsOverviewViewModel(eventId, dataRepository, firebaseUser.uid) },
          onBack = navigator.onBack,
          onCreateChat = { navigator.onCreateChat(eventId) },
          onSelectChat = navigator.onSelectChat,
      )
    }
  }

  // Reached through AppScreens.chat(eventId, chatId), which carries both authorization IDs.
  composable(
      route = "${AppScreens.Chat.name}/{eventId}/{chatId}",
      arguments =
          listOf(
              navArgument("eventId") { type = NavType.StringType },
              navArgument("chatId") { type = NavType.StringType },
          ),
  ) { backStackEntry ->
    val eventId = requireNonBlankChatEventId(requireEventId(backStackEntry))
    val chatId = requireChatId(backStackEntry)
    RequireSignedIn(navController, dataRepository) { firebaseUser ->
      ChatScreen(
          viewModel =
              viewModel {
                ChatViewModel(
                    eventId,
                    chatId,
                    dataRepository,
                    firebaseUser.uid,
                    voiceNoteServices = voiceNoteServices(),
                )
              },
          onBack = {
            if (navController.currentBackStackEntry == backStackEntry) {
              navController.popBackStack()
            }
          },
          onOpenChatDetails = {
            if (navController.currentBackStackEntry == backStackEntry) {
              navController.navigate(AppScreens.chatDetails(eventId, chatId)) {
                launchSingleTop = true
              }
            }
          },
      )
    }
  }

  composable(
      route = "${AppScreens.ChatDetails.name}/{eventId}/{chatId}",
      arguments =
          listOf(
              navArgument("eventId") { type = NavType.StringType },
              navArgument("chatId") { type = NavType.StringType },
          ),
  ) { backStackEntry ->
    val eventId = requireNonBlankChatEventId(requireEventId(backStackEntry))
    val chatId = requireChatId(backStackEntry)
    val navigator = ChatDetailsNavigator(navController, backStackEntry, eventId)
    RequireSignedIn(navController, dataRepository) { firebaseUser ->
      ChatDetailsScreen(
          viewModel =
              viewModel(key = "$chatId:${firebaseUser.uid}") {
                ChatDetailsViewModel(chatId, dataRepository, firebaseUser.uid)
              },
          onBack = navigator.onBack,
          onEditChat = navigator.onEditChat,
          onChatDeleted = navigator.onChatDeleted,
      )
    }
  }

  composable(
      route = "${AppScreens.CreateChat.name}/{eventId}",
      arguments = listOf(navArgument("eventId") { type = NavType.StringType }),
  ) { backStackEntry ->
    val eventId = requireNonBlankChatEventId(requireEventId(backStackEntry))
    val navigator = CreateChatNavigator(navController, backStackEntry)
    RequireSignedIn(navController, dataRepository) { firebaseUser ->
      CreateChatScreen(
          viewModel =
              viewModel(key = "$eventId:${firebaseUser.uid}") {
                CreateChatViewModel(eventId, firebaseUser.uid, dataRepository)
              },
          onBack = navigator.onBack,
          onChatCreated = navigator.onChatCreated,
      )
    }
  }

  composable(
      route = "${AppScreens.EditChat.name}/{chatId}",
      arguments = listOf(navArgument("chatId") { type = NavType.StringType }),
  ) { backStackEntry ->
    val chatId = requireChatId(backStackEntry)
    val navigator = EditChatNavigator(navController, backStackEntry)
    RequireSignedIn(navController, dataRepository) { firebaseUser ->
      EditChatScreen(
          viewModel =
              viewModel(key = "$chatId:${firebaseUser.uid}") {
                EditChatViewModel(chatId, firebaseUser.uid, dataRepository)
              },
          onBack = navigator.onBack,
          onChatSaved = navigator.onChatSaved,
      )
    }
  }
}

internal fun requireChatId(chatId: String?): String =
    requireNotNull(chatId) { "chatId argument is required" }

internal fun requireChatId(backStackEntry: NavBackStackEntry): String =
    requireChatId(backStackEntry.arguments?.getString("chatId"))

/** Returns a non-blank [eventId] or rejects an invalid chat route. */
internal fun requireNonBlankChatEventId(eventId: String): String {
  require(eventId.isNotBlank()) { "eventId must not be blank" }
  return eventId
}
