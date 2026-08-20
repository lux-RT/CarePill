package com.carepill.family.app

import android.app.Application
import com.carepill.family.reminder.ReminderCoordinator

class CarePillApplication : Application() {
    val container by lazy { AppContainer(this) }

    /** Kept as the receiver-facing accessor while the container owns the instance. */
    val reminderCoordinator: ReminderCoordinator
        get() = container.reminderCoordinator
}
