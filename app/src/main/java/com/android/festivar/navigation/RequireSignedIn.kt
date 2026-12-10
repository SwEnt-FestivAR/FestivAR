// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.navigation.NavHostController
import com.android.festivar.model.datarepository.DataRepository
import com.google.firebase.auth.FirebaseUser

/**
 * Key of the login's saved state that is true when the user was sent there by a sign-out they did
 * not ask for, so the login can say why.
 */
const val UNEXPECTED_SIGN_OUT_KEY = "unexpectedSignOut"

/**
 * Guarantees a signed-in user to the routes that need one, so they never check for `null`
 * themselves.
 *
 * When somebody is signed in, [content] is drawn with that user. When nobody is, nothing is drawn
 * and the login opens with the back stack cleared, so back cannot return to a screen that needs a
 * user. The gate follows the auth state, so a sign-out while the route is open is noticed too. A
 * sign-out while the route is open, unless [signOutIsExpected] returns true, also marks the login
 * with [UNEXPECTED_SIGN_OUT_KEY].
 *
 * @param navController the controller that opens the login.
 * @param dataRepository gives the signed-in user and its changes.
 * @param signOutIsExpected read when the user is signed out: true when the sign-out is the user's
 *   own action (the profile's Sign out button was tapped), so the login does not show the
 *   unexpected sign-out message. A function, so it gives the value at that moment and not the one
 *   of the last composition.
 * @param onSignedOut action to run when the user is signed out; defaults to opening the login.
 * @param content the route, which receives the signed-in user.
 */
@Composable
fun RequireSignedIn(
    navController: NavHostController,
    dataRepository: DataRepository,
    signOutIsExpected: () -> Boolean = { false },
    onSignedOut: (() -> Unit)? = null,
    content: @Composable (firebaseUser: FirebaseUser) -> Unit,
) {
  val authRepository = dataRepository.authRepository
  // Cold flow: collecting starts when the route is drawn and is cancelled when it leaves the
  // composition. Reading the state below makes the gate recompose on each change.
  val currentUser =
      remember(authRepository) { authRepository.currentUserFlow }
          .collectAsState(initial = authRepository.currentUser)
  // Whether the route opened with a user: a null user is then a sign-out, and not a route opened
  // with nobody signed in (which gets no message).
  val openedSignedIn = remember(authRepository) { authRepository.currentUser != null }
  // One read per composition, into a local so the null check below smart-casts: `.value` could
  // change between two reads. A later change recomposes the gate and takes a new snapshot.
  val firebaseUser = currentUser.value
  if (firebaseUser == null) {
    LaunchedEffect(Unit) {
      if (onSignedOut == null) {
        navController.navigate(AppScreens.Login.name) {
          popUpTo(navController.graph.id) { inclusive = true }
        }
      } else {
        onSignedOut()
      }
      if (openedSignedIn && !signOutIsExpected()) {
        navController.currentBackStackEntry?.savedStateHandle?.set(UNEXPECTED_SIGN_OUT_KEY, true)
      }
    }
  } else {
    // Not drawn once the user is null, so the route and its state are disposed on sign-out.
    content(firebaseUser)
  }
}
