---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
tags: [festivar, authentication]
area: Authentication
---
# Authentication model

The data layer of authentication is one interface, `AuthRepository`, and one implementation, `AuthRepositoryFirebase`, built on Firebase Authentication. It also keeps the Firestore `User` profile in step with the Firebase account: every sign-in makes sure the profile exists. The package is `com.android.festivar.model.authentication`.

## Data classes

The package defines no data class of its own.

- The signed-in account is Firebase's `FirebaseUser` (`uid`, `email`, `isAnonymous`). It is exposed directly by the interface, so ViewModels and navigation code that use it import `com.google.firebase.auth.FirebaseUser`.
- The profile is `User` from `model/user` (owned by [[Profile and users]]): `uid`, `name = ""`, `surname = ""`, `email = ""`, `joinedEvents = emptyList()`, `tasksAssigned = emptyList()`, `profilePictureUrl = null`. Authentication creates it with only `uid` and `email` set, then calls `withNamesFromEmail()`.

`User.withNamesFromEmail()` (`model/user/NameFromEmail.kt`) fills `name` and `surname` from the email when they are blank or equal to `UNKNOWN_NAME` ("Unknown"), and keeps values that are already set. `nameAndSurnameFromEmail` takes the part before `@`, drops anything after a `+`, splits on `.` and `_`, keeps letters, hyphens and apostrophes, and writes each word (and each hyphen-separated part of it) in lower case with a capital first letter; a word without any letter is dropped. The first word is the name and the rest, joined by spaces, is the surname; a missing one becomes "Unknown". For example `jean.dupont@epfl.ch` gives name "Jean" and surname "Dupont". An anonymous account has no email, so its profile gets "Unknown" for both.

## Repository interfaces

`AuthRepository` (`AuthRepository.kt`). Every suspend function returns a `Result` instead of throwing; only `CancellationException` is rethrown by the Firebase implementation.

| Member | Contract |
|---|---|
| `val currentUser: FirebaseUser?` | The signed-in user, or null. The interface gives a default getter that returns null. |
| `val currentUserFlow: Flow<FirebaseUser?>` | Emits the signed-in user now and at each sign-in or sign-out; null when nobody is signed in. |
| `suspend fun signInWithGoogle(credential: Credential): Result<FirebaseUser>` | Signs in with Google, or upgrades the current anonymous account. A profile created or upgraded this way gets a name and a surname generated from the email. |
| `suspend fun signOut(): Result<Unit>` | Signs out of the app. |
| `suspend fun signInWithEmailAndPassword(email, password): Result<FirebaseUser>` | Signs in with an email and a password. |
| `suspend fun signUpWithEmailAndPassword(email, password): Result<FirebaseUser>` | Creates an account, or upgrades the current anonymous account. The profile gets a name and a surname generated from the email. |
| `suspend fun forgotPassword(email): Result<Unit>` | Sends a password reset email. |
| `suspend fun signInAnonymous(): Result<FirebaseUser>` | Signs in anonymously. |

Callers:

- [[Log in]]: `signInWithEmailAndPassword`, `signInWithGoogle`, `signInAnonymous`.
- [[Sign up]]: `signUpWithEmailAndPassword`.
- [[Forgot password]]: `forgotPassword`.
- [[Signed-in gate]]: `currentUser`, `currentUserFlow`.
- `FestivAR` in `MainActivity.kt`: `currentUser`, to choose the start destination.
- `ProfileViewModel` ([[Profile and users]]): `signOut`, `currentUser`, and `signUpWithEmailAndPassword` / `signInWithGoogle` to upgrade an anonymous account.
- `EventNavGraph.kt` ([[Events]]): `currentUser?.isAnonymous`, passed as `isAnonymous` to the events overview and create-event ViewModels (an anonymous account cannot create an event).

## Implementations

### `AuthRepositoryFirebase`

Constructor, all with defaults:

