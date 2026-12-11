// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Gemini <noreply@google.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Fable 5.1 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation

import java.net.URLEncoder

// This enum defines the different screens in the app, used for navigation purposes.
// Screens without their real implementation yet show a placeholder in the navigation graph
enum class AppScreens {
  Login,
  ForgotPassword,
  SignUp,
  TaskOverview,
  EventsOverview,
  Profile,
  JoinEvent,
  EventDetails,
  EditEvent,
  EventMap,
  EventLocation,
  CreateEvent,
  CreateTask,
  CreateAnnouncement,
  AnnouncementDetails,
  EditAnnouncement,
  AnnouncementFeed,
  TaskDetails,
  EditTask,
  TaskMap,
  TaskLocation,
  MyTasks,
  ChatsOverview,
  Chat,
  CreateChat,
  EditChat,
  ChatDetails,
  MyChats,
  Ar;

  companion object {
    fun eventDetails(eventId: String) = "${EventDetails.name}/$eventId"

    fun editEvent(eventId: String) = "${EditEvent.name}/$eventId"

    fun eventMap(eventId: String) = "${EventMap.name}/$eventId"

    fun eventLocation(eventId: String) = "${EventLocation.name}/$eventId"

    fun taskDetails(taskId: String, from: TaskOrigin = TaskOrigin.EVENT) =
        "${TaskDetails.name}/$taskId?from=${from.name}"

    fun taskOverview(eventId: String) = "${TaskOverview.name}/$eventId"

    fun createTask(eventId: String) = "${CreateTask.name}/$eventId"

    fun editTask(taskId: String) = "${EditTask.name}/$taskId"

    fun taskMap(taskId: String) = "${TaskMap.name}/$taskId"

    fun taskLocation(taskId: String) = "${TaskLocation.name}/$taskId"

    fun createAnnouncement(eventId: String) = "${CreateAnnouncement.name}/$eventId"

    fun announcementDetails(eventId: String, announcementId: String) =
        "${AnnouncementDetails.name}/$eventId/$announcementId"

    fun editAnnouncement(eventId: String, announcementId: String) =
        "${EditAnnouncement.name}/$eventId/$announcementId"

    fun announcementFeed(eventId: String) = "${AnnouncementFeed.name}/$eventId"

    fun chatsOverview(eventId: String) = "${ChatsOverview.name}/$eventId"

    fun chat(eventId: String, chatId: String) = "${Chat.name}/$eventId/$chatId"

    fun createChat(eventId: String) = "${CreateChat.name}/$eventId"

    fun chatDetails(eventId: String, chatId: String) = "${ChatDetails.name}/$eventId/$chatId"

    fun editChat(chatId: String) = "${EditChat.name}/$chatId"

    /**
     * The AR view of the event [eventId]. [title], the name of the event, is shown at the top of
     * the view; it is encoded, since a name can hold any character.
     */
    fun ar(eventId: String, title: String) =
        "${Ar.name}/$eventId?title=${URLEncoder.encode(title, "UTF-8").replace("+", "%20")}"
  }
}

/** Where a task's details were opened from; it decides the selected tab of the bottom bar. */
enum class TaskOrigin {
  EVENT,
  MY_TASKS,
}
