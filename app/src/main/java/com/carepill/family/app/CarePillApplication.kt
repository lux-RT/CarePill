package com.carepill.family.app

import android.app.Application
import com.carepill.family.core.schedule.DefaultReminderStateMachine
import com.carepill.family.core.schedule.DefaultScheduleCalculator
import com.carepill.family.data.RoomCarePillRepository
import com.carepill.family.data.local.CarePillDatabase
import com.carepill.family.reminder.AndroidAlarmScheduler
import com.carepill.family.reminder.DefaultReminderCoordinator
import com.carepill.family.reminder.ReminderCoordinator

class CarePillApplication : Application() {
    private val database by lazy { CarePillDatabase.create(this) }
    private val repository by lazy { RoomCarePillRepository(database) }
    private val scheduler by lazy { AndroidAlarmScheduler(this) }

    val reminderCoordinator: ReminderCoordinator by lazy {
        DefaultReminderCoordinator(
            repository,
            DefaultScheduleCalculator(),
            DefaultReminderStateMachine(),
            scheduler,
        )
    }
}
