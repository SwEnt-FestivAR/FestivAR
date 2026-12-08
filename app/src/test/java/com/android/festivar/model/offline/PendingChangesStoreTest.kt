// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.offline

import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Under Robolectric, since `org.json` is the one of Android. */
@RunWith(RobolectricTestRunner::class)
class PendingChangesStoreTest {
  @get:Rule val folder = TemporaryFolder()

  private val edit =
      PendingChange(
          id = "c1",
          collection = "tasks",
          documentId = "t1",
          kind = PendingChangeKind.EDIT,
          data = mapOf("title" to "New title"),
          baseData = mapOf("title" to "Old title"),
      )
  private val create =
      PendingChange(
          id = "c2",
          collection = "tasks",
          documentId = "t2",
          kind = PendingChangeKind.CREATE,
          data = mapOf("title" to "Created"),
      )

  private fun fileStore(name: String = "pending.json") =
      PendingChangesStore(File(folder.root, name), UnconfinedTestDispatcher())

  /** Breaks if the changes are not kept, or not in the order they were made. */
  @Test
  fun add_keepsTheChangesInOrder() = runTest {
    val store = PendingChangesStore()

    store.add(edit)
    store.add(create)

    assertEquals(listOf(edit, create), store.changes.value)
  }

  /**
   * Breaks if a later change of a waiting document is kept apart, or loses the place, the kind or
   * the base data of the one waiting.
   */
  @Test
  fun add_mergesALaterChangeIntoTheOneWaiting() = runTest {
    val store = PendingChangesStore()
    store.add(edit)
    store.add(create)

    store.add(
        edit.copy(
            id = "c3",
            data = mapOf("title" to "Newer title"),
            baseData = mapOf("title" to "New title"),
        )
    )

    assertEquals(
        listOf(edit.copy(data = mapOf("title" to "Newer title")), create),
        store.changes.value,
    )
  }

  /** Breaks if an edit of a document created offline turns it into an edit. */
  @Test
  fun add_keepsADocumentCreatedOfflineACreate() = runTest {
    val store = PendingChangesStore()
    store.add(create)

    store.add(edit.copy(id = "c3", documentId = create.documentId))

    assertEquals(listOf(create.copy(data = edit.data)), store.changes.value)
  }

  /** Breaks if two documents of the same id in two collections are merged. */
  @Test
  fun add_keepsTheSameIdOfTwoCollectionsApart() = runTest {
    val store = PendingChangesStore()
    val event = edit.copy(id = "c3", collection = "events")

    store.add(edit)
    store.add(event)

    assertEquals(listOf(edit, event), store.changes.value)
  }

  /** Breaks if remove forgets another change, or keeps the removed one. */
  @Test
  fun remove_forgetsOnlyThatChange() = runTest {
    val store = PendingChangesStore()
    store.add(edit)
    store.add(create)

    store.remove(edit)

    assertEquals(listOf(create), store.changes.value)
  }

  /** Breaks if a change merged into the one being sent is lost when the sent one is removed. */
  @Test
  fun remove_keepsAChangeMergedSinceItWasRead() = runTest {
    val store = PendingChangesStore()
    store.add(edit)
    val sent = store.changes.value.single()
    store.add(edit.copy(id = "c3", data = mapOf("title" to "Newer title")))

    store.remove(sent)

    assertEquals(listOf(edit.copy(data = mapOf("title" to "Newer title"))), store.changes.value)
  }

  /** Breaks if markApplied keeps the written change, or forgets another one. */
  @Test
  fun markApplied_forgetsOnlyThatChange() = runTest {
    val store = PendingChangesStore()
    store.add(edit)
    store.add(create)

    store.markApplied(edit)

    assertEquals(listOf(create), store.changes.value)
  }

  /**
   * Breaks if an edit merged while the one waiting was written is lost, or is still compared with
   * the document as it was before the written change.
   */
  @Test
  fun markApplied_keepsAMergedEditAsAnEditOfTheWrittenData() = runTest {
    val store = PendingChangesStore()
    store.add(edit)
    val sent = store.changes.value.single()
    store.add(edit.copy(id = "c3", data = mapOf("title" to "Newer title")))

    store.markApplied(sent)

    assertEquals(
        listOf(edit.copy(data = mapOf("title" to "Newer title"), baseData = sent.data)),
        store.changes.value,
    )
  }

  /** Breaks if a document created offline and changed while it was written is created again. */
  @Test
  fun markApplied_turnsAMergedCreateIntoAnEditOfTheCreatedData() = runTest {
    val store = PendingChangesStore()
    store.add(create)
    val sent = store.changes.value.single()
    store.add(
        create.copy(id = "c3", kind = PendingChangeKind.EDIT, data = mapOf("title" to "Edited"))
    )

    store.markApplied(sent)

    assertEquals(
        listOf(
            create.copy(
                kind = PendingChangeKind.EDIT,
                data = mapOf("title" to "Edited"),
                baseData = sent.data,
            )
        ),
        store.changes.value,
    )
  }

