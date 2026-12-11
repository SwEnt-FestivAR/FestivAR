---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
tags: [festivar, authentication]
area: Authentication
---
# Log in

The login screen is the entry point for anybody who is not signed in. From it a person can sign in with an email and a password, sign in with a Google account, or continue without an account (an anonymous Firebase account, after a warning dialog). It also leads to [[Sign up]] and [[Forgot password]]. There is no role check here: every visitor sees the same screen.

## Behaviour

**How the screen is reached**

- At app start, `FestivAR` in `MainActivity.kt` picks the start destination: `AppScreens.EventsOverview` when `dataRepository.authRepository.currentUser` is not null, `AppScreens.Login` otherwise (a `startDestinationOverride` parameter can force another one).
- From any protected route, when nobody is signed in: see [[Signed-in gate]]. If the user was signed out while that route was open, the login shows the unexpected sign-out message (below).
- After a sign-out on the profile screen (`ProfileNavigator.onSignedOut`), with the whole back stack cleared.
- Back from [[Sign up]] and [[Forgot password]].

The bottom navigation bar is not shown on this screen.

**Unexpected sign-out message**

When the [[Signed-in gate]] sent the user here because they were signed out while a screen was open, a snackbar shows "An unexpected error happened and you have been signed out. Please sign in again." (`login_unexpected_sign_out`), with the "OK" action. It is not shown at app start, after the profile's Sign out button, or when coming back from [[Sign up]] or [[Forgot password]]. It is shown once: the flag is cleared as soon as the snackbar appears, so it does not come back after a rotation or a later return to the login.

**Email and password**

1. The user types in the "Email" and "Password" fields. Both are limited to `CREDENTIAL_MAX_LENGTH` = 320 characters; text typed or pasted past the limit is cut by `FestivarTextField`.
2. The eye icon at the end of the password field shows or hides the password (content descriptions "Show password" / "Hide password"). The password is hidden by default.
3. Tapping the "Sign in" button, or the Done key of the keyboard in the password field (only online), calls `LoginViewModel.signIn()`.
4. If the email or the password is blank, nothing is sent and the snackbar shows "Enter your email address and password". This is the only client-side check: the email format and the password length are not checked on this screen.
5. Otherwise the email is trimmed (the password is not) and `AuthRepository.signInWithEmailAndPassword` is called. While it runs, `isLoading` is true: the "Sign in" button is disabled and shows a spinner instead of its text, and the Google and anonymous buttons are disabled too. So are the email field, the password field and its visibility toggle, the "Forgot password?" button and the "Create an account" button, and system back does nothing meanwhile: it is blocked by `SavingBackHandler` (see [[Form back handling]]) and is normal again as soon as `isLoading` is false. Nothing else changes about back on this screen: when no sign-in runs, back is not handled by the screen. After a failure `isLoading` is false again, so everything is enabled and the error message is shown.
6. On success `isSignedIn` becomes true and the screen calls `onSignedIn`, which opens the events overview and clears the back stack.
7. On failure the snackbar shows "Unable to sign in. Check your details and try again.", whatever the cause (wrong password, unknown account, no network, failure to create the user profile).

**Google**

1. Tapping "Continue with Google" calls `LoginViewModel.signInWithGoogle(context, credentialManager)`.
2. The ViewModel builds a `GetSignInWithGoogleOption` with the string resource `default_web_client_id`, wraps it in a `GetCredentialRequest` and calls `credentialManager.getCredential(context, request)`, which opens the system Google account sheet.
3. The returned credential goes to `AuthRepository.signInWithGoogle`. Success and loading behave as for email sign-in.
4. Errors shown in the snackbar:
   - the user closes the sheet (`GetCredentialCancellationException`): "Sign-in cancelled";
   - no Google account is available (`NoCredentialException`): "No credentials available";
   - any other `GetCredentialException`: "Failed to get credentials";
   - anything else, including a failure returned by the repository: "Unable to sign in. Check your details and try again."

