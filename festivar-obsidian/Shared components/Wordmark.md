---
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
tags: [festivar, shared-components]
area: Shared components
---
# Wordmark

The `Wordmark` composable in `ui/components/Wordmark.kt` draws the name of the app: "Festiv" in plain letters, then "AR" on a rounded box. It is used in the header of [[Log in]]; the start screen draws the same wordmark in its splash drawable (see [[App startup]]). It is stateless.

## Behaviour

- A `Row` that takes the caller's `modifier` (the caller puts its test tag there; the component sets none on its root), centred vertically, with 4dp between its two children.
- "Festiv" (`R.string.wordmark_festiv`) is drawn in `onSurface`.
- "AR" (`R.string.wordmark_ar`) is drawn in `onPrimary`, inside a `Box` with a `primary` background in a 7dp rounded shape and 5dp of horizontal padding. The box is ink with lime letters in the light theme, lime with ink letters in the dark one, so the lime always sits on ink.
- Both texts use `displayMedium` (Bricolage Grotesque Bold) at 24sp with a 27sp line height, on one line.
- The two texts are not semantics nodes (`clearAndSetSemantics {}`): the root has the content description `R.string.app_name` ("FestivAR"), so a screen reader says the name once.
- The two strings are not translated (`translatable="false"`), like `app_name`.
- `WordmarkPreview` (internal) shows it in the light and in the dark theme, through two `@Preview` annotations (the second with `UI_MODE_NIGHT_YES`); `WordmarkTest` renders it.

## Parameters

- `modifier: Modifier = Modifier`: applied to the row.

## Test tags

None. The caller tags the root through `modifier`.

## Files

- `app/src/main/java/com/android/festivar/ui/components/Wordmark.kt`
- `app/src/main/res/values/strings_wordmark.xml`

## Related

- [[Shared components]]
- [[Log in]]
- [[App startup]]