  /** Breaks if isWaiting misses a waiting change, or sees one of another document. */
  @Test
  fun isWaiting_tellsWhetherTheDocumentHasAChangeWaiting() = runTest {
    val store = PendingChangesStore()
    store.add(edit)

    assertTrue(store.isWaiting("tasks", "t1"))
    assertFalse(store.isWaiting("tasks", "t2"))
    assertFalse(store.isWaiting("events", "t1"))
  }

  /** Breaks if the changes kept in the file are lost when the app restarts. */
  @Test
  fun aNewStoreOnTheSameFileReadsTheChangesBack() = runTest {
    val data =
        mapOf(
            "title" to "Task",
            "completed" to true,
            "maxAssign" to 2L,
            "latitude" to 46.5,
            "startTime" to null,
            "assignees" to listOf("u1", "u2"),
            "spot" to mapOf("structureId" to "s1", "x" to 1.5),
        )
    fileStore().apply {
      add(edit.copy(data = data))
      add(create)
    }

    assertEquals(listOf(edit.copy(data = data), create), fileStore().changes.value)
  }

  /** Breaks if a removed change comes back when the app restarts. */
  @Test
  fun aRemovedChangeIsNotReadBack() = runTest {
    fileStore().apply {
      add(edit)
      add(create)
      remove(edit)
    }

    assertEquals(listOf(create), fileStore().changes.value)
  }

  /**
   * Breaks if the numbers are not read back as Firestore returns them: a whole number as a Long, a
   * decimal one as a Double.
   */
  @Test
  fun theNumbersAreReadBackAsLongOrDouble() = runTest {
    fileStore()
        .add(
            edit.copy(
                data =
                    mapOf(
                        "int" to 3,
                        "short" to 4.toShort(),
                        "byte" to 5.toByte(),
                        "whole" to 2.0,
                        "decimal" to 2.5,
                        "float" to 1.5f,
                    )
            )
        )

    assertEquals(
        mapOf(
            "int" to 3L,
            "short" to 4L,
            "byte" to 5L,
            "whole" to 2L,
            "decimal" to 2.5,
            "float" to 1.5,
        ),
        fileStore().changes.value.single().data,
    )
  }

  /** Breaks if a store starts with changes when nothing was ever kept. */
  @Test
  fun aStoreWithoutAFileYetStartsEmpty() {
    assertTrue(fileStore().changes.value.isEmpty())
  }

  /** Breaks if an unreadable file stops the app from starting. */
  @Test
  fun anUnreadableFileStartsEmpty() {
    File(folder.root, "pending.json").writeText("not json")

    assertTrue(fileStore().changes.value.isEmpty())
  }

  /** Breaks if a file that cannot be opened stops the app from starting. */
  @Test
  fun aFileThatCannotBeOpenedStartsEmpty() {
    // A folder in its place exists but cannot be read as a file.
    File(folder.root, "pending.json").mkdir()

    assertTrue(fileStore().changes.value.isEmpty())
  }

  /** Breaks if a file with a change of an unknown kind stops the app from starting. */
  @Test
  fun aFileWithAnUnknownKindStartsEmpty() {
    File(folder.root, "pending.json")
        .writeText(
            """[{"id":"c1","collection":"tasks","documentId":"t1","kind":"MOVE","data":{},"baseData":null}]"""
        )

    assertTrue(fileStore().changes.value.isEmpty())
  }

  /** Breaks if a file whose data is not an object stops the app from starting. */
  @Test
  fun aFileWithDataThatIsNotAnObjectStartsEmpty() {
    File(folder.root, "pending.json")
        .writeText(
            """[{"id":"c1","collection":"tasks","documentId":"t1","kind":"EDIT","data":[1],"baseData":null}]"""
        )

    assertTrue(fileStore().changes.value.isEmpty())
  }

  /** Breaks if a map whose keys are not strings is accepted, though JSON cannot keep it. */
  @Test
  fun add_refusesAMapWhoseKeysAreNotStrings() = runTest {
    val store = PendingChangesStore()

    assertThrows(IllegalArgumentException::class.java) {
      runBlocking { store.add(edit.copy(data = mapOf("takenAt" to mapOf(1 to "u1")))) }
    }
    assertTrue(store.changes.value.isEmpty())
  }

  /** Breaks if a store kept in memory accepts a value that the file would refuse. */
  @Test
  fun add_refusesAValueThatCannotBeKeptAlsoInMemory() = runTest {
    val store = PendingChangesStore()

    assertThrows(IllegalArgumentException::class.java) {
      runBlocking { store.add(edit.copy(data = mapOf("date" to Any()))) }
    }
    assertTrue(store.changes.value.isEmpty())
  }

  /** Breaks if a value that JSON cannot keep is accepted, or keeps the change anyway. */
  @Test
  fun add_refusesAValueThatCannotBeKept() = runTest {
    val store = fileStore()

    assertThrows(IllegalArgumentException::class.java) {
      runBlocking { store.add(edit.copy(data = mapOf("date" to Any()))) }
    }
    assertTrue(store.changes.value.isEmpty())
    assertTrue(fileStore().changes.value.isEmpty())
  }
}
