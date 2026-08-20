# Task 10 report

Implemented the full-screen dose reminder and action routing.

## Delivered

- `ReminderActivity` is a non-exported, lock-screen/screen-on entry point used by the full-screen PendingIntent.
- `ReminderViewModel` loads one immutable `DoseEvent` snapshot, routes Take/Snooze through `ReminderCoordinator`, guards duplicate taps, reports action errors, and auto-finishes after two minutes without applying `Expire` or stopping the sound service.
- Warm, accessible Compose reminder UI shows the exact member/medicine/dosage/note snapshot and the three requested actions.
- Notification success now emits a process-local event-scoped close signal; only the matching open activity finishes, while existing service/notification ownership and cancellation remain event-specific.
- Missing and terminal events finish safely; stale or absent event IDs do not crash the activity.

## Verification

- `./gradlew testDebugUnitTest --tests '*ReminderViewModelTest'` — PASS
- `./gradlew testDebugUnitTest lintDebug compileDebugAndroidTestKotlin assembleDebug assembleRelease` — PASS
- `./gradlew compileDebugAndroidTestKotlin -Pandroid.testInstrumentationRunnerArguments.class=com.carepill.family.reminder.ReminderScreenTest` — PASS
- `connectedDebugAndroidTest` — NOT RUN: no connected devices
- `rg -n 'android.permission.INTERNET' app/src/main/AndroidManifest.xml` — no matches
- `git diff --check` — PASS

The release build retains the existing non-fatal native-symbol stripping notice for `libandroidx.graphics.path.so`. Android test compilation emits only the existing Compose `createComposeRule` deprecation warning.

## Fix round 1

- API 26 now receives legacy `FLAG_SHOW_WHEN_LOCKED` and `FLAG_TURN_SCREEN_ON`; API 27+ keeps the modern window APIs.
- Close signals retain a bounded set of pending event IDs until each matching activity acknowledges its own ID, preserving interleaved events without collector leaks.
- Accepted Take/Snooze invokes an injected Android-free presentation stopper before finishing, so a delayed action still stops its matching service after the two-minute timeout.
- Activity lifecycle observes the retained `isFinished` StateFlow, so recreation finishes immediately even after one-shot effects were consumed.
- Snooze labels consistently use the approved `稍后 5 分钟` and `稍后 10 分钟` text in both Compose and notifications.

Fix-round verification: focused and full unit tests PASS; lint PASS; debug/release packaging PASS; Android-test source compilation PASS; `connectedDebugAndroidTest` NOT RUN because no connected devices; no-INTERNET and diff checks PASS.

## Fix round 2

`ReminderActivity` now maps `isFinished` through `distinctUntilChanged` and uses a local one-shot finish guard. Recreated activities still finish immediately from the retained StateFlow value, while later state emissions cannot call `finish()` repeatedly.
