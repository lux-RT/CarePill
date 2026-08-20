# CarePill Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build a signed, offline-first Android APK that reliably reminds multiple local family members to take medicine and records each reminder outcome.

**Architecture:** A single-activity Jetpack Compose app uses ViewModels and manual dependency injection. Room is the source of truth; pure Kotlin schedule/state functions drive a small coordinator that persists one next event per reminder time and delegates exact alarms, notifications, sound, reboot recovery, and file backup to focused Android adapters.

**Tech Stack:** Kotlin 2.3.21, JDK 17, Gradle 9.4.1, Android Gradle Plugin 9.2.0, compile/target SDK 36, min SDK 26, Jetpack Compose BOM 2026.06.01, Material 3, Navigation 2.9.8, Lifecycle 2.11.0, Room 2.8.4, KSP 2.3.9, coroutines 1.11.0, kotlinx.serialization 1.11.0, JUnit 4, AndroidX Test.

**Spec:** `docs/superpowers/specs/2026-08-20-carepill-design.md`

## Global Constraints

- Application ID and Kotlin package are `com.carepill.family`; do not change them after the first signed APK without an explicit migration decision.
- Support Android 8.0/API 26 and higher; compile and target API 36.
- Do not declare `INTERNET`; no accounts, cloud sync, analytics, ads, or crash-upload SDKs.
- Store structured app data only in Room; exported backups are user-initiated `.carepill` files.
- Use 60 seconds for sound, 2 minutes for the full-screen reminder, and 30 minutes from the latest alert for missed-dose expiry.
- A weekly plan requires at least one weekday; a plan requires at least one unique time.
- Editing, archiving, or deleting a plan never mutates historical snapshots.
- Missing permissions or a device-off interval may produce `UNABLE_TO_NOTIFY`, never a false `MISSED` event.
- Use AlarmManager exact alarms for user-facing reminder and expiry events; do not use WorkManager for exact timing.
- Keep manual dependency injection; do not add Hilt, a domain-layer framework, or a generic plugin architecture.
- Use Chinese user-facing copy from the spec; keep warm light colors and accessible text/button sizes.
- Every implementation task follows red-green-refactor and ends with a focused commit.

## File Structure Map

The implementation creates one `app` module. Responsibilities are locked as follows:

- `app/src/main/java/com/carepill/family/app/`: application entry point, manual container, navigation.
- `app/src/main/java/com/carepill/family/core/model/`: enums and immutable models shared across data, reminders, and UI.
- `app/src/main/java/com/carepill/family/core/schedule/`: pure next-occurrence calculation, validation, state transition rules.
- `app/src/main/java/com/carepill/family/data/local/`: Room entities, converters, DAOs, database.
- `app/src/main/java/com/carepill/family/data/`: repository interface and Room implementation.
- `app/src/main/java/com/carepill/family/reminder/`: scheduler interface, coordinator, AlarmManager adapter, receivers, service, full-screen activity, notification/sound control.
- `app/src/main/java/com/carepill/family/feature/home/`: home state, ViewModel, screen.
- `app/src/main/java/com/carepill/family/feature/plan/`: add/edit state, ViewModel, screen.
- `app/src/main/java/com/carepill/family/feature/records/`: history/statistics state, ViewModel, screen.
- `app/src/main/java/com/carepill/family/feature/settings/`: members, permission health, backup/restore, help.
- `app/src/main/java/com/carepill/family/ui/theme/`: CarePill color, type, shape, theme definitions.
- `app/src/test/`: pure JVM schedule, validation, state, repository-coordinator, ViewModel, and backup codec tests.
- `app/src/androidTest/`: Room, navigation, notification intents, Compose UI, and migration tests.

---

### Task 1: Bootstrap a Buildable Offline Android App

**Files:**
- Create: `settings.gradle.kts`
- Create: `build.gradle.kts`
- Create: `gradle.properties`
- Create: `gradle/libs.versions.toml`
- Create: `gradle/wrapper/gradle-wrapper.properties`
- Create: `gradlew`
- Create: `gradlew.bat`
- Create: `app/build.gradle.kts`
- Create: `app/proguard-rules.pro`
- Create: `app/src/main/AndroidManifest.xml`
- Create: `app/src/main/java/com/carepill/family/app/CarePillApplication.kt`
- Create: `app/src/main/java/com/carepill/family/app/MainActivity.kt`
- Create: `app/src/main/java/com/carepill/family/ui/theme/Color.kt`
- Create: `app/src/main/java/com/carepill/family/ui/theme/Theme.kt`
- Create: `app/src/main/res/values/strings.xml`
- Create: `app/src/main/res/values/themes.xml`
- Create: `app/src/test/java/com/carepill/family/app/ProjectConfigTest.kt`

**Interfaces:**
- Consumes: JDK 17 and Android SDK 36 installed locally.
- Produces: `CarePillApplication`, `MainActivity`, `CarePillTheme(content: @Composable () -> Unit)`, and a Gradle wrapper that all later tasks use.

- [ ] **Step 1: Create the Gradle wrapper and pinned version catalog**

Create the wrapper with Gradle 9.4.1, then pin these aliases in `libs.versions.toml`:

```toml
[versions]
agp = "9.2.0"
kotlin = "2.3.21"
ksp = "2.3.9"
composeBom = "2026.06.01"
navigation = "2.9.8"
lifecycle = "2.11.0"
room = "2.8.4"
coroutines = "1.11.0"
serialization = "1.11.0"

[plugins]
android-application = { id = "com.android.application", version.ref = "agp" }
kotlin-android = { id = "org.jetbrains.kotlin.android", version.ref = "kotlin" }
kotlin-compose = { id = "org.jetbrains.kotlin.plugin.compose", version.ref = "kotlin" }
kotlin-serialization = { id = "org.jetbrains.kotlin.plugin.serialization", version.ref = "kotlin" }
ksp = { id = "com.google.devtools.ksp", version.ref = "ksp" }
```

Set `namespace` and `applicationId` to `com.carepill.family`, `minSdk = 26`, `compileSdk = 36`, `targetSdk = 36`, and Java/Kotlin target 17. Add Compose, Material 3, Activity Compose, Lifecycle, Navigation, Room, coroutines, serialization, JUnit, AndroidX Test, Compose UI test, and Room testing dependencies. Do not add an internet permission.

Enable `buildFeatures { compose = true; buildConfig = true }` so the configuration test has a generated `BuildConfig`.

- [ ] **Step 2: Write the failing configuration test**

```kotlin
class ProjectConfigTest {
    @Test fun package_and_sdk_floor_are_stable() {
        assertEquals("com.carepill.family", BuildConfig.APPLICATION_ID)
        assertTrue(BuildConfig.DEBUG)
    }
}
```

- [ ] **Step 3: Run the test to verify the app shell is not implemented**

Run: `./gradlew testDebugUnitTest --tests '*ProjectConfigTest'`

Expected: FAIL because the app module or generated `BuildConfig` does not yet compile.

- [ ] **Step 4: Add the minimal application, activity, warm theme, and manifest**

```kotlin
class CarePillApplication : Application()

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { CarePillTheme { Text("CarePill") } }
    }
}
```

Use `#FFFAF4` for the light background, `#E9876A` for the primary action, `#493B35` for primary text, and `#70A486` for positive state. Disable dynamic color so the approved palette remains consistent.

- [ ] **Step 5: Run compilation, unit tests, lint, and the offline-permission check**

Run: `./gradlew testDebugUnitTest lintDebug assembleDebug`

Expected: BUILD SUCCESSFUL.

Run: `! rg -n 'android.permission.INTERNET' app/src/main/AndroidManifest.xml`

Expected: command exits successfully with no match.

Run: `rg -n 'minSdk = 26|compileSdk = 36|targetSdk = 36' app/build.gradle.kts`

Expected: all three pinned SDK lines are present.

- [ ] **Step 6: Commit the buildable shell**

```bash
git add settings.gradle.kts build.gradle.kts gradle.properties gradle app
git commit -m "build: bootstrap CarePill Android app"
```

### Task 2: Define Models, Plan Validation, and Schedule Calculation

**Files:**
- Create: `app/src/main/java/com/carepill/family/core/model/Models.kt`
- Create: `app/src/main/java/com/carepill/family/core/schedule/PlanValidator.kt`
- Create: `app/src/main/java/com/carepill/family/core/schedule/ScheduleCalculator.kt`
- Create: `app/src/test/java/com/carepill/family/core/schedule/PlanValidatorTest.kt`
- Create: `app/src/test/java/com/carepill/family/core/schedule/ScheduleCalculatorTest.kt`

