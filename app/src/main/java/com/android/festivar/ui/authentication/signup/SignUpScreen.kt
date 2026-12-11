// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.authentication.signup

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.android.festivar.R
import com.android.festivar.ui.components.FestivarPrimaryButton
import com.android.festivar.ui.components.actions.rememberActionGuard
import com.android.festivar.ui.components.forms.CREDENTIAL_MAX_LENGTH
import com.android.festivar.ui.components.forms.FestivarTextField
import com.android.festivar.ui.components.forms.FormBackHandling
import com.android.festivar.ui.components.layout.FestivarBackButton
import com.android.festivar.ui.components.offline.LocalIsOnline
import com.android.festivar.ui.components.offline.OfflineReason
import com.android.festivar.ui.components.offline.OnlineOnly
import com.android.festivar.ui.components.states.NoticeSnackbar

/** Horizontal padding around the screen content. */
private val ScreenHorizontalPadding = 24.dp

/** Space between the top bar and the header. */
private val TopBarToHeaderSpacing = 16.dp

/** Space between the header and the fields. */
private val HeaderToFieldsSpacing = 24.dp

/** Space between the fields and the sign up button. */
private val FieldsToButtonSpacing = 20.dp

/** Space between the sign up button and the terms. */
private val ButtonToTermsSpacing = 24.dp

/** Space below the terms at the bottom of the screen. */
private val ScreenBottomSpacing = 32.dp

/** Padding above the top bar. */
private val TopBarTopPadding = 16.dp

/** Padding below the top bar. */
private val TopBarBottomPadding = 8.dp

/** Space between the title and the description. */
private val TitleToDescriptionSpacing = 8.dp

/** Vertical spacing between the sign up fields. */
private val FieldSpacing = 12.dp

/** Start padding of the password hint. */
private val HintStartPadding = 4.dp

/** Top padding of the password hint. */
private val HintTopPadding = 6.dp

/** Top padding of the password mismatch error. */
private val MismatchErrorTopPadding = 4.dp

/** Padding below the footer. */
private val FooterBottomPadding = 24.dp

/** Space between the footer text and its sign in button. */
private val FooterTextSpacing = 4.dp

object SignUpScreenTestTags {
  const val ERROR_MESSAGE: String = "errorMessage"
  const val CREATE_ACC_TITLE = "createAccTitle"
  const val EMAIL_FIELD = "emailField"
  const val PASS_FIELD = "passField"
  const val PASS_CONFIRM_FIELD = "passConfirmField"
  const val PASSWORD_MISMATCH_ERROR = "passwordMismatchError"
  const val SIGNUP_BUTTON = "signUpButton"
  const val LOGIN_NOW_BUTTON = "loginNowButton"
}

