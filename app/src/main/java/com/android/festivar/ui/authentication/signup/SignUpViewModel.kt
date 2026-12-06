// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.ui.authentication.signup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.festivar.model.authentication.AuthRepository
import com.android.festivar.model.datarepository.DataRepository
import com.android.festivar.ui.authentication.checkPassword
import com.android.festivar.ui.authentication.isEmailValid
import com.android.festivar.ui.authentication.isPasswordValid
import com.android.festivar.ui.components.forms.CREDENTIAL_MAX_LENGTH
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SignUpUIState(
    val isLoading: Boolean = false,
    val isAuthenticated: Boolean = false,
    val errorMsg: String? = null,
    val password: String = "",
    val confirmPassword: String = "",
    val email: String = "",
) {
  val canSubmit: Boolean
    get() =
        isPasswordValid(password) &&
            isPasswordValid(confirmPassword) &&
            password.length <= CREDENTIAL_MAX_LENGTH &&
            confirmPassword.length <= CREDENTIAL_MAX_LENGTH &&
            email.trim().length <= CREDENTIAL_MAX_LENGTH &&
            isEmailValid(email.trim()) &&
            password == confirmPassword &&
            !isLoading
}

class SignUpViewModel(private val dataRepository: DataRepository) : ViewModel() {

  private val authRepository: AuthRepository = dataRepository.authRepository
  private val _uiState = MutableStateFlow(SignUpUIState())
  val uiState: StateFlow<SignUpUIState> = _uiState.asStateFlow()

  fun updateEmail(email: String) {
    _uiState.update { it.copy(email = email) }
  }

  fun updatePassword(password: String) {
    _uiState.update { it.copy(password = password) }
  }

  fun updateConfirmPassword(confirmPassword: String) {
    _uiState.update { it.copy(confirmPassword = confirmPassword) }
  }

  /** Clears the current authentication error. */
  fun clearError() {
    _uiState.update { it.copy(errorMsg = null) }
  }

  fun signUp(
      email: String,
      password: String,
  ) {
    if (_uiState.value.isLoading) return
    val normalizedEmail = email.trim()
    if (normalizedEmail.isEmpty()) {
      _uiState.update { it.copy(errorMsg = "Email is required.") }
      return
    }
    if (normalizedEmail.length > CREDENTIAL_MAX_LENGTH) {
      _uiState.update {
        it.copy(errorMsg = "Email must be no more than $CREDENTIAL_MAX_LENGTH characters.")
      }
      return
    }
    if (!isEmailValid(normalizedEmail)) {
      _uiState.update { it.copy(errorMsg = "Enter a valid email address.") }
      return
    }
    val passwdChk = checkPassword(password)
    if (passwdChk != null) {
      _uiState.update { it.copy(errorMsg = passwdChk) }
      return
    }
    if (password.length > CREDENTIAL_MAX_LENGTH) {
      _uiState.update {
        it.copy(errorMsg = "Password must be no more than $CREDENTIAL_MAX_LENGTH characters.")
      }
      return
    }

    while (true) {
      val state = _uiState.value
      if (state.isLoading) return
      if (_uiState.compareAndSet(state, state.copy(isLoading = true, errorMsg = null))) break
    }
    viewModelScope.launch {
      val result =
          try {
            authRepository.signUpWithEmailAndPassword(
                email = normalizedEmail,
                password = password,
            )
          } catch (e: CancellationException) {
            throw e
          } catch (e: Exception) {
            Result.failure(e)
          }
      _uiState.update { state ->
        result.fold(
            onSuccess = { state.copy(isLoading = false, isAuthenticated = true) },
            onFailure = {
              state.copy(
                  isLoading = false,
                  errorMsg =
                      "Unable to sign up. Check your connection or sign in if you already have an account.",
              )
            },
        )
      }
    }
  }
}
