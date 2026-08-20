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
