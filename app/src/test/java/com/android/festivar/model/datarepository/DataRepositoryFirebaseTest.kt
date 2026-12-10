// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.model.datarepository

import com.android.festivar.model.audio.AudioRepositoryLocal
import com.android.festivar.model.audio.AudioRepositoryProvider
import com.android.festivar.model.authentication.AuthRepository
import com.android.festivar.model.chat.ChatRepository
import com.android.festivar.model.chat.ChatRepositoryProvider
import com.android.festivar.model.connectivity.ConnectivityRepositoryLocal
import com.android.festivar.model.connectivity.ConnectivityRepositoryProvider
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.EventsRepositoryProvider
import com.android.festivar.model.map.area.SiteAreasRepositoryLocal
import com.android.festivar.model.map.area.SiteAreasRepositoryProvider
import com.android.festivar.model.map.placedobject.PlacedObjectsRepositoryLocal
import com.android.festivar.model.map.placedobject.PlacedObjectsRepositoryProvider
import com.android.festivar.model.offline.PendingChangesStore
import com.android.festivar.model.offline.PendingChangesStoreProvider
import com.android.festivar.model.task.TasksRepositoryLocal
import com.android.festivar.model.task.TasksRepositoryProvider
import com.android.festivar.model.user.UsersRepositoryLocal
import com.android.festivar.model.user.UsersRepositoryProvider
import io.mockk.mockk
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests how [DataRepositoryFirebase] picks its repositories. Its operations come from
 * [DataRepository] and are tested through [DataRepositoryLocalTest].
 *
 * [DataRepositoryFirebaseDefaultTest] checks the defaults when nothing was assigned to the
 * providers. This test runs without Robolectric so that a `FirebaseApp` is guaranteed to be absent.
 */
class DataRepositoryFirebaseTest {
  // The providers are process-wide: undo the assignments so other tests do not inherit them.
  @After
  fun tearDown() {
    TasksRepositoryProvider.reset()
    EventsRepositoryProvider.reset()
    UsersRepositoryProvider.reset()
    ChatRepositoryProvider.reset()
    PlacedObjectsRepositoryProvider.reset()
    SiteAreasRepositoryProvider.reset()
    AudioRepositoryProvider.reset()
    PendingChangesStoreProvider.reset()
    ConnectivityRepositoryProvider.reset()
  }

  // No FirebaseApp exists in a plain unit test: if building the data repository built a Firestore
  // repository, this would throw.
  /**
   * Breaks if DataRepositoryFirebase does not take its default repositories from the providers, or
   * keeps another auth repository than the one it is given.
   */
  @Test
  fun defaults_areTheRepositoriesOfTheProvidersWithoutTouchingFirestore() {
    val tasks = TasksRepositoryLocal()
    val events = EventsRepositoryLocal()
    val users = UsersRepositoryLocal()
    val chats = mockk<ChatRepository>()
    TasksRepositoryProvider.repository = tasks
    EventsRepositoryProvider.repository = events
    UsersRepositoryProvider.repository = users
    ChatRepositoryProvider.repository = chats
    val placedObjects = PlacedObjectsRepositoryLocal()
    PlacedObjectsRepositoryProvider.repository = placedObjects
    val areas = SiteAreasRepositoryLocal()
    SiteAreasRepositoryProvider.repository = areas
    val audio = AudioRepositoryLocal()
    AudioRepositoryProvider.repository = audio
    // The default AuthRepositoryFirebase needs Firebase.auth, which is unavailable here.
    val auth = mockk<AuthRepository>()

    val repository = DataRepositoryFirebase(authRepository = auth)

    assertSame(auth, repository.authRepository)
    assertSame(tasks, repository.tasksRepository)
    assertSame(events, repository.eventsRepository)
    assertSame(users, repository.usersRepository)
    assertSame(chats, repository.chatRepository)
    assertSame(placedObjects, repository.placedObjectsRepository)
    assertSame(areas, repository.siteAreasRepository)
    assertSame(audio, repository.audioRepository)
  }

  /**
   * Breaks if DataRepositoryFirebase does not keep the actions made offline in the store of the
   * app, or does not follow the connectivity of the app.
   */
  @Test
  fun defaults_areTheStoreAndTheConnectivityOfTheApp() {
    val store = PendingChangesStore()
    val connectivity = ConnectivityRepositoryLocal(online = false)
    PendingChangesStoreProvider.store = store
    ConnectivityRepositoryProvider.repository = connectivity
    TasksRepositoryProvider.repository = TasksRepositoryLocal()
    EventsRepositoryProvider.repository = EventsRepositoryLocal()
    UsersRepositoryProvider.repository = UsersRepositoryLocal()
    ChatRepositoryProvider.repository = mockk()
    PlacedObjectsRepositoryProvider.repository = PlacedObjectsRepositoryLocal()
    SiteAreasRepositoryProvider.repository = SiteAreasRepositoryLocal()
    AudioRepositoryProvider.repository = AudioRepositoryLocal()

    val repository = DataRepositoryFirebase(authRepository = mockk())

    assertSame(store, repository.pendingChanges)
    assertFalse(repository.isOnline())
    connectivity.setOnline(true)
    assertTrue(repository.isOnline())
  }
}
