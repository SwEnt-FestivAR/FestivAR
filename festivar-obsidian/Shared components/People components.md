---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
tags: [festivar, shared-components]
area: Shared components
---
# People components

The `ui/components/people` package holds the components that show users: the round `Avatar` (picture, initials or icon), the `PeopleCard` / `PeopleRow` / `PeopleStack` summary of a group of people, and the `UserList` with its bottom sheet variant `UserListBottomSheet`. They all take `User` objects from `model/user` and read `name`, `surname`, `uid` and `profilePictureUrl` from them; none of them loads users.

## Avatar

- A round box, 32dp by default, clipped to a circle, with a `surfaceContainerHighest` background and a 2dp `surfaceContainerLowest` border. It shows, in this order of preference:
  1. The profile picture, when `user.profilePictureUrl` is not null or blank: a Glide `GlideImage` cropped to fill the circle, with the content description "User profile picture" (a literal in the code, not a string resource). If loading fails, the fallback below is shown. In an IDE preview (`LocalInspectionMode`), `R.drawable.app_logo` is shown while loading.
  2. The initials from `initials(user)`, in `labelMedium` and `onSurfaceVariant`.
  3. A 20dp person icon (`R.drawable.ic_person`, content description "User avatar", also a literal) when there are no initials.
- The avatar is clickable only when `onClick` is not null.
- The caller's `modifier` is applied before the default `size(32.dp)`, so a size given by the caller wins.
- Parameters:
  - `user: User`: the user shown.
  - `modifier: Modifier = Modifier`: applied to the avatar.
  - `onClick: (() -> Unit)? = null`: called when the avatar is tapped; not clickable if `null`.
- Test tags: `AvatarTestTags`: `PERSON_ICON = "avatarPersonIcon"` on the person icon, `PROFILE_PICTURE = "avatarProfilePicture"` on the picture. The initials text has no tag.
- Used in: `ui/chat/ChatFormContent.kt`, `ui/chat/ChatMessageRow.kt` ([[Chat]]); `ui/profile/ProfileScreen.kt` ([[Profile and users]]); and inside this area `MemberDialog` ([[Dialogs]]), `PeopleStack` and `UserList`.

### initials

`internal fun initials(user: User): String?` computes the letters of the avatar.

- Only letters count: every character of `user.name` and `user.surname` that is not a letter (spaces, digits, punctuation, emojis) is removed first.
- With letters in both: the first letter of the name and the first letter of the surname ("SK" for Sara Keller).
- With letters in only one of them: its first two letters ("SA" for Sara), or its single letter if it has only one. Because non-letters are removed first, a name such as "-Ana" counts as "Ana".
- With no letter in either: `null`, and the avatar shows the person icon.
- The result is upper-cased.

## PeopleCard

- A clickable row on a `surfaceContainerLow` background with the theme's `medium` shape. It is `PeopleRow` plus that background.
- Parameters:
  - `title: String`: the title, e.g. "On this task" or "Members".
  - `people: List<User>`: the people whose avatars are shown.
  - `onClick: () -> Unit`: called when the card is tapped; the callers use it to open the list of people.
  - `modifier: Modifier = Modifier`: applied before the background.
  - `subtitle: String = peopleCount(people.size)`: the line under the title, by default "1 person" / "N people".
- Test tags: those of `PeopleCardTestTags`, see `PeopleRow` and `PeopleStack`.
- Used in: `ui/task/details/TaskDetailsScreen.kt` ([[Tasks]]).

## PeopleRow

- The content of a `PeopleCard` without its background, for a row that sits in a card shared with other rows. A full-width clickable row with 16dp padding: a `PeopleStack`, then a column with `title` (`titleMedium`) and `subtitle` (`bodyMedium`, `onSurfaceVariant`), then a right chevron in `onSurfaceVariant`.
- Parameters, all required: `title: String`, `people: List<User>`, `onClick: () -> Unit`, `modifier: Modifier`, `subtitle: String`.
- Test tags: `PeopleCardTestTags.COUNT = "peopleCardCount"` on the subtitle text, whatever the caller passes as subtitle.
- Used in: `ui/event/details/EventDetailsMembers.kt` ([[Events]]) and `PeopleCard`.

## PeopleStack

- Shows the first two `people` as 32dp `Avatar`s, the second one offset by 20dp so that they overlap by 12dp. If there are more than two people, a third 32dp circle in `primaryContainer` at 40dp shows "+N" (`R.string.people_more`, "+%d"), where N is the number of people not shown.
- The box is 32dp high and `32 + 20 * (slots - 1)` dp wide, where `slots` is the number of circles drawn (0 to 3). With an empty list `slots` is 0, so the width is 12dp and nothing is drawn in it.
- Parameters: `people: List<User>`, `modifier: Modifier = Modifier`.
- Test tags: `PeopleCardTestTags.MORE = "peopleCardMore"` on the "+N" text.
- Used in: only `PeopleRow`.

### peopleCount

`@Composable fun peopleCount(count: Int): String` returns the plural `R.plurals.people_count`: "%d person" for one, "%d people" otherwise. Used as the default subtitle of `PeopleCard` and in `ui/task/details/TaskDetailsScreen.kt` ([[Tasks]]).

## UserList

- A full-width `LazyColumn` with 24dp of padding at the start, end and bottom. It shows, in order:
  - An optional title block (only if `title` or `subtitle` is not null): `title` in `headlineSmall`, and `subtitle` in `bodyMedium` and `onSurfaceVariant` 4dp under it.
  - The users, split into categories by `categorize`. Each category with a name starts with a header, a `SectionLabel` ([[Layout components]]) with the text "name, count" (shown in capitals, e.g. "ORGANIZER, 1").
  - One row per user: a 48dp `Avatar`, the name line `displayName(user)` (by default `defaultUserListName`: name and surname, trimmed) in `titleMedium` on one line with ellipsis, the optional supporting text under it in `bodyMedium` on one line with ellipsis, the tags at the end 4dp apart, and a `Hairline` under the row.
