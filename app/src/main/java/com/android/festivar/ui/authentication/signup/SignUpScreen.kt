// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.authentication.signup

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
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
import com.android.festivar.ui.authentication.isEmailValid
import com.android.festivar.ui.components.forms.CREDENTIAL_MAX_LENGTH
import com.android.festivar.ui.components.forms.FestivarFieldError
import com.android.festivar.ui.components.forms.FestivarTextField
import com.android.festivar.ui.components.states.NoticeSnackbar

object SignUpScreenTestTags {
  const val ERROR_MESSAGE: String = "errorMessage"
  const val CREATE_ACC_TITLE = "createAccTitle"
  const val EMAIL_FIELD = "emailField"
  const val PASS_FIELD = "passField"
  const val PASS_CONFIRM_FIELD = "passConfirmField"
  const val PASSWORD_MISMATCH_ERROR = "passwordMismatchError"
  const val EMAIL_ERROR = "emailError"
  const val SIGNUP_BUTTON = "signUpButton"
  const val LOGIN_NOW_BUTTON = "loginNowButton"
  const val DISCARD_CONFIRM_BUTTON = "discardSignUpConfirmButton"
  const val DISCARD_CANCEL_BUTTON = "discardSignUpCancelButton"
}

@Composable
fun SignUpScreen(
    modifier: Modifier = Modifier,
    viewModel: SignUpViewModel,
    onSignInClick: () -> Unit = {},
    onBackClick: () -> Unit = {},
    onSignUpSuccess: () -> Unit = {},
) {
  var isPasswordVisible by remember { mutableStateOf(false) }
  var showDiscardConfirmation by remember { mutableStateOf(false) }
  var pendingExit by remember { mutableStateOf<(() -> Unit)?>(null) }
  val snackBarHostState = remember { SnackbarHostState() }

  val uiState by viewModel.uiState.collectAsState()
  val hasDraft =
      uiState.email.isNotEmpty() ||
          uiState.password.isNotEmpty() ||
          uiState.confirmPassword.isNotEmpty()
  fun requestExit(onExit: () -> Unit) {
    if (hasDraft) {
      pendingExit = onExit
      showDiscardConfirmation = true
    } else {
      onExit()
    }
  }
  val requestBack = { requestExit(onBackClick) }
  val requestSignIn = { requestExit(onSignInClick) }

  BackHandler(enabled = !showDiscardConfirmation, onBack = requestBack)

  LaunchedEffect(uiState.errorMsg) {
    uiState.errorMsg?.let { error ->
      snackBarHostState.showSnackbar(error)
      viewModel.clearError()
    }
  }

  LaunchedEffect(uiState.isAuthenticated) { if (uiState.isAuthenticated) onSignUpSuccess() }
  if (showDiscardConfirmation) {
    AlertDialog(
        onDismissRequest = {
          showDiscardConfirmation = false
          pendingExit = null
        },
        title = { Text(stringResource(R.string.signup_discard_title)) },
        text = { Text(stringResource(R.string.signup_discard_message)) },
        confirmButton = {
          TextButton(
              onClick = {
                showDiscardConfirmation = false
                pendingExit?.invoke()
                pendingExit = null
              },
              modifier = Modifier.testTag(SignUpScreenTestTags.DISCARD_CONFIRM_BUTTON),
          ) {
            Text(stringResource(R.string.signup_discard_confirm))
          }
        },
        dismissButton = {
          TextButton(
              onClick = {
                showDiscardConfirmation = false
                pendingExit = null
              },
              modifier = Modifier.testTag(SignUpScreenTestTags.DISCARD_CANCEL_BUTTON),
          ) {
            Text(stringResource(R.string.signup_discard_cancel))
          }
        },
    )
  }
  Scaffold(
      modifier = modifier,
      bottomBar = { SignUpFooter(requestSignIn) },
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
                .padding(horizontal = 24.dp)
                .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.Start,
    ) {
      SignUpTopBar(requestBack)
      Spacer(modifier = Modifier.height(16.dp))
      SignUpHeader()
      Spacer(modifier = Modifier.height(24.dp))
      SignUpFields(
          email = uiState.email,
          onEmailChange = { viewModel.updateEmail(it) },
          password = uiState.password,
          onPasswordChange = { viewModel.updatePassword(it) },
          confirmPassword = uiState.confirmPassword,
          onConfirmPasswordChange = { viewModel.updateConfirmPassword(it) },
          isPasswordVisible = isPasswordVisible,
          onPasswordVisibilityChange = { isPasswordVisible = !isPasswordVisible },
      )
      Spacer(modifier = Modifier.height(20.dp))
      SignUpButton(
          enabled = uiState.canSubmit,
          isLoading = uiState.isLoading,
          onClick = { viewModel.signUp(uiState.email, uiState.password) },
      )
      Spacer(modifier = Modifier.height(24.dp))
      SignUpTerms()
      Spacer(modifier = Modifier.height(32.dp))
    }
  }
}

