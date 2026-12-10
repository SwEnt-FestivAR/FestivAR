// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.model.datarepository

import com.android.festivar.model.audio.AudioRepository
import com.android.festivar.model.audio.AudioRepositoryLocal
import com.android.festivar.model.authentication.AuthRepository
import com.android.festivar.model.chat.ChatRepository
import com.android.festivar.model.chat.ChatRepositoryLocal
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.images.ImageStorage
import com.android.festivar.model.images.ImageStorageLocal
import com.android.festivar.model.map.area.SiteAreasRepository
import com.android.festivar.model.map.area.SiteAreasRepositoryLocal
import com.android.festivar.model.map.placedobject.PlacedObjectsRepository
import com.android.festivar.model.map.placedobject.PlacedObjectsRepositoryLocal
import com.android.festivar.model.offline.PendingChangesStore
import com.android.festivar.model.task.TasksRepository
import com.android.festivar.model.task.TasksRepositoryLocal
import com.android.festivar.model.user.UsersRepository
import com.android.festivar.model.user.UsersRepositoryLocal

/**
 * A [DataRepository] that keeps its data in memory, meant for tests and previews.
 *
 * By default it uses the local repositories ([TasksRepositoryLocal], [EventsRepositoryLocal] and
 * [UsersRepositoryLocal] and [AudioRepositoryLocal]), all starting empty. Any of them can be
 * replaced, for example by a repository that fails on purpose to test the rollback.
 *
 * @param authRepository The repository handling the authentication.
 * @param tasksRepository The repository storing the tasks.
 * @param eventsRepository The repository storing the events.
 * @param usersRepository The repository storing the users.
 * @param chatRepository The repository storing the chats.
 * @param imageStorage The storage for uploaded images.
 * @param placedObjectsRepository The repository storing the objects placed on the sites.
 * @param siteAreasRepository The repository storing the areas of the sites.
 * @param audioRepository The storage of the audio files of the voice notes and messages.
 * @param pendingChanges where the actions made offline are kept; none by default.
 * @param online tells whether the app is online; always by default.
 */
class DataRepositoryLocal(
    override val authRepository: AuthRepository,
    override val tasksRepository: TasksRepository = TasksRepositoryLocal(),
    override val eventsRepository: EventsRepository = EventsRepositoryLocal(),
    override val usersRepository: UsersRepository = UsersRepositoryLocal(),
    override val chatRepository: ChatRepository? = ChatRepositoryLocal(),
    override val imageStorage: ImageStorage = ImageStorageLocal(),
    override val placedObjectsRepository: PlacedObjectsRepository? = PlacedObjectsRepositoryLocal(),
    override val siteAreasRepository: SiteAreasRepository? = SiteAreasRepositoryLocal(),
    override val audioRepository: AudioRepository = AudioRepositoryLocal(),
    override val pendingChanges: PendingChangesStore? = null,
    private val online: () -> Boolean = { true },
) : DataRepository {
  override fun isOnline(): Boolean = online()
}
