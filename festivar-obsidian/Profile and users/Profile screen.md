---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
tags: [festivar, profile-and-users]
area: Profile and users
---
# Profile screen

The signed-in user sees their avatar and email, edits their name and surname, changes their profile picture, opens the settings and signs out. Every signed-in user can do this, and only for their own profile. A guest (anonymous Firebase account) additionally gets a button to upgrade the account to an email/password or Google account, and a warning before signing out.

## Behaviour

**Reaching the screen.** The route is `AppScreens.Profile`. It is the start route of the `NavigationTab.PROFILE` tab of the bottom bar. The route is wrapped in `RequireSignedIn`: if nobody is signed in, nothing is drawn and the app opens the login screen with the back stack cleared. The route keeps a `signOutTapped` flag (`remember { mutableStateOf(false) }`, outside the gate so it outlives the screen) and passes `signOutIsExpected = { signOutTapped.value }`. The screen sets it through `onSignOutStarted` just before its own sign-out starts. A sign-out from the Sign out button therefore reaches the login without the unexpected sign-out message, and any other sign-out while the profile is open (an account disabled, a session that expires) shows it, as on the other screens. If a sign-out fails after the tap, the flag stays true until the user leaves the profile.

**Loading.** When the ViewModel is created it loads the stored `User` with `UsersRepository.getUser(uId)`. While `isLoading` is true, the body shows only a centred `CircularProgressIndicator`; the top bar stays visible.

**Load failure.** If the load throws, the snackbar shows "Unable to load your profile." (`profile_load_failed`) and, because `user` is still `null`, the body shows only the shared `RetryButton` ("Retry", `action_retry`, tag `RetryButtonTestTags.BUTTON`) and the "Sign out" button. "Retry" calls `getUserInformation()` again.

**Loaded.** From top to bottom: the avatar with a small pencil button on its bottom-right corner, the email (read-only), the "Surname" field, the "Name" field, then at the bottom the "Upgrade to a full account" button (guests only), "Save changes" and "Sign out".

**Where the name, surname and initials come from.** They come from the stored `User` document read through `UsersRepository` (`dataRepository.usersRepository.getUser(uId)`), where `uId` is `firebaseUser.uid` given by `RequireSignedIn`. `FirebaseUser.displayName` is never read. The fields are prefilled with `user.name` and `user.surname`. The avatar is the shared `Avatar(user = user)` composable, which is given the saved `ProfileUIState.user`, not the text being typed, so the initials change only after a successful save. `Avatar` shows the picture at `user.profilePictureUrl` if it is not blank; otherwise the initials computed by `initials(user)` in `ui/components/people/Avatar.kt`: the first letter of the name and of the surname, or the first two letters of the one that exists, upper-cased, counting letters only; if neither has a letter it shows a person icon. If the picture fails to load, the same fallback is shown. The stored name and surname are first generated from the email when the `User` document is created (see `withNamesFromEmail` in [[Users model]]); a guest has no email, so both start as "Unknown".

**Editing the name and surname.** Typing updates `name` / `surname` in the state. Typing is ignored while loading, while signing out and after sign-out. A field is invalid when it contains any character other than a letter, a space, `-`, `'` or `’`, or when it contains no letter at all (so an empty field is invalid). An invalid field is drawn in error state with the message "Use at least one letter, and only letters, spaces, hyphens and apostrophes." (`profile_invalid_name_chars`) under it. There is no length limit.

**Saving.** "Save changes" is enabled only when `canSave` is true: a user is loaded, no save is running, both fields are non-blank and valid, the trimmed name or the trimmed surname differs from the saved user, and the user is not signing out or signed out. Pressing it stores the trimmed values with `UsersRepository.editUser`, keeping every other field of the user. While saving (a name save or a picture save), the button shows a small spinner and everything else is disabled too: the Surname and Name fields, the pencil, the upgrade button (guests), Sign out and the settings gear. Back, from the arrow and from the system, does nothing until the save ends (see [[Form back handling]]). On success the saved `user` in the state is replaced, so the button disables again and the avatar initials update. On failure the snackbar shows "Unable to update your profile." (`profile_save_failed`); the typed text is kept and everything is enabled again.

