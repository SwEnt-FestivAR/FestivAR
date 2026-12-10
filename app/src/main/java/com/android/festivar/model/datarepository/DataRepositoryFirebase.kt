// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.model.datarepository

import com.android.festivar.model.audio.AudioRepository
import com.android.festivar.model.audio.AudioRepositoryProvider
import com.android.festivar.model.authentication.AuthRepository
import com.android.festivar.model.authentication.AuthRepositoryFirebase
import com.android.festivar.model.chat.ChatRepository
import com.android.festivar.model.chat.ChatRepositoryProvider
import com.android.festivar.model.connectivity.ConnectivityRepositoryProvider
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.model.event.EventsRepositoryProvider
import com.android.festivar.model.images.ImageStorage
import com.android.festivar.model.images.ImageStorageFirebase
import com.android.festivar.model.map.area.SiteAreasRepository
import com.android.festivar.model.map.area.SiteAreasRepositoryProvider
import com.android.festivar.model.map.placedobject.PlacedObjectsRepository
import com.android.festivar.model.map.placedobject.PlacedObjectsRepositoryProvider
import com.android.festivar.model.offline.PendingChangesStore
import com.android.festivar.model.offline.PendingChangesStoreProvider
import com.android.festivar.model.task.TasksRepository
import com.android.festivar.model.task.TasksRepositoryProvider
import com.android.festivar.model.user.UsersRepository
import com.android.festivar.model.user.UsersRepositoryProvider
import com.google.firebase.Firebase
import com.google.firebase.storage.storage

/**
 * A [DataRepository] implementation using Firebase for the application functionality.
 *
 * By default it uses the providers and the default values that the repositories provide.
 *
 * @param authRepository The repository handling the authentication.
 * @param tasksRepository The repository storing the tasks.
 * @param eventsRepository The repository storing the events.
 * @param usersRepository The repository storing the users.
 * @param imageStorage The storage for uploaded images.
 * @param placedObjectsRepository The repository storing the objects placed on the sites.
 * @param siteAreasRepository The repository storing the areas of the sites.
 * @param audioRepository The storage of the audio files of the voice notes and messages.
 * @param pendingChangesStore gives the store of the actions made offline; the one of the app by
 *   default.
 * @param online tells whether the app is online; the connectivity of the app by default.
 */
class DataRepositoryFirebase(
    override val authRepository: AuthRepository = AuthRepositoryFirebase(),
    override val tasksRepository: TasksRepository = TasksRepositoryProvider.repository,
    override val eventsRepository: EventsRepository = EventsRepositoryProvider.repository,
    override val usersRepository: UsersRepository = UsersRepositoryProvider.repository,
    override val chatRepository: ChatRepository? = ChatRepositoryProvider.repository,
    imageStorage: ImageStorage? = null,
    override val placedObjectsRepository: PlacedObjectsRepository? =
        PlacedObjectsRepositoryProvider.repository,
    override val siteAreasRepository: SiteAreasRepository? = SiteAreasRepositoryProvider.repository,
    override val audioRepository: AudioRepository = AudioRepositoryProvider.repository,
    private val pendingChangesStore: () -> PendingChangesStore = {
      PendingChangesStoreProvider.store
    },
    private val online: () -> Boolean = {
      ConnectivityRepositoryProvider.repository.isOnline.value
    },
) : DataRepository {
  private val configuredImageStorage = imageStorage

  override val pendingChanges: PendingChangesStore
    get() = pendingChangesStore()

  override fun isOnline(): Boolean = online()

  override val imageStorage: ImageStorage
    get() = configuredImageStorage ?: ImageStorageFirebase(Firebase.storage.reference)
}
