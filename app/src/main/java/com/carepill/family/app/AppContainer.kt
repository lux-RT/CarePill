package com.carepill.family.app

import android.content.Context
import com.carepill.family.core.schedule.DefaultReminderStateMachine
import com.carepill.family.core.schedule.DefaultScheduleCalculator
import com.carepill.family.data.CarePillRepository
import com.carepill.family.data.RoomCarePillRepository
import com.carepill.family.data.local.CarePillDatabase
import com.carepill.family.feature.settings.backup.BackupManager
import com.carepill.family.feature.settings.backup.FileTempSnapshotStore
import com.carepill.family.reminder.AlarmScheduler
import com.carepill.family.reminder.AndroidAlarmScheduler
import com.carepill.family.reminder.DefaultReminderCoordinator
import com.carepill.family.reminder.NotificationController
import com.carepill.family.reminder.ReminderCoordinator
import com.carepill.family.reminder.ReminderPresentationStopper
import com.carepill.family.reminder.ReminderService
import com.carepill.family.reminder.ReminderOperationGate
import com.carepill.family.reminder.ReminderPermissionProvider
import com.carepill.family.reminder.PermissionSnapshot

/** The single owner of application-scoped data and reminder dependencies. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: CarePillDatabase by lazy { CarePillDatabase.create(appContext) }
    val repository: CarePillRepository by lazy { RoomCarePillRepository(database) }
    val alarmScheduler: AlarmScheduler by lazy { AndroidAlarmScheduler(appContext) }
    val notificationController: NotificationController by lazy { NotificationController(appContext) }
    val reminderOperationGate = ReminderOperationGate()
    val reminderCoordinator: ReminderCoordinator by lazy {
        DefaultReminderCoordinator(
            repository,
            DefaultScheduleCalculator(),
            DefaultReminderStateMachine(),
            alarmScheduler,
            ReminderPresentationStopper { eventId -> ReminderService.stop(appContext, eventId) },
            reminderOperationGate,
            ReminderPermissionProvider { PermissionSnapshot.from(appContext) },
        )
    }
    val backupManager: BackupManager by lazy {
        BackupManager(
            appContext.contentResolver,
            database,
            reminderCoordinator,
            alarmScheduler,
            ReminderPresentationStopper { eventId -> ReminderService.stop(appContext, eventId) },
            operationGate = reminderOperationGate,
            tempSnapshotStore = FileTempSnapshotStore(java.io.File(appContext.cacheDir, "restore-snapshots")),
        )
    }
}
