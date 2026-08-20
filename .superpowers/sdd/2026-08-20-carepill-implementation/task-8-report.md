# Task 8 fix round 1 report

Fixed all ruling findings from `de91051`:

- Plan archive now reconciles the archived plan before emitting `Close`; reconciliation failure leaves the editor open.
- A newly inserted plan ID is retained before reconciliation, so retry updates the same plan instead of inserting a duplicate.
- Member archive is a Room transaction that archives the member and active plans, removes only `SCHEDULED`/`SNOOZED` events, and preserves `RINGING`/final event history and snapshots. Active/home/recent-plan queries exclude archived members.
- Edit loading has explicit `isLoading`/`isDirty` state, prevents Save/archive during load, and does not overwrite a quick user edit.
- Invalid validation keeps raw medicine/dosage/note fields; normalization remains in the persistence payload.

## Verification

- `./gradlew testDebugUnitTest --tests '*PlanEditorViewModelTest'` — PASS (13 tests)
- `./gradlew clean` — PASS before full verification
- `./gradlew testDebugUnitTest` — PASS (full debug unit suite)
- `./gradlew compileDebugAndroidTestKotlin` — PASS
- `./gradlew lintDebug` — PASS
- `./gradlew assembleDebug assembleRelease` — PASS
- `./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease compileDebugAndroidTestKotlin --offline` — PASS (after clean build)
- `./gradlew connectedDebugAndroidTest` — BLOCKED: no connected devices
- `git diff --check` — PASS

The Room member-archive integration test is compiled into the instrumentation APK but cannot execute without a device/emulator in this environment.
