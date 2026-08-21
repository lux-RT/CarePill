# SDD ledger — plan: docs/superpowers/plans/2026-08-20-carepill-implementation.md

- Spec: `docs/superpowers/specs/2026-08-20-carepill-design.md`
- Feature branch: `feature/carepill-android`
- Merge base: `87afaa4`
- Baseline: clean worktree; no Android build files or tests existed before Task 1.

## Preflight: per-task internal consistency

| Task | Tests vs implementation | Files vs later use | Finding |
|---|---|---|---|
| 1 | BuildConfig test follows enabled BuildConfig; SDK pins have shell assertion | Build shell feeds every later task | Clean |
| 2 | Validation and schedule tests match model/calculator signatures | Models feed Tasks 3-14 | Clean; fixture helpers belong in the named test files |
| 3 | In-memory Room test matches entities/DAO transactions | Schema feeds repository and backup | Clean |
| 4 | State tests match DoseAction, CoordinatorEffect, Transition | Repository/state feed coordinator and features | Clean |
| 5 | Fake scheduler tests match coordinator interface | Coordinator feeds alarms, home, reminder UI, recovery | Clean |
| 6 | PendingIntent and permission tests match Android adapters | Android reminder files are extended by Tasks 10 and 14 | Clean |
| 7 | Navigation test matches placeholder destinations and container | CarePillApp is replaced incrementally by feature tasks | Clean |
| 8 | ViewModel/UI tests match approved dynamic weekly form | Editor and member operations feed home/settings | Clean |
| 9 | Sorting/pause tests match home contract | Home warning consumes Task 6 permission health | Clean |
| 10 | Timeout/idempotency tests match reminder UI contract | Extends Task 6 service/manifest without changing timing ownership | Clean |
| 11 | Statistics tests match status semantics | Records depend on Task 4 snapshots/state | Clean |
| 12 | Permission-step test matches staged onboarding | Extends member/settings created earlier | Clean |
| 13 | Codec/atomicity tests match versioned overwrite restore | Extends settings and Room; reconciles via Task 5 | Clean |
| 14 | Overdue tests match approved 30-minute device-off rules | Extends receiver/coordinator from Tasks 5-6 | Clean |
| 15 | Accessibility test matches approved visual constraints | Changes presentation only across completed screens | Clean |
| 16 | Release guard fails safely before secrets exist | Uses completed app and writes docs/scripts only | Clean |
| 17 | Acceptance scenarios cover the signed artifact | No production edit without a reproducing test | Clean |

## Preflight: shared files and interfaces

| Producer task | Consumer task | Shared surface | Finding |
|---|---|---|---|
| 1 | 7 | Application, MainActivity, theme, manifest | Clean |
| 1 | 16 | Gradle signing configuration and `.gitignore` | Clean |
| 2 | 3 | Enums, dates, plan/event models | Clean |
| 2 | 4 | DoseEvent, MedicationPlan, validation types | Clean |
| 2 | 5 | ScheduleCalculator | Clean |
| 3 | 4 | DAOs, entities, database | Clean |
| 3 | 13 | Database tables and exported data | Clean |
| 4 | 5 | CarePillRepository and ReminderStateMachine | Clean |
| 4 | 11 | Dose statuses and manual correction | Clean |
| 5 | 6 | AlarmScheduler, ReminderCoordinator | Clean |
| 5 | 9 | Pause/resume and next occurrence | Clean |
| 5 | 10 | Apply taken/snooze/expiry actions | Clean |
| 5 | 14 | Reconcile-all and causes | Clean |
| 6 | 10 | Reminder service, notification actions, manifest | Clean |
| 6 | 12 | PermissionSnapshot and settings intents | Clean; full-screen absence is notification fallback, not blocking |
| 6 | 14 | SystemEventReceiver | Clean |
| 7 | 8 | Plan editor navigation | Clean |
| 7 | 9 | Home destination | Clean |
| 7 | 11 | Records destination | Clean |
| 7 | 12 | Settings destination | Clean |
| 8 | 12 | MemberEditor and member archive contract | Clean |
| 9 | 11 | CarePillApp bottom navigation | Clean |
| 11 | 12 | CarePillApp bottom navigation | Clean |
| 12 | 13 | SettingsViewModel and SettingsScreen | Clean |
| 8-13 | 15 | All completed feature screens and theme | Clean |
| 16 | 17 | Signed APK process and test matrix | Clean |