**Changing the profile picture.** The pencil button (content description "Edit profile picture") opens the system content picker (`ActivityResultContracts.GetContent`) with the MIME type `image/*`. If the user picks nothing, nothing happens. Otherwise:
1. The content is copied to a temporary file `profile-picture-*.<ext>` in the app cache directory. The extension is derived from the content MIME type, `jpg` if unknown.
2. If the file is larger than 10 MB (`MAX_PROFILE_PICTURE_SIZE_BYTES` = 10 × 1024 × 1024 bytes), the temporary file is deleted and the snackbar shows "Profile pictures must be 10 MB or smaller." (`profile_picture_too_large`).
3. Otherwise the file is uploaded with `ImageStorage.upload(storedImage, "pfp")`, the user is saved with the new `profilePictureUrl`, and then the previous picture, if any and if different, is deleted from storage.
4. If the upload or the user save fails, the just-uploaded picture is deleted again (best effort) and the snackbar shows "Unable to update your profile picture." (`profile_picture_save_failed`). The same message is shown when the content cannot be read.
5. If only the deletion of the old picture fails, the new picture is kept and shown, but the same "Unable to update your profile picture." message is shown.
6. The temporary file is deleted at the end in every case.

The "Save changes" spinner is shown during this operation too, because both use `isSaving`. A picture change saves only the picture: it copies the saved user, so a name being typed is not saved with it.

**Signing out.** For a normal account, "Sign out" calls `onSignOutStarted()` and then `signOut()`. The button shows a spinner and is disabled while signing out. On success `signedOut` becomes true and the screen calls `onSignedOut`, which opens the login screen and clears the whole back stack. On failure the snackbar shows "Unable to sign out." (`profile_sign_out_failed`) and the button is enabled again.

**Guest: sign-out warning.** For an anonymous account, "Sign out" first opens a `FestivarConfirmDialog` titled "Warning" with the message "This account will not be recoverable if you sign out.", a destructive "Continue anyway" button and a "Cancel" button. "Continue anyway" closes the dialog, calls `onSignOutStarted()` and signs out; "Cancel" or dismissing only closes it.

**Guest: upgrading the account.** The "Upgrade to a full account" button (`profile_anon_upgrade`) is shown only when `isUserAnonymous` is true. It opens a modal bottom sheet (fully expanded, `skipPartiallyExpanded = true`) containing the email/password form shared with the login screen (`EmailLoginForm`, with the button text "Upgrade"), an "or" separator and a "Continue with Google" button.
- **Email:** "Upgrade" calls `upgradeWithEmail()`, which returns at once if `isLoading` is true or the user is not anonymous. If the email or the password is blank, the snackbar shows "Unable to upgrade your profile." (`profile_anon_upgrade_failed`) and nothing is sent. No other validation is done in this ViewModel. Otherwise it calls `AuthRepository.signUpWithEmailAndPassword(email.trim(), password)`, which links the credential to the anonymous account.
- **Google:** the button asks Credential Manager for a Google credential (`GetSignInWithGoogleOption` built with `R.string.default_web_client_id`) and passes it to `AuthRepository.signInWithGoogle(credential)`, which links it to the anonymous account. Any exception while getting the credential shows "Unable to upgrade your profile.".
- While an upgrade runs, `isLoading` is true: the form and the Google button are disabled, and the profile body behind the sheet shows the loading spinner.
- On success the state is updated with the new anonymous flag; if the account is no longer anonymous the sheet closes and the upgrade button disappears. The profile is then loaded again, so the screen shows the email and the name and surname that the authentication repository generated from the email (they replace "Unknown"; a name the guest had already typed and saved is kept).
- On failure the snackbar shows "Unable to upgrade your profile." and the sheet stays open.
- Dismissing the sheet clears the typed email and password. Typing in either field clears the current error.

**Errors.** Every error is a string resource id in `ProfileUIState.errorMsg`. The screen shows it once in a snackbar (`NoticeSnackbar`, given an empty `actionLabel` and an `onAction` that does nothing) and then calls `clearErrorMsg()`. The snackbar host is drawn at the bottom of the screen when no dialog is open, and inside the bottom sheet when the upgrade sheet is open. It is not drawn while the sign-out warning dialog is open.

