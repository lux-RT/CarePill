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

## Fix round 1

- Serialized `ReminderCoordinator.apply` with a mutex per event ID and returned `ApplyResult`. Concurrent TAKE/EXPIRE can now persist and execute only one winning transition; unrelated event IDs do not share a lock.
- The receiver starts foreground presentation only for an accepted ALERT result that remains `RINGING` and has healthy notification/exact-alarm permission.
- Replaced singleton presentation ownership with a process-local per-event owner: notification IDs are allocated per active event, tagged secondary notifications are distinct, foreground ownership promotes to the next event, and ending one event leaves other events sounding/presented.
- Added a bounded 15-second partial wake-lock handoff from the asynchronous receiver to the service. It is released after service foreground handling, all action/expiry paths, service destruction, and service-start failure.
- Permission health now combines pre-33 app notification enablement, Android 13 runtime permission, and Android 8 reminder-channel blocking state.
- Reworked media ownership so the player is assigned before setup, detached before release, and never uses state-sensitive `isPlaying`/`stop` cleanup after a failure.
- New JVM regressions cover concurrent action serialization, stale/missing ALERT presentation rejection, per-event ownership, pre-33/channel permission blocking, and media setup/error release.

### Fix round 1 verification

- RED captured with the new unresolved pure seams/tests before implementation.
- Focused GREEN: `./gradlew testDebugUnitTest --tests '*ReminderCoordinatorTest' --tests '*PermissionHealthTest' --tests '*ReminderPresentationOwnershipTest' --tests '*AlarmPlaybackOwnerTest'`.
- Clean full verification passed: `./gradlew clean testDebugUnitTest lintDebug assembleDebug assembleAndroidTest assembleRelease`.
- Release merged-manifest check confirmed no INTERNET and retained the required permissions, receivers, and special-use foreground service. Debug APK contains the alarm/icon resources; test APK contains `assets/com.carepill.family.data.local.CarePillDatabase/1.json`.
