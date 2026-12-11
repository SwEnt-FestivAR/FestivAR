// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.people

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.android.festivar.R
import com.android.festivar.model.user.User
import com.android.festivar.ui.components.layout.Hairline
import com.android.festivar.ui.components.layout.SectionLabel

/**
 * The name shown for [user] in a [UserList] row by default: its name and surname, e.g. "Léa
 * Martin".
 */
fun defaultUserListName(user: User): String = "${user.name} ${user.surname}".trim()

/** Most tags a user can have in a [UserList], so that they leave room for its name. */
const val MAX_TAGS_PER_USER = 3

/** The padding of the list on its start and end sides. */
private val ListSidePadding = 24.dp

/** The padding below the last row of the list. */
private val ListBottomPadding = 24.dp

/** The padding above and below the title of the list. */
private val TitleVerticalPadding = 8.dp

/** The gap between the title of the list and the line below it. */
private val TitleSubtitleSpacing = 4.dp

/** The gap between the avatar, the texts and the tags of a row. */
private val RowSpacing = 16.dp

/** The vertical padding of a row. */
private val RowVerticalPadding = 12.dp

/** The size of the avatar of a row. */
private val RowAvatarSize = 48.dp

/** The gap between two tags of a row. */
private val TagsSpacing = 4.dp

/** The height of a tag pill. */
private val TagPillHeight = 24.dp

/** The horizontal padding of a tag pill. */
private val TagPillHorizontalPadding = 8.dp

/** Test tags of the [UserList]. */
object UserListTestTags {
  const val LIST = "userList"
  const val TITLE = "userListTitle"
  const val SUBTITLE = "userListSubtitle"

  /** Test tag of the header of [category]. There is one per category, so it depends on its name. */
  fun header(category: String) = "userListHeader_$category"

  /** Test tag of the row of the user with the given [uid]. There is one per [User]. */
  fun row(uid: String) = "userListRow_$uid"
}

/**
 * A tag shown at the end of the row of a [User]. Its meaning depends on the screen, e.g. the role
 * of the user, its permissions, or whether its task is done.
 *
 * @property label The text of the tag.
 * @property containerColor The background of the tag. [Color.Unspecified] uses the ink of the
 *   design.
 * @property contentColor The color of the label. [Color.Unspecified] uses the ink of the design.
 */
data class UserTag(
    val label: String,
    val containerColor: Color = Color.Unspecified,
    val contentColor: Color = Color.Unspecified,
)

/**
 * A group of [users] shown under one header, or without header if [category] is `null`.
 *
 * @property category The name of the category, or `null` for a category without header.
 * @property users The users of the category, in the order they are shown.
 */
internal data class UserCategory(
    val category: String?,
    val users: List<User>,
)

/**
 * Splits [users] into the categories shown by [UserList].
 *
 * The categories keep the order in which they first appear in [users], and the users keep their
 * order inside each category. The users without category go in a last category named
 * [uncategorizedLabel], merged with a category of that name if there is one. That last category
 * appears only if at least one [User] has no category.
 *
 * @param users The users to split, in the order they are shown.
 * @param categoryOf Gives the category of a user, or `null` if it has none. If [categoryOf] itself
 *   is `null`, all the users go in a single category without header.
 * @param uncategorizedLabel The name of the last category, holding the users without category.
 * @return The categories in the order they are shown, none of them empty, unless [users] is empty
 *   and [categoryOf] is `null`, which gives one empty category without header.
 */
internal fun categorize(
    users: List<User>,
    categoryOf: ((User) -> String?)?,
    uncategorizedLabel: String,
): List<UserCategory> {
  // Without categories, all the users are in a single category without header.
  if (categoryOf == null) return listOf(UserCategory(null, users))

  // Groups the users by category, the ones without category under uncategorizedLabel, then puts
  // that group apart so that it can go last.
  val (uncategorized, categorized) =
      users
          .groupBy { categoryOf(it) ?: uncategorizedLabel }
          .entries
          .partition { it.key == uncategorizedLabel }

  return (categorized + uncategorized).map { (category, members) ->
    UserCategory(category, members)
  }
}

