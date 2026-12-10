// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.task

import com.android.festivar.model.offline.PendingChange
import com.android.festivar.model.offline.PendingChangeKind
import com.android.festivar.model.offline.PendingChangesStore
import com.android.festivar.model.offline.sameValues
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
class TaskActionTest {
  @get:Rule val folder = TemporaryFolder()

  private val take = TaskAction(TaskActionType.TAKE, "t1", "alice")
  private val creation =
      TaskAction(
          TaskActionType.CREATE,
          "t2",
          "bob",
          Task(taskId = "t2", eventId = "e1", title = "Clean up", ownerId = "bob").toStoredData(),
      )

  /**
   * Breaks if an action is not kept as an action of its own collection, or comes back changed from
   * its pending change.
   */
  @Test
  fun everyAction_comesBackFromItsPendingChange() {
    val actions =
        listOf(
            take,
            TaskAction(TaskActionType.GIVE_BACK, "t1", "alice"),
            TaskAction(TaskActionType.MARK_DONE, "t1", "alice"),
            creation,
        )

    for (action in actions) {
      val change = action.toPendingChange()

      assertEquals(TASK_ACTIONS_COLLECTION, change.collection)
      assertEquals(PendingChangeKind.ACTION, change.kind)
      assertEquals(null, change.baseData)
      assertEquals(action, TaskAction.fromPendingChange(change))
    }
  }

  /** Breaks if two actions on one task share a document of the store, which would merge them. */
  @Test
  fun twoActionsOnOneTask_areTwoDocuments() {
    val first = take.toPendingChange()
    val second = take.toPendingChange()

    assertEquals(first.id, first.documentId)
    assertNotEquals(first.documentId, second.documentId)
  }

  /**
   * Breaks if a created task survives a restart without its fields, or another action with some.
   */
  @Test
  fun anAction_survivesARestart() = runTest {
    val file = File(folder.root, "pending.json")
    PendingChangesStore(file, UnconfinedTestDispatcher()).apply {
      add(take.toPendingChange())
      add(creation.toPendingChange())
    }

    val restored =
        PendingChangesStore(file, UnconfinedTestDispatcher()).changes.value.map {
          TaskAction.fromPendingChange(it)
        }

    assertEquals(take, restored[0])
    assertEquals(creation.copy(task = restored[1].task), restored[1])
    // A whole number comes back as a Long after a restart, so the fields are compared as values.
    assertTrue(sameValues(creation.task, restored[1].task))
  }

  /** Breaks if a creation can be kept without its task, or another action with a task. */
  @Test
  fun onlyACreation_holdsTheTask() {
    assertThrows(IllegalArgumentException::class.java) {
      TaskAction(TaskActionType.CREATE, "t2", "bob")
    }
    assertThrows(IllegalArgumentException::class.java) {
      TaskAction(TaskActionType.TAKE, "t1", "alice", mapOf("title" to "Clean up"))
    }
  }

  /** Breaks if a change that does not keep a valid action is read as one. */
  @Test
  fun fromPendingChange_refusesAChangeThatIsNotAnAction() {
    val change = take.toPendingChange()
    val invalid =
        listOf(
            change.copy(collection = TASK_COLLECTION_PATH),
            change.copy(kind = PendingChangeKind.EDIT),
            change.copy(data = change.data - "userId"),
            change.copy(data = change.data + ("taskId" to 3L)),
            change.copy(data = change.data + ("task" to "Clean up")),
        )

    for (it in invalid) {
      assertThrows(IllegalArgumentException::class.java) { TaskAction.fromPendingChange(it) }
    }
  }

  /** Breaks if an action is not seen as waiting on its task, or is seen on another task. */
  @Test
  fun isActionWaitingOn_seesOnlyTheActionsOfTheTask() = runTest {
    val store = PendingChangesStore()
    store.add(
        PendingChange(
            id = "c1",
            collection = TASK_COLLECTION_PATH,
            documentId = "t3",
            kind = PendingChangeKind.EDIT,
            data = mapOf("taskId" to "t3"),
        )
    )
    assertFalse(store.isActionWaitingOn("t3"))

    store.add(take.toPendingChange())

    assertTrue(store.isActionWaitingOn("t1"))
    assertFalse(store.isActionWaitingOn("t2"))
    assertFalse(store.isActionWaitingOn("t3"))
  }
}