**Interfaces:**
- Consumes: Java `LocalDate`, `LocalTime`, `ZoneId`, and `Instant` available at min SDK 26.
- Produces: `FrequencyType`, `DoseStatus`, `UnableReason`, `PlanDraft`, `PlanValidation`, `ScheduleCalculator.nextOccurrence(...)`.

- [ ] **Step 1: Write model and validation tests first**

```kotlin
@Test fun weekly_plan_requires_a_weekday() {
    val draft = validDraft().copy(frequency = FrequencyType.WEEKLY, weekDays = emptySet())
    assertEquals(mapOf("weekDays" to "请至少选择一天"), PlanValidator.validate(draft).errors)
}

@Test fun duplicate_times_are_rejected() {
    val draft = validDraft().copy(times = listOf(LocalTime.of(8, 0), LocalTime.of(8, 0)))
    assertEquals("提醒时间不能重复", PlanValidator.validate(draft).errors["times"])
}
```

- [ ] **Step 2: Run validation tests and verify failure**

Run: `./gradlew testDebugUnitTest --tests '*PlanValidatorTest'`

Expected: FAIL with unresolved `PlanDraft` and `PlanValidator`.

- [ ] **Step 3: Implement immutable models and minimal validation**

```kotlin
enum class FrequencyType { DAILY, WEEKLY }
enum class DoseStatus { SCHEDULED, RINGING, SNOOZED, TAKEN, MISSED, MANUALLY_RECORDED, PAUSED_TODAY, UNABLE_TO_NOTIFY }
enum class UnableReason { DEVICE_OFF, NOTIFICATION_PERMISSION, EXACT_ALARM_PERMISSION, SCHEDULING_ERROR }

data class PlanDraft(
    val memberId: Long?,
    val medicineName: String,
    val dosage: String,
    val times: List<LocalTime>,
    val frequency: FrequencyType,
    val weekDays: Set<DayOfWeek>,
    val startDate: LocalDate,
    val endDate: LocalDate?,
    val note: String,
)

data class MedicationPlan(
    val id: Long,
    val memberId: Long,
    val memberName: String,
    val medicineName: String,
    val dosage: String,
    val times: List<LocalTime>,
    val frequency: FrequencyType,
    val weekDays: Set<DayOfWeek>,
    val startDate: LocalDate,
    val endDate: LocalDate?,
    val note: String,
    val pausedDate: LocalDate?,
)

data class DoseEvent(
    val id: Long,
    val planId: Long?,
    val reminderTimeId: Long?,
    val scheduledAt: Instant,
    val lastAlertedAt: Instant?,
    val status: DoseStatus,
    val snoozedUntil: Instant?,
    val confirmedAt: Instant?,
    val manuallyRecordedAt: Instant?,
    val unableReason: UnableReason?,
    val memberNameSnapshot: String,
    val medicineNameSnapshot: String,
    val dosageSnapshot: String,
    val noteSnapshot: String,
)

data class HomePlan(val plan: MedicationPlan, val nextAt: Instant?)
data class InstantRange(val startInclusive: Instant, val endExclusive: Instant)

data class PlanValidation(val normalized: PlanDraft, val errors: Map<String, String>) {
    val isValid: Boolean get() = errors.isEmpty()
}
```

Validation trims drug/dosage/note, requires member, drug, unique nonempty times, weekly days, and `endDate >= startDate`.

- [ ] **Step 4: Write schedule edge-case tests**

```kotlin
@Test fun daily_plan_uses_next_time_today() {
    val now = ZonedDateTime.of(2026, 8, 20, 7, 30, 0, 0, zone)
    assertEquals(Instant.parse("2026-08-20T00:00:00Z"), calculator.nextOccurrence(dailyPlan(8, 0), now.toInstant(), zone, null))
}

@Test fun paused_date_skips_all_times_that_day() {
    val now = ZonedDateTime.of(2026, 8, 20, 7, 30, 0, 0, zone)
    val result = calculator.nextOccurrence(dailyPlan(8, 0), now.toInstant(), zone, LocalDate.of(2026, 8, 20))
    assertEquals(LocalDate.of(2026, 8, 21), result!!.atZone(zone).toLocalDate())
}

@Test fun weekly_multi_select_finds_friday_after_wednesday() {
    val plan = weeklyPlan(setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY), LocalTime.of(9, 0))
    val now = ZonedDateTime.of(2026, 8, 19, 10, 0, 0, 0, zone)
    assertEquals(DayOfWeek.FRIDAY, calculator.nextOccurrence(plan, now.toInstant(), zone, null)!!.atZone(zone).dayOfWeek)
}
```

Use `ZoneId.of("Asia/Shanghai")`; local 08:00 on 2026-08-20 is `2026-08-20T00:00:00Z`.

- [ ] **Step 5: Run schedule tests and verify failure**

Run: `./gradlew testDebugUnitTest --tests '*ScheduleCalculatorTest'`

Expected: FAIL because `ScheduleCalculator` is unresolved.

- [ ] **Step 6: Implement next-occurrence calculation**

```kotlin
interface ScheduleCalculator {
    fun nextOccurrence(plan: MedicationPlan, after: Instant, zoneId: ZoneId, pausedDate: LocalDate?): Instant?
}

class DefaultScheduleCalculator : ScheduleCalculator {
    override fun nextOccurrence(plan: MedicationPlan, after: Instant, zoneId: ZoneId, pausedDate: LocalDate?): Instant? {
        val start = after.atZone(zoneId)
        return generateSequence(start.toLocalDate()) { it.plusDays(1) }
            .take(370)
            .filter { it >= plan.startDate && (plan.endDate == null || it <= plan.endDate) }
            .filter { it != pausedDate }
            .filter { plan.frequency == FrequencyType.DAILY || it.dayOfWeek in plan.weekDays }
            .flatMap { date -> plan.times.sorted().asSequence().map { date.atTime(it).atZone(zoneId).toInstant() } }
            .firstOrNull { it > after }
    }
}
```

- [ ] **Step 7: Run all core tests and commit**

Run: `./gradlew testDebugUnitTest --tests '*core.schedule*'`

Expected: PASS.

```bash
git add app/src/main/java/com/carepill/family/core app/src/test/java/com/carepill/family/core
git commit -m "feat: add medication schedule rules"
```

### Task 3: Create the Room Schema and DAOs

**Files:**
- Create: `app/src/main/java/com/carepill/family/data/local/Entities.kt`
- Create: `app/src/main/java/com/carepill/family/data/local/Converters.kt`
- Create: `app/src/main/java/com/carepill/family/data/local/Daos.kt`
- Create: `app/src/main/java/com/carepill/family/data/local/CarePillDatabase.kt`
- Create: `app/src/androidTest/java/com/carepill/family/data/local/CarePillDatabaseTest.kt`
- Create: `app/src/androidTest/java/com/carepill/family/data/local/MigrationTest.kt`
- Create: `app/schemas/.gitkeep`

**Interfaces:**
- Consumes: model enums from Task 2.
- Produces: `MemberEntity`, `MedicationPlanEntity`, `ReminderTimeEntity`, `DoseEventEntity`, four DAOs, and `CarePillDatabase` version 1.

- [ ] **Step 1: Write an in-memory relationship and snapshot test**

```kotlin
@RunWith(AndroidJUnit4::class)
class CarePillDatabaseTest {
    @Test fun archiving_plan_keeps_event_snapshot() = runTest {
        val memberId = memberDao.insert(MemberEntity(name = "妈妈"))
        val planId = planDao.insert(plan(memberId, "阿司匹林"))
        eventDao.insert(event(planId, memberNameSnapshot = "妈妈", medicineNameSnapshot = "阿司匹林"))
        planDao.archive(planId, Instant.parse("2026-08-20T01:00:00Z"))
        assertEquals("阿司匹林", eventDao.all().single().medicineNameSnapshot)
    }
}
```

- [ ] **Step 2: Run the database test and verify failure**

Run: `./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.carepill.family.data.local.CarePillDatabaseTest`

Expected: FAIL because Room types are unresolved.

- [ ] **Step 3: Implement entities with explicit keys and indices**

```kotlin
@Entity(tableName = "reminder_times", foreignKeys = [ForeignKey(
    entity = MedicationPlanEntity::class,
    parentColumns = ["id"], childColumns = ["planId"], onDelete = ForeignKey.CASCADE
)], indices = [Index("planId"), Index(value = ["planId", "hour", "minute"], unique = true)])
data class ReminderTimeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val planId: Long,
    val hour: Int,
    val minute: Int,
)
```

