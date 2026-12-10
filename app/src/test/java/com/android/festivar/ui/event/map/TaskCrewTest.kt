// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event.map

import com.android.festivar.model.task.Task
import com.android.festivar.model.user.UNKNOWN_NAME
import com.android.festivar.model.user.User
import org.junit.Assert.assertEquals
import org.junit.Test

/** Unit tests of what a row of the task sheet says about who is on its task. */
class TaskCrewTest {
  private val sami = User(uid = "sami", name = "Sami", surname = "Kabbaj")
  private val lea = User(uid = "lea", name = "Lea", surname = "Martin")

  private fun crewOf(maxAssign: Int, vararg assignees: User) =
      taskCrew(
          Task(
              taskId = "task",
              eventId = "event",
              title = "Task",
              maxAssign = maxAssign,
              assignees = assignees.toList(),
              ownerId = "owner",
          )
      )

  /** Breaks if a task with no assignee is counted or names someone. */
  @Test
  fun taskWithoutAssignee_hasNobody() {
    assertEquals(TaskCrew.Nobody, crewOf(maxAssign = 1))
    assertEquals(TaskCrew.Nobody, crewOf(maxAssign = 3))
  }

  /** Breaks if the person of a task for one is not named by first name and initial. */
  @Test
  fun taskOfOnePerson_namesThem() {
    assertEquals(TaskCrew.With("Sami K."), crewOf(maxAssign = 1, sami))
  }

  /** Breaks if a task needing several people names the first one instead of counting. */
  @Test
  fun taskOfSeveralPeople_countsThemEvenWithOneAssignee() {
    assertEquals(TaskCrew.Count(1, 4), crewOf(maxAssign = 4, sami))
    assertEquals(TaskCrew.Count(2, 3), crewOf(maxAssign = 3, sami, lea))
  }

  /** Breaks if a missing first name or surname leaves a stray space or dot in the name. */
  @Test
  fun personWithHalfAName_isNamedByThatHalf() {
    assertEquals(TaskCrew.With("Sami"), crewOf(maxAssign = 1, sami.copy(surname = "")))
    assertEquals(TaskCrew.With("Kabbaj"), crewOf(maxAssign = 1, sami.copy(name = "")))
  }

  /** Breaks if the placeholder of a missing name is shown or abbreviated as a name. */
  @Test
  fun unknownPartOfAName_isNotShown() {
    assertEquals(TaskCrew.With("Sami"), crewOf(maxAssign = 1, sami.copy(surname = UNKNOWN_NAME)))
    assertEquals(
        TaskCrew.Count(1, 1),
        crewOf(maxAssign = 1, sami.copy(name = UNKNOWN_NAME, surname = UNKNOWN_NAME)),
    )
  }

  /** Breaks if a person without any name gives a "with" followed by nothing. */
  @Test
  fun personWithoutName_isCounted() {
    assertEquals(TaskCrew.Count(1, 1), crewOf(maxAssign = 1, User(uid = "anonymous")))
  }
}
