# Steady Gym

Steady Gym is an offline Android workout tracker built with Kotlin, Jetpack Compose, Material 3 and SQLite. It supports imported JSON routines, exercise guidance, set logging and separate histories for different machines. There is no account, backend, analytics service or internet permission; video links open in an external app.

The repository includes a neutral **example routine**, not a person's training records. Import an appropriate plan in the app before using it for training. Personal exports, local databases, photos, signing keys and old build archives are excluded from Git.

## Features

- Import/export a complete weekly routine, preview changes and restore the previous routine.
- Edit, reorder and replace exercises; move or swap recurring workout days.
- Edit a single session without changing the weekly routine; skip exercises and reopen a finished session.
- Give any exercise alternatives from the library (in the routine editor, in the this-session editor, or on the spot from the exercise screen) and swap to one when a machine is busy. Sets logged on an alternative keep counting for the original exercise's place in the workout, while machines and history stay with the exercise actually done.
- Browse 883 offline exercise entries, aliases and personal/scheduled/previously performed views.
- Record kg and reps per set, use repeat/Undo, and save machine photos and setup notes. Remove a machine you no longer use; if it has logged sets you choose whether they move to another machine, to free weights, or are deleted. An exercise starts on the machine you last used for it (see `MachineDefaults`), not on free weights.
- Save personal technique checklists and preferred video links independently of imported plans.
- Use a persistent rest timer, with optional Android notification and precise-alarm access. It stays visible just above the keyboard while you type.
- Export/restore full backups, including photos, and enable local backup reminders.

The current logger records kg and reps. Time/distance logging and food tracking are not implemented. See the [roadmap](docs/improvement-roadmap.md) and [1.2 feature guide](docs/release-1.2.md).

## Build from a fresh clone

Required tools:

| Tool | Repository version |
| --- | --- |
| JDK | 17 |
| Gradle wrapper | 8.11.1; distribution checksum pinned |
| Android Gradle Plugin | 8.9.2 |
| Kotlin | 2.1.20 |
| Android SDK | Platform 35 and build-tools 35.0.0 |
| Python | 3.9+ for catalogue and privacy scripts; standard library only |

The app supports Android 8/API 26 and later; compile/target SDK is 35. Install the Android SDK packages through Android Studio's SDK Manager, or use:

```sh
sdkmanager 'platforms;android-35' 'build-tools;35.0.0' 'platform-tools'
```

Set `JAVA_HOME` to JDK 17. Set `ANDROID_HOME` to your SDK directory, or create an ignored `local.properties` with `sdk.dir` pointing to it. Do not copy another developer's local configuration.

From the repository root:

```sh
git config --local core.hooksPath .githooks
python3 scripts/check-public-files.py
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

On Windows, use `gradlew.bat` instead of `./gradlew`. The first build requires internet access to obtain dependencies. Output: `app/build/outputs/apk/debug/app-debug.apk`.

Install on a test device/emulator with:

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Each developer's default debug signing key is different. Updating an existing installation requires its original signing key; do not share that key in Git. Export a full backup before removing an installation or changing signing identities. The ignored `dist/` folder is a local output location, not a required clone dependency or a published release location.

An optional `scripts/gradle-local.sh` supports a project-local toolchain if one has been provisioned under `.tooling/`. A fresh clone should use the standard commands above; `.tooling/` is deliberately not distributed.

## Tests and continuous integration

```sh
# Fast checks, no device required
./gradlew :app:testDebugUnitTest :app:lintDebug

