---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
tags: [festivar, profile-and-users]
area: Profile and users
---
# Profile and users

This area covers the stored `User` of each account and the screens where a user manages their own account: the profile screen (name, surname, profile picture, guest account upgrade, sign-out) and the device settings (theme and language). The `User` document in the Firestore `users` collection is the source of the names, surnames and avatars shown in the app; other areas read it through `UsersRepository`. One route does not: the task details route in `navigation/task/TaskNavGraph.kt` builds its current `User` from `FirebaseUser.displayName` and `FirebaseUser.email`.

## Notes

- [[Profile screen]]: view and edit the name and surname, change the profile picture, upgrade a guest account, sign out; explains where names and avatar initials come from.
- [[Settings]]: the theme and language preferences, a separate activity opened from the profile screen.
- [[Users model]]: the `User` data class, `UsersRepository` and its Firestore and in-memory implementations, the provider, and name generation from the email.

## Related areas

- [[Authentication]]: creates the `User` document and performs sign-out and account linking.
- [[Data repository]]: gives ViewModels access to `usersRepository`.
- [[Shared components]]: the `Avatar` component that draws the picture or initials.
- [[Navigation and app shell]]: the bottom bar tab that opens the profile.