Use `RESTRICT` or nullable references for historical `DoseEventEntity`; never cascade-delete dose events. Persist all snapshots directly on the event. Store weekdays as an integer bit mask and timestamps as epoch milliseconds through converters.

- [ ] **Step 4: Implement transactional DAOs and database export schema**

Required DAO signatures:

```kotlin
interface MemberDao {
    fun observeActive(): Flow<List<MemberEntity>>
    suspend fun insert(entity: MemberEntity): Long
    suspend fun archive(id: Long, at: Instant)
}

interface PlanDao {
    fun observeActiveWithTimes(): Flow<List<PlanWithTimes>>
    suspend fun getWithTimes(id: Long): PlanWithTimes?
    suspend fun insertPlanWithTimes(plan: MedicationPlanEntity, times: List<LocalTime>): Long
    suspend fun replacePlanWithTimes(plan: MedicationPlanEntity, times: List<LocalTime>)
    suspend fun archive(id: Long, at: Instant)
}

interface DoseEventDao {
    fun observeByMonth(start: Instant, end: Instant, memberId: Long?): Flow<List<DoseEventEntity>>
    suspend fun get(id: Long): DoseEventEntity?
    suspend fun insert(entity: DoseEventEntity): Long
    suspend fun update(entity: DoseEventEntity)
    suspend fun pendingForPlan(planId: Long): List<DoseEventEntity>
}
```

Annotate multi-table write functions with `@Transaction`. Configure Room schema export to `app/schemas`.

- [ ] **Step 5: Run database and schema checks**

Run: `./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.package=com.carepill.family.data.local`

Expected: PASS and `app/schemas/com.carepill.family.data.local.CarePillDatabase/1.json` exists.

- [ ] **Step 6: Commit the database**

```bash
git add app/src/main/java/com/carepill/family/data/local app/src/androidTest/java/com/carepill/family/data/local app/schemas
git commit -m "feat: add local medication database"
```

### Task 4: Implement Repository Mapping and Reminder State Rules

**Files:**
- Create: `app/src/main/java/com/carepill/family/data/CarePillRepository.kt`
- Create: `app/src/main/java/com/carepill/family/data/RoomCarePillRepository.kt`
- Create: `app/src/main/java/com/carepill/family/core/schedule/ReminderStateMachine.kt`
- Create: `app/src/test/java/com/carepill/family/core/schedule/ReminderStateMachineTest.kt`
- Create: `app/src/androidTest/java/com/carepill/family/data/RoomCarePillRepositoryTest.kt`

**Interfaces:**
- Consumes: Task 2 models and Task 3 DAOs.
- Produces: `CarePillRepository` and `ReminderStateMachine.transition(event, action, now)`.

- [ ] **Step 1: Write state-transition tests**

```kotlin
@Test fun snooze_replaces_expiry_with_new_alert_time() {
    val result = machine.transition(ringingEvent(lastAlertedAt = instant), DoseAction.Snooze(10), instant.plusSeconds(30))
    assertEquals(DoseStatus.SNOOZED, result.event.status)
    assertEquals(instant.plusSeconds(630), result.event.snoozedUntil)
    assertEquals(listOf(CoordinatorEffect.CancelExpiry, CoordinatorEffect.ScheduleAlert(instant.plusSeconds(630))), result.effects)
}

@Test fun repeated_taken_action_is_idempotent() {
    val event = takenEvent(confirmedAt = instant)
    assertEquals(Transition(event, emptyList()), machine.transition(event, DoseAction.Take, instant.plusSeconds(5)))
}
```

- [ ] **Step 2: Run state tests and verify failure**

Run: `./gradlew testDebugUnitTest --tests '*ReminderStateMachineTest'`

Expected: FAIL with unresolved action/effect types.

- [ ] **Step 3: Implement explicit actions, effects, and legal transitions**

```kotlin
sealed interface DoseAction {
    data object Alert : DoseAction
    data object Take : DoseAction
    data class Snooze(val minutes: Int) : DoseAction
    data object Expire : DoseAction
    data object ManualRecord : DoseAction
    data object PauseToday : DoseAction
    data class Unable(val reason: UnableReason) : DoseAction
}

sealed interface CoordinatorEffect {
    data class ScheduleAlert(val at: Instant) : CoordinatorEffect
    data class ScheduleExpiry(val at: Instant) : CoordinatorEffect
    data object CancelAlert : CoordinatorEffect
    data object CancelExpiry : CoordinatorEffect
    data object StopPresentation : CoordinatorEffect
    data object EnsureNextOccurrence : CoordinatorEffect
}

data class Transition(val event: DoseEvent, val effects: List<CoordinatorEffect>)

interface ReminderStateMachine {
    fun transition(event: DoseEvent, action: DoseAction, now: Instant): Transition
}
```

Implement `DefaultReminderStateMachine : ReminderStateMachine`. Only permit snooze values 5 and 10. `Alert` writes `lastAlertedAt = now` and schedules expiry at `now + 30 minutes`. `Take`, `Expire`, `PauseToday`, and `Unable` are idempotent final transitions. `ManualRecord` is legal only from `MISSED`.

- [ ] **Step 4: Define the repository contract and Room mapping**

```kotlin
interface CarePillRepository {
    fun observeHome(now: Instant, zoneId: ZoneId): Flow<List<HomePlan>>
    fun observeRecords(range: InstantRange, memberId: Long?): Flow<List<DoseEvent>>
    suspend fun savePlan(planId: Long?, draft: PlanDraft): Long
    suspend fun archivePlan(planId: Long, at: Instant)
    suspend fun setPausedDate(planId: Long, date: LocalDate?)
    suspend fun activePlans(): List<MedicationPlan>
    suspend fun plan(planId: Long): MedicationPlan?
    suspend fun event(eventId: Long): DoseEvent?
    suspend fun saveEvent(event: DoseEvent): Long
    suspend fun pendingEvents(planId: Long): List<DoseEvent>
}
```

Room mapping converts weekday bit masks and entity snapshots without Android framework dependencies.

- [ ] **Step 5: Run state and repository tests**

Run: `./gradlew testDebugUnitTest --tests '*ReminderStateMachineTest' connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.carepill.family.data.RoomCarePillRepositoryTest`

Expected: PASS.

- [ ] **Step 6: Commit state and repository logic**

```bash
git add app/src/main/java/com/carepill/family/core/schedule app/src/main/java/com/carepill/family/data app/src/test app/src/androidTest
git commit -m "feat: add reminder state and repository"
```

### Task 5: Coordinate One Future Event per Reminder Time

**Files:**
- Create: `app/src/main/java/com/carepill/family/reminder/AlarmScheduler.kt`
- Create: `app/src/main/java/com/carepill/family/reminder/ReminderCoordinator.kt`
- Create: `app/src/test/java/com/carepill/family/reminder/ReminderCoordinatorTest.kt`

**Interfaces:**
- Consumes: `CarePillRepository`, `ScheduleCalculator`, `ReminderStateMachine`.
- Produces: `AlarmScheduler` and `ReminderCoordinator` methods used by UI and Android receivers.

- [ ] **Step 1: Write coordinator tests with fakes**

```kotlin
@Test fun reconcile_creates_only_one_next_event_per_reminder_time() = runTest {
    coordinator.reconcilePlan(planId, now, zone)
    assertEquals(listOf(LocalTime.of(8, 0), LocalTime.of(20, 0)), repo.savedEvents.map { it.scheduledAt.atZone(zone).toLocalTime() })
    assertEquals(2, scheduler.alerts.size)
}

@Test fun pausing_today_cancels_pending_and_snoozed_events() = runTest {
    coordinator.pauseToday(planId, LocalDate.of(2026, 8, 20), now, zone)
    assertTrue(repo.pendingEvents(planId).all { it.status == DoseStatus.PAUSED_TODAY })
    assertEquals(repo.pendingEvents(planId).map { it.id }.toSet(), scheduler.cancelled.toSet())
}
```

- [ ] **Step 2: Run the coordinator tests and verify failure**

Run: `./gradlew testDebugUnitTest --tests '*ReminderCoordinatorTest'`

Expected: FAIL with unresolved coordinator and scheduler.

- [ ] **Step 3: Implement the scheduler interface and coordinator**

