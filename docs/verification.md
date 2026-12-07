# Verification summary

## Current public-source preparation

The starter asset has been replaced with a neutral example routine. Personal profile and conversation metadata were removed, targets made generic, and the catalogue generator now reads only the public asset. The original private export and historical binary/raw verification artifacts are excluded from Git.

Current checks and audit scope are recorded in [publication review](publication-review.md). The hosted GitHub workflow has not yet run; source preparation does not imply a deployed repository or configured collaborator permissions.

## Version 1.2 historical checks

Before the public-source preparation, the development build passed 24 JVM tests and 21 Android regression tests on an API 35 ARM64 emulator. Separate checks exercised timer delivery with notification permission allowed and denied, real process-death recovery, legacy backup formats and a populated in-place upgrade from version 1.1. Original rows survived the additive schema migration.

Those results cover the version 1.2 implementation; they are not a claim that the current sanitized example or future changes have received another full device regression. Raw reports and screenshots remain private/local because build and device output can embed data or identifiers. See [testing](testing.md) for reproducible commands.

Physical-device camera/pickers, TalkBack traversal and vendor battery management still require device verification. External video availability is independent of the app build.
