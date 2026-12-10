// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored by Copilot
// Co-authored-by: Gemini <noreply@google.com>
package com.android.festivar.ui.profile

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.util.Log
import android.webkit.MimeTypeMap
import androidx.annotation.StringRes
import androidx.credentials.Credential
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.festivar.R
import com.android.festivar.model.authentication.AuthRepository
import com.android.festivar.model.authentication.EmailAlreadyUsedException
import com.android.festivar.model.authentication.NoNetworkException
import com.android.festivar.model.authentication.WeakPasswordException
import com.android.festivar.model.datarepository.DataRepository
import com.android.festivar.model.images.StoredImage
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepository
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.firebase.auth.FirebaseUser
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val LOG_TAG = "ProfileViewModel"
private const val MAX_PROFILE_PICTURE_SIZE_BYTES = 10L * 1024L * 1024L

// Firebase Storage retries a stalled upload for ten minutes; the edit button waits this long.
private const val PICTURE_UPLOAD_TIMEOUT_MS = 60_000L

internal fun isProfilePictureTooLarge(sizeBytes: Long): Boolean =
    sizeBytes > MAX_PROFILE_PICTURE_SIZE_BYTES

/** Represents an overlay dialog that can be shown to a guest user on the profile screen. */
enum class ProfileDialog {
  UPGRADE_SHEET,
  SIGN_OUT_WARNING,
}

/**
 * Represents the UI state of the Profile screen.
 *
 * @property user The signed in [User]. The object is here even if there is the [name] and [surname]
 *   properties because it contains the initial information, it will be updated only if the changes
 *   are saved.
 * @property name The name of the [User], contains the current value that is written, may contain
 *   the modified value that is not saved.
 * @property surname The surname of the [User], contains the current value that is written, may
 *   contain the modified value that is not saved.
 * @property errorMsg The string resource of the last failure, or null.
 * @property isLoading Whether the [User] item is currently being fetched.
 * @property isSaving Whether the [User] item is being saved and updated with the new values.
 * @property signedOut Whether the [User] signs out, keeps the information to block any other
 *   operation when the disconnection is occurred.
 * @property isSigningOut Whether the [User] is currently in the process of signing out, it blocks
 *   any other operation while trying to disconnect the [User].
 * @property activeDialog The active guest dialog shown on the screen, or null.
 */
data class ProfileUIState(
    val user: User? = null,
    val name: String = "",
    val surname: String = "",
    @StringRes val errorMsg: Int? = null,
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val isSaved: Boolean = false,
    val signedOut: Boolean = false,
    val isSigningOut: Boolean = false,
    val isUserAnonymous: Boolean = false,
    val email: String = "",
    val password: String = "",
    val isPasswordVisible: Boolean = false,
    val activeDialog: ProfileDialog? = null,
) {
  /**
   * Whether the Save changes button can be pressed: the profile is loaded, no save is running, no
   * field is blank, and at least one field differs from the saved [user], the surname and name are
   * valid.
   *
   * The use of `.trim()` allows to delete the precedent and final spaces entered.
   */
  val canSave: Boolean
    get() {
      val original = user ?: return false
      val changed = name.trim() != original.name || surname.trim() != original.surname
      return !isSaving &&
          name.isNotBlank() &&
          surname.isNotBlank() &&
          changed &&
          !signedOut &&
          !isSigningOut &&
          !nameInvalid &&
          !surnameInvalid
    }

  val nameInvalid: Boolean
    get() = !isValidNameInput(name)

  val surnameInvalid: Boolean
    get() = !isValidNameInput(surname)

  /**
   * Utility function that checks whether the given input is plain text and doesn't contain emojis,
   * numbers, special characters and not wanted punctuation (at the exception of ` `, `-`, `’` and
   * `'`) and at least one letter is necessary. Those restrictions are the ones that determine if a
   * name is valid or not.
   *
   * @param input The input [String] we want to verify.
   * @return True if the given [input] is plain text with some punctuation allowed, false otherwise.
   */
  private fun isValidNameInput(input: String): Boolean {
    return input.all { it.isLetter() || it == ' ' || it == '-' || it == '\'' || it == '’' } &&
        input.any { it.isLetter() }
  }
}

