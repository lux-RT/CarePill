package com.carepill.family.feature.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import com.carepill.family.ui.components.CarePillEmptyState
import com.carepill.family.ui.components.PrimaryActionButton
import com.carepill.family.ui.components.PermissionBanner as SharedPermissionBanner

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onAddClick: () -> Unit,
    onEditClick: (Long) -> Unit,
    onPermissionSettings: (HomePermissionReason) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
                viewModel.refreshHome()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("首页", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        state.permissionBanner?.let { PermissionBanner(it, onPermissionSettings) }
        state.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyLarge) }
        if (state.isLoading) {
            CircularProgressIndicator(modifier = Modifier.padding(24.dp))
            Text("正在加载用药计划…", style = MaterialTheme.typography.bodyLarge)
        } else if (state.plans.isEmpty()) {
            EmptyHomeState(onAddClick)
        } else {
            state.next?.let { NextReminderHero(it, state.zoneId) }
            state.plans.forEach { plan ->
                HomePlanCard(plan, state.zoneId, plan.id !in state.pendingPlanIds, { onEditClick(plan.id) }) { paused ->
                    viewModel.onPauseChanged(plan.id, paused)
                }
            }
            PrimaryActionButton("添加用药计划", onAddClick, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun PermissionBanner(banner: HomePermissionBanner, onSettings: (HomePermissionReason) -> Unit) {
    SharedPermissionBanner(
        title = banner.title,
        description = permissionDescription(banner.reason),
        actionLabel = banner.actionLabel,
        onAction = { onSettings(banner.reason) },
    )
}

@Composable
private fun NextReminderHero(plan: HomePlanUi, zoneId: ZoneId) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text("下一次提醒", style = MaterialTheme.typography.labelLarge)
            Text(plan.memberName, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(formatTime(plan.nextAt, zoneId), style = MaterialTheme.typography.displaySmall)
            Text("${plan.medicineName} · ${plan.dosage}", style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun HomePlanCard(plan: HomePlanUi, zoneId: ZoneId, enabled: Boolean, onClick: () -> Unit, onPauseChanged: (Boolean) -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(plan.memberName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 2)
                    Text(plan.medicineName, style = MaterialTheme.typography.bodyLarge, maxLines = 2)
                    Text("${plan.dosage} · ${plan.frequencySummary} · ${formatTime(plan.nextAt, zoneId)}", style = MaterialTheme.typography.bodyLarge, maxLines = 2)
                }
                Switch(
                    checked = plan.pausedToday,
                    enabled = enabled,
                    onCheckedChange = onPauseChanged,
                    modifier = Modifier.semantics {
                        contentDescription = "暂停今日提醒"
                        stateDescription = if (plan.pausedToday) "已暂停今日提醒" else "今日提醒开启"
                    },
                )
            }
            Text("暂停今日提醒", style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun EmptyHomeState(onAddClick: () -> Unit) {
    CarePillEmptyState("还没有用药计划", "添加用药计划", onAddClick, modifier = Modifier.padding(vertical = 60.dp))
}

private fun permissionDescription(reason: HomePermissionReason): String = when (reason) {
    HomePermissionReason.NOTIFICATIONS -> "通知权限关闭，提醒不会显示。"
    HomePermissionReason.EXACT_ALARMS -> "精确闹钟权限关闭，提醒时间可能不准确。"
    HomePermissionReason.FULL_SCREEN -> "全屏提醒权限关闭，将使用通知提醒。"
}

private fun formatTime(at: Instant?, zoneId: ZoneId): String =
    at?.atZone(zoneId)?.format(DateTimeFormatter.ofPattern("HH:mm")) ?: "今天没有提醒"