- `googleSignInHelper: GoogleSignInHelper = GoogleSignInHelper()`
- `firebaseAuth: FirebaseAuth = Firebase.auth`
- `usersRepository: UsersRepository = UsersRepositoryProvider.repository`

It writes nothing to Firestore itself. Profiles go through `UsersRepository` (`getUser`, `addUser`, `editUser`), whose Firebase implementation stores them in the collection `users` (`USER_COLLECTION_PATH`), one document per uid.

**`currentUser`**: `firebaseAuth.currentUser`.

**`currentUserFlow`**: a `callbackFlow` that registers a `FirebaseAuth.AuthStateListener` and sends `it.currentUser` with `trySend`. Firebase calls the listener once on registration, so the first emission is the current state. The flow is cold: each collector registers its own listener, and `awaitClose` removes it when the collector is cancelled.

**`signInWithEmailAndPassword(email, password)`**

1. `firebaseAuth.signInWithEmailAndPassword(email, password).await()`; a null user throws `IllegalStateException("Firebase sign-in returned no user")`.
2. `ensureUserExistsOrSignOut(user)`.
3. Returns `Result.success(user)`; any exception is logged and returned as `Result.failure`.

**`signInAnonymous()`**

1. `firebaseAuth.signInAnonymously().await()`; a null user throws `IllegalStateException("Anonymous sign-in returned no user")`.
2. `ensureUserExistsOrSignOut(user)`: the anonymous account gets a `User` document too.
3. Success or failure as above.

**`signInWithGoogle(credential)`**

1. `googleSignInHelper.getFirebaseCredential(credential)` turns the Credential Manager credential into a Firebase `AuthCredential`.
2. The current user is read with `runCatching { firebaseAuth.currentUser }.getOrNull()`. If it exists and is anonymous (`isLink`), `currentUser.linkWithCredential(firebaseCredential)` upgrades it and the uid is kept. Otherwise `firebaseAuth.signInWithCredential(firebaseCredential)` signs in. A null user throws `IllegalStateException` ("Google account linking returned no user" / "Firebase sign-in returned no user").
3. `ensureUserExistsOrSignOut(user)`.
4. Only when linking: the existing `User` is read and saved again with `email = user.email.orEmpty()` and `withNamesFromEmail()`, through `usersRepository.editUser`.
5. Success or failure as above.

**`signUpWithEmailAndPassword(email, password)`**

1. The current user is read with `runCatching { firebaseAuth.currentUser }.getOrNull()`. If it exists and is anonymous (`isAnonymousLink`), `EmailAuthProvider.getCredential(email, password)` is linked with `currentUser.linkWithCredential`, which keeps the uid. Otherwise `firebaseAuth.createUserWithEmailAndPassword(email, password)` creates the account. A null user throws `IllegalStateException` ("Email account linking returned no user" / "Firebase sign-in returned no user").
2. Profile:
   - linking: `ensureUserExistsOrSignOut(user)`, then `editUser` with the new email and `withNamesFromEmail()`;
   - new account: `usersRepository.addUser(User(uid = user.uid, email = user.email.orEmpty()).withNamesFromEmail())`.
3. If the profile step throws anything but a `CancellationException` (which is rethrown at once, without the cleanup): for a new account, the Firebase Auth account is deleted with `user.delete().await()`, so no account is left without a profile; for a linked account nothing is undone (the credential stays linked). The exception is then rethrown and ends as `Result.failure`.
4. On success, `Result.success(user)`. Firebase leaves the new user signed in.

**`forgotPassword(email)`**

- `firebaseAuth.sendPasswordResetEmail(email).await()`, then `Result.success(Unit)`.
- `FirebaseAuthInvalidUserException` (unknown or invalid account) is logged as a warning and also returned as `Result.success(Unit)`.
- Any other exception: `Result.failure`.
- Log messages use `maskEmail(email)`.

**`signOut()`**: `firebaseAuth.signOut()`, wrapped in a `Result`. It does not touch the `User` document: the profile of an anonymous account is not deleted on sign-out.

**Private helpers**