```kotlin
interface AlarmScheduler {
    suspend fun scheduleAlert(eventId: Long, at: Instant): ScheduleResult
    suspend fun scheduleExpiry(eventId: Long, at: Instant): ScheduleResult
    suspend fun cancelAlert(eventId: Long)
    suspend fun cancelExpiry(eventId: Long)
}

sealed interface ScheduleResult {
    data object Scheduled : ScheduleResult
    data class Unavailable(val reason: UnableReason) : ScheduleResult
}

enum class ReconcileCause { PLAN_CHANGED, BOOT, TIME_CHANGED, TIMEZONE_CHANGED, EXACT_ALARM_GRANTED, RESTORE }

interface ReminderCoordinator {
    suspend fun reconcilePlan(planId: Long, now: Instant, zoneId: ZoneId)
    suspend fun apply(eventId: Long, action: DoseAction, now: Instant, zoneId: ZoneId)
    suspend fun pauseToday(planId: Long, date: LocalDate, now: Instant, zoneId: ZoneId)
    suspend fun resumeToday(planId: Long, now: Instant, zoneId: ZoneId)
    suspend fun reconcileAll(now: Instant, zoneId: ZoneId, cause: ReconcileCause)
}
```

Implement `DefaultReminderCoordinator(repository, calculator, stateMachine, scheduler) : ReminderCoordinator`. Persist the transition before scheduling effects. If scheduling returns `Unavailable`, transition the event to `UNABLE_TO_NOTIFY`, record the reason, and ensure the next occurrence exists.

- [ ] **Step 4: Run coordinator tests and commit**

Run: `./gradlew testDebugUnitTest --tests '*ReminderCoordinatorTest'`

Expected: PASS.

```bash
git add app/src/main/java/com/carepill/family/reminder app/src/test/java/com/carepill/family/reminder
git commit -m "feat: coordinate future medication events"
```

### Task 6: Add AlarmManager, Notifications, Sound, and System Receivers

**Files:**
- Create: `app/src/main/java/com/carepill/family/reminder/AndroidAlarmScheduler.kt`
- Create: `app/src/main/java/com/carepill/family/reminder/ReminderPendingIntents.kt`
- Create: `app/src/main/java/com/carepill/family/reminder/ReminderReceiver.kt`
- Create: `app/src/main/java/com/carepill/family/reminder/SystemEventReceiver.kt`
- Create: `app/src/main/java/com/carepill/family/reminder/ReminderService.kt`
- Create: `app/src/main/java/com/carepill/family/reminder/NotificationController.kt`
- Create: `app/src/main/java/com/carepill/family/reminder/AlarmSoundPlayer.kt`
- Create: `app/src/main/java/com/carepill/family/reminder/PermissionHealth.kt`
- Create: `app/src/main/res/raw/carepill_alarm.ogg`
- Modify: `app/src/main/AndroidManifest.xml`
- Create: `app/src/androidTest/java/com/carepill/family/reminder/ReminderPendingIntentsTest.kt`
- Create: `app/src/test/java/com/carepill/family/reminder/PermissionHealthTest.kt`

**Interfaces:**
- Consumes: `AlarmScheduler` and `ReminderCoordinator` from Task 5.
- Produces: Android implementations, `PermissionSnapshot`, and stable pending-intent identity by event ID and alarm kind.

- [ ] **Step 1: Write pending-intent identity and permission tests**

```kotlin
@Test fun alert_and_expiry_for_same_event_are_distinct() {
    val alert = factory.alert(context, 42L)
    val expiry = factory.expiry(context, 42L)
    assertFalse(alert == expiry)
}

@Test fun missing_notification_permission_blocks_presentation_not_data_entry() {
    val snapshot = PermissionSnapshot(notifications = false, exactAlarms = true, fullScreen = true)
    assertEquals(UnableReason.NOTIFICATION_PERMISSION, snapshot.blockingReason())
}

@Test fun missing_full_screen_permission_uses_notification_fallback() {
    val snapshot = PermissionSnapshot(notifications = true, exactAlarms = true, fullScreen = false)
    assertNull(snapshot.blockingReason())
    assertEquals(PresentationMode.NOTIFICATION_ONLY, snapshot.presentationMode())
}
```

- [ ] **Step 2: Run tests and verify failure**

Run: `./gradlew testDebugUnitTest --tests '*PermissionHealthTest' connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.carepill.family.reminder.ReminderPendingIntentsTest`

Expected: FAIL with unresolved permission and pending-intent types.

- [ ] **Step 3: Implement exact alert and expiry alarms**

Define permission presentation separately from blocking scheduling:

```kotlin
enum class PresentationMode { FULL_SCREEN, NOTIFICATION_ONLY }

data class PermissionSnapshot(
    val notifications: Boolean,
    val exactAlarms: Boolean,
    val fullScreen: Boolean,
) {
    fun blockingReason(): UnableReason? = when {
        !notifications -> UnableReason.NOTIFICATION_PERMISSION
        !exactAlarms -> UnableReason.EXACT_ALARM_PERMISSION
        else -> null
    }

    fun presentationMode(): PresentationMode =
        if (fullScreen) PresentationMode.FULL_SCREEN else PresentationMode.NOTIFICATION_ONLY
}
```

Use action strings `com.carepill.family.ALERT` and `com.carepill.family.EXPIRE`; include `eventId` and use request codes derived from `(eventId, kind)`. On API 31+, check `canScheduleExactAlarms()`. Use `setExactAndAllowWhileIdle`; if unavailable, return `ScheduleResult.Unavailable(UnableReason.EXACT_ALARM_PERMISSION)` rather than scheduling an inexact substitute. Missing full-screen permission is not a blocking reason; `NotificationController` uses notification-only presentation.

```kotlin
alarmManager.setExactAndAllowWhileIdle(
    AlarmManager.RTC_WAKEUP,
    at.toEpochMilli(),
    pendingIntents.alert(context, eventId),
)
```

- [ ] **Step 4: Implement receiver, foreground service, notification, and sound lifecycle**

`ReminderReceiver` calls `goAsync()`, applies `Alert` or `Expire`, and completes the pending result in `finally`. `ReminderService` immediately posts an alarm-category foreground notification, starts `AlarmSoundPlayer`, and stops sound after 60 seconds. The notification uses a full-screen intent when permitted and always exposes taken/snooze actions.

Create the bundled sound once with a gentle two-tone pattern, then loop it through `AlarmSoundPlayer`:

```bash
ffmpeg -f lavfi -i "sine=frequency=880:duration=0.55" -f lavfi -i "sine=frequency=660:duration=0.55" \
  -filter_complex "[0:a][1:a]concat=n=2:v=0:a=1,volume=0.18,afade=t=out:st=0.9:d=0.2" \
  -c:a libvorbis -q:a 4 app/src/main/res/raw/carepill_alarm.ogg
```

```kotlin
val notification = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
    .setCategory(NotificationCompat.CATEGORY_ALARM)
    .setPriority(NotificationCompat.PRIORITY_MAX)
    .setOngoing(true)
    .setAutoCancel(false)
    .setFullScreenIntent(pendingIntents.fullScreen(eventId), true)
    .addAction(0, "我已吃药", pendingIntents.take(eventId))
    .addAction(0, "稍后5分钟", pendingIntents.snooze(eventId, 5))
    .addAction(0, "稍后10分钟", pendingIntents.snooze(eventId, 10))
    .build()
```

Use `AudioAttributes.USAGE_ALARM`. Stop and release the player on taken, snooze, expiry, service destruction, or playback error.

- [ ] **Step 5: Register only required permissions and components**

Declare `POST_NOTIFICATIONS`, `SCHEDULE_EXACT_ALARM`, `USE_FULL_SCREEN_INTENT`, `RECEIVE_BOOT_COMPLETED`, `WAKE_LOCK`, and the foreground-service permissions required by target SDK 36. Register receivers for boot completed, time changed, timezone changed, and exact-alarm permission state change. Keep every non-entry component `exported="false"` except receivers that require system broadcasts.

- [ ] **Step 6: Run tests, lint, and manifest checks**

Run: `./gradlew testDebugUnitTest connectedDebugAndroidTest lintDebug`

Expected: PASS.

Run: `! rg -n 'android.permission.INTERNET' app/src/main/AndroidManifest.xml`

Expected: no match.

- [ ] **Step 7: Commit Android reminder infrastructure**

```bash
git add app/src/main/java/com/carepill/family/reminder app/src/main/AndroidManifest.xml app/src/main/res/raw app/src/test app/src/androidTest
git commit -m "feat: deliver exact medication alarms"
```

### Task 7: Wire Manual Dependency Injection and App Navigation

**Files:**
- Modify: `app/src/main/java/com/carepill/family/app/CarePillApplication.kt`
- Create: `app/src/main/java/com/carepill/family/app/AppContainer.kt`
- Create: `app/src/main/java/com/carepill/family/app/CarePillApp.kt`
- Create: `app/src/main/java/com/carepill/family/app/Destination.kt`
- Modify: `app/src/main/java/com/carepill/family/app/MainActivity.kt`
- Create: `app/src/androidTest/java/com/carepill/family/app/NavigationTest.kt`

