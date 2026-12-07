// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Gemini <noreply@google.com>
package com.android.festivar.ui.authentication.signup

import com.android.festivar.model.authentication.FakeAuthRepository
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
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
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

  /** Breaks if a failed sign-up does not show the repository's message or still signs in. */
  @Test
  fun signUp_setsErrorWhenRepositoryFails() {
    val failure = IllegalStateException("Account already exists")
    authRepository.signUpBehavior = { _, _ -> Result.failure<FirebaseUser>(failure) }
    val viewModel = SignUpViewModel(DataRepositoryLocal(authRepository))

    viewModel.signUp("user@example.com", "password")
    val state = awaitState(viewModel) { it.errorMsg != null }

    Assert.assertFalse(state.isLoading)
    Assert.assertEquals("Account already exists", state.errorMsg)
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

  /** Breaks if updateEmail does not update the email in uiState. */
  @Test
  fun updateEmail_updatesEmailInState() {
    val vm = SignUpViewModel(DataRepositoryLocal(authRepository))
    vm.updateEmail("test@example.com")
    Assert.assertEquals("test@example.com", vm.uiState.value.email)
  }

  /** Breaks if updatePassword does not update the password in uiState. */
  @Test
  fun updatePassword_updatesPasswordInState() {
    val vm = SignUpViewModel(DataRepositoryLocal(authRepository))
    vm.updatePassword("password123")
    Assert.assertEquals("password123", vm.uiState.value.password)
  }

  /** Breaks if updateConfirmPassword does not update confirmPassword in uiState. */
  @Test
  fun updateConfirmPassword_updatesConfirmPasswordInState() {
    val vm = SignUpViewModel(DataRepositoryLocal(authRepository))
    vm.updateConfirmPassword("password123")
    Assert.assertEquals("password123", vm.uiState.value.confirmPassword)
  }

  /** Breaks if canSubmit logic is incorrect when fields are invalid or valid. */
  @Test
  fun canSubmit_evaluatesConditionsCorrectly() {
    val state =
        SignUpUIState(
            email = "user@example.com",
            password = "password123",
            confirmPassword = "password123",
            isLoading = false,
        )
    Assert.assertTrue(state.canSubmit)

    val invalidState = state.copy(password = "short")
    Assert.assertFalse(invalidState.canSubmit)
  }

  /** Breaks if signUp with weak password does not set errorMsg via checkPassword. */
  @Test
  fun signUp_withWeakPasswordSetsErrorMsg() {
    val vm = SignUpViewModel(DataRepositoryLocal(authRepository))
    vm.signUp("user@example.com", "123")
    Assert.assertFalse(vm.uiState.value.isLoading)
    Assert.assertNotNull(vm.uiState.value.errorMsg)
  }

  /** Breaks if signUp failure with null message does not fall back to default error message. */
  @Test
  fun signUp_failureWithNullMessageUsesFallbackError() {
    authRepository.signUpBehavior = { _, _ -> Result.failure(RuntimeException()) }
    val vm = SignUpViewModel(DataRepositoryLocal(authRepository))
    vm.signUp("user@example.com", "password123")
    val state = awaitState(vm) { it.errorMsg != null }
    Assert.assertEquals("Unable to sign up.", state.errorMsg)
  }

  private fun awaitState(
      viewModel: SignUpViewModel,
      predicate: (SignUpUIState) -> Boolean,
  ): SignUpUIState = runBlocking {
    withTimeout(5_000.milliseconds) { viewModel.uiState.first(predicate) }
  }
}
