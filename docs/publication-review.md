# Public-source preparation review

Reviewed 7 December 2026. Scope: the files selected for this repository's first commit. This is a source review, not a guarantee about future changes, GitHub account settings or separately uploaded artifacts.

## Findings and changes

| Finding | Treatment |
| --- | --- |
| The initial plan contained personal profile and conversation context. | Preserved the original export locally and ignored it. The bundled public example has neutral metadata and generic targets; profile and conversation-history fields are absent. |
| The catalogue build depended on the private root export. | The generator now reads only the public starter asset. Regeneration produces the same 883-entry catalogue. |
| Historical screenshots, raw test output and release archives could carry data or local identifiers. | Excluded those paths from Git, kept a concise public verification summary, and documented that old local artifacts must not be uploaded. |
| Build/tool caches, databases, keys and local configuration must remain local. | Expanded exclusions and added a public-file guard, including a verified allowlist for the Gradle wrapper binary. |
| Commit metadata could expose a private email address. | Commit identity exposure is documented. The owner accepted using the existing email, so the pre-commit hook checks files without requiring noreply identities. A strict identity check remains optional via `--identity`. |
| Build instructions assumed an existing local setup. | Rewrote the README for a fresh clone and added contribution, testing, security and GitHub setup instructions. |
| Asset edits could leave cached JVM test results unchanged. | Declared the fixture assets as Gradle test inputs so those edits invalidate the tests. |

## Validation

- Reviewed the candidate text/configuration/JSON files for identifying context, local paths and known secret formats.
- The public-file guard passed; its six synthetic regression tests passed.
- Gitleaks 8.30.1 reported no leaks in the candidate source snapshot. It ran locally with redacted output; its binary checksum was checked against the official release checksum list. The scan does not send source files to a service.
- The Gradle wrapper JAR matched the published Gradle 8.11.1 checksum. The Gradle distribution checksum is pinned in the wrapper properties.
- Catalogue regeneration was deterministic and kept 883 entries.
- The sanitized source built successfully and passed all 24 JVM tests and Android lint. A fresh full Android device regression was not run for this documentation/example-data change.
- There was no prior committed history to clean. Ignored originals were not added to the index.

## Remaining publication decisions

The owner must select the GitHub repository, its visibility, intended collaborator accounts/access and an application-code license if publishing for reuse. Use an intended public display name and commit email; a GitHub noreply email is optional. No identity values or credentials are recorded in this report.

The repository's GitHub Actions workflow and branch/collaborator controls must be verified after publication. The local scan cannot validate settings on a repository that has not been configured.

Push only the reviewed Git-managed files. Do not upload the workspace wholesale or use old local ZIP/APK artifacts as the public source package. See [GitHub setup](github-setup.md), [security](../SECURITY.md) and [maintenance instructions](../README.md).
