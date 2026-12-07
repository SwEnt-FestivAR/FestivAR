// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.event.role

import com.android.festivar.model.event.role.Permission.CAN_ASSIGN_TASK
import com.android.festivar.model.event.role.Permission.CAN_CREATE_ANNOUNCEMENT
import com.android.festivar.model.event.role.Permission.CAN_CREATE_CHAT
import com.android.festivar.model.event.role.Permission.CAN_CREATE_TASK
import com.android.festivar.model.event.role.Permission.CAN_DELETE_ANNOUNCEMENT
import com.android.festivar.model.event.role.Permission.CAN_DELETE_OWN_ANNOUNCEMENT
import com.android.festivar.model.event.role.Permission.CAN_DELETE_OWN_TASK
import com.android.festivar.model.event.role.Permission.CAN_DELETE_TASK
import com.android.festivar.model.event.role.Permission.CAN_EDIT_ANNOUNCEMENT
import com.android.festivar.model.event.role.Permission.CAN_EDIT_EVENT
import com.android.festivar.model.event.role.Permission.CAN_EDIT_OWN_ANNOUNCEMENT
import com.android.festivar.model.event.role.Permission.CAN_EDIT_OWN_TASK
import com.android.festivar.model.event.role.Permission.CAN_EDIT_TASK
import com.android.festivar.model.event.role.Permission.CAN_KICK_MEMBER
import com.android.festivar.model.event.role.Permission.CAN_MANAGE_ROLES
import com.android.festivar.model.event.role.Permission.CAN_MARK_TAKEN_TASK_DONE
import com.android.festivar.model.event.role.Permission.CAN_SEE_ANNOUNCEMENT
import com.android.festivar.model.event.role.Permission.CAN_SEE_CHAT
import com.android.festivar.model.event.role.Permission.CAN_SEE_MEMBERS
import com.android.festivar.model.event.role.Permission.CAN_SEE_TASK
import com.android.festivar.model.event.role.Permission.CAN_TAKE_TASK
import com.android.festivar.model.event.role.Role.ADMIN
import com.android.festivar.model.event.role.Role.OWNER
import com.android.festivar.model.event.role.Role.STAFF
import com.android.festivar.model.event.role.Role.STAFF_MANAGER
import com.android.festivar.model.event.role.Role.TEAM_LEAD
import com.android.festivar.model.event.role.Role.VISITOR
import org.junit.Assert.assertEquals
import org.junit.Test

class RoleTest {

  /** Every role, from the lowest to the highest. Each one must strictly dominate the previous. */
  private val rolesFromLowest = listOf(VISITOR, STAFF, TEAM_LEAD, STAFF_MANAGER, ADMIN, OWNER)

  /** The rank of [role] in [rolesFromLowest], written independently of [Role.dominates]. */
  private fun rank(role: Role): Int = rolesFromLowest.indexOf(role)

  // ---------------------------------------------------------------------------------------- //
  // Permissions of each role
  // ---------------------------------------------------------------------------------------- //

  /** The expected permissions of every role, written here as the specification of the roles. */
  private val expectedPermissions: Map<Role, Set<Permission>> = run {
    val visitor = setOf(CAN_SEE_ANNOUNCEMENT)
    // Seeing the members starts at STAFF on purpose: a visitor cannot see who is in the event.
    // Seeing the chats too: they are for the staff, not for the visitors.
    val staff =
        visitor +
            setOf(
                CAN_SEE_TASK,
                CAN_TAKE_TASK,
                CAN_MARK_TAKEN_TASK_DONE,
                CAN_SEE_MEMBERS,
                CAN_SEE_CHAT,
            )
    // Creating tasks starts at TEAM_LEAD on purpose: the staff only take and complete them.
    val teamLead =
        staff +
            setOf(
                CAN_EDIT_OWN_TASK,
                CAN_DELETE_OWN_TASK,
                CAN_CREATE_TASK,
                CAN_EDIT_TASK,
                CAN_DELETE_TASK,
                CAN_ASSIGN_TASK,
                CAN_EDIT_OWN_ANNOUNCEMENT,
                CAN_DELETE_OWN_ANNOUNCEMENT,
                CAN_CREATE_ANNOUNCEMENT,
            )
    // Creating chats starts at STAFF_MANAGER on purpose: the team leads only write in them.
    val staffManager =
        teamLead +
            setOf(
                CAN_EDIT_ANNOUNCEMENT,
                CAN_DELETE_ANNOUNCEMENT,
                CAN_EDIT_EVENT,
                CAN_MANAGE_ROLES,
                CAN_CREATE_CHAT,
            )
    val admin = staffManager + CAN_KICK_MEMBER
    mapOf(
        VISITOR to visitor,
        STAFF to staff,
        TEAM_LEAD to teamLead,
        STAFF_MANAGER to staffManager,
        ADMIN to admin,
        OWNER to Permission.entries.toSet(),
    )
  }

