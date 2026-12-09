// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored by Gemini
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.model.authentication

import android.os.Bundle
import androidx.credentials.CustomCredential
import com.android.festivar.model.user.UNKNOWN_NAME
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepository
import com.android.festivar.model.user.UsersRepositoryLocal
import com.google.android.gms.tasks.Tasks
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.AuthResult
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AuthRepositoryFirebaseNullUserTest {
  /** Breaks if a Google sign-in where Firebase returns no user is not reported as a failure. */
  @Test
  fun signInWithGoogle_returnsFailureWhenFirebaseReturnsNoUser() = runBlocking {
    val auth = mockk<FirebaseAuth>()
    every { auth.signInWithCredential(any<AuthCredential>()) } returns
        Tasks.forResult(noUserResult())
    val repository = newRepository(auth)
    val credential =
        CustomCredential(
            GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL,
            Bundle().apply { putString("id_token", "test-id-token") },
        )

    val result = repository.signInWithGoogle(credential)

    assertNoUserFailure(result)
  }

  /** Breaks if an email sign-in where Firebase returns no user is not reported as a failure. */
  @Test
  fun signInWithEmailAndPassword_returnsFailureWhenFirebaseReturnsNoUser() = runBlocking {
    val auth = mockk<FirebaseAuth>()
    every { auth.signInWithEmailAndPassword(EMAIL, PASSWORD) } returns
        Tasks.forResult(noUserResult())
    val repository = newRepository(auth)

    val result = repository.signInWithEmailAndPassword(EMAIL, PASSWORD)

    assertNoUserFailure(result)
  }

  /** Breaks if an anonymous sign-in where Firebase returns no user is not reported as a failure. */
  @Test
  fun signInAnonymous_returnsFailureWhenFirebaseReturnsNoUser() = runBlocking {
    val auth = mockk<FirebaseAuth>()
    every { auth.signInAnonymously() } returns Tasks.forResult(noUserResult())
    val repository = newRepository(auth)

    val result = repository.signInAnonymous()

    assertTrue(result.isFailure)
    assertEquals("Anonymous sign-in returned no user", result.exceptionOrNull()?.message)
  }

  /** Breaks if a sign-up where Firebase returns no user is not reported as a failure. */
  @Test
  fun signUpWithEmailAndPassword_returnsFailureWhenFirebaseReturnsNoUser() = runBlocking {
    val auth = mockk<FirebaseAuth>()
    every { auth.createUserWithEmailAndPassword(EMAIL, PASSWORD) } returns
        Tasks.forResult(noUserResult())
    val repository = newRepository(auth)

    val result = repository.signUpWithEmailAndPassword(EMAIL, PASSWORD)

    assertNoUserFailure(result)
  }

  /**
   * Breaks if a sign-up whose profile cannot be created keeps the new Firebase account instead of
   * deleting it.
   */
  @Test
  fun signUpWithEmailAndPassword_deletesAccountWhenProfileCreationFails() = runBlocking {
    val firebaseUser =
        mockk<FirebaseUser> {
          every { uid } returns UID
          every { email } returns EMAIL
          every { delete() } returns Tasks.forResult<Void>(null)
        }
    val authResult = mockk<AuthResult> { every { user } returns firebaseUser }
    val auth = mockk<FirebaseAuth>()
    every { auth.createUserWithEmailAndPassword(EMAIL, PASSWORD) } returns
        Tasks.forResult(authResult)
    // A profile already using this uid makes addUser fail.
    val repository = newRepository(auth, UsersRepositoryLocal(listOf(User(uid = UID))))

    val result = repository.signUpWithEmailAndPassword(EMAIL, PASSWORD)

    assertTrue(result.exceptionOrNull() is IllegalArgumentException)
    verify(exactly = 1) { firebaseUser.delete() }
  }

  /**
   * Breaks if an email sign-in whose profile check fails leaves the user signed in or hides the
   * original failure.
   */
  @Test
  fun signInWithEmailAndPassword_signsOutWhenProfileCheckFails() = runBlocking {
    val firebaseUser = mockk<FirebaseUser> { every { uid } returns UID }
    val authResult = mockk<AuthResult> { every { user } returns firebaseUser }
    val auth = mockk<FirebaseAuth>()
    every { auth.signInWithEmailAndPassword(EMAIL, PASSWORD) } returns Tasks.forResult(authResult)
    every { auth.signOut() } just Runs
    // A mock stands in for a Firestore outage, which the local repository cannot simulate.
    val failure = IllegalStateException("Firestore unavailable")
    val usersRepository = mockk<UsersRepository> { coEvery { getUser(UID) } throws failure }
    val repository = newRepository(auth, usersRepository)

    val result = repository.signInWithEmailAndPassword(EMAIL, PASSWORD)

    assertSame(failure, result.exceptionOrNull())
    verify(exactly = 1) { auth.signOut() }
  }

  /**
   * Breaks if a Google sign-in whose profile check fails leaves the user signed in or hides the
   * original failure.
   */
  @Test
  fun signInWithGoogle_signsOutWhenProfileCheckFails() = runBlocking {
    val firebaseUser = mockk<FirebaseUser> { every { uid } returns UID }
    val authResult = mockk<AuthResult> { every { user } returns firebaseUser }
    val auth = mockk<FirebaseAuth>()
    every { auth.signInWithCredential(any()) } returns Tasks.forResult(authResult)
    every { auth.signOut() } just Runs
    val failure = IllegalStateException("Firestore unavailable")
    val usersRepository = mockk<UsersRepository> { coEvery { getUser(UID) } throws failure }
    val googleSignInHelper =
        mockk<GoogleSignInHelper> { every { getFirebaseCredential(any()) } returns mockk() }
    val repository =
        AuthRepositoryFirebase(
            googleSignInHelper = googleSignInHelper,
            firebaseAuth = auth,
            usersRepository = usersRepository,
        )
    val credential =
        CustomCredential(GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL, Bundle())

    val result = repository.signInWithGoogle(credential)

    assertSame(failure, result.exceptionOrNull())
    verify(exactly = 1) { auth.signOut() }
  }

  /**
   * Breaks if an anonymous sign-in whose profile check fails leaves the user signed in or hides the
   * original failure.
   */
  @Test
  fun signInAnonymous_signsOutWhenProfileCheckFails() = runBlocking {
    val firebaseUser = mockk<FirebaseUser> { every { uid } returns UID }
    val authResult = mockk<AuthResult> { every { user } returns firebaseUser }
    val auth = mockk<FirebaseAuth>()
    every { auth.signInAnonymously() } returns Tasks.forResult(authResult)
    every { auth.signOut() } just Runs
    val failure = IllegalStateException("Firestore unavailable")
    val usersRepository = mockk<UsersRepository> { coEvery { getUser(UID) } throws failure }
    val repository = newRepository(auth, usersRepository)

    val result = repository.signInAnonymous()

    assertSame(failure, result.exceptionOrNull())
    verify(exactly = 1) { auth.signOut() }
  }

  /** Breaks if a password reset that fails for a generic reason is not returned as that failure. */
  @Test
  fun forgotPassword_returnsFailureWhenGenericExceptionThrown() = runBlocking {
    val auth = mockk<FirebaseAuth>()
    val exception = RuntimeException("Network error")
    every { auth.sendPasswordResetEmail(EMAIL) } returns Tasks.forException(exception)
    val repository = newRepository(auth)

    val result = repository.forgotPassword(EMAIL)

    assertTrue(result.isFailure)
    assertSame(exception, result.exceptionOrNull())
  }

  /**
   * Breaks if a password reset for an unknown email reports a failure, revealing that the account
   * does not exist.
   */
  @Test
  fun forgotPassword_returnsSuccessForInvalidUserException() = runBlocking {
    val auth = mockk<FirebaseAuth>()
    val exception = FirebaseAuthInvalidUserException("ERROR_USER_NOT_FOUND", "User not found")
    every { auth.sendPasswordResetEmail(EMAIL) } returns Tasks.forException(exception)
    val repository = newRepository(auth)

    val result = repository.forgotPassword(EMAIL)

    assertTrue(result.isSuccess)
  }

  /**
   * Breaks if upgrading an anonymous user with Google does not update their existing profile with
   * the email and names.
   */
  @Test
  fun signInWithGoogle_anonymousUpgradeEditsExistingProfileWhenUserExists() = runBlocking {
    val anonUser = mockk<FirebaseUser> { every { isAnonymous } returns true }
    val firebaseUser =
        mockk<FirebaseUser> {
          every { uid } returns UID
          every { email } returns EMAIL
        }
    val authResult = mockk<AuthResult> { every { user } returns firebaseUser }
    val auth =
        mockk<FirebaseAuth> {
          every { currentUser } returns anonUser
          every { anonUser.linkWithCredential(any()) } returns Tasks.forResult(authResult)
        }
    val googleSignInHelper =
        mockk<GoogleSignInHelper> { every { getFirebaseCredential(any()) } returns mockk() }
    val usersRepository =
        mockk<UsersRepository> {
          coEvery { getUser(UID) } returns User(uid = UID, email = "")
          coEvery { editUser(UID, any()) } just Runs
        }
    val repository =
        AuthRepositoryFirebase(
            googleSignInHelper = googleSignInHelper,
            firebaseAuth = auth,
            usersRepository = usersRepository,
        )
    val credential =
        CustomCredential(GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL, Bundle())

    val result = repository.signInWithGoogle(credential)

    assertTrue(result.isSuccess)
    assertEquals(firebaseUser, result.getOrNull())
    coVerify { usersRepository.editUser(UID, profileFrom(EMAIL)) }
  }

  /**
   * Breaks if a Google sign-in for a user without a profile does not create one from their email.
   */
  @Test
  fun signInWithGoogle_addsProfileWhenUserDoesNotExist() = runBlocking {
    val firebaseUser =
        mockk<FirebaseUser> {
          every { uid } returns UID
          every { email } returns EMAIL
        }
    val authResult = mockk<AuthResult> { every { user } returns firebaseUser }
    val auth =
        mockk<FirebaseAuth> {
          every { signInWithCredential(any()) } returns Tasks.forResult(authResult)
        }
    val googleSignInHelper =
        mockk<GoogleSignInHelper> { every { getFirebaseCredential(any()) } returns mockk() }
    val usersRepository =
        mockk<UsersRepository> {
          coEvery { getUser(UID) } throws NoSuchElementException("Not found")
          coEvery { addUser(any()) } just Runs
        }
    val repository =
        AuthRepositoryFirebase(
            googleSignInHelper = googleSignInHelper,
            firebaseAuth = auth,
            usersRepository = usersRepository,
        )
    val credential =
        CustomCredential(GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL, Bundle())

    val result = repository.signInWithGoogle(credential)

    assertTrue(result.isSuccess)
    assertEquals(firebaseUser, result.getOrNull())
    coVerify { usersRepository.addUser(profileFrom(EMAIL)) }
  }

  /** Breaks if upgrading an anonymous user with Google overwrites the names they typed. */
  @Test
  fun signInWithGoogle_anonymousUpgradeKeepsTypedNames() = runBlocking {
    val anonUser = mockk<FirebaseUser> { every { isAnonymous } returns true }
    val firebaseUser =
        mockk<FirebaseUser> {
          every { uid } returns UID
          every { email } returns NAMED_EMAIL
        }
    val authResult = mockk<AuthResult> { every { user } returns firebaseUser }
    val auth =
        mockk<FirebaseAuth> {
          every { currentUser } returns anonUser
          every { anonUser.linkWithCredential(any()) } returns Tasks.forResult(authResult)
        }
    val googleSignInHelper =
        mockk<GoogleSignInHelper> { every { getFirebaseCredential(any()) } returns mockk() }
    val usersRepository =
        UsersRepositoryLocal(listOf(User(uid = UID, name = "Grace", surname = "Hopper")))
    val repository =
        AuthRepositoryFirebase(
            googleSignInHelper = googleSignInHelper,
            firebaseAuth = auth,
            usersRepository = usersRepository,
        )
    val credential =
        CustomCredential(GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL, Bundle())

    val result = repository.signInWithGoogle(credential)

    assertTrue(result.isSuccess)
    assertEquals(
        User(uid = UID, name = "Grace", surname = "Hopper", email = NAMED_EMAIL),
        usersRepository.getUser(UID),
    )
  }

  /**
   * Breaks if upgrading an anonymous user by sign-up does not update their existing profile with
   * the email and names.
   */
  @Test
  fun signUpWithEmailAndPassword_anonymousUpgradeEditsExistingProfileWhenUserExists() =
      runBlocking {
        val anonUser = mockk<FirebaseUser> { every { isAnonymous } returns true }
        val linkedUser =
            mockk<FirebaseUser> {
              every { uid } returns UID
              every { email } returns EMAIL
            }
        val authResult = mockk<AuthResult> { every { user } returns linkedUser }
        val auth =
            mockk<FirebaseAuth> {
              every { currentUser } returns anonUser
              every { anonUser.linkWithCredential(any()) } returns Tasks.forResult(authResult)
            }

        val usersRepository =
            mockk<UsersRepository> {
              coEvery { getUser(UID) } returns User(uid = UID, email = "")
              coEvery { editUser(UID, any()) } just Runs
            }
        val repository =
            AuthRepositoryFirebase(firebaseAuth = auth, usersRepository = usersRepository)

        val result = repository.signUpWithEmailAndPassword(EMAIL, PASSWORD)

        assertTrue(result.isSuccess)
        assertEquals(linkedUser, result.getOrNull())
        coVerify { usersRepository.editUser(UID, profileFrom(EMAIL)) }
      }

  /**
   * Breaks if upgrading an anonymous user by sign-up keeps the Unknown names or loses their joined
   * events.
   */
  @Test
  fun signUpWithEmailAndPassword_anonymousUpgradeReplacesUnknownNames() = runBlocking {
    val anonUser = mockk<FirebaseUser> { every { isAnonymous } returns true }
    val linkedUser =
        mockk<FirebaseUser> {
          every { uid } returns UID
          every { email } returns NAMED_EMAIL
        }
    val authResult = mockk<AuthResult> { every { user } returns linkedUser }
    val auth =
        mockk<FirebaseAuth> {
          every { currentUser } returns anonUser
          every { anonUser.linkWithCredential(any()) } returns Tasks.forResult(authResult)
        }
    // An anonymous profile has no email, so its names were generated as Unknown.
    val usersRepository =
        UsersRepositoryLocal(
            listOf(
                User(
                    uid = UID,
                    name = UNKNOWN_NAME,
                    surname = UNKNOWN_NAME,
                    joinedEvents = listOf("event-1"),
                )
            )
        )
    val repository = AuthRepositoryFirebase(firebaseAuth = auth, usersRepository = usersRepository)

    val result = repository.signUpWithEmailAndPassword(NAMED_EMAIL, PASSWORD)

    assertTrue(result.isSuccess)
    assertEquals(
        User(
            uid = UID,
            name = "Ada",
            surname = "Lovelace",
            email = NAMED_EMAIL,
            joinedEvents = listOf("event-1"),
        ),
        usersRepository.getUser(UID),
    )
  }

  /** Breaks if upgrading an anonymous user by sign-up overwrites the names they typed. */
  @Test
  fun signUpWithEmailAndPassword_anonymousUpgradeKeepsTypedNames() = runBlocking {
    val anonUser = mockk<FirebaseUser> { every { isAnonymous } returns true }
    val linkedUser =
        mockk<FirebaseUser> {
          every { uid } returns UID
          every { email } returns NAMED_EMAIL
        }
    val authResult = mockk<AuthResult> { every { user } returns linkedUser }
    val auth =
        mockk<FirebaseAuth> {
          every { currentUser } returns anonUser
          every { anonUser.linkWithCredential(any()) } returns Tasks.forResult(authResult)
        }
    val usersRepository =
        UsersRepositoryLocal(listOf(User(uid = UID, name = "Grace", surname = "Hopper")))
    val repository = AuthRepositoryFirebase(firebaseAuth = auth, usersRepository = usersRepository)

    val result = repository.signUpWithEmailAndPassword(NAMED_EMAIL, PASSWORD)

    assertTrue(result.isSuccess)
    assertEquals(
        User(uid = UID, name = "Grace", surname = "Hopper", email = NAMED_EMAIL),
        usersRepository.getUser(UID),
    )
  }

  /** Breaks if a new account's profile does not get its names from the email. */
  @Test
  fun signUpWithEmailAndPassword_newAccountAddsProfileWithNamesFromEmail() = runBlocking {
    val firebaseUser =
        mockk<FirebaseUser> {
          every { uid } returns UID
          every { email } returns NAMED_EMAIL
        }
    val authResult = mockk<AuthResult> { every { user } returns firebaseUser }
    val auth = mockk<FirebaseAuth>()
    every { auth.createUserWithEmailAndPassword(NAMED_EMAIL, PASSWORD) } returns
        Tasks.forResult(authResult)
    val usersRepository = UsersRepositoryLocal()
    val repository = newRepository(auth, usersRepository)

    val result = repository.signUpWithEmailAndPassword(NAMED_EMAIL, PASSWORD)

    assertTrue(result.isSuccess)
    assertEquals(
        User(uid = UID, name = "Ada", surname = "Lovelace", email = NAMED_EMAIL),
        usersRepository.getUser(UID),
    )
  }

  /** Breaks if an email sign-in changes a profile that already exists. */
  @Test
  fun signInWithEmailAndPassword_keepsExistingProfileNames() = runBlocking {
    val firebaseUser =
        mockk<FirebaseUser> {
          every { uid } returns UID
          every { email } returns NAMED_EMAIL
        }
    val authResult = mockk<AuthResult> { every { user } returns firebaseUser }
    val auth = mockk<FirebaseAuth>()
    every { auth.signInWithEmailAndPassword(NAMED_EMAIL, PASSWORD) } returns
        Tasks.forResult(authResult)
    val profile = User(uid = UID, email = NAMED_EMAIL)
    val usersRepository = UsersRepositoryLocal(listOf(profile))
    val repository = newRepository(auth, usersRepository)

    val result = repository.signInWithEmailAndPassword(NAMED_EMAIL, PASSWORD)

    assertTrue(result.isSuccess)
    // Signing in only creates missing profiles: an existing one is left as it is.
    assertEquals(profile, usersRepository.getUser(UID))
  }

  /** Breaks if an anonymous sign-in does not create a profile with Unknown names. */
  @Test
  fun signInAnonymous_addsProfileWithUnknownNames() = runBlocking {
    val firebaseUser =
        mockk<FirebaseUser> {
          every { uid } returns UID
          every { email } returns null
        }
    val authResult = mockk<AuthResult> { every { user } returns firebaseUser }
    val auth = mockk<FirebaseAuth>()
    every { auth.signInAnonymously() } returns Tasks.forResult(authResult)
    val usersRepository = UsersRepositoryLocal()
    val repository = newRepository(auth, usersRepository)

    val result = repository.signInAnonymous()

    assertTrue(result.isSuccess)
    assertEquals(
        User(uid = UID, name = UNKNOWN_NAME, surname = UNKNOWN_NAME),
        usersRepository.getUser(UID),
    )
  }

  /**
   * Breaks if a failure to update the profile during an anonymous upgrade is not returned as that
   * failure.
   */
  @Test
  fun signUpWithEmailAndPassword_anonymousUpgradeReturnsFailureWhenEditUserFails() = runBlocking {
    val anonUser = mockk<FirebaseUser> { every { isAnonymous } returns true }
    val linkedUser =
        mockk<FirebaseUser> {
          every { uid } returns UID
          every { email } returns EMAIL
        }
    val authResult = mockk<AuthResult> { every { user } returns linkedUser }
    val auth =
        mockk<FirebaseAuth> {
          every { currentUser } returns anonUser
          every { anonUser.linkWithCredential(any()) } returns Tasks.forResult(authResult)
        }

    val exception = IllegalStateException("Edit failed")
    val usersRepository =
        mockk<UsersRepository> {
          coEvery { getUser(UID) } returns User(uid = UID, email = "")
          coEvery { editUser(UID, any()) } throws exception
        }
    val repository = AuthRepositoryFirebase(firebaseAuth = auth, usersRepository = usersRepository)

    val result = repository.signUpWithEmailAndPassword(EMAIL, PASSWORD)

    assertTrue(result.isFailure)
    assertSame(exception, result.exceptionOrNull())
  }

  /**
   * Breaks if a cancellation during the profile check of an anonymous upgrade is caught instead of
   * rethrown.
   */
  @Test
  fun signUpWithEmailAndPassword_anonymousUpgradePropagatesCancellationException() {
    runBlocking {
      val anonUser = mockk<FirebaseUser> { every { isAnonymous } returns true }
      val linkedUser =
          mockk<FirebaseUser> {
            every { uid } returns UID
            every { email } returns EMAIL
          }
      val authResult = mockk<AuthResult> { every { user } returns linkedUser }
      val auth =
          mockk<FirebaseAuth> {
            every { currentUser } returns anonUser
            every { anonUser.linkWithCredential(any()) } returns Tasks.forResult(authResult)
          }

      val cancellation = CancellationException("Cancelled")
      val usersRepository = mockk<UsersRepository> { coEvery { getUser(UID) } throws cancellation }
      val repository =
          AuthRepositoryFirebase(firebaseAuth = auth, usersRepository = usersRepository)

      Assert.assertThrows(CancellationException::class.java) {
        runBlocking { repository.signUpWithEmailAndPassword(EMAIL, PASSWORD) }
      }
    }
  }

  /** Breaks if a cancellation during sign-out is caught instead of rethrown. */
  @Test
  fun signOut_propagatesCancellationException() {
    runBlocking {
      val auth =
          mockk<FirebaseAuth> { every { signOut() } throws CancellationException("Cancelled") }
      val repository = newRepository(auth)
      Assert.assertThrows(CancellationException::class.java) {
        runBlocking { repository.signOut() }
      }
    }
  }

  /** Breaks if a cancellation during a password reset is caught instead of rethrown. */
  @Test
  fun forgotPassword_propagatesCancellationException() {
    runBlocking {
      val auth =
          mockk<FirebaseAuth> {
            every { sendPasswordResetEmail(EMAIL) } returns
                Tasks.forException(CancellationException("Cancelled"))
          }
      val repository = newRepository(auth)
      Assert.assertThrows(CancellationException::class.java) {
        runBlocking { repository.forgotPassword(EMAIL) }
      }
    }
  }

  /** Breaks if a cancellation during an anonymous sign-in is caught instead of rethrown. */
  @Test
  fun signInAnonymous_propagatesCancellationException() {
    runBlocking {
      val auth =
          mockk<FirebaseAuth> {
            every { signInAnonymously() } returns
                Tasks.forException(CancellationException("Cancelled"))
          }
      val repository = newRepository(auth)
      Assert.assertThrows(CancellationException::class.java) {
        runBlocking { repository.signInAnonymous() }
      }
    }
  }

  /** Breaks if a cancellation during an email sign-in is caught instead of rethrown. */
  @Test
  fun signInWithEmailAndPassword_propagatesCancellationException() {
    runBlocking {
      val auth =
          mockk<FirebaseAuth> {
            every { signInWithEmailAndPassword(EMAIL, PASSWORD) } returns
                Tasks.forException(CancellationException("Cancelled"))
          }
      val repository = newRepository(auth)
      Assert.assertThrows(CancellationException::class.java) {
        runBlocking { repository.signInWithEmailAndPassword(EMAIL, PASSWORD) }
      }
    }
  }

  /**
   * Breaks if signInWithEmailAndPassword does not map FirebaseAuthInvalidUserException to
   * InvalidCredentialsException.
   */
  @Test
  fun signInWithEmailAndPassword_returnsInvalidCredentialsExceptionWhenInvalidUserExceptionThrown() =
      runBlocking {
        val auth = mockk<FirebaseAuth>()
        val exception = FirebaseAuthInvalidUserException("ERROR_USER_NOT_FOUND", "User not found")
        every { auth.signInWithEmailAndPassword(EMAIL, PASSWORD) } returns
            Tasks.forException(exception)
        val repository = newRepository(auth)

        val result = repository.signInWithEmailAndPassword(EMAIL, PASSWORD)

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is InvalidCredentialsException)
      }

  /**
   * Breaks if signInWithEmailAndPassword does not map FirebaseNetworkException to
   * NoNetworkException.
   */
  @Test
  fun signInWithEmailAndPassword_returnsNoNetworkExceptionWhenFirebaseNetworkExceptionThrown() =
      runBlocking {
        val auth = mockk<FirebaseAuth>()
        val exception = FirebaseNetworkException("Network error")
        every { auth.signInWithEmailAndPassword(EMAIL, PASSWORD) } returns
            Tasks.forException(exception)
        val repository = newRepository(auth)

        val result = repository.signInWithEmailAndPassword(EMAIL, PASSWORD)

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is NoNetworkException)
      }

  /**
   * Breaks if signUpWithEmailAndPassword does not map FirebaseAuthWeakPasswordException to
   * WeakPasswordException.
   */
  @Test
  fun signUpWithEmailAndPassword_returnsWeakPasswordExceptionWhenWeakPasswordExceptionThrown() =
      runBlocking {
        val auth = mockk<FirebaseAuth>()
        val exception =
            mockk<FirebaseAuthWeakPasswordException> { every { message } returns "Weak password" }
        every { auth.createUserWithEmailAndPassword(EMAIL, PASSWORD) } returns
            Tasks.forException(exception)
        val repository = newRepository(auth)

        val result = repository.signUpWithEmailAndPassword(EMAIL, PASSWORD)

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is WeakPasswordException)
      }

  /**
   * Breaks if signUpWithEmailAndPassword does not map FirebaseNetworkException to
   * NoNetworkException.
   */
  @Test
  fun signUpWithEmailAndPassword_returnsNoNetworkExceptionWhenFirebaseNetworkExceptionThrown() =
      runBlocking {
        val auth = mockk<FirebaseAuth>()
        val exception = FirebaseNetworkException("Network error")
        every { auth.createUserWithEmailAndPassword(EMAIL, PASSWORD) } returns
            Tasks.forException(exception)
        val repository = newRepository(auth)

        val result = repository.signUpWithEmailAndPassword(EMAIL, PASSWORD)

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is NoNetworkException)
      }

  /**
   * Breaks if a failure to link the Google account to an anonymous user is not returned as that
   * failure.
   */
  @Test
  fun signInWithGoogle_anonymousUpgradeReturnsFailureWhenLinkingFails() = runBlocking {
    val anonUser = mockk<FirebaseUser> { every { isAnonymous } returns true }
    val exception = IllegalStateException("Linking failed")
    val auth =
        mockk<FirebaseAuth> {
          every { currentUser } returns anonUser
          every { anonUser.linkWithCredential(any()) } returns Tasks.forException(exception)
        }
    val googleSignInHelper =
        mockk<GoogleSignInHelper> { every { getFirebaseCredential(any()) } returns mockk() }
    val repository =
        AuthRepositoryFirebase(
            googleSignInHelper = googleSignInHelper,
            firebaseAuth = auth,
            usersRepository = mockk(),
        )
    val credential =
        CustomCredential(GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL, Bundle())

    val result = repository.signInWithGoogle(credential)

    assertTrue(result.isFailure)
    assertSame(exception, result.exceptionOrNull())
  }

  /**
   * Breaks if a failure to link the email account to an anonymous user is not returned as that
   * failure.
   */
  @Test
  fun signUpWithEmailAndPassword_anonymousUpgradeReturnsFailureWhenLinkingFails() = runBlocking {
    val anonUser = mockk<FirebaseUser> { every { isAnonymous } returns true }
    val exception = IllegalStateException("Linking failed")
    val auth =
        mockk<FirebaseAuth> {
          every { currentUser } returns anonUser
          every { anonUser.linkWithCredential(any()) } returns Tasks.forException(exception)
        }
    val repository = AuthRepositoryFirebase(firebaseAuth = auth, usersRepository = mockk())

    val result = repository.signUpWithEmailAndPassword(EMAIL, PASSWORD)

    assertTrue(result.isFailure)
    assertSame(exception, result.exceptionOrNull())
  }

  /**
   * Breaks if a cancellation while linking the Google account to an anonymous user is caught
   * instead of rethrown.
   */
  @Test
  fun signInWithGoogle_anonymousUpgradePropagatesCancellationExceptionDuringLinking() {
    runBlocking {
      val anonUser = mockk<FirebaseUser> { every { isAnonymous } returns true }
      val auth =
          mockk<FirebaseAuth> {
            every { currentUser } returns anonUser
            every { anonUser.linkWithCredential(any()) } returns
                Tasks.forException(CancellationException("Cancelled"))
          }
      val googleSignInHelper =
          mockk<GoogleSignInHelper> { every { getFirebaseCredential(any()) } returns mockk() }
      val repository =
          AuthRepositoryFirebase(
              googleSignInHelper = googleSignInHelper,
              firebaseAuth = auth,
              usersRepository = mockk(),
          )
      val credential =
          CustomCredential(GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL, Bundle())

      Assert.assertThrows(CancellationException::class.java) {
        runBlocking { repository.signInWithGoogle(credential) }
      }
    }
  }

  /**
   * Breaks if a cancellation while linking the email account to an anonymous user is caught instead
   * of rethrown.
   */
  @Test
  fun signUpWithEmailAndPassword_anonymousUpgradePropagatesCancellationExceptionDuringLinking() {
    runBlocking {
      val anonUser = mockk<FirebaseUser> { every { isAnonymous } returns true }
      val auth =
          mockk<FirebaseAuth> {
            every { currentUser } returns anonUser
            every { anonUser.linkWithCredential(any()) } returns
                Tasks.forException(CancellationException("Cancelled"))
          }
      val repository = AuthRepositoryFirebase(firebaseAuth = auth, usersRepository = mockk())

      Assert.assertThrows(CancellationException::class.java) {
        runBlocking { repository.signUpWithEmailAndPassword(EMAIL, PASSWORD) }
      }
    }
  }

  /**
   * Breaks if a cancellation during the profile check of a Google sign-in is caught instead of
   * rethrown.
   */
  @Test
  fun signInWithGoogle_propagatesCancellationException() {
    runBlocking {
      val firebaseUser =
          mockk<FirebaseUser> {
            every { uid } returns UID
            every { email } returns EMAIL
          }
      val authResult = mockk<AuthResult> { every { user } returns firebaseUser }
      val auth =
          mockk<FirebaseAuth> {
            every { signInWithCredential(any()) } returns Tasks.forResult(authResult)
          }
      val googleSignInHelper =
          mockk<GoogleSignInHelper> { every { getFirebaseCredential(any()) } returns mockk() }
      val cancellation = CancellationException("Cancelled")
      val usersRepository = mockk<UsersRepository> { coEvery { getUser(UID) } throws cancellation }
      val repository =
          AuthRepositoryFirebase(
              googleSignInHelper = googleSignInHelper,
              firebaseAuth = auth,
              usersRepository = usersRepository,
          )
      val credential =
          CustomCredential(GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL, Bundle())

      Assert.assertThrows(CancellationException::class.java) {
        runBlocking { repository.signInWithGoogle(credential) }
      }
    }
  }

  // Starts collecting the flow of [repository] and returns what it emitted so far.
  @OptIn(ExperimentalCoroutinesApi::class)
  private fun TestScope.collectUsers(
      repository: AuthRepositoryFirebase
  ): Pair<Job, List<FirebaseUser?>> {
    val emitted = mutableListOf<FirebaseUser?>()
    val job =
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
          repository.currentUserFlow.toList(emitted)
        }
    return job to emitted
  }

  /** Breaks if the flow does not emit the current user first, then each later sign-out. */
  @Test
  fun currentUserFlow_emitsTheCurrentUserThenNullOnSignOut() = runTest {
    val user = mockk<FirebaseUser>()
    val signedIn = mockk<FirebaseAuth> { every { currentUser } returns user }
    val signedOut = mockk<FirebaseAuth> { every { currentUser } returns null }
    val listener = slot<FirebaseAuth.AuthStateListener>()
    val auth = mockk<FirebaseAuth>()
    every { auth.addAuthStateListener(capture(listener)) } answers
        {
          listener.captured.onAuthStateChanged(signedIn)
        }
    every { auth.removeAuthStateListener(any()) } just Runs

    val (job, emitted) = collectUsers(newRepository(auth))
    listener.captured.onAuthStateChanged(signedOut)

    assertEquals(listOf(user, null), emitted)
    job.cancel()
    job.join()
  }

  /** Breaks if the auth listener is left registered once nobody collects the flow. */
  @Test
  fun currentUserFlow_removesTheListenerWhenCollectionIsCancelled() = runTest {
    val listener = slot<FirebaseAuth.AuthStateListener>()
    val auth = mockk<FirebaseAuth>()
    every { auth.addAuthStateListener(capture(listener)) } just Runs
    every { auth.removeAuthStateListener(any()) } just Runs

    val (job, _) = collectUsers(newRepository(auth))
    job.cancel()
    job.join()

    verify(exactly = 1) { auth.removeAuthStateListener(listener.captured) }
  }

  // A local users repository keeps the default Firestore one, unavailable here, from being built.
  private fun newRepository(
      auth: FirebaseAuth,
      usersRepository: UsersRepository = UsersRepositoryLocal(),
  ) = AuthRepositoryFirebase(firebaseAuth = auth, usersRepository = usersRepository)

  private fun noUserResult(): AuthResult = mockk { every { user } returns null }

  /** The profile created for [email]: `auth-repository@...` gives `Auth-Repository` / Unknown. */
  private fun profileFrom(email: String) =
      User(uid = UID, name = "Auth-Repository", surname = UNKNOWN_NAME, email = email)

  private fun assertNoUserFailure(result: Result<*>) {
    assertTrue(result.isFailure)
    assertEquals("Firebase sign-in returned no user", result.exceptionOrNull()?.message)
  }

  private companion object {
    const val UID = "auth-repository-uid"
    const val EMAIL = "auth-repository@example.com"
    const val NAMED_EMAIL = "ada.lovelace@example.com"
    const val PASSWORD = "Password123!"
  }
}
