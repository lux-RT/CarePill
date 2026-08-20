# Task 6 Android reminder infrastructure report

## Delivered

- Added exact `AlarmManager` scheduling for alert and expiry pending intents. Android 12+ permission loss returns `ScheduleResult.Unavailable(EXACT_ALARM_PERMISSION)`; no inexact fallback is used.
- Added separate permission health states: notification and exact-alarm permission block presentation/scheduling, while lack of Android 14 full-screen permission uses notification-only presentation.
- Added collision-safe pending-intent identities: explicit component, action, and data URI contain the event ID, operation kind, and snooze minutes. All intents are immutable and update their matching operation only.
- Added asynchronous reminder and system receivers. Each uses `goAsync()`, `Dispatchers.IO`, and finishes its pending result in `finally`. System receivers are registered for boot, clock/timezone changes, and exact-alarm permission restoration; overdue reconciliation remains Task 14 scope.
- Added an immediate special-use foreground service notification, alarm-category/high-priority channel, valid local status icon, taken/snooze actions, conditional full-screen entry contract, and a looping `USAGE_ALARM` player that stops after 60 seconds and on presentation completion/destruction/error.
- Added manual application-owned database/repository/coordinator wiring for receivers and service, without a DI framework.
- Added a 1.10-second, nonempty Vorbis OGG resource (`7,231` bytes). The provided ffmpeg lacks `libvorbis`, so its built-in experimental Vorbis encoder was used with the equivalent two-tone/fade source.

## Verification

- RED captured: `./gradlew testDebugUnitTest --tests '*PermissionHealthTest'` initially failed with unresolved `PermissionSnapshot` and `PresentationMode`.
- GREEN: the same focused test passed after implementation.
- `./gradlew testDebugUnitTest lintDebug` passed.
- `./gradlew assembleDebug assembleAndroidTest` passed.
- Manifest check found no `android.permission.INTERNET`; merged manifest includes the required notification, exact-alarm, full-screen, boot, wake-lock, foreground-service, and `specialUse` permissions/types. App-owned entry/non-entry components have the requested exported settings.
- APK inspection contains `res/raw/carepill_alarm.ogg` and `res/drawable/ic_stat_reminder.xml`; `ffprobe` confirms an OGG resource with duration `1.100045` seconds and size `7231` bytes.
- `git diff --check` passed.

## Limitation

`./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.carepill.family.reminder.ReminderPendingIntentsTest` compiled the instrumentation APK but could not run because no Android device/emulator is connected (`DeviceException: No connected devices`; `adb` is not on PATH). The PendingIntent identity tests are included and packaged but still require a device run.