**Top bar.** The back arrow calls `onBack` (pops the back stack), except while a save runs. The gear icon (content description `title_activity_settings`, "Settings") calls `onSettingsClick`, which starts `SettingsActivity` (see [[Settings]]); it is disabled while a save runs. The back arrow has the content description "Back" (`profile_back`).

**Offline.** The profile code has no offline handling of its own: a failed read or write ends in the error messages above.

## Screen

File `app/src/main/java/com/android/festivar/ui/profile/ProfileScreen.kt`.

- `ProfileScreen(profileViewModel, onBack, onSignedOut, onSignOutStarted, onSettingsClick, credentialManager, launchPhotoPicker)`: the stateful entry point. `onSignOutStarted` is called just before the user's own sign-out starts (the Sign out button, or "Continue anyway" for a guest), so the route knows that this sign-out is expected. `credentialManager` and `launchPhotoPicker` are optional replacements for the real Credential Manager and the real picker launcher. It collects `uiState`, and holds locally: a `SnackbarHostState`, the picker launcher, the `SheetState` of the bottom sheet and the remembered `CredentialManager`. Whether a dialog is visible is not local state; it is `ProfileUIState.activeDialog`.
  - `FormBackHandling(isSaving = { uiState.value.isSaving }, onBack = onBack)` wraps the screen without a discard dialog: the back arrow calls its `requestBack`.
  - `Scaffold` with a `TopAppBar`: title "Profile" (`profile_title`), back arrow as navigation icon, settings gear as action.
  - Body: `ProfileScreenContent`.
  - Over the scaffold, depending on `activeDialog`: `UpgradeBottomSheet`, the `FestivarConfirmDialog` sign-out warning, or (when `null`) `ProfileErrorSnackbar`.
  - `LaunchedEffect(errorMsg)` shows the snackbar; `LaunchedEffect(signedOut)` calls `onSignedOut`.
- `ProfileScreenContent(uiState, onSurnameChange, onNameChange, onSaveClick, onEditProfilePictureClick, onSignOutClick, onRetryClick, onUpgradeClick, modifier)`: stateless body. Three branches: loading spinner; retry + sign-out when `user == null`; otherwise a scrollable column (avatar 96 dp with the 28 dp pencil `IconButton`, email, Surname field, Name field, each with its `FestivarFieldError` and disabled while `isSaving`), followed by the fixed bottom buttons (upgrade for guests, save, sign out; each 48 dp high and full width).
- `ProfileErrorSnackbar(snackbarHostState, modifier)`: a `SnackbarHost` that renders `NoticeSnackbar`.
- `SignOutButton` (private): red outlined button with a spinner while signing out.
- `ProfileScreenTestTags`: test tags of the screen (`TITLE`, `BACK`, `SETTINGS`, `LOADING`, `AVATAR`, `EDIT_PROFILE_PICTURE_BUTTON`, `SURNAME_FIELD`, `NAME_FIELD`, `EMAIL`, `SAVE_BUTTON`, `UPGRADE_BUTTON`, `UPGRADE_SHEET`, `SIGN_OUT_BUTTON`, `ERROR_MESSAGE`, `SURNAME_ERROR`, `NAME_ERROR`).

File `app/src/main/java/com/android/festivar/ui/profile/ProfileAccountUpgrader.kt`.

- `UpgradeBottomSheet(onUpgradeCancel, sheetState, uiState, onEmailChange, onPasswordChange, onLoginClick, onTogglePasswordVisibility, onGoogleUpgrade, snackbarHostState)`: the `ModalBottomSheet`, with its own `ProfileErrorSnackbar` at the bottom.
- `UpgradeBottomSheetContent(uiState, onEmailChange, onPasswordChange, onLoginClick, onTogglePasswordVisibility, onGoogleUpgrade)`: scrollable column with `EmailLoginForm`, `OrSeparator` and `SignInButton(showGoogle = true)`. The sheet has the tag `ProfileScreenTestTags.UPGRADE_SHEET`; the fields and buttons inside it carry `LoginScreenTestTags` (`EMAIL_INPUT`, `PASSWORD_INPUT`, `LOGIN_BUTTON`, `GOOGLE_BUTTON`). The email and password fields are limited to `CREDENTIAL_MAX_LENGTH` (320) characters by `EmailLoginForm`, and the keyboard "Done" action of the password field also calls `onLoginClick`.

