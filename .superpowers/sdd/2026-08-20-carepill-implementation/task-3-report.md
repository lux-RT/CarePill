# Task 3 Report: Local Medication Room Database

## Files changed

- `app/build.gradle.kts`
- `app/src/main/java/com/carepill/family/data/local/Entities.kt`
- `app/src/main/java/com/carepill/family/data/local/Converters.kt`
- `app/src/main/java/com/carepill/family/data/local/Daos.kt`
- `app/src/main/java/com/carepill/family/data/local/CarePillDatabase.kt`
- `app/src/androidTest/java/com/carepill/family/data/local/CarePillDatabaseTest.kt`
- `app/src/androidTest/java/com/carepill/family/data/local/MigrationTest.kt`
- `app/schemas/.gitkeep`
- `app/schemas/com.carepill.family.data.local.CarePillDatabase/1.json`

## TDD evidence

1. RED environment attempt — `./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.carepill.family.data.local.CarePillDatabaseTest`
   - Did not reach compilation because the workspace has no `sdk.dir` and `ANDROID_HOME` was unset. Gradle reported: `SDK location not found. Define a valid SDK location with an ANDROID_HOME environment variable or by setting the sdk.dir path ...`.
2. RED — `ANDROID_HOME=/Users/lh/Library/Android/sdk ./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.carepill.family.data.local.CarePillDatabaseTest`
   - Failed at `:app:compileDebugAndroidTestKotlin` with unresolved `CarePillDatabase`, `MemberEntity`, `MedicationPlanEntity`, `DoseEventEntity`, and DAO accessors. This is the expected pre-implementation failure. Exit code: 1.
3. GREEN compile/package — `ANDROID_HOME=/Users/lh/Library/Android/sdk ./gradlew assembleDebugAndroidTest`
   - `BUILD SUCCESSFUL`. The relationship/snapshot test and v1 schema verification test compiled and the instrumentation APK was packaged.

## Verification

- Device availability: `/Users/lh/Library/Android/sdk/platform-tools/adb devices -l` completed after starting adb and returned an empty device list. No connected device or emulator was available, so neither focused connected test nor the package-scoped connected test was run.
- `ANDROID_HOME=/Users/lh/Library/Android/sdk ./gradlew assembleDebugAndroidTest`: `BUILD SUCCESSFUL`.
- `ANDROID_HOME=/Users/lh/Library/Android/sdk ./gradlew testDebugUnitTest lintDebug assembleDebug`: `BUILD SUCCESSFUL`.
  - JVM XML results: 14 tests, 0 failures, 0 errors.
- `jq -e '.database.version == 1 and ([.database.entities[].tableName] | sort == ["dose_events", "medication_plans", "members", "reminder_times"])' app/schemas/com.carepill.family.data.local.CarePillDatabase/1.json`: `true`.
- `git diff --check`: exit code 0 with no output.
- Final pre-commit matrix — `ANDROID_HOME=/Users/lh/Library/Android/sdk ./gradlew testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest`: `BUILD SUCCESSFUL`; schema check returned `true` and `git diff --cached --check` returned no output.

## Self-review

- `CarePillDatabase` is version 1, exports its schema through KSP to `app/schemas`, and exposes four DAOs.
- IDs are auto-generated primary keys; query/foreign-key columns have explicit indices. Reminder times enforce a unique `(planId, hour, minute)` constraint.
- Weekdays are persisted as the specified `Int` bit mask. `Instant` fields use epoch-millisecond converters; dates and model enums have explicit converters.
- Plans are archived instead of deleted. If a plan or reminder time is ever physically removed (for example during a future restore workflow), its nullable event foreign keys use `SET NULL`; dose events cannot be cascade-deleted and retain all four snapshots.
- Plan create/replace operations are `@Transaction` multi-table writes. The migration test deliberately verifies only schema v1 creation; no speculative future migration was added.

## Concerns

- Runtime Room behavior is compile/package-verified only because no Android device/emulator was connected. The focused `CarePillDatabaseTest` and `MigrationTest` must be run on a device or emulator before release.

## Fix round 1: package the schema for MigrationTestHelper

### Root cause

`ksp { arg("room.schemaLocation", "$projectDir/schemas") }` exports the v1 JSON to the source tree, but it does not make that directory an `androidTest` asset source. `MigrationTestHelper` resolves the schema through instrumentation assets, so the test APK must contain `assets/com.carepill.family.data.local.CarePillDatabase/1.json`.

### RED/GREEN evidence

1. RED — inspected the pre-fix APK produced from `163c233` with `unzip -l app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk`.
   - The exact target asset was absent. The check printed `RED: schema asset is absent from the existing androidTest APK`.
2. GREEN — added only `getByName("androidTest").assets.directories.add("schemas")` to `android.sourceSets`, then ran `ANDROID_HOME=/Users/lh/Library/Android/sdk ./gradlew assembleDebugAndroidTest`.
   - `BUILD SUCCESSFUL`.
   - `unzip -l app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk` now contains `assets/com.carepill.family.data.local.CarePillDatabase/1.json`.
3. Configuration API correction — the initial refactor used `file("schemas")`; AGP 9 rejected it because `directories.add` requires a `String`. Replacing that argument with the literal `"schemas"` restored successful packaging without the deprecated `srcDir` API.

### Verification

- `ANDROID_HOME=/Users/lh/Library/Android/sdk ./gradlew testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest`: completed successfully.
- v1 schema existence/table check with `jq`: `true`.
- APK inspection found the exact migration schema asset at `assets/com.carepill.family.data.local.CarePillDatabase/1.json`.
- `git diff --check`: exit code 0 with no output.

### Concerns

- No device or emulator is available, so this fixes and proves asset packaging only; the on-device `MigrationTest` remains unexecuted.
