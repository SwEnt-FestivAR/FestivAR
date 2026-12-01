<!-- Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com> -->

# AGENTS.md

Durable rules for any AI agent working in this repository. Read this before acting.
Writing them down also helps the human team agree on how we build.

## The app

A Kotlin/Android Festival manager app (`com.android.festivar`), built with an **MVVM** architecture.

- `model/` holds the data and repositories (Firestore, Location, ...).
- `ui/` holds the screens and their **ViewModels**.

## Architecture rules

- Keep the **MVVM** separation. **ViewModels never import Firebase** or a repository implementation; they depend on repository interfaces. Firebase lives only in the `model/` repositories.
- Do not edit generated code.

## Definition of done

- The feature works and matches its acceptance criteria (the milestone's tests).
- **All new code comes with unit tests.**
- **Every test has a KDoc that starts with "Breaks if"** and says, in one sentence, what break in the production code turns the test red (e.g. `/** Breaks if a paused note restarts from the beginning. */`). Write it before the test body.
- `./gradlew check` is green (unit tests + lint) and `./gradlew ktfmtCheck` passes (formatting) before you submit.
- The pre-commit hook runs `./gradlew ktfmtCheck`. `SKIP_KTFMT=1 git commit ...` skips only that check, for commits made before formatting; `./gradlew ktfmtCheck` must still pass before you submit.
- Features covered by instrumented tests (under `androidTest/`, e.g. the Firestore repository) must also pass `./gradlew connectedDebugAndroidTest`, with an Android emulator and the Firebase emulator running.

## How to work

- Make one **bounded, reviewable** change per PR. If it sprawls across unrelated files, split it.
- Read the failing tests carefully and iterate until `./gradlew check` passes.
- Stage only the files you changed; never `git add .` or `git add -A` (it can pull in local config like `local.properties`).
- **Never force push** (`--force`, `--force-with-lease`, `+branch`), on any branch. If a push is rejected or a rebase/amend would need one, stop and ask the human which alternative to use (merge the base branch in, add a new commit, or push to a new branch and open a new PR).
- Write commit headers as `type(scope): Subject`, e.g. `feat(task-details): Add TaskDetailsViewModel`.
  - Type: `feat`, `fix`, `refactor`, `test`, `docs`, `style`, `chore` or `revert`. Type and scope are lowercase; the scope is kebab-case.
  - The subject is imperative, capitalized
  - The whole header, prefix included, is **at most 50 characters**.
  - When the subject is not enough, add a body wrapped at 72 characters.
  - One logical change per commit, and tests in their own commit apart from the code they cover.
  - Name the change, never the review ("address review", "fix comments").
  - End with the trailer, after a blank line: `Co-Authored-By: ...`. It does not count toward the 50.
- **Acknowledge your contributors** at the top of the file: credit the AI that wrote it with a `Co-authored-by` line. An AI agent is a contributor, so credit it.

## Your role

You provide the goal, the context, the acceptance criteria and the permissions. The agent plans, acts and observes. **You review the diff, and you own every line you submit.** "The agent wrote it" is not a defence.
