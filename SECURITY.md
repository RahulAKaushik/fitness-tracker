# Security and privacy

## Files that belong in the repository

Publish application source, synthetic examples, reviewed catalogue data, build configuration and concise verification summaries. Do not publish personal workout exports, health/profile notes, machine photos, backup archives, databases, tokens, signing keys, local paths or raw device/build logs.

The original local plan, private snapshots, SDK/JDK caches, release archives, screenshots and historical raw reports are ignored. They remain on the developer's machine. `.gitignore` does not remove already committed content and does not protect files uploaded through GitHub's website, issues, attachments or releases.

Run `python3 scripts/check-public-files.py` before staging, and `python3 scripts/check-public-files.py --staged` before committing. The guard checks common secret patterns, home paths, email addresses, private/generated filenames, binaries and profile metadata in plan JSON. Findings print locations and rule names rather than matched values. The sole permitted binary is the checksum-verified Gradle wrapper.

This scanner is deliberately limited: it cannot prove that arbitrary prose is anonymous, detect every credential format, or audit GitHub settings and old release uploads. Review new public content and commit metadata manually. Use GitHub's available secret-scanning/push-protection controls as an additional layer.

## Signing and app data

Debug keys are local to each developer. Release keys and passwords must stay outside the repository; restrict access to the release owner. Do not provide signing secrets to untrusted pull-request workflows. Keep a secure recovery copy of the signing key needed to update existing installations.

The app stores records/photos locally and exports unencrypted backup files only when requested. Treat those backups as private. Restoring a backup replaces the app's local records. Instrumentation tests are destructive to test app data and belong on a disposable emulator.

## Report an issue

Do not attach real backups, tokens, signing keys or unredacted photos/logs to public issues. Use synthetic reproductions for ordinary bugs. For a suspected security issue, use the repository's private vulnerability-reporting option if the owner has enabled it; otherwise contact the owner through an already established private channel. No public security contact address is configured in this repository.

If a credential is ever committed or uploaded, revoke/rotate it before relying on file deletion. Removing a file from the latest commit does not erase Git history, caches, forks or previously downloaded copies.
