package com.carepill.family.data.local

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        CarePillDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    @Test
    fun versionOneSchemaCreatesAllPersistentTables() {
        helper.createDatabase(TEST_DATABASE, 1).use { database ->
            database.query(
                "SELECT name FROM sqlite_master WHERE type = 'table' AND name IN " +
                    "('members', 'medication_plans', 'reminder_times', 'dose_events')",
            ).use { cursor ->
                assertEquals(4, cursor.count)
            }
        }
    }

    private companion object {
        const val TEST_DATABASE = "carepill-migration-test"
    }
}
