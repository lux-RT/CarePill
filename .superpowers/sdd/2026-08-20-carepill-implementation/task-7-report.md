# Task 7 report: manual DI and navigation shell

## Delivered

- Added the single application-scoped `AppContainer` for the Room database, repository, alarm scheduler, notification controller, and reminder coordinator.
- Kept `CarePillApplication.reminderCoordinator` as a receiver-compatible accessor, delegating to the container without creating a second coordinator.
- Updated `ReminderService` to consume the container's single `NotificationController`; presentation ownership and wake-lock behavior remain in their existing owners.
- Added `Destination` routes for `Home`, `Records`, `Settings`, and `PlanEditor(planId?)`.
- Added a single-`NavHostController` Compose navigation shell with bottom tabs 首页/记录/设置, final placeholder headings 服药记录 and 提醒权限, warm existing theme, and bottom-bar hiding for Plan Editor routes.
- Added pure JVM route tests and the requested Compose `NavigationTest`.

## TDD evidence

- RED: `./gradlew :app:testDebugUnitTest --tests '*DestinationTest'` failed at test compilation with unresolved `Destination` references before production navigation code existed.
- GREEN: the same focused test passed after implementation; `:app:compileDebugAndroidTestKotlin` also passed.

## Verification

- `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease` — passed.
- `./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.carepill.family.app.NavigationTest` — Android test APK compiled and packaged, but execution was unavailable because no connected devices were present.
- Manifest check — no `android.permission.INTERNET` declaration.
- `git diff --check` — passed.

## Concern

Instrumentation execution still needs an emulator or connected Android device. The navigation test is ready to run in that environment.
