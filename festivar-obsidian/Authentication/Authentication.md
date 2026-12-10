---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
tags: [festivar, authentication]
area: Authentication
---
# Authentication

Authentication covers how a person gets into FestivAR: signing in with an email and a password, with Google or without an account (an anonymous Firebase account), creating an account, and asking for a password reset email. It is built on Firebase Authentication behind the `AuthRepository` interface, and each sign-in makes sure a `User` profile exists in Firestore. A gate composable, `RequireSignedIn`, sends anybody who is not signed in back to the login.

Signing out and upgrading an anonymous account to a real one are done from the profile screen and are described in [[Profile and users]]; they call the same `AuthRepository`.

## Notes

- [[Log in]]: the login screen, with email and password, Google and anonymous sign-in, and the links to sign-up and password reset.
- [[Sign up]]: the account creation screen, with its validation rules (valid email, password of 8 characters or more, matching confirmation).
- [[Forgot password]]: the screen that sends a password reset email.
- [[Signed-in gate]]: `RequireSignedIn`, which wraps every protected route and redirects to the login when nobody is signed in.
- [[Authentication model]]: `AuthRepository`, its Firebase implementation, the Google credential helper and how the `User` profile is created.

## Flow between the screens

- App start: events overview if a user is signed in, else [[Log in]].
- [[Log in]] to [[Sign up]] or [[Forgot password]], and back.
- Offline, the server actions of the three screens are greyed out with "Needs a connection." and the links between them keep working; a signed-in user who starts the app offline still lands on the events overview.
- A successful sign-in or sign-up opens the events overview ([[Events]]) and clears the back stack.
- A sign-out, or a protected route opened without a user, opens [[Log in]] and clears the back stack.

## Related

- [[Profile and users]]
- [[Events]]
- [[Navigation and app shell]]
- [[Data repository]]
- [[Shared components]]
