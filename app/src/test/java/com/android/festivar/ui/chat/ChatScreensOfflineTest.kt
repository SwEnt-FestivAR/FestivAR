// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.chat

import android.os.Looper
import com.android.festivar.R
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.chat.CHAT_COLLECTION_PATH
import com.android.festivar.model.chat.ChatRepositoryFirebase
import com.android.festivar.model.connectivity.ConnectivityRepositoryLocal
import com.android.festivar.model.connectivity.ConnectivityRepositoryProvider
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.offline.PendingChangesStore
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepositoryLocal
import com.android.festivar.ui.chat.details.ChatDetailsViewModel
import com.android.festivar.ui.chat.edit.EditChatViewModel
import com.android.festivar.ui.chat.overview.ChatsOverviewViewModel
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreException.Code
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.Transaction
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.time.ZoneOffset
import java.time.ZonedDateTime
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/**
 * The chat screens' ViewModels over the real [ChatRepositoryFirebase] with the phone offline, on a
 * fake Firestore. Event `event-1`: `me` is an admin, `noah` and `lea` staff. Chat `bar`: "Bar
 * crew", with `me` and `noah`. Under Robolectric for the store of the waiting edits.
 */
@RunWith(RobolectricTestRunner::class)
class ChatScreensOfflineTest {
  private val db = mockk<FirebaseFirestore>(relaxed = true)
  private val chats = mockk<CollectionReference>(relaxed = true)
  private val barReference = mockk<DocumentReference>(relaxed = true)
  private val store = PendingChangesStore()

  private val event =
      Event(
          "event-1",
          "owner",
          "Festival",
          members = listOf("owner", "me", "noah", "lea").map { User(it) },
          roles =
              mapOf(
                  "owner" to Role.OWNER,
                  "me" to Role.ADMIN,
                  "noah" to Role.STAFF,
                  "lea" to Role.STAFF,
              ),
          startDate = ZonedDateTime.of(2026, 10, 17, 8, 0, 0, 0, ZoneOffset.UTC),
          endDate = ZonedDateTime.of(2026, 10, 17, 18, 0, 0, 0, ZoneOffset.UTC),
          chatIds = listOf("bar"),
      )
  private val barFields =
      mapOf(
          "chatId" to "bar",
          "eventId" to "event-1",
          "name" to "Bar crew",
          "members" to listOf("me", "noah"),
          "messages" to emptyList<Any>(),
      )

  private val data by lazy {
    DataRepositoryLocal(
        FakeAuthRepository(),
        eventsRepository = EventsRepositoryLocal(listOf(event)),
        usersRepository = UsersRepositoryLocal(event.members),
        chatRepository =
            ChatRepositoryFirebase(db, pendingChanges = { store }, isOnline = { false }),
    )
  }

  @Before
  fun setUp() {
    ConnectivityRepositoryProvider.repository = ConnectivityRepositoryLocal(online = false)
    every { db.collection(CHAT_COLLECTION_PATH) } returns chats
    every { chats.document("bar") } returns barReference
  }

  @After
  fun tearDown() {
    ConnectivityRepositoryProvider.reset()
  }

  /** Makes the cache answer `bar` with [result], whether the read names a source or not. */
  private fun cacheAnswers(result: Task<DocumentSnapshot>) {
    every { barReference.get() } returns result
    every { barReference.get(any<Source>()) } returns result
  }

  private fun idle() = shadowOf(Looper.getMainLooper()).idle()

  /**
   * Breaks if Edit chat saves through a write that needs the server (a transaction, e.g.
   * `addMember` / `removeMember` per member) instead of `editChat`, which keeps the edit offline,
   * or if Chat details and the chats overview do not show the edit at once.
   */
  @Test
  fun offlineAnEditIsSavedAtOnceAndShownInChatDetailsAndTheOverview() {
    val document = mockk<DocumentSnapshot>(relaxed = true)
    every { document.id } returns "bar"
    every { document.exists() } returns true
    every { document.data } returns barFields
    every { document.getString(any()) } answers { barFields[firstArg()] as? String }
    every { document.get(any<String>()) } answers { barFields[firstArg()] }
    cacheAnswers(Tasks.forResult(document))

    val edit = EditChatViewModel("bar", "me", data)
    edit.load()
    idle()
    assertEquals("bar", edit.uiState.value.chat?.chatId)
    assertEquals(event.members, edit.uiState.value.members)
    assertEquals(listOf("noah"), edit.uiState.value.selectedMemberIds)
    edit.updateName("Bar team")
    edit.toggleMember("lea")
    edit.saveChat()
    idle()
    assertTrue(edit.uiState.value.isSaved)
    assertNull(edit.uiState.value.errorMsg)
    verify(exactly = 0) { db.runTransaction(any<Transaction.Function<Any>>()) }

    val details = ChatDetailsViewModel("bar", data, "me")
    details.load()
    idle()
    assertEquals("Bar team", details.uiState.value.chat?.name)
    assertEquals(
        setOf("me", "noah", "lea"),
        details.uiState.value.members.map { it.user.uid }.toSet(),
    )
    val overview = ChatsOverviewViewModel("event-1", data, "me")
    overview.refreshUIState()
    idle()
    assertEquals("Bar team", overview.uiState.value.yourChats.single().name)
  }

  /**
   * Breaks if a chat missing from the offline cache is shown as "Chat not found" in Chat details,
   * or leaves Chat details or Edit chat loading without the load error that offers Retry.
   */
  @Test
  fun offlineAChatNeverLoadedIsAnErrorWithRetryInEditChatAndChatDetails() {
    cacheAnswers(Tasks.forException(FirebaseFirestoreException("not cached", Code.UNAVAILABLE)))

    val edit = EditChatViewModel("bar", "me", data)
    edit.load()
    idle()
    assertFalse(edit.uiState.value.isLoading)
    assertNull(edit.uiState.value.chat)
    assertEquals(R.string.edit_chat_error_load_failed, edit.uiState.value.errorMsg)

    val details = ChatDetailsViewModel("bar", data, "me")
    details.load()
    idle()
    val state = details.uiState.value
    assertFalse(state.isLoading)
    assertTrue(state.hasLoadError)
    assertFalse(state.isGone)
    assertNull(state.chat)
  }
}
