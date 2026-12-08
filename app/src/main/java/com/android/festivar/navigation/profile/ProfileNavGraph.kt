// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.profile

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.android.festivar.model.datarepository.DataRepository
import com.android.festivar.navigation.AppScreens
import com.android.festivar.navigation.RequireSignedIn
import com.android.festivar.ui.profile.ProfileScreen
import com.android.festivar.ui.profile.ProfileViewModel

/** The destinations of the profile feature. */
fun NavGraphBuilder.profileGraph(navController: NavHostController, dataRepository: DataRepository) {
  composable(route = AppScreens.Profile.name) {
    val navigator = ProfileNavigator(navController)
    // Only a tap on Sign out makes the sign-out expected: any other sign-out while the profile is
    // open (an account disabled, a session that expires) still shows the unexpected sign-out
    // message.
    val signOutTapped = remember { mutableStateOf(false) }
    RequireSignedIn(
        navController,
        dataRepository,
        signOutIsExpected = { signOutTapped.value },
    ) { firebaseUser ->
      ProfileScreen(
          profileViewModel = viewModel { ProfileViewModel(dataRepository, uId = firebaseUser.uid) },
          onBack = navigator.onBack,
          onSignedOut = navigator.onSignedOut,
          onSignOutStarted = { signOutTapped.value = true },
          onSettingsClick = navigator.onSettingsClick,
      )
    }
  }
}