Shared components used: `Avatar` (`ui/components/people`), `FestivarTextField` and `FestivarFieldError` (`ui/components/forms`), `FestivarConfirmDialog` (`ui/components/dialogs`), `NoticeSnackbar` (`ui/components/states`), `OrSeparator` (`ui/components/layout`). `EmailLoginForm` and `SignInButton` come from `ui/authentication/login`.

The upgrade button in `ProfileScreenContent` has a branch that shows a spinner when `isLoading` is true, but the function returns earlier when `isLoading` is true, so that branch is never drawn.

## ViewModel

`ProfileViewModel(dataRepository: DataRepository, uId: String, ioDispatcher: CoroutineDispatcher = IO)` in `ui/profile/ProfileViewModel.kt`. From `dataRepository` it uses `usersRepository` (`UsersRepository`), `authRepository` (`AuthRepository`) and `imageStorage` (`ImageStorage`). It exposes `uiState: StateFlow<ProfileUIState>` and runs everything in `viewModelScope`. `CancellationException` is rethrown by every `try` block except one: the clean-up `catch (cleanupError: Exception)` around the deletion of the just-uploaded picture in `saveProfilePicture` catches and logs every exception. `signOut()` has no `try` block; it only folds the returned `Result`.

`ProfileUIState`:

| Field | Meaning |
|---|---|
| `user: User?` | The saved user, as last loaded or saved. `null` before the first successful load. |
| `name`, `surname` | The text currently in the fields, possibly unsaved. |
| `errorMsg: Int?` | String resource of the last failure, or `null`. |
| `isLoading` | The user is being loaded, or an account upgrade is running. |
| `isSaving` | A name/surname save or a picture save is running. |
| `isSigningOut` | A sign-out is running. |
| `signedOut` | The sign-out succeeded. |
| `isUserAnonymous` | `authRepository.currentUser?.isAnonymous == true` at the last load or upgrade. |
| `email`, `password`, `isPasswordVisible` | Fields of the upgrade sheet. |
| `activeDialog: ProfileDialog?` | `UPGRADE_SHEET`, `SIGN_OUT_WARNING` or `null`. |
| `nameInvalid`, `surnameInvalid` (computed) | The field fails `isValidNameInput`. |
| `canSave` (computed) | See "Saving" above. |

Public functions:

- `getUserInformation()`: called in `init`, by "Retry" and after an upgrade. Returns if already loading. Sets `isLoading`, calls `getUser(uId)`, then fills `user`, `name`, `surname`, `isUserAnonymous`, and closes any dialog if the account is not anonymous. On failure: `errorMsg = profile_load_failed`.
- `updateName(name)`, `updateSurname(surname)`: set the typed text unless loading, signing out or signed out.
- `saveChanges()`: returns unless `canSave` and not loading. Builds `original.copy(name = name.trim(), surname = surname.trim())` before launching, sets `isSaving`, calls `editUser(uId, newUser)`. Success: `user = newUser`. Failure: `profile_save_failed`.
- `updateProfilePicture(storedImage: StoredImage)`: checks the size, then saves the picture. It does not delete the file. It has no caller in production code; the screen calls the overload below.
- `updateProfilePicture(uri, contentResolver, cacheDir)`: copies the content to a temporary file on `ioDispatcher`, checks the size, saves the picture, and deletes the temporary file in `finally` under `NonCancellable`. Both overloads return immediately unless a user is loaded and nothing is loading, saving or signing out.
- `signOut()`: returns if signing out or signed out; calls `authRepository.signOut()` and folds the `Result` into `signedOut = true` or `profile_sign_out_failed`.
- `updateEmail`, `updatePassword`: set the field and clear `errorMsg`. `togglePasswordVisibility()` flips `isPasswordVisible`.
- `showUpgradeSheet()`, `showSignOutWarning()`: set `activeDialog`, only for an anonymous user. `hideUpgradeSheet()` closes the sheet and clears `email` and `password`. `hideSignOutWarning()` closes the warning.
- `upgradeWithEmail()`: described above.
- `startGoogleUpgrade(): Boolean`: sets `isLoading`, clears `errorMsg` and returns true; returns false without changing the state if already loading or not anonymous.
- `upgradeWithGoogle(context, credentialManager)`: gets the Google credential, then calls `upgradeWithGoogle(credential)`. `upgradeWithGoogle(credential: Credential)` runs `authRepository.signInWithGoogle(credential)`; if the user is not anonymous it only resets `isLoading`. If the coroutine is cancelled while getting the credential, `isLoading` is reset and the `CancellationException` is rethrown.
- `handleGoogleUpgradeError(e: Exception? = null)`: logs `e` if it is not `null`, resets `isLoading`, sets `profile_anon_upgrade_failed`.
- `startGoogleUpgrade`, `upgradeWithGoogle(credential)` and `handleGoogleUpgradeError` are public but are called only from inside the ViewModel in production code.
- `clearErrorMsg()`.

