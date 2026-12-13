# Contributing to Steady Gym

Keep the app simple, offline and usable during a workout. Prefer a small change with a clear user benefit over a new subsystem. Agree on schema changes, new permissions or external services before expanding the product scope.

## Development workflow

1. Follow the [README setup](README.md#build-from-a-fresh-clone). Use a dedicated test emulator.
2. Create a branch from current `main`, for example `fix/session-resume` or `feature/history-filter`.
3. Implement a focused change. Keep exercise IDs, machine histories, active-session snapshots and older backups compatible.
4. Run checks appropriate to the change:

```sh
python3 scripts/check-public-files.py
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

Run the relevant Android tests for persistence, navigation, photo, timer or lifecycle changes. See [testing](docs/testing.md). Update public examples/docs using synthetic values only.

5. Inspect and stage the intended files. Scan the exact staged content:

```sh
git status --short
git diff
git add README.md app scripts docs .github CONTRIBUTING.md SECURITY.md .gitignore gradle build.gradle.kts settings.gradle.kts gradle.properties gradlew gradlew.bat catalog
python3 scripts/check-public-files.py --staged
git diff --cached --stat
git diff --cached
```

The `git add` command is a source-location example, not a requirement to stage unrelated edits. Use narrower paths for a focused PR. Never use `git add -f` to bypass exclusions for personal data or keys.

6. Commit with a display name and email you are comfortable sharing in Git history. A GitHub-provided noreply email is optional. Open a PR describing the problem, resulting behavior and checks actually run. Include remaining device limitations. The PR template provides a short checklist.
7. Have another collaborator review code and data changes. Merge after required checks pass and conflicts are resolved. Avoid direct pushes to `main` once branch rules are configured.

## Review guidance

- UI: keyboard visibility, large text, labels, loading/error states, back navigation and process recreation. Displayed wording belongs in `strings.xml`; stored values and lookup keys stay in code (see the README's UI guidance).
- Persistence: migration from populated earlier schemas, atomic import/restore, missing optional legacy fields and preservation of IDs/photos.
- Timers: replacement/cancellation, permission denial, process death, screen-off delivery and graceful fallback when precise alarms are unavailable.
- Catalogue: stable identifiers, licensed provenance, explicit aliases and distinct equipment variants.
- Privacy: check text, metadata, generated assets, screenshots, attachments and commit identity. An ignored file is not safe to post in an issue or release.

Keep changes to dependencies and workflow permissions explicit in the PR. Actions are pinned to full revisions; verify replacements against their upstream repository. Pull-request checks must not receive production signing keys or other secrets.

## Extension boundaries

New features should add their own models, storage and screens. A future food tracker must not repurpose exercise IDs or workout tables. Keep network-dependent integrations optional and outside the current offline core unless the product scope is intentionally changed.

The owner has not chosen an application license or contribution agreement. Discuss intended reuse/distribution with the owner before contributing code under assumptions about licensing.
