#!/usr/bin/env bash
set -euo pipefail
PROJECT_ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$PROJECT_ROOT"
export JAVA_HOME="$PROJECT_ROOT/.tooling/jdk-17.0.21.1+2/Contents/Home"
export ANDROID_HOME="$PROJECT_ROOT/.tooling/android-sdk"
export GRADLE_USER_HOME="$PROJECT_ROOT/.tooling/gradle-home"
if [[ ! -x "$JAVA_HOME/bin/java" || ! -d "$ANDROID_HOME" ]]; then
  echo "Optional local toolchain is missing. Set up JDK 17 and Android SDK 35, then use ./gradlew as described in README.md." >&2
  exit 1
fi
exec ./gradlew "$@"
