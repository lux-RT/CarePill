# Task 14: System reminder reconciliation

Implemented deterministic recovery after boot, wall-clock/time-zone changes, exact-alarm permission changes, and restore. Recovery keeps one active event per reminder slot while retaining history, preserves absolute snooze deadlines, reconciles ringing expiry from actual alert time, and records cause-specific unable reasons. System broadcasts map only supported protected actions and finish asynchronously.

Round 1 fix: RESTORE can contain legacy duplicate unexpired `RINGING` rows for the same reminder time. Reconciliation now retains the newest `lastAlertedAt` row (highest ID breaks a tie), finalizes every losing row as `UNABLE_TO_NOTIFY(SCHEDULING_ERROR)`, cancels its alarms, and stops its matching presentation without recursively reconciling during the cleanup. Rows without a reminder-time ID remain independently handled so unrelated history is not collapsed. The backup codec was left backward-compatible: existing restore input is repaired deterministically rather than rejected solely for this legacy active-state inconsistency.

Verification: clean build, focused reconciliation/coordinator tests, full unit tests, lint, debug/release builds, receiver instrumentation compilation, manifest no-INTERNET check, Room-schema check, and diff check were run. Instrumentation execution requires a connected device.
