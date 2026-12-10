---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
tags: [festivar, authentication]
area: Authentication
---
# Forgot password

The forgot-password screen lets a person ask for a password reset email. It is open to anybody who reaches it from [[Log in]]; there is no role check. The reset itself (choosing the new password) happens outside the app, through the email sent by Firebase Authentication.

## Behaviour

1. The screen is reached from [[Log in]] with the "Forgot password?" button. The bottom navigation bar is not shown. The email typed on the login screen is not carried over: the field starts empty.
2. The screen shows the prompt "Enter your email address to reset your password", an "Email" field (limited to `CREDENTIAL_MAX_LENGTH` = 320 characters) and the button "Send password reset email".
3. The button is enabled when the email is not blank, no request is running and the last request did not succeed. The email format is not checked.
4. Tapping the button calls `ForgotPasswordViewModel.sendPasswordResetEmail()`. While the request runs, the button is disabled and shows a spinner instead of its text, the email field and "Return to login" are disabled too, and system back does nothing (see [[Form back handling]]). The label and the spinner follow the content colour of the button, so they are readable while it is disabled (for example with an empty email).
5. The email is trimmed and sent to `AuthRepository.forgotPassword`.
6. On success the text "If an account exists for this email, you’ll receive a password reset email." appears under the button, drawn in `primary` (ink in the light theme, lime in the dark one), and the button stays disabled. The same message is shown when no account exists for the address, because the repository reports that case as a success.
7. On failure (for example no network) the text "Unable to send password reset email. Please try again." appears in the error colour, and the button is enabled again, as are the email field, "Return to login" and back.
8. Editing the email removes the success or error text and enables the button again, so another request can be sent.
9. "Return to login" goes back to [[Log in]]. The screen does not go back on its own after a success.

The ViewModel also has an error for a blank email, "Enter your email address" (`ForgotPasswordError.EMPTY_EMAIL`). The screen cannot trigger it: the button is disabled while the email is blank, and the Done key of the keyboard has no action attached.

**Offline**

The screen reads `LocalIsOnline`. Offline, the send button is disabled with "Needs a connection." (`offline_needs_server`) under it. The back arrow and "Return to login" stay enabled, the typed email is kept, and the button is enabled again by itself when the connection is back. The Done key still has no action.

## Screen

File `app/src/main/java/com/android/festivar/ui/authentication/forgotpassword/ForgotPasswordScreen.kt`.

- `ForgotPasswordScreen(onReturnToLogin, modifier, viewModel)`: collects `viewModel.uiState` and passes it, with `viewModel::updateEmail` and `viewModel::sendPasswordResetEmail`, to the content, inside `FormBackHandling` (`isSaving` is `uiState.isLoading`, `onBack` is `onReturnToLogin`, no discard dialog); the content gets its `requestBack` as `onReturnToLogin`. It holds no state of its own.
- `ForgotPasswordScreenContent(uiState, onEmailChange, onSendResetEmail, onReturnToLogin, modifier)` (private): a `Scaffold` with a `Column` (16 dp horizontal and 12 dp vertical padding, 12 dp between items; it does not scroll). From top to bottom:
  1. the prompt, in `titleLarge`;
  2. the email `FestivarTextField` (email keyboard, no capitalization, IME action Done);
  3. the send `Button`, 44 dp high, with a `CircularProgressIndicator` while `uiState.isLoading`;
  4. the success text, when `uiState.isRequestSuccessful`;
  5. the error text, when `uiState.error` is not null; the `ForgotPasswordError` value is mapped to a string resource here (`EMPTY_EMAIL` to `forgot_password_empty_email`, `REQUEST_FAILED` to `forgot_password_request_failed`);
  6. the "Return to login" `TextButton`.
- `ForgotPasswordScreenPreview` (private preview).

Shared components from `ui/components`: `FestivarTextField` and `CREDENTIAL_MAX_LENGTH` (`forms`). See [[Shared components]].

Test tags, in the internal object `ForgotPasswordScreenTestTags`: `EMAIL_INPUT` ("forgot_password_email_input"), `SEND_BUTTON` ("send_password_reset_email_button"), `RETURN_BUTTON` ("return_to_login_button"), `SUCCESS_MESSAGE` ("password_reset_success_message"), `ERROR_MESSAGE` ("password_reset_error_message").

## ViewModel

`ForgotPasswordViewModel(dataRepository: DataRepository)` in `ForgotPasswordViewModel.kt`. It reads `dataRepository.authRepository` (an `AuthRepository`) and uses nothing else from the `DataRepository`.

`ForgotPasswordUIState`:

| Field | Default | Meaning |
|---|---|---|
| `email` | `""` | Text of the email field. |
| `isLoading` | `false` | A reset request is running. |
| `isRequestSuccessful` | `false` | The last request succeeded; the success text is shown and the button is disabled. |
| `error` | `null` | A `ForgotPasswordError`, or null. |

`ForgotPasswordError` is an enum with `EMPTY_EMAIL` and `REQUEST_FAILED`. The ViewModel exposes the enum and the screen picks the string, so this ViewModel holds no user-visible text.

State is exposed as `uiState: StateFlow<ForgotPasswordUIState>`.

Public functions:

- `updateEmail(email)`: stores the text and resets `isRequestSuccessful` to false and `error` to null.
- `sendPasswordResetEmail()`: returns if `isLoading` or `isRequestSuccessful`; sets `error = EMPTY_EMAIL` and returns if the email is blank; otherwise sets `isLoading = true, isRequestSuccessful = false, error = null` and, in `viewModelScope`, calls `authRepository.forgotPassword(email.trim())`. A thrown exception other than `CancellationException` is turned into a failed `Result`. Success sets `isLoading = false, isRequestSuccessful = true`; failure sets `isLoading = false, error = REQUEST_FAILED`.

## Model

- `AuthRepository.forgotPassword(email): Result<Unit>`.
- `AuthRepositoryFirebase` calls `FirebaseAuth.sendPasswordResetEmail(email)`. A `FirebaseAuthInvalidUserException` (no such account, or an invalid one) is logged and returned as a success, so the screen does not reveal whether an account exists. Any other exception is returned as a failure. Nothing is written to Firestore.
- Log lines contain the address masked by `maskEmail` (for example `sk*****@toilet.com`).

The details are in [[Authentication model]].

## Navigation

- Route: `AppScreens.ForgotPassword.name`, no arguments, registered in `authGraph` (`AuthNavGraph.kt`) with `viewModel { ForgotPasswordViewModel(dataRepository) }`.
- Reached only from [[Log in]] (`LoginNavigator.onForgotPasswordClick`).
- `onReturnToLogin` is `LoginNavigator.onReturnToLogin`: `popBackStack(AppScreens.Login.name, inclusive = false)`. This screen has no navigator class of its own; it reuses `LoginNavigator`.

## Files

- `app/src/main/java/com/android/festivar/ui/authentication/forgotpassword/ForgotPasswordScreen.kt`
- `app/src/main/java/com/android/festivar/ui/authentication/forgotpassword/ForgotPasswordViewModel.kt`
- `app/src/main/java/com/android/festivar/navigation/authentication/LoginNavigator.kt`
- `app/src/main/java/com/android/festivar/navigation/authentication/AuthNavGraph.kt`
- `app/src/main/res/values/strings_forgot_password.xml`

## Related

- [[Authentication]]
- [[Log in]]
- [[Authentication model]]
- [[Shared components]]
- [[Form back handling]]
