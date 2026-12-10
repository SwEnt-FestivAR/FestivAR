// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.offline

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.android.festivar.model.chat.CHAT_COLLECTION_PATH
import com.android.festivar.model.chat.CHAT_MESSAGES_COLLECTION
import com.android.festivar.model.connectivity.ConnectivityRepositoryLocal
import com.android.festivar.model.event.EVENT_COLLECTION_PATH
import com.android.festivar.model.event.EVENT_CREATIONS_COLLECTION
import com.android.festivar.model.event.MEMBER_ACTIONS_COLLECTION
import com.android.festivar.model.task.TASK_ACTIONS_COLLECTION
import com.android.festivar.model.task.TASK_COLLECTION_PATH
import com.android.festivar.model.user.USER_COLLECTION_PATH
import com.google.android.gms.tasks.Tasks
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.Transaction
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Under Robolectric, since the store turns the changes into JSON with the `org.json` of Android.
 */
@RunWith(RobolectricTestRunner::class)
class PendingChangesSyncProviderTest {

  /** Sends the changes of the tasks, and records what it sent. */
  private class RecordingReplayer : PendingChangeReplayer {
    override val collection = "tasks"
    val sent = mutableListOf<PendingChange>()

    override suspend fun replay(change: PendingChange): ReplayResult {
      sent += change
      return ReplayResult.Applied
    }
  }

  private val change =
      PendingChange("c1", "tasks", "t1", PendingChangeKind.EDIT, mapOf("title" to "Edited"))

  @Before
  fun setUp() {
    PendingChangesSyncProvider.reset()
  }

  @After
  fun tearDown() {
    PendingChangesSyncProvider.reset()
  }

  /** Breaks if the sync is said to run before it was started. */
  @Test
  fun beforeStart_thereIsNoSync() {
    assertNull(PendingChangesSyncProvider.sync)
  }

  /** Breaks if a second start runs a second sync, which would send each change twice at once. */
  @Test
  fun startTwice_runsOneSync() = runTest {
    var built = 0
    val replayers = {
      built++
      listOf<PendingChangeReplayer>(RecordingReplayer())
    }
    val connectivity = ConnectivityRepositoryLocal()

    val first =
        PendingChangesSyncProvider.start(
            connectivity,
            PendingChangesStore(),
            replayers,
            backgroundScope,
        )
    val second =
        PendingChangesSyncProvider.start(
            connectivity,
            PendingChangesStore(),
            replayers,
            backgroundScope,
        )

    assertSame(first, second)
    assertSame(first, PendingChangesSyncProvider.sync)
    assertEquals(1, built)
  }

  /** Breaks if the started sync does not send the changes waiting once the app is online. */
  @Test
  fun start_sendsTheChangesWaitingOnceOnline() = runTest {
    val store = PendingChangesStore().apply { add(change) }
    val replayer = RecordingReplayer()
    val connectivity = ConnectivityRepositoryLocal(online = false)

    PendingChangesSyncProvider.start(connectivity, store, { listOf(replayer) }, backgroundScope)
    runCurrent()
    assertTrue(replayer.sent.isEmpty())

    connectivity.setOnline(true)
    runCurrent()

    assertEquals(listOf(change), replayer.sent)
    assertTrue(store.changes.value.isEmpty())
  }

  /**
   * Breaks if the sync of the app stops sending the task edits or the task actions, or does not
   * send the event, user and chat edits, the events created offline, the actions on members or the
   * messages.
   */
  @Test
  fun theReplayersOfTheApp_sendTheEditsAndTheActions() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    if (FirebaseApp.getApps(context).isEmpty()) FirebaseApp.initializeApp(context)

    val replayers = PendingChangesSyncProvider.replayersOf(mockk(relaxed = true))

    assertEquals(
        listOf(
            TASK_COLLECTION_PATH,
            EVENT_COLLECTION_PATH,
            USER_COLLECTION_PATH,
            CHAT_COLLECTION_PATH,
            EVENT_CREATIONS_COLLECTION,
            TASK_ACTIONS_COLLECTION,
            MEMBER_ACTIONS_COLLECTION,
            CHAT_MESSAGES_COLLECTION,
        ),
        replayers.map { it.collection },
    )
  }

  /**
   * Breaks if the app sends a task edit with the fields only the task actions change, writing back
   * the assignees the phone had over a task taken since.
   */
  @Test
  fun theTaskEditsOfTheApp_leaveTheFieldsOfTheActions() = runTest {
    sendsOnlyTheEditedFields(TASK_COLLECTION_PATH, actionField = "assignees")
  }

  /**
   * Breaks if the app sends an event edit with the fields only actions change, writing back the
   * members the phone had over a member who joined since.
   */
  @Test
  fun theEventEditsOfTheApp_leaveTheFieldsOfTheActions() = runTest {
    sendsOnlyTheEditedFields(EVENT_COLLECTION_PATH, actionField = "members")
  }

  /**
   * Breaks if the app sends a profile edit with the lists only the actions change, writing back the
   * events the phone had over an event joined since.
   */
  @Test
  fun theUserEditsOfTheApp_leaveTheFieldsOfTheActions() = runTest {
    sendsOnlyTheEditedFields(USER_COLLECTION_PATH, actionField = "joinedEvents")
  }

  /**
   * Breaks if the app sends a chat edit with the messages, writing back the messages the phone had
   * over a message sent since.
   */
  @Test
  fun theChatEditsOfTheApp_leaveTheMessages() = runTest {
    sendsOnlyTheEditedFields(CHAT_COLLECTION_PATH, actionField = "messages")
  }

  /**
   * Replays, with the replayer the app has for [collection], an edit of the title made while the
   * server got another value of [actionField], and checks that only the title is written.
   */
  private suspend fun sendsOnlyTheEditedFields(collection: String, actionField: String) {
    val context = ApplicationProvider.getApplicationContext<Context>()
    if (FirebaseApp.getApps(context).isEmpty()) FirebaseApp.initializeApp(context)
    val db = mockk<FirebaseFirestore>(relaxed = true)
    val document = mockk<DocumentReference>(relaxed = true)
    val transaction = mockk<Transaction>(relaxed = true)
    val server = mockk<DocumentSnapshot>(relaxed = true)
    every { db.collection(collection).document("d1") } returns document
    every { document.get(Source.SERVER) } returns Tasks.forResult(mockk(relaxed = true))
    every { server.data } returns mapOf("title" to "Before", actionField to listOf("u1", "u2"))
    every { transaction.get(document) } returns server
    every { db.runTransaction(any<Transaction.Function<ReplayResult>>()) } answers
        {
          Tasks.forResult(firstArg<Transaction.Function<ReplayResult>>().apply(transaction))
        }
    val edit =
        PendingChange(
            "c1",
            collection,
            "d1",
            PendingChangeKind.EDIT,
            data = mapOf("title" to "After", actionField to listOf("u1")),
            baseData = mapOf("title" to "Before", actionField to listOf("u1")),
        )

    val replayer = PendingChangesSyncProvider.replayersOf(db).first { it.collection == collection }

    assertEquals(ReplayResult.Applied, replayer.replay(edit))
    verify(exactly = 1) { transaction.update(document, mapOf("title" to "After")) }
  }
}