@Composable
private fun SignUpTopBar(onBackClick: () -> Unit) {
  Row(
      modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
  ) {
    IconButton(onClick = onBackClick) {
      Icon(
          imageVector = Icons.AutoMirrored.Filled.ArrowBack,
          contentDescription = stringResource(R.string.signup_back),
          tint = MaterialTheme.colorScheme.onSurface,
      )
    }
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
    Spacer(modifier = Modifier.height(8.dp))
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
) {
  Column {
    SignUpEmailField(
        value = email,
        onValueChange = onEmailChange,
        label = stringResource(R.string.signup_email),
        tag = SignUpScreenTestTags.EMAIL_FIELD,
        keyboardType = KeyboardType.Email,
    )
    if (email.isNotEmpty() && !isEmailValid(email.trim())) {
      FestivarFieldError(
          message = stringResource(R.string.signup_email_invalid),
          modifier = Modifier.testTag(SignUpScreenTestTags.EMAIL_ERROR),
      )
    }
    Spacer(modifier = Modifier.height(12.dp))
    PasswordTextField(
        value = password,
        onValueChange = onPasswordChange,
        label = stringResource(R.string.signup_password),
        tag = SignUpScreenTestTags.PASS_FIELD,
        isPasswordVisible = isPasswordVisible,
        onPasswordVisibilityChange = onPasswordVisibilityChange,
        imeAction = ImeAction.Next,
    )
    Spacer(modifier = Modifier.height(12.dp))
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
    )
    Text(
        text = stringResource(R.string.signup_password_hint),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.padding(start = 4.dp, top = 6.dp),
    )
    if (confirmPassword.isNotEmpty() && password != confirmPassword) {
      Text(
          text = stringResource(R.string.signup_passwords_do_not_match),
          color = MaterialTheme.colorScheme.error,
          style = MaterialTheme.typography.bodySmall,
          modifier =
              Modifier.padding(top = 4.dp).testTag(SignUpScreenTestTags.PASSWORD_MISMATCH_ERROR),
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
) {
  FestivarTextField(
      value = value,
      onValueChange = onValueChange,
      label = label,
      maxLength = CREDENTIAL_MAX_LENGTH,
      modifier = Modifier.testTag(tag),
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
) {
  FestivarTextField(
      value = value,
      onValueChange = onValueChange,
      label = label,
      maxLength = CREDENTIAL_MAX_LENGTH,
      modifier = Modifier.testTag(tag),
      visualTransformation =
          if (isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
      keyboardOptions =
          KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = imeAction),
      trailingIcon =
          onPasswordVisibilityChange?.let { onToggle ->
            {
              IconButton(onClick = onToggle) {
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
  Button(
      onClick = onClick,
      modifier = Modifier.fillMaxWidth().height(52.dp).testTag(SignUpScreenTestTags.SIGNUP_BUTTON),
      enabled = enabled,
      shape = RoundedCornerShape(16.dp),
      colors =
          ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.primary,
              contentColor = MaterialTheme.colorScheme.onPrimary,
              disabledContainerColor = MaterialTheme.colorScheme.outlineVariant,
              disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
          ),
  ) {
    Text(
        text =
            if (isLoading) stringResource(R.string.signup_signing_up)
            else stringResource(R.string.signup_create_account),
        style = MaterialTheme.typography.labelLarge,
    )
  }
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
private fun SignUpFooter(onSignInClick: () -> Unit) {
  Row(
      modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
      horizontalArrangement = Arrangement.Center,
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
        text = stringResource(R.string.signup_already_have_account),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.width(4.dp))
    TextButton(
        onClick = onSignInClick,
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
