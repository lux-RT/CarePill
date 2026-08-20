package com.carepill.family.data.local

import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [MemberEntity::class, MedicationPlanEntity::class, ReminderTimeEntity::class, DoseEventEntity::class],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class CarePillDatabase : RoomDatabase() {
    abstract fun memberDao(): MemberDao
    abstract fun planDao(): PlanDao
    abstract fun reminderTimeDao(): ReminderTimeDao
    abstract fun doseEventDao(): DoseEventDao

    companion object {
        fun create(context: android.content.Context): CarePillDatabase = Room.databaseBuilder(
            context.applicationContext,
            CarePillDatabase::class.java,
            "carepill.db",
        ).build()
    }
}