**Interfaces:**
- Consumes: database, repository, coordinator, scheduler, notification controller.
- Produces: `AppContainer`, `CarePillApp`, and destinations `Home`, `Records`, `Settings`, `PlanEditor(planId?)`.

- [ ] **Step 1: Write a failing bottom-navigation test**

```kotlin
@Test fun bottom_navigation_opens_records_and_settings() {
    composeRule.onNodeWithText("记录").performClick()
    composeRule.onNodeWithText("服药记录").assertIsDisplayed()
    composeRule.onNodeWithText("设置").performClick()
    composeRule.onNodeWithText("提醒权限").assertIsDisplayed()
}
```

- [ ] **Step 2: Run the navigation test and verify failure**

Run: `./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.carepill.family.app.NavigationTest`

Expected: FAIL because the navigation shell is absent.

- [ ] **Step 3: Implement the container and navigation shell**

```kotlin
class AppContainer(context: Context) {
    val database = CarePillDatabase.create(context)
    val repository: CarePillRepository = RoomCarePillRepository(database)
    val alarmScheduler: AlarmScheduler = AndroidAlarmScheduler(context)
    val coordinator: ReminderCoordinator = DefaultReminderCoordinator(
        repository,
        DefaultScheduleCalculator(),
        DefaultReminderStateMachine(),
        alarmScheduler,
    )
}

class CarePillApplication : Application() {
    val container by lazy { AppContainer(this) }
}
```

`CarePillApp` owns one `NavHostController`, a three-item bottom bar, and hides the bottom bar on Plan Editor. Use simple placeholder screen composables with the final Chinese headings until feature tasks replace them.

- [ ] **Step 4: Run navigation test and commit**

Run: `./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.carepill.family.app.NavigationTest`

Expected: PASS.

```bash
git add app/src/main/java/com/carepill/family/app app/src/androidTest/java/com/carepill/family/app
git commit -m "feat: add CarePill navigation shell"
```

### Task 8: Build Member and Add/Edit Plan Flows

**Files:**
- Create: `app/src/main/java/com/carepill/family/feature/plan/PlanEditorUiState.kt`
- Create: `app/src/main/java/com/carepill/family/feature/plan/PlanEditorViewModel.kt`
- Create: `app/src/main/java/com/carepill/family/feature/plan/PlanEditorScreen.kt`
- Create: `app/src/main/java/com/carepill/family/feature/settings/MemberEditor.kt`
- Create: `app/src/test/java/com/carepill/family/feature/plan/PlanEditorViewModelTest.kt`
- Create: `app/src/androidTest/java/com/carepill/family/feature/plan/PlanEditorScreenTest.kt`

**Interfaces:**
- Consumes: `PlanValidator`, `CarePillRepository`, `ReminderCoordinator`.
- Produces: create/edit plan UI and `PlanEditorEvent` handlers.

- [ ] **Step 1: Write ViewModel tests for dynamic weekdays and save**

```kotlin
@Test fun daily_frequency_hides_and_clears_weekday_requirement() = runTest {
    viewModel.onEvent(PlanEditorEvent.FrequencyChanged(FrequencyType.DAILY))
    assertFalse(viewModel.state.value.showWeekDays)
    assertTrue(viewModel.state.value.validation.errors["weekDays"] == null)
}

@Test fun valid_save_persists_and_reconciles_only_that_plan() = runTest {
    viewModel.onEvent(PlanEditorEvent.Save)
    assertEquals(17L, coordinator.reconciledPlans.single())
    assertEquals(PlanEditorEffect.Close, viewModel.effects.first())
}
```

- [ ] **Step 2: Run ViewModel tests and verify failure**

Run: `./gradlew testDebugUnitTest --tests '*PlanEditorViewModelTest'`

Expected: FAIL because editor state and events are unresolved.

- [ ] **Step 3: Implement ViewModel state and member creation**

`PlanEditorUiState` holds raw field values, available members/recent medicine names, field errors, `showWeekDays`, `isSaving`, and edit/archive state. Repository gains exact methods `observeMembers()`, `recentMedicineNames(limit: Int)`, `createMember(name: String)`, and `archiveMember(id: Long, at: Instant)`.

On save: validate, persist, reconcile that plan, emit close only after both succeed. If reconciliation reports missing permission, close the editor but preserve the persistent home warning defined in Task 9.

- [ ] **Step 4: Write the failing Compose form test**

```kotlin
@Test fun weekday_picker_is_only_visible_for_weekly_frequency() {
    composeRule.onNodeWithText("每天").performClick()
    composeRule.onNodeWithText("每周日期").assertDoesNotExist()
    composeRule.onNodeWithText("每周").performClick()
    composeRule.onNodeWithText("每周日期").assertIsDisplayed()
    composeRule.onNodeWithText("备注（选填）").assertIsDisplayed()
}
```

- [ ] **Step 5: Implement the approved form**

Use Material 3 fields and dialogs for member, time, start date, and optional end date. Render selected times as removable chips. Render weekdays only when `showWeekDays` is true. Keep “保存用药计划” as the single high-emphasis action. Put plan archive/delete behind a confirmation dialog on edit mode only.

- [ ] **Step 6: Run editor tests and commit**

Run: `./gradlew testDebugUnitTest --tests '*PlanEditorViewModelTest' connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.package=com.carepill.family.feature.plan`

Expected: PASS.

```bash
git add app/src/main/java/com/carepill/family/feature/plan app/src/main/java/com/carepill/family/feature/settings/MemberEditor.kt app/src/test app/src/androidTest
git commit -m "feat: add medication plan editor"
```

### Task 9: Build Home, Next Reminder, Pause Today, Edit, and Delete

**Files:**
- Create: `app/src/main/java/com/carepill/family/feature/home/HomeUiState.kt`
- Create: `app/src/main/java/com/carepill/family/feature/home/HomeViewModel.kt`
- Create: `app/src/main/java/com/carepill/family/feature/home/HomeScreen.kt`
- Create: `app/src/test/java/com/carepill/family/feature/home/HomeViewModelTest.kt`
- Create: `app/src/androidTest/java/com/carepill/family/feature/home/HomeScreenTest.kt`
- Modify: `app/src/main/java/com/carepill/family/app/CarePillApp.kt`

**Interfaces:**
- Consumes: repository home flow, coordinator pause/resume, permission health.
- Produces: sorted home cards, next-reminder hero, persistent permission banner, editor navigation.

- [ ] **Step 1: Write home sorting and pause tests**

```kotlin
@Test fun nearest_occurrence_drives_hero_and_sort_order() = runTest {
    repository.emitHome(listOf(planAt("爸爸", 20, 0), planAt("妈妈", 10, 30)))
    assertEquals("妈妈", viewModel.state.value.next!!.memberName)
    assertEquals(listOf("妈妈", "爸爸"), viewModel.state.value.plans.map { it.memberName })
}

@Test fun pause_toggle_calls_pause_then_resume_for_today() = runTest {
    viewModel.onPauseChanged(planId = 3, paused = true)
    viewModel.onPauseChanged(planId = 3, paused = false)
    assertEquals(listOf("pause:3:2026-08-20", "resume:3"), coordinator.calls)
}
```

- [ ] **Step 2: Run tests and verify failure**

Run: `./gradlew testDebugUnitTest --tests '*HomeViewModelTest'`

Expected: FAIL because home state is unresolved.

- [ ] **Step 3: Implement HomeViewModel and screen**

The hero shows member, next local time, drug, and dosage. Each card shows member, drug, frequency summary, next time, and a labeled switch “暂停今日提醒”. A card click opens edit; a floating or prominent bottom action opens add. Empty state contains one add action.

Permission banner states one actionable reason at a time in this order: notifications, exact alarms, full-screen. The banner must not disappear until the system check passes.

- [ ] **Step 4: Verify the approved home semantics with Compose tests**

```kotlin
@Test fun permission_banner_and_pause_label_are_visible() {
    composeRule.onNodeWithText("提醒权限尚未完整开启").assertIsDisplayed()
    composeRule.onAllNodesWithText("暂停今日提醒").assertCountEquals(2)
}
```

Run: `./gradlew testDebugUnitTest --tests '*HomeViewModelTest' connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.carepill.family.feature.home.HomeScreenTest`

Expected: PASS.

- [ ] **Step 5: Commit the home flow**

