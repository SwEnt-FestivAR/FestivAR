// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.authentication.signup

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.google.firebase.auth.FirebaseUser
import io.mockk.mockk
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.Assert
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SignUpViewModelTest {
  private val authRepository = FakeAuthRepository()

  /** Breaks if email whitespace disables submission instead of being trimmed before validation. */
  @Test
  fun canSubmit_trimsEmailBeforeValidation() {
    val state =
        SignUpUIState(
            email = " user@example.com ",
            password = "password",
            confirmPassword = "password",
        )

    Assert.assertTrue(state.canSubmit)
  }

  /** Breaks if credentials over the field limit remain submittable. */
  @Test
  fun canSubmit_rejectsCredentialsOverLimit() {
    val state =
        SignUpUIState(
            email = "user@example.com",
            password = "password",
            confirmPassword = "password",
        )
    val tooLong = "a".repeat(321)

    Assert.assertFalse(state.copy(password = tooLong).canSubmit)
    Assert.assertFalse(state.copy(confirmPassword = tooLong).canSubmit)
    Assert.assertFalse(state.copy(email = tooLong).canSubmit)
    Assert.assertFalse(state.copy(isLoading = true).canSubmit)
  }

  /** Breaks if sign-up sends keyboard-added email whitespace to the repository. */
  @Test
  fun signUp_trimsEmailBeforeCallingRepository() {
    authRepository.signUpBehavior = { _, _ -> Result.success(mockk()) }
    val viewModel = SignUpViewModel(DataRepositoryLocal(authRepository))

    viewModel.signUp(" user@example.com ", "password")
    val state = awaitState(viewModel) { it.isAuthenticated || it.errorMsg != null }

    Assert.assertTrue(state.isAuthenticated)
    Assert.assertEquals("user@example.com" to "password", authRepository.lastSignUpCredentials)
  }

  /** Breaks if a repository exception crashes sign-up or exposes repository details. */
  @Test
  fun signUp_convertsRepositoryExceptionToErrorState() {
    authRepository.signUpBehavior = { _, _ -> throw IllegalStateException("Network unavailable") }
    val viewModel = SignUpViewModel(DataRepositoryLocal(authRepository))

    viewModel.signUp("user@example.com", "password")
    val state = awaitState(viewModel) { it.errorMsg != null }

    Assert.assertFalse(state.isLoading)
    Assert.assertEquals(
        "Unable to sign up. Check your connection or sign in if you already have an account.",
        state.errorMsg,
    )
  }

  /** Breaks if repository cancellation becomes a generic sign-up error. */
  @OptIn(ExperimentalCoroutinesApi::class)
  @Test
  fun signUp_rethrowsRepositoryCancellation() = runTest {
    Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
    try {
      authRepository.signUpBehavior = { _, _ -> throw CancellationException("cancelled") }
      val viewModel = SignUpViewModel(DataRepositoryLocal(authRepository))

      viewModel.signUp("user@example.com", "password")
      runCurrent()
      val state = viewModel.uiState.value

      Assert.assertTrue(state.isLoading)
      Assert.assertNull(state.errorMsg)
    } finally {
      Dispatchers.resetMain()
    }
  }

  /** Breaks if invalid email reaches the authentication repository or exposes its details. */
  @Test
  fun signUp_rejectsInvalidEmail() {
    val viewModel = SignUpViewModel(DataRepositoryLocal(authRepository))

    viewModel.signUp("not-an-email", "password")
    val state = viewModel.uiState.value

    Assert.assertEquals("Enter a valid email address.", state.errorMsg)
    Assert.assertEquals(0, authRepository.signUpCallCount)
  }

  /** Breaks if an empty email reaches the authentication repository. */
  @Test
  fun signUp_rejectsEmptyEmail() {
    val viewModel = SignUpViewModel(DataRepositoryLocal(authRepository))

    viewModel.signUp("  ", "password")
    val state = viewModel.uiState.value

    Assert.assertEquals("Email is required.", state.errorMsg)
    Assert.assertEquals(0, authRepository.signUpCallCount)
  }

  /** Breaks if an email longer than the credential limit reaches the authentication repository. */
  @Test
  fun signUp_rejectsEmailLongerThanCredentialLimit() {
    val viewModel = SignUpViewModel(DataRepositoryLocal(authRepository))

    viewModel.signUp("a".repeat(321), "password")
    val state = viewModel.uiState.value

    Assert.assertEquals(
        "Email must be no more than 320 characters.",
        state.errorMsg,
    )
    Assert.assertEquals(0, authRepository.signUpCallCount)
  }

  /** Breaks if a password longer than the credential limit reaches authentication. */
  @Test
  fun signUp_rejectsPasswordLongerThanCredentialLimit() {
    val viewModel = SignUpViewModel(DataRepositoryLocal(authRepository))

    viewModel.signUp("user@example.com", "a".repeat(321))
    val state = viewModel.uiState.value

    Assert.assertEquals(
        "Password must be no more than 320 characters.",
        state.errorMsg,
    )
    Assert.assertEquals(0, authRepository.signUpCallCount)
  }

  /** Breaks if a short password reaches authentication instead of showing its validation error. */
  @Test
  fun signUp_rejectsPasswordBelowMinimumLength() {
    val viewModel = SignUpViewModel(DataRepositoryLocal(authRepository))

    viewModel.signUp("user@example.com", "short")
    val state = viewModel.uiState.value

    Assert.assertEquals("Password must be at least 8 characters.", state.errorMsg)
    Assert.assertEquals(0, authRepository.signUpCallCount)
  }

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

  /** Breaks if a failed sign-up hides its retry guidance or still signs in. */
  @Test
  fun signUp_setsErrorWhenRepositoryFails() {
    val failure = IllegalStateException("Account already exists")
    authRepository.signUpBehavior = { _, _ -> Result.failure<FirebaseUser>(failure) }
    val viewModel = SignUpViewModel(DataRepositoryLocal(authRepository))

    viewModel.signUp("user@example.com", "password")
    val state = awaitState(viewModel) { it.errorMsg != null }

    Assert.assertFalse(state.isLoading)
    Assert.assertEquals(
        "Unable to sign up. Check your connection or sign in if you already have an account.",
        state.errorMsg,
    )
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

  private fun awaitState(
      viewModel: SignUpViewModel,
      predicate: (SignUpUIState) -> Boolean,
  ): SignUpUIState = runBlocking {
    withTimeout(5_000.milliseconds) { viewModel.uiState.first(predicate) }
  }
}
