// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.authentication.signup

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.R
import com.android.festivar.model.authentication.EmailAlreadyUsedException
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.authentication.NoNetworkException
import com.android.festivar.model.authentication.WeakPasswordException
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.google.firebase.auth.FirebaseUser
import io.mockk.mockk
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SignUpViewModelTest {
  private val authRepository = FakeAuthRepository()

  /**
   * Breaks if a sign-up does not show loading while running, then the signed-in state on success.
   */
  @Test
  fun signUp_setsLoadingThenUserOnSuccess() {
    val user = mockk<FirebaseUser>()
    val repositoryStarted = CompletableDeferred<Unit>()
    val response = CompletableDeferred<Result<FirebaseUser>>()
    authRepository.signUpBehavior = { _, _ ->
      repositoryStarted.complete(Unit)
      response.await()
    }
    val viewModel = SignUpViewModel(DataRepositoryLocal(authRepository))

    viewModel.signUp("user@example.com", "password")
    runBlocking { withTimeout(5_000.milliseconds) { repositoryStarted.await() } }
    Assert.assertTrue(viewModel.uiState.value.isLoading)

    response.complete(Result.success(user))
    val state = awaitState(viewModel) { it.isAuthenticated || it.errorMsg != null }

    Assert.assertFalse(state.isLoading)
    Assert.assertTrue(state.isAuthenticated)
    Assert.assertNull(state.errorMsg)
  }

  /**
   * Breaks if a failed sign-up with an unmapped exception does not fall back to auth_signup_failed.
   */
  @Test
  fun signUp_setsErrorWhenRepositoryFails() {
    val failure = IllegalStateException("Account already exists")
    authRepository.signUpBehavior = { _, _ -> Result.failure<FirebaseUser>(failure) }
    val viewModel = SignUpViewModel(DataRepositoryLocal(authRepository))

    viewModel.signUp("user@example.com", "password")
    val state = awaitState(viewModel) { it.errorMsg != null }

    Assert.assertFalse(state.isLoading)
    Assert.assertEquals(R.string.auth_signup_failed, state.errorMsg)
    Assert.assertFalse(state.isAuthenticated)
  }

  /** Breaks if clearError keeps the current error. */
  @Test
  fun clearError_removesCurrentError() {
    authRepository.signUpBehavior = { _, _ ->
      Result.failure(IllegalStateException("Account already exists"))
    }
    val viewModel = SignUpViewModel(DataRepositoryLocal(authRepository))

    viewModel.signUp("user@example.com", "password")
    awaitState(viewModel) { it.errorMsg != null }

    viewModel.clearError()

    Assert.assertNull(viewModel.uiState.value.errorMsg)
  }

  /** Breaks if a second sign-up during a running one calls the repository again. */
  @Test
  fun signUp_ignoresDuplicateRequestWhileLoading() {
    val repositoryStarted = CompletableDeferred<Unit>()
    val response = CompletableDeferred<Result<FirebaseUser>>()
    authRepository.signUpBehavior = { _, _ ->
      repositoryStarted.complete(Unit)
      response.await()
    }
    val viewModel = SignUpViewModel(DataRepositoryLocal(authRepository))

    viewModel.signUp("user@example.com", "password")
    runBlocking { withTimeout(5_000.milliseconds) { repositoryStarted.await() } }
    viewModel.signUp("other@example.com", "another-password")

    Assert.assertTrue(viewModel.uiState.value.isLoading)
    Assert.assertEquals(1, authRepository.signUpCallCount)
    Assert.assertEquals("user@example.com" to "password", authRepository.lastSignUpCredentials)

    response.complete(Result.failure(IllegalStateException("test complete")))
    awaitState(viewModel) { it.errorMsg != null }
  }

  /** Breaks if signUp allows weak passwords without setting weak password error. */
  @Test
  fun signUp_showsErrorOnWeakPassword() {
    val viewModel = SignUpViewModel(DataRepositoryLocal(authRepository))
    viewModel.signUp("user@example.com", "short")
    Assert.assertEquals(R.string.auth_weak_password, viewModel.uiState.value.errorMsg)
    Assert.assertEquals(0, authRepository.signUpCallCount)
  }

  /**
   * Breaks if WeakPasswordException does not map to auth_weak_password when thrown by the
   * repository.
   */
  @Test
  fun signUp_setsWeakPasswordErrorWhenThrownByRepository() {
    authRepository.signUpBehavior = { _, _ ->
      Result.failure(WeakPasswordException("errorCode", null))
    }
    val viewModel = SignUpViewModel(DataRepositoryLocal(authRepository))
    viewModel.signUp("user@example.com", "validpassword")
    val state = awaitState(viewModel) { it.errorMsg != null }
    Assert.assertEquals(R.string.auth_weak_password, state.errorMsg)
  }

  /** Breaks if EmailAlreadyUsedException does not map to auth_email_already_used. */
  @Test
  fun signUp_setsEmailAlreadyUsedError() {
    authRepository.signUpBehavior = { _, _ ->
      Result.failure(EmailAlreadyUsedException("error", null))
    }
    val viewModel = SignUpViewModel(DataRepositoryLocal(authRepository))
    viewModel.signUp("user@example.com", "validpassword")
    val state = awaitState(viewModel) { it.errorMsg != null }
    Assert.assertEquals(R.string.auth_email_already_used, state.errorMsg)
  }

  /** Breaks if NoNetworkException does not map to auth_no_network. */
  @Test
  fun signUp_setsNoNetworkError() {
    authRepository.signUpBehavior = { _, _ -> Result.failure(NoNetworkException("network error")) }
    val viewModel = SignUpViewModel(DataRepositoryLocal(authRepository))
    viewModel.signUp("user@example.com", "validpassword")
    val state = awaitState(viewModel) { it.errorMsg != null }
    Assert.assertEquals(R.string.auth_no_network, state.errorMsg)
  }

  /**
   * Breaks if field updates stop propagating or canSubmit accepts mismatched or invalid
   * credentials.
   */
  @Test
  fun fieldsAndUpdateStatesWorkCorrectly() {
    val viewModel = SignUpViewModel(DataRepositoryLocal(authRepository))
    viewModel.updateEmail("user@example.com")
    viewModel.updatePassword("validpassword")
    viewModel.updateConfirmPassword("validpassword")

    Assert.assertEquals("user@example.com", viewModel.uiState.value.email)
    Assert.assertEquals("validpassword", viewModel.uiState.value.password)
    Assert.assertEquals("validpassword", viewModel.uiState.value.confirmPassword)
    Assert.assertTrue(viewModel.uiState.value.canSubmit)

    viewModel.updateConfirmPassword("different")
    Assert.assertFalse(viewModel.uiState.value.canSubmit)
  }

  private fun awaitState(
      viewModel: SignUpViewModel,
      predicate: (SignUpUIState) -> Boolean,
  ): SignUpUIState = runBlocking {
    withTimeout(5_000.milliseconds) { viewModel.uiState.first(predicate) }
  }
}
