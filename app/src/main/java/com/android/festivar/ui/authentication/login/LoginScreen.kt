// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.authentication.login

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.android.festivar.R
import com.android.festivar.ui.components.FestivarPrimaryButton
import com.android.festivar.ui.components.Wordmark
import com.android.festivar.ui.components.actions.rememberActionGuard
import com.android.festivar.ui.components.dialogs.FestivarConfirmDialog
import com.android.festivar.ui.components.forms.CREDENTIAL_MAX_LENGTH
import com.android.festivar.ui.components.forms.FestivarTextField
import com.android.festivar.ui.components.forms.SavingBackHandler
import com.android.festivar.ui.components.layout.OrSeparator
import com.android.festivar.ui.components.offline.LocalIsOnline
import com.android.festivar.ui.components.offline.OfflineReason
import com.android.festivar.ui.components.offline.OnlineOnly
import com.android.festivar.ui.components.states.NoticeSnackbar
import com.android.festivar.ui.theme.AppTheme

/** Horizontal padding around the screen content. */
private val ScreenHorizontalPadding = 16.dp

/** Vertical padding around the screen content. */
private val ScreenVerticalPadding = 12.dp

/** Vertical spacing between the screen sections. */
private val ScreenSectionSpacing = 12.dp

/** Size of the app logo. */
private val LogoSize = 40.dp

/** Space between the logo and the wordmark. */
private val WordmarkStartPadding = 12.dp

/** Space between the description and the login form. */
private val DescriptionToFormSpacing = 20.dp

/** Padding below the sign up row. */
private val SignUpRowBottomPadding = 4.dp

/** Vertical spacing between the login form elements. */
private val FormFieldSpacing = 12.dp

/** Height of the sign in buttons. */
private val AuthButtonHeight = 44.dp

/** Corner radius of the outlined sign in buttons. */
private val SignInButtonCornerRadius = 16.dp

/** Border width of the outlined sign in buttons. */
private val SignInButtonBorderWidth = 1.dp

/** Space before the label of the outlined sign in buttons. */
private val SignInButtonLabelStartPadding = 8.dp

internal object LoginScreenTestTags {
  const val TITLE = "loginTitle"
  const val LOGO = "loginLogo"
  const val CATCHPHRASE = "loginCatchphrase"
  const val EMAIL_INPUT = "loginEmailInput"
  const val PASSWORD_INPUT = "loginPasswordInput"
  const val LOGIN_BUTTON = "loginButton"
  const val GOOGLE_BUTTON = "googleSignInButton"
  const val ANONYMOUS_BUTTON = "anonymousSignInButton"
  const val ERROR_MESSAGE = "loginError"

  const val CREATE_ACC_BUTTON = "createAccountButton"
}

/**
 * Displays login fields and handles authentication events. Offline, Sign in, Google and the
 * anonymous sign in are greyed out (one message under Sign in), the Done key does nothing and the
 * anonymous warning is hidden until the connection is back; the links to the other screens keep
 * working.
 *
 * @param unexpectedSignOut true when the user was sent here by a sign-out they did not ask for: a
 *   snackbar then tells them why. It is read once, when the screen is first drawn.
 * @param onUnexpectedSignOutShown called when that snackbar is shown, so the caller can forget it
 *   and the snackbar does not come back.
 */
@Composable
fun LoginScreen(
    modifier: Modifier = Modifier,
    viewModel: LoginViewModel,
    onSignUpClick: () -> Unit,
    onForgotPasswordClick: () -> Unit = {},
    onSignedIn: () -> Unit = {},
    unexpectedSignOut: Boolean = false,
    onUnexpectedSignOutShown: () -> Unit = {},
    credentialManager: CredentialManager = CredentialManager.create(LocalContext.current),
) {
  val context = LocalContext.current
  val isOnline = LocalIsOnline.current
  val uiState by viewModel.uiState.collectAsState()
  val snackbarHostState = remember { SnackbarHostState() }
  val errorMessage = uiState.errorMsg?.let { stringResource(it) }
  var confirmAnonPopup by rememberSaveable { mutableStateOf(false) }
  val unexpectedSignOutMessage = stringResource(R.string.login_unexpected_sign_out)
  LaunchedEffect(uiState.isSignedIn) { if (uiState.isSignedIn) onSignedIn() }
  LaunchedEffect(errorMessage) {
    errorMessage?.let { message ->
      snackbarHostState.showSnackbar(message)
      viewModel.clearError()
    }
  }
  SavingBackHandler(isSaving = uiState.isLoading)
  // Keyed on Unit, not on unexpectedSignOut: forgetting the flag below must not cancel the
  // snackbar being shown.
  LaunchedEffect(Unit) {
    if (unexpectedSignOut) {
      onUnexpectedSignOutShown()
      snackbarHostState.showSnackbar(unexpectedSignOutMessage)
    }
  }

  Scaffold(
      modifier = modifier,
      snackbarHost = {
        SnackbarHost(snackbarHostState) { data ->
          NoticeSnackbar(
              message = data.visuals.message,
              actionLabel = stringResource(R.string.signup_snackbar_ok),
              onAction = { data.dismiss() },
              modifier = Modifier.testTag(LoginScreenTestTags.ERROR_MESSAGE),
          )
        }
      },
  ) { padding ->
    LoginScreenContent(
        uiState = uiState,
        onEmailChange = viewModel::updateEmail,
        onPasswordChange = viewModel::updatePassword,
        onTogglePasswordVisibility = viewModel::togglePasswordVisibility,
        onLoginClick = viewModel::signIn,
        onGoogleSignInClick = { viewModel.signInWithGoogle(context, credentialManager) },
        onAnonSignInClick = { confirmAnonPopup = true },
        onForgotPasswordClick = onForgotPasswordClick,
        onSignUpClick = onSignUpClick,
        modifier = Modifier.padding(padding),
    )

    if (confirmAnonPopup && isOnline) {
      FestivarConfirmDialog(
          title = stringResource(R.string.login_warning),
          message = stringResource(R.string.login_warning_msg),
          confirmText = stringResource(R.string.action_continue_anyway),
          dismissText = stringResource(R.string.action_cancel),
          onConfirm = {
            viewModel.anonymousAuth()
            confirmAnonPopup = false
          },
          onDismiss = { confirmAnonPopup = false },
          destructive = false,
      )
    }
  }
}

