---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
tags: [festivar, authentication]
area: Authentication
---
# Signed-in gate

`RequireSignedIn` is the composable that protects every route needing a signed-in user. The user never sees it as a screen: when somebody is signed in it draws the route, and when nobody is it sends the user to [[Log in]]. It makes no difference between roles or between a normal and an anonymous account; it only checks that a Firebase user exists.

## Behaviour

1. A protected route wraps its content in `RequireSignedIn(navController, dataRepository) { firebaseUser -> ... }`.
2. The gate collects `authRepository.currentUserFlow`, with `authRepository.currentUser` as the initial value, so the first composition already knows whether somebody is signed in.
3. If the user is not null, the content is drawn and receives the `FirebaseUser`. The route therefore never handles a null user itself.
4. If the user is null, nothing is drawn and a `LaunchedEffect` navigates to `AppScreens.Login.name` with `popUpTo(navController.graph.id) { inclusive = true }`. The whole back stack is cleared, so the back button cannot return to a screen that needs a user.
5. Because the gate follows the flow, a sign-out that happens while the route is open is noticed: the content leaves the composition (the route and its state are disposed) and the login opens.
6. Right after opening the login, the gate sets `UNEXPECTED_SIGN_OUT_KEY` (`"unexpectedSignOut"`) to `true` in the `savedStateHandle` of the login's back stack entry, so the login explains why the user is there (see [[Log in]]). It does so only when both hold:
   - the route opened with a user (`openedSignedIn`), so the null user is a sign-out and not a route opened with nobody signed in;
   - `signOutIsExpected()` returns false. It is called at that moment, not when the route was drawn, so it gives the value at the time of the sign-out. The profile route makes it return `true` only once its Sign out button started the sign-out; any other sign-out there (an account disabled, a session that expires) still gets the flag.

Since the content is disposed on sign-out, a ViewModel behind the gate never sees another user than the one it was built with. The ViewModels therefore take the uid as a plain `String` and do not check for a blank uid.

Collecting starts when the route is drawn and is cancelled when it leaves the composition, since `currentUserFlow` is a cold flow.

## Screen

File `app/src/main/java/com/android/festivar/navigation/RequireSignedIn.kt`.

```kotlin
@Composable
fun RequireSignedIn(
    navController: NavHostController,
    dataRepository: DataRepository,
    signOutIsExpected: () -> Boolean = { false },
    content: @Composable (firebaseUser: FirebaseUser) -> Unit,
)
```

- `navController`: used only to open the login.
- `dataRepository`: gives `authRepository`.
- `signOutIsExpected`: read when the user becomes null; returns `true` when the sign-out is the user's own action, so the login gets no flag. It is a function and not a `Boolean` because the tap and the sign-out come almost together: a `Boolean` could still hold the value of the last composition. Only the profile route passes one, `{ signOutTapped.value }`.
- `content`: the route.

State held in the composable: the collected user (`remember(authRepository) { authRepository.currentUserFlow }.collectAsState(initial = authRepository.currentUser)`). The value is read once per composition into a local `firebaseUser`, which is what allows the null check to smart-cast. `openedSignedIn` (`remember(authRepository) { authRepository.currentUser != null }`) records once whether a user was signed in when the route opened; it does not follow later changes.

The file also declares `const val UNEXPECTED_SIGN_OUT_KEY = "unexpectedSignOut"`, the key the login reads.

There is no ViewModel.

## Model

- `AuthRepository.currentUser: FirebaseUser?` and `AuthRepository.currentUserFlow: Flow<FirebaseUser?>`.
- In `AuthRepositoryFirebase`, the flow is a `callbackFlow` over a `FirebaseAuth.AuthStateListener`; see [[Authentication model]].

## Navigation

The gate is used in these navigation graphs:

- `navigation/event/EventNavGraph.kt` (6 routes), see [[Events]];
- `navigation/task/TaskNavGraph.kt` (5 routes), see [[Tasks]];
- `navigation/announcement/AnnouncementNavGraph.kt` (4 routes), see [[Announcements]];
- `navigation/chat/ChatNavGraph.kt` (3 routes), see [[Chat]];
- `navigation/profile/ProfileNavGraph.kt` (1 route, with `signOutIsExpected = { signOutTapped.value }`, true once Sign out was tapped), see [[Profile and users]].

The three routes of `authGraph` (login, sign-up, forgot password) are not wrapped.

Two other places decide between the login and the app, without the gate:

- the start destination in `FestivAR` (`MainActivity.kt`): `AppScreens.EventsOverview` if `authRepository.currentUser != null`, else `AppScreens.Login`;
- `ProfileNavigator.onSignedOut`, which navigates to `AppScreens.Login` with the back stack cleared after a successful sign-out.

## Files

- `app/src/main/java/com/android/festivar/navigation/RequireSignedIn.kt`

## Related

- [[Authentication]]
- [[Log in]]
- [[Authentication model]]
- [[Navigation and app shell]]
- [[Data repository]]