- `ensureUserExists(firebaseUser)`: calls `usersRepository.getUser(uid)`. On `NoSuchElementException` it calls `addUser(User(uid, email.orEmpty()).withNamesFromEmail())`. Other exceptions are rethrown.
- `ensureUserExistsOrSignOut(firebaseUser)`: calls `ensureUserExists`; if it throws anything but a `CancellationException`, it calls `firebaseAuth.signOut()` and rethrows. The aim is that no `FirebaseUser` stays signed in without a matching `User`.

Log tag: `"AuthRepositoryFirebase"`.

### `GoogleSignInHelper`

`getFirebaseCredential(credential: Credential): AuthCredential` (`GoogleSignInHelper.kt`).

- Requires a `CustomCredential` of type `GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL`; otherwise it throws `IllegalArgumentException("Credential is not a Google ID token credential")`, which `signInWithGoogle` returns as a failure.
- Reads the ID token from `credential.data`, trying in order the key `com.google.android.libraries.identity.googleid.BUNDLE_KEY_ID_TOKEN`, the key `id_token`, then `GoogleIdTokenCredential.createFrom(credential.data).idToken`.
- Returns `GoogleAuthProvider.getCredential(idToken, null)`.

### `maskEmail`

`maskEmail(email: String): String` (`EmailUtils.kt`) keeps the first two characters of the local part and replaces the rest with `*`, for example `skibidi@toilet.com` becomes `sk*****@toilet.com`. A local part of one or two characters is left as it is, and a string that does not contain exactly one `@` is returned unchanged. It is used only for log messages.

### Local and fake implementations

The production code has no in-memory or fake `AuthRepository`. `DataRepositoryLocal` has no default for `authRepository`: the caller must pass one.

## Providers / dependency injection

- There is no `AuthRepositoryProvider`. The repository is reached through `DataRepository.authRepository`; see [[Data repository]].
- `DataRepositoryProvider` (`model/datarepository/DataRepositoryProvider.kt`) is an object with a settable `repository` (a lazily built `DataRepositoryFirebase()` unless one was assigned) and `reset()`. Nothing else in `app/src/main` refers to it: `FestivAR` builds its own `DataRepositoryFirebase`.
- `DataRepositoryFirebase` builds it by default with `AuthRepositoryFirebase()`.
- `FestivAR` (`MainActivity.kt`) creates one `DataRepositoryFirebase` with `remember` and passes it to every navigation graph. `authGraph` creates the three ViewModels with `viewModel { LoginViewModel(dataRepository) }`, `viewModel { SignUpViewModel(dataRepository) }` and `viewModel { ForgotPasswordViewModel(dataRepository) }`.
- `AuthRepositoryFirebase` takes its `UsersRepository` from `UsersRepositoryProvider.repository`, not from the `DataRepository` that holds it. `DataRepositoryFirebase.usersRepository` has the same default, so the two are the same object unless a caller passes a different `usersRepository` to `DataRepositoryFirebase` without also passing an `AuthRepositoryFirebase` built with it.
- The `CredentialManager` used for Google sign-in is created in `FestivAR` with `CredentialManager.create(context)` and passed to `authGraph`, then to `LoginScreen`.
- The Google web client id is the string resource `default_web_client_id`; it is not defined in the `res/values` files of the repository.

## Files

- `app/src/main/java/com/android/festivar/model/authentication/AuthRepository.kt`
- `app/src/main/java/com/android/festivar/model/authentication/AuthRepositoryFirebase.kt`
- `app/src/main/java/com/android/festivar/model/authentication/GoogleSignInHelper.kt`
- `app/src/main/java/com/android/festivar/model/authentication/EmailUtils.kt`

## Related

- [[Authentication]]
- [[Log in]]
- [[Sign up]]
- [[Forgot password]]
- [[Signed-in gate]]
- [[Profile and users]] (`User`, `UsersRepository`, `withNamesFromEmail`, sign-out, account upgrade)
- [[Data repository]]