@Composable
fun SignUpScreen(
    modifier: Modifier = Modifier,
    viewModel: SignUpViewModel,
    onSignInClick: () -> Unit = {},
    onBackClick: () -> Unit = {},
    onSignUpSuccess: () -> Unit = {},
) {
  val isOnline = LocalIsOnline.current
  var isPasswordVisible by remember { mutableStateOf(false) }
  val snackBarHostState = remember { SnackbarHostState() }

  val uiState by viewModel.uiState.collectAsState()
  val errorMessage = uiState.errorMsg?.let { stringResource(it) }

  LaunchedEffect(errorMessage) {
    errorMessage?.let { message ->
      snackBarHostState.showSnackbar(message)
      viewModel.clearError()
    }
  }

  LaunchedEffect(uiState.isAuthenticated) { if (uiState.isAuthenticated) onSignUpSuccess() }
  val enabled = !uiState.isLoading
  FormBackHandling(isSaving = { uiState.isLoading }, onBack = onBackClick) { requestBack ->
    Scaffold(
        modifier = modifier,
        bottomBar = { SignUpFooter(onSignInClick, enabled) },
        snackbarHost = {
          SnackbarHost(
              hostState = snackBarHostState,
          ) { data ->
            NoticeSnackbar(
                message = data.visuals.message,
                actionLabel = stringResource(R.string.signup_snackbar_ok),
                onAction = { data.dismiss() },
                modifier = Modifier.testTag(SignUpScreenTestTags.ERROR_MESSAGE),
            )
          }
        },
    ) { paddingValues ->
      Column(
          modifier =
              Modifier.fillMaxSize()
                  .background(color = MaterialTheme.colorScheme.background)
                  .padding(paddingValues)
                  .padding(horizontal = ScreenHorizontalPadding)
                  .verticalScroll(rememberScrollState()),
          horizontalAlignment = Alignment.Start,
      ) {
        SignUpTopBar(requestBack, enabled)
        Spacer(modifier = Modifier.height(TopBarToHeaderSpacing))
        SignUpHeader()
        Spacer(modifier = Modifier.height(HeaderToFieldsSpacing))
        SignUpFields(
            email = uiState.email,
            onEmailChange = { viewModel.updateEmail(it) },
            password = uiState.password,
            onPasswordChange = { viewModel.updatePassword(it) },
            confirmPassword = uiState.confirmPassword,
            onConfirmPasswordChange = { viewModel.updateConfirmPassword(it) },
            isPasswordVisible = isPasswordVisible,
            onPasswordVisibilityChange = { isPasswordVisible = !isPasswordVisible },
            onSubmit = {
              if (uiState.canSubmit && isOnline) viewModel.signUp(uiState.email, uiState.password)
            },
            enabled = enabled,
        )
        Spacer(modifier = Modifier.height(FieldsToButtonSpacing))
        OnlineOnly(
            modifier = Modifier.fillMaxWidth(),
            reason = OfflineReason.NEEDS_SERVER,
            isOnline = isOnline,
        ) { online ->
          SignUpButton(
              enabled = uiState.canSubmit && online,
              isLoading = uiState.isLoading,
              onClick = { viewModel.signUp(uiState.email, uiState.password) },
          )
        }
        Spacer(modifier = Modifier.height(ButtonToTermsSpacing))
        SignUpTerms()
        Spacer(modifier = Modifier.height(ScreenBottomSpacing))
      }
    }
  }
}

@Composable
private fun SignUpTopBar(onBackClick: () -> Unit, enabled: Boolean) {
  Row(
      modifier =
          Modifier.fillMaxWidth().padding(top = TopBarTopPadding, bottom = TopBarBottomPadding),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
  ) {
    FestivarBackButton(
        onBack = onBackClick,
        contentDescription = stringResource(R.string.signup_back),
        enabled = enabled,
    )
  }
}