- A row is clickable only when `onUserClick` is not null.
- Tags: `tags(user)` returns a list of `UserTag`. Each is drawn as a 24dp high pill with 8dp of horizontal padding and `labelMedium` text on one line. A colour left as `Color.Unspecified` falls back to `secondaryContainer` (container) or `onSecondaryContainer` (content). A user with more than `MAX_TAGS_PER_USER` (3) tags makes the row throw an `IllegalArgumentException` (`require`), with the message "A user can have at most 3 tags, but <uid> has <n>.".
- Lazy item keys are `"title"`, `"header_<category>"` and `"user_<uid>"`. The same `uid` appearing twice in `users` would therefore produce a duplicate key.
- Parameters:
  - `users: List<User>`: the users to show, in this order (within their category when `categoryOf` is given).
  - `modifier: Modifier = Modifier`: applied to the list.
  - `listState: LazyListState = rememberLazyListState()`: the scroll state of the list.
  - `title: String? = null`: the title above the list.
  - `subtitle: String? = null`: the line below the title.
  - `categoryOf: ((User) -> String?)? = null`: gives the category of a user. `null` means no categories at all.
  - `uncategorizedLabel: String = stringResource(R.string.user_list_uncategorized)`: the name of the last category, for users whose category is `null`. The default is "Unknown".
  - `displayName: (User) -> String = ::defaultUserListName`: the name line of a user, e.g. "Léa Martin (you)". By default their name and surname, trimmed; `defaultUserListName(user)` is public.
  - `supportingText: (User) -> String? = { null }`: the line below a user's name.
  - `tags: (User) -> List<UserTag> = { emptyList() }`: the tags at the end of a user's row.
  - `onUserClick: ((User) -> Unit)? = null`: called when a row is tapped.
- `UserTag` is a data class: `label: String`, `containerColor: Color = Color.Unspecified`, `contentColor: Color = Color.Unspecified`.
- Test tags: `UserListTestTags`: `LIST = "userList"` on the `LazyColumn`, `TITLE = "userListTitle"`, `SUBTITLE = "userListSubtitle"`, `header(category) = "userListHeader_$category"` on each category header, `row(uid) = "userListRow_$uid"` on each user row.
- Used in: `ui/chat/details/ChatDetailsScreen.kt` ([[Chat details]]) and `UserListBottomSheet`. `UserTag` is built in `ui/event/details/RoleDisplay.kt` ([[Events]]) and `ui/task/details/TaskDetailsScreen.kt` ([[Tasks]]).

### categorize

`internal fun categorize(users: List<User>, categoryOf: ((User) -> String?)?, uncategorizedLabel: String): List<UserCategory>` builds the groups (`UserCategory(category: String?, users: List<User>)`, also `internal`).

- If `categoryOf` is `null`, it returns one category with a `null` name (no header) holding all the users, even when `users` is empty.
- Otherwise it groups the users by `categoryOf(user) ?: uncategorizedLabel`. Categories keep the order in which they first appear in `users`, and users keep their order inside a category.
- The group named `uncategorizedLabel` is moved to the end. It holds the users without a category and any user whose category has that same name. It exists only if at least one user falls in it.

## UserListBottomSheet

- A Material 3 `ModalBottomSheet` on the `surface` colour whose content is a `UserList`. The sheet is closed by dragging it down, tapping outside or going back, which calls `onDismissRequest`.
- Parameters:
  - `users: List<User>`: passed to `UserList`.
  - `onDismissRequest: () -> Unit`: called when the user closes the sheet.
  - `modifier: Modifier = Modifier`: applied to the sheet (not to the list).
  - `sheetState: SheetState = rememberModalBottomSheetState()`: the state of the sheet, to open or close it from the caller.
  - `listState`, `title`, `subtitle`, `categoryOf`, `uncategorizedLabel`, `displayName`, `supportingText`, `tags`, `onUserClick`: the same types, defaults and meaning as in `UserList`, passed through unchanged.
- Test tags: none of its own; the list inside carries `UserListTestTags`.
- Used in: `ui/event/details/EventDetailsMembers.kt` ([[Events]]) and `ui/task/details/TaskDetailsScreen.kt` ([[Tasks]]).

## Files

- `app/src/main/java/com/android/festivar/ui/components/people/Avatar.kt`: `AvatarTestTags`, `initials`, `Avatar`, the private `AvatarFallback`, two previews.
- `app/src/main/java/com/android/festivar/ui/components/people/PeopleCard.kt`: `PeopleCardTestTags`, `PeopleCard`, `PeopleRow`, `PeopleStack`, `peopleCount`.
- `app/src/main/java/com/android/festivar/ui/components/people/UserList.kt`: `MAX_TAGS_PER_USER`, `UserListTestTags`, `UserTag`, `UserCategory`, `categorize`, `defaultUserListName`, `UserList`, `UserListBottomSheet`, the private `UserListTitle`, `UserListHeader`, `UserRow`, `UserTagPill`.

## Related

- [[Shared components]]
- [[Dialogs]] (`MemberDialog` shows one user with an `Avatar`)
- [[Layout components]] (`SectionLabel`, `Hairline`)
- [[Status pill and retry button]] (`UserTagPill` has the size and text style of `StatusPill` but is drawn separately)
- [[Profile and users]] (the `User` model and where users are stored)