```bash
git add app/src/main/java/com/carepill/family/feature/home app/src/main/java/com/carepill/family/app/CarePillApp.kt app/src/test app/src/androidTest
git commit -m "feat: add home reminder overview"
```

### Task 10: Build Full-Screen Reminder UI and Notification Actions

**Files:**
- Create: `app/src/main/java/com/carepill/family/reminder/ReminderActivity.kt`
- Create: `app/src/main/java/com/carepill/family/reminder/ReminderViewModel.kt`
- Create: `app/src/main/java/com/carepill/family/reminder/ReminderScreen.kt`
- Create: `app/src/test/java/com/carepill/family/reminder/ReminderViewModelTest.kt`
- Create: `app/src/androidTest/java/com/carepill/family/reminder/ReminderScreenTest.kt`
- Modify: `app/src/main/AndroidManifest.xml`

**Interfaces:**
- Consumes: event snapshot and coordinator actions.
- Produces: lock-screen/full-screen UI, 2-minute auto-close, idempotent action routing from activity and notification.

- [ ] **Step 1: Write ViewModel action and timeout tests**

```kotlin
@Test fun take_stops_presentation_and_finishes_once() = runTest {
    viewModel.take()
    viewModel.take()
    assertEquals(listOf(DoseAction.Take), coordinator.actions)
    assertEquals(ReminderUiEffect.Finish, viewModel.effects.first())
}

@Test fun two_minute_timeout_finishes_without_marking_missed() = runTest {
    testScheduler.advanceTimeBy(120_000)
    assertEquals(ReminderUiEffect.Finish, viewModel.effects.first())
    assertTrue(coordinator.actions.isEmpty())
}
```

- [ ] **Step 2: Run tests and verify failure**

Run: `./gradlew testDebugUnitTest --tests '*ReminderViewModelTest'`

Expected: FAIL because the reminder presentation classes are unresolved.

- [ ] **Step 3: Implement activity and screen**

`ReminderActivity` reads `eventId`, uses `setShowWhenLocked(true)` and `setTurnScreenOn(true)` on supported APIs, and finishes on a ViewModel effect. It does not mark missed on Activity close; the expiry alarm owns that transition.

```kotlin
sealed interface ReminderUiEffect {
    data object Finish : ReminderUiEffect
}
```

The screen displays exact snapshot data and three labeled actions. Disable action buttons after the first accepted tap. Use the large warm alert layout approved in the mockup.

- [ ] **Step 4: Route notification actions through the same coordinator**

Use receiver actions `TAKE`, `SNOOZE_5`, and `SNOOZE_10`. Every route resolves to the same `DoseAction` used by the Activity. On success, stop `ReminderService`, cancel the event notification, and close an open ReminderActivity via a local app-scoped signal/state flow.

- [ ] **Step 5: Run unit, Compose, and manifest tests**

Run: `./gradlew testDebugUnitTest --tests '*ReminderViewModelTest' connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.carepill.family.reminder.ReminderScreenTest lintDebug`

Expected: PASS.

- [ ] **Step 6: Commit reminder presentation**

```bash
git add app/src/main/java/com/carepill/family/reminder app/src/main/AndroidManifest.xml app/src/test app/src/androidTest
git commit -m "feat: add full-screen dose reminder"
```

### Task 11: Build Records, Monthly Statistics, and Manual Correction

**Files:**
- Create: `app/src/main/java/com/carepill/family/feature/records/RecordsUiState.kt`
- Create: `app/src/main/java/com/carepill/family/feature/records/RecordsViewModel.kt`
- Create: `app/src/main/java/com/carepill/family/feature/records/RecordsScreen.kt`
- Create: `app/src/test/java/com/carepill/family/feature/records/RecordsViewModelTest.kt`
- Create: `app/src/androidTest/java/com/carepill/family/feature/records/RecordsScreenTest.kt`
- Modify: `app/src/main/java/com/carepill/family/app/CarePillApp.kt`

**Interfaces:**
- Consumes: repository record flow and `ReminderCoordinator.apply(ManualRecord)`.
- Produces: month/member filters, taken/missed counts, record rows, correction confirmation.

- [ ] **Step 1: Write statistics tests**

```kotlin
@Test fun paused_and_unable_events_do_not_count_as_missed() = runTest {
    repository.emitRecords(events(TAKEN, MANUALLY_RECORDED, MISSED, PAUSED_TODAY, UNABLE_TO_NOTIFY))
    assertEquals(2, viewModel.state.value.takenCount)
    assertEquals(1, viewModel.state.value.missedCount)
}

@Test fun correction_is_only_offered_for_missed() = runTest {
    assertTrue(viewModel.canCorrect(missedEvent()))
    assertFalse(viewModel.canCorrect(takenEvent()))
}
```

- [ ] **Step 2: Run tests and verify failure**

Run: `./gradlew testDebugUnitTest --tests '*RecordsViewModelTest'`

Expected: FAIL because records state is unresolved.

- [ ] **Step 3: Implement records flow and screen**

Compute month boundaries using the device zone, then query by absolute range. Show two statistics only. Each record renders original local time, snapshots, status label, confirmation/correction time, and unable reason. Manual correction requires a confirmation dialog and persists `manuallyRecordedAt` while retaining the original missed evidence.

- [ ] **Step 4: Run records tests and commit**

Run: `./gradlew testDebugUnitTest --tests '*RecordsViewModelTest' connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.carepill.family.feature.records.RecordsScreenTest`

Expected: PASS.

```bash
git add app/src/main/java/com/carepill/family/feature/records app/src/main/java/com/carepill/family/app/CarePillApp.kt app/src/test app/src/androidTest
git commit -m "feat: add medication history and correction"
```

### Task 12: Add Settings, Permission Onboarding, and Member Archiving

**Files:**
- Create: `app/src/main/java/com/carepill/family/feature/settings/SettingsUiState.kt`
- Create: `app/src/main/java/com/carepill/family/feature/settings/SettingsViewModel.kt`
- Create: `app/src/main/java/com/carepill/family/feature/settings/SettingsScreen.kt`
- Create: `app/src/main/java/com/carepill/family/feature/settings/PermissionOnboardingScreen.kt`
- Create: `app/src/main/java/com/carepill/family/feature/settings/DeviceHelpScreen.kt`
- Create: `app/src/test/java/com/carepill/family/feature/settings/SettingsViewModelTest.kt`
- Create: `app/src/androidTest/java/com/carepill/family/feature/settings/SettingsScreenTest.kt`
- Modify: `app/src/main/java/com/carepill/family/app/CarePillApp.kt`

**Interfaces:**
- Consumes: member repository, `PermissionHealth`, Android settings intents.
- Produces: first-run staged permission education, current permission health, member archive flow, help content.

- [ ] **Step 1: Write permission-step tests**

```kotlin
@Test fun onboarding_requests_one_missing_capability_at_a_time() {
    val state = viewModel.stateFor(PermissionSnapshot(false, false, false))
    assertEquals(PermissionStep.NOTIFICATIONS, state.nextStep)
    assertEquals("允许通知后，CarePill 才能在后台提醒吃药。", state.explanation)
}
```

- [ ] **Step 2: Run tests and verify failure**

Run: `./gradlew testDebugUnitTest --tests '*SettingsViewModelTest'`

Expected: FAIL because settings state is unresolved.

- [ ] **Step 3: Implement settings and onboarding**

Request notifications first, then exact alarms, then full-screen capability. Each step displays an explanation before launching the system dialog/page. Re-check in `onResume`; never assume the user granted access. Settings shows current status for all three capabilities.

Member archive requires confirmation text explaining that future reminders stop and history remains. On archive, archive the member's active plans, cancel their pending alarms, and reconcile remaining plans.

The help page provides generic steps plus a Redmi/Xiaomi note to check notification, alarms/reminders, auto-start if available, and battery restrictions. Do not claim a vendor setting exists without checking the installed device UI.

- [ ] **Step 4: Run settings tests and commit**

Run: `./gradlew testDebugUnitTest --tests '*SettingsViewModelTest' connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.carepill.family.feature.settings.SettingsScreenTest`

Expected: PASS.

```bash
git add app/src/main/java/com/carepill/family/feature/settings app/src/main/java/com/carepill/family/app/CarePillApp.kt app/src/test app/src/androidTest
git commit -m "feat: add settings and permission guidance"
```

### Task 13: Implement Versioned Backup and Atomic Restore