**Without an account (anonymous)**

1. Tapping "Use without account" does not sign in directly: it sets `confirmAnonPopup` and opens a `FestivarConfirmDialog` with the title "Warning", the message "This will create a temporary account that will disappear as soon as you sign out or delete the app.", a confirm button "Continue anyway" and a dismiss button "Cancel". The dialog is not styled as destructive (`destructive = false`).
2. "Cancel" or dismissing the dialog closes it and does nothing else.
3. "Continue anyway" calls `LoginViewModel.anonymousAuth()` and closes the dialog. The ViewModel calls `AuthRepository.signInAnonymous()`; success, loading and failure behave as for email sign-in (failure message: "Unable to sign in. Check your details and try again.").

**Errors**

All errors are shown in a `NoticeSnackbar` with an "OK" action that dismisses it. After the snackbar closes, the screen calls `LoginViewModel.clearError()`. Editing the email or the password also clears the error.

The five error messages of this screen (the blank-fields message, the three Credential Manager messages and the generic one) are hard-coded English strings in `LoginViewModel.kt`; they are not string resources and are not translated.

**Other links**

- "Forgot password?" (right-aligned under the form) calls `onForgotPasswordClick` and opens [[Forgot password]].
- "New here? " followed by the text button "Create an account" calls `onSignUpClick` and opens [[Sign up]].

**Offline**

The screen reads `LocalIsOnline`. Offline, "Sign in", "Continue with Google" and the anonymous button are disabled, and one "Needs a connection." (`offline_needs_server`) is shown under "Sign in" for the three of them. The Done key of the password field does nothing. The anonymous warning dialog is hidden while offline (its "Continue anyway" would call a server action); `confirmAnonPopup` stays set, so the dialog comes back by itself once online. "Forgot password?" and "Create an account" stay enabled, the typed text is kept, and everything is enabled again by itself when the connection is back. Nothing is queued.

## Screen

File `app/src/main/java/com/android/festivar/ui/authentication/login/LoginScreen.kt`.

- `LoginScreen(modifier, viewModel, onSignUpClick, onForgotPasswordClick = {}, onSignedIn = {}, unexpectedSignOut = false, onUnexpectedSignOutShown = {}, credentialManager = CredentialManager.create(LocalContext.current))`: the stateful entry point. It collects `viewModel.uiState`, owns the `SnackbarHostState` and the `confirmAnonPopup` flag (`rememberSaveable`, so the dialog survives rotation), calls `SavingBackHandler(isSaving = uiState.isLoading)`, and holds three `LaunchedEffect`s: one keyed on `uiState.isSignedIn` that calls `onSignedIn()`, one keyed on `uiState.errorMsg` that shows the snackbar and then calls `viewModel.clearError()`, and one keyed on `Unit` that, when `unexpectedSignOut` is true, calls `onUnexpectedSignOutShown()` and then shows the unexpected sign-out message. That last one is keyed on `Unit` so that clearing the flag does not cancel the snackbar being shown; `unexpectedSignOut` is therefore read once, when the screen is first drawn. It draws a `Scaffold` with the snackbar host, the content and the anonymous confirmation dialog.
- `LoginScreenContent(...)` (private): the stateless layout, a vertically scrollable `Column` with 16 dp horizontal and 12 dp vertical padding and 12 dp between items. From top to bottom:
  1. a row with the logo (`R.drawable.app_logo`, 40 dp: the ink burst on a lime rounded tile, the launcher icon look, drawn with its own colours: `tint = Color.Unspecified`, so `@color/logo_tile` and `@color/logo_burst`, the same in both themes) and, 12 dp after it, the `Wordmark` ("Festiv" and "AR" on a rounded box, read as "FestivAR"), see [[Wordmark]];
  2. the catchphrase "Every table in the right place." and the description "Create events and tasks, and keep everything in one place.";
  3. `EmailLoginForm`;
  4. the "Forgot password?" text button, aligned to the end;
  5. `OrSeparator` (a divider with "or" in the middle);
  6. `SignInButton` "Continue with Google" with the Google logo;
  7. `SignInButton` "Use without account";
  8. a centred row with "New here? " and the "Create an account" text button.
