# Task 13 backup restore verification

Round 3 adds deterministic JVM coverage for operation-gate blocking and strict codec canonical ordering/version/domain validation. Android Room coverage remains in `BackupManagerTest` and is compiled when no device is available.

Round 5 closes the final scoped review findings: codec validation now accepts optional dosage/note while enforcing bounded collections, required names, 1900-2100 dates, status-only fields, and plan/reminder relationships; the plan editor enforces the same date range. Restore snapshots now use AppContainer's private cache subdirectory through an injected store and return typed warnings for alarm cleanup, presentation cleanup, reconcile, and temporary-file cleanup. Settings reports the actual warning causes, rethrows cancellation, displays export location, and warns about health-data privacy; restore preview displays the local export time and counts.

Verification on 2026-08-21: `./gradlew clean testDebugUnitTest compileDebugAndroidTestKotlin lintDebug assembleDebug assembleRelease` completed successfully. `git diff --check` was clean; no Room schema files changed; the manifest contains no `android.permission.INTERNET` permission. Android instrumentation tests were compiled only because no device/emulator was attached.

Final boundary correction: removed the arbitrary UTC timestamp ceiling because it rejected valid max-date reminders in negative-offset zones. The 1900-2100 local plan-date validation remains authoritative. Added a Los Angeles `2100-12-31 23:59` encode/decode regression and an explicit `2101-01-01` plan rejection. Focused codec and full JVM unit suites pass.
