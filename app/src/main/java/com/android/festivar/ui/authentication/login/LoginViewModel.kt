// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.ui.authentication.login

import android.content.Context
import androidx.annotation.StringRes
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.festivar.R
import com.android.festivar.model.authentication.AuthRepository
import com.android.festivar.model.datarepository.DataRepository
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val SIGN_IN_CANCELLED = "Sign-in cancelled"
private const val NO_CREDENTIALS_AVAILABLE = "No credentials available"
private const val FAILED_TO_GET_CREDENTIALS = "Failed to get credentials"

/** State displayed by the login screen. */
data class LoginUIState(
    val email: String = "",
    val password: String = "",
    val isPasswordVisible: Boolean = false,
    val isLoading: Boolean = false,
    @StringRes val errorMsg: Int? = null,
    val isSignedIn: Boolean = false,
)

/** Handles email and Google authentication for the login screen. */
class LoginViewModel(
    private val dataRepository: DataRepository,
) : ViewModel() {

  private val authRepository: AuthRepository = dataRepository.authRepository
  private val _uiState = MutableStateFlow(LoginUIState())

  /** Observable state for the login screen. */
  val uiState: StateFlow<LoginUIState> = _uiState.asStateFlow()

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

  /** Signs in with the current email and password. */
  fun signIn() {
    authenticateWithEmail { email, password ->
      authRepository.signInWithEmailAndPassword(email, password)
    }
  }

  /** Starts Google sign-in with Credential Manager. */
  fun signInWithGoogle(context: Context, credentialManager: CredentialManager) {
    authenticate {
      val signInWithGoogleOption =
          GetSignInWithGoogleOption.Builder(context.getString(R.string.default_web_client_id))
              .build()
      val request =
          GetCredentialRequest.Builder().addCredentialOption(signInWithGoogleOption).build()
      val credential = credentialManager.getCredential(context, request).credential
      authRepository.signInWithGoogle(credential)
    }
  }

  /** Authenticates anonymously */
  fun anonymousAuth() {
    val state = _uiState.value
    if (state.isLoading) return
    authenticate { authRepository.signInAnonymous() }
  }

  /** Clears the current authentication error. */
  fun clearError() {
    _uiState.update { it.copy(errorMsg = null) }
  }

  private fun authenticateWithEmail(
      operation: suspend (email: String, password: String) -> Result<FirebaseUser>,
  ) {
    val state = _uiState.value
    if (state.isLoading) return
    if (state.email.isBlank() || state.password.isBlank()) {
      _uiState.update { it.copy(errorMsg = R.string.auth_enter_credentials) }
      return
    }

    val email = state.email.trim()
    val password = state.password
    authenticate { operation(email, password) }
  }

  private fun authenticate(operation: suspend () -> Result<FirebaseUser>) {
    if (_uiState.value.isLoading) return

    _uiState.update { it.copy(isLoading = true, errorMsg = null) }
    viewModelScope.launch {
      val result = runRepositoryCall(operation)
      _uiState.update { state ->
        result.fold(
            onSuccess = {
              state.copy(
                  isLoading = false,
                  isSignedIn = true,
              )
            },
            onFailure = { state.copy(isLoading = false, errorMsg = it.errorMessage()) },
        )
      }
    }
  }

  private suspend fun runRepositoryCall(
      operation: suspend () -> Result<FirebaseUser>
  ): Result<FirebaseUser> =
      try {
        operation()
      } catch (cancellation: CancellationException) {
        throw cancellation
      } catch (cancellation: GetCredentialCancellationException) {
        Result.failure(IllegalStateException(SIGN_IN_CANCELLED))
      } catch (exception: NoCredentialException) {
        Result.failure(IllegalStateException(NO_CREDENTIALS_AVAILABLE))
      } catch (exception: GetCredentialException) {
        Result.failure(IllegalStateException(FAILED_TO_GET_CREDENTIALS))
      } catch (exception: Exception) {
        Result.failure<Nothing>(exception)
      }

  @StringRes
  private fun Throwable.errorMessage(): Int =
      when (this) {
        is FirebaseAuthInvalidCredentialsException -> R.string.auth_wrong_password
        is FirebaseAuthInvalidUserException -> R.string.auth_unknown_account
        is FirebaseNetworkException -> R.string.auth_no_network
        else ->
            when (message) {
              SIGN_IN_CANCELLED -> R.string.auth_signin_cancelled
              NO_CREDENTIALS_AVAILABLE -> R.string.auth_no_credentials
              FAILED_TO_GET_CREDENTIALS -> R.string.auth_failed_credentials
              else -> R.string.auth_signin_failed
            }
      }
}