**Files:**
- Create: `app/src/main/java/com/carepill/family/feature/settings/backup/BackupModels.kt`
- Create: `app/src/main/java/com/carepill/family/feature/settings/backup/BackupCodec.kt`
- Create: `app/src/main/java/com/carepill/family/feature/settings/backup/BackupManager.kt`
- Create: `app/src/test/java/com/carepill/family/feature/settings/backup/BackupCodecTest.kt`
- Create: `app/src/androidTest/java/com/carepill/family/feature/settings/backup/BackupManagerTest.kt`
- Modify: `app/src/main/java/com/carepill/family/feature/settings/SettingsViewModel.kt`
- Modify: `app/src/main/java/com/carepill/family/feature/settings/SettingsScreen.kt`

**Interfaces:**
- Consumes: all Room DAOs, database transactions, coordinator reconcile-all.
- Produces: `.carepill` JSON format version 1, preview, export, validation, overwrite restore with rollback.

- [ ] **Step 1: Write codec round-trip and rejection tests**

```kotlin
@Test fun backup_round_trip_preserves_snapshots_and_statuses() {
    val original = backupFixture(status = DoseStatus.MANUALLY_RECORDED, noteSnapshot = "饭后服用")
    assertEquals(original, codec.decode(codec.encode(original)))
}

@Test fun newer_backup_version_is_rejected() {
    val error = assertFailsWith<BackupException.UnsupportedVersion> { codec.decode("""{"formatVersion":2}""") }
    assertEquals(2, error.version)
}
```

- [ ] **Step 2: Run codec tests and verify failure**

Run: `./gradlew testDebugUnitTest --tests '*BackupCodecTest'`

Expected: FAIL because codec and serializable DTOs are unresolved.

- [ ] **Step 3: Implement strict versioned DTOs and validation**

```kotlin
@Serializable
data class CarePillBackup(
    val formatVersion: Int = 1,
    val exportedAtEpochMillis: Long,
    val members: List<MemberBackup>,
    val plans: List<PlanBackup>,
    val reminderTimes: List<ReminderTimeBackup>,
    val doseEvents: List<DoseEventBackup>,
)

data class BackupPreview(val exportedAt: Instant, val memberCount: Int, val planCount: Int, val eventCount: Int)
```

Reject unknown enum values, duplicate IDs, orphaned required references, invalid times, invalid date ranges, and format versions other than 1. Configure JSON with `ignoreUnknownKeys = false` and `exceptionsWithDebugInfo = false` so health data is not copied into exception logs.

- [ ] **Step 4: Implement system document export and atomic overwrite restore**

Settings launches `ACTION_CREATE_DOCUMENT` with MIME `application/json` and default filename `CarePill-YYYY-MM-DD.carepill`, and `ACTION_OPEN_DOCUMENT` for restore. `BackupManager.preview(uri)` validates before UI confirmation.

`restore(uri)` reads/validates first, creates an internal temporary database export, then replaces all tables inside one Room transaction in foreign-key order. On failure, rollback leaves the original transaction unchanged. On success, cancel all known alarms and call `coordinator.reconcileAll(now, zone, ReconcileCause.RESTORE)`.

- [ ] **Step 5: Test success and failure atomicity**

```kotlin
@Test fun invalid_restore_keeps_existing_database() = runTest {
    seedCurrentData()
    assertFails { manager.restore(corruptBackupUri) }
    assertEquals(seedSnapshot, repository.exportSnapshot())
}
```

Run: `./gradlew testDebugUnitTest --tests '*BackupCodecTest' connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.carepill.family.feature.settings.backup.BackupManagerTest`

Expected: PASS.

- [ ] **Step 6: Commit backup and restore**

```bash
git add app/src/main/java/com/carepill/family/feature/settings app/src/test app/src/androidTest
git commit -m "feat: add local backup and restore"
```

### Task 14: Complete Boot, Timezone, Permission-Recovery, and Device-Off Reconciliation

**Files:**
- Modify: `app/src/main/java/com/carepill/family/reminder/SystemEventReceiver.kt`
- Modify: `app/src/main/java/com/carepill/family/reminder/ReminderCoordinator.kt`
- Create: `app/src/test/java/com/carepill/family/reminder/SystemReconciliationTest.kt`
- Create: `app/src/androidTest/java/com/carepill/family/reminder/SystemEventReceiverTest.kt`

**Interfaces:**
- Consumes: pending events, active plans, schedule calculator, permission snapshot.
- Produces: deterministic reconcile behavior for boot, time change, timezone change, exact-alarm grant, and overdue events.

- [ ] **Step 1: Write overdue-event tests**

```kotlin
@Test fun boot_within_thirty_minutes_alerts_immediately() = runTest {
    repo.seedScheduled(at = now.minusSeconds(20 * 60))
    coordinator.reconcileAll(now, zone, ReconcileCause.BOOT)
    assertEquals(now, scheduler.alerts.single().at)
}

@Test fun boot_after_thirty_minutes_marks_unable_not_missed() = runTest {
    repo.seedScheduled(at = now.minusSeconds(31 * 60))
    coordinator.reconcileAll(now, zone, ReconcileCause.BOOT)
    assertEquals(DoseStatus.UNABLE_TO_NOTIFY, repo.events.single().status)
    assertEquals(UnableReason.DEVICE_OFF, repo.events.single().unableReason)
}
```

- [ ] **Step 2: Run tests and verify failure**

Run: `./gradlew testDebugUnitTest --tests '*SystemReconciliationTest'`

Expected: FAIL until overdue logic is implemented.

- [ ] **Step 3: Implement cause-specific reconciliation**

For each existing pending event:

- Future event: cancel and reschedule using the current zone/permission state.
- Overdue by at most 30 minutes on boot: schedule alert at `now`.
- Overdue by more than 30 minutes on boot: transition to `UNABLE(DEVICE_OFF)` and ensure next occurrence.
- Overdue while exact/notification permission is missing: transition to the matching `UNABLE` reason.
- Timezone/time change: preserve historical instants, cancel future events, recompute local future occurrences from plans.

Receiver work uses `goAsync()` and `Dispatchers.IO`; it never blocks `onReceive`.

- [ ] **Step 4: Run reconciliation, receiver, and regression tests**

Run: `./gradlew testDebugUnitTest --tests '*SystemReconciliationTest' connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.carepill.family.reminder.SystemEventReceiverTest`

Expected: PASS.

- [ ] **Step 5: Commit system recovery**

```bash
git add app/src/main/java/com/carepill/family/reminder app/src/test/java/com/carepill/family/reminder app/src/androidTest/java/com/carepill/family/reminder
git commit -m "feat: recover reminders after system changes"
```

### Task 15: Polish Accessibility, Empty/Error States, and UI Consistency

**Files:**
- Modify: `app/src/main/java/com/carepill/family/ui/theme/Color.kt`
- Modify: `app/src/main/java/com/carepill/family/ui/theme/Theme.kt`
- Create: `app/src/main/java/com/carepill/family/ui/theme/Type.kt`
- Create: `app/src/main/java/com/carepill/family/ui/components/CarePillComponents.kt`
- Modify: all feature screens created in Tasks 8-13
- Create: `app/src/androidTest/java/com/carepill/family/ui/AccessibilityTest.kt`
- Create: `app/src/androidTest/java/com/carepill/family/ui/LargeFontScreenshotTest.kt`

**Interfaces:**
- Consumes: completed feature states and approved visual direction.
- Produces: consistent warm visual system, content descriptions, minimum touch targets, large-font resilience.

- [ ] **Step 1: Write accessibility assertions**

```kotlin
@Test fun reminder_actions_have_labels_and_large_touch_targets() {
    composeRule.onNodeWithText("我已吃药").assertHasClickAction().assertHeightIsAtLeast(48.dp)
    composeRule.onNodeWithText("稍后 5 分钟").assertHasClickAction().assertHeightIsAtLeast(48.dp)
}
```

- [ ] **Step 2: Run tests and capture current failures**

Run: `./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.package=com.carepill.family.ui`

Expected: FAIL for components that do not yet meet labels, sizes, or large-font layout.

- [ ] **Step 3: Apply the approved design system without changing behavior**

Create focused components for `PrimaryActionButton`, `PermissionBanner`, `MedicationPlanCard`, `StatusLabel`, and `CarePillEmptyState`. Use at least 48 dp touch targets, 16 sp body text, 20-24 sp key headings, and 32 sp next-reminder time. Pair every status color with text. Preserve system font scaling and allow drug/member text to wrap to two lines.

Check all loading, empty, validation, permission, restore-error, and scheduling-error states. Do not add animations beyond short state transitions; honor reduced-motion settings.

- [ ] **Step 4: Run UI, lint, and full test suites**

Run: `./gradlew testDebugUnitTest connectedDebugAndroidTest lintDebug assembleDebug`

