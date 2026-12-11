// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

class AppScreensTest {
  /**
   * Breaks if a task opened from an event stops carrying its origin, so the bar loses the badge.
   */
  @Test
  fun taskDetailsDefaultsToTheEventOrigin() {
    assertEquals("TaskDetails/t1?from=EVENT", AppScreens.taskDetails("t1"))
  }

  /** Breaks if the My tasks origin is dropped from the route, so the bar selects Events instead. */
  @Test
  fun taskDetailsFromMyTasksCarriesTheMyTasksOrigin() {
    assertEquals(
        "TaskDetails/t1?from=MY_TASKS",
        AppScreens.taskDetails("t1", TaskOrigin.MY_TASKS),
    )
  }

  /** Breaks if the task map route loses the task id that its screen reads. */
  @Test
  fun taskMapCarriesTheTaskId() {
    assertEquals("TaskMap/t1", AppScreens.taskMap("t1"))
  }

  /** Breaks if the event map route loses the event id that its screen reads. */
  @Test
  fun eventMapCarriesTheEventId() {
    assertEquals("EventMap/e1", AppScreens.eventMap("e1"))
  }

  /** Breaks if the event position route loses the event id that its screen reads. */
  @Test
  fun eventLocationCarriesTheEventId() {
    assertEquals("EventLocation/e1", AppScreens.eventLocation("e1"))
  }

  /**
   * Breaks if the chats overview route drops the event id or names another screen than the graph.
   */
  @Test
  fun chatsOverviewCarriesTheEventId() {
    assertEquals("ChatsOverview/e1", AppScreens.chatsOverview("e1"))
  }

  /** Breaks if the edit chat route drops the chat id or names another screen than the graph. */
  @Test
  fun editChatCarriesTheChatId() {
    assertEquals("EditChat/c1", AppScreens.editChat("c1"))
  }

  /** Breaks if the AR route loses the event or the title its view shows. */
  @Test
  fun arCarriesTheEventAndItsTitle() {
    assertEquals("Ar/e1?title=Balelec", AppScreens.ar("e1", "Balelec"))
  }

  /**
   * Breaks if a title is put in the route as it is: a space, an ampersand or a slash in the name of
   * an event would cut the route or be read as another argument.
   */
  @Test
  fun arEncodesTheTitle() {
    assertEquals(
        "Ar/e1?title=F%C3%AAte%20de%20l%27Asso%20%26%20co%2F2026",
        AppScreens.ar("e1", "Fête de l'Asso & co/2026"),
    )
  }
}
