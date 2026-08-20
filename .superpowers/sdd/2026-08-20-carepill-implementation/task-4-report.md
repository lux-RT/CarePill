# Task 4 Report: Reminder State and Repository

## Files changed

- `app/src/main/java/com/carepill/family/core/schedule/ReminderStateMachine.kt`
- `app/src/main/java/com/carepill/family/data/CarePillRepository.kt`
- `app/src/main/java/com/carepill/family/data/RoomCarePillRepository.kt`
- `app/src/main/java/com/carepill/family/data/local/Daos.kt`
- `app/src/main/java/com/carepill/family/data/local/Entities.kt`
- `app/src/test/java/com/carepill/family/core/schedule/ReminderStateMachineTest.kt`
- `app/src/androidTest/java/com/carepill/family/data/RoomCarePillRepositoryTest.kt`

## TDD evidence

1. Cleanup — `./gradlew clean`
   - `BUILD SUCCESSFUL`; this removed the stale generated state before verification.
2. State-machine RED — `./gradlew testDebugUnitTest --tests '*ReminderStateMachineTest'`
   - Failed at `:app:compileDebugUnitTestKotlin` with unresolved `DefaultReminderStateMachine`, `DoseAction`, `CoordinatorEffect`, and `Transition`. Exit code: 1.
3. State-machine GREEN — `./gradlew testDebugUnitTest --tests '*ReminderStateMachineTest'`
   - `BUILD SUCCESSFUL`. Seven state tests passed.
4. Repository RED — `./gradlew assembleDebugAndroidTest`
   - Failed at `:app:compileDebugAndroidTestKotlin` with unresolved `CarePillRepository` and `RoomCarePillRepository`. Exit code: 1.
5. Repository GREEN compile/package — `./gradlew testDebugUnitTest --tests '*ReminderStateMachineTest' assembleDebugAndroidTest`
   - `BUILD SUCCESSFUL`; the repository instrumentation test compiled and the test APK was packaged.

## Verification

- `./gradlew testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest`: `BUILD SUCCESSFUL`.
  - JVM test XML reports: 21 tests, 0 failures, 0 errors; `ReminderStateMachineTest` has 7 tests.
  - Lint reports 0 errors and 12 existing version/configuration warnings. No lint errors were introduced.
  - Debug APK: `app/build/outputs/apk/debug/app-debug.apk`.
  - Instrumentation APK: `app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk`.
- `jq -e '.database.version == 1 and ([.database.entities[].tableName] | sort == ["dose_events", "medication_plans", "members", "reminder_times"])' app/schemas/com.carepill.family.data.local.CarePillDatabase/1.json`: `true`.
- `unzip -l app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk | rg 'assets/com\\.carepill\\.family\\.data\\.local\\.CarePillDatabase/1\\.json'`: found the v1 schema asset.
- `git diff --check`: exit code 0 with no output.
- Device limitation: `adb devices` could not run because `adb` is not installed on this host. No emulator/device was available, so `RoomCarePillRepositoryTest` was compiled and packaged but not executed.

## Self-review

- The pure state machine accepts only 5- and 10-minute snoozes, writes a new `lastAlertedAt` on every alert, and resets expiry to 30 minutes after that alert.
- Final state actions are idempotent. `PauseToday` is limited to scheduled/snoozed events per the product rule; `ManualRecord` is limited to missed events and preserves missed evidence while storing `manuallyRecordedAt`.
- Final transitions cancel both alarm kinds, stop presentation, and request the next occurrence; snooze cancels expiry and schedules only its replacement alert.
- The repository validates and normalizes plan drafts, encodes weekday sets as stable Monday-to-Sunday bit positions, sorts reminder times, maps entities/snapshots without Android framework calls, derives sorted home occurrences, and keeps events when plans are archived.
- `PlanWithTimes` now includes the related member only to construct `MedicationPlan.memberName`; this does not alter Room schema v1.

## Concerns

- Runtime Room behavior for the new repository test still requires one focused run on an Android emulator or device.
- Existing lint warnings concern deliberately pinned SDK/tool/dependency versions and the pre-existing missing app icon; they are out of Task 4 scope.
