// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored by Copilot
// Co-authored-by: Gemini <noreply@google.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.profile

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.android.festivar.R
import com.android.festivar.model.user.User
import com.android.festivar.ui.components.FestivarPrimaryButton
import com.android.festivar.ui.components.RetryButton
import com.android.festivar.ui.components.actions.rememberActionGuard
import com.android.festivar.ui.components.dialogs.FestivarConfirmDialog
import com.android.festivar.ui.components.forms.FestivarFieldError
import com.android.festivar.ui.components.forms.FestivarTextField
import com.android.festivar.ui.components.forms.SavingBackHandler
import com.android.festivar.ui.components.offline.LocalIsOnline
import com.android.festivar.ui.components.people.Avatar
import com.android.festivar.ui.components.states.NoticeSnackbar

/** Padding around the error snackbar. */
private val SnackbarPadding = 16.dp

/** Padding around the screen content. */
private val ScreenPadding = 16.dp

/** Space above the avatar. */
private val AvatarTopSpacing = 16.dp

/** Size of the profile avatar. */
private val AvatarSize = 96.dp

/** Size of the edit profile picture button. */
private val EditPictureButtonSize = 28.dp

/** Size of the icon inside the edit profile picture button. */
private val EditPictureIconSize = 16.dp

/** Space between the avatar and the email. */
private val AvatarToEmailSpacing = 16.dp

/** Space between the email and the name fields. */
private val EmailToFieldsSpacing = 24.dp

/** Vertical spacing between the name fields. */
private val FieldSpacing = 12.dp

/** Corner radius of the upgrade and sign out buttons. */
private val ActionButtonCornerRadius = 12.dp

/** Height of the upgrade, save and sign out buttons. */
private val ActionButtonHeight = 48.dp

/** Size of the loading indicator inside a button. */
private val ButtonProgressSize = 16.dp

/** Stroke width of the loading indicator inside a button. */
private val ButtonProgressStrokeWidth = 2.dp

/** Space between the fields and the save button. */
private val FieldsToSaveSpacing = 16.dp

/** Space between the save and sign out buttons. */
private val SaveToSignOutSpacing = 12.dp

/** Tags that the UI tests use to find the elements of the profile screen. */
object ProfileScreenTestTags {
  const val TITLE = "profileTitle"
  const val BACK = "profileBack"
  const val SETTINGS = "profileSettings"
  const val LOADING = "profileLoading"
  const val AVATAR = "profileAvatar"
  const val EDIT_PROFILE_PICTURE_BUTTON = "profileEditPictureButton"
  const val SURNAME_FIELD = "profileSurnameField"
  const val NAME_FIELD = "profileNameField"
  const val EMAIL = "profileEmail"
  const val SAVE_BUTTON = "profileSaveButton"
  const val UPGRADE_BUTTON = "profileUpgradeButton"
  const val UPGRADE_SHEET = "profileUpgradeSheet"
  const val SIGN_OUT_BUTTON = "profileSignOutButton"
  const val ERROR_MESSAGE = "profileErrorMessage"
  const val SURNAME_ERROR = "profileSurnameError"
  const val NAME_ERROR = "profileNameError"
}

