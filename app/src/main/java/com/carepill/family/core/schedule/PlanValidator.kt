package com.carepill.family.core.schedule

import com.carepill.family.core.model.FrequencyType
import com.carepill.family.core.model.PlanDraft
import com.carepill.family.core.model.PlanValidation

object PlanValidator {
    fun validate(draft: PlanDraft): PlanValidation {
        val normalized = draft.copy(
            medicineName = draft.medicineName.trim(),
            dosage = draft.dosage.trim(),
            note = draft.note.trim(),
        )
        val errors = buildMap {
            if (normalized.memberId == null) put("memberId", "请选择服药成员")
            if (normalized.medicineName.isEmpty()) put("medicineName", "请输入药名")
            if (normalized.times.isEmpty()) put("times", "请至少添加一个提醒时间")
            else if (normalized.times.distinct().size != normalized.times.size) put("times", "提醒时间不能重复")
            if (normalized.frequency == FrequencyType.WEEKLY && normalized.weekDays.isEmpty()) {
                put("weekDays", "请至少选择一天")
            }
            if (normalized.endDate?.isBefore(normalized.startDate) == true) {
                put("endDate", "结束日期不能早于开始日期")
            }
        }
        return PlanValidation(normalized, errors)
    }
}
