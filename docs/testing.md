# Testing Steady Gym

Use JDK 17 and the SDK versions in the README. A standard clone does not need any developer-local tooling directory or original private plan.

## Standard checks

```sh
python3 scripts/check-public-files.py
python3 scripts/build-catalog.py
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

Review changes to the generated catalogue rather than committing accidental rewrites. CI additionally runs `git diff --exit-code` for that asset.

For Android tests, start a disposable API 35 emulator or connect a dedicated test device:

```sh
./gradlew :app:connectedDebugAndroidTest
```

These tests reset the app database. UI tests may change system font scale and generate screenshots inside test app storage. Never run them on a device with real app data. Use the device selector appropriate to your setup if several devices are connected.

For a focused test, build/install the application and test APKs, then use the runner:

```sh
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -e class com.steadygym.RepositoryTest com.steadygym.test/androidx.test.runner.AndroidJUnitRunner
```

## Opt-in timer delivery check

`TimerDeliveryTest` is skipped by default. On a disposable emulator, enable precise alarms and test both notification permission states:

```sh
adb shell appops set com.steadygym SCHEDULE_EXACT_ALARM allow
adb shell pm grant com.steadygym android.permission.POST_NOTIFICATIONS
adb shell am instrument -w -e class com.steadygym.TimerDeliveryTest -e timerDelivery true -e expectNotifications true com.steadygym.test/androidx.test.runner.AndroidJUnitRunner
adb shell pm revoke com.steadygym android.permission.POST_NOTIFICATIONS
adb shell am instrument -w -e class com.steadygym.TimerDeliveryTest -e timerDelivery true -e expectNotifications false com.steadygym.test/androidx.test.runner.AndroidJUnitRunner
```

The test locks/wakes the screen, checks completion and tests cancellation. Restore emulator permissions afterward if another test needs them. Platform/OEM behavior still requires physical-device checks.

## Process death check

`ProcessRecoveryTest` is an opt-in fixture, not a complete recovery assertion. With the test APK installed and alert permissions enabled:

```sh
adb shell am instrument -w -e class com.steadygym.ProcessRecoveryTest -e recoverySeed true com.steadygym.test/androidx.test.runner.AndroidJUnitRunner
```

It creates an active session and a short timer. Open the app, put it in the background, kill its cached process with `adb shell am kill com.steadygym`, reopen and verify the saved set and unchanged countdown. Repeat the background kill and verify notification delivery at expiry. This check is time-sensitive: the fixture currently uses 25 seconds. Do not substitute `am force-stop`; that deliberately disables app alarms. Record observed results separately from fixture setup success.

## Review evidence before sharing

Raw XML reports, database dumps, screenshots and device logs may contain paths, exported plans or identifiers. They are local artifacts, not automatic PR attachments. Summarize results using synthetic records. If images are needed later, review/redact them and explicitly adjust the public-source guard; never bypass it by force-adding unreviewed content.
