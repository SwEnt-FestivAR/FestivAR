---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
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

Collecting starts when the route is drawn and is cancelled when it leaves the composition, since `currentUserFlow` is a cold flow.

## Screen

File `app/src/main/java/com/android/festivar/navigation/RequireSignedIn.kt`.

```kotlin
@Composable
fun RequireSignedIn(
    navController: NavHostController,
    dataRepository: DataRepository,
    content: @Composable (firebaseUser: FirebaseUser) -> Unit,
)
```

- `navController`: used only to open the login.
- `dataRepository`: gives `authRepository`.
- `content`: the route.

State held in the composable: the collected user (`remember(authRepository) { authRepository.currentUserFlow }.collectAsState(initial = authRepository.currentUser)`). The value is read once per composition into a local `firebaseUser`, which is what allows the null check to smart-cast.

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
- `navigation/profile/ProfileNavGraph.kt` (1 route), see [[Profile and users]].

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
