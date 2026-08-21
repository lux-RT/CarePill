package com.carepill.family.app

import com.carepill.family.reminder.PermissionSnapshot

sealed interface Destination {
    val route: String
    val label: String
    val hidesBottomBar: Boolean

    data object Home : Destination {
        override val route = "home"
        override val label = "首页"
        override val hidesBottomBar = false
    }

    data object Records : Destination {
        override val route = "records"
        override val label = "记录"
        override val hidesBottomBar = false
    }

    data object Settings : Destination {
        override val route = "settings"
        override val label = "设置"
        override val hidesBottomBar = false
    }

    data object DeviceHelp : Destination {
        override val route = "device_help"
        override val label = "设备帮助"
        override val hidesBottomBar = true
    }

    data object PermissionOnboarding : Destination {
        override val route = "permission_onboarding"
        override val label = "提醒权限引导"
        override val hidesBottomBar = true
    }

    data class PlanEditor(val planId: Long? = null) : Destination {
        override val route = planId?.let { "plan_editor?planId=$it" } ?: "plan_editor"
        override val label = "编辑计划"
        override val hidesBottomBar = true

        companion object {
            const val routePattern = "plan_editor?planId={planId}"
        }
    }
}

fun startDestinationFor(snapshot: PermissionSnapshot): Destination =
    if (snapshot.notifications && snapshot.exactAlarms && snapshot.fullScreen) {
        Destination.Home
    } else {
        Destination.PermissionOnboarding
    }
