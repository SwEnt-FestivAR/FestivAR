---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
tags: [festivar, shared-components]
area: Shared components
---
# Task components

The `ui/components/tasks` package holds the two pieces used to list tasks: the pin icon (`TaskPin`, drawn by a `PinKind`: a pennant, or a check mark for a done task) and the `TaskRow` that shows one task in a list. Both are stateless and take only already-formatted text: the screens decide every word and which `PinKind` a task has.

## PinKind

Enum that says which pin a task has. It decides the drawing and the colours of the `TaskPin` and, through `description` (a string resource id), what a screen reader says in a `TaskRow`.

| Value | `description` | Text (`strings_tasks.xml`) | Drawing in `TaskPin` |
|---|---|---|---|
| `STRUCTURE` | `R.string.pin_open` | "Open task" | bare pennant in `onSurface` |
| `MINE` | `R.string.pin_mine` | "Your task" | pennant in `onPrimary` on a rounded `primary` chip (lime on ink in the light theme, ink on lime in the dark one) |
| `TAKEN` | `R.string.pin_taken` | "Taken task" | pennant in `onPinContainer` (ink) on a rounded amber chip (`pinTakenContainer`) |
| `DONE` | `R.string.pin_done` | "Done task" | check mark (not the pennant) in `onPinContainer` (ink) on a rounded green chip (`pinDoneContainer`) |

Used in: `ui/task/mytasks/MyTasksScreen.kt` and `ui/task/overview/TaskOverviewScreen.kt` ([[Tasks]]).

## TaskPin

- Draws the pennant vector defined in the same file (a pole, a triangular flag and a ground ring, on a 24x24 viewport), or for `DONE` the private `CheckMark` vector (one rounded stroke, 24x24 viewport), as a Material `Icon` tinted according to `kind` (see the table above). `STRUCTURE` is a bare `Icon` of `size`. `MINE`, `TAKEN` and `DONE` are a `Box` of `size` x `size` with a chip background in a rounded shape (corner `size * CHIP_CORNER_RATIO`, 7/24) and the `Icon` centred in it at `size * CHIP_MARK_RATIO` (two thirds of `size`); both ratios are private constants of `Marks.kt`. The chip is `primary` for `MINE` (mark `onPrimary`: in the light theme `primary` is ink, the same as the open pin, so the chip is what tells "mine" apart), `pinTakenContainer` for `TAKEN` and `pinDoneContainer` for `DONE`, both with the mark in `onPinContainer`. The two bright chips follow the theme (see [[Theme]], `PinColors.kt`); `onPinContainer` is the same ink in both. The content description stays on the `Icon`.
- Parameters:
  - `modifier: Modifier = Modifier`: applied before the size.
  - `kind: PinKind = PinKind.STRUCTURE`: decides the mark, the tint and whether there is a chip.
  - `size: Dp = 24.dp`: the size of the icon (the whole chip for `MINE`, `TAKEN` and `DONE`).
  - `contentDescription: String? = null`: what a screen reader says; `null` makes the icon decorative.
- Test tags: none.
- Used in: only `TaskRow`. The bottom bar and `NoticeSnackbar` use the drawable `R.drawable.ic_pennant` instead, not this composable.

## TaskRow

- A full-width clickable row with 12dp of vertical padding, aligned to the top:
  - A 20dp `TaskPin` of `pinKind`, 2dp below the top of the row, with the content description `stringResource(pinKind.description)`.
  - A column taking the remaining width: `title` in `titleSmall`, and `subtitle` in `bodySmall` and `onSurfaceVariant` under it. The subtitle is hidden when it is empty.
  - A column aligned to the end: `time` in `titleMedium` with tabular numbers (`fontFeatureSettings = "tnum"`), hidden when it is empty, and under it `trailing` in `labelMedium` with tabular numbers and `onSurfaceVariant`. `trailing` is always drawn, even when it is empty.
- Tapping anywhere on the row calls `onClick`.
- The row draws no divider. The two screens that use it also import `Hairline` from [[Layout components]].
- Parameters:
  - `title: String`: the title of the task.
  - `subtitle: String`: the line under the title; hidden when empty.
  - `time: String`: the start, already formatted; hidden when empty.
  - `trailing: String`: what sits under the time, such as "1 of 2".
  - `pinKind: PinKind`: the pin of the task.
  - `onClick: () -> Unit`: called when the row is tapped.
  - `modifier: Modifier = Modifier`: applied to the row; the place for a test tag.
- Test tags: none of its own.
- Used in: `ui/task/mytasks/MyTasksScreen.kt` and `ui/task/overview/TaskOverviewScreen.kt` ([[Tasks]]).

## Files

- `app/src/main/java/com/android/festivar/ui/components/tasks/Marks.kt`: `PinKind`, `TaskPin`, the private `Pennant` and `CheckMark` image vectors.
- `app/src/main/java/com/android/festivar/ui/components/tasks/TaskRow.kt`: `TaskRow`.

## Related

- [[Shared components]]
- [[Tasks]]
- [[Layout components]] (`SectionLabel` and `Hairline`, imported by the same task screens)