/**
 * A scrollable list of users, optionally split into categories, as in the "Members" sheet of the
 * design. Use [UserListBottomSheet] to show it in a sheet that can be dragged and closed.
 *
 * @param users The users to show, in this order (within their category if [categoryOf] is given).
 * @param modifier The [Modifier] applied to the list.
 * @param title The title above the list, e.g. "Members". No title if `null`.
 * @param subtitle The line below the title, e.g. "12 members · Fête de l'Asso 2026". None if
 *   `null`.
 * @param categoryOf The category of each user, e.g. "Organizer" or "Volunteers". The users are
 *   grouped under one header per category ("ORGANIZER, 1"), in the order categories first appear in
 *   [users]. A user for whom it returns `null` goes in the last category, [uncategorizedLabel]. No
 *   categories at all if `null`.
 * @param uncategorizedLabel The name of the last category, holding the users without category.
 * @param displayName The name line of a user, e.g. "Léa Martin (you)". Its name and surname by
 *   default ([defaultUserListName]).
 * @param supportingText The line below the name of a user, e.g. "Volunteer · 3 tasks". Only the
 *   name line ([displayName]) is shown if it returns `null`, which is the default.
 * @param tags The tags shown at the end of the row of a user, each with its own colors. None by
 *   default. At most [MAX_TAGS_PER_USER] per user, or the list throws an
 *   [IllegalArgumentException].
 * @param onUserClick Called when a user row is clicked. Rows are not clickable if `null`.
 * @param listState The scroll state of the list, to read or set its scroll position.
 */
@Composable
fun UserList(
    users: List<User>,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    title: String? = null,
    subtitle: String? = null,
    categoryOf: ((User) -> String?)? = null,
    uncategorizedLabel: String = stringResource(R.string.user_list_uncategorized),
    displayName: (User) -> String = ::defaultUserListName,
    supportingText: (User) -> String? = { null },
    tags: (User) -> List<UserTag> = { emptyList() },
    onUserClick: ((User) -> Unit)? = null,
) {
  // Splits the users into the categories shown, each under its own header.
  val categories = categorize(users, categoryOf, uncategorizedLabel)

  LazyColumn(
      modifier = modifier.fillMaxWidth().testTag(UserListTestTags.LIST),
      state = listState,
      contentPadding =
          PaddingValues(start = ListSidePadding, end = ListSidePadding, bottom = ListBottomPadding),
  ) {
    if (title != null || subtitle != null) {
      item(key = "title") { UserListTitle(title = title, subtitle = subtitle) }
    }

    categories.forEach { category ->
      if (category.category != null) {
        item(key = "header_${category.category}") { UserListHeader(category) }
      }

      items(category.users, key = { "user_${it.uid}" }) { user ->
        UserRow(
            user = user,
            name = displayName(user),
            supportingText = supportingText(user),
            tags = tags(user),
            onClick = onUserClick?.let { onClick -> { onClick(user) } },
        )
      }
    }
  }
}

/**
 * [UserList] in a modal bottom sheet with a drag handle: it can be dragged up and down, and is
 * closed by dragging it down, tapping outside or going back.
 *
 * @param onDismissRequest Called when the user closes the sheet.
 * @param sheetState The state of the sheet, to open or close it from the caller.
 * @param users The users to show, in this order (within their category if [categoryOf] is given).
 * @param modifier The [Modifier] applied to the sheet.
 * @param title The title above the list, e.g. "Members". No title if `null`.
 * @param subtitle The line below the title, e.g. "12 members · Fête de l'Asso 2026". None if
 *   `null`.
 * @param categoryOf The category of each user, e.g. "Organizer" or "Volunteers". The users are
 *   grouped under one header per category ("ORGANIZER, 1"), in the order categories first appear in
 *   [users]. A user for whom it returns `null` goes in the last category, [uncategorizedLabel]. No
 *   categories at all if `null`.
 * @param uncategorizedLabel The name of the last category, holding the users without category.
 * @param displayName The name line of a user, e.g. "Léa Martin (you)". Its name and surname by
 *   default ([defaultUserListName]).
 * @param supportingText The line below the name of a user, e.g. "Volunteer · 3 tasks". Only the
 *   name line ([displayName]) is shown if it returns `null`, which is the default.
 * @param tags The tags shown at the end of the row of a user, each with its own colors. None by
 *   default. At most [MAX_TAGS_PER_USER] per user, or the list throws an
 *   [IllegalArgumentException].
 * @param onUserClick Called when a user row is clicked. Rows are not clickable if `null`.
 * @param listState The scroll state of the list, to read or set its scroll position.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserListBottomSheet(
    users: List<User>,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(),
    listState: LazyListState = rememberLazyListState(),
    title: String? = null,
    subtitle: String? = null,
    categoryOf: ((User) -> String?)? = null,
    uncategorizedLabel: String = stringResource(R.string.user_list_uncategorized),
    displayName: (User) -> String = ::defaultUserListName,
    supportingText: (User) -> String? = { null },
    tags: (User) -> List<UserTag> = { emptyList() },
    onUserClick: ((User) -> Unit)? = null,
) {

  ModalBottomSheet(
      onDismissRequest = onDismissRequest,
      modifier = modifier,
      sheetState = sheetState,
      containerColor = MaterialTheme.colorScheme.surface,
  ) {
    UserList(
        users = users,
        listState = listState,
        title = title,
        subtitle = subtitle,
        categoryOf = categoryOf,
        uncategorizedLabel = uncategorizedLabel,
        displayName = displayName,
        supportingText = supportingText,
        tags = tags,
        onUserClick = onUserClick,
    )
  }
}

/** Title of the list with the line below it, each shown only if not `null`. */
@Composable
private fun UserListTitle(title: String?, subtitle: String?) {
  Column(
      modifier =
          Modifier.fillMaxWidth().padding(top = TitleVerticalPadding, bottom = TitleVerticalPadding)
  ) {
    if (title != null) {
      Text(
          text = title,
          style = MaterialTheme.typography.headlineSmall,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.testTag(UserListTestTags.TITLE),
      )
    }

    if (subtitle != null) {
      Spacer(modifier = Modifier.height(TitleSubtitleSpacing))
      Text(
          text = subtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.testTag(UserListTestTags.SUBTITLE),
      )
    }
  }
}

