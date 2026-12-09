// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.event

import com.android.festivar.model.event.role.Role
import com.android.festivar.model.offline.PendingChange
import com.android.festivar.model.offline.PendingChangeKind
import com.android.festivar.model.offline.PendingChangesStore
import com.android.festivar.model.task.TaskAction
import com.android.festivar.model.task.TaskActionType
import java.io.File
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Under Robolectric, since the store turns the changes into the JSON of Android. */
@RunWith(RobolectricTestRunner::class)
class MemberActionTest {
  @get:Rule val folder = TemporaryFolder()

  private val kick = MemberAction(MemberActionType.KICK, "e1", "alice", "bob")
  private val changeRole =
      MemberAction(MemberActionType.CHANGE_ROLE, "e1", "alice", "bob", Role.VISITOR)

  /**
   * Breaks if an action is not kept as an action of its own collection, or comes back changed from
   * its pending change.
   */
  @Test
  fun everyAction_comesBackFromItsPendingChange() {
    for (action in listOf(kick, changeRole)) {
      val change = action.toPendingChange()

      assertEquals(MEMBER_ACTIONS_COLLECTION, change.collection)
      assertEquals(PendingChangeKind.ACTION, change.kind)
      assertEquals(null, change.baseData)
      assertEquals(action, MemberAction.fromPendingChange(change))
    }
  }

  /** Breaks if two actions on one member share a document of the store, which would merge them. */
  @Test
  fun twoActionsOnOneMember_areTwoDocuments() {
    val first = kick.toPendingChange()
    val second = kick.toPendingChange()

    assertEquals(first.id, first.documentId)
    assertNotEquals(first.documentId, second.documentId)
  }

  /** Breaks if an action, or the role it gives, does not survive a restart of the app. */
  @Test
  fun anAction_survivesARestart() = runTest {
    val file = File(folder.root, "pending.json")
    PendingChangesStore(file, UnconfinedTestDispatcher()).apply {
      add(kick.toPendingChange())
      add(changeRole.toPendingChange())
    }

    val restored = PendingChangesStore(file, UnconfinedTestDispatcher()).waitingMemberActions()

    assertEquals(listOf(kick, changeRole), restored)
  }

  /** Breaks if a change of role can be kept without its role, or a kick with one. */
  @Test
  fun onlyAChangeOfRole_holdsTheRole() {
    assertThrows(IllegalArgumentException::class.java) {
      MemberAction(MemberActionType.CHANGE_ROLE, "e1", "alice", "bob")
    }
    assertThrows(IllegalArgumentException::class.java) {
      MemberAction(MemberActionType.KICK, "e1", "alice", "bob", Role.STAFF)
    }
  }

  /** Breaks if a change that does not keep a valid action on a member is read as one. */
  @Test
  fun fromPendingChange_refusesAChangeThatIsNotAnAction() {
    val change = changeRole.toPendingChange()
    val invalid =
        listOf(
            change.copy(collection = "events"),
            change.copy(kind = PendingChangeKind.EDIT),
            change.copy(data = change.data - "actorId"),
            change.copy(data = change.data + ("eventId" to 3L)),
            change.copy(data = change.data + ("type" to "LEAVE")),
            change.copy(data = change.data + ("role" to 2L)),
            change.copy(data = change.data + ("role" to "KING")),
        )

    for (it in invalid) {
      assertThrows(IllegalArgumentException::class.java) { MemberAction.fromPendingChange(it) }
    }
  }

  /** Breaks if the waiting actions on members leave out one, add another change or lose order. */
  @Test
  fun waitingMemberActions_areTheActionsOnMembersInOrder() = runTest {
    val store = PendingChangesStore()
    store.add(changeRole.toPendingChange())
    store.add(TaskAction(TaskActionType.TAKE, "t1", "alice").toPendingChange())
    store.add(kick.toPendingChange())

    assertEquals(listOf(changeRole, kick), store.waitingMemberActions())
  }

  /** Breaks if an action is not seen as waiting on its event, or is seen on another event. */
  @Test
  fun isMemberActionWaitingOn_seesOnlyTheActionsOfTheEvent() = runTest {
    val store = PendingChangesStore()
    store.add(
        PendingChange(
            id = "c1",
            collection = "events",
            documentId = "e2",
            kind = PendingChangeKind.EDIT,
            data = mapOf("eventId" to "e2"),
        )
    )
    assertFalse(store.isMemberActionWaitingOn("e2"))

    store.add(kick.toPendingChange())

    assertTrue(store.isMemberActionWaitingOn("e1"))
    assertFalse(store.isMemberActionWaitingOn("e2"))
  }
}