@Composable
private fun SignUpHeader() {
  Column {
    Text(
        text = stringResource(R.string.signup_title),
        style = MaterialTheme.typography.displaySmall,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.testTag(SignUpScreenTestTags.CREATE_ACC_TITLE),
    )
    Spacer(modifier = Modifier.height(TitleToDescriptionSpacing))
    Text(
        text = stringResource(R.string.signup_description),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun SignUpFields(
    email: String,
    onEmailChange: (String) -> Unit,
    password: String,
    onPasswordChange: (String) -> Unit,
    confirmPassword: String,
    onConfirmPasswordChange: (String) -> Unit,
    isPasswordVisible: Boolean,
    onPasswordVisibilityChange: () -> Unit,
    onSubmit: () -> Unit,
    enabled: Boolean,
) {
  Column {
    SignUpEmailField(
        value = email,
        onValueChange = onEmailChange,
        label = stringResource(R.string.signup_email),
        tag = SignUpScreenTestTags.EMAIL_FIELD,
        keyboardType = KeyboardType.Email,
        enabled = enabled,
    )
    Spacer(modifier = Modifier.height(FieldSpacing))
    PasswordTextField(
        value = password,
        onValueChange = onPasswordChange,
        label = stringResource(R.string.signup_password),
        tag = SignUpScreenTestTags.PASS_FIELD,
        isPasswordVisible = isPasswordVisible,
        onPasswordVisibilityChange = onPasswordVisibilityChange,
        imeAction = ImeAction.Next,
        enabled = enabled,
    )
    Spacer(modifier = Modifier.height(FieldSpacing))
    PasswordTextField(
        value = confirmPassword,
        onValueChange = onConfirmPasswordChange,
        label = stringResource(R.string.signup_confirm_password),
        tag = SignUpScreenTestTags.PASS_CONFIRM_FIELD,
        isPasswordVisible = isPasswordVisible,
        onPasswordVisibilityChange = onPasswordVisibilityChange,
        showPasswordDescription = stringResource(R.string.signup_show_confirmation_password),
        hidePasswordDescription = stringResource(R.string.signup_hide_confirmation_password),
        imeAction = ImeAction.Done,
        onImeAction = onSubmit,
        enabled = enabled,
    )
    Text(
        text = stringResource(R.string.signup_password_hint),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.padding(start = HintStartPadding, top = HintTopPadding),
    )
    if (confirmPassword.isNotEmpty() && password != confirmPassword) {
      Text(
          text = stringResource(R.string.signup_passwords_do_not_match),
          color = MaterialTheme.colorScheme.error,
          style = MaterialTheme.typography.bodySmall,
          modifier =
              Modifier.padding(top = MismatchErrorTopPadding)
                  .testTag(SignUpScreenTestTags.PASSWORD_MISMATCH_ERROR),
      )
    }
  }
}

@Composable
private fun SignUpEmailField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    tag: String,
    keyboardType: KeyboardType = KeyboardType.Email,
    imeAction: ImeAction = ImeAction.Next,
    enabled: Boolean = true,
) {
  FestivarTextField(
      value = value,
      onValueChange = onValueChange,
      label = label,
      maxLength = CREDENTIAL_MAX_LENGTH,
      modifier = Modifier.testTag(tag),
      enabled = enabled,
      keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
  )
}

@Composable
private fun PasswordTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    tag: String,
    isPasswordVisible: Boolean,
    onPasswordVisibilityChange: (() -> Unit)? = null,
    showPasswordDescription: String = stringResource(R.string.signup_show_password),
    hidePasswordDescription: String = stringResource(R.string.signup_hide_password),
    imeAction: ImeAction = ImeAction.Next,
    onImeAction: (() -> Unit)? = null,
    enabled: Boolean = true,
) {
  FestivarTextField(
      value = value,
      onValueChange = onValueChange,
      label = label,
      maxLength = CREDENTIAL_MAX_LENGTH,
      modifier = Modifier.testTag(tag),
      enabled = enabled,
      visualTransformation =
          if (isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
      keyboardOptions =
          KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = imeAction),
      keyboardActions =
          if (onImeAction != null) KeyboardActions(onDone = { onImeAction() })
          else KeyboardActions.Default,
      trailingIcon =
          onPasswordVisibilityChange?.let { onToggle ->
            {
              IconButton(onClick = onToggle, enabled = enabled) {
                Icon(
                    imageVector =
                        if (isPasswordVisible) Icons.Default.Visibility
                        else Icons.Default.VisibilityOff,
                    contentDescription =
                        if (isPasswordVisible) hidePasswordDescription else showPasswordDescription,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          },
  )
}

@Composable
private fun SignUpButton(
    enabled: Boolean,
    isLoading: Boolean,
    onClick: () -> Unit,
) {
  val guardedSubmit = rememberActionGuard(isLoading, onClick)
  FestivarPrimaryButton(
      text =
          if (isLoading) stringResource(R.string.signup_signing_up)
          else stringResource(R.string.signup_create_account),
      onClick = guardedSubmit,
      enabled = enabled,
      isLoading = isLoading,
      modifier = Modifier.testTag(SignUpScreenTestTags.SIGNUP_BUTTON),
  )
}

@Composable
private fun SignUpTerms() {
  Text(
      text = stringResource(R.string.signup_terms),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
  )
}

@Composable
private fun SignUpFooter(onSignInClick: () -> Unit, enabled: Boolean) {
  Row(
      modifier = Modifier.fillMaxWidth().padding(bottom = FooterBottomPadding),
      horizontalArrangement = Arrangement.Center,
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
        text = stringResource(R.string.signup_already_have_account),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.width(FooterTextSpacing))
    TextButton(
        onClick = onSignInClick,
        enabled = enabled,
        modifier = Modifier.testTag(SignUpScreenTestTags.LOGIN_NOW_BUTTON),
    ) {
      Text(
          text = stringResource(R.string.signup_sign_in),
          style = MaterialTheme.typography.labelLarge,
          textDecoration = TextDecoration.Underline,
      )
    }
  }
}