/**
 * The profile screen, connected to its [profileViewModel]: it reads the UI state, shows the errors
 * and reports the navigation to the caller.
 *
 * The screen is principally composed of:
 * - the Profile title;
 * - the avatar of the [User];
 * - the email of the [User], which cannot be changed;
 * - a field that shows the surname and can be changed;
 * - a field that shows the name and can be changed;
 * - a button to save the changes typed in the fields;
 * - a button to sign out.
 *
 * @param profileViewModel Holds the profile shown and edited by the screen.
 * @param onSignedOut Called once the user is signed out, so the caller can go to the login screen.
 * @param onSignOutStarted Called just before the user's own sign-out starts (the Sign out button,
 *   or its confirmation for an anonymous user), so the caller knows that this sign-out is expected.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    profileViewModel: ProfileViewModel,
    onSignedOut: () -> Unit = {},
    onSignOutStarted: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    credentialManager: CredentialManager? = null,
    launchPhotoPicker: ((String) -> Unit)? = null,
) {

  val profileUIState by profileViewModel.uiState.collectAsState()
  val context = LocalContext.current
  val rememberedCredentialManager =
      credentialManager ?: remember(context) { CredentialManager.create(context) }
  val snackbarHostState = remember { SnackbarHostState() }
  val photoPicker =
      rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
          profileViewModel.updateProfilePicture(it, context.contentResolver, context.cacheDir)
        }
      }
  val launchPicker = launchPhotoPicker ?: { mimeType -> photoPicker.launch(mimeType) }
  // SheetState is Compose UI state, so it stays local; visibility belongs in ProfileUIState.
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  // Shows each error once in the snackbar, then clears it so it does not come back.
  val errorMsg = profileUIState.errorMsg?.let { stringResource(it) }
  LaunchedEffect(errorMsg) {
    errorMsg?.let { error ->
      snackbarHostState.showSnackbar(error)
      profileViewModel.clearErrorMsg()
    }
  }

  // Leaves the screen once the sign-out succeeded.
  LaunchedEffect(profileUIState.signedOut) { if (profileUIState.signedOut) onSignedOut() }

  // System back does nothing while the profile or its picture saves.
  SavingBackHandler(isSaving = profileUIState.isSaving)

  Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        topBar = {
          TopAppBar(
              title = {
                Text(
                    text = stringResource(R.string.profile_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.testTag(ProfileScreenTestTags.TITLE),
                )
              },
              actions = {
                IconButton(
                    onClick = onSettingsClick,
                    enabled = !profileUIState.isSaving,
                    modifier = Modifier.testTag(ProfileScreenTestTags.SETTINGS),
                ) {
                  Icon(
                      Icons.Default.Settings,
                      contentDescription = stringResource(R.string.title_activity_settings),
                  )
                }
              },
          )
        },
    ) { padding ->
      ProfileScreenContent(
          uiState = profileUIState,
          onSurnameChange = profileViewModel::updateSurname,
          onNameChange = profileViewModel::updateName,
          onSaveClick = profileViewModel::saveChanges,
          onEditProfilePictureClick = { launchPicker("image/*") },
          onSignOutClick = {
            if (profileUIState.isUserAnonymous) {
              profileViewModel.showSignOutWarning()
            } else {
              onSignOutStarted()
              profileViewModel.signOut()
            }
          },
          onRetryClick = profileViewModel::getUserInformation,
          onUpgradeClick = profileViewModel::showUpgradeSheet,
          modifier = Modifier.padding(padding),
      )
    }

    when (profileUIState.activeDialog) {
      ProfileDialog.UPGRADE_SHEET -> {
        UpgradeBottomSheet(
            onUpgradeCancel = profileViewModel::hideUpgradeSheet,
            sheetState = sheetState,
            uiState = profileUIState,
            onEmailChange = profileViewModel::updateEmail,
            onPasswordChange = profileViewModel::updatePassword,
            onLoginClick = profileViewModel::upgradeWithEmail,
            onTogglePasswordVisibility = profileViewModel::togglePasswordVisibility,
            onGoogleUpgrade = {
              profileViewModel.upgradeWithGoogle(context, rememberedCredentialManager)
            },
            snackbarHostState = snackbarHostState,
        )
      }
      ProfileDialog.SIGN_OUT_WARNING -> {
        FestivarConfirmDialog(
            title = stringResource(R.string.login_warning),
            message = stringResource(R.string.profile_anon_sign_out_warning),
            confirmText = stringResource(R.string.action_continue_anyway),
            dismissText = stringResource(R.string.action_cancel),
            onConfirm = {
              profileViewModel.hideSignOutWarning()
              onSignOutStarted()
              profileViewModel.signOut()
            },
            onDismiss = profileViewModel::hideSignOutWarning,
            destructive = true,
        )
      }
      null -> {
        ProfileErrorSnackbar(
            snackbarHostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(SnackbarPadding),
        )
      }
    }
  }
}

@Composable
internal fun ProfileErrorSnackbar(
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
  SnackbarHost(
      hostState = snackbarHostState,
      modifier = modifier,
  ) { data ->
    NoticeSnackbar(
        message = data.visuals.message,
        actionLabel = "",
        onAction = {},
        modifier = Modifier.testTag(ProfileScreenTestTags.ERROR_MESSAGE),
    )
  }
}

/**
 * What the profile screen draws for a given [uiState], without any ViewModel, so that previews and
 * tests can show any state. It covers the body of the screen, not the top bar and the Profile
 * title.
 *
 * @param uiState The state of the UI, taken from the ViewModel.
 * @param onSurnameChange Called with the new surname when the user types in the Surname field.
 * @param onNameChange Called with the new name when the user types in the Name field.
 * @param onSaveClick Called when the user clicks on the Save changes button.
 * @param onSignOutClick Called when the user clicks on the Sign out button.
 * @param modifier The [Modifier] applied to the column that holds the body of the screen.
 */
