// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.map.placedobject

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.FirebaseEmulatorSetup
import com.android.festivar.model.firestore.NotCachedException
import com.android.festivar.model.map.geometry.LocalPosition
import com.android.festivar.whileOffline
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.firestore
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** How long a test waits for the snapshot listener to see a change, in milliseconds. */
private const val LISTENER_TIMEOUT_MS = 10_000L

@RunWith(AndroidJUnit4::class)
class PlacedObjectsRepositoryFirebaseTest {
  private lateinit var repository: PlacedObjectsRepositoryFirebase
  private val eventId = "event-test-${UUID.randomUUID()}"
  private val otherEventId = "event-test-${UUID.randomUUID()}"

  private val stage =
      PlacedObject(
          objectId = "o1",
          eventId = eventId,
          name = "Main stage",
          kind = PlacedObjectKind.STAGE,
          position = LocalPosition(12.5, -4.0),
          widthMeters = 20.0,
          depthMeters = 10.0,
          heightMeters = 6.0,
          rotationDegrees = 45.0,
      )
  private val tent = stage.copy(objectId = "o2", name = "Tent", kind = PlacedObjectKind.TENT)

  @Before
  fun setUp() {
    FirebaseEmulatorSetup.configure()
    runBlocking { Firebase.auth.signInAnonymously().await() }
    repository = PlacedObjectsRepositoryFirebase(Firebase.firestore)
  }

  @After
  fun tearDown() {
    runBlocking {
      for (event in listOf(eventId, otherEventId)) {
        val objects =
            Firebase.firestore
                .collection(MAP_CONTENTS_COLLECTION_PATH)
                .document(event)
                .collection(PLACED_OBJECTS_COLLECTION_PATH)
                .get()
                .await()
        for (document in objects.documents) document.reference.delete().await()
      }
      Firebase.auth.signOut()
    }
  }

  /** Breaks if an added object is not stored at its path or loses a field on the way back. */
  @Test
  fun addObject_thenGetObjectsReturnsIt() = runBlocking {
    repository.addObject(stage)
    repository.addObject(tent)

    assertEquals(setOf(stage, tent), repository.getObjects(eventId).toSet())
  }

  /** Breaks if editObject does not overwrite the stored object. */
  @Test
  fun editObject_replacesTheObject() = runBlocking {
    repository.addObject(stage)
    val moved = stage.copy(position = LocalPosition(1.0, 2.0), rotationDegrees = 90.0)

    repository.editObject(moved)

    assertEquals(listOf(moved), repository.getObjects(eventId))
  }

  /** Breaks if the area of an object is lost when it is stored or moved to another area. */
  @Test
  fun editObject_movesTheObjectToAnotherArea() = runBlocking {
    repository.addObject(stage.copy(areaId = "hall"))

    repository.editObject(stage.copy(areaId = "courtyard"))

    assertEquals(listOf(stage.copy(areaId = "courtyard")), repository.getObjects(eventId))
  }

  /**
   * Breaks if an object moved back to the default area keeps its old area: an update keeps the
   * fields it is not given, and the default area writes no field.
   */
  @Test
  fun editObject_movesTheObjectBackToTheDefaultArea() = runBlocking {
    repository.addObject(stage.copy(areaId = "hall"))

    repository.editObject(stage)

    assertEquals(listOf(stage), repository.getObjects(eventId))
  }

  /** Breaks if deleteObject leaves the object stored or removes another one. */
  @Test
  fun deleteObject_removesOnlyThatObject() = runBlocking {
    repository.addObject(stage)
    repository.addObject(tent)

    repository.deleteObject(eventId, stage.objectId)

    assertEquals(listOf(tent), repository.getObjects(eventId))
  }

  /** Breaks if adding an object whose identifier exists in its event is accepted. */
  @Test
  fun addObject_rejectsDuplicateId() {
    runBlocking { repository.addObject(stage) }

    assertThrows(IllegalArgumentException::class.java) {
      runBlocking { repository.addObject(stage.copy(name = "Copy")) }
    }
  }

  /** Breaks if editing an absent object creates it instead of throwing. */
  @Test
  fun editObject_rejectsAbsentObject() {
    assertThrows(NoSuchElementException::class.java) {
      runBlocking { repository.editObject(stage) }
    }
  }

  /** Breaks if deleting an absent object does not throw NoSuchElementException. */
  @Test
  fun deleteObject_rejectsAbsentObject() {
    assertThrows(NoSuchElementException::class.java) {
      runBlocking { repository.deleteObject(eventId, stage.objectId) }
    }
  }

  /** Breaks if the objects of two events share one collection. */
  @Test
  fun getObjects_keepsTwoEventsApart() = runBlocking {
    val otherStage = stage.copy(eventId = otherEventId)
    repository.addObject(stage)
    repository.addObject(otherStage)

    assertEquals(listOf(otherStage), repository.getObjects(otherEventId))
  }

  /** Breaks if an unreadable document hides the readable ones. */
  @Test
  fun getObjects_skipsUnreadableDocument() = runBlocking {
    repository.addObject(stage)
    Firebase.firestore
        .collection(MAP_CONTENTS_COLLECTION_PATH)
        .document(eventId)
        .collection(PLACED_OBJECTS_COLLECTION_PATH)
        .document("corrupt")
        .set(mapOf("name" to 42))
        .await()

    assertEquals(listOf(stage), repository.getObjects(eventId))
  }

  /** Breaks if observeObjects misses an add, an edit or a delete. */
  @Test
  fun observeObjects_seesAddEditAndDelete() = runBlocking {
    val emissions = Channel<List<PlacedObject>>(Channel.UNLIMITED)
    val job =
        launch(Dispatchers.Default) {
          repository.observeObjects(eventId).collect { emissions.send(it) }
        }
    val moved = stage.copy(position = LocalPosition(3.0, 3.0))

    try {
      emissions.awaitList(emptyList())
      repository.addObject(stage)
      emissions.awaitList(listOf(stage))
      repository.editObject(moved)
      emissions.awaitList(listOf(moved))
      repository.deleteObject(eventId, stage.objectId)
      emissions.awaitList(emptyList())
    } finally {
      job.cancel()
    }
  }

  /** Breaks if the objects of an event read online cannot be read again offline. */
  @Test
  fun getObjects_offline_returnsTheObjectsReadBefore() = runBlocking {
    repository.addObject(stage)
    repository.getObjects(eventId)

    assertEquals(listOf(stage), whileOffline { repository.getObjects(eventId) })
  }

  /** Breaks if the objects of an event never read are shown offline as an empty site. */
  @Test
  fun getObjects_offline_throwsNotCachedForAnEventNeverRead() {
    runBlocking {
      whileOffline {
        assertThrows(NotCachedException::class.java) {
          runBlocking { repository.getObjects(otherEventId) }
        }
      }
    }
  }

  /**
   * Waits until the listener emits [expected]. Firestore may emit the same list twice, once for the
   * local write and once when the emulator confirms it, so other lists are passed over.
   */
  private suspend fun Channel<List<PlacedObject>>.awaitList(expected: List<PlacedObject>) {
    withTimeout(LISTENER_TIMEOUT_MS) {
      while (receive() != expected) {
        // Keep reading until the expected list arrives.
      }
    }
  }
}
