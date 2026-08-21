package com.carepill.family.feature.records

import com.carepill.family.core.model.DoseEvent
import com.carepill.family.core.model.Member
import com.carepill.family.core.model.DoseStatus
import com.carepill.family.ui.components.StatusTone
import java.time.Instant
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

data class RecordRowUi(
    val event: DoseEvent,
    val scheduledLocalTime: LocalDateTime,
    val memberName: String,
    val medicineName: String,
    val dosage: String,
    val note: String,
)

data class RecordsUiState(
    val isLoading: Boolean = true,
    val month: YearMonth = YearMonth.now(),
    val zoneId: ZoneId = ZoneId.systemDefault(),
    val range: com.carepill.family.core.model.InstantRange? = null,
    val selectedMemberId: Long? = null,
    val members: List<Member> = emptyList(),
    val takenCount: Int = 0,
    val missedCount: Int = 0,
    val records: List<RecordRowUi> = emptyList(),
    val correctionEventId: Long? = null,
    val pendingCorrectionIds: Set<Long> = emptySet(),
    val errorMessage: String? = null,
)

internal fun YearMonth.toInstantRange(zoneId: ZoneId): com.carepill.family.core.model.InstantRange =
    com.carepill.family.core.model.InstantRange(
        startInclusive = atDay(1).atStartOfDay(zoneId).toInstant(),
        endExclusive = plusMonths(1).atDay(1).atStartOfDay(zoneId).toInstant(),
    )

internal fun DoseEvent.toRecordRow(zoneId: ZoneId): RecordRowUi = RecordRowUi(
    event = this,
    scheduledLocalTime = scheduledAt.atZone(zoneId).toLocalDateTime(),
    memberName = memberNameSnapshot,
    medicineName = medicineNameSnapshot,
    dosage = dosageSnapshot,
    note = noteSnapshot,
)

fun doseStatusLabel(status: com.carepill.family.core.model.DoseStatus): String = when (status) {
    com.carepill.family.core.model.DoseStatus.SCHEDULED -> "待提醒"
    com.carepill.family.core.model.DoseStatus.RINGING -> "提醒中"
    com.carepill.family.core.model.DoseStatus.SNOOZED -> "已延后"
    com.carepill.family.core.model.DoseStatus.TAKEN -> "已服药"
    com.carepill.family.core.model.DoseStatus.MISSED -> "漏服"
    com.carepill.family.core.model.DoseStatus.MANUALLY_RECORDED -> "手动补记"
    com.carepill.family.core.model.DoseStatus.PAUSED_TODAY -> "今日暂停"
    com.carepill.family.core.model.DoseStatus.UNABLE_TO_NOTIFY -> "未能提醒"
}

fun doseStatusTone(status: DoseStatus): StatusTone = when (status) {
    DoseStatus.TAKEN, DoseStatus.MANUALLY_RECORDED -> StatusTone.SUCCESS
    DoseStatus.RINGING, DoseStatus.SNOOZED -> StatusTone.WARNING
    DoseStatus.SCHEDULED, DoseStatus.PAUSED_TODAY -> StatusTone.NEUTRAL
    DoseStatus.MISSED, DoseStatus.UNABLE_TO_NOTIFY -> StatusTone.ERROR
}

fun unableReasonLabel(reason: com.carepill.family.core.model.UnableReason?): String? = reason?.let {
    when (it) {
        com.carepill.family.core.model.UnableReason.DEVICE_OFF -> "设备关机"
        com.carepill.family.core.model.UnableReason.NOTIFICATION_PERMISSION -> "通知权限未开启"
        com.carepill.family.core.model.UnableReason.EXACT_ALARM_PERMISSION -> "精确闹钟权限未开启"
        com.carepill.family.core.model.UnableReason.SCHEDULING_ERROR -> "提醒调度失败"
    }
}
