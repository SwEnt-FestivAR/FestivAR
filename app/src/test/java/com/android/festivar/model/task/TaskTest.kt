// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.model.task

import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.model.user.User
import com.android.festivar.model.voicenote.VoiceNote
import java.time.Duration
import java.time.ZoneId
import java.time.ZonedDateTime
import junit.framework.TestCase.assertEquals
import junit.framework.TestCase.assertFalse
import junit.framework.TestCase.assertNull
import junit.framework.TestCase.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class TaskTest {

  // Messages of the `init` block of Task, in the order in which the rules are checked.
  private val taskIdMessage = "The taskId cannot be empty."
  private val eventIdMessage = "The eventId cannot be empty."
  private val titleMessage = "The title cannot be empty."
  private val maxAssignMessage = "maxAssign must be at least 1."
  private val tooManyAssigneesMessage = "maxAssign is lower than the number of assigned people."
  private val duplicateMessage = "A user is assigned twice."
  private val timeMessage = "endTime must not be before startTime."
  private val estimatedTimeMessage = "estimatedTime cannot be negative."

  private val start = ZonedDateTime.of(2026, 7, 1, 14, 0, 0, 0, ZoneId.of("Europe/Zurich"))

  /** Strings that are blank, so refused for taskId, eventId and title. */
  private val blankStrings = listOf("", " ", "   ", "\t", "\n", " \t\n ")

  /** Builds a list of [n] different users. */
  private fun users(n: Int): List<User> = (0 until n).map { User("user$it") }

  /** Checks that [build] throws an [IllegalArgumentException] with [expectedMessage]. */
  private fun assertInvalid(expectedMessage: String, build: () -> Task) {
    val exception = assertThrows(IllegalArgumentException::class.java) { build() }
    assertEquals(expectedMessage, exception.message)
  }

  // ---------------------------------------------------------------------------------------- //
  // Valid tasks
  // ---------------------------------------------------------------------------------------- //

  /**
   * Breaks if a task with only the required fields is refused or does not get the default values.
   */
  @Test
  fun init_succeeds_withOnlyRequiredFields() {
    val task = Task(ownerId = "owner-1", taskId = "t1", eventId = "e1", title = "Task")

    assertEquals("t1", task.taskId)
    assertEquals("e1", task.eventId)
    assertEquals("Task", task.title)
    assertEquals("", task.description)
    assertNull(task.startTime)
    assertNull(task.endTime)
    assertNull(task.estimatedTime)
    assertNull(task.location)
    assertEquals(Priority.NONE, task.priority)
    assertEquals(1, task.maxAssign)
    assertTrue(task.assignees.isEmpty())
    assertFalse(task.completed)
  }

  /**
   * Breaks if a task with every field set to a valid value is refused for one of the priorities.
   */
  @Test
  fun init_succeeds_withAllFieldsValid_forEveryPriority() {
    for (priority in Priority.entries) {
      val task =
          Task(
              ownerId = "owner-1",
              taskId = "t1",
              eventId = "e1",
              title = "Task",
              description = "Description",
              startTime = start,
              endTime = start.plusHours(2),
              estimatedTime = Duration.ofHours(1),
              location = Location("EPFL", GeoPosition(46.5191, 6.5668)),
              priority = priority,
              maxAssign = 3,
              assignees = users(3),
          )
      assertEquals(priority, task.priority)
      assertEquals(users(3), task.assignees)
    }
  }

  // ---------------------------------------------------------------------------------------- //
  // taskId, eventId and title
  // ---------------------------------------------------------------------------------------- //

  /** Breaks if a task with an empty or blank taskId is accepted. */
  @Test
  fun init_fails_whenTaskIdIsBlank() {
    for (blank in blankStrings) {
      assertInvalid(taskIdMessage) {
        Task(ownerId = "owner-1", taskId = blank, eventId = "e1", title = "Task")
      }
    }
  }

  /** Breaks if a task with an empty or blank eventId is accepted. */
  @Test
  fun init_fails_whenEventIdIsBlank() {
    for (blank in blankStrings) {
      assertInvalid(eventIdMessage) {
        Task(ownerId = "owner-1", taskId = "t1", eventId = blank, title = "Task")
      }
    }
  }

  /** Breaks if a task with an empty or blank title is accepted. */
  @Test
  fun init_fails_whenTitleIsBlank() {
    for (blank in blankStrings) {
      assertInvalid(titleMessage) {
        Task(ownerId = "owner-1", taskId = "t1", eventId = "e1", title = blank)
      }
    }
  }

  // ---------------------------------------------------------------------------------------- //
  // maxAssign and assignees
  // ---------------------------------------------------------------------------------------- //

  /** Breaks if a task with a maxAssign lower than 1 is accepted. */
  @Test
  fun init_fails_whenMaxAssignIsLowerThanOne() {
    for (maxAssign in (-100..0) + Int.MIN_VALUE) {
      assertInvalid(maxAssignMessage) {
        Task(
            ownerId = "owner-1",
            taskId = "t1",
            eventId = "e1",
            title = "Task",
            maxAssign = maxAssign,
        )
      }
    }
  }

  /** Breaks if a task with a maxAssign of at least 1 is refused or changes it. */
  @Test
  fun init_succeeds_whenMaxAssignIsAtLeastOne() {
    for (maxAssign in (1..100) + Int.MAX_VALUE) {
      val task =
          Task(
              ownerId = "owner-1",
              taskId = "t1",
              eventId = "e1",
              title = "Task",
              maxAssign = maxAssign,
          )
      assertEquals(maxAssign, task.maxAssign)
    }
  }

  /** Breaks if a task with more assignees than maxAssign is accepted. */
  @Test
  fun init_fails_whenMoreAssigneesThanMaxAssign() {
    for (maxAssign in 1..10) {
      for (size in maxAssign + 1..maxAssign + 5) {
        assertInvalid(tooManyAssigneesMessage) {
          Task(
              ownerId = "owner-1",
              taskId = "t1",
              eventId = "e1",
              title = "Task",
              maxAssign = maxAssign,
              assignees = users(size),
          )
        }
      }
    }
  }

  /** Breaks if a task with the same user assigned twice is accepted, wherever the duplicate is. */
  @Test
  fun init_fails_whenAUserIsAssignedTwice() {
    for (size in 1..10) {
      val distinctUsers = users(size)
      for (duplicated in distinctUsers) {
        for (position in 0..size) {
          val assignees = distinctUsers.toMutableList().apply { add(position, duplicated) }
          assertInvalid(duplicateMessage) {
            Task(
                ownerId = "owner-1",
                taskId = "t1",
                eventId = "e1",
                title = "Task",
                maxAssign = assignees.size,
                assignees = assignees,
            )
          }
        }
      }
    }
  }

  // ---------------------------------------------------------------------------------------- //
  // startTime and endTime
  // ---------------------------------------------------------------------------------------- //

  /** Breaks if a task with a null startTime or endTime is refused or changes the other one. */
  @Test
  fun init_succeeds_whenStartTimeOrEndTimeIsNull() {
    val times = listOf(null, start, start.minusYears(1), start.plusYears(1))
    for (startTime in times) {
      for (endTime in times) {
        if (startTime != null && endTime != null) continue
        val task =
            Task(
                ownerId = "owner-1",
                taskId = "t1",
                eventId = "e1",
                title = "Task",
                startTime = startTime,
                endTime = endTime,
            )
        assertEquals(startTime, task.startTime)
        assertEquals(endTime, task.endTime)
      }
    }
  }

  /** Breaks if a task whose endTime is equal to or after its startTime is refused. */
  @Test
  fun init_succeeds_whenEndTimeIsNotBeforeStartTime() {
    for (minutes in 0L..600L) {
      val task =
          Task(
              ownerId = "owner-1",
              taskId = "t1",
              eventId = "e1",
              title = "Task",
              startTime = start,
              endTime = start.plusMinutes(minutes),
          )
      assertEquals(start.plusMinutes(minutes), task.endTime)
    }
  }

  /**
   * Breaks if a task whose endTime is before its startTime, even by one nanosecond, is accepted.
   */
  @Test
  fun init_fails_whenEndTimeIsBeforeStartTime() {
    for (minutes in 1L..600L) {
      assertInvalid(timeMessage) {
        Task(
            ownerId = "owner-1",
            taskId = "t1",
            eventId = "e1",
            title = "Task",
            startTime = start,
            endTime = start.minusMinutes(minutes),
        )
      }
    }

    assertInvalid(timeMessage) {
      Task(
          ownerId = "owner-1",
          taskId = "t1",
          eventId = "e1",
          title = "Task",
          startTime = start,
          endTime = start.minusNanos(1),
      )
    }
  }

  /**
   * Breaks if the times are compared as clock readings: 13:30 in London is after 14:00 in Zurich.
   */
  @Test
  fun init_succeeds_whenEndTimeIsALaterInstantInAnotherZone() {
    val end = ZonedDateTime.of(2026, 7, 1, 13, 30, 0, 0, ZoneId.of("Europe/London"))
    val task =
        Task(
            taskId = "t1",
            eventId = "e1",
            title = "Task",
            startTime = start,
            endTime = end,
            ownerId = "owner-1",
        )
    assertEquals(end, task.endTime)
  }

  /**
   * Breaks if the times are compared as clock readings: 14:30 in Tokyo is before 14:00 in Zurich.
   */
  @Test
  fun init_fails_whenEndTimeIsAnEarlierInstantInAnotherZone() {
    val end = ZonedDateTime.of(2026, 7, 1, 14, 30, 0, 0, ZoneId.of("Asia/Tokyo"))
    assertInvalid(timeMessage) {
      Task(
          taskId = "t1",
          eventId = "e1",
          title = "Task",
          startTime = start,
          endTime = end,
          ownerId = "owner-1",
      )
    }
  }

  // ---------------------------------------------------------------------------------------- //
  // estimatedTime
  // ---------------------------------------------------------------------------------------- //

  /** Breaks if a task with a null, zero or positive estimatedTime is refused or changes it. */
  @Test
  fun init_succeeds_whenEstimatedTimeIsNullOrNotNegative() {
    val durations =
        listOf(null, Duration.ZERO, Duration.ofNanos(1)) + (1L..600L).map { Duration.ofMinutes(it) }
    for (duration in durations) {
      val task =
          Task(
              ownerId = "owner-1",
              taskId = "t1",
              eventId = "e1",
              title = "Task",
              estimatedTime = duration,
          )
      assertEquals(duration, task.estimatedTime)
    }
  }

  /** Breaks if a task with a negative estimatedTime is accepted. */
  @Test
  fun init_fails_whenEstimatedTimeIsNegative() {
    val durations = listOf(Duration.ofNanos(-1)) + (1L..600L).map { Duration.ofMinutes(-it) }
    for (duration in durations) {
      assertInvalid(estimatedTimeMessage) {
        Task(
            ownerId = "owner-1",
            taskId = "t1",
            eventId = "e1",
            title = "Task",
            estimatedTime = duration,
        )
      }
    }
  }

  // ---------------------------------------------------------------------------------------- //
  // Voice notes
  // ---------------------------------------------------------------------------------------- //

  private fun voiceNote(id: String) =
      VoiceNote(
          id,
          "https://example.com/$id.m4a",
          Duration.ofSeconds(5),
          start,
          listOf(0.25f, 0.5f, 1f),
      )

  private val ownedTask = Task(ownerId = "owner", taskId = "t1", eventId = "e1", title = "Task")

  /** Breaks if a task with an empty or blank ownerId is accepted. */
  @Test
  fun init_fails_whenOwnerIdIsBlank() {
    for (blank in blankStrings) {
      assertInvalid("The ownerId cannot be empty.") { ownedTask.copy(ownerId = blank) }
    }
  }

  /** Breaks if a user other than the owner can manage the voice note. */
  @Test
  fun canManageVoiceNote_isTrueOnlyForTheOwner() {
    assertTrue(ownedTask.canManageVoiceNote("owner"))
    assertFalse(ownedTask.canManageVoiceNote("someone"))
    assertFalse(ownedTask.canManageVoiceNote(""))
  }

  /** Breaks if attachVoiceNote does not return a task with the note, or changes the original. */
  @Test
  fun attachVoiceNote_returnsATaskHoldingTheNote() {
    val task = ownedTask.attachVoiceNote(voiceNote("a"), "owner")

    assertEquals(voiceNote("a"), task.voiceNote)
    assertNull(ownedTask.voiceNote)
  }

  /** Breaks if a second voice note can be attached to a task that already has one. */
  @Test
  fun attachVoiceNote_fails_whenTheTaskAlreadyHasOne() {
    val task = ownedTask.attachVoiceNote(voiceNote("a"), "owner")

    val exception =
        assertThrows(IllegalStateException::class.java) {
          task.attachVoiceNote(voiceNote("b"), "owner")
        }
    assertEquals("The task already has a voice note.", exception.message)
  }

  /** Breaks if a user other than the owner can attach a voice note. */
  @Test
  fun attachVoiceNote_fails_whenTheUserIsNotTheOwner() {
    val exception =
        assertThrows(SecurityException::class.java) {
          ownedTask.attachVoiceNote(voiceNote("a"), "someone")
        }
    assertEquals("Only the owner can attach a voice note.", exception.message)
  }

  /** Breaks if a new voice note cannot be attached once the first one is removed. */
  @Test
  fun attachVoiceNote_succeeds_afterTheNoteWasRemoved() {
    val task = ownedTask.attachVoiceNote(voiceNote("a"), "owner")

    val replaced = task.removeVoiceNote("owner").attachVoiceNote(voiceNote("b"), "owner")

    assertEquals(voiceNote("b"), replaced.voiceNote)
  }

  /** Breaks if removeVoiceNote returns a task that still has the note. */
  @Test
  fun removeVoiceNote_returnsATaskWithoutNote() {
    val task = ownedTask.attachVoiceNote(voiceNote("a"), "owner")

    assertNull(task.removeVoiceNote("owner").voiceNote)
  }

  /** Breaks if removeVoiceNote succeeds on a task without a voice note. */
  @Test
  fun removeVoiceNote_fails_whenTheTaskHasNone() {
    val exception =
        assertThrows(IllegalStateException::class.java) { ownedTask.removeVoiceNote("owner") }
    assertEquals("The task has no voice note.", exception.message)
  }

  /** Breaks if a user other than the owner can remove the voice note, or it leaves the task. */
  @Test
  fun removeVoiceNote_fails_whenTheUserIsNotTheOwner() {
    val task = ownedTask.attachVoiceNote(voiceNote("a"), "owner")

    val exception = assertThrows(SecurityException::class.java) { task.removeVoiceNote("someone") }
    assertEquals("Only the owner can remove a voice note.", exception.message)
    assertEquals(voiceNote("a"), task.voiceNote)
  }

  /** Breaks if completing a task or adding an assignee loses its voice note or owner. */
  @Test
  fun otherChanges_keepVoiceNoteAndOwner() {
    val task = ownedTask.copy(voiceNote = voiceNote("a"))

    for (changed in listOf(task.complete(), task.addAssignee(User("u1")))) {
      assertEquals(voiceNote("a"), changed.voiceNote)
      assertEquals("owner", changed.ownerId)
    }
  }

  // ---------------------------------------------------------------------------------------- //
  // copy goes through init
  // ---------------------------------------------------------------------------------------- //

  /** Breaks if copy() can create a task that breaks one of the init rules. */
  @Test
  fun copy_fails_whenTheCopyBreaksARule() {
    val task =
        Task(
            ownerId = "owner-1",
            taskId = "t1",
            eventId = "e1",
            title = "Task",
            startTime = start,
            endTime = start.plusHours(1),
            maxAssign = 2,
            assignees = users(2),
        )

    assertInvalid(taskIdMessage) { task.copy(taskId = "") }
    assertInvalid(eventIdMessage) { task.copy(eventId = "") }
    assertInvalid(titleMessage) { task.copy(title = " ") }
    assertInvalid(maxAssignMessage) { task.copy(maxAssign = 0) }
    assertInvalid(tooManyAssigneesMessage) { task.copy(maxAssign = 1) }
    assertInvalid(duplicateMessage) { task.copy(assignees = List(2) { User("same") }) }
    assertInvalid(timeMessage) { task.copy(endTime = start.minusHours(1)) }
    assertInvalid(estimatedTimeMessage) { task.copy(estimatedTime = Duration.ofHours(-1)) }
  }

  // **************************************************************************************//
  // complete, addAssignee and removeAssignee
  // **************************************************************************************//

  private val taskFullMessage = "The task is full."
  private val alreadyAssignedMessage = "This user is already assigned to the task."
  private val notAssignedMessage = "This user is not assigned to the task."

  /** A user that is never part of the lists built by [users]. */
  private val outsider = User("outsider")

  /** Sara Keller, with the uid "u1", to check that assignees are identified by their uid. */
  private val sara = User("u1", name = "Sara", surname = "Keller")

  /** Builds a valid task with every field set, so we can check that the functions keep them. */
  private fun taskWith(
      maxAssign: Int,
      assignees: List<User> = emptyList(),
  ): Task =
      Task(
          ownerId = "owner-1",
          taskId = "t1",
          eventId = "e1",
          title = "Task",
          description = "Description",
          startTime = start,
          endTime = start.plusHours(2),
          estimatedTime = Duration.ofHours(1),
          location = Location("EPFL", GeoPosition(46.5191, 6.5668)),
          priority = Priority.HIGH,
          maxAssign = maxAssign,
          assignees = assignees,
      )

  /** Checks that [block] throws an exception of class [type] with [expectedMessage]. */
  private fun <T : Throwable> assertThrowsWithMessage(
      type: Class<T>,
      expectedMessage: String,
      block: () -> Unit,
  ) {
    val exception = assertThrows(type) { block() }
    assertEquals(expectedMessage, exception.message)
  }

  // ---------------------------------------------------------------------------------------- //
  // complete
  // ---------------------------------------------------------------------------------------- //

  /** Breaks if complete does not return a completed copy, changes another field or the original. */
  @Test
  fun complete_returnsCompletedCopy_andKeepsOtherFields() {
    for (maxAssign in 1..10) {
      for (size in 0..maxAssign) {
        val task = taskWith(maxAssign = maxAssign, assignees = users(size))

        val completedTask = task.complete()

        assertTrue(completedTask.completed)
        assertEquals(task.copy(completed = true), completedTask)
        assertFalse(task.completed)
      }
    }
  }

  // ---------------------------------------------------------------------------------------- //
  // addAssignee
  // ---------------------------------------------------------------------------------------- //

  /**
   * Breaks if addAssignee does not add the user at the end with their time, changes another field
   * or the previous task.
   */
  @Test
  fun addAssignee_addsUsersOneByOne_untilTaskIsFull() {
    for (maxAssign in 1..10) {
      var task = taskWith(maxAssign = maxAssign)

      for ((i, user) in users(maxAssign).withIndex()) {
        val previous = task
        val at = start.plusMinutes(i.toLong())
        task = task.addAssignee(user, at)

        assertEquals(users(i + 1), task.assignees)
        assertEquals(
            previous.copy(assignees = users(i + 1), takenAt = previous.takenAt + (user.uid to at)),
            task,
        )
        assertEquals(users(i), previous.assignees)
      }
      assertEquals(maxAssign, task.assignees.size)
    }
  }

  /** Breaks if a user can be added to a full task, or the task changes. */
  @Test
  fun addAssignee_fails_whenTaskIsFull() {
    for (maxAssign in 1..10) {
      val task = taskWith(maxAssign = maxAssign, assignees = users(maxAssign))

      assertThrowsWithMessage(IllegalStateException::class.java, taskFullMessage) {
        task.addAssignee(outsider)
      }
      assertEquals(users(maxAssign), task.assignees) // The task is not modified.
    }
  }

  /**
   * Breaks if an assigned user can be added again to a task that is not full, or the task changes.
   */
  @Test
  fun addAssignee_fails_whenUserIsAlreadyAssigned() {
    for (maxAssign in 2..10) {
      for (size in 1 until maxAssign) { // Never full, so only the "already assigned" rule fails.
        val task = taskWith(maxAssign = maxAssign, assignees = users(size))

        for (user in task.assignees) {
          assertThrowsWithMessage(IllegalArgumentException::class.java, alreadyAssignedMessage) {
            task.addAssignee(user)
          }
        }
        assertEquals(users(size), task.assignees) // The task is not modified.
      }
    }
  }

  /** Breaks if a user equal to an assignee, as another object, can be added again. */
  @Test
  fun addAssignee_fails_whenAnEqualUserIsAlreadyAssigned() {
    val task = taskWith(maxAssign = 3, assignees = listOf(User("same")))

    assertThrowsWithMessage(IllegalArgumentException::class.java, alreadyAssignedMessage) {
      task.addAssignee(User("same"))
    }
  }

  /** Breaks if the already assigned check comes before the full check when both fail. */
  @Test
  fun addAssignee_fails_withTaskFull_whenFullAndUserAlreadyAssigned() {
    for (maxAssign in 1..10) {
      val task = taskWith(maxAssign = maxAssign, assignees = users(maxAssign))

      for (user in task.assignees) {
        assertThrowsWithMessage(IllegalStateException::class.java, taskFullMessage) {
          task.addAssignee(user)
        }
      }
    }
  }

  // ---------------------------------------------------------------------------------------- //
  // removeAssignee
  // ---------------------------------------------------------------------------------------- //

  /**
   * Breaks if removeAssignee removes another user, changes the order of the others, another field
   * or the original.
   */
  @Test
  fun removeAssignee_removesOnlyTheGivenUser() {
    for (size in 1..10) {
      val task = taskWith(maxAssign = size, assignees = users(size))

      for (user in task.assignees) {
        val result = task.removeAssignee(user.uid)

        assertEquals(users(size) - user, result.assignees) // Others kept, in the same order.
        assertFalse(result.assignees.contains(user))
        assertEquals(task.copy(assignees = users(size) - user), result) // Only assignees changed.
        assertEquals(users(size), task.assignees) // The original task is not modified.
      }
    }
  }

  /** Breaks if removeAssignee accepts a user who is not assigned, or the task changes. */
  @Test
  fun removeAssignee_fails_whenUserIsNotAssigned() {
    for (size in 0..10) {
      val task = taskWith(maxAssign = maxOf(size, 1), assignees = users(size))

      for (user in listOf(outsider, User("user$size"), User("user-1"))) {
        assertThrowsWithMessage(IllegalArgumentException::class.java, notAssignedMessage) {
          task.removeAssignee(user.uid)
        }
      }
      assertEquals(users(size), task.assignees) // The task is not modified.
    }
  }

  // ---------------------------------------------------------------------------------------- //
  // Assignees are identified by their uid, whatever their name or surname
  // ---------------------------------------------------------------------------------------- //

  /** Breaks if two assignees with the same uid but other names are accepted. */
  @Test
  fun init_fails_whenAUidIsAssignedTwice_withOtherNames() {
    assertInvalid(duplicateMessage) {
      Task(
          ownerId = "owner-1",
          taskId = "t1",
          eventId = "e1",
          title = "Task",
          maxAssign = 2,
          assignees = listOf(sara, User("u1")),
      )
    }
  }

  /** Breaks if addAssignee accepts a user whose uid is already assigned, with other names. */
  @Test
  fun addAssignee_fails_whenAnAssigneeHasTheSameUid() {
    val task = taskWith(maxAssign = 3, assignees = listOf(sara))

    assertThrowsWithMessage(IllegalArgumentException::class.java, alreadyAssignedMessage) {
      task.addAssignee(User("u1"))
    }
    assertEquals(listOf(sara), task.assignees) // The task is not modified.
  }

  /** Breaks if removeAssignee misses the assignee with the given uid because of their names. */
  @Test
  fun removeAssignee_removesTheAssigneeWithTheGivenUid() {
    val assignees = listOf(User("user0"), sara, User("user1"))
    val task = taskWith(maxAssign = 3, assignees = assignees)

    val result = task.removeAssignee("u1")

    assertEquals(task.copy(assignees = listOf(User("user0"), User("user1"))), result)
    assertEquals(assignees, task.assignees) // The original task is not modified.
  }

  // ---------------------------------------------------------------------------------------- //
  // takenAt: when each assignee took the task
  // ---------------------------------------------------------------------------------------- //

  /** Breaks if addAssignee forgets the time it is given, or files it under another uid. */
  @Test
  fun addAssigneeRecordsWhenTheUserTookIt() {
    val taken =
        taskWith(maxAssign = 2).addAssignee(sara, start).addAssignee(outsider, start.plusHours(1))

    assertEquals(mapOf(sara.uid to start, outsider.uid to start.plusHours(1)), taken.takenAt)
  }

  /** Breaks if addAssignee records no time, or a fixed one, when none is given. */
  @Test
  fun addAssigneeDefaultsToNow() {
    val before = ZonedDateTime.now()
    val taken = taskWith(maxAssign = 1).addAssignee(outsider).takenAt.getValue(outsider.uid)
    val after = ZonedDateTime.now()

    assertFalse(taken.isBefore(before))
    assertFalse(taken.isAfter(after))
    assertTrue(Duration.between(taken, ZonedDateTime.now()).seconds < 5)
  }

  /** Breaks if removeAssignee keeps the time of a user who gave the task back. */
  @Test
  fun removeAssigneeForgetsWhenTheUserTookIt() {
    val task = taskWith(maxAssign = 2).addAssignee(sara, start).addAssignee(outsider, start)

    val result = task.removeAssignee(sara.uid)

    assertEquals(mapOf(outsider.uid to start), result.takenAt)
    assertEquals(setOf(sara.uid, outsider.uid), task.takenAt.keys) // The original is not modified.
  }

  /** Breaks if a task can say when someone took it who is not assigned to it. */
  @Test
  fun takenAtOfAnUnassignedUserIsRefused() {
    assertInvalid("takenAt names a user who is not assigned.") {
      taskWith(maxAssign = 1, assignees = listOf(sara)).copy(takenAt = mapOf(outsider.uid to start))
    }
  }

  // ---------------------------------------------------------------------------------------- //
  // spot: where the task sits on the venue plan
  // ---------------------------------------------------------------------------------------- //

  /** Breaks if a task gets a spot by default, so every task would show on the map. */
  @Test
  fun aTaskWithoutSpotHasNone() {
    assertNull(taskWith(maxAssign = 1).spot)
  }

  /** Breaks if copy loses the spot or the spot is not stored. */
  @Test
  fun copyWithASpotKeepsIt() {
    val spot = TaskSpot.at(2.5, -7.0)

    assertEquals(spot, taskWith(maxAssign = 1).copy(spot = spot).spot)
  }

  /** Breaks if taking or completing a task drops its pin. */
  @Test
  fun addAssigneeAndCompleteKeepTheSpot() {
    val task = taskWith(maxAssign = 1).copy(spot = TaskSpot.onStructure("stage"))

    assertEquals(task.spot, task.addAssignee(outsider).spot)
    assertEquals(task.spot, task.complete().spot)
  }
}