@Composable
internal fun ProfileScreenContent(
    uiState: ProfileUIState,
    onSurnameChange: (String) -> Unit,
    onNameChange: (String) -> Unit,
    onSaveClick: () -> Unit,
    onEditProfilePictureClick: () -> Unit,
    onSignOutClick: () -> Unit,
    onRetryClick: () -> Unit,
    onUpgradeClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
  Column(
      modifier = modifier.fillMaxSize().padding(ScreenPadding),
      horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    // Until the profile is loaded there is nothing to show or edit.
    if (uiState.isLoading) {
      Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(modifier = Modifier.testTag(ProfileScreenTestTags.LOADING))
      }
      return@Column
    }

    // The load failed: there is nothing to edit, so only offer to try again or to sign out.
    if (uiState.user == null) {
      Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
        RetryButton(onClick = onRetryClick)
      }
      SignOutButton(
          onClick = onSignOutClick,
          isSigningOut = uiState.isSigningOut,
          signedOut = uiState.signedOut,
      )
      return@Column
    }

    Column(
        modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Spacer(modifier = Modifier.height(AvatarTopSpacing))

      // The avatar shows the saved user, so its initials only change once the changes are saved.
      // The email is shown under it and cannot be edited.
      uiState.user.let { user ->
        Box(
            modifier = Modifier.testTag(ProfileScreenTestTags.AVATAR),
            contentAlignment = Alignment.BottomEnd,
        ) {
          Avatar(user = user, modifier = Modifier.size(AvatarSize))
          IconButton(
              onClick = onEditProfilePictureClick,
              // Offline, a picture cannot be uploaded; the other fields can still be changed.
              enabled = !uiState.isSaving && LocalIsOnline.current,
              modifier =
                  Modifier.size(EditPictureButtonSize)
                      .testTag(ProfileScreenTestTags.EDIT_PROFILE_PICTURE_BUTTON),
              colors =
                  androidx.compose.material3.IconButtonDefaults.iconButtonColors(
                      containerColor = MaterialTheme.colorScheme.primary,
                      contentColor = MaterialTheme.colorScheme.onPrimary,
                  ),
          ) {
            Icon(
                imageVector = Icons.Default.Create,
                contentDescription = stringResource(R.string.profile_edit_picture),
                modifier = Modifier.size(EditPictureIconSize),
            )
          }
        }
        Spacer(modifier = Modifier.height(AvatarToEmailSpacing))
        Text(
            text = user.email,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag(ProfileScreenTestTags.EMAIL),
        )
      }

      Spacer(modifier = Modifier.height(EmailToFieldsSpacing))

      FestivarTextField(
          value = uiState.surname,
          onValueChange = onSurnameChange,
          label = stringResource(R.string.profile_field_surname),
          modifier = Modifier.testTag(ProfileScreenTestTags.SURNAME_FIELD),
          enabled = !uiState.isSaving,
          isError = uiState.surnameInvalid,
      )
      if (uiState.surnameInvalid) {
        FestivarFieldError(
            message = stringResource(R.string.profile_invalid_name_chars),
            modifier = Modifier.testTag(ProfileScreenTestTags.SURNAME_ERROR),
        )
      }

      Spacer(modifier = Modifier.height(FieldSpacing))
      FestivarTextField(
          value = uiState.name,
          onValueChange = onNameChange,
          label = stringResource(R.string.profile_field_name),
          modifier = Modifier.testTag(ProfileScreenTestTags.NAME_FIELD),
          enabled = !uiState.isSaving,
          isError = uiState.nameInvalid,
      )

      if (uiState.nameInvalid) {
        FestivarFieldError(
            message = stringResource(R.string.profile_invalid_name_chars),
            modifier = Modifier.testTag(ProfileScreenTestTags.NAME_ERROR),
        )
      }
    }

    if (uiState.isUserAnonymous) {
      Button(
          onClick = onUpgradeClick,
          enabled = !uiState.isSaving,
          shape = RoundedCornerShape(ActionButtonCornerRadius),
          modifier =
              Modifier.fillMaxWidth()
                  .height(ActionButtonHeight)
                  .testTag(ProfileScreenTestTags.UPGRADE_BUTTON),
      ) {
        if (uiState.isLoading) {
          CircularProgressIndicator(
              modifier = Modifier.size(ButtonProgressSize),
              strokeWidth = ButtonProgressStrokeWidth,
          )
        } else {
          Text(
              text = stringResource(R.string.profile_anon_upgrade),
              style = MaterialTheme.typography.labelLarge,
          )
        }
      }
    }

    Spacer(modifier = Modifier.height(FieldsToSaveSpacing))

    val guardedSave = rememberActionGuard(uiState.isSaving, onSaveClick)
    FestivarPrimaryButton(
        text =
            stringResource(
                if (uiState.isSaved) R.string.profile_saved else R.string.profile_save,
            ),
        onClick = guardedSave,
        enabled = uiState.canSave,
        isLoading = uiState.isSaving,
        modifier =
            Modifier.fillMaxWidth()
                .height(ActionButtonHeight)
                .testTag(ProfileScreenTestTags.SAVE_BUTTON),
    )
    Spacer(modifier = Modifier.height(SaveToSignOutSpacing))

    SignOutButton(
        onClick = onSignOutClick,
        isSigningOut = uiState.isSigningOut,
        signedOut = uiState.signedOut,
        isSaving = uiState.isSaving,
    )
  }
}

@Composable
private fun SignOutButton(
    onClick: () -> Unit,
    isSigningOut: Boolean,
    signedOut: Boolean,
    isSaving: Boolean = false,
) {
  OutlinedButton(
      onClick = onClick,
      enabled = !isSigningOut && !signedOut && !isSaving,
      shape = RoundedCornerShape(ActionButtonCornerRadius),
      modifier =
          Modifier.fillMaxWidth()
              .height(ActionButtonHeight)
              .testTag(ProfileScreenTestTags.SIGN_OUT_BUTTON),
      colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
  ) {
    if (isSigningOut) {
      CircularProgressIndicator(
          modifier = Modifier.size(ButtonProgressSize),
          strokeWidth = ButtonProgressStrokeWidth,
      )
    } else {
      Text(text = stringResource(R.string.profile_sign_out))
    }
  }
}
