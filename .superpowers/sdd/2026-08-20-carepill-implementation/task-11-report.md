# Task 11 report: medication history and correction

## Delivered

- Added `RecordsViewModel` and `RecordsUiState` with exact half-open month ranges computed in the current device zone.
- Added month navigation, member filtering, dynamic zone refresh, archived-member options, and the two required statistics.
- Counts treat `TAKEN` and `MANUALLY_RECORDED` as taken; only `MISSED` as missed. `PAUSED_TODAY` and `UNABLE_TO_NOTIFY` are excluded from missed.
- Added snapshot-preserving rows, Chinese status/reason labels, local scheduled time, confirmation/manual correction time, and unable reason display.
- Added confirmation-dialog correction flow through `ReminderCoordinator.apply(DoseAction.ManualRecord)`, with duplicate/error guards and refresh on success.
- Wired the records destination to the real screen and ViewModel.
- Added focused unit tests and a route-level Compose instrumentation test.

## Verification

- `./gradlew testDebugUnitTest --offline` — PASS (85 tests).
- `./gradlew lintDebug --offline` — PASS (existing project warnings only).
- `./gradlew assembleDebug assembleRelease --offline` — PASS.
- `./gradlew compileDebugAndroidTestKotlin --offline` — PASS.
- `./gradlew connectedDebugAndroidTest ... --offline` — not runnable: `No connected devices!`.
- Instrumentation tests were not run because no Android device/emulator is available in this environment.

## Notes

- `CarePillRepository.observeAllMembers()` defaults to the existing active-member stream for compatibility; Room overrides it to include archived members for history filtering.

## Round 1 fix

- Default `zoneProvider` now reads `ZoneId.systemDefault()` at call time rather than capturing `clock.zone`; tests can still inject a provider.
- Confirming a stale, missing, or no-longer-missed event now closes the correction dialog, clears pending state, and exposes a concise error.
- Added regression coverage for the production zone seam and stale correction state.

Round 1 verification:

- `./gradlew testDebugUnitTest --offline` — PASS (87 tests).
- `./gradlew lintDebug --offline` — PASS.
- `./gradlew assembleDebug --offline` — PASS.
- `./gradlew assembleRelease --offline` — PASS.
- `./gradlew compileDebugAndroidTestKotlin --offline` — PASS.
- `./gradlew connectedDebugAndroidTest ... --offline` — not runnable: `No connected devices!`.
- `git diff --check` — PASS.
