package com.carepill.family.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.carepill.family.ui.components.StatusLabel
import com.carepill.family.ui.components.StatusTone

@Composable
fun PermissionOnboardingScreen(
    state: SettingsUiState,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("提醒权限", style = MaterialTheme.typography.titleLarge)
            state.permissionStatuses.forEach { status ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(status.label, modifier = Modifier.weight(1f))
                    StatusLabel(
                        text = if (status.granted) "已开启" else "未开启",
                        tone = if (status.granted) StatusTone.SUCCESS else StatusTone.WARNING,
                    )
                }
            }
            if (state.nextStep != PermissionStep.COMPLETE) {
                Text(state.explanation)
                Button(onClick = onAction, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(permissionActionLabel(state.nextStep))
                }
            } else {
                Text(state.explanation)
            }
        }
    }
}

private fun permissionActionLabel(step: PermissionStep): String = when (step) {
    PermissionStep.NOTIFICATIONS -> "允许通知"
    PermissionStep.EXACT_ALARMS -> "设置精确闹钟"
    PermissionStep.FULL_SCREEN -> "设置全屏提醒"
    PermissionStep.COMPLETE -> "权限已完成"
}