@Composable
private fun LoginScreenContent(
    uiState: LoginUIState,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onTogglePasswordVisibility: () -> Unit,
    onLoginClick: () -> Unit,
    onGoogleSignInClick: () -> Unit,
    onForgotPasswordClick: () -> Unit,
    onSignUpClick: () -> Unit,
    modifier: Modifier = Modifier,
    onAnonSignInClick: () -> Unit,
) {
  val isOnline = LocalIsOnline.current
  Column(
      modifier =
          modifier
              .fillMaxSize()
              .background(MaterialTheme.colorScheme.surface)
              .padding(horizontal = ScreenHorizontalPadding, vertical = ScreenVerticalPadding)
              .verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(ScreenSectionSpacing),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Icon(
          painter = painterResource(R.drawable.app_logo),
          contentDescription = null,
          // The logo keeps its own colours (ink burst on the lime tile), in both themes.
          tint = Color.Unspecified,
          modifier = Modifier.size(LogoSize).testTag(LoginScreenTestTags.LOGO),
      )
      Wordmark(Modifier.padding(start = WordmarkStartPadding).testTag(LoginScreenTestTags.TITLE))
    }

    Text(
        text = stringResource(R.string.login_catchphrase),
        color = MaterialTheme.colorScheme.onSurface,
        style = MaterialTheme.typography.displaySmall,
        modifier = Modifier.testTag(LoginScreenTestTags.CATCHPHRASE),
    )
    Text(
        text = stringResource(R.string.login_description),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyLarge,
    )

    Spacer(modifier = Modifier.height(DescriptionToFormSpacing))

    EmailLoginForm(
        email = uiState.email,
        password = uiState.password,
        isLoading = uiState.isLoading,
        isPasswordVisible = uiState.isPasswordVisible,
        onEmailChange = onEmailChange,
        onPasswordChange = onPasswordChange,
        onLoginClick = onLoginClick,
        onTogglePasswordVisibility = onTogglePasswordVisibility,
        isOnline = isOnline,
    )

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
      TextButton(onClick = onForgotPasswordClick, enabled = !uiState.isLoading) {
        Text(
            text = stringResource(R.string.login_forgot_password),
            style = MaterialTheme.typography.labelSmall,
        )
      }
    }

    OrSeparator()

    // Google
    SignInButton(
        onClick = onGoogleSignInClick,
        enabled = !uiState.isLoading && isOnline,
        showGoogle = true,
        text = stringResource(R.string.login_continue_with_google),
        modifier = Modifier.testTag(LoginScreenTestTags.GOOGLE_BUTTON),
    )

    // Anonymous
    SignInButton(
        onClick = onAnonSignInClick,
        enabled = !uiState.isLoading && isOnline,
        showGoogle = false,
        text = stringResource(R.string.login_no_account),
        modifier = Modifier.testTag(LoginScreenTestTags.ANONYMOUS_BUTTON),
    )

    Spacer(modifier = Modifier.weight(1f))

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxWidth().padding(bottom = SignUpRowBottomPadding),
    ) {
      Text(
          text = stringResource(R.string.login_new_here),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          style = MaterialTheme.typography.bodySmall,
      )
      TextButton(
          onClick = onSignUpClick,
          enabled = !uiState.isLoading,
          modifier = Modifier.testTag(LoginScreenTestTags.CREATE_ACC_BUTTON),
      ) {
        Text(
            text = stringResource(R.string.signup_title),
            style = MaterialTheme.typography.labelMedium,
            textDecoration = TextDecoration.Underline,
        )
      }
    }
  }
}