# Requires a disposable emulator or dedicated test device
./gradlew :app:connectedDebugAndroidTest
```

**Instrumentation tests reset the app database and may alter test-device settings. Never run them against an installation containing real workout history.** Android tests cover imports, migrations, backups, separate machines, guides, session edits and UI flows. Font-scale tests temporarily change the emulator's font setting and restore it afterward.

The background timer delivery and process-recovery fixture tests are opt-in. See [testing instructions](docs/testing.md) for their explicit runner arguments and device prerequisites. Historical results and current limitations are summarized in [verification](docs/verification.md).

[GitHub Actions](.github/workflows/checks.yml) runs the source privacy guard, reproducible catalogue check, debug build, unit tests and lint on pull requests and pushes to `main`. It uses pinned action revisions, read-only repository permissions and no signing secrets. Device tests are separate; a green CI result does not imply they ran. This workflow must complete its first hosted run after the repository is published.

## Code map

| Location | Responsibility |
| --- | --- |
| `app/src/main/java/com/steadygym/model/Plan.kt` | Domain models, import parser and kg/reps validation |
| `model/PlanEditor.kt` | Lossless JSON routine edits and weekday move/swap rules |
| `model/ExerciseCatalog.kt` | Catalogue lookup, explicit aliases, personal views and identity handling |
| `model/Preferences.kt` | Preferences, personal-guide validation and plan comparison |
| `data/GymRepository.kt` | SQLite storage, migrations, session snapshots, backup/restore and rollback |
| `data/RestTimer.kt` | Persisted countdown state, alarm scheduling and notification delivery |
| `GymViewModel.kt` | Background IO, UI state, imports/exports and image processing |
| `ui/` | Compose screens and dialogs. `GymApp.kt` shows the current tab, or the last page of the back stack declared in `Screens.kt` |
| `app/src/main/res/values/strings.xml` | Wording shown on screen, the app name and the rest-timer notification |
| `app/src/main/assets/` | Public example plan, generated catalogue, video links and dataset license |
| `app/src/test/`, `app/src/androidTest/` | Unit and Android integration/UI tests |
| `catalog/`, `scripts/build-catalog.py` | Upstream dataset snapshot, provenance and deterministic catalogue generation |

Paths beginning with `model/`, `data/`, `ui/` or a Kotlin filename in this table are relative to `app/src/main/java/com/steadygym/`.

## Make changes without breaking existing records

1. **UI changes:** keep optional controls unobtrusive. Check scrolling with the keyboard open, large system text and content descriptions. The keyboard is handled once, in the bottom bar of `GymApp.kt` (the rest timer rides on top of the keyboard and the tabs step aside), so do not add `imePadding()` to a screen: it would leave an empty strip above the keyboard. `KeyboardLayoutTest` measures this with the real keyboard. Add a UI test when a change affects navigation, saved state or logging. A new full-screen page is a new `Screen` class in `Screens.kt` (ids only, so it survives rotation and process death) plus one branch in `GymApp.kt`.
   - **Wording:** put text that is only displayed in `strings.xml` and read it with `stringResource(R.string.name, args)`. Pass numbers as `%1$s` arguments so they print exactly as before, and outside a composable read the text first (`val text = stringResource(...)`) and use it in the click handler. Keep text that is saved, compared or used as a key in code: weekday names, the catalogue scope and filter names, custom-exercise equipment, the stored `Free weights / no machine` name, URLs, MIME types, JSON keys and test tags. Translating those would change saved data or break filters. Where such a key is also shown, map it to a label for display (see the `label` parameter of `CatalogFilter` in `CatalogScreen.kt`) instead of renaming the key. Messages raised by the ViewModel, repository and model are still plain English strings because tests assert their exact wording.
2. **Exercise identity:** preserve existing exercise and machine IDs. Similar names do not prove that two movements or machine loads are comparable. Alias discovery must not silently merge historical records. A machine's sets are moved or deleted only when the person chooses so while removing it (`GymRepository.removeMachine`, one transaction), never as a side effect.
3. **Storage changes:** increment the SQLite schema version and implement an additive migration. Test populated old databases, not only new installations. Do not drop/recreate production tables to implement an upgrade.
4. **Backups:** update export and restore together when adding persisted fields. Maintain supported older formats, validate before replacing live data, and test photo round trips and malformed archives.
5. **Session changes:** weekly edits must not rewrite active/historical snapshots. Session-only edits preserve the original snapshot and existing sets. Adding an alternative from the exercise screen (`GymRepository.addAlternative`) writes the routine and the running session together or not at all. Retain the single-active-session invariant.
6. **Dependencies/toolchains:** versions live in the root build file, `app/build.gradle.kts` and `gradle/wrapper/gradle-wrapper.properties`. Update related versions together, preserve wrapper checksum verification, and rerun build/tests/lint before opening a PR.

Current versions are **database schema 3**, **backup format 3** (reads 1–3), and **plan schema major version 1**. The app version is `1.2.0`, version code `3`.

## Update the example plan or exercise catalogue

`app/src/main/assets/starter_plan.json` is the canonical public example. It contains generic targets and stable exercise IDs. It is not a copy of a private export. The asset is used only when initializing a new local database; changing it does not overwrite existing users' saved routines.

For user-directed plan changes, import a new JSON file inside the app. **Plan → Export current plan JSON** provides the latest routine and IDs for the next revision. The [export prompt](docs/chatgpt-export-prompt.txt) documents accepted fields. Plan JSON excludes logs and photos; a full backup includes them and must stay private.

Regenerate the catalogue after changing its inputs:

```sh
python3 scripts/build-catalog.py
python3 scripts/check-public-files.py
./gradlew :app:testDebugUnitTest
```

The generator reads the public example, `catalog/upstream-exercises.json` and `app/src/main/assets/video_guides.json`. Commit the generated `exercise_catalog.json` together with its input changes. Do not hand-edit the generated file. When refreshing the upstream snapshot, retain its license, update the provenance/hash, and review IDs, aliases and instructions before regenerating. See [catalogue provenance](catalog/README.md).

## Collaborate and prepare updates

See [CONTRIBUTING.md](CONTRIBUTING.md) for the branch/PR workflow, [GitHub setup](docs/github-setup.md) for collaborators and repository settings, and [SECURITY.md](SECURITY.md) for privacy rules and reporting.

Before a release, increment `versionCode` and update `versionName` in `app/build.gradle.kts` (the version shown on the Plan screen is read from `versionName`, so nothing in the UI needs editing); update the release notes. Run checks and a populated upgrade/backup test using a disposable installation. Build a debug APK for development, or configure release signing privately and build with `:app:assembleRelease`. This repository currently has no release-signing configuration; an unsigned release build is not an installable signed update. Keep signing keys/passwords outside source control and use a controlled release process.

Only publish freshly built, reviewed artifacts from the sanitized source. Existing local archives/APKs may predate the privacy cleanup and are excluded from this repository.

## Licensing

An application-code license has not yet been selected. Do not assume the dataset's license applies to the app. The repository owner should choose the intended license before public distribution. The upstream exercise dataset is distributed under the Unlicense; its notice is retained in the assets. The Gradle wrapper retains its upstream notices. No exercise videos or third-party photographs are bundled.
