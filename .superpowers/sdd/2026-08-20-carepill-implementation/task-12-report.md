# Task 12 report

Implemented settings, staged permission onboarding, device help, member management, and operational member archiving.

## Behavior

- Permission onboarding exposes live notification, exact-alarm, and full-screen status.
- The next missing capability is selected in priority order: notifications, exact alarms, then full-screen intent.
- Each step explains why it is needed before the action. Android 13+ requests `POST_NOTIFICATIONS` at runtime; exact-alarm and full-screen actions use the existing direct settings targets with app-details fallback.
- Settings re-reads `PermissionSnapshot` on lifecycle `ON_RESUME`, so returning from system settings never assumes a grant.
- Device help gives generic Android checks and only shows the Redmi/Xiaomi note when the installed manufacturer identifies as Xiaomi/Redmi/POCO. Wording tells users to follow options actually present on their device.
- Settings member archive confirmation says: `归档后将停止未来提醒，但历史记录会保留。`
- Member archive captures active plan ids, cancels every pending plan event's alert and expiry registrations before the Room archive transaction, then reconciles remaining active plans. RINGING/final event history remains repository-owned.

## TDD evidence

- RED: `./gradlew testDebugUnitTest --tests '*SettingsViewModelTest'` failed because `PermissionStep`, `SettingsViewModel`, `activePlanIdsForMember`, and `stopPlan` were unresolved.
- GREEN: the focused settings suite passes after the minimal implementation, including priority, resume refresh, archive cancellation order, reconciliation, duplicate guard behavior, and failure behavior.

## Verification

- `./gradlew clean testDebugUnitTest lintDebug assembleDebug assembleRelease compileDebugAndroidTestKotlin --offline` — PASS
- `./gradlew connectedDebugAndroidTest --offline` — BLOCKED: no connected devices
- `git diff --check` — PASS
- manifest INTERNET check — PASS

Warnings are pre-existing/deprecation warnings and Compose test API deprecations; lint exits successfully.

## Fix round 1

- `ReminderStateMachine` now permits `PauseToday` for RINGING events, producing final `PAUSED_TODAY` history. Coordinator `stopPlan` cancels alert and expiry registrations, persists that final transition, and calls the existing injected `ReminderPresentationStopper`; `AppContainer` wires this to `ReminderService.stop`.
- Settings archive tracks the transaction boundary. Stop/archive failures trigger best-effort `reconcileAll` with `ZoneId.systemDefault()` while retaining the original error. After a committed archive, a reconcile failure produces an actionable non-rollback warning instead of pretending the member was restored.
- Added `permission_onboarding` as the first-launch route whenever any permission is missing. The reusable permission host handles staged actions, runtime notification request, lifecycle resume refresh, and navigates to Home only after the snapshot is complete. Healthy installs start directly at Home and the onboarding route hides the bottom bar.

### Fix verification

- `./gradlew testDebugUnitTest --tests '*SettingsViewModelTest' --tests '*ReminderStateMachineTest' --tests '*ReminderCoordinatorTest'` — PASS
- `./gradlew testDebugUnitTest compileDebugAndroidTestKotlin` — PASS
- `./gradlew clean testDebugUnitTest lintDebug assembleDebug assembleRelease compileDebugAndroidTestKotlin --offline` — PASS
- `./gradlew connectedDebugAndroidTest --offline` — BLOCKED: no connected devices
- `git diff --check` and manifest INTERNET check — PASS
