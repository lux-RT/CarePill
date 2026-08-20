package com.carepill.family.feature.home

import com.carepill.family.core.model.FrequencyType
import java.time.Instant
import java.time.ZoneId

enum class HomePermissionReason { NOTIFICATIONS, EXACT_ALARMS, FULL_SCREEN }

data class HomePermissionBanner(
    val reason: HomePermissionReason,
    val title: String = "提醒权限尚未完整开启",
    val actionLabel: String = "去设置",
)

data class HomePlanUi(
    val id: Long,
    val memberName: String,
    val medicineName: String,
    val dosage: String,
    val frequency: FrequencyType,
    val frequencySummary: String,
    val nextAt: Instant?,
    val pausedToday: Boolean,
)

data class HomeUiState(
    val isLoading: Boolean = true,
    val zoneId: ZoneId = ZoneId.systemDefault(),
    val plans: List<HomePlanUi> = emptyList(),
    val next: HomePlanUi? = null,
    val permissionBanner: HomePermissionBanner? = null,
    val pendingPlanIds: Set<Long> = emptySet(),
    val errorMessage: String? = null,
) {
    val nextReminder: HomePlanUi? get() = next
}
