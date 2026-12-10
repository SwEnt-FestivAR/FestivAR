// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored by Copilot
// Co-authored-by: Gemini <noreply@google.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.profile

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.contract.ActivityResultContract
import androidx.annotation.StringRes
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier.Companion.any
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.dp
import androidx.credentials.Credential
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.android.festivar.R
import com.android.festivar.model.authentication.AuthRepository
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepository
import com.android.festivar.model.user.UsersRepositoryLocal
import com.android.festivar.ui.authentication.login.LoginScreenTestTags
import com.android.festivar.ui.components.RetryButtonTestTags
import com.google.firebase.auth.FirebaseUser
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import java.util.concurrent.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Wiring only: the screen shows the ViewModel's state and calls back. The rules are unit tested in
 * ProfileViewModelTest.
 */
@RunWith(AndroidJUnit4::class)
class ProfileScreenTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()
  private val activityResultRegistry = TestActivityResultRegistry()

  private val yasser = User(uid = ME, name = "Ameur", surname = "Yasser", email = "yasser@epfl.ch")

  private val users = UsersRepositoryLocal(listOf(yasser))

  /** A users repository whose saves fail with `offline`. */
  private fun offlineUsers() =
      object : UsersRepository by users {
        override suspend fun editUser(uId: String, newValue: User) =
            throw IllegalStateException("offline")
      }

  /**
   * A users repository whose saves wait for [gate], so a save can be kept running, then fail with
   * `offline` when [fails].
   */
  private fun gatedUsers(gate: CompletableDeferred<Unit>, fails: Boolean = false) =
      object : UsersRepository by users {
        override suspend fun editUser(uId: String, newValue: User) {
          gate.await()
          if (fails) throw IllegalStateException("offline")
          users.editUser(uId, newValue)
        }
      }

  private var normalBackCount = 0

  private fun pressSystemBack() {
    composeTestRule.runOnUiThread {
      composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
    }
    composeTestRule.waitForIdle()
  }

  /** Every field and action of the form that a save disables. */
  private val formTags =
      listOf(
          ProfileScreenTestTags.SURNAME_FIELD,
          ProfileScreenTestTags.NAME_FIELD,
          ProfileScreenTestTags.EDIT_PROFILE_PICTURE_BUTTON,
          ProfileScreenTestTags.UPGRADE_BUTTON,
          ProfileScreenTestTags.SIGN_OUT_BUTTON,
          ProfileScreenTestTags.SETTINGS,
      )

  /** Starts a save of an anonymous profile on [gatedUsers], and keeps it running. */
  private fun startASave(
      gate: CompletableDeferred<Unit>,
      fails: Boolean = false,
  ) {
    composeTestRule.runOnUiThread {
      composeTestRule.activity.onBackPressedDispatcher.addCallback(
          object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
              normalBackCount++
            }
          }
      )
    }
    setProfile(
        usersRepository = gatedUsers(gate, fails),
        authRepository = anonymousAuthRepository(),
    )
    composeTestRule.onNodeWithTag(ProfileScreenTestTags.NAME_FIELD).performTextReplacement("Sami")
    saveButton().performClick()
    // Back is only blocked once the screen has recomposed with the running save.
    composeTestRule.waitForIdle()
  }

  /** A users repository whose fetch never ends, so the profile stays loading. */
  private fun neverLoadingUsers() =
      object : UsersRepository by users {
        override suspend fun getUser(uId: String): User = awaitCancellation()
      }

  /** A users repository whose first fetch fails with `offline`, and whose next fetches work. */
  private fun usersFailingTheFirstLoad() =
      object : UsersRepository by users {
        private var failed = false

        override suspend fun getUser(uId: String): User {
          if (!failed) {
            failed = true
            throw IllegalStateException("offline")
          }
          return users.getUser(uId)
        }
      }

  /** An [AuthRepository] whose sign out never ends, so the profile stays signing out. */
  private fun neverSigningOut() = FakeAuthRepository(signOutBehavior = { awaitCancellation() })

  private fun anonymousAuthRepository() =
      FakeAuthRepository(currentUser = mockk<FirebaseUser> { every { isAnonymous } returns true })

  /**
   * Shows the profile of [ME] on [usersRepository], and waits until it is loaded unless
   * [waitForLoad] is false. Returns the ViewModel, so the tests can read its state.
   */
  private fun setProfile(
      usersRepository: UsersRepository = users,
      authRepository: AuthRepository = FakeAuthRepository(),
      onSignedOut: () -> Unit = {},
      onSignOutStarted: () -> Unit = {},
      onSettingsClick: () -> Unit = {},
      credentialManager: CredentialManager = mockk(relaxed = true),
      launchPhotoPicker: ((String) -> Unit)? = null,
      waitForLoad: Boolean = true,
  ): ProfileViewModel {
    val viewModel =
        ProfileViewModel(
            dataRepository =
                DataRepositoryLocal(
                    authRepository = authRepository,
                    usersRepository = usersRepository,
                ),
            uId = ME,
        )
    composeTestRule.setContent {
      CompositionLocalProvider(
          LocalActivityResultRegistryOwner provides
              object : androidx.activity.result.ActivityResultRegistryOwner {
                override val activityResultRegistry = this@ProfileScreenTest.activityResultRegistry
              },
      ) {
        ProfileScreen(
            profileViewModel = viewModel,
            onSignedOut = onSignedOut,
            onSignOutStarted = onSignOutStarted,
            credentialManager = credentialManager,
            onSettingsClick = onSettingsClick,
            launchPhotoPicker = launchPhotoPicker,
        )
      }
    }
    if (waitForLoad) waitForTag(ProfileScreenTestTags.AVATAR)
    return viewModel
  }

  private fun waitForTag(tag: String) =
      composeTestRule.waitUntil(5_000) {
        composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
      }

  private fun saveButton() = composeTestRule.onNodeWithTag(ProfileScreenTestTags.SAVE_BUTTON)

  private fun string(@StringRes id: Int) =
      InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

  private class TestActivityResultRegistry : ActivityResultRegistry() {
    private var requestCode: Int? = null

    override fun <I, O> onLaunch(
        requestCode: Int,
        contract: ActivityResultContract<I, O>,
        input: I,
        options: androidx.core.app.ActivityOptionsCompat?,
    ) {
      this.requestCode = requestCode
    }

    fun dispatchGetContentResult(uri: Uri?) {
      val intent = uri?.let { Intent().setData(it) }
      dispatchResult(requireNotNull(requestCode), Activity.RESULT_OK, intent)
    }
  }

  /** Breaks if the title, avatar, a field or a button disappears. */
  @Test
  fun everyPartOfTheProfileShows() {
    setProfile()

    listOf(
            ProfileScreenTestTags.TITLE,
            ProfileScreenTestTags.AVATAR,
            ProfileScreenTestTags.EDIT_PROFILE_PICTURE_BUTTON,
            ProfileScreenTestTags.EMAIL,
            ProfileScreenTestTags.SURNAME_FIELD,
            ProfileScreenTestTags.NAME_FIELD,
            ProfileScreenTestTags.SAVE_BUTTON,
            ProfileScreenTestTags.SIGN_OUT_BUTTON,
        )
        .forEach { tag -> composeTestRule.onNodeWithTag(tag).assertIsDisplayed() }
  }

  /** Breaks if the settings button is not shown or does not call onSettingsClick. */
  @Test
  fun settingsButtonIsDisplayedAndCallsClickHandler() {
    var settingsClicked = false
    setProfile(onSettingsClick = { settingsClicked = true })

    composeTestRule.onNodeWithTag(ProfileScreenTestTags.SETTINGS).assertIsDisplayed().performClick()

    assertTrue(settingsClicked)
  }

  /** Breaks if editing the profile picture stops requesting image content. */
  @Test
  fun editProfilePictureRequestsImages() {
    var requestedMimeType: String? = null
    setProfile(launchPhotoPicker = { requestedMimeType = it })

    composeTestRule.onNodeWithTag(ProfileScreenTestTags.EDIT_PROFILE_PICTURE_BUTTON).performClick()

    assertEquals("image/*", requestedMimeType)
  }

  /** Breaks if a selected URI stops reaching ProfileViewModel. */
  @Test
  fun selectedProfilePictureIsForwardedToViewModel() {
    val viewModel = setProfile()

    composeTestRule.onNodeWithTag(ProfileScreenTestTags.EDIT_PROFILE_PICTURE_BUTTON).performClick()
    activityResultRegistry.dispatchGetContentResult(Uri.parse("content://profile-picture"))

    composeTestRule.waitUntil(5_000) {
      viewModel.uiState.value.errorMsg == R.string.profile_picture_save_failed
    }
    assertEquals(R.string.profile_picture_save_failed, viewModel.uiState.value.errorMsg)
  }

  /** Breaks if cancelling the picker starts a profile-picture update. */
  @Test
  fun cancelledProfilePicturePickerDoesNothing() {
    val viewModel = setProfile()

    composeTestRule.onNodeWithTag(ProfileScreenTestTags.EDIT_PROFILE_PICTURE_BUTTON).performClick()
    activityResultRegistry.dispatchGetContentResult(null)
    composeTestRule.waitForIdle()

    assertFalse(viewModel.uiState.value.isSaving)
    assertEquals(null, viewModel.uiState.value.errorMsg)
  }

  /** Breaks if the avatar is no longer shown at its large size of 96.dp. */
  @Test
  fun theAvatarIsShownLarge() {
    setProfile()

    composeTestRule
        .onNodeWithTag(ProfileScreenTestTags.AVATAR)
        .assertWidthIsEqualTo(96.dp)
        .assertHeightIsEqualTo(96.dp)
  }

  /** Breaks if the fields stop showing the loaded user. */
  @Test
  fun theFieldsShowTheLoadedUser() {
    setProfile()

    composeTestRule.onNodeWithTag(ProfileScreenTestTags.EMAIL).assertTextContains(yasser.email)
    composeTestRule
        .onNodeWithTag(ProfileScreenTestTags.SURNAME_FIELD)
        .assertTextContains(yasser.surname)
    composeTestRule.onNodeWithTag(ProfileScreenTestTags.NAME_FIELD).assertTextContains(yasser.name)
  }

  /** Breaks if the email becomes a field the user can type into. */
  @Test
  fun theEmailCannotBeEdited() {
    setProfile()

    composeTestRule
        .onNodeWithTag(ProfileScreenTestTags.EMAIL)
        .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.SetText))
  }

  /** Breaks if the spinner stops showing during the load, or the form shows before it ends. */
  @Test
  fun whileLoadingOnlyTheSpinnerShows() {
    setProfile(usersRepository = neverLoadingUsers(), waitForLoad = false)

    composeTestRule.onNodeWithTag(ProfileScreenTestTags.LOADING).assertIsDisplayed()
    composeTestRule.onNodeWithTag(ProfileScreenTestTags.TITLE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(ProfileScreenTestTags.NAME_FIELD).assertDoesNotExist()
    saveButton().assertDoesNotExist()
  }

  /** Breaks if Save stops following canSave: off without changes, on once a name changes. */
  @Test
  fun saveIsEnabledOnlyOnceANameChanges() {
    setProfile()
    saveButton().assertIsNotEnabled()

    composeTestRule.onNodeWithTag(ProfileScreenTestTags.NAME_FIELD).performTextReplacement("Sami")
    saveButton().assertIsEnabled()

    composeTestRule.onNodeWithTag(ProfileScreenTestTags.NAME_FIELD).performTextClearance()
    saveButton().assertIsNotEnabled()
  }

  /**
   * Breaks if the upgrade button does not open the sheet with its fields, or swiping down does not
   * close it.
   */
  @Test
  fun upgradeButtonShowsAndDismissesBottomSheet() {
    setProfile(authRepository = anonymousAuthRepository())

    composeTestRule
        .onNodeWithTag(ProfileScreenTestTags.UPGRADE_BUTTON)
        .assertIsDisplayed()
        .performClick()
    composeTestRule.onNodeWithTag(LoginScreenTestTags.EMAIL_INPUT).assertIsDisplayed()
    composeTestRule.onNodeWithTag(LoginScreenTestTags.PASSWORD_INPUT).assertIsDisplayed()

    composeTestRule.onNodeWithTag(ProfileScreenTestTags.UPGRADE_SHEET).performTouchInput {
      swipeDown()
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(LoginScreenTestTags.EMAIL_INPUT).assertDoesNotExist()
  }

  /** Breaks if closing the upgrade sheet keeps the typed email or password. */
  @Test
  fun dismissingUpgradeBottomSheetClearsCredentials() {
    val viewModel = setProfile(authRepository = anonymousAuthRepository())
    composeTestRule.onNodeWithTag(ProfileScreenTestTags.UPGRADE_BUTTON).performClick()

    composeTestRule
        .onNodeWithTag(LoginScreenTestTags.EMAIL_INPUT)
        .performTextReplacement("user@example.com")
    composeTestRule
        .onNodeWithTag(LoginScreenTestTags.PASSWORD_INPUT)
        .performTextReplacement("password")

    composeTestRule.onNodeWithTag(ProfileScreenTestTags.UPGRADE_SHEET).performTouchInput {
      swipeDown()
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(LoginScreenTestTags.EMAIL_INPUT).assertDoesNotExist()
    assertEquals("", viewModel.uiState.value.email)
    assertEquals("", viewModel.uiState.value.password)
  }

  /**
   * Breaks if the upgrade form does not toggle the password visibility, or does not sign up with
   * the typed credentials.
   */
  @Test
  fun upgradeFormTogglesPasswordVisibilityAndSubmitsCredentials() {
    val authRepository = anonymousAuthRepository().apply { signUpResult = Result.success(mockk()) }
    setProfile(authRepository = authRepository)
    composeTestRule.onNodeWithTag(ProfileScreenTestTags.UPGRADE_BUTTON).performClick()

    composeTestRule
        .onNodeWithTag(LoginScreenTestTags.PASSWORD_INPUT)
        .performTextReplacement("password")
    composeTestRule
        .onNodeWithContentDescription(string(R.string.signup_show_password))
        .performClick()
    composeTestRule
        .onNodeWithContentDescription(string(R.string.signup_hide_password))
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(LoginScreenTestTags.EMAIL_INPUT)
        .performTextReplacement("user@example.com")
    composeTestRule.onNodeWithTag(LoginScreenTestTags.LOGIN_BUTTON).performClick()
    composeTestRule.waitUntil(5_000) { authRepository.signUpCallCount == 1 }
    assertEquals("user@example.com" to "password", authRepository.lastSignUpCredentials)
  }

  /**
   * Breaks if the Google upgrade button does not sign in with the credential it gets, or shows the
   * upgrade error after a successful sign-in.
   */
  @Test
  fun googleUpgradeButtonRequestsCredentialAndUpgradesAccount() {
    val credentialManager = mockk<CredentialManager>()
    val credential = mockk<Credential>()
    val response = mockk<GetCredentialResponse>()
    coEvery { credentialManager.getCredential(any(), any<GetCredentialRequest>()) } returns response
    every { response.credential } returns credential
    var googleUpgradeCalled = false
    val upgradedUser = mockk<FirebaseUser> { every { isAnonymous } returns false }
    val authRepository =
        object :
            FakeAuthRepository(
                currentUser = mockk<FirebaseUser> { every { isAnonymous } returns true }
            ) {
          override suspend fun signInWithGoogle(receivedCredential: Credential) =
              Result.success(upgradedUser).also { googleUpgradeCalled = true }
        }
    setProfile(authRepository = authRepository, credentialManager = credentialManager)

    composeTestRule.onNodeWithTag(ProfileScreenTestTags.UPGRADE_BUTTON).performClick()
    composeTestRule.onNodeWithTag(LoginScreenTestTags.GOOGLE_BUTTON).performClick()

    composeTestRule.waitUntil(5_000) { googleUpgradeCalled }
    composeTestRule
        .onNodeWithText(string(R.string.profile_anon_upgrade_failed))
        .assertDoesNotExist()
  }

  /** Breaks if a failure to get the Google credential does not show the upgrade error. */
  @Test
  fun googleUpgradeButtonFailureShowsErrorSnackbar() {
    val credentialManager = mockk<CredentialManager>()
    coEvery { credentialManager.getCredential(any(), any<GetCredentialRequest>()) } throws
        RuntimeException("Credential fetch failed")

    val authRepository =
        object :
            FakeAuthRepository(
                currentUser = mockk<FirebaseUser> { every { isAnonymous } returns true }
            ) {}
    setProfile(authRepository = authRepository, credentialManager = credentialManager)

    composeTestRule.onNodeWithTag(ProfileScreenTestTags.UPGRADE_BUTTON).performClick()
    composeTestRule.onNodeWithTag(LoginScreenTestTags.GOOGLE_BUTTON).performClick()

    composeTestRule.onNodeWithText(string(R.string.profile_anon_upgrade_failed)).assertIsDisplayed()
  }

  /** Breaks if a Google sign-in cancelled by the user shows the upgrade error. */
  @Test
  fun googleUpgradeButtonCancellationDoesNotShowErrorSnackbar() {
    val credentialManager = mockk<CredentialManager>()
    coEvery { credentialManager.getCredential(any(), any<GetCredentialRequest>()) } throws
        CancellationException("User cancelled credential picker")

    val authRepository =
        object :
            FakeAuthRepository(
                currentUser = mockk<FirebaseUser> { every { isAnonymous } returns true }
            ) {}
    setProfile(authRepository = authRepository, credentialManager = credentialManager)

    composeTestRule.onNodeWithTag(ProfileScreenTestTags.UPGRADE_BUTTON).performClick()
    composeTestRule.onNodeWithTag(LoginScreenTestTags.GOOGLE_BUTTON).performClick()

    composeTestRule
        .onNodeWithText(string(R.string.profile_anon_upgrade_failed))
        .assertDoesNotExist()
  }

  /**
   * Breaks if a field with invalid characters is not shown as an error with its message, Save stays
   * enabled, or the error stays once fixed.
   */
  @Test
  fun invalidCharactersShowAnErrorUnderTheirField() {
    setProfile()
    val nameField = composeTestRule.onNodeWithTag(ProfileScreenTestTags.NAME_FIELD)
    val surnameField = composeTestRule.onNodeWithTag(ProfileScreenTestTags.SURNAME_FIELD)
    val isError = SemanticsMatcher.keyIsDefined(SemanticsProperties.Error)
    composeTestRule.onNodeWithTag(ProfileScreenTestTags.NAME_ERROR).assertDoesNotExist()
    composeTestRule.onNodeWithTag(ProfileScreenTestTags.SURNAME_ERROR).assertDoesNotExist()

    nameField.performTextReplacement("Sami😀")
    nameField.assert(isError)
    composeTestRule
        .onNodeWithTag(ProfileScreenTestTags.NAME_ERROR)
        .assertIsDisplayed()
        .assertTextContains(string(R.string.profile_invalid_name_chars))
    composeTestRule.onNodeWithTag(ProfileScreenTestTags.SURNAME_ERROR).assertDoesNotExist()
    saveButton().assertIsNotEnabled()

    nameField.performTextReplacement("Sami")
    surnameField.performTextReplacement("Kabbaj2")
    surnameField.assert(isError)
    composeTestRule.onNodeWithTag(ProfileScreenTestTags.SURNAME_ERROR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(ProfileScreenTestTags.NAME_ERROR).assertDoesNotExist()
    saveButton().assertIsNotEnabled()

    surnameField.performTextReplacement("Kabbaj")
    surnameField.assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Error))
    composeTestRule.onNodeWithTag(ProfileScreenTestTags.SURNAME_ERROR).assertDoesNotExist()
    saveButton().assertIsEnabled()
  }

  /** Breaks if the fields stop reaching the ViewModel or Save stops saving them. */
  @Test
  fun savingStoresTheTypedNames() {
    val viewModel = setProfile()

    composeTestRule.onNodeWithTag(ProfileScreenTestTags.NAME_FIELD).performTextReplacement("Sami")
    composeTestRule
        .onNodeWithTag(ProfileScreenTestTags.SURNAME_FIELD)
        .performTextReplacement("Kabbaj")
    saveButton().performClick()

    composeTestRule.waitUntil(5_000) { viewModel.uiState.value.user?.name == "Sami" }
    assertEquals(
        yasser.copy(name = "Sami", surname = "Kabbaj"),
        runBlocking { users.getUser(ME) },
    )
    saveButton().assertIsNotEnabled()
  }

  /**
   * Breaks if a successful save does not show the Saved label, or editing again does not reset it.
   */
  @Test
  fun successfulSaveShowsSavedLabelAndResetsOnEdit() {
    val viewModel = setProfile()

    composeTestRule.onNodeWithTag(ProfileScreenTestTags.NAME_FIELD).performTextReplacement("Sami")
    saveButton().performClick()

    composeTestRule.waitUntil(5_000) { viewModel.uiState.value.isSaved }
    composeTestRule.onNodeWithText(string(R.string.profile_saved)).assertIsDisplayed()

    composeTestRule.onNodeWithTag(ProfileScreenTestTags.NAME_FIELD).performTextReplacement("Sam")
    composeTestRule.onNodeWithText(string(R.string.profile_save)).assertIsDisplayed()
  }

  /** Breaks if a failed save stops showing its error in the snackbar. */
  @Test
  fun failedSaveShowsTheError() {
    setProfile(usersRepository = offlineUsers())

    composeTestRule.onNodeWithTag(ProfileScreenTestTags.NAME_FIELD).performTextReplacement("Sami")
    saveButton().performClick()

    waitForTag(ProfileScreenTestTags.ERROR_MESSAGE)
    composeTestRule.onNodeWithText(string(R.string.profile_save_failed)).assertIsDisplayed()
  }

  /**
   * Breaks if a failed load stops showing its error in the snackbar, or shows the form instead of
   * Retry.
   */
  @Test
  fun failedLoadShowsTheError() {
    setProfile(usersRepository = UsersRepositoryLocal(), waitForLoad = false)

    waitForTag(ProfileScreenTestTags.ERROR_MESSAGE)
    composeTestRule.onNodeWithText(string(R.string.profile_load_failed)).assertIsDisplayed()
    composeTestRule.onNodeWithTag(RetryButtonTestTags.BUTTON).assertIsDisplayed()
    saveButton().assertDoesNotExist()
  }

  /** Breaks if Retry stops loading the profile again after a failed load. */
  @Test
  fun retryAfterAFailedLoadShowsTheProfile() {
    setProfile(usersRepository = usersFailingTheFirstLoad(), waitForLoad = false)
    waitForTag(RetryButtonTestTags.BUTTON)

    composeTestRule.onNodeWithTag(RetryButtonTestTags.BUTTON).performClick()

    waitForTag(ProfileScreenTestTags.AVATAR)
    composeTestRule.onNodeWithTag(ProfileScreenTestTags.NAME_FIELD).assertTextContains(yasser.name)
    composeTestRule.onNodeWithTag(RetryButtonTestTags.BUTTON).assertDoesNotExist()
  }

  /** Breaks if an anonymous user signs out without the warning first. */
  @Test
  fun anonymousSignOutShowsConfirmationBeforeSigningOut() {
    var signedOut = false
    setProfile(authRepository = anonymousAuthRepository(), onSignedOut = { signedOut = true })

    composeTestRule.onNodeWithTag(ProfileScreenTestTags.SIGN_OUT_BUTTON).performClick()

    composeTestRule.onNodeWithText(string(R.string.login_warning)).assertIsDisplayed()
    composeTestRule
        .onNodeWithText(string(R.string.profile_anon_sign_out_warning))
        .assertIsDisplayed()
    assertFalse(signedOut)
  }

  /** Breaks if cancelling the warning signs out or keeps it open. */
  @Test
  fun cancellingAnonymousSignOutClosesConfirmationWithoutSigningOut() {
    var signedOut = false
    setProfile(authRepository = anonymousAuthRepository(), onSignedOut = { signedOut = true })

    composeTestRule.onNodeWithTag(ProfileScreenTestTags.SIGN_OUT_BUTTON).performClick()
    composeTestRule.onNodeWithText(string(R.string.action_cancel)).performClick()

    composeTestRule.onNodeWithText(string(R.string.login_warning)).assertDoesNotExist()
    assertFalse(signedOut)
  }

  /** Breaks if confirming the warning does not sign out. */
  @Test
  fun confirmingAnonymousSignOutSignsOut() {
    var signedOut = false
    val viewModel =
        setProfile(authRepository = anonymousAuthRepository(), onSignedOut = { signedOut = true })

    composeTestRule.onNodeWithTag(ProfileScreenTestTags.SIGN_OUT_BUTTON).performClick()
    composeTestRule.onNodeWithText(string(R.string.action_continue_anyway)).performClick()

    composeTestRule.waitUntil(5_000) { signedOut }
    assertTrue(viewModel.uiState.value.signedOut)
  }

  /** Breaks if Sign out stops reaching the auth repository or stops calling onSignedOut. */
  @Test
  fun signOutSignsOutAndCallsOnSignedOut() {
    var signedOut = false
    val viewModel = setProfile(onSignedOut = { signedOut = true })

    composeTestRule.onNodeWithTag(ProfileScreenTestTags.SIGN_OUT_BUTTON).performClick()

    composeTestRule.waitUntil(5_000) { signedOut }
    assertTrue(viewModel.uiState.value.signedOut)
  }

  /** Breaks if Sign out stays enabled while the sign-out is running. */
  @Test
  fun signOutIsDisabledWhileSigningOut() {
    setProfile(authRepository = neverSigningOut())

    composeTestRule.onNodeWithTag(ProfileScreenTestTags.SIGN_OUT_BUTTON).performClick()

    composeTestRule.onNodeWithTag(ProfileScreenTestTags.SIGN_OUT_BUTTON).assertIsNotEnabled()
  }

  /**
   * Breaks if a failed sign-out stops showing its error in the snackbar, or leaves the screen
   * anyway.
   */
  @Test
  fun failedSignOutShowsTheErrorAndStays() {
    var signedOut = false
    val authRepository =
        FakeAuthRepository(signOutResult = Result.failure(IllegalStateException("offline")))
    setProfile(authRepository = authRepository, onSignedOut = { signedOut = true })

    composeTestRule.onNodeWithTag(ProfileScreenTestTags.SIGN_OUT_BUTTON).performClick()

    waitForTag(ProfileScreenTestTags.ERROR_MESSAGE)
    composeTestRule.onNodeWithText(string(R.string.profile_sign_out_failed)).assertIsDisplayed()
    assertFalse(signedOut)
  }

  /**
   * Breaks if Sign out stops calling onSignOutStarted, or calls it only once the sign-out has
   * started, too late for the caller to know that this sign-out is expected.
   */
  @Test
  fun signOutCallsOnSignOutStartedBeforeSigningOut() {
    var signingOutWhenStarted: Boolean? = null
    lateinit var viewModel: ProfileViewModel
    viewModel =
        setProfile(
            authRepository = neverSigningOut(),
            onSignOutStarted = { signingOutWhenStarted = viewModel.uiState.value.isSigningOut },
        )

    composeTestRule.onNodeWithTag(ProfileScreenTestTags.SIGN_OUT_BUTTON).performClick()

    composeTestRule.waitForIdle()
    assertEquals(false, signingOutWhenStarted)
    assertTrue(viewModel.uiState.value.isSigningOut)
  }

  /**
   * Breaks if an anonymous user's Sign out calls onSignOutStarted when the warning only opens, or
   * no longer calls it once they confirm.
   */
  @Test
  fun anonymousSignOutCallsOnSignOutStartedOnlyOnceConfirmed() {
    var started = false
    setProfile(authRepository = anonymousAuthRepository(), onSignOutStarted = { started = true })

    composeTestRule.onNodeWithTag(ProfileScreenTestTags.SIGN_OUT_BUTTON).performClick()
    composeTestRule.waitForIdle()
    assertFalse(started)

    composeTestRule.onNodeWithText(string(R.string.action_continue_anyway)).performClick()
    composeTestRule.waitForIdle()
    assertTrue(started)
  }

  /** Breaks if cancelling the anonymous sign-out warning calls onSignOutStarted. */
  @Test
  fun cancellingAnonymousSignOutDoesNotCallOnSignOutStarted() {
    var started = false
    setProfile(authRepository = anonymousAuthRepository(), onSignOutStarted = { started = true })

    composeTestRule.onNodeWithTag(ProfileScreenTestTags.SIGN_OUT_BUTTON).performClick()
    composeTestRule.onNodeWithText(string(R.string.action_cancel)).performClick()
    composeTestRule.waitForIdle()

    assertFalse(started)
  }

  /** Breaks if the profile screen incorrectly displays a back button. */
  @Test
  fun backButtonIsNotShown() {
    setProfile()

    composeTestRule.onNodeWithTag(ProfileScreenTestTags.BACK).assertDoesNotExist()
  }

  /** Breaks if a field or an action of the profile can still be used while it saves. */
  @Test
  fun whileSaving_theFormIsDisabled() {
    startASave(CompletableDeferred())

    formTags.forEach { composeTestRule.onNodeWithTag(it).assertIsNotEnabled() }
  }

  /** Breaks if the user can leave the profile while its save is still running. */
  @Test
  fun whileSaving_backDoesNothing() {
    startASave(CompletableDeferred())

    pressSystemBack()

    assertEquals(0, normalBackCount)
  }

  /** Breaks if the fields, the actions or back stay blocked once a save has failed. */
  @Test
  fun afterAFailedSave_theFormAndBackWorkAgain() {
    val gate = CompletableDeferred<Unit>()
    startASave(gate, fails = true)

    gate.complete(Unit)
    waitForTag(ProfileScreenTestTags.ERROR_MESSAGE)

    composeTestRule.onNodeWithText(string(R.string.profile_save_failed)).assertIsDisplayed()
    formTags.forEach { composeTestRule.onNodeWithTag(it).assertIsEnabled() }
    pressSystemBack()
    assertEquals(1, normalBackCount)
  }

  private companion object {
    const val ME = "uid-yasser"
  }
}