/**
 * The email and password fields with their sign in button.
 *
 * @param isOnline whether the app is online; offline the button is greyed out with the "needs a
 *   connection" message under it, and the Done key does nothing. It does not read [LocalIsOnline]
 *   itself, so a caller that passes nothing (the Profile upgrade sheet) is unchanged.
 */
@Composable
fun EmailLoginForm(
    email: String,
    password: String,
    isLoading: Boolean,
    isPasswordVisible: Boolean,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onLoginClick: () -> Unit,
    onTogglePasswordVisibility: () -> Unit,
    modifier: Modifier = Modifier,
    buttonText: String = stringResource(R.string.signup_sign_in),
    isOnline: Boolean = true,
) {
  val guardedLogin = rememberActionGuard(isLoading, onLoginClick)
  Column(
      modifier = modifier,
      verticalArrangement = Arrangement.spacedBy(FormFieldSpacing),
  ) {
    FestivarTextField(
        value = email,
        onValueChange = onEmailChange,
        label = stringResource(R.string.signup_email),
        maxLength = CREDENTIAL_MAX_LENGTH,
        modifier = Modifier.fillMaxWidth().testTag(LoginScreenTestTags.EMAIL_INPUT),
        enabled = !isLoading,
        keyboardOptions =
            KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Next,
            ),
    )
    FestivarTextField(
        value = password,
        onValueChange = onPasswordChange,
        label = stringResource(R.string.signup_password),
        maxLength = CREDENTIAL_MAX_LENGTH,
        modifier = Modifier.fillMaxWidth().testTag(LoginScreenTestTags.PASSWORD_INPUT),
        enabled = !isLoading,
        keyboardOptions =
            KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done,
            ),
        keyboardActions = KeyboardActions(onDone = { if (isOnline) guardedLogin() }),
        singleLine = true,
        visualTransformation =
            if (isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
          IconButton(onClick = onTogglePasswordVisibility, enabled = !isLoading) {
            Icon(
                imageVector =
                    if (isPasswordVisible) Icons.Default.Visibility
                    else Icons.Default.VisibilityOff,
                contentDescription =
                    if (isPasswordVisible) stringResource(R.string.signup_hide_password)
                    else stringResource(R.string.signup_show_password),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        },
    )

    OnlineOnly(
        modifier = Modifier.fillMaxWidth(),
        reason = OfflineReason.NEEDS_SERVER,
        isOnline = isOnline,
    ) { online ->
      FestivarPrimaryButton(
          text = buttonText,
          onClick = guardedLogin,
          enabled = !isLoading && online,
          isLoading = isLoading,
          modifier = Modifier.height(AuthButtonHeight).testTag(LoginScreenTestTags.LOGIN_BUTTON),
      )
    }
  }
}

@Composable
fun SignInButton(
    onClick: () -> Unit,
    enabled: Boolean,
    showGoogle: Boolean,
    text: String,
    modifier: Modifier = Modifier,
) {
  Button(
      onClick = onClick,
      enabled = enabled,
      shape = RoundedCornerShape(SignInButtonCornerRadius),
      contentPadding = PaddingValues(0.dp),
      colors =
          ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.surface,
              contentColor = MaterialTheme.colorScheme.onSurface,
          ),
      border = BorderStroke(SignInButtonBorderWidth, MaterialTheme.colorScheme.outlineVariant),
      modifier = modifier.fillMaxWidth().height(AuthButtonHeight),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      if (showGoogle) {
        Icon(
            painter = painterResource(id = R.drawable.ic_google_logo),
            contentDescription = null,
            tint = Color.Unspecified,
        )
      }
      Text(
          text = text,
          color = MaterialTheme.colorScheme.onSurface,
          style = MaterialTheme.typography.labelLarge,
          modifier = Modifier.padding(start = SignInButtonLabelStartPadding),
      )
    }
  }
}

@Preview(showBackground = true, widthDp = 290, heightDp = 638)
@Composable
private fun LoginScreenPreview() {
  AppTheme(darkTheme = false) {
    LoginScreenContent(
        uiState = LoginUIState(),
        onEmailChange = {},
        onPasswordChange = {},
        onTogglePasswordVisibility = {},
        onLoginClick = {},
        onGoogleSignInClick = {},
        onForgotPasswordClick = {},
        onSignUpClick = {},
    ) {}
  }
}

@Preview(showBackground = true, widthDp = 290, heightDp = 638)
@Composable
internal fun LoginScreenUnexpectedSignOutPreview() {
  AppTheme(darkTheme = false) {
    Scaffold(
        snackbarHost = {
          NoticeSnackbar(
              message = stringResource(R.string.login_unexpected_sign_out),
              actionLabel = stringResource(R.string.signup_snackbar_ok),
              onAction = {},
          )
        },
    ) { padding ->
      LoginScreenContent(
          uiState = LoginUIState(),
          onEmailChange = {},
          onPasswordChange = {},
          onTogglePasswordVisibility = {},
          onLoginClick = {},
          onGoogleSignInClick = {},
          onForgotPasswordClick = {},
          onSignUpClick = {},
          modifier = Modifier.padding(padding),
      ) {}
    }
  }
}
