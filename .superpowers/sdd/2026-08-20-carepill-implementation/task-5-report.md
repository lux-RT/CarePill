# Task 5 Report: Coordinate Future Medication Events

## Files changed

- `app/src/main/java/com/carepill/family/reminder/AlarmScheduler.kt`
- `app/src/main/java/com/carepill/family/reminder/ReminderCoordinator.kt`
- `app/src/test/java/com/carepill/family/reminder/ReminderCoordinatorTest.kt`

## TDD evidence

1. Coordinator RED — `./gradlew testDebugUnitTest --tests '*ReminderCoordinatorTest'`
   - Failed at `:app:compileDebugUnitTestKotlin` with unresolved `ReminderCoordinator`, `DefaultReminderCoordinator`, `AlarmScheduler`, `ScheduleResult`, and `ReconcileCause`. This was the expected missing-Task-5 failure.
2. First implementation run
   - Kotlin compilation exposed two invalid suspend function references in the new coordinator. They were corrected before behavior verification.
3. Snooze regression RED — `./gradlew testDebugUnitTest --tests '*ReminderCoordinatorTest'`
   - Failed only at `snooze_schedules_its_new_alert_time_not_the_original_scheduled_time`: the scheduler received the event's original time rather than the state-machine effect's new time.
4. Coordinator GREEN — `./gradlew testDebugUnitTest --tests '*ReminderCoordinatorTest'`
   - `BUILD SUCCESSFUL`; 12 fake-based coordinator tests passed.

## Implementation

- `AlarmScheduler` owns alert/expiry scheduling and cancellation and reports unavailable exact/notification scheduling through `ScheduleResult`.
- Reconciliation cancels both alarm kinds for old `SCHEDULED`/`SNOOZED` events before `replacePendingEvents`; `RINGING` and terminal history are not replaced.
- It creates one unsaved `SCHEDULED` event for every persisted `ReminderTimeSlot`, uses that stable non-null slot ID, and snapshots plan display data into the event.
- Repeated reconciliation replaces only replaceable events, so it cannot accumulate duplicate current events.
- State-machine transitions are saved before their effects run. Alert, snooze, take, expire, pause, and unavailable paths all use the same effect runner.
- An unavailable alert/expiry is persisted as `UNABLE_TO_NOTIFY` with its reason. The coordinator saves the following occurrence without immediately scheduling it again, avoiding recursive failure/duplicate creation until a later reconciliation after permissions/system state change.
- Pausing stores `pausedDate`, finalizes only scheduled/snoozed events as `PAUSED_TODAY`, cancels their alert and expiry alarms, retains ringing history, and rebuilds next valid occurrences. Resume clears the date and rebuilds from the supplied clock.
- `reconcileAll` processes only active plans in ascending plan-ID order. `ReconcileCause` is retained for Task 14's cause-specific overdue behavior.

## Verification

- `./gradlew testDebugUnitTest --tests '*ReminderCoordinatorTest'`: `BUILD SUCCESSFUL`; 12 coordinator tests, 0 failures, 0 errors.
- `./gradlew testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest`: `BUILD SUCCESSFUL`.
  - JVM XML reports 33 tests, 0 failures, 0 errors; coordinator coverage is 12 tests.
  - Lint completed with no errors.
  - Debug APK: `app/build/outputs/apk/debug/app-debug.apk`.
  - Instrumentation APK: `app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk`.
- Room schema check: `jq -e '.database.version == 1 and ([.database.entities[].tableName] | sort == ["dose_events", "medication_plans", "members", "reminder_times"])' app/schemas/com.carepill.family.data.local.CarePillDatabase/1.json` returned `true`; Task 5 makes no schema change.
- The instrumentation APK contains `assets/com.carepill.family.data.local.CarePillDatabase/1.json`.
- `git diff --check`: exit code 0; no schema-file diff.
- `./gradlew connectedDebugAndroidTest --console=plain` compiled and packaged the instrumentation APK but failed at execution with `DeviceException: No connected devices!`.

## Self-review

- Tests cover per-slot creation and snapshots, repeated reconciliation, edit-style stale scheduled/snoozed cleanup, ringing history preservation, empty/archived plans, pause/resume, unavailable scheduling without recursion, transition persistence ordering, alert/snooze/take/expire effects, and deterministic active-plan reconciliation.
- The coordinator does not interpret full-screen presentation effects; Task 6/10 owns that Android service/activity behavior. It intentionally keeps `StopPresentation` as a no-op at this abstraction boundary.
- The strict schedule-calculator rule means an occurrence exactly equal to `now` is already due, so a normal reconcile builds the next strictly future occurrence; Task 14 owns boot-time overdue/immediate-alert policy.

## Concerns

- No Android device or emulator is connected on this host, so instrumentation tests were compiled and packaged but could not execute.
- Task 14 still needs to add cause-specific overdue handling (within-30-minute boot alert and over-30-minute `DEVICE_OFF` transitions); this Task 5 coordinator intentionally leaves its `ReconcileCause` parameter policy-neutral.
