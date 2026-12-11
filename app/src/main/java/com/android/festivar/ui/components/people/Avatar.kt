// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.ui.components.people

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.festivar.R
import com.android.festivar.model.user.User
import com.android.festivar.ui.theme.AppTheme
import com.bumptech.glide.integration.compose.ExperimentalGlideComposeApi
import com.bumptech.glide.integration.compose.GlideImage
import com.bumptech.glide.integration.compose.placeholder

/** The number of letters of the initials taken from a name alone or a surname alone. */
private const val SINGLE_NAME_INITIALS = 2

/** The default size of an avatar. */
private val AvatarSize = 32.dp

/** The width of the ring around an avatar. */
private val AvatarBorderWidth = 2.dp

/** The size of the person icon of an avatar without initials. */
private val PersonIconSize = 20.dp

object AvatarTestTags {
  const val PERSON_ICON = "avatarPersonIcon"
  const val PROFILE_PICTURE = "avatarProfilePicture"
}

/**
 * Initials shown in the avatar of a [user]: the first letter of its name and of its surname, e.g.
 * "SK" for Sara Keller, or the first two letters of its name if it has no surname, e.g. "SA" for
 * Sara (same for a surname without a name). Only letters count, so "-Ana" gives "A" and spaces,
 * digits, punctuation and emojis are skipped. `null` if neither has a letter, so that the avatar
 * shows a person icon instead.
 */
internal fun initials(user: User): String? {
  val name = user.name.filter { it.isLetter() }
  val surname = user.surname.filter { it.isLetter() }
  val letters =
      when {
        name.isNotEmpty() && surname.isNotEmpty() -> "${name.first()}${surname.first()}"
        name.isNotEmpty() -> name.take(SINGLE_NAME_INITIALS)
        surname.isNotEmpty() -> surname.take(SINGLE_NAME_INITIALS)
        else -> null
      }
  return letters?.uppercase()
}

/**
 * Round avatar of the design, showing the user's profile picture, [initials], or a person icon.
 *
 * @param user The [User] shown by the avatar.
 * @param modifier The [Modifier] applied to the avatar, before its default 32.dp size, so that a
 *   size given by the caller wins.
 * @param onClick Called when the user clicks on the avatar. Not clickable if `null`.
 */
@Composable
@OptIn(ExperimentalGlideComposeApi::class)
fun Avatar(user: User, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
  val initials = initials(user)
  val profilePictureUrl = user.profilePictureUrl
  val isPreview = LocalInspectionMode.current
  Box(
      contentAlignment = Alignment.Center,
      modifier =
          modifier
              .size(AvatarSize)
              .clip(CircleShape)
              .background(MaterialTheme.colorScheme.surfaceContainerHighest)
              .border(
                  AvatarBorderWidth,
                  MaterialTheme.colorScheme.surfaceContainerLowest,
                  CircleShape,
              )
              .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
  ) {
    if (!profilePictureUrl.isNullOrBlank()) {
      GlideImage(
          model = profilePictureUrl,
          contentDescription = "User profile picture",
          contentScale = ContentScale.Crop,
          failure = placeholder { AvatarFallback(initials) },
          loading = if (isPreview) placeholder(R.drawable.app_logo) else null,
          modifier = Modifier.fillMaxSize().testTag(AvatarTestTags.PROFILE_PICTURE),
      )
    } else {
      AvatarFallback(initials)
    }
  }
}

@Composable
private fun AvatarFallback(initials: String?) {
  if (initials == null) {
    Icon(
        painter = painterResource(R.drawable.ic_person),
        contentDescription = "User avatar",
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(PersonIconSize).testTag(AvatarTestTags.PERSON_ICON),
    )
  } else {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      Text(
          text = initials,
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Preview(showBackground = true)
@Composable
internal fun AvatarPreview() {
  AppTheme {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(8.dp)) {
      Avatar(user = User("u1", name = "Alice", surname = "Keller"))
      Avatar(user = User("u2", name = "Sara"))
      Avatar(user = User("u3"))
    }
  }
}

@Preview(showBackground = true)
@Composable
internal fun AvatarProfilePicturePreview() {
  AppTheme {
    Avatar(
        user =
            User(
                uid = "u4",
                profilePictureUrl = "android.resource://com.android.festivar/drawable/app_logo",
            ),
        modifier = Modifier.padding(8.dp).size(96.dp),
    )
  }
}