  /** Breaks if a permission is added to or removed from a role, or if a role is added. */
  @Test
  fun everyRoleHasExactlyItsExpectedPermissions() {
    assertEquals(Role.entries.toSet(), expectedPermissions.keys)
    for (role in Role.entries) {
      val expected = expectedPermissions.getValue(role)

      assertEquals("Permissions of $role", expected, role.permissions)
      for (permission in Permission.entries) {
        assertEquals(
            "$role has $permission",
            permission in expected,
            role.hasPermission(permission),
        )
      }
    }
  }

  // ---------------------------------------------------------------------------------------- //
  // dominates and comparable
  // ---------------------------------------------------------------------------------------- //

  /**
   * Breaks if a role does not dominate exactly the roles below it, or dominates itself or a role
   * above it.
   */
  @Test
  fun aRoleDominatesExactlyTheRolesBelowIt() {
    assertEquals(Role.entries.toSet(), rolesFromLowest.toSet())
    for (role in Role.entries) {
      for (that in Role.entries) {
        assertEquals("$role dominates $that", rank(role) > rank(that), role.dominates(that))
      }
    }
  }

  /** Breaks if two different roles are not comparable, or a role is comparable with itself. */
  @Test
  fun everyTwoDifferentRolesAreComparable() {
    for (role in Role.entries) {
      for (that in Role.entries) {
        assertEquals("$role comparable to $that", role != that, role.comparable(that))
      }
    }
  }

  // ---------------------------------------------------------------------------------------- //
  // canManageTo and canKick
  // ---------------------------------------------------------------------------------------- //

  /**
   * Breaks if canManageTo allows a role without CAN_MANAGE_ROLES or not strictly above both roles.
   */
  @Test
  fun canManageToNeedsThePermissionAndToBeAboveBothRoles() {
    val managers = setOf(STAFF_MANAGER, ADMIN, OWNER)
    for (manager in Role.entries) {
      for (from in Role.entries) {
        for (to in Role.entries) {
          val expected =
              manager in managers && rank(manager) > rank(from) && rank(manager) > rank(to)

          assertEquals("$manager manages $from to $to", expected, manager.canManageTo(from, to))
        }
      }
    }
  }

  /**
   * Breaks if canKick allows a role without CAN_KICK_MEMBER or not strictly above the member's
   * role.
   */
  @Test
  fun canKickNeedsThePermissionAndToBeAboveTheRole() {
    val kickers = setOf(ADMIN, OWNER)
    for (kicker in Role.entries) {
      for (that in Role.entries) {
        val expected = kicker in kickers && rank(kicker) > rank(that)

        assertEquals("$kicker kicks $that", expected, kicker.canKick(that))
      }
    }
  }

  /**
   * Breaks if canHoldTasks is true for a role that cannot both see and take tasks, or false
   * otherwise.
   */
  @Test
  fun canHoldTasksNeedsToSeeAndTakeTasks() {
    for (role in Role.entries) {
      val expected = role.hasPermission(CAN_SEE_TASK) && role.hasPermission(CAN_TAKE_TASK)

      assertEquals("$role holds tasks", expected, role.canHoldTasks)
    }
    assertEquals(listOf(VISITOR), Role.entries.filterNot { it.canHoldTasks })
  }
}
