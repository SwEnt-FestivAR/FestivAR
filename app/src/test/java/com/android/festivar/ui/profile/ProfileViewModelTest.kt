// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored by Copilot
// Co-authored-by: Gemini <noreply@google.com>
package com.android.festivar.ui.profile

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.credentials.Credential
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import com.android.festivar.R
import com.android.festivar.model.authentication.EmailAlreadyUsedException
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.authentication.NoNetworkException
import com.android.festivar.model.authentication.WeakPasswordException
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.images.ImageStorage
import com.android.festivar.model.images.StoredImage
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepository
import com.android.festivar.model.user.UsersRepositoryLocal
import com.google.firebase.auth.FirebaseUser
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import java.io.ByteArrayInputStream
import java.io.File
import java.io.RandomAccessFile
import kotlin.io.path.createTempDirectory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {

  /**
   * A [UsersRepositoryLocal] serving [users]. It throws [getError] on every fetch and [editError]
   * on every edit while they are set, counts every fetch and records every [User] it is asked to
   * save. While [getGate] or [editGate] is set, a fetch or an edit waits until the test completes
   * it, so the tests can act during a load or a save.
   */
  private class RecordingUsersRepository(
      users: List<User> = listOf(),
      var getError: Exception? = null,
      var editError: Exception? = null,
      var getGate: CompletableDeferred<Unit>? = null,
      var editGate: CompletableDeferred<Unit>? = null,
      private val local: UsersRepository = UsersRepositoryLocal(users),
  ) : UsersRepository by local {
    val editedUsers = mutableListOf<User>()
    var getCount = 0
      private set

    override suspend fun getUser(uId: String): User {
      getCount += 1
      getGate?.await()
      getError?.let { throw it }
      return local.getUser(uId)
    }

    override suspend fun editUser(uId: String, newValue: User) {
      editedUsers.add(newValue)
      editGate?.await()
      editError?.let { throw it }
      local.editUser(uId, newValue)
    }
  }

  private class RecordingImageStorage(
      private val uploadedUrl: String = "https://example.com/new-picture.png",
      var uploadError: Exception? = null,
      var deleteError: Exception? = null,
      var uploadGate: CompletableDeferred<Unit>? = null,
  ) : ImageStorage {
    val uploadedImages = mutableListOf<Pair<StoredImage, String>>()
    val deletedUrls = mutableListOf<String>()

    override fun getNewUid(): String = "image-id"

    override suspend fun upload(storedImage: StoredImage, subFolder: String): String {
      uploadedImages += storedImage to subFolder
      uploadGate?.await()
      uploadError?.let { throw it }
      return uploadedUrl
    }

    override suspend fun delete(imageUrl: String) {
      deletedUrls += imageUrl
      deleteError?.let { throw it }
    }
  }

  private val testDispatcher = StandardTestDispatcher()

  private val sara =
      User(
          uid = "u1",
          name = "Sara",
          surname = "Keller",
          email = "sara.keller@epfl.ch",
          joinedEvents = listOf("e1", "e2"),
          tasksAssigned = listOf("t1"),
      )

  private val authRepository = FakeAuthRepository()

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private fun createViewModel(
      repository: UsersRepository = RecordingUsersRepository(listOf(sara)),
      authRepository: FakeAuthRepository = this.authRepository,
      imageStorage: ImageStorage = RecordingImageStorage(),
      uId: String = sara.uid,
      online: Boolean = true,
  ): ProfileViewModel =
      ProfileViewModel(
          dataRepository =
              DataRepositoryLocal(
                  authRepository = authRepository,
                  usersRepository = repository,
                  imageStorage = imageStorage,
                  online = { online },
              ),
          uId = uId,
          ioDispatcher = testDispatcher,
      )

  /**
   * Breaks if the state stops loading before the user is fetched, or the fields are not filled once
   * it is.
   */
  @Test
  fun isLoadingUntilTheUserIsFetched() = runTest {
    val viewModel = createViewModel()
    assertTrue(viewModel.uiState.value.isLoading)
    assertNull(viewModel.uiState.value.user)

    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertFalse(state.isLoading)
    assertNull(state.errorMsg)
    assertEquals(sara, state.user)
    assertEquals(sara.name, state.name)
    assertEquals(sara.surname, state.surname)
  }

  /** Breaks if a failed load keeps loading, shows no error, or leaves something to save. */
  @Test
  fun repositoryFailureShowsErrorMsg() = runTest {
    val repository =
        RecordingUsersRepository(listOf(sara), getError = RuntimeException("Network down"))
    val viewModel = createViewModel(repository)
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertFalse(state.isLoading)
    assertNull(state.user)
    assertEquals(R.string.profile_load_failed, state.errorMsg)
    assertFalse(state.canSave)
  }

  /** Breaks if loading again after a failed load does not fill the fields and clear the error. */
  @Test
  fun retryAfterAFailedLoadLoadsTheUser() = runTest {
    val repository =
        RecordingUsersRepository(listOf(sara), getError = RuntimeException("Network down"))
    val viewModel = createViewModel(repository)
    advanceUntilIdle()
    assertNull(viewModel.uiState.value.user)

    repository.getError = null
    viewModel.getUserInformation()
    assertTrue(viewModel.uiState.value.isLoading)
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertFalse(state.isLoading)
    assertNull(state.errorMsg)
    assertEquals(sara, state.user)
    assertEquals(sara.name, state.name)
    assertEquals(sara.surname, state.surname)
  }

  /** Breaks if loading again during a running load fetches the user a second time. */
  @Test
  fun loadingAgainWhileLoadingIsIgnored() = runTest {
    val gate = CompletableDeferred<Unit>()
    val repository = RecordingUsersRepository(listOf(sara), getGate = gate)
    val viewModel = createViewModel(repository)
    advanceUntilIdle()

    viewModel.getUserInformation()
    advanceUntilIdle()
    assertEquals(1, repository.getCount)

    gate.complete(Unit)
    advanceUntilIdle()
    assertEquals(1, repository.getCount)
    assertEquals(sara, viewModel.uiState.value.user)
  }

  /** Breaks if typing during the load changes the fields or is overwritten by it. */
  @Test
  fun typingWhileLoadingIsIgnored() = runTest {
    val viewModel = createViewModel()
    assertTrue(viewModel.uiState.value.isLoading)

    viewModel.updateName("Sarah")
    viewModel.updateSurname("Muller")
    assertEquals("", viewModel.uiState.value.name)
    assertEquals("", viewModel.uiState.value.surname)

    advanceUntilIdle()
    assertEquals(sara.name, viewModel.uiState.value.name)
    assertEquals(sara.surname, viewModel.uiState.value.surname)
  }

  /** Breaks if typing in the fields does not change them, or changes the saved user. */
  @Test
  fun updateNameAndSurnameDoNotChangeTheSavedUser() = runTest {
    val viewModel = createViewModel()
    advanceUntilIdle()

    viewModel.updateName("Sarah")
    viewModel.updateSurname("Keller-Muller")

    val state = viewModel.uiState.value
    assertEquals("Sarah", state.name)
    assertEquals("Keller-Muller", state.surname)
    assertEquals(sara, state.user)
  }

  /** Breaks if the form can be saved before the user is loaded. */
  @Test
  fun cannotSaveWithoutAUser() {
    assertFalse(ProfileUIState(name = "Sara", surname = "Keller").canSave)
  }

  /** Breaks if the form can be saved while its fields are those of the saved user. */
  @Test
  fun cannotSaveWithoutChanges() = runTest {
    val viewModel = createViewModel()
    advanceUntilIdle()
    assertFalse(viewModel.uiState.value.canSave)

    // Changing a field and changing it back leaves nothing to save
    viewModel.updateName("Sarah")
    viewModel.updateName("Sara")
    assertFalse(viewModel.uiState.value.canSave)
  }

  /** Breaks if a change of the name or of the surname alone cannot be saved. */
  @Test
  fun canSaveOnceANameChanges() = runTest {
    val viewModel = createViewModel()
    advanceUntilIdle()

    viewModel.updateName("Sarah")
    assertTrue(viewModel.uiState.value.canSave)

    viewModel.updateName(sara.name)
    viewModel.updateSurname("Muller")
    assertTrue(viewModel.uiState.value.canSave)
  }

  /** Breaks if spaces around a name count as a change. */
  @Test
  fun surroundingSpacesAreNotAChange() = runTest {
    val viewModel = createViewModel()
    advanceUntilIdle()

    viewModel.updateName("  Sara ")
    viewModel.updateSurname(" Keller  ")

    assertFalse(viewModel.uiState.value.canSave)
  }

  /** Breaks if a blank name or surname can be saved. */
  @Test
  fun cannotSaveABlankField() = runTest {
    val viewModel = createViewModel()
    advanceUntilIdle()

    viewModel.updateName("   ")
    assertFalse(viewModel.uiState.value.canSave)

    viewModel.updateName("Sarah")
    viewModel.updateSurname("")
    assertFalse(viewModel.uiState.value.canSave)
  }

  /**
   * Breaks if letters of any language, spaces, hyphens or either apostrophe are flagged as invalid.
   */
  @Test
  fun lettersSpacesHyphensAndApostrophesAreValid() {
    listOf("Zoé", "Jean-Pierre", "O'Brien", "O’Brien", "De La Cruz", "Müller").forEach { input ->
      val state = ProfileUIState(user = sara, name = input, surname = input)
      assertFalse(input, state.nameInvalid)
      assertFalse(input, state.surnameInvalid)
    }
  }

  /**
   * Breaks if digits, special characters, emojis or a field without letters are not flagged, or can
   * be saved.
   */
  @Test
  fun invalidCharactersAreFlaggedAndNotSaved() = runTest {
    val repository = RecordingUsersRepository(listOf(sara))
    val viewModel = createViewModel(repository)
    advanceUntilIdle()

    listOf("Sara2", "Sara@", "Sara_", "Sara😀", "", "---").forEach { input ->
      viewModel.updateName(input)
      viewModel.updateSurname(sara.surname)
      assertTrue(input, viewModel.uiState.value.nameInvalid)
      assertFalse(input, viewModel.uiState.value.surnameInvalid)
      assertFalse(input, viewModel.uiState.value.canSave)

      viewModel.updateName(sara.name)
      viewModel.updateSurname(input)
      assertFalse(input, viewModel.uiState.value.nameInvalid)
      assertTrue(input, viewModel.uiState.value.surnameInvalid)
      assertFalse(input, viewModel.uiState.value.canSave)

      viewModel.saveChanges()
      advanceUntilIdle()
    }

    assertTrue(repository.editedUsers.isEmpty())
  }

  /** Breaks if the form can be saved while saving or signing out, or once signed out. */
  @Test
  fun cannotSaveWhileSavingOrSigningOut() {
    val state = ProfileUIState(user = sara, name = "Sarah", surname = sara.surname)
    assertTrue(state.canSave)
    assertFalse(state.copy(isSaving = true).canSave)
    assertFalse(state.copy(isSigningOut = true).canSave)
    assertFalse(state.copy(signedOut = true).canSave)
  }

  /**
   * Breaks if saving does not store the trimmed names, loses another field, or does not make the
   * saved user the new original.
   */
  @Test
  fun saveChangesSavesTheTrimmedNamesAndKeepsTheRest() = runTest {
    val repository = RecordingUsersRepository(listOf(sara))
    val viewModel = createViewModel(repository)
    advanceUntilIdle()

    viewModel.updateName("  Sarah ")
    viewModel.updateSurname(" Muller")
    viewModel.saveChanges()
    advanceUntilIdle()

    val expected = sara.copy(name = "Sarah", surname = "Muller")
    assertEquals(listOf(expected), repository.editedUsers)
    assertEquals(expected, repository.getUser(sara.uid))
    val state = viewModel.uiState.value
    assertEquals(expected, state.user)
    assertFalse(state.isSaving)
    assertNull(state.errorMsg)
    assertFalse(state.canSave)
  }

  /**
   * Breaks if a new picture is not uploaded to pfp and saved on the user, or the old one is not
   * deleted.
   */
  @Test
  fun updateProfilePictureReplacesAndDeletesPreviousPicture() = runTest {
    val user = sara.copy(profilePictureUrl = "https://example.com/old-picture.png")
    val repository = RecordingUsersRepository(listOf(user))
    val imageStorage = RecordingImageStorage()
    val viewModel =
        createViewModel(
            repository = repository,
            imageStorage = imageStorage,
            uId = user.uid,
        )
    advanceUntilIdle()

    val storedImage = StoredImage(File("new-picture.png"))
    viewModel.updateProfilePicture(storedImage)
    advanceUntilIdle()

    val expected = user.copy(profilePictureUrl = "https://example.com/new-picture.png")
    assertEquals(listOf(storedImage to "pfp"), imageStorage.uploadedImages)
    assertEquals(listOf(user.profilePictureUrl), imageStorage.deletedUrls)
    assertEquals(listOf(expected), repository.editedUsers)
    assertEquals(expected, viewModel.uiState.value.user)
    assertFalse(viewModel.uiState.value.isSaving)
    assertNull(viewModel.uiState.value.errorMsg)
  }

  /**
   * Breaks if a picture that cannot be read shows no error, keeps saving, or leaves a copy in the
   * cache.
   */
  @Test
  fun updateProfilePictureFromUriShowsErrorWhenUriCannotBeRead() = runTest {
    val resolver = mockk<ContentResolver>()
    val uri = mockk<Uri>()
    val cacheDir = createTempDirectory("profile-picker-test-").toFile()
    every { resolver.getType(uri) } returns null
    every { resolver.openInputStream(uri) } returns null
    val viewModel = createViewModel()

    advanceUntilIdle()
    viewModel.updateProfilePicture(
        uri,
        resolver,
        cacheDir,
    )
    repeat(100) {
      Thread.sleep(10)
      advanceUntilIdle()
      if (!viewModel.uiState.value.isSaving) return@repeat
    }

    assertEquals(R.string.profile_picture_save_failed, viewModel.uiState.value.errorMsg)
    assertFalse(viewModel.uiState.value.isSaving)
    assertTrue(cacheDir.listFiles().orEmpty().isEmpty())
  }

  /**
   * Breaks if a picked picture over 10 MB is not refused as too large, or leaves a copy in the
   * cache.
   */
  @Test
  fun updateProfilePictureFromUriRejectsCopiedPictureOver10Mb() = runTest {
    val resolver = mockk<ContentResolver>()
    val uri = mockk<Uri>()
    val cacheDir = createTempDirectory("profile-picker-large-test-").toFile()
    val bytes = ByteArray(10 * 1024 * 1024 + 1)
    val mimeTypeMap = mockk<MimeTypeMap>()
    mockkStatic(MimeTypeMap::class)
    every { MimeTypeMap.getSingleton() } returns mimeTypeMap
    every { mimeTypeMap.getExtensionFromMimeType("image/png") } returns "png"
    every { resolver.getType(uri) } returns "image/png"
    every { resolver.openInputStream(uri) } returns ByteArrayInputStream(bytes)
    val viewModel = createViewModel()

    try {
      advanceUntilIdle()
      viewModel.updateProfilePicture(uri, resolver, cacheDir)
      advanceUntilIdle()

      assertEquals(R.string.profile_picture_too_large, viewModel.uiState.value.errorMsg)
      assertFalse(viewModel.uiState.value.isSaving)
      assertTrue(cacheDir.listFiles().orEmpty().isEmpty())
    } finally {
      unmockkStatic(MimeTypeMap::class)
    }
  }

  /** Breaks if a picture of exactly 10 MB is refused, or one just over it is accepted. */
  @Test
  fun profilePictureSizeLimitRejectsOnlyPicturesOver10Mb() {
    assertFalse(isProfilePictureTooLarge(10L * 1024L * 1024L))
    assertTrue(isProfilePictureTooLarge(10L * 1024L * 1024L + 1L))
  }

  /** Breaks if a picture over 10 MB is uploaded instead of refused as too large. */
  @Test
  fun updateProfilePictureRejectsPicturesOver10Mb() = runTest {
    val sourceFile = kotlin.io.path.createTempFile("large-profile-picture-", ".png").toFile()
    RandomAccessFile(sourceFile, "rw").use { it.setLength(10L * 1024L * 1024L + 1L) }
    val imageStorage = RecordingImageStorage()
    val viewModel = createViewModel(imageStorage = imageStorage)

    advanceUntilIdle()
    viewModel.updateProfilePicture(StoredImage(sourceFile))
    advanceUntilIdle()

    assertEquals(R.string.profile_picture_too_large, viewModel.uiState.value.errorMsg)
    assertFalse(viewModel.uiState.value.isSaving)
    assertTrue(imageStorage.uploadedImages.isEmpty())
  }

  /** Breaks if a cancellation while copying the picked picture is shown as an error. */
  @Test
  fun updateProfilePictureFromUriPropagatesCancellation() = runTest {
    val resolver = mockk<ContentResolver>()
    val uri = mockk<Uri>()
    every { resolver.getType(uri) } throws CancellationException("cancelled")
    val viewModel = createViewModel()

    advanceUntilIdle()
    viewModel.updateProfilePicture(
        uri,
        resolver,
        createTempDirectory("profile-picker-test-").toFile(),
    )
    advanceUntilIdle()

    assertNull(viewModel.uiState.value.errorMsg)
  }

  /** Breaks if a failed upload shows no error or keeps saving. */
  @Test
  fun updateProfilePictureShowsErrorWhenUploadFails() = runTest {
    val imageStorage = RecordingImageStorage(uploadError = RuntimeException("offline"))
    val viewModel = createViewModel(imageStorage = imageStorage)

    advanceUntilIdle()
    viewModel.updateProfilePicture(StoredImage(File("new-picture.png")))
    advanceUntilIdle()

    assertEquals(R.string.profile_picture_save_failed, viewModel.uiState.value.errorMsg)
    assertFalse(viewModel.uiState.value.isSaving)
  }

  /**
   * Breaks if a picture picked offline is uploaded, which Firebase Storage retries for minutes
   * behind a spinner, instead of being refused at once with the connection message.
   */
  @Test
  fun aPicturePickedOfflineIsRefusedAtOnceAsNeedingAConnection() = runTest {
    val repository = RecordingUsersRepository(listOf(sara))
    val imageStorage = RecordingImageStorage()
    val viewModel =
        createViewModel(repository = repository, imageStorage = imageStorage, online = false)
    advanceUntilIdle()

    viewModel.updateProfilePicture(StoredImage(File("new-picture.png")))

    val state = viewModel.uiState.value
    assertEquals(R.string.profile_picture_needs_connection, state.errorMsg)
    assertFalse(state.isSaving)
    assertTrue(imageStorage.uploadedImages.isEmpty())
    assertTrue(repository.editedUsers.isEmpty())
  }

  /**
   * Breaks if a picture chosen in the picker while offline is copied and uploaded instead of being
   * refused at once with the connection message.
   */
  @Test
  fun aPictureChosenInThePickerOfflineIsNotEvenRead() = runTest {
    // No answer is stubbed: reading the picture would throw and show the save error instead.
    val resolver = mockk<ContentResolver>()
    val cacheDir = createTempDirectory("profile-picker-offline-test-").toFile()
    val imageStorage = RecordingImageStorage()
    val viewModel = createViewModel(imageStorage = imageStorage, online = false)
    advanceUntilIdle()

    viewModel.updateProfilePicture(mockk<Uri>(), resolver, cacheDir)
    advanceUntilIdle()

    assertEquals(R.string.profile_picture_needs_connection, viewModel.uiState.value.errorMsg)
    assertFalse(viewModel.uiState.value.isSaving)
    assertTrue(imageStorage.uploadedImages.isEmpty())
    assertTrue(cacheDir.listFiles().orEmpty().isEmpty())
  }

  /**
   * Breaks if a picture is uploaded while the profile failed to load, is loading again, another
   * picture is still uploading, or the user is signing out or signed out.
   */
  @Test
  fun aPictureIsIgnoredWhileTheProfileCannotTakeIt() = runTest {
    val imageStorage = RecordingImageStorage()
    val picture = StoredImage(File("new-picture.png"))

    val notLoaded =
        createViewModel(
            repository = RecordingUsersRepository(listOf(sara), getError = RuntimeException()),
            imageStorage = imageStorage,
        )
    advanceUntilIdle()
    notLoaded.updateProfilePicture(picture)
    assertTrue(imageStorage.uploadedImages.isEmpty())

    val reloadGate = CompletableDeferred<Unit>()
    val reloadingRepository = RecordingUsersRepository(listOf(sara))
    val reloading = createViewModel(repository = reloadingRepository, imageStorage = imageStorage)
    advanceUntilIdle()
    reloadingRepository.getGate = reloadGate
    reloading.getUserInformation()
    advanceUntilIdle()
    reloading.updateProfilePicture(picture)
    assertTrue(imageStorage.uploadedImages.isEmpty())
    reloadGate.complete(Unit)

    val uploadGate = CompletableDeferred<Unit>()
    val gatedStorage = RecordingImageStorage(uploadGate = uploadGate)
    val uploading = createViewModel(imageStorage = gatedStorage)
    advanceUntilIdle()
    uploading.updateProfilePicture(picture)
    advanceUntilIdle()
    uploading.updateProfilePicture(StoredImage(File("second-picture.png")))
    assertEquals(listOf(picture to "pfp"), gatedStorage.uploadedImages)
    uploadGate.complete(Unit)
    advanceUntilIdle()

    val signOutGate = CompletableDeferred<Unit>()
    val signingOut =
        createViewModel(
            authRepository = FakeAuthRepository(signOutGate = signOutGate),
            imageStorage = imageStorage,
        )
    advanceUntilIdle()
    signingOut.signOut()
    signingOut.updateProfilePicture(picture)
    signOutGate.complete(Unit)
    advanceUntilIdle()
    assertTrue(signingOut.uiState.value.signedOut)
    signingOut.updateProfilePicture(picture)
    assertTrue(imageStorage.uploadedImages.isEmpty())
  }

  /**
   * Breaks if an upload that never ends, as when the network drops during it, keeps the picture
   * button and the Save button blocked instead of failing with the picture error.
   */
  @Test
  fun anUploadThatNeverEndsFailsWithThePictureErrorAndFreesTheScreen() = runTest {
    val repository = RecordingUsersRepository(listOf(sara))
    val imageStorage = RecordingImageStorage(uploadGate = CompletableDeferred())
    val viewModel = createViewModel(repository = repository, imageStorage = imageStorage)
    advanceUntilIdle()

    viewModel.updateProfilePicture(StoredImage(File("new-picture.png")))
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertEquals(R.string.profile_picture_save_failed, state.errorMsg)
    assertFalse(state.isSaving)
    assertEquals(sara, state.user)
    assertTrue(repository.editedUsers.isEmpty())
  }

  /**
   * Breaks if a failed save of the user shows no error, keeps saving, or leaves the uploaded
   * picture.
   */
  @Test
  fun updateProfilePictureShowsErrorWhenUserUpdateFails() = runTest {
    val repository =
        RecordingUsersRepository(
            listOf(sara),
            editError = RuntimeException("offline"),
        )
    val imageStorage = RecordingImageStorage()
    val viewModel = createViewModel(repository = repository, imageStorage = imageStorage)

    advanceUntilIdle()
    viewModel.updateProfilePicture(StoredImage(File("new-picture.png")))
    advanceUntilIdle()

    assertEquals(R.string.profile_picture_save_failed, viewModel.uiState.value.errorMsg)
    assertEquals(listOf("https://example.com/new-picture.png"), imageStorage.deletedUrls)
    assertFalse(viewModel.uiState.value.isSaving)
  }

  /**
   * Breaks if a failure to delete the old picture shows no error, or loses the new picture already
   * saved.
   */
  @Test
  fun updateProfilePictureReportsOldPictureDeletionFailureAfterSaving() = runTest {
    val user = sara.copy(profilePictureUrl = "https://example.com/old-picture.png")
    val imageStorage = RecordingImageStorage(deleteError = RuntimeException("offline"))
    val viewModel =
        createViewModel(
            repository = RecordingUsersRepository(listOf(user)),
            imageStorage = imageStorage,
        )

    advanceUntilIdle()
    viewModel.updateProfilePicture(StoredImage(File("new-picture.png")))
    advanceUntilIdle()

    assertEquals(R.string.profile_picture_save_failed, viewModel.uiState.value.errorMsg)
    assertEquals(
        user.copy(profilePictureUrl = "https://example.com/new-picture.png"),
        viewModel.uiState.value.user,
    )
    assertFalse(viewModel.uiState.value.isSaving)
  }

  /** Breaks if a cancellation while deleting the old picture is swallowed or shown as an error. */
  @Test
  fun updateProfilePicturePropagatesOldPictureDeletionCancellation() = runTest {
    val user = sara.copy(profilePictureUrl = "https://example.com/old-picture.png")
    val imageStorage = RecordingImageStorage(deleteError = CancellationException("cancelled"))
    val repository = RecordingUsersRepository(listOf(user))
    val viewModel = createViewModel(repository = repository, imageStorage = imageStorage)

    advanceUntilIdle()
    viewModel.updateProfilePicture(StoredImage(File("new-picture.png")))
    advanceUntilIdle()

    assertEquals(1, repository.editedUsers.size)
    assertTrue(viewModel.uiState.value.isSaving)
    assertNull(viewModel.uiState.value.errorMsg)
  }

  /** Breaks if a failed cleanup of the uploaded picture hides the original save error. */
  @Test
  fun updateProfilePictureReportsCleanupDeletionFailure() = runTest {
    val repository =
        RecordingUsersRepository(
            listOf(sara),
            editError = RuntimeException("offline"),
        )
    val imageStorage = RecordingImageStorage(deleteError = RuntimeException("cleanup offline"))
    val viewModel = createViewModel(repository = repository, imageStorage = imageStorage)

    advanceUntilIdle()
    viewModel.updateProfilePicture(StoredImage(File("new-picture.png")))
    advanceUntilIdle()

    assertEquals(R.string.profile_picture_save_failed, viewModel.uiState.value.errorMsg)
    assertEquals(listOf("https://example.com/new-picture.png"), imageStorage.deletedUrls)
    assertFalse(viewModel.uiState.value.isSaving)
  }

  /** Breaks if saving without changes writes the user or starts saving. */
  @Test
  fun saveChangesDoesNothingWithoutChanges() = runTest {
    val repository = RecordingUsersRepository(listOf(sara))
    val viewModel = createViewModel(repository)
    advanceUntilIdle()

    viewModel.saveChanges()
    advanceUntilIdle()

    assertTrue(repository.editedUsers.isEmpty())
    assertFalse(viewModel.uiState.value.isSaving)
  }

  /** Breaks if saving during a reload writes the user or starts saving. */
  @Test
  fun saveChangesDoesNothingWhileReloading() = runTest {
    val repository = RecordingUsersRepository(listOf(sara))
    val viewModel = createViewModel(repository)
    advanceUntilIdle()
    viewModel.updateName("Sarah")

    repository.getGate = CompletableDeferred()
    viewModel.getUserInformation()
    assertTrue(viewModel.uiState.value.isLoading)
    viewModel.saveChanges()
    advanceUntilIdle()

    assertTrue(repository.editedUsers.isEmpty())
    assertFalse(viewModel.uiState.value.isSaving)
  }

  /**
   * Breaks if the state stops saving before the repository answers, or a second tap saves again.
   */
  @Test
  fun isSavingUntilTheRepositoryAnswersAndASecondTapIsIgnored() = runTest {
    val gate = CompletableDeferred<Unit>()
    val repository = RecordingUsersRepository(listOf(sara), editGate = gate)
    val viewModel = createViewModel(repository)
    advanceUntilIdle()

    viewModel.updateName("Sarah")
    viewModel.saveChanges()
    assertTrue(viewModel.uiState.value.isSaving)
    advanceUntilIdle()
    assertTrue(viewModel.uiState.value.isSaving)

    viewModel.saveChanges()
    advanceUntilIdle()
    assertEquals(1, repository.editedUsers.size)

    gate.complete(Unit)
    advanceUntilIdle()
    assertFalse(viewModel.uiState.value.isSaving)
    assertEquals(sara.copy(name = "Sarah"), viewModel.uiState.value.user)
  }

  /**
   * Breaks if typing during a save changes what is saved, or the new typing cannot be saved after.
   */
  @Test
  fun typingDuringASaveDoesNotChangeWhatIsSaved() = runTest {
    val gate = CompletableDeferred<Unit>()
    val repository = RecordingUsersRepository(listOf(sara), editGate = gate)
    val viewModel = createViewModel(repository)
    advanceUntilIdle()

    viewModel.updateName("Sarah")
    viewModel.saveChanges()
    advanceUntilIdle()
    viewModel.updateName("Sarita")
    gate.complete(Unit)
    advanceUntilIdle()

    assertEquals(listOf(sara.copy(name = "Sarah")), repository.editedUsers)
    val state = viewModel.uiState.value
    assertEquals(sara.copy(name = "Sarah"), state.user)
    assertEquals("Sarita", state.name)
    assertTrue(state.canSave)
    assertFalse(state.isSaved)
  }

  /** Breaks if typing surname during a save incorrectly considers the state saved. */
  @Test
  fun typingSurnameDuringASaveSetsIsSavedToFalse() = runTest {
    val gate = CompletableDeferred<Unit>()
    val repository = RecordingUsersRepository(listOf(sara), editGate = gate)
    val viewModel = createViewModel(repository)
    advanceUntilIdle()

    viewModel.updateName("Sarah")
    viewModel.saveChanges()
    advanceUntilIdle()
    viewModel.updateSurname("Keller Jr.")
    gate.complete(Unit)
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertFalse(state.isSaved)
  }

  /** Breaks if completing a save without typing sets isSaved to false. */
  @Test
  fun typingNothingDuringASaveSetsIsSavedToTrue() = runTest {
    val gate = CompletableDeferred<Unit>()
    val repository = RecordingUsersRepository(listOf(sara), editGate = gate)
    val viewModel = createViewModel(repository)
    advanceUntilIdle()

    viewModel.updateName("Sarah")
    viewModel.saveChanges()
    advanceUntilIdle()
    gate.complete(Unit)
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertTrue(state.isSaved)
  }

  /** Breaks if a failed save shows no error, loses the typed values, or cannot be retried. */
  @Test
  fun saveFailureShowsErrorMsgAndCanBeRetried() = runTest {
    val repository =
        RecordingUsersRepository(listOf(sara), editError = RuntimeException("Network down"))
    val viewModel = createViewModel(repository)
    advanceUntilIdle()
    viewModel.updateName("Sarah")
    viewModel.saveChanges()
    advanceUntilIdle()

    val failed = viewModel.uiState.value
    assertFalse(failed.isSaving)
    assertEquals(R.string.profile_save_failed, failed.errorMsg)
    assertEquals(sara, failed.user)
    assertEquals("Sarah", failed.name)
    assertTrue(failed.canSave)

    repository.editError = null
    viewModel.saveChanges()
    assertNull(viewModel.uiState.value.errorMsg)
    advanceUntilIdle()

    val saved = viewModel.uiState.value
    assertNull(saved.errorMsg)
    assertTrue(saved.isSaved)
    assertEquals(sara.copy(name = "Sarah"), saved.user)
    assertEquals(sara.copy(name = "Sarah"), repository.getUser(sara.uid))
  }

  /**
   * Breaks if a successful sign-out does not end signed out without error, or signing out again
   * calls the repository.
   */
  @Test
  fun signOutSuccessSetsSignedOut() = runTest {
    val viewModel = createViewModel()
    advanceUntilIdle()

    viewModel.signOut()
    advanceUntilIdle()

    assertEquals(1, authRepository.signOutCount)
    assertTrue(viewModel.uiState.value.signedOut)
    assertFalse(viewModel.uiState.value.isSigningOut)
    assertNull(viewModel.uiState.value.errorMsg)

    viewModel.signOut()
    advanceUntilIdle()
    assertEquals(1, authRepository.signOutCount)
  }

  /** Breaks if a failed sign-out shows no error, ends signed out, or cannot be retried. */
  @Test
  fun signOutFailureShowsErrorMsgAndCanBeRetried() = runTest {
    authRepository.signOutResult = Result.failure(RuntimeException("Network down"))
    val viewModel = createViewModel()
    advanceUntilIdle()
    viewModel.signOut()
    advanceUntilIdle()

    val failed = viewModel.uiState.value
    assertFalse(failed.signedOut)
    assertFalse(failed.isSigningOut)
    assertEquals(R.string.profile_sign_out_failed, failed.errorMsg)

    authRepository.signOutResult = Result.success(Unit)
    viewModel.signOut()
    advanceUntilIdle()

    assertEquals(2, authRepository.signOutCount)
    assertTrue(viewModel.uiState.value.signedOut)
  }

  /**
   * Breaks if the state stops signing out before the repository answers, or a second tap signs out
   * again.
   */
  @Test
  fun isSigningOutUntilTheRepositoryAnswersAndASecondTapIsIgnored() = runTest {
    val gate = CompletableDeferred<Unit>()
    authRepository.signOutGate = gate
    val viewModel = createViewModel()
    advanceUntilIdle()

    viewModel.signOut()
    assertTrue(viewModel.uiState.value.isSigningOut)
    advanceUntilIdle()
    assertTrue(viewModel.uiState.value.isSigningOut)
    assertFalse(viewModel.uiState.value.signedOut)

    viewModel.signOut()
    advanceUntilIdle()
    assertEquals(1, authRepository.signOutCount)

    gate.complete(Unit)
    advanceUntilIdle()
    assertTrue(viewModel.uiState.value.signedOut)
    assertEquals(1, authRepository.signOutCount)
  }

  /** Breaks if typing or saving works while signing out or once signed out. */
  @Test
  fun editingIsIgnoredWhileSigningOutAndOnceSignedOut() = runTest {
    val gate = CompletableDeferred<Unit>()
    authRepository.signOutGate = gate
    val repository = RecordingUsersRepository(listOf(sara))
    val viewModel = createViewModel(repository)
    advanceUntilIdle()
    viewModel.updateName("Sarah")
    viewModel.signOut()
    advanceUntilIdle()

    // Tries to type and save, then checks that nothing changed
    fun assertEditingIsIgnored() {
      viewModel.updateName("Sarita")
      viewModel.updateSurname("Muller")
      viewModel.saveChanges()
      advanceUntilIdle()
      val state = viewModel.uiState.value
      assertEquals("Sarah", state.name)
      assertEquals(sara.surname, state.surname)
      assertFalse(state.isSaving)
      assertTrue(repository.editedUsers.isEmpty())
    }

    assertEditingIsIgnored()

    gate.complete(Unit)
    advanceUntilIdle()
    assertTrue(viewModel.uiState.value.signedOut)
    assertEditingIsIgnored()
  }

  /** Breaks if clearErrorMsg keeps the error. */
  @Test
  fun clearErrorMsgRemovesTheErrorMsg() = runTest {
    val viewModel = createViewModel(uId = "unknown")
    advanceUntilIdle()
    assertNotNull(viewModel.uiState.value.errorMsg)

    viewModel.clearErrorMsg()

    assertNull(viewModel.uiState.value.errorMsg)
  }

  /** Breaks if updateEmail does not keep the typed email or leaves an error. */
  @Test
  fun updateEmailUpdatesEmailAndClearsError() = runTest {
    val viewModel = createViewModel()
    advanceUntilIdle()
    viewModel.updateEmail("test@example.com")
    assertEquals("test@example.com", viewModel.uiState.value.email)
    assertNull(viewModel.uiState.value.errorMsg)
  }

  /** Breaks if updatePassword does not keep the typed password or leaves an error. */
  @Test
  fun updatePasswordUpdatesPasswordAndClearsError() = runTest {
    val viewModel = createViewModel()
    advanceUntilIdle()
    viewModel.updatePassword("password123")
    assertEquals("password123", viewModel.uiState.value.password)
    assertNull(viewModel.uiState.value.errorMsg)
  }

  /** Breaks if the password starts visible or togglePasswordVisibility does not switch it. */
  @Test
  fun togglePasswordVisibilityTogglesState() = runTest {
    val viewModel = createViewModel()
    advanceUntilIdle()
    assertFalse(viewModel.uiState.value.isPasswordVisible)
    viewModel.togglePasswordVisibility()
    assertTrue(viewModel.uiState.value.isPasswordVisible)
    viewModel.togglePasswordVisibility()
    assertFalse(viewModel.uiState.value.isPasswordVisible)
  }

  /**
   * Breaks if showing the upgrade sheet does not open it for an anonymous user, or hiding it does
   * not close it and clear the typed email and password.
   */
  @Test
  fun upgradeSheetStateIncludesVisibilityAndCredentialReset() = runTest {
    val firebaseUser = mockk<FirebaseUser> { every { isAnonymous } returns true }
    val authRepo =
        object : FakeAuthRepository() {
          override val currentUser = firebaseUser
        }
    val viewModel = createViewModel(authRepository = authRepo)
    advanceUntilIdle()

    viewModel.updateEmail("test@example.com")
    viewModel.updatePassword("password")
    viewModel.showUpgradeSheet()
    assertEquals(ProfileDialog.UPGRADE_SHEET, viewModel.uiState.value.activeDialog)

    viewModel.hideUpgradeSheet()
    assertNull(viewModel.uiState.value.activeDialog)
    assertEquals("", viewModel.uiState.value.email)
    assertEquals("", viewModel.uiState.value.password)
  }

  /**
   * Breaks if showing or hiding the sign out warning does not toggle activeDialog for anonymous
   * users.
   */
  @Test
  fun signOutWarningStateToggles() = runTest {
    val firebaseUser = mockk<FirebaseUser> { every { isAnonymous } returns true }
    val authRepo =
        object : FakeAuthRepository() {
          override val currentUser = firebaseUser
        }
    val viewModel = createViewModel(authRepository = authRepo)
    advanceUntilIdle()

    viewModel.showSignOutWarning()
    assertEquals(ProfileDialog.SIGN_OUT_WARNING, viewModel.uiState.value.activeDialog)

    viewModel.hideSignOutWarning()
    assertNull(viewModel.uiState.value.activeDialog)
  }

  /** Breaks if guest dialogs can be opened for a non-anonymous user. */
  @Test
  fun guestDialogsIgnoredWhenUserIsNotAnonymous() = runTest {
    val firebaseUser = mockk<FirebaseUser> { every { isAnonymous } returns false }
    val authRepo =
        object : FakeAuthRepository() {
          override val currentUser = firebaseUser
        }
    val viewModel = createViewModel(authRepository = authRepo)
    advanceUntilIdle()

    viewModel.showUpgradeSheet()
    assertNull(viewModel.uiState.value.activeDialog)

    viewModel.showSignOutWarning()
    assertNull(viewModel.uiState.value.activeDialog)
  }

  /** Breaks if activeDialog is not cleared when a user is no longer anonymous. */
  @Test
  fun guestDialogClearedWhenUserNoLongerAnonymous() = runTest {
    var isAnon = true
    val firebaseUser = mockk<FirebaseUser> { every { isAnonymous } answers { isAnon } }
    val authRepo =
        object : FakeAuthRepository() {
          override val currentUser = firebaseUser
        }
    val viewModel = createViewModel(authRepository = authRepo)
    advanceUntilIdle()

    viewModel.showUpgradeSheet()
    assertEquals(ProfileDialog.UPGRADE_SHEET, viewModel.uiState.value.activeDialog)

    isAnon = false
    viewModel.getUserInformation()
    advanceUntilIdle()

    assertNull(viewModel.uiState.value.activeDialog)
  }

  /** Breaks if upgrading with a blank email and password shows no error. */
  @Test
  fun upgradeWithEmailWithBlankFieldsShowsError() = runTest {
    val firebaseUser = mockk<FirebaseUser> { every { isAnonymous } returns true }
    val authRepo =
        object : FakeAuthRepository() {
          override val currentUser = firebaseUser
        }
    val viewModel =
        createViewModel(
            repository = RecordingUsersRepository(listOf(sara)),
            authRepository = authRepo,
        )
    advanceUntilIdle()

    viewModel.updateEmail("")
    viewModel.updatePassword("")
    viewModel.upgradeWithEmail()
    assertEquals(R.string.profile_anon_upgrade_failed, viewModel.uiState.value.errorMsg)
  }

  /**
   * Breaks if upgrading with email does not invoke sign-up with typed credentials and refresh user
   * state when account is anonymous.
   */
  @Test
  fun upgradeWithEmailSuccessRefreshesUser() = runTest {
    var isAnon = true
    val firebaseUser = mockk<FirebaseUser> { every { isAnonymous } answers { isAnon } }
    val authRepo =
        object : FakeAuthRepository() {
          override val currentUser = firebaseUser

          override suspend fun signUpWithEmailAndPassword(
              email: String,
              password: String,
          ): Result<FirebaseUser> {
            isAnon = false
            return super.signUpWithEmailAndPassword(email, password)
          }
        }
    authRepo.signUpResult = Result.success(firebaseUser)
    val viewModel =
        createViewModel(
            repository = RecordingUsersRepository(listOf(sara)),
            authRepository = authRepo,
        )
    advanceUntilIdle()
    assertTrue(viewModel.uiState.value.isUserAnonymous)

    viewModel.updateEmail("sara@epfl.ch")
    viewModel.updatePassword("secret123")
    viewModel.upgradeWithEmail()
    advanceUntilIdle()

    assertEquals(1, authRepo.signUpCallCount)
    assertEquals("sara@epfl.ch" to "secret123", authRepo.lastSignUpCredentials)
    assertNull(viewModel.uiState.value.errorMsg)
    assertFalse(viewModel.uiState.value.isLoading)
    assertFalse(viewModel.uiState.value.isUserAnonymous)
  }

  /** Breaks if a refused sign-up shows no upgrade error or keeps loading. */
  @Test
  fun upgradeWithEmailFailureShowsError() = runTest {
    val firebaseUser = mockk<FirebaseUser> { every { isAnonymous } returns true }
    val authRepo =
        object : FakeAuthRepository() {
          override val currentUser = firebaseUser
        }
    authRepo.signUpResult = Result.failure(RuntimeException("Invalid credentials"))
    val viewModel =
        createViewModel(
            repository = RecordingUsersRepository(listOf(sara)),
            authRepository = authRepo,
        )
    advanceUntilIdle()

    viewModel.updateEmail("sara@epfl.ch")
    viewModel.updatePassword("wrongpassword")
    viewModel.upgradeWithEmail()
    advanceUntilIdle()

    assertEquals(R.string.profile_anon_upgrade_failed, viewModel.uiState.value.errorMsg)
    assertFalse(viewModel.uiState.value.isLoading)
  }

  /**
   * Breaks if an upgrade refused for an email already used, a weak password or no network says only
   * "Unable to upgrade your profile." instead of the reason the user can act on.
   */
  @Test
  fun aRefusedUpgradeSaysWhyWhenTheUserCanFixIt() = runTest {
    val reasons =
        mapOf(
            EmailAlreadyUsedException() to R.string.auth_email_already_used,
            WeakPasswordException() to R.string.auth_weak_password,
            NoNetworkException() to R.string.auth_no_network,
        )
    val firebaseUser = mockk<FirebaseUser> { every { isAnonymous } returns true }
    val authRepo =
        object : FakeAuthRepository() {
          override val currentUser = firebaseUser
        }
    val viewModel = createViewModel(authRepository = authRepo)
    advanceUntilIdle()

    reasons.forEach { (refusal, message) ->
      authRepo.signUpResult = Result.failure(refusal)
      viewModel.updateEmail("sara@epfl.ch")
      viewModel.updatePassword("short")
      viewModel.upgradeWithEmail()
      advanceUntilIdle()

      assertEquals(message, viewModel.uiState.value.errorMsg)
      assertFalse(viewModel.uiState.value.isLoading)
    }
  }

  /** Breaks if a sign-up that throws shows no upgrade error or keeps loading. */
  @Test
  fun upgradeWithEmailThrownExceptionShowsError() = runTest {
    val firebaseUser = mockk<FirebaseUser> { every { isAnonymous } returns true }
    val authRepo =
        object : FakeAuthRepository() {
          override val currentUser = firebaseUser

          override suspend fun signUpWithEmailAndPassword(
              email: String,
              password: String,
          ): Result<FirebaseUser> {
            throw RuntimeException("Network down")
          }
        }
    val viewModel =
        createViewModel(
            repository = RecordingUsersRepository(listOf(sara)),
            authRepository = authRepo,
        )
    advanceUntilIdle()

    viewModel.updateEmail("sara@epfl.ch")
    viewModel.updatePassword("secret123")
    viewModel.upgradeWithEmail()
    advanceUntilIdle()

    assertEquals(R.string.profile_anon_upgrade_failed, viewModel.uiState.value.errorMsg)
    assertFalse(viewModel.uiState.value.isLoading)
  }

  /** Breaks if a user who is not anonymous can sign up from the upgrade. */
  @Test
  fun upgradeWithEmailIgnoredWhenNotAnonymous() = runTest {
    val firebaseUser = mockk<FirebaseUser> { every { isAnonymous } returns false }
    val authRepo =
        object : FakeAuthRepository() {
          override val currentUser = firebaseUser
        }
    val viewModel =
        createViewModel(
            repository = RecordingUsersRepository(listOf(sara)),
            authRepository = authRepo,
        )
    advanceUntilIdle()

    viewModel.updateEmail("sara@epfl.ch")
    viewModel.updatePassword("secret123")
    viewModel.upgradeWithEmail()
    advanceUntilIdle()

    assertEquals(0, authRepo.signUpCallCount)
    assertNull(viewModel.uiState.value.errorMsg)
  }

  /**
   * Breaks if upgrading an account does not close the sheet and update the guest flag when profile
   * reload fails.
   */
  @Test
  fun upgradeSuccessWithReloadFailureClosesSheetAndUpdatesGuestFlag() = runTest {
    val initialUser = mockk<FirebaseUser> { every { isAnonymous } returns true }
    val upgradedUser = mockk<FirebaseUser> { every { isAnonymous } returns false }
    val authRepo =
        object : FakeAuthRepository() {
          override val currentUser = initialUser
        }
    authRepo.signUpResult = Result.success(upgradedUser)
    val usersRepo = RecordingUsersRepository(listOf(sara))
    val viewModel = createViewModel(repository = usersRepo, authRepository = authRepo)
    advanceUntilIdle()
    assertTrue(viewModel.uiState.value.isUserAnonymous)

    usersRepo.getError = RuntimeException("Load failed")
    viewModel.showUpgradeSheet()
    viewModel.updateEmail("sara@epfl.ch")
    viewModel.updatePassword("secret123")
    viewModel.upgradeWithEmail()
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertNull(state.activeDialog)
    assertFalse(state.isUserAnonymous)
    assertEquals(R.string.profile_load_failed, state.errorMsg)
  }

  /** Breaks if upgradeWithGoogle does not sign in with Google and update user state on success. */
  @Test
  fun upgradeWithGoogleSuccessUpdatesState() = runTest {
    val firebaseUser = mockk<FirebaseUser> { every { isAnonymous } returns false }
    val authRepo =
        object : FakeAuthRepository() {
          private var user: FirebaseUser? = mockk { every { isAnonymous } returns true }
          override val currentUser: FirebaseUser?
            get() = user

          override suspend fun signInWithGoogle(credential: Credential): Result<FirebaseUser> {
            user = firebaseUser
            return Result.success(firebaseUser)
          }
        }
    val credential = mockk<Credential>()
    val viewModel =
        createViewModel(
            repository = RecordingUsersRepository(listOf(sara)),
            authRepository = authRepo,
        )
    advanceUntilIdle()

    viewModel.upgradeWithGoogle(credential)
    advanceUntilIdle()

    assertNull(viewModel.uiState.value.errorMsg)
    assertFalse(viewModel.uiState.value.isLoading)
    assertFalse(viewModel.uiState.value.isUserAnonymous)
  }

  /** Breaks if upgradeWithGoogle attempts to upgrade when the user is not anonymous. */
  @Test
  fun upgradeWithGoogleIgnoredWhenNotAnonymous() = runTest {
    var signInCalled = false
    val authRepo =
        object : FakeAuthRepository() {
          override suspend fun signInWithGoogle(credential: Credential): Result<FirebaseUser> {
            signInCalled = true
            return Result.failure(RuntimeException("Should not be called"))
          }
        }
    val viewModel =
        createViewModel(
            repository = RecordingUsersRepository(listOf(sara)),
            authRepository = authRepo,
        )
    advanceUntilIdle()
    assertFalse(viewModel.uiState.value.isUserAnonymous)

    viewModel.upgradeWithGoogle(mockk())
    advanceUntilIdle()

    assertFalse(signInCalled)
    assertFalse(viewModel.uiState.value.isLoading)
  }

  /**
   * Breaks if a Google upgrade error with an exception does not show the upgrade failure, or leaves
   * the loading on.
   */
  @Test
  fun handleGoogleUpgradeErrorWithExceptionSetsErrorMsg() = runTest {
    val viewModel = createViewModel()
    advanceUntilIdle()

    viewModel.handleGoogleUpgradeError(RuntimeException("Google error"))

    assertEquals(R.string.profile_anon_upgrade_failed, viewModel.uiState.value.errorMsg)
    assertFalse(viewModel.uiState.value.isLoading)
  }

  /**
   * Breaks if a Google upgrade error without an exception does not show the upgrade failure, or
   * leaves the loading on.
   */
  @Test
  fun handleGoogleUpgradeErrorWithNullSetsErrorMsg() = runTest {
    val viewModel = createViewModel()
    advanceUntilIdle()

    viewModel.handleGoogleUpgradeError(null)

    assertEquals(R.string.profile_anon_upgrade_failed, viewModel.uiState.value.errorMsg)
    assertFalse(viewModel.uiState.value.isLoading)
  }

  /**
   * Breaks if upgradeAccount does not preserve activeDialog when the upgraded user remains
   * anonymous.
   */
  @Test
  fun upgradeAccountWithStillAnonymousUserKeepsActiveDialog() = runTest {
    val stillAnonUser = mockk<FirebaseUser> { every { isAnonymous } returns true }
    val authRepo =
        object : FakeAuthRepository() {
          override val currentUser: FirebaseUser = stillAnonUser

          override suspend fun signInWithGoogle(credential: Credential): Result<FirebaseUser> {
            return Result.success(stillAnonUser)
          }
        }
    val viewModel =
        createViewModel(
            repository = RecordingUsersRepository(listOf(sara)),
            authRepository = authRepo,
        )
    advanceUntilIdle()
    assertTrue(viewModel.uiState.value.isUserAnonymous)
    viewModel.showUpgradeSheet()
    assertEquals(ProfileDialog.UPGRADE_SHEET, viewModel.uiState.value.activeDialog)

    viewModel.upgradeWithGoogle(mockk())
    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.isUserAnonymous)
    assertEquals(ProfileDialog.UPGRADE_SHEET, viewModel.uiState.value.activeDialog)
    assertFalse(viewModel.uiState.value.isLoading)
  }

  /**
   * Breaks if upgradeAccount does not fall back to authRepository.currentUser when upgradedUser is
   * not a FirebaseUser.
   */
  @Test
  fun upgradeAccountFallsBackToCurrentUserWhenUpgradedUserNotFirebaseUser() = runTest {
    val anonUser = mockk<FirebaseUser> { every { isAnonymous } returns true }
    val authRepo =
        object : FakeAuthRepository() {
          override val currentUser: FirebaseUser = anonUser

          @Suppress("UNCHECKED_CAST")
          override suspend fun signInWithGoogle(credential: Credential): Result<FirebaseUser> {
            return Result.success("NotAFirebaseUser") as Result<FirebaseUser>
          }
        }
    val viewModel =
        createViewModel(
            repository = RecordingUsersRepository(listOf(sara)),
            authRepository = authRepo,
        )
    advanceUntilIdle()
    assertTrue(viewModel.uiState.value.isUserAnonymous)
    viewModel.showUpgradeSheet()
    assertEquals(ProfileDialog.UPGRADE_SHEET, viewModel.uiState.value.activeDialog)

    viewModel.upgradeWithGoogle(mockk())
    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.isUserAnonymous)
    assertEquals(ProfileDialog.UPGRADE_SHEET, viewModel.uiState.value.activeDialog)
    assertFalse(viewModel.uiState.value.isLoading)
  }

  /**
   * Breaks if upgradeWithGoogle with context does not request credentials and update state on
   * success.
   */
  @Test
  fun upgradeWithGoogleContextSuccessUpdatesState() = runTest {
    val context = mockk<Context>()
    val credentialManager = mockk<CredentialManager>()
    val credential = mockk<Credential>()
    val response = mockk<GetCredentialResponse>()
    val firebaseUser = mockk<FirebaseUser> { every { isAnonymous } returns false }
    every { context.getString(R.string.default_web_client_id) } returns "client-id"
    coEvery { credentialManager.getCredential(context, any<GetCredentialRequest>()) } returns
        response
    every { response.credential } returns credential

    val authRepo =
        object : FakeAuthRepository() {
          private var user: FirebaseUser? = mockk { every { isAnonymous } returns true }
          override val currentUser: FirebaseUser?
            get() = user

          override suspend fun signInWithGoogle(credential: Credential): Result<FirebaseUser> {
            user = firebaseUser
            return Result.success(firebaseUser)
          }
        }
    val viewModel =
        createViewModel(
            repository = RecordingUsersRepository(listOf(sara)),
            authRepository = authRepo,
        )
    advanceUntilIdle()

    viewModel.upgradeWithGoogle(context, credentialManager)
    advanceUntilIdle()

    assertNull(viewModel.uiState.value.errorMsg)
    assertFalse(viewModel.uiState.value.isLoading)
    assertFalse(viewModel.uiState.value.isUserAnonymous)
  }

  /**
   * Breaks if a failure to get the Google credential does not show the upgrade failure, or leaves
   * the loading on.
   */
  @Test
  fun upgradeWithGoogleContextFailureShowsError() = runTest {
    val context = mockk<Context>()
    val credentialManager = mockk<CredentialManager>()
    every { context.getString(R.string.default_web_client_id) } returns "client-id"
    coEvery { credentialManager.getCredential(context, any<GetCredentialRequest>()) } throws
        RuntimeException("Failed")

    val firebaseUser = mockk<FirebaseUser> { every { isAnonymous } returns true }
    val authRepo =
        object : FakeAuthRepository() {
          override val currentUser = firebaseUser
        }
    val viewModel =
        createViewModel(
            repository = RecordingUsersRepository(listOf(sara)),
            authRepository = authRepo,
        )
    advanceUntilIdle()

    viewModel.upgradeWithGoogle(context, credentialManager)
    advanceUntilIdle()

    assertEquals(R.string.profile_anon_upgrade_failed, viewModel.uiState.value.errorMsg)
    assertFalse(viewModel.uiState.value.isLoading)
  }

  /** Breaks if a Google sign-in cancelled by the user leaves the loading on or shows an error. */
  @Test
  fun upgradeWithGoogleContextCancellationResetsLoading() = runTest {
    val context = mockk<Context>()
    val credentialManager = mockk<CredentialManager>()
    every { context.getString(R.string.default_web_client_id) } returns "client-id"
    coEvery { credentialManager.getCredential(context, any<GetCredentialRequest>()) } throws
        CancellationException("Cancelled")

    val firebaseUser = mockk<FirebaseUser> { every { isAnonymous } returns true }
    val authRepo =
        object : FakeAuthRepository() {
          override val currentUser = firebaseUser
        }
    val viewModel =
        createViewModel(
            repository = RecordingUsersRepository(listOf(sara)),
            authRepository = authRepo,
        )
    advanceUntilIdle()

    viewModel.upgradeWithGoogle(context, credentialManager)
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isLoading)
    assertNull(viewModel.uiState.value.errorMsg)
  }
}
