package com.carepill.family.feature.settings

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.carepill.family.core.model.DoseEvent
import com.carepill.family.core.model.HomePlan
import com.carepill.family.core.model.InstantRange
import com.carepill.family.core.model.MedicationPlan
import com.carepill.family.core.model.Member
import com.carepill.family.core.model.PlanDraft
import com.carepill.family.core.model.ReminderTimeSlot
import com.carepill.family.core.schedule.DoseAction
import com.carepill.family.data.CarePillRepository
import com.carepill.family.feature.settings.backup.BackupExport
import com.carepill.family.feature.settings.backup.BackupOperations
import com.carepill.family.feature.settings.backup.BackupPreview
import com.carepill.family.feature.settings.backup.RestoreResult
import com.carepill.family.reminder.ApplyResult
import com.carepill.family.reminder.PermissionSnapshot
import com.carepill.family.reminder.ReconcileCause
import com.carepill.family.reminder.ReminderCoordinator
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsViewModelBackupTest {
    @Test fun export_exposes_selected_location() {
        val backup = FakeBackup()
        val viewModel = viewModel(backup)

        viewModel.exportBackup(Uri.parse("content://carepill/backup"))

        assertTrue(backup.exported.await(2, TimeUnit.SECONDS))
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        assertEquals("已保存到所选位置：CarePill.carepill", viewModel.state.value.backupExportMessage)
    }

    @Test fun restore_cancellation_does_not_emit_a_false_failure() {
        val backup = FakeBackup(restoreCancellation = true)
        val viewModel = viewModel(backup)

        viewModel.previewRestore(Uri.parse("content://carepill/backup"))
        assertTrue(backup.previewed.await(2, TimeUnit.SECONDS))
        viewModel.confirmRestore()

        assertTrue(backup.restored.await(2, TimeUnit.SECONDS))
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        assertEquals(null, viewModel.state.value.errorMessage)
        assertFalse(viewModel.state.value.isRestoring)
    }

    private fun viewModel(backup: BackupOperations) = SettingsViewModel(NoopRepository(), NoopCoordinator(), { PermissionSnapshot(true, true, true) }, backupManager = backup)

    private class FakeBackup(private val restoreCancellation: Boolean = false) : BackupOperations {
        val exported = CountDownLatch(1)
        val previewed = CountDownLatch(1)
        val restored = CountDownLatch(1)
        override suspend fun preview(uri: Uri): BackupPreview {
            previewed.countDown()
            return BackupPreview(Instant.EPOCH, 1, 1, 1)
        }
        override suspend fun export(uri: Uri): BackupExport {
            exported.countDown()
            return BackupExport("CarePill.carepill", "已保存到所选位置：CarePill.carepill")
        }
        override suspend fun restore(uri: Uri): RestoreResult {
            restored.countDown()
            if (restoreCancellation) throw CancellationException("cancelled")
            return RestoreResult.Restored
        }
    }

    private class NoopCoordinator : ReminderCoordinator {
        override suspend fun reconcilePlan(planId: Long, now: Instant, zoneId: ZoneId) = Unit
        override suspend fun apply(eventId: Long, action: DoseAction, now: Instant, zoneId: ZoneId): ApplyResult = ApplyResult.Missing
        override suspend fun pauseToday(planId: Long, date: LocalDate, now: Instant, zoneId: ZoneId) = Unit
        override suspend fun resumeToday(planId: Long, now: Instant, zoneId: ZoneId) = Unit
        override suspend fun reconcileAll(now: Instant, zoneId: ZoneId, cause: ReconcileCause) = Unit
    }

    private class NoopRepository : CarePillRepository {
        override fun observeHome(now: Instant, zoneId: ZoneId) = emptyFlow<List<HomePlan>>()
        override fun observeRecords(range: InstantRange, memberId: Long?) = emptyFlow<List<DoseEvent>>()
        override suspend fun savePlan(planId: Long?, draft: PlanDraft) = 0L
        override suspend fun archivePlan(planId: Long, at: Instant) = Unit
        override suspend fun setPausedDate(planId: Long, date: LocalDate?) = Unit
        override suspend fun activePlans(): List<MedicationPlan> = emptyList()
        override suspend fun plan(planId: Long): MedicationPlan? = null
        override suspend fun event(eventId: Long): DoseEvent? = null
        override suspend fun saveEvent(event: DoseEvent) = event.id
        override suspend fun pendingEvents(planId: Long): List<DoseEvent> = emptyList()
        override suspend fun reminderTimeSlots(planId: Long): List<ReminderTimeSlot> = emptyList()
        override suspend fun replacePendingEvents(planId: Long, events: List<DoseEvent>): List<DoseEvent> = emptyList()
        override fun observeMembers() = emptyFlow<List<Member>>()
        override suspend fun activePlanIdsForMember(memberId: Long): List<Long> = emptyList()
        override suspend fun archiveMember(memberId: Long, at: Instant) = Unit
    }
}