- `EmailLoginForm(email, password, isLoading, isPasswordVisible, onEmailChange, onPasswordChange, onLoginClick, onTogglePasswordVisibility, modifier, buttonText = "Sign in", isOnline = true)` (public; the profile's upgrade sheet reuses it): both fields and the visibility toggle are disabled while `isLoading`, like the button. the email field (email keyboard, IME action Next), the password field (password keyboard, IME action Done that calls `onLoginClick` when `isOnline`, single line, visibility toggle as trailing icon) and the primary button, 44 dp high, which shows a `CircularProgressIndicator` while `isLoading`. The button is wrapped in `OnlineOnly(reason = NEEDS_SERVER, isOnline = isOnline)`: offline it is disabled and the message sits under it. `EmailLoginForm` does not read `LocalIsOnline` itself, so the Profile upgrade sheet, which passes nothing, always has it online; `LoginScreenContent` passes `LocalIsOnline.current`. The spinner takes the content colour of the button (`LocalContentColor`), so it stays readable on the disabled button.
- `SignInButton(onClick, enabled, showGoogle, text, modifier)` (public): a 44 dp outlined button on the surface colour; `showGoogle` adds `R.drawable.ic_google_logo` before the text, with the hard-coded content description "Google Logo".
- `EmailLoginForm` and `SignInButton` are also used by `UpgradeBottomSheetContent` in `ui/profile/ProfileAccountUpgrader.kt` (with `buttonText` set to the upgrade label and the tag `LoginScreenTestTags.GOOGLE_BUTTON` on its Google button), see [[Profile and users]].
- `LoginScreenPreview` (private preview).

Shared components from `ui/components`: `Wordmark`, `FestivarTextField` and `CREDENTIAL_MAX_LENGTH` (`forms`), `OrSeparator` (`layout`), `NoticeSnackbar` (`states`), `FestivarConfirmDialog` (`dialogs`). See [[Shared components]].

Test tags, in the internal object `LoginScreenTestTags`: `TITLE` ("loginTitle", on the `Wordmark`), `LOGO` ("loginLogo", on the logo), `CATCHPHRASE` ("loginCatchphrase"), `EMAIL_INPUT` ("loginEmailInput"), `PASSWORD_INPUT` ("loginPasswordInput"), `LOGIN_BUTTON` ("loginButton"), `GOOGLE_BUTTON` ("googleSignInButton"), `ANONYMOUS_BUTTON` ("anonymousSignInButton"), `ERROR_MESSAGE` ("loginError", on the snackbar), `CREATE_ACC_BUTTON` ("createAccountButton").

## ViewModel

`LoginViewModel(dataRepository: DataRepository)` in `LoginViewModel.kt`. It reads `dataRepository.authRepository` (an `AuthRepository`) and uses nothing else from the `DataRepository`.

`LoginUIState`:

| Field | Default | Meaning |
|---|---|---|
| `email` | `""` | Text of the email field. |
| `password` | `""` | Text of the password field. |
| `isPasswordVisible` | `false` | Whether the password is shown in plain text. |
| `isLoading` | `false` | An authentication call is running. |
| `errorMsg` | `null` | Message to show in the snackbar. |
| `isSignedIn` | `false` | Set to true after a successful sign-in; the screen then navigates away. It is never set back to false. |

State is exposed as `uiState: StateFlow<LoginUIState>`, backed by a `MutableStateFlow`.

Public functions:

- `updateEmail(email)`, `updatePassword(password)`: store the text and set `errorMsg` to null.
- `togglePasswordVisibility()`: flips `isPasswordVisible`.
- `signIn()`: goes through the private `authenticateWithEmail`, which returns if `isLoading`, sets the "Enter your email address and password" error if either field is blank, and otherwise calls `authRepository.signInWithEmailAndPassword(email.trim(), password)` through `authenticate`.
- `signInWithGoogle(context, credentialManager)`: requests the Google credential from Credential Manager and passes it to `authRepository.signInWithGoogle`, through `authenticate`.
- `anonymousAuth()`: returns if `isLoading`, else calls `authRepository.signInAnonymous()` through `authenticate`.
- `clearError()`: sets `errorMsg` to null.

Private helpers:

- `authenticate(operation)`: returns if `isLoading`; sets `isLoading = true, errorMsg = null`; launches in `viewModelScope`; on a successful `Result` sets `isLoading = false, isSignedIn = true`, on a failed one sets `isLoading = false` and `errorMsg` from `errorMessage()`.
- `runRepositoryCall(operation)`: runs the operation and turns exceptions into a failed `Result`. `CancellationException` is rethrown. The three Credential Manager exceptions are replaced by an `IllegalStateException` whose message is one of the constants `SIGN_IN_CANCELLED`, `NO_CREDENTIALS_AVAILABLE`, `FAILED_TO_GET_CREDENTIALS`.
- `Throwable.errorMessage()`: returns the message if it is one of those three constants, else "Unable to sign in. Check your details and try again."

## Model

- `AuthRepository.signInWithEmailAndPassword(email, password)`, `signInWithGoogle(credential)` and `signInAnonymous()`, each returning `Result<FirebaseUser>`.
- In `AuthRepositoryFirebase`, each of the three makes sure that a `User` document exists in the Firestore collection `users` for the signed-in uid, and signs the user out again if that check fails.

The details are in [[Authentication model]].

## Navigation

- Route: `AppScreens.Login.name`, no arguments, registered in `authGraph` (`AuthNavGraph.kt`) with `viewModel { LoginViewModel(dataRepository) }` and the `CredentialManager` passed down from `FestivAR`.
- The destination reads `UNEXPECTED_SIGN_OUT_KEY` from its back stack entry's `savedStateHandle` (set by the [[Signed-in gate]]) and passes `unexpectedSignOut = savedState.get<Boolean>(UNEXPECTED_SIGN_OUT_KEY) == true`. `onUnexpectedSignOutShown` sets the key back to `false`. The saved state survives a rotation, and the cleared flag keeps the message from coming back.
- Callbacks come from `LoginNavigator(navController)`:
  - `onSignUpClick`: `navigate(AppScreens.SignUp.name)`;
  - `onForgotPasswordClick`: `navigate(AppScreens.ForgotPassword.name)`;
  - `onSignedIn`: `navigate(AppScreens.EventsOverview.name)` with `popUpTo(navController.graph.id) { inclusive = true }`, so back does not return to the login.

## Files

- `app/src/main/java/com/android/festivar/ui/authentication/login/LoginScreen.kt`
- `app/src/main/java/com/android/festivar/ui/authentication/login/LoginViewModel.kt`
- `app/src/main/java/com/android/festivar/navigation/authentication/LoginNavigator.kt`
- `app/src/main/java/com/android/festivar/navigation/authentication/AuthNavGraph.kt`
- `app/src/main/res/values/strings_login.xml` and `values-fr/strings_login.xml`, including `login_unexpected_sign_out` (and `strings_signup.xml` for the field labels, the show/hide password descriptions, "Create an account", "Sign in" and "OK"; `strings.xml` for the app name, "Cancel" and "Continue anyway")

## Related

- [[Authentication]]
- [[Sign up]]
- [[Forgot password]]
- [[Signed-in gate]]
- [[Authentication model]]
- [[Form back handling]] (`SavingBackHandler`)
- [[Events]] (destination after sign-in)
- [[Profile and users]] (sign-out, upgrade of an anonymous account)
- [[Navigation and app shell]]
- [[Shared components]]
