package com.carepill.family.feature.records

import com.carepill.family.core.model.UnableReason

enum class RepairTarget { NOTIFICATION_SETTINGS, EXACT_ALARM_SETTINGS, DEVICE_HELP }

fun repairTarget(reason: UnableReason): RepairTarget = when (reason) {
    UnableReason.NOTIFICATION_PERMISSION -> RepairTarget.NOTIFICATION_SETTINGS
    UnableReason.EXACT_ALARM_PERMISSION -> RepairTarget.EXACT_ALARM_SETTINGS
    UnableReason.DEVICE_OFF, UnableReason.SCHEDULING_ERROR -> RepairTarget.DEVICE_HELP
}

fun repairActionLabel(reason: UnableReason): String = when (repairTarget(reason)) {
    RepairTarget.NOTIFICATION_SETTINGS, RepairTarget.EXACT_ALARM_SETTINGS -> "修复提醒权限"
    RepairTarget.DEVICE_HELP -> "查看提醒故障帮助"
}