Expected: BUILD SUCCESSFUL with no new lint errors.

- [ ] **Step 5: Commit visual and accessibility polish**

```bash
git add app/src/main/java/com/carepill/family/ui app/src/main/java/com/carepill/family/feature app/src/main/java/com/carepill/family/reminder/ReminderScreen.kt app/src/androidTest
git commit -m "feat: polish CarePill accessibility and visuals"
```

### Task 16: Configure Release Signing and Produce Delivery Documentation

**Files:**
- Modify: `.gitignore`
- Modify: `app/build.gradle.kts`
- Create: `keystore.properties.example`
- Create: `docs/INSTALL.md`
- Create: `docs/RELEASE.md`
- Create: `docs/TEST-MATRIX.md`
- Create: `scripts/check-release.sh`

**Interfaces:**
- Consumes: completed application and an operator-provided release keystore outside Git.
- Produces: reproducible signed release APK process, checksum, install/update guidance, GitHub Release checklist.

- [ ] **Step 1: Write the release guard script first**

```bash
#!/usr/bin/env bash
set -euo pipefail
test -f keystore.properties || { echo "Missing keystore.properties" >&2; exit 1; }
./gradlew clean testDebugUnitTest lintRelease assembleRelease
test -f app/build/outputs/apk/release/app-release.apk
shasum -a 256 app/build/outputs/apk/release/app-release.apk
```

Run: `bash scripts/check-release.sh`

Expected: FAIL with `Missing keystore.properties` before any unsigned release is mistaken for the deliverable.

- [ ] **Step 2: Configure signing without committing secrets**

Ignore `keystore.properties`, `*.jks`, and `*.keystore`. Load `storeFile`, `storePassword`, `keyAlias`, and `keyPassword` only when the local properties file exists. `keystore.properties.example` contains key names with empty values, never real secrets.

Set `versionCode = 1`, `versionName = "1.0.0"`, enable R8 resource shrinking for release, and keep Room entities/serialization models only when required by generated code.

- [ ] **Step 3: Write install, release, and device-test documentation**

`docs/INSTALL.md` covers unknown-app installation, first-run permissions, Redmi battery checks, update-over-existing-install, backup-before-uninstall, and the fact that uninstall removes private data.

`docs/RELEASE.md` covers keystore creation and offline backup, release build command, SHA-256 publication, GitHub Release attachment, package/signature stability, and Android developer verification preparation.

`docs/TEST-MATRIX.md` has rows for API 26, 31, 33, 34, 36, Redmi Note 14 Pro, and one available non-Xiaomi device; columns cover install, permission denial/grant, app swiped away, lock screen, silent mode, Do Not Disturb, snooze, expiry, reboot, timezone, backup, restore, and upgrade.

- [ ] **Step 4: Run pre-release verification without claiming unavailable hardware results**

Run: `./gradlew clean testDebugUnitTest lintRelease assembleDebug`

Expected: BUILD SUCCESSFUL.

Run on each available emulator/device: `./gradlew connectedDebugAndroidTest`

Expected: PASS for each attached target. Record exact device/API and result in `docs/TEST-MATRIX.md`; leave an unrun device cell as `Not run`, never `Pass`.

- [ ] **Step 5: Generate the signed APK when the user supplies the keystore decision**

Run: `bash scripts/check-release.sh`

Expected: signed `app/build/outputs/apk/release/app-release.apk` and a printed SHA-256 value. Copy for delivery as `CarePill-1.0.0.apk` without modifying its contents.

Verify signature:

```bash
apksigner verify --verbose --print-certs app/build/outputs/apk/release/app-release.apk
```

Expected: `Verified` and the expected signer certificate digest.

- [ ] **Step 6: Commit release configuration and docs**

```bash
git add .gitignore app/build.gradle.kts keystore.properties.example docs/INSTALL.md docs/RELEASE.md docs/TEST-MATRIX.md scripts/check-release.sh
git commit -m "docs: add CarePill release workflow"
```

### Task 17: Final End-to-End Acceptance and APK Handoff

**Files:**
- Modify: `docs/TEST-MATRIX.md`
- Create: `docs/ACCEPTANCE.md`
- No production code changes unless a failing acceptance case is first reproduced by a focused test.

**Interfaces:**
- Consumes: all completed tasks and signed APK.
- Produces: evidence-backed acceptance report and final APK handoff.

- [ ] **Step 1: Run the complete automated verification from a clean checkout state**

Run:

```bash
./gradlew clean testDebugUnitTest connectedDebugAndroidTest lintRelease assembleRelease
```

Expected: BUILD SUCCESSFUL. Save task summaries, test counts, and APK path in `docs/ACCEPTANCE.md`.

- [ ] **Step 2: Execute the critical manual scenario on Redmi Note 14 Pro**

Create two members. Create one daily multi-time plan and one Monday/Wednesday/Friday plan. Verify:

1. Next-reminder ordering.
2. Weekly picker hidden in daily mode.
3. Note appears on the reminder.
4. Taken action records once.
5. Snooze 5 and 10 minutes restart the 30-minute window.
6. Pause today cancels remaining and snoozed events without adding missed count.
7. A 30-minute unconfirmed alert becomes missed.
8. Manual correction preserves the original scheduled time and correction marker.
9. Editing/deleting a plan leaves history snapshots unchanged.
10. Backup, uninstall/reinstall, and restore reproduce the data.
11. Reboot rebuilds future reminders.
12. Permission denial displays a persistent warning and never creates false missed data.

Record timestamps, device OS/build, and deviations in `docs/ACCEPTANCE.md`.

- [ ] **Step 3: Verify install and upgrade identity**

Install version 1.0.0, create sample data, install a rebuild signed by the same key using `adb install -r`, and confirm data remains. Attempting a differently signed APK must fail; document that as the expected Android safety behavior.

- [ ] **Step 4: Fix only reproduced failures through TDD**

For each failure: add the smallest unit/instrumented test that reproduces it, run the test to see it fail, patch only the responsible file, rerun the focused test, then rerun the complete verification command. Commit each independent fix as `fix: <observable behavior>`.

- [ ] **Step 5: Finalize evidence and commit acceptance report**

```bash
git add docs/TEST-MATRIX.md docs/ACCEPTANCE.md
git commit -m "test: document CarePill acceptance results"
```

- [ ] **Step 6: Hand off exact artifacts**

Provide `CarePill-1.0.0.apk`, its SHA-256 digest, the signer certificate digest, `docs/INSTALL.md`, and a link to `docs/ACCEPTANCE.md`. Do not claim GitHub publication until a Release exists and the attached APK checksum matches the locally verified artifact.

## Spec Coverage Matrix

| Approved requirement | Implemented and verified by |
|---|---|
| 一台手机管理多个家庭成员 | Tasks 3, 8, 12 |
| 每天、每周多选、同一计划多个提醒时间 | Tasks 2, 3, 8 |
| 药名历史、用量、开始/结束日期、备注 | Tasks 3, 8 |
| 首页下一次提醒排序和暂停今日 | Tasks 5, 9 |
| 铃声 60 秒、全屏 2 分钟、30 分钟漏服 | Tasks 4, 6, 10 |
| 稍后 5/10 分钟并重新计算漏服窗口 | Tasks 4, 6, 10 |
| 已服药、漏服、手动补记和基础统计 | Tasks 4, 11 |
| 编辑、删除和成员归档后保留历史快照 | Tasks 3, 8, 12 |
| Android 权限引导与全屏降级通知 | Tasks 6, 9, 12 |
| 关机、重启、时间和时区变化恢复 | Tasks 5, 6, 14 |
| 本地 `.carepill` 备份与覆盖恢复 | Task 13 |
| 无账号、无网络、无云同步 | Tasks 1, 16, 17 |
| 浅暖色、大按钮、大字体和可访问性 | Tasks 1, 8-12, 15 |
| Android 8+ 与红米 Note 14 Pro 验收 | Tasks 1, 16, 17 |
| 固定包名、正式签名 APK 和 GitHub Release 流程 | Tasks 1, 16, 17 |

## Execution Notes

- Read the design spec and this entire plan before Task 1.
- Before implementation, create an isolated worktree with `superpowers:using-git-worktrees` unless the user explicitly chooses the current clean workspace.
- Prefer `superpowers:subagent-driven-development` so each task receives fresh implementation and two-stage review.
- Do not batch several task commits together; each task's commit is its rollback and review boundary.
- Android emulator or physical-device absence blocks only the corresponding instrumentation/manual evidence, not JVM implementation work. Mark unrun checks honestly and continue safe work until hardware input is required.