/**
 * Header of a [category], e.g. "ORGANIZER, 1": its name and its number of users, in the design's
 * [SectionLabel], which puts it in capitals.
 */
@Composable
private fun UserListHeader(category: UserCategory) {
  SectionLabel(
      text = "${category.category.orEmpty()}, ${category.users.size}",
      modifier = Modifier.testTag(UserListTestTags.header(category.category.orEmpty())),
  )
}

/**
 * Row of a [user]: its avatar, its [name] with the [supportingText] below, its [tags] at the end,
 * and a divider under it. Clickable only if [onClick] is not `null`.
 *
 * @throws IllegalArgumentException If a [User] has more than [MAX_TAGS_PER_USER] tags.
 */
@Composable
private fun UserRow(
    user: User,
    name: String,
    supportingText: String?,
    tags: List<UserTag>,
    onClick: (() -> Unit)?,
) {

  require(tags.size <= MAX_TAGS_PER_USER) {
    "A user can have at most $MAX_TAGS_PER_USER tags, but ${user.uid} has ${tags.size}."
  }

  Column(
      modifier =
          Modifier.fillMaxWidth()
              .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
              .testTag(UserListTestTags.row(user.uid))
  ) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(RowSpacing),
        modifier = Modifier.fillMaxWidth().padding(vertical = RowVerticalPadding),
    ) {
      Avatar(user = user, modifier = Modifier.size(RowAvatarSize))

      Column(modifier = Modifier.weight(1f)) {
        Text(
            text = name,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        if (supportingText != null) {
          Text(
              text = supportingText,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
          )
        }
      }

      if (tags.isNotEmpty()) {
        Row(horizontalArrangement = Arrangement.spacedBy(TagsSpacing)) {
          tags.forEach { UserTagPill(it) }
        }
      }
    }

    Hairline()
  }
}

/**
 * Pill of a [tag], with the size and text style of the design's
 * [com.android.festivar.ui.components.StatusPill], in the colors of the tag, or in the ink of the
 * design ([com.android.festivar.ui.components.PillStyle.INK]) for the unspecified ones.
 */
@Composable
private fun UserTagPill(tag: UserTag) {
  val container = tag.containerColor.takeOrElse { MaterialTheme.colorScheme.secondaryContainer }
  val content = tag.contentColor.takeOrElse { MaterialTheme.colorScheme.onSecondaryContainer }

  Box(
      contentAlignment = Alignment.Center,
      modifier =
          Modifier.height(TagPillHeight)
              .background(container, CircleShape)
              .padding(horizontal = TagPillHorizontalPadding),
  ) {
    Text(
        text = tag.label,
        style = MaterialTheme.typography.labelMedium,
        color = content,
        maxLines = 1,
    )
  }
}
