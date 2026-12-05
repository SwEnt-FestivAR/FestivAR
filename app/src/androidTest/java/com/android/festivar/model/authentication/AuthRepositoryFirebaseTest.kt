// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.model.authentication

import android.os.Bundle
import androidx.credentials.CustomCredential
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.FirebaseEmulatorSetup
import com.android.festivar.model.user.UNKNOWN_NAME
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepository
import com.android.festivar.model.user.UsersRepositoryFirebase
import com.android.festivar.model.user.withNamesFromEmail
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.firestore
import java.util.UUID
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AuthRepositoryFirebaseTest {
  private lateinit var usersRepository: UsersRepository
  private lateinit var repository: AuthRepositoryFirebase
  private val createdUids = mutableSetOf<String>()

  @Before
  fun setUp() {
    FirebaseEmulatorSetup.configure()
    Firebase.auth.signOut()
    createdUids.clear()
    usersRepository = UsersRepositoryFirebase(Firebase.firestore)
    repository = AuthRepositoryFirebase(usersRepository = usersRepository)
  }

  /**
   * Breaks if a sign-up does not return and sign in the new user, or does not create their profile.
   */
  @Test
  fun signUpWithEmailAndPassword_returnsCreatedUserAndCreatesProfile() = runBlocking {
    val email = newEmail()

    val user = signUp(email, PASSWORD)

    assertEquals(email, user.email)
    assertNotNull(repository.currentUser)
    assertEquals(user.uid, repository.currentUser?.uid)
    assertEquals(profileFor(user.uid, email), usersRepository.getUser(user.uid))
  }

  /** Breaks if a sign-up does not take the profile's name and surname from the email. */
  @Test
  fun signUpWithEmailAndPassword_generatesNameAndSurnameFromEmail() = runBlocking {
    // The +tag keeps the address unique without changing the generated names.
    val email = "ada.lovelace+${UUID.randomUUID()}@example.com"

    val user = signUp(email, PASSWORD)

    val profile = usersRepository.getUser(user.uid)
    assertEquals("Ada", profile.name)
    assertEquals("Lovelace", profile.surname)
  }

  /** Breaks if a sign-up with an email already in use succeeds. */
  @Test
  fun signUpWithEmailAndPassword_returnsFailureForExistingEmail() = runBlocking {
    val email = newEmail()
    signUp(email, PASSWORD)

    val result = repository.signUpWithEmailAndPassword(email, PASSWORD)

    assertTrue(result.isFailure)
  }

  /** Breaks if an email sign-in does not return the user, or does not create a missing profile. */
  @Test
  fun signInWithEmailAndPassword_returnsUserAndCreatesMissingProfile() = runBlocking {
    val email = newEmail()
    // An account created without its profile, like the ones made before profiles existed.
    createUser(email, PASSWORD)
    Firebase.auth.signOut()

    val user = signIn(email, PASSWORD)

    assertEquals(email, user.email)
    assertEquals(user.uid, repository.currentUser?.uid)
    assertEquals(profileFor(user.uid, email), usersRepository.getUser(user.uid))
  }

  /** Breaks if an email sign-in changes a profile that already exists. */
  @Test
  fun signInWithEmailAndPassword_keepsExistingProfile() = runBlocking {
    val user = signUp(newEmail(), PASSWORD)
    val profile = usersRepository.getUser(user.uid).copy(name = "Ada", surname = "Lovelace")
    usersRepository.editUser(user.uid, profile)
    repository.signOut()

    signIn(user.email!!, PASSWORD)

    assertEquals(profile, usersRepository.getUser(user.uid))
  }

  /** Breaks if a sign-in with a wrong password succeeds or leaves a user signed in. */
  @Test
  fun signInWithEmailAndPassword_returnsFailureForWrongPassword() = runBlocking {
    val email = newEmail()
    createUser(email, PASSWORD)
    Firebase.auth.signOut()

    val result = repository.signInWithEmailAndPassword(email, "incorrect-password")

    assertTrue(result.isFailure)
    assertNull(repository.currentUser)
  }

  /** Breaks if a password reset for an existing email fails. */
  @Test
  fun forgotPassword_returnsSuccessForExistingEmail() = runBlocking {
    val email = newEmail()
    createUser(email, PASSWORD)

    val result = repository.forgotPassword(email)

    assertTrue(result.isSuccess)
  }

  /** Breaks if a password reset for an unknown email fails, revealing that it does not exist. */
  @Test
  fun forgotPassword_returnsSuccessForUnknownEmail() = runBlocking {
    val result = repository.forgotPassword(newEmail())

    assertTrue(result.isSuccess)
  }

  /** Breaks if a password reset for an empty email succeeds. */
  @Test
  fun forgotPassword_returnsFailureForInvalidEmail() = runBlocking {
    val result = repository.forgotPassword("")

    assertTrue(result.isFailure)
  }

  /** Breaks if signing out fails or keeps a current user. */
  @Test
  fun signOut_clearsCurrentUser() = runBlocking {
    signUp(newEmail(), PASSWORD)
    assertNotNull(repository.currentUser)

    val result = repository.signOut()

    assertTrue(result.isSuccess)
    assertNull(repository.currentUser)
  }

  /** Breaks if the flow misses the sign-in that was made, or the sign-out that follows. */
  @Test
  fun currentUserFlow_emitsTheSignedInUserThenNullOnSignOut() = runBlocking {
    val user = signInAnon()
    val emitted = mutableListOf<String?>()

    val collecting =
        repository.currentUserFlow.take(2).onEach { emitted.add(it?.uid) }.launchIn(this)
    withTimeout(10_000) { while (emitted.isEmpty()) yield() }
    repository.signOut()
    withTimeout(10_000) { collecting.join() }

    assertEquals(listOf(user.uid, null), emitted)
  }

  /**
   * Breaks if a Google sign-in does not return and sign in the user, or does not create their
   * profile.
   */
  @Test
  fun signInWithGoogle_returnsUserAndCreatesProfile() = runBlocking {
    val email = newEmail()
    val idToken = """{"sub":"${UUID.randomUUID()}","email":"$email","email_verified":true}"""
    val data = Bundle().apply { putString("id_token", idToken) }
    val credential = CustomCredential(GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL, data)

    val user = signInGoogle(credential)

    assertEquals(email, user.email)
    assertEquals(user.uid, repository.currentUser?.uid)
    assertEquals(profileFor(user.uid, email), usersRepository.getUser(user.uid))
  }

  /** Breaks if a credential that is not a Google one signs in. */
  @Test
  fun signInWithGoogle_returnsFailureForNonGoogleCredential() = runBlocking {
    val credential = CustomCredential("unexpected-credential-type", Bundle())

    val result = repository.signInWithGoogle(credential)

    assertTrue(result.isFailure)
  }

  /**
   * Breaks if an anonymous sign-in does not return an anonymous user, or does not create a profile
   * with Unknown names.
   */
  @Test
  fun signInAnonymous_returnsUserAndCreatesProfile() = runBlocking {
    val user = signInAnon()

    assertNotNull(user)
    assertTrue(user.isAnonymous)
    assertEquals(
        user.uid,
        repository.currentUser?.uid,
    )
    // An anonymous account has no email, so both names are Unknown until it is upgraded.
    assertEquals(
        User(uid = user.uid, name = UNKNOWN_NAME, surname = UNKNOWN_NAME, email = ""),
        usersRepository.getUser(user.uid),
    )
  }

  /**
   * Breaks if upgrading an anonymous account by sign-up changes its uid, or does not update its
   * email and profile.
   */
  @Test
  fun upgradeAnonymousAccountWithEmailAndPassword_preservesUidAndUpdatesEmail() = runBlocking {
    val anonUser = signInAnon()
    val anonUid = anonUser.uid
    assertTrue(anonUser.isAnonymous)

    val email = newEmail()
    val upgradedUser = signUp(email, PASSWORD)

    assertEquals(anonUid, upgradedUser.uid)
    assertEquals(email, upgradedUser.email)
    assertFalse(upgradedUser.isAnonymous)
    assertEquals(profileFor(anonUid, email), usersRepository.getUser(anonUid))
  }

  /**
   * Breaks if upgrading an anonymous account with Google changes its uid, or does not update its
   * email and profile.
   */
  @Test
  fun upgradeAnonymousAccountWithGoogle_preservesUidAndUpdatesEmail() = runBlocking {
    val anonUser = signInAnon()
    val anonUid = anonUser.uid
    assertTrue(anonUser.isAnonymous)

    val email = newEmail()
    val idToken = """{"sub":"${UUID.randomUUID()}","email":"$email","email_verified":true}"""
    val data = Bundle().apply { putString("id_token", idToken) }
    val credential = CustomCredential(GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL, data)

    val upgradedUser = signInGoogle(credential)

    assertEquals(anonUid, upgradedUser.uid)
    assertEquals(email, upgradedUser.email)
    assertFalse(upgradedUser.isAnonymous)
    assertEquals(profileFor(anonUid, email), usersRepository.getUser(anonUid))
  }

  @After
  fun tearDown() {
    runBlocking {
      if (Firebase.auth.currentUser == null) {
        runCatching { Firebase.auth.signInAnonymously().await() }
      }
      val uid = Firebase.auth.currentUser?.uid
      if (uid != null) {
        createdUids.add(uid)
      }
      for (u in createdUids) {
        try {
          usersRepository.deleteUser(u)
        } catch (_: Exception) {}
      }
      createdUids.clear()
    }
    Firebase.auth.signOut()
  }

  private fun newEmail() = "auth-repository-${UUID.randomUUID()}@example.com"

  /** The profile the repository creates for a new account: names are generated from the email. */
  private fun profileFor(uid: String, email: String) =
      User(uid = uid, email = email).withNamesFromEmail()

  private suspend fun signUp(email: String, password: String) =
      repository.signUpWithEmailAndPassword(email, password).getOrThrow().also {
        createdUids.add(it.uid)
      }

  private suspend fun signIn(email: String, password: String) =
      repository.signInWithEmailAndPassword(email, password).getOrThrow().also {
        createdUids.add(it.uid)
      }

  private suspend fun signInGoogle(credential: CustomCredential) =
      repository.signInWithGoogle(credential).getOrThrow().also { createdUids.add(it.uid) }

  private suspend fun signInAnon() =
      repository.signInAnonymous().getOrThrow().also { createdUids.add(it.uid) }

  private suspend fun createUser(email: String, password: String) =
      Firebase.auth.createUserWithEmailAndPassword(email, password).await().user!!.also {
        createdUids.add(it.uid)
      }

  private companion object {
    @JvmStatic
    @BeforeClass
    fun configureFirebaseEmulators() {
      FirebaseEmulatorSetup.configure()
    }

    const val PASSWORD = "Password123!"
  }
}
