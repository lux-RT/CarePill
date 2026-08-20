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

## Fix round 1: repository reconciliation contract

### Root cause and scope

- `ScheduleCalculator.nextOccurrence` intentionally requires `candidate > after`, but the repository instrumentation test used `after` at exactly local 08:00 and expected the 08:00 occurrence.
- `CarePillRepository` exposed only plan-level `LocalTime` values. It did not expose persisted `reminder_times.id` values, and it had no atomic way to remove obsolete untriggered events before storing a plan's newly reconciled events.

### TDD evidence

1. RED — `./gradlew assembleDebugAndroidTest`
   - Failed at `:app:compileDebugAndroidTestKotlin` with unresolved `ReminderTimeSlot`, `reminderTimeSlots`, and `replacePendingEvents`. Exit code: 1.
2. GREEN compile/package — `./gradlew assembleDebugAndroidTest`
   - `BUILD SUCCESSFUL` after adding the stable slot value and transactional replacement implementation. The first GREEN compile exposed an invalid suspend function reference in the DAO; replacing it with the equivalent inline lambda restored compilation before the successful run.

### Implementation

- The 08:00 home test now queries one minute before 08:00, consistent with strict-after schedule semantics.
- `ReminderTimeSlot(id, planId, time)` and `reminderTimeSlots(planId)` provide Task 5 the stored identity required by alarm/event ownership.
- `replacePendingEvents(planId, events)` runs in a Room transaction. It accepts only unsaved `SCHEDULED` events owned by the plan, requires each to carry a unique non-null stored reminder-time ID, deletes only old `SCHEDULED`/`SNOOZED` events, then returns the newly persisted events with generated IDs.
- `RINGING` and every final status are retained. The caller's documented responsibility is to cancel old `SCHEDULED`/`SNOOZED` alarms before calling the replacement method.
- Integration coverage compiles for plan-time edits that replace old pending events, preserve ringing/final history, retain stable new reminder-time IDs, and prevent duplicates across repeated replacement calls.

### Verification

- `./gradlew clean && ./gradlew testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest`: `BUILD SUCCESSFUL`.
  - JVM XML: 21 tests, 0 failures, 0 errors.
  - Lint: 0 errors, 12 existing warnings.
- Schema check with `jq`: `true`; no Room schema changed because this fix adds DAO queries/transactions only.
- Packaged instrumentation APK contains `assets/com.carepill.family.data.local.CarePillDatabase/1.json`.
- `git diff --check`: exit code 0 with no output.

### Concerns

- `adb` is unavailable on this host, so the updated Room integration tests were compiled and packaged but not executed on a device or emulator.
- Task 9 owns home-clock refresh; this fix deliberately leaves `observeHome(now, zoneId)` unchanged.