## Task execution

- Task 1: started at base `87afaa4990f57caa5c62bd69c9e05ef3392d75d0`; implementer `/root/task1_bootstrap`; brief `task-1-brief.md`; report `task-1-report.md`.
- Task 1: review found two Important issues: Lifecycle was pinned without direct dependencies, and the RED run did not discover/compile `ProjectConfigTest`.
- Task 1: Ruling: Lifecycle 2.11.0 conflicts with the product-mandated `compileSdk = 36`; pin and add Lifecycle 2.9.4 explicitly because the currently compatible dependency graph resolves it. If this is wrong, later lifecycle APIs may require adjustment or an SDK migration.
- Task 1: fix round 1/5 started from `e195624`; original implementer to amend the plan/catalog/dependencies, capture honest retroactive focused RED evidence, rerun verification, append the report, and commit.
- Task 1: fix round 1 completed in `a392b91`; scoped re-review `/root/task1_rereview` returned Clean, both Important findings resolved, fix scope clean.
- Task 1: completed at `a392b91`.
- Task 2: started at base `a392b91`; implementer `/root/task2_models`; brief `task-2-brief.md`; report `task-2-report.md`.
- Task 2: review found one Important issue: the 370-day scan begins at `after`, so a valid plan starting more than 369 days later incorrectly returns null.
- Task 2: Ruling: future start dates are unrestricted by the product design; begin candidate scanning at the later of the local `after` date and `plan.startDate`, retain the bounded 370-day scan for recurrence lookup, and add a regression test.
- Task 2: fix round 1/5 started from `51aa0ad`; original implementer to add RED/GREEN regression evidence, append the report, verify, and commit.
- Task 2: fix round 1 completed in `1e0785f`; scoped re-review `/root/task2_rereview` returned Clean, future-start regression resolved with real RED/GREEN evidence and no scoped regressions.
- Task 2: completed at `1e0785f`.
- Task 3: started at base `1e0785f`; implementer `/root/task3_room`; brief `task-3-brief.md`; report `task-3-report.md`.
- Task 3: review found one Important issue: exported Room schemas are not included in the `androidTest` assets, so `MigrationTestHelper` would fail with a missing v1 JSON at runtime.
- Task 3: Ruling: add `app/schemas` to the androidTest assets source set and verify the packaged test APK contains the exact database schema asset; no broader build changes.
- Task 3: fix round 1/5 started from `163c233`; original implementer to add a packaging regression check, append the report, verify, and commit.
- Task 3: fix round 1 completed in `7bff0a0`; scoped re-review `/root/task3_rereview` returned Clean and verified the APK schema asset byte-for-byte. On-device instrumentation remains deferred because no device/emulator is connected.
- Task 3: completed at `7bff0a0`.
- Shared build note: scoped re-review observed stale duplicate generated dex archives in `app/build`; next implementer should run a standard Gradle clean before verification. This is generated-state contamination, not a source finding.
- Task 4: started at base `7bff0a0`; implementer `/root/task4_repository`; brief `task-4-brief.md`; report `task-4-report.md`.
- Task 4: review found three Important issues: repository instrumentation expectation violates strict-after semantics; plan-time replacement can leave obsolete pending events; Task 5 cannot access stable reminder-time IDs. One Minor noted that `observeHome(now, ...)` captures time once.
- Task 4: Ruling: accept all Important findings. Extend the shared repository surface minimally with stable reminder-time identity and an explicit transactional pending-event replacement/retirement path so Task 5 can cancel old alarms then persist exactly one new future event per stored reminder time without duplicates. Correct the instrumentation expectation and add edit/reconcile-oriented integration coverage. Defer the Minor home-clock refresh to Task 9, whose ViewModel must re-query using a ticker; the Task 4 contract intentionally receives `now`.
- Task 4: fix round 1/5 started from `4692118`; original implementer to update shared interfaces/tests, append the report, verify, and commit.
- Task 4: fix round 1 completed in `90b9dbc`; scoped re-review `/root/task4_rereview` returned Clean. Stable reminder slots, transactional pending replacement, strict-after test correction, history preservation, and repeat-replacement coverage are accepted.
- Task 4: completed at `90b9dbc`.
- Task 5: started at base `90b9dbc`; implementer `/root/task5_coordinator`; brief `task-5-brief.md`; report `task-5-report.md`.
- Task 5: review `/root/task5_review` returned Clean with no findings; 12 coordinator tests independently passed.
- Task 5: completed at `ff75e47`.
- Task 6: started at base `ff75e47`; implementer `/root/task6_android_alarm`; brief `task-6-brief.md`; report `task-6-report.md`.
- Task 6: review found one Critical and five Important issues: concurrent TAKE/EXPIRE lost-update race; stale ALERT can start false presentation; singleton service/constant notification ID breaks simultaneous reminders; async receiver lacks wake-lock handoff; pre-33 disabled notifications are misreported; MediaPlayer failure paths can leak or call invalid states. Minor test gaps cover these paths.
- Task 6: Ruling: accept all findings. Serialize action transitions per event in the application-owned coordinator, return an accepted transition/presentation result so stale/final ALERT cannot present, implement per-event notification/service ownership with service lifetime tied to the active set, add bounded receiver-to-service wake-lock handoff, check NotificationManager/channel state on all supported APIs, and make MediaPlayer allocation/release failure-safe. Add deterministic tests/seams; no Task 10 UI or Task 14 overdue policy expansion.
- Task 6: fix round 1/5 started from `98011e0`; original implementer to fix, append report, verify, and commit.
- Task 6: fix round 1 completed in `33c2f53`; scoped re-review resolved the original Critical and most Important findings but found one new Important stale-stop FGS promotion race and one Minor unbounded event mutex map.
- Task 6: Ruling: accept both. A stale stop action must never create an unpromoted foreground service; gate no-op actions and make the service's empty-owner stop path self-terminating while satisfying foreground-start requirements. Replace the unbounded per-event lock map with a bounded strategy that still prevents same-event races without globally serializing all events.
- Task 6: fix round 2/5 started from `33c2f53`; original implementer to add regression coverage, append report, verify, and commit.
- Task 6: fix round 2 completed in `a92129a`; scoped re-review `/root/task6_rereview2` returned Clean. Stale-stop FGS lifecycle and bounded lock strategy are accepted.
- Task 6: completed at `a92129a`.
- Task 7: started at base `a92129a`; implementer `/root/task7_navigation`; brief `task-7-brief.md`; report `task-7-report.md`.
- Task 7: review `/root/task7_review` returned Clean; single container and navigation shell accepted.
- Task 7: completed at `5b78ee0`.
- Task 8: started at base `5b78ee0`; implementer `/root/task8_plan_editor`; brief `task-8-brief.md`; report `task-8-report.md`.
- Task 8: review found three Important issues (archive plan leaves alarms; new-plan retry duplicates after reconcile failure; member archive leaves active plans/reminders) and two Minor issues (async edit load overwrites user changes; invalid validation normalizes raw input).
- Task 8: Ruling: accept all. Plan archive must reconcile after persistence. New-plan retry must retain the first persisted ID before reconciliation. Member archive repository semantics must transactionally archive the member and active plans and retire replaceable pending events while preserving history; Task 12 will additionally cancel OS alarms/presentation using the affected plan IDs. Protect edit load with explicit loading/dirty behavior and keep raw fields unchanged on validation failure.
- Task 8: fix round 1/5 started from `de91051`; original implementer to add regression tests, append/report, verify, and commit.
- Task 8: fix round 1 completed in `26f2cb7`; scoped re-review `/root/task8_rereview` returned Clean.
- Task 8: completed at `26f2cb7`.
- Task 9: started at base `26f2cb7`; implementer `/root/task9_home`; brief `task-9-brief.md`; report `task-9-report.md`. Includes the Task 4 deferred home-clock ticker ruling.
- Task 9: review found three Important issues (null-occurrence hero, generic instead of reason-specific permission settings, stale captured timezone) and one Minor disabled-switch click-through to editor.
- Task 9: Ruling: accept all. Hero uses first non-null occurrence; permission CTA routes by current reason with safe fallback; zone is dynamically refreshed and shared with formatting; card edit is disabled/guarded during pause operations. Add deterministic tests.
- Task 9: fix round 1/5 started from `6f6cd37`; original implementer to fix, report, verify, and commit.
- Task 9: fix round 1 completed in `3d0d6a9`; scoped re-review `/root/task9_rereview` returned Clean.
- Task 9: completed at `3d0d6a9`.
- Task 10: started at base `3d0d6a9`; implementer `/root/task10_reminder_ui`; brief `task-10-brief.md`; report `task-10-report.md`.
- Task 10: review found two Important issues (API 26 lock-screen flags absent; single latest close signal loses simultaneous-event closes) and three Minor issues (timeout/action race may not stop service; configuration-change finish effect can be lost; snooze copy missing spaces).
- Task 10: Ruling: accept all. Add API26 flags; make close signals durable per event until acknowledged; make accepted actions stop presentation independently of Activity finish timing; expose retained finished state for recreated Activity; use approved spaced labels. Add interleaving/race tests.
- Task 10: fix round 1/5 started from `ed4f4a8`; original implementer to fix, report, verify, and commit.
- Task 10: fix round 1 completed in `e6aa979`; scoped re-review resolved requested items but found one new Minor duplicate `finish()` on later state updates after `isFinished=true`.
- Task 10: Ruling: accept. Observe only distinct `isFinished` changes or add an Activity-local one-shot guard; retain recreation behavior.
- Task 10: fix round 2/5 started from `e6aa979`; original implementer to add focused coverage, verify, and commit.
- Task 10: fix round 2 completed in `f350bff`; scoped re-review `/root/task10_rereview2` returned Clean.
- Task 10: completed at `f350bff`.
- Task 11: started at base `f350bff`; implementer `/root/task11_records`; brief `task-11-brief.md`; report `task-11-report.md`.
- Task 11: review found one Important stale production timezone default and one Minor stuck correction dialog if the event changes/disappears.
- Task 11: Ruling: accept both. Production defaults dynamically call `ZoneId.systemDefault()`; invalidated correction targets clear the dialog and operation state. Add tests.
- Task 11: fix round 1/5 started from `5552ed4`; original implementer to fix, verify, report, and commit.
- Task 11: fix round 1 completed in `3a310dc`; scoped re-review `/root/task11_rereview` returned Clean.
- Task 11: completed at `3a310dc`.
- Task 12: started at base `3a310dc`; implementer `/root/task12_settings`; brief `task-12-brief.md`; report `task-12-report.md`.
- Task 12: fix round 1 started at base `c995cc3`; accepted ruling: finalize RINGING member events as `PAUSED_TODAY` while stopping presentation, restore active alarms after pre-commit archive failures, expose post-commit rebuild warnings, and route first launch through staged permission onboarding when any capability is missing.
- Task 12: review found two Important archive issues (RINGING presentation/expiry can persist forever; partial failure after cancellations leaves active plans unscheduled) and one Minor missing first-launch onboarding route.
- Task 12: Ruling: accept all. `stopPlan` must cancel alarms, close matching service/activity, and finalize a RINGING event as non-missed paused/cancelled history through the state machine; application wiring injects the Android presentation stopper. Archive failure before Room commit must best-effort `reconcileAll` to restore active reminders. After commit, reconcile remaining plans and report partial rebuild separately. App start routes to staged onboarding whenever required capabilities are missing, before Home, with completion navigation and existing direct-setting fallbacks.
- Task 12: fix round 1/5 started from `c995cc3`; original implementer to add tests, verify, report, and commit.
- Task 12: fix round 1 completed in `2e7ba30`; scoped re-review `/root/task12_rereview` returned Clean.
- Task 12: completed at `2e7ba30`.
- Task 13: started at base `2e7ba30`; implementer `/root/task13_backup`; brief `task-13-brief.md`; report `task-13-report.md`.
- Task 13: review found one Critical lifecycle bug (permission refresh erases restore preview), eight Important backup/restore issues (post-commit error honesty, future-version classification, debug exception privacy flag, incomplete domain validation, export/import size mismatch, URI lost on configuration, missing internal temporary snapshot, restore/coordinator concurrency race), and test gaps.
- Task 13: Ruling: accept all findings. Permission refresh updates only permission fields. Parse root version before strict v1 decode and explicitly disable debug exception context. Add bounded, state-consistent domain validation and make successful export always importable under the same size limit. Move pending restore URI into ViewModel lifecycle state. Create/clean an internal pre-restore snapshot. Introduce one application-scoped reminder operation gate shared by coordinator and restore, refactoring nested coordinator calls to avoid non-reentrant deadlock; capture old IDs inside the gated transaction. Treat all post-commit side-effect failures as restored-with-warning while rethrowing coroutine cancellation. Add fault/concurrency/canonical tests; no schema change.
- Task 13: fix round 1/5 started from `c93b9e5`; original implementer to fix, report, verify, and commit.
- Task 13: fix round 1 partially completed in `1bb5a69`: lifecycle preview, ViewModel URI, version/privacy/validation, size bound, temp snapshot, and post-commit warning fixes landed. Shared coordinator/restore operation gate and expanded concurrency/fault coverage remain unresolved; implementer left an untracked gate prototype.
- Task 13: fix round 2/5 started from `1bb5a69`; original implementer must complete the gate/refactor/tests, incorporate or replace its prototype, run full verification, and commit.
- Task 13: fix round 2 completed in `aefe1e0`: shared gate/refactor landed and full build passed, but deterministic concurrency/fault/canonical/size test expansion remains outstanding.
- Task 13: fix round 3/5 started from `aefe1e0`; original implementer to add the missing tests, fix any failures they expose, verify, and commit.
- Task 13: fix round 3 completed in `194b919`: codec invariants/canonical ordering and a primitive gate blocking test landed. Exact size boundary, post-clear rollback/temp lifecycle/post-commit fault/RESTORE-cause instrumentation, and coordinator-specific interleaving remain outstanding.
- Task 13: fix round 4/5 started from `194b919`; per SDD escalation, a fresh scoped fix agent will complete only the remaining test seams/coverage and fix any exposed defects.
- Task 13: fix round 4 agent `/root/task13_fix4_tests` assigned remaining boundary, fault, temp-lifecycle, RESTORE-cause, and coordinator-gate integration coverage.
- Task 13: fix round 4 completed in `278cce7`; final scoped re-review found five Important issues: optional dosage rejected and arbitrary unequally-enforced text maxima; remaining event/date invariants; rollback snapshot not guaranteed app-private and delete failure ignored; ViewModel swallows cancellation and warning copy is inaccurate; privacy/export-location/exported-at UI information missing.
- Task 13: Ruling: accept all. Optional dosage/note remain valid; required names stay nonblank and global payload/count bounds provide resource limits. Enforce production-compatible status/cross-reference invariants and the UI-supported date range. Use injected app cache directory/temp-store, verify deletion, and surface a typed cleanup warning after committed restore. ViewModel rethrows cancellation and renders warning causes honestly. Settings shows health-data privacy text, export success/location display, and preview export time.
- Task 13: fix round 5/5 started from `278cce7`; fresh final fix agent must resolve all remaining findings and obtain a clean re-review.
- Task 13: fix round 5 implementation `a7b02c8` resolved all but one final-review Important boundary: the UTC timestamp cap excludes valid `2100-12-31` local reminders in negative-offset zones. Round 5 continues with a surgical bound correction and regression test; no other finding remains.
- Task 13: round 5 boundary correction completed in `ca89685`; independent `/root/task13_boundary_review` returned Clean. Full Task 13 accepted with device-only Room/SAF runtime execution deferred.
- Task 13: completed at `ca89685`.
- Shared build note: final reviewer observed another stale generated duplicate resource under `app/build`; next implementer must run `./gradlew clean` before verification.
- Task 14: started at base `ca89685`; implementer `/root/task14_reconciliation`; brief `task-14-brief.md`; report `task-14-report.md`.
- Task 14: review found one Important duplicate-live-event issue: multiple unexpired RINGING rows for one reminder slot are all kept/rescheduled, reachable from restore, violating one-active-event-per-slot.
- Task 14: Ruling: for each slot deterministically keep only the newest unexpired RINGING event (latest `lastAlertedAt`, then ID); transition other live duplicates to `UNABLE_TO_NOTIFY(SCHEDULING_ERROR)`, cancel their alarms/presentation, preserve history, and add RESTORE/repeated reconcile coverage.
- Task 14: fix round 1/5 started from `f2176bc`; original implementer to fix, verify, report, and commit.
- Task 14: fix round 1 completed in `6060d84`; scoped re-review `/root/task14_rereview` returned Clean.
- Task 14: completed at `6060d84`.
- Task 15: started at base `6060d84`; implementer `/root/task15_visual_a11y`; brief `task-15-brief.md`; report `task-15-report.md`.
- Task 15: review found one Important missing repair CTA for `UNABLE_TO_NOTIFY`, and three Minor accessibility/coverage issues: normal statuses styled as errors, duplicate StatusLabel spoken semantics, and large-font/narrow coverage limited to Reminder.
- Task 15: Ruling: accept all. Add reason-aware repair navigation from records (permission settings for permission causes, device help for device/scheduling causes). Add explicit success/warning/neutral/error status tones and single spoken label semantics. Expand 320dp/fontScale2 long-content instrumentation coverage across Home, Plan Editor, Records, Settings/onboarding including switches/dialogs/chips/month controls/repair action, with real image capture or layout assertions.
- Task 15: fix round 1/5 started from `9fc8af1`; original implementer to fix, verify, report, and commit.
- Task 15: fix round 1 completed in `ff76730`; scoped re-review resolved production findings but found one Minor evidence gap: large-font test uses a synthetic fixture rather than actual Home/Plan/Records/Settings screens.
- Task 15: Ruling: replace/supplement the fixture with real screen composables and real ViewModels/fakes at 320dp/fontScale2, exercising requested controls/dialogs and capturing roots; no production behavior change unless a real layout defect is exposed.
- Task 15: fix round 2/5 started from `ff76730`; original implementer to fix tests, verify, and commit.
- Task 15: fix round 2 completed in `fbe0421`; actual-screen coverage landed, but re-review found one Minor interaction-evidence gap: named controls are asserted rather than clicked, and archive dialog is not captured after opening.
- Task 15: Ruling: exercise pause switch, time removal/weekly control, records repair CTA, and capture the displayed archive dialog using real screen fakes; no production changes.
- Task 15: fix round 3/5 started from `fbe0421`; original implementer to finish tests and commit.
- Task 15: fix round 3 completed in `5ba6500`; scoped re-review `/root/task15_rereview3` returned Clean.
- Task 15: completed at `5ba6500`.
- Task 16: started at base `5ba6500`; implementer `/root/task16_release`; brief `task-16-brief.md`; report `task-16-report.md`.
- Task 16: review found one Important release-blocking mismatch: shell preflight uses first duplicate property while Gradle uses last, so guard can inspect one keystore and sign with another.
- Task 16: Ruling: remove independent shell value parsing; make Gradle the single authoritative parser/validator and reject duplicate, malformed, unknown, missing, blank properties and missing keystore without printing secrets. Script only checks config presence, invokes build, verifies signature, then hashes. Document exact behavior and test duplicate rejection.
- Task 16: fix round 1/5 started from `49e955c`; original implementer to fix, verify, report, and commit.
- Task 16: fix round 1 completed in `d2c1a03`; scoped re-review `/root/task16_rereview` returned Clean.
- Task 16: completed at `d2c1a03`.
- Task 17: started at base `d2c1a03`; implementer `/root/task17_acceptance`; brief `task-17-brief.md`; report/evidence `docs/ACCEPTANCE.md` and `docs/TEST-MATRIX.md`.
- Task 17: acceptance repair resolved 14 initial connected-test failures with a debug-only non-exported test activity/start-destination seam and focused fixture/semantic fixes; focused groups passed 5/5 and 10/10, then `connectedDebugAndroidTest` passed 40/40 on `Medium_Phone_API_36.1` (API 36).
- Task 17: final `check-release.sh` passed; signed `dist/CarePill-1.0.0.apk` SHA-256 `d47edc2d661fa49a9615889bb20ccf20f788e6093054b09b50a45548b35df67c`, certificate SHA-256 `35f628a5504d066eb63852e23b466b01d43b8c0a30083adfeb85126e3fe5c3a1`; installed final Release was pulled and byte-compared. Temporary Alice emulator data was later removed by the debug test runner, so no uninstall/reinstall or backup-restore preservation claim is made.
- Task 16: fix round 1 implementation completed with strict Gradle-owned keystore parsing, guard simplification, release documentation, and temporary invalid/valid fixture verification; report `task-16-report.md`.
- Task 13: fix round 5 completed pending final scoped review: optional text and full production status invariants, private snapshot cleanup warnings, cancellation-safe settings handling, export/preview privacy information, picker-aligned dates, and focused regression coverage landed. Full clean test/lint/debug/release verification passed; Android tests compiled without an attached device.
- Task 13: final scoped correction completed: timestamp validation now accepts all nonnegative Instants so supported local `2100-12-31` reminders survive every ZoneId offset; plan dates remain bounded to 1900-2100. Los Angeles boundary and post-range rejection coverage passed with the full JVM unit suite.
- Task 17: independent final review of `4931fa1..1b9ed48` returned Clean; release manifest/APK exclude the debug-only non-exported test activity, permission onboarding remains authoritative, and acceptance evidence is internally consistent.
- Task 17: completed at `1b9ed48` pending branch integration choice.