The private `upgradeAccount(method, operation)` runs the operation, reads the anonymous flag from the returned `FirebaseUser` (or from `authRepository.currentUser`), updates the state and calls `getUserInformation()`. After a successful upgrade the `email` and `password` typed in the sheet stay in the state; they are cleared only by `hideUpgradeSheet()`.

`isProfilePictureTooLarge(sizeBytes)` is an internal top-level function of the same file. It is also called by `ui/event/EventImageHandler.kt`, so the event image uses the same 10 MB limit. The enum `ProfileDialog` (`UPGRADE_SHEET`, `SIGN_OUT_WARNING`) is declared in the same file.

## Model

- `User` (`uid`, `name`, `surname`, `email`, `joinedEvents`, `tasksAssigned`, `profilePictureUrl`): see [[Users model]].
- `UsersRepository.getUser(uId)` and `UsersRepository.editUser(uId, newValue)`: Firestore document `users/{uid}`. `getUser` throws `NoSuchElementException` when the document does not exist.
- `ImageStorage.upload(storedImage, "pfp")` returns the download URL; the Firebase implementation stores the file in Firebase Storage at `image/pfp/<uuid>.<extension>` (`.png` if the file has no extension). `ImageStorage.delete(imageUrl)` removes it; deleting a file that does not exist is not an error. Both throw `IOException` on failure.
- `AuthRepository.signOut()`, `signUpWithEmailAndPassword(email, password)`, `signInWithGoogle(credential)`, `currentUser`: see [[Authentication]]. When the current user is anonymous, the Firebase implementation links the credential to the existing account and rewrites the `User` document with the new email and `withNamesFromEmail()`.

## Navigation

- Destination: `AppScreens.Profile.name`, no arguments, declared in `NavGraphBuilder.profileGraph(navController, dataRepository)` (`navigation/profile/ProfileNavGraph.kt`), which `MainActivity` adds to the nav host. The ViewModel is created with `viewModel { ProfileViewModel(dataRepository, uId = firebaseUser.uid) }`.
- Reached from the bottom bar (`NavigationTab.PROFILE` in `BottomBarNavigator`).
- `ProfileNavigator(navController, startActivity)` (`navigation/profile/ProfileNavigator.kt`):
  - `onBack`: `navController.popBackStack()`.
  - `onSignedOut`: navigates to `AppScreens.Login` with `popUpTo(navController.graph.id) { inclusive = true }`, which destroys the profile screen and its ViewModel.
  - `onSettingsClick`: starts `SettingsActivity` with an `Intent`.

## Files

- `app/src/main/java/com/android/festivar/ui/profile/ProfileScreen.kt`
- `app/src/main/java/com/android/festivar/ui/profile/ProfileViewModel.kt`
- `app/src/main/java/com/android/festivar/ui/profile/ProfileAccountUpgrader.kt`
- `app/src/main/java/com/android/festivar/navigation/profile/ProfileNavGraph.kt`
- `app/src/main/java/com/android/festivar/navigation/profile/ProfileNavigator.kt`
- `app/src/main/res/values/strings_profile.xml`
- `app/src/main/res/values-fr/strings_profile.xml`

## Related

- [[Users model]]
- [[Settings]]
- [[Profile and users]]
- [[Authentication]]
- [[Shared components]]
- [[Navigation and app shell]]
- [[Data repository]]
