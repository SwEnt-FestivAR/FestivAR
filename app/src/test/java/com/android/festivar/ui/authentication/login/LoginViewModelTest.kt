// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.authentication.login

import android.content.Context
import android.os.Looper
import androidx.credentials.Credential
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.android.festivar.R
import com.android.festivar.model.authentication.AuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseUser
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class LoginViewModelTest {
  private val authRepository = mockk<AuthRepository>()
  private val viewModel = LoginViewModel(DataRepositoryLocal(authRepository))

  /** Breaks if the ViewModel starts signed in. */
  @Test
  fun initiallyIsNotSignedIn() {
    assertFalse(viewModel.uiState.value.isSignedIn)
  }

  /** Breaks if the password starts visible or togglePasswordVisibility does not show it. */
  @Test
  fun togglePasswordVisibilityUpdatesState() {
    assertFalse(viewModel.uiState.value.isPasswordVisible)

    viewModel.togglePasswordVisibility()

    assertTrue(viewModel.uiState.value.isPasswordVisible)
  }

  /**
   * Breaks if the email is sent untrimmed, or a successful sign-in does not end signed in without
   * error.
   */
  @Test
  fun signInWithEmailUpdatesStateOnSuccess() {
    val user = mockk<FirebaseUser>()
    coEvery { authRepository.signInWithEmailAndPassword("user@example.com", "secret") } returns
        Result.success(user)
    viewModel.updateEmail(" user@example.com ")
    viewModel.updatePassword("secret")

    viewModel.signIn()
    shadowOf(Looper.getMainLooper()).idle()

    assertFalse(viewModel.uiState.value.isLoading)
    assertTrue(viewModel.uiState.value.isSignedIn)
    assertNull(viewModel.uiState.value.errorMsg)
    coVerify(exactly = 1) {
      authRepository.signInWithEmailAndPassword("user@example.com", "secret")
    }
  }

  /** Breaks if a sign-in without email and password calls the repository or shows no error. */
  @Test
  fun signInWithEmptyCredentialsShowsErrorWithoutCallingRepository() {
    viewModel.signIn()

    assertEquals(R.string.auth_enter_credentials, viewModel.uiState.value.errorMsg)
    assertFalse(viewModel.uiState.value.isLoading)
    coVerify(exactly = 0) { authRepository.signInWithEmailAndPassword(any(), any()) }
  }

  /** Breaks if clearError keeps the current error. */
  @Test
  fun clearErrorRemovesCurrentError() {
    viewModel.signIn()

    viewModel.clearError()

    assertNull(viewModel.uiState.value.errorMsg)
  }

  /** Breaks if a sign-in without a password calls the repository or shows no error. */
  @Test
  fun signInWithEmailButNoPasswordShowsError() {
    viewModel.updateEmail("user@example.com")

    viewModel.signIn()

    assertEquals(R.string.auth_enter_credentials, viewModel.uiState.value.errorMsg)
    assertFalse(viewModel.uiState.value.isLoading)
    coVerify(exactly = 0) { authRepository.signInWithEmailAndPassword(any(), any()) }
  }

  /** Breaks if a failed email sign-in does not show the generic error or still signs in. */
  @Test
  fun signInFailureIsShownInState() {
    coEvery { authRepository.signInWithEmailAndPassword("user@example.com", "wrong") } returns
        Result.failure(IllegalArgumentException("Invalid credentials"))
    viewModel.updateEmail("user@example.com")
    viewModel.updatePassword("wrong")

    viewModel.signIn()
    shadowOf(Looper.getMainLooper()).idle()

    assertFalse(viewModel.uiState.value.isSignedIn)
    assertFalse(viewModel.uiState.value.isLoading)
    assertEquals(
        R.string.auth_signin_failed,
        viewModel.uiState.value.errorMsg,
    )
  }

  /** Breaks if a second email sign-in during a running one calls the repository again. */
  @Test
  fun signInWithConcurrentRequestDoesNotCallRepositoryTwice() {
    val user = mockk<FirebaseUser>()
    val result = CompletableDeferred<Result<FirebaseUser>>()
    coEvery { authRepository.signInWithEmailAndPassword("user@example.com", "secret") } coAnswers
        {
          result.await()
        }
    viewModel.updateEmail("user@example.com")
    viewModel.updatePassword("secret")

    viewModel.signIn()
    viewModel.signIn()
    result.complete(Result.success(user))
    shadowOf(Looper.getMainLooper()).idle()

    assertTrue(viewModel.uiState.value.isSignedIn)
    assertFalse(viewModel.uiState.value.isLoading)
    coVerify(exactly = 1) {
      authRepository.signInWithEmailAndPassword("user@example.com", "secret")
    }
  }

  /** Breaks if a successful anonymous sign-in does not end signed in without error. */
  @Test
  fun anonymousSignInUpdatesStateOnSuccess() {
    val user = mockk<FirebaseUser>()
    coEvery { authRepository.signInAnonymous() } returns Result.success(user)

    viewModel.anonymousAuth()
    shadowOf(Looper.getMainLooper()).idle()

    assertTrue(viewModel.uiState.value.isSignedIn)
    assertFalse(viewModel.uiState.value.isLoading)
    assertNull(viewModel.uiState.value.errorMsg)
    coVerify(exactly = 1) { authRepository.signInAnonymous() }
  }

  /** Breaks if a failed anonymous sign-in does not show the generic error or still signs in. */
  @Test
  fun anonymousSignInFailureShowsError() {
    coEvery { authRepository.signInAnonymous() } returns
        Result.failure(IllegalStateException("Anonymous sign-in rejected"))

    viewModel.anonymousAuth()
    shadowOf(Looper.getMainLooper()).idle()

    assertFalse(viewModel.uiState.value.isSignedIn)
    assertFalse(viewModel.uiState.value.isLoading)
    assertEquals(
        R.string.auth_signin_failed,
        viewModel.uiState.value.errorMsg,
    )
  }

  /** Breaks if a sign-in that throws without a message does not show the generic error. */
  @Test
  fun repositoryExceptionWithoutMessageUsesFallbackError() {
    coEvery { authRepository.signInWithEmailAndPassword("user@example.com", "secret") } coAnswers
        {
          throw IllegalStateException(null as String?)
        }
    viewModel.updateEmail("user@example.com")
    viewModel.updatePassword("secret")

    viewModel.signIn()
    shadowOf(Looper.getMainLooper()).idle()

    assertEquals(
        R.string.auth_signin_failed,
        viewModel.uiState.value.errorMsg,
    )
    assertFalse(viewModel.uiState.value.isLoading)
  }

  /**
   * Breaks if the Google credential is not passed to the repository, or success does not sign in.
   */
  @Test
  fun googleSignInUsesRepositoryAndUpdatesAuthenticationState() {
    val context = mockk<Context>()
    val credentialManager = mockk<CredentialManager>()
    val credential = mockk<Credential>()
    val credentialResponse = mockk<GetCredentialResponse>()
    val user = mockk<FirebaseUser>()
    every { context.getString(R.string.default_web_client_id) } returns "client-id"
    coEvery { credentialManager.getCredential(context, any<GetCredentialRequest>()) } returns
        credentialResponse
    every { credentialResponse.credential } returns credential
    coEvery { authRepository.signInWithGoogle(credential) } returns Result.success(user)

    viewModel.signInWithGoogle(context, credentialManager)
    shadowOf(Looper.getMainLooper()).idle()

    assertTrue(viewModel.uiState.value.isSignedIn)
    assertFalse(viewModel.uiState.value.isLoading)
    coVerify(exactly = 1) { authRepository.signInWithGoogle(credential) }
  }

  /** Breaks if a Google sign-in refused by the repository does not show the generic error. */
  @Test
  fun googleSignInRepositoryFailureShowsError() {
    val context = mockk<Context>()
    val credentialManager = mockk<CredentialManager>()
    val credential = mockk<Credential>()
    val credentialResponse = mockk<GetCredentialResponse>()
    every { context.getString(R.string.default_web_client_id) } returns "client-id"
    coEvery { credentialManager.getCredential(context, any<GetCredentialRequest>()) } returns
        credentialResponse
    every { credentialResponse.credential } returns credential
    coEvery { authRepository.signInWithGoogle(credential) } returns
        Result.failure(IllegalArgumentException("Google sign-in rejected"))

    viewModel.signInWithGoogle(context, credentialManager)
    shadowOf(Looper.getMainLooper()).idle()

    assertEquals(
        R.string.auth_signin_failed,
        viewModel.uiState.value.errorMsg,
    )
    assertFalse(viewModel.uiState.value.isLoading)
  }

  /**
   * Breaks if closing the Google picker does not show the cancelled message, or calls the
   * repository.
   */
  @Test
  fun googleSignInPickerCancellationShowsCancellationMessage() {
    val context = mockk<Context>()
    val credentialManager = mockk<CredentialManager>()
    val cancellation = mockk<GetCredentialCancellationException>()
    every { context.getString(R.string.default_web_client_id) } returns "client-id"
    coEvery { credentialManager.getCredential(context, any<GetCredentialRequest>()) } throws
        cancellation

    viewModel.signInWithGoogle(context, credentialManager)
    shadowOf(Looper.getMainLooper()).idle()

    assertEquals(R.string.auth_signin_cancelled, viewModel.uiState.value.errorMsg)
    assertFalse(viewModel.uiState.value.isLoading)
    coVerify(exactly = 0) { authRepository.signInWithGoogle(any()) }
  }

  /** Breaks if a credential error does not show its own message, or calls the repository. */
  @Test
  fun googleSignInCredentialErrorShowsClearMessage() {
    val context = mockk<Context>()
    val credentialManager = mockk<CredentialManager>()
    val credentialException = mockk<GetCredentialException>()
    every { context.getString(R.string.default_web_client_id) } returns "client-id"
    coEvery { credentialManager.getCredential(context, any<GetCredentialRequest>()) } throws
        credentialException

    viewModel.signInWithGoogle(context, credentialManager)
    shadowOf(Looper.getMainLooper()).idle()

    assertEquals(R.string.auth_failed_credentials, viewModel.uiState.value.errorMsg)
    assertFalse(viewModel.uiState.value.isLoading)
    coVerify(exactly = 0) { authRepository.signInWithGoogle(any()) }
  }

  /**
   * Breaks if having no Google credential does not show its own message, or calls the repository.
   */
  @Test
  fun googleSignInWithNoCredentialsShowsClearMessage() {
    val context = mockk<Context>()
    val credentialManager = mockk<CredentialManager>()
    val noCredentialException = mockk<NoCredentialException>()
    every { context.getString(R.string.default_web_client_id) } returns "client-id"
    coEvery { credentialManager.getCredential(context, any<GetCredentialRequest>()) } throws
        noCredentialException

    viewModel.signInWithGoogle(context, credentialManager)
    shadowOf(Looper.getMainLooper()).idle()

    assertEquals(R.string.auth_no_credentials, viewModel.uiState.value.errorMsg)
    assertFalse(viewModel.uiState.value.isLoading)
    coVerify(exactly = 0) { authRepository.signInWithGoogle(any()) }
  }

  /** Breaks if a second Google sign-in during a running one calls the repository again. */
  @Test
  fun googleSignInWithConcurrentRequestDoesNotCallRepositoryTwice() {
    val context = mockk<Context>()
    val credentialManager = mockk<CredentialManager>()
    val credential = mockk<Credential>()
    val credentialResponse = mockk<GetCredentialResponse>()
    val user = mockk<FirebaseUser>()
    val result = CompletableDeferred<Result<FirebaseUser>>()
    every { context.getString(R.string.default_web_client_id) } returns "client-id"
    coEvery { credentialManager.getCredential(context, any<GetCredentialRequest>()) } returns
        credentialResponse
    every { credentialResponse.credential } returns credential
    coEvery { authRepository.signInWithGoogle(credential) } coAnswers { result.await() }

    viewModel.signInWithGoogle(context, credentialManager)
    viewModel.signInWithGoogle(context, credentialManager)
    result.complete(Result.success(user))
    shadowOf(Looper.getMainLooper()).idle()

    assertTrue(viewModel.uiState.value.isSignedIn)
    assertFalse(viewModel.uiState.value.isLoading)
    coVerify(exactly = 1) { authRepository.signInWithGoogle(credential) }
  }

  /** Breaks if FirebaseAuthInvalidCredentialsException does not map to auth_wrong_password. */
  @Test
  fun firebaseAuthInvalidCredentialsExceptionShowsWrongPasswordError() {
    coEvery { authRepository.signInWithEmailAndPassword("user@example.com", "secret") } returns
        Result.failure(FirebaseAuthInvalidCredentialsException("error", "msg"))
    viewModel.updateEmail("user@example.com")
    viewModel.updatePassword("secret")

    viewModel.signIn()
    shadowOf(Looper.getMainLooper()).idle()

    assertEquals(R.string.auth_wrong_password, viewModel.uiState.value.errorMsg)
  }

  /** Breaks if FirebaseAuthInvalidUserException does not map to auth_unknown_account. */
  @Test
  fun firebaseAuthInvalidUserExceptionShowsUnknownAccountError() {
    coEvery { authRepository.signInWithEmailAndPassword("user@example.com", "secret") } returns
        Result.failure(FirebaseAuthInvalidUserException("error", "msg"))
    viewModel.updateEmail("user@example.com")
    viewModel.updatePassword("secret")

    viewModel.signIn()
    shadowOf(Looper.getMainLooper()).idle()

    assertEquals(R.string.auth_unknown_account, viewModel.uiState.value.errorMsg)
  }

  /** Breaks if FirebaseNetworkException does not map to auth_no_network. */
  @Test
  fun firebaseNetworkExceptionShowsNoNetworkError() {
    coEvery { authRepository.signInWithEmailAndPassword("user@example.com", "secret") } returns
        Result.failure(FirebaseNetworkException("network error"))
    viewModel.updateEmail("user@example.com")
    viewModel.updatePassword("secret")

    viewModel.signIn()
    shadowOf(Looper.getMainLooper()).idle()

    assertEquals(R.string.auth_no_network, viewModel.uiState.value.errorMsg)
  }

  /** Breaks if anonymousAuth while loading calls repository twice. */
  @Test
  fun anonymousAuthWhileLoadingDoesNotCallRepositoryTwice() {
    val result = CompletableDeferred<Result<FirebaseUser>>()
    coEvery { authRepository.signInAnonymous() } coAnswers { result.await() }

    viewModel.anonymousAuth()
    viewModel.anonymousAuth()
    result.complete(Result.success(mockk()))
    shadowOf(Looper.getMainLooper()).idle()

    coVerify(exactly = 1) { authRepository.signInAnonymous() }
  }

  /** Breaks if signIn while loading calls repository twice. */
  @Test
  fun signInWhileLoadingDoesNotCallRepositoryTwice() {
    val result = CompletableDeferred<Result<FirebaseUser>>()
    coEvery { authRepository.signInWithEmailAndPassword("user@example.com", "secret") } coAnswers
        {
          result.await()
        }
    viewModel.updateEmail("user@example.com")
    viewModel.updatePassword("secret")

    viewModel.signIn()
    viewModel.signIn()
    result.complete(Result.success(mockk()))
    shadowOf(Looper.getMainLooper()).idle()

    coVerify(exactly = 1) {
      authRepository.signInWithEmailAndPassword("user@example.com", "secret")
    }
  }
}
