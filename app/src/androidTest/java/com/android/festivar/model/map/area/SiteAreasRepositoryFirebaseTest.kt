// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.map.area

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.FirebaseEmulatorSetup
import com.android.festivar.model.map.placedobject.MAP_CONTENTS_COLLECTION_PATH
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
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
class SiteAreasRepositoryFirebaseTest {
  private lateinit var repository: SiteAreasRepositoryFirebase
  private val eventId = "event-test-${UUID.randomUUID()}"
  private val otherEventId = "event-test-${UUID.randomUUID()}"

  private val hall = SiteArea(areaId = "a1", eventId = eventId, name = "Main hall")
  private val courtyard = SiteArea(areaId = "a2", eventId = eventId, name = "Courtyard")

  private fun areasOf(event: String) =
      Firebase.firestore
          .collection(MAP_CONTENTS_COLLECTION_PATH)
          .document(event)
          .collection(SITE_AREAS_COLLECTION_PATH)

  @Before
  fun setUp() {
    FirebaseEmulatorSetup.configure()
    runBlocking { Firebase.auth.signInAnonymously().await() }
    repository = SiteAreasRepositoryFirebase(Firebase.firestore)
  }

  @After
  fun tearDown() {
    runBlocking {
      for (event in listOf(eventId, otherEventId)) {
        for (document in areasOf(event).get().await().documents) document.reference.delete().await()
      }
      Firebase.auth.signOut()
    }
  }

  /** Breaks if an added area is not stored at its path or loses a field on the way back. */
  @Test
  fun addArea_thenGetAreasReturnsIt() = runBlocking {
    repository.addArea(hall)
    repository.addArea(courtyard)

    assertEquals(setOf(hall, courtyard), repository.getAreas(eventId).toSet())
  }

  /** Breaks if renameArea does not store the new name. */
  @Test
  fun renameArea_storesTheNewName() = runBlocking {
    repository.addArea(hall)

    repository.renameArea(eventId, hall.areaId, "Ballroom")

    assertEquals(listOf(hall.copy(name = "Ballroom")), repository.getAreas(eventId))
  }

  /** Breaks if deleteArea leaves the area stored or removes another one. */
  @Test
  fun deleteArea_removesOnlyThatArea() = runBlocking {
    repository.addArea(hall)
    repository.addArea(courtyard)

    repository.deleteArea(eventId, hall.areaId)

    assertEquals(listOf(courtyard), repository.getAreas(eventId))
  }

  /** Breaks if adding an area whose identifier exists in its event is accepted. */
  @Test
  fun addArea_rejectsDuplicateId() {
    runBlocking { repository.addArea(hall) }

    assertThrows(IllegalArgumentException::class.java) {
      runBlocking { repository.addArea(hall.copy(name = "Copy")) }
    }
  }

  /** Breaks if renaming or deleting an absent area writes instead of throwing. */
  @Test
  fun renameAndDeleteArea_rejectAbsentArea() {
    assertThrows(NoSuchElementException::class.java) {
      runBlocking { repository.renameArea(eventId, hall.areaId, "Ballroom") }
    }
    assertThrows(NoSuchElementException::class.java) {
      runBlocking { repository.deleteArea(eventId, hall.areaId) }
    }
    assertEquals(emptyList<SiteArea>(), runBlocking { repository.getAreas(eventId) })
  }

  /** Breaks if the areas of two events share one collection. */
  @Test
  fun getAreas_keepsTwoEventsApart() = runBlocking {
    val otherHall = hall.copy(eventId = otherEventId)
    repository.addArea(hall)
    repository.addArea(otherHall)

    assertEquals(listOf(otherHall), repository.getAreas(otherEventId))
  }

  /** Breaks if an unreadable document hides the readable ones. */
  @Test
  fun getAreas_skipsUnreadableDocument() = runBlocking {
    repository.addArea(hall)
    areasOf(eventId).document("corrupt").set(mapOf("name" to 42)).await()

    assertEquals(listOf(hall), repository.getAreas(eventId))
  }

  /** Breaks if observeAreas misses an add, a rename or a delete. */
  @Test
  fun observeAreas_seesAddRenameAndDelete() = runBlocking {
    val emissions = Channel<List<SiteArea>>(Channel.UNLIMITED)
    val job =
        launch(Dispatchers.Default) {
          repository.observeAreas(eventId).collect { emissions.send(it) }
        }

    try {
      emissions.awaitList(emptyList())
      repository.addArea(hall)
      emissions.awaitList(listOf(hall))
      repository.renameArea(eventId, hall.areaId, "Ballroom")
      emissions.awaitList(listOf(hall.copy(name = "Ballroom")))
      repository.deleteArea(eventId, hall.areaId)
      emissions.awaitList(emptyList())
    } finally {
      job.cancel()
    }
  }

  /**
   * Breaks if the rules of `firestore.rules` let a client that is not signed in write an area: the
   * areas have the protection of the placed objects beside them.
   */
  @Test
  fun addArea_signedOut_isRefusedByTheRules() {
    Firebase.auth.signOut()
    try {
      val error =
          assertThrows(FirebaseFirestoreException::class.java) {
            runBlocking { repository.addArea(hall) }
          }
      assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, error.code)
    } finally {
      runBlocking { Firebase.auth.signInAnonymously().await() }
    }
  }

  /**
   * Waits until the listener emits [expected]. Firestore may emit the same list twice, once for the
   * local write and once when the emulator confirms it, so other lists are passed over.
   */
  private suspend fun Channel<List<SiteArea>>.awaitList(expected: List<SiteArea>) {
    withTimeout(LISTENER_TIMEOUT_MS) {
      while (receive() != expected) {
        // Keep reading until the expected list arrives.
      }
    }
  }
}
