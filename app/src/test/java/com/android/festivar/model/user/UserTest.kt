// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.model.user

import junit.framework.TestCase.assertEquals
import junit.framework.TestCase.assertTrue
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class UserTest {

  private val uidMessage = "The uid cannot be empty."
  private val blankEventIdMessage = "A joined event id cannot be empty."
  private val duplicateEventMessage = "A joined event is duplicated."

  /** Breaks if a user with only a uid is refused or does not get the default values. */
  @Test
  fun init_succeeds_withOnlyRequiredFields() {
    val user = User("u1")

    assertEquals("u1", user.uid)
    assertEquals("", user.name)
    assertEquals("", user.surname)
    assertEquals("", user.email)
    assertTrue(user.joinedEvents.isEmpty())
    assertTrue(user.tasksAssigned.isEmpty())
  }

  /** Breaks if a user with every field set is refused or loses a field. */
  @Test
  fun init_succeeds_withAllFields() {
    val user =
        User(
            "u1",
            name = "Sara",
            surname = "Keller",
            email = "sara@example.com",
            joinedEvents = listOf("e1", "e2"),
            tasksAssigned = listOf("t1", "t2"),
        )

    assertEquals("Sara", user.name)
    assertEquals("Keller", user.surname)
    assertEquals("sara@example.com", user.email)
    assertEquals(listOf("e1", "e2"), user.joinedEvents)
    assertEquals(listOf("t1", "t2"), user.tasksAssigned)
  }

  /** Breaks if two users with the same uid but other data are equal. */
  @Test
  fun usersWithTheSameUidButOtherDataAreNotEqual() {
    val sara =
        User(
            "u1",
            name = "Sara",
            surname = "Keller",
            email = "sara@example.com",
            joinedEvents = listOf("e1"),
            tasksAssigned = listOf("t1"),
        )

    assertNotEquals(sara, User("u1"))
    assertNotEquals(sara, sara.copy(name = "Sarah"))
    assertNotEquals(sara, sara.copy(surname = "Muller"))
    assertNotEquals(sara, sara.copy(email = "sarah@example.com"))
    assertNotEquals(sara, sara.copy(joinedEvents = listOf("e2")))
    assertNotEquals(sara, sara.copy(tasksAssigned = listOf("t2")))
  }

  /** Breaks if a user with an empty or blank uid is accepted. */
  @Test
  fun init_fails_whenUidIsBlank() {
    for (blank in listOf("", " ", "\t", "\n")) {
      assertInvalid(uidMessage) { User(blank) }
    }
  }

  /** Breaks if a user with a blank joined event id is accepted. */
  @Test
  fun init_fails_whenJoinedEventIdIsBlank() {
    assertInvalid(blankEventIdMessage) { User("u1", joinedEvents = listOf("e1", " ")) }
  }

  /** Breaks if a user with the same joined event twice is accepted. */
  @Test
  fun init_fails_whenJoinedEventIsDuplicated() {
    assertInvalid(duplicateEventMessage) { User("u1", joinedEvents = listOf("e1", "e1")) }
  }

  /** Breaks if a user with a blank assigned task id is accepted. */
  @Test
  fun init_fails_whenAssignedTaskIdIsBlank() {
    assertInvalid("An assigned task id cannot be empty.") {
      User("u1", tasksAssigned = listOf("t1", " "))
    }
  }

  /** Breaks if a user with the same assigned task twice is accepted. */
  @Test
  fun init_fails_whenAssignedTaskIsDuplicated() {
    assertInvalid("An assigned task is duplicated.") {
      User("u1", tasksAssigned = listOf("t1", "t1"))
    }
  }

  /** Breaks if copy() can create a user that breaks one of the init rules. */
  @Test
  fun copy_fails_whenTheCopyBreaksARule() {
    val user = User("u1", joinedEvents = listOf("e1"))

    assertInvalid(uidMessage) { user.copy(uid = "") }
    assertInvalid(blankEventIdMessage) { user.copy(joinedEvents = listOf("")) }
    assertInvalid(duplicateEventMessage) { user.copy(joinedEvents = listOf("e1", "e1")) }
    assertInvalid("An assigned task id cannot be empty.") { user.copy(tasksAssigned = listOf("")) }
    assertInvalid("An assigned task is duplicated.") {
      user.copy(tasksAssigned = listOf("t1", "t1"))
    }
  }

  /**
   * Breaks if addJoinedEvent does not add the event at the end, changes another field or the
   * original.
   */
  @Test
  fun addJoinedEvent_returnsCopyAndPreservesOtherFields() {
    val user = User("u1", name = "Sara", surname = "Keller", joinedEvents = listOf("e1"))

    val result = user.addJoinedEvent("e2")

    assertEquals(user.copy(joinedEvents = listOf("e1", "e2")), result)
    assertEquals(listOf("e1"), user.joinedEvents)
  }

  /** Breaks if addJoinedEvent accepts an event the user already joined. */
  @Test
  fun addJoinedEvent_fails_whenEventIsAlreadyJoined() {
    val user = User("u1", joinedEvents = listOf("e1"))

    assertInvalid("This event is already joined by the user.") { user.addJoinedEvent("e1") }
  }

  /** Breaks if addJoinedEvent accepts a blank event id. */
  @Test
  fun addJoinedEvent_fails_whenEventIdIsBlank() {
    val user = User("u1")

    assertInvalid(blankEventIdMessage) { user.addJoinedEvent(" ") }
  }

  /**
   * Breaks if addAssignedTask does not add the task at the end, changes another field or the
   * original.
   */
  @Test
  fun addAssignedTask_returnsCopyAndPreservesOtherFields() {
    val user =
        User(
            "u1",
            name = "Sara",
            email = "sara@example.com",
            joinedEvents = listOf("e1"),
            tasksAssigned = listOf("t1"),
        )

    val result = user.addAssignedTask("t2")

    assertEquals(user.copy(tasksAssigned = listOf("t1", "t2")), result)
    assertEquals(listOf("t1"), user.tasksAssigned)
  }

  /** Breaks if addAssignedTask accepts a task already assigned to the user. */
  @Test
  fun addAssignedTask_fails_whenTaskIsAlreadyAssigned() {
    val user = User("u1", tasksAssigned = listOf("t1"))

    assertInvalid("This task is already assigned to the user.") { user.addAssignedTask("t1") }
  }

  /** Breaks if addAssignedTask accepts a blank task id. */
  @Test
  fun addAssignedTask_fails_whenTaskIdIsBlank() {
    val user = User("u1")

    assertInvalid("An assigned task id cannot be empty.") { user.addAssignedTask(" ") }
  }

  /** Breaks if removeJoinedEvent removes another event, changes another field or the original. */
  @Test
  fun removeJoinedEvent_returnsCopyAndPreservesOtherFields() {
    val user = User("u1", name = "Sara", joinedEvents = listOf("e1", "e2"))

    val result = user.removeJoinedEvent("e1")

    assertEquals(user.copy(joinedEvents = listOf("e2")), result)
    assertEquals(listOf("e1", "e2"), user.joinedEvents)
  }

  /** Breaks if removeJoinedEvent accepts an event the user has not joined. */
  @Test
  fun removeJoinedEvent_fails_whenEventIsNotJoined() {
    val user = User("u1", joinedEvents = listOf("e1"))

    assertInvalid("This event has not been joined by the user.") { user.removeJoinedEvent("e2") }
  }

  /** Breaks if removeAssignedTask removes another task, changes another field or the original. */
  @Test
  fun removeAssignedTask_returnsCopyAndPreservesOtherFields() {
    val user = User("u1", tasksAssigned = listOf("t1", "t2"))

    val result = user.removeAssignedTask("t1")

    assertEquals(user.copy(tasksAssigned = listOf("t2")), result)
    assertEquals(listOf("t1", "t2"), user.tasksAssigned)
  }

  /** Breaks if removeAssignedTask accepts a task not assigned to the user. */
  @Test
  fun removeAssignedTask_fails_whenTaskIsNotAssigned() {
    val user = User("u1", tasksAssigned = listOf("t1"))

    assertInvalid("This task is not assigned to the user.") { user.removeAssignedTask("t2") }
  }

  private fun assertInvalid(expectedMessage: String, build: () -> User) {
    val exception = assertThrows(IllegalArgumentException::class.java) { build() }
    assertEquals(expectedMessage, exception.message)
  }
}
