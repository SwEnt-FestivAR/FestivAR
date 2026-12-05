// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.authentication.forgotpassword

import android.os.Looper
import com.android.festivar.model.authentication.AuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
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
class ForgotPasswordViewModelTest {
  private val authRepository = mockk<AuthRepository>()
  private val viewModel = ForgotPasswordViewModel(DataRepositoryLocal(authRepository))

  /** Breaks if the ViewModel does not start from an empty state. */
  @Test
  fun initiallyHasEmptyState() {
    assertEquals(ForgotPasswordUIState(), viewModel.uiState.value)
  }

  /** Breaks if typing a new email keeps the error or the success of the previous request. */
  @Test
  fun updateEmailClearsPreviousFeedback() {
    coEvery { authRepository.forgotPassword(any()) } returns
        Result.failure(IllegalArgumentException("Request failed"))
    viewModel.updateEmail("user@example.com")
    viewModel.sendPasswordResetEmail()
    shadowOf(Looper.getMainLooper()).idle()

    viewModel.updateEmail("new@example.com")

    assertEquals("new@example.com", viewModel.uiState.value.email)
    assertNull(viewModel.uiState.value.error)
    assertFalse(viewModel.uiState.value.isRequestSuccessful)
  }

  /** Breaks if a blank email is sent to the repository or shows no EMPTY_EMAIL error. */
  @Test
  fun blankEmailShowsErrorWithoutCallingRepository() {
    viewModel.updateEmail("   ")

    viewModel.sendPasswordResetEmail()

    assertEquals(ForgotPasswordError.EMPTY_EMAIL, viewModel.uiState.value.error)
    assertFalse(viewModel.uiState.value.isLoading)
    coVerify(exactly = 0) { authRepository.forgotPassword(any()) }
  }

  /** Breaks if the email is sent untrimmed, or a successful request does not show its success. */
  @Test
  fun successfulRequestTrimsEmailAndShowsSuccess() {
    coEvery { authRepository.forgotPassword("user@example.com") } returns Result.success(Unit)
    viewModel.updateEmail("  user@example.com  ")

    viewModel.sendPasswordResetEmail()
    shadowOf(Looper.getMainLooper()).idle()

    assertFalse(viewModel.uiState.value.isLoading)
    assertTrue(viewModel.uiState.value.isRequestSuccessful)
    assertNull(viewModel.uiState.value.error)
    coVerify(exactly = 1) { authRepository.forgotPassword("user@example.com") }
  }

  /** Breaks if a failed request does not show REQUEST_FAILED or shows a success. */
  @Test
  fun failedRequestShowsGenericError() {
    coEvery { authRepository.forgotPassword("user@example.com") } returns
        Result.failure(IllegalArgumentException("Request failed"))
    viewModel.updateEmail("user@example.com")

    viewModel.sendPasswordResetEmail()
    shadowOf(Looper.getMainLooper()).idle()

    assertFalse(viewModel.uiState.value.isLoading)
    assertEquals(ForgotPasswordError.REQUEST_FAILED, viewModel.uiState.value.error)
    assertFalse(viewModel.uiState.value.isRequestSuccessful)
  }

  /** Breaks if a request that throws without a message does not show REQUEST_FAILED. */
  @Test
  fun requestExceptionWithoutMessageShowsFallback() {
    coEvery { authRepository.forgotPassword("user@example.com") } throws
        IllegalStateException(null as String?)
    viewModel.updateEmail("user@example.com")

    viewModel.sendPasswordResetEmail()
    shadowOf(Looper.getMainLooper()).idle()

    assertFalse(viewModel.uiState.value.isLoading)
    assertEquals(
        ForgotPasswordError.REQUEST_FAILED,
        viewModel.uiState.value.error,
    )
  }

  /** Breaks if a cancelled request shows an error or a success. */
  @Test
  fun requestCancellationIsNotShownAsRequestFailure() {
    coEvery { authRepository.forgotPassword("user@example.com") } throws
        CancellationException("Request cancelled")
    viewModel.updateEmail("user@example.com")

    viewModel.sendPasswordResetEmail()
    shadowOf(Looper.getMainLooper()).idle()

    assertNull(viewModel.uiState.value.error)
    assertFalse(viewModel.uiState.value.isRequestSuccessful)
  }

  /** Breaks if a second request during a running one calls the repository again. */
  @Test
  fun concurrentRequestsCallRepositoryOnlyOnce() {
    val result = CompletableDeferred<Result<Unit>>()
    coEvery { authRepository.forgotPassword("user@example.com") } coAnswers { result.await() }
    viewModel.updateEmail("user@example.com")

    viewModel.sendPasswordResetEmail()
    shadowOf(Looper.getMainLooper()).idle()
    assertTrue(viewModel.uiState.value.isLoading)
    viewModel.sendPasswordResetEmail()
    result.complete(Result.success(Unit))
    shadowOf(Looper.getMainLooper()).idle()

    assertFalse(viewModel.uiState.value.isLoading)
    assertTrue(viewModel.uiState.value.isRequestSuccessful)
    coVerify(exactly = 1) { authRepository.forgotPassword("user@example.com") }
  }

  /** Breaks if a successful request can be sent again before the email changes. */
  @Test
  fun successfulRequestCannotBeRepeatedUntilEmailChanges() {
    coEvery { authRepository.forgotPassword("user@example.com") } returns Result.success(Unit)
    viewModel.updateEmail("user@example.com")

    viewModel.sendPasswordResetEmail()
    shadowOf(Looper.getMainLooper()).idle()
    viewModel.sendPasswordResetEmail()

    coVerify(exactly = 1) { authRepository.forgotPassword("user@example.com") }

    viewModel.updateEmail("new@example.com")
    assertFalse(viewModel.uiState.value.isRequestSuccessful)
  }
}