/**
 * ViewModel of the Profile screen.
 *
 * Manages the UI state by fetching the [User] item through the [UsersRepository].
 *
 * @property dataRepository The repository giving access to the [UsersRepository], used to fetch and
 *   edit the [User] item, and to the [AuthRepository], used to sign the [User] out.
 * @property uId The current [User] unique identifier.
 * @property pictureUploadTimeoutMs The time a new profile picture may take to upload, in
 *   milliseconds. A longer upload fails like a refused one.
 */
class ProfileViewModel(
    private val dataRepository: DataRepository,
    private val uId: String,
    private val ioDispatcher: CoroutineDispatcher = IO,
    private val pictureUploadTimeoutMs: Long = PICTURE_UPLOAD_TIMEOUT_MS,
) : ViewModel() {

  private val repository: UsersRepository = dataRepository.usersRepository
  private val authRepository: AuthRepository = dataRepository.authRepository
  private val imageStorage = dataRepository.imageStorage

  private val _uiState = MutableStateFlow(ProfileUIState())
  val uiState: StateFlow<ProfileUIState> = _uiState.asStateFlow()

  /** Initialisation block that loads all data to be ready for display. */
  init {
    getUserInformation()
  }

  /** Clears the error message in the UI state. */
  fun clearErrorMsg() {
    _uiState.update { it.copy(errorMsg = null) }
  }

  /**
   * Sets the name typed in the Name field. The saved [ProfileUIState.user] is not changed. The
   * function is stopped/canceled if the user is signing out as he cannot modify anything anymore or
   * if the screen is still loading.
   *
   * @param name The name that is being typed.
   */
  fun updateName(name: String) {
    if (_uiState.value.signedOut || _uiState.value.isSigningOut || uiState.value.isLoading) return
    _uiState.update { it.copy(name = name, isSaved = false) }
  }

  /**
   * Sets the surname typed in the Surname field. The saved [ProfileUIState.user] is not changed.
   * The function is stopped/canceled if the user is signing out as he cannot modify anything
   * anymore or if the screen is still loading.
   *
   * @param surname The surname that is being typed.
   */
  fun updateSurname(surname: String) {
    if (_uiState.value.signedOut || _uiState.value.isSigningOut || uiState.value.isLoading) return
    _uiState.update { it.copy(surname = surname, isSaved = false) }
  }

  /**
   * Function that saves the typed name and surname in the repository. Does nothing unless
   * [ProfileUIState.canSave], and checks [ProfileUIState.isSaving] so that a second tap will do
   * nothing until the save is completed or fails.
   */
  fun saveChanges() {
    // Does nothing unless the changes can be saved and the profile is loaded.
    if (!_uiState.value.canSave || _uiState.value.isLoading) return

    val state = _uiState.value

    val original = requireNotNull(state.user)

    // Built from the fields as they are now, so typing during the save does not change what is
    // saved. copy keeps the email, joined events and assigned tasks of the original user.
    val newUser =
        original.copy(
            name = state.name.trim(),
            surname = state.surname.trim(),
        )

    // Set the current state to saving.
    _uiState.update { it.copy(isSaving = true, errorMsg = null) }

    // Save the user modifications into the repository.
    viewModelScope.launch {
      try {

        repository.editUser(uId, newUser)
        val currentState = _uiState.value
        val matchesSnapshot =
            currentState.name.trim() == newUser.name &&
                currentState.surname.trim() == newUser.surname
        _uiState.update { it.copy(user = newUser, isSaving = false, isSaved = matchesSnapshot) }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(LOG_TAG, "Error saving user $uId", e)
        _uiState.update { it.copy(isSaving = false, errorMsg = R.string.profile_save_failed) }
      }
    }
  }

  /**
   * Uploads and saves a new profile picture. The previous picture is deleted after the user points
   * to the new one.
   */
  fun updateProfilePicture(storedImage: StoredImage) {
    if (!canUpdateProfilePicture()) return
    if (isProfilePictureTooLarge(storedImage.file.length())) {
      _uiState.update { it.copy(errorMsg = R.string.profile_picture_too_large) }
      return
    }

    _uiState.update { it.copy(isSaving = true, errorMsg = null) }

    viewModelScope.launch { saveProfilePicture(storedImage) }
  }

  /** Copies the selected content URI and saves it as the user's profile picture. */
  fun updateProfilePicture(uri: Uri, contentResolver: ContentResolver, cacheDir: File) {
    if (!canUpdateProfilePicture()) return

    _uiState.update { it.copy(isSaving = true, errorMsg = null) }
    viewModelScope.launch {
      var temporaryFile: File? = null
      try {
        val extension =
            MimeTypeMap.getSingleton().getExtensionFromMimeType(contentResolver.getType(uri))
                ?: "jpg"
        val storedImage: StoredImage? =
            withContext(ioDispatcher) {
              val file = File.createTempFile("profile-picture-", ".$extension", cacheDir)
              try {
                val input =
                    contentResolver.openInputStream(uri)
                        ?: error("Unable to read selected profile picture.")
                input.use { FileOutputStream(file).use { output -> input.copyTo(output) } }
                if (isProfilePictureTooLarge(file.length())) {
                  deleteTemporaryProfilePicture(file)
                  null
                } else {
                  StoredImage(file)
                }
              } catch (e: Exception) {
                deleteTemporaryProfilePicture(file)
                throw e
              }
            }
        if (storedImage == null) {
          _uiState.update {
            it.copy(isSaving = false, errorMsg = R.string.profile_picture_too_large)
          }
        } else {
          temporaryFile = storedImage.file
          saveProfilePicture(storedImage)
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(LOG_TAG, "Unable to read selected profile picture", e)
        _uiState.update {
          it.copy(isSaving = false, errorMsg = R.string.profile_picture_save_failed)
        }
      } finally {
        temporaryFile?.let { file ->
          withContext(NonCancellable + ioDispatcher) { deleteTemporaryProfilePicture(file) }
        }
      }
    }
  }

  private fun deleteTemporaryProfilePicture(file: File) {
    if (file.exists() && !file.delete()) {
      Log.w(LOG_TAG, "Could not delete temporary profile picture ${file.path}")
    }
  }

  /**
   * Whether a new picture can be saved now. Offline, the upload would wait for minutes, so the user
   * is told at once that it needs a connection.
   */
  private fun canUpdateProfilePicture(): Boolean {
    val state = _uiState.value
    val canUpdate =
        state.user != null &&
            !state.isLoading &&
            !state.isSaving &&
            !state.signedOut &&
            !state.isSigningOut
    if (canUpdate && !dataRepository.isOnline()) {
      _uiState.update { it.copy(errorMsg = R.string.profile_picture_needs_connection) }
      return false
    }
    return canUpdate
  }

  private suspend fun saveProfilePicture(storedImage: StoredImage) {
    val original = requireNotNull(_uiState.value.user)
    var newPictureUrl: String? = null
    try {
      newPictureUrl =
          withTimeoutOrNull(pictureUploadTimeoutMs) { imageStorage.upload(storedImage, "pfp") }
              ?: throw IOException(
                  "The picture upload took longer than $pictureUploadTimeoutMs ms."
              )
      val updatedUser = original.copy(profilePictureUrl = newPictureUrl)
      repository.editUser(uId, updatedUser)

      val oldPictureUrl = original.profilePictureUrl
      var oldPictureDeletionFailed = false
      if (!oldPictureUrl.isNullOrBlank() && oldPictureUrl != newPictureUrl) {
        try {
          imageStorage.delete(oldPictureUrl)
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.e(LOG_TAG, "Error deleting old profile picture for user $uId", e)
          oldPictureDeletionFailed = true
        }
      }
      _uiState.update {
        it.copy(
            user = updatedUser,
            isSaving = false,
            errorMsg = if (oldPictureDeletionFailed) R.string.profile_picture_save_failed else null,
        )
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(LOG_TAG, "Error saving profile picture for user $uId", e)
      newPictureUrl?.let { uploadedUrl ->
        try {
          imageStorage.delete(uploadedUrl)
        } catch (cleanupError: Exception) {
          Log.e(LOG_TAG, "Error cleaning up profile picture for user $uId", cleanupError)
        }
      }
      _uiState.update { it.copy(isSaving = false, errorMsg = R.string.profile_picture_save_failed) }
    }
  }

  /**
   * Signs the user out. On success [ProfileUIState.signedOut] turns true, so the screen can go back
   * to the login screen; on failure [ProfileUIState.errorMsg] is set.
   */
  fun signOut() {
    // If the user is already signing out, it can't be run twice.
    if (_uiState.value.signedOut || _uiState.value.isSigningOut) return

    // Informs that the user is signing out.
    _uiState.update { it.copy(isSigningOut = true) }

    // Sign uot through the authentication repository.
    viewModelScope.launch {
      authRepository
          .signOut()
          .fold(
              onSuccess = { _uiState.update { it.copy(signedOut = true, isSigningOut = false) } },
              onFailure = { e ->
                Log.e(LOG_TAG, "Error signing out", e)
                _uiState.update {
                  it.copy(isSigningOut = false, errorMsg = R.string.profile_sign_out_failed)
                }
              },
          )
    }
  }

  /** Updates the email and clears any prior error. */
  fun updateEmail(email: String) {
    _uiState.update { it.copy(email = email, errorMsg = null) }
  }

  /** Updates the password and clears any prior error. */
  fun updatePassword(password: String) {
    _uiState.update { it.copy(password = password, errorMsg = null) }
  }

  /** Toggles whether the password is displayed in plain text. */
  fun togglePasswordVisibility() {
    _uiState.update { it.copy(isPasswordVisible = !it.isPasswordVisible) }
  }

  /** Shows the account upgrade bottom sheet if the account is anonymous. */
  fun showUpgradeSheet() {
    if (!_uiState.value.isUserAnonymous) return
    _uiState.update { it.copy(activeDialog = ProfileDialog.UPGRADE_SHEET) }
  }

  /** Hides the account upgrade bottom sheet and clears its credentials. */
  fun hideUpgradeSheet() {
    _uiState.update {
      val dialog = if (it.activeDialog == ProfileDialog.UPGRADE_SHEET) null else it.activeDialog
      it.copy(activeDialog = dialog, email = "", password = "")
    }
  }

  /** Shows the warning displayed before an anonymous account signs out. */
  fun showSignOutWarning() {
    if (!_uiState.value.isUserAnonymous) return
    _uiState.update { it.copy(activeDialog = ProfileDialog.SIGN_OUT_WARNING) }
  }

  /** Hides the anonymous-account sign-out warning. */
  fun hideSignOutWarning() {
    _uiState.update {
      val dialog = if (it.activeDialog == ProfileDialog.SIGN_OUT_WARNING) null else it.activeDialog
      it.copy(activeDialog = dialog)
    }
  }

  /** Upgrades the anonymous account with email and password. */
  fun upgradeWithEmail() {
    val state = _uiState.value
    if (state.isLoading || !state.isUserAnonymous) return
    if (state.email.isBlank() || state.password.isBlank()) {
      _uiState.update { it.copy(errorMsg = R.string.profile_anon_upgrade_failed) }
      return
    }

    val email = state.email.trim()
    val password = state.password

    _uiState.update { it.copy(isLoading = true, errorMsg = null) }
    upgradeAccount("email") { authRepository.signUpWithEmailAndPassword(email, password) }
  }

  fun startGoogleUpgrade(): Boolean {
    val state = _uiState.value
    if (state.isLoading || !state.isUserAnonymous) return false
    _uiState.update { it.copy(isLoading = true, errorMsg = null) }
    return true
  }

  /** Starts Google account upgrade with Credential Manager. */
  fun upgradeWithGoogle(context: Context, credentialManager: CredentialManager) {
    if (!startGoogleUpgrade()) return
    viewModelScope.launch {
      try {
        val signInWithGoogleOption =
            GetSignInWithGoogleOption.Builder(context.getString(R.string.default_web_client_id))
                .build()
        val request =
            GetCredentialRequest.Builder().addCredentialOption(signInWithGoogleOption).build()
        val result = credentialManager.getCredential(context, request)
        upgradeWithGoogle(result.credential)
      } catch (e: CancellationException) {
        _uiState.update { it.copy(isLoading = false) }
        throw e
      } catch (e: Exception) {
        handleGoogleUpgradeError(e)
      }
    }
  }

  fun upgradeWithGoogle(credential: Credential) {
    val state = _uiState.value
    if (!state.isUserAnonymous) {
      _uiState.update { it.copy(isLoading = false) }
      return
    }
    upgradeAccount("Google") { authRepository.signInWithGoogle(credential) }
  }

  fun handleGoogleUpgradeError(e: Exception? = null) {
    if (e != null) {
      Log.e(LOG_TAG, "Error upgrading account with Google", e)
    }
    _uiState.update { it.copy(isLoading = false, errorMsg = R.string.profile_anon_upgrade_failed) }
  }

  private fun upgradeAccount(
      method: String,
      operation: suspend () -> Result<*>,
  ) {
    viewModelScope.launch {
      try {
        operation()
            .fold(
                onSuccess = { upgradedUser ->
                  val isAnonymous =
                      (upgradedUser as? FirebaseUser)?.isAnonymous
                          ?: (authRepository.currentUser?.isAnonymous == true)
                  _uiState.update {
                    it.copy(
                        isLoading = false,
                        isUserAnonymous = isAnonymous,
                        activeDialog = if (isAnonymous) it.activeDialog else null,
                    )
                  }
                  getUserInformation()
                },
                onFailure = { e ->
                  Log.e(LOG_TAG, "Error upgrading account with $method", e)
                  _uiState.update { it.copy(isLoading = false, errorMsg = upgradeErrorMessage(e)) }
                },
            )
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(LOG_TAG, "Error upgrading account with $method", e)
        _uiState.update {
          it.copy(isLoading = false, errorMsg = R.string.profile_anon_upgrade_failed)
        }
      }
    }
  }

  /** The message of a refused upgrade, saying why when the user can do something about it. */
  @StringRes
  private fun upgradeErrorMessage(e: Throwable): Int =
      when (e) {
        is EmailAlreadyUsedException -> R.string.auth_email_already_used
        is WeakPasswordException -> R.string.auth_weak_password
        is NoNetworkException -> R.string.auth_no_network
        else -> R.string.profile_anon_upgrade_failed
      }

  /** Function that fetches the [User] item from the repository and updates the UI state. */
  fun getUserInformation() {
    if (_uiState.value.isLoading) return

    // Sets the state to loading so that the user can't already try to write in the fields
    // while the information are not already set.
    _uiState.update { it.copy(isLoading = true, errorMsg = null) }

    // Fetch the information from the repository.
    viewModelScope.launch {
      try {
        val user = repository.getUser(uId)
        val isAnonymous = authRepository.currentUser?.isAnonymous == true
        _uiState.update {
          it.copy(
              user = user,
              name = user.name,
              surname = user.surname,
              isLoading = false,
              isUserAnonymous = isAnonymous,
              activeDialog = if (isAnonymous) it.activeDialog else null,
          )
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(LOG_TAG, "Error loading user $uId", e)
        _uiState.update { it.copy(isLoading = false, errorMsg = R.string.profile_load_failed) }
      }
    }
  }
}
