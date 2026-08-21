package com.carepill.family.feature.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.carepill.family.feature.home.HomePermissionReason
import com.carepill.family.ui.components.PrimaryActionButton
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onHelpClick: () -> Unit,
    onPermissionSettings: (HomePermissionReason) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsState()
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let(viewModel::exportBackup)
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::previewRestore)
    }
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("设置", style = MaterialTheme.typography.headlineMedium)
        PermissionOnboardingHost(
            viewModel = viewModel,
            onPermissionSettings = onPermissionSettings,
        )
        PrimaryActionButton("设备帮助", onHelpClick, modifier = Modifier.fillMaxWidth())
        Text("备份与恢复", style = MaterialTheme.typography.titleLarge)
        PrimaryActionButton(
            label = if (state.isBackingUp) "正在备份…" else "导出本地备份",
            enabled = !state.isBackingUp && !state.isRestoring,
            onClick = { exportLauncher.launch("CarePill-${LocalDate.now()}.carepill") },
            modifier = Modifier.fillMaxWidth(),
        )
        PrimaryActionButton(
            label = if (state.isRestoring) "正在读取…" else "从备份恢复",
            enabled = !state.isBackingUp && !state.isRestoring && state.restorePreview == null,
            onClick = { restoreLauncher.launch(arrayOf("application/json")) },
            modifier = Modifier.fillMaxWidth(),
        )
        Text(PRIVACY_WARNING, style = MaterialTheme.typography.bodySmall)
        state.backupExportMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        Text("成员", style = MaterialTheme.typography.titleLarge)
        state.members.forEach { member ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(16.dp)) {
                    Text(member.name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 2)
                    TextButton(onClick = { viewModel.showArchiveConfirmation(member.id) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("归档") }
                }
            }
        }
        var showEditor = remember { androidx.compose.runtime.mutableStateOf(false) }
        PrimaryActionButton("新增成员", { showEditor.value = true }, modifier = Modifier.fillMaxWidth())
        if (showEditor.value) {
            MemberEditor(
                onDismiss = { showEditor.value = false },
                onCreated = { name -> viewModel.createMember(name); showEditor.value = false },
            )
        }
        state.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        state.archiveWarning?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        state.backupWarning?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
    state.archiveMemberId?.let { memberId ->
        AlertDialog(
            onDismissRequest = viewModel::dismissArchiveConfirmation,
            title = { Text("归档成员？") },
            text = { Text("归档后将停止未来提醒，但历史记录会保留。") },
            confirmButton = {
                TextButton(onClick = { viewModel.archiveMember(memberId) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("确认归档") }
            },
            dismissButton = { TextButton(onClick = viewModel::dismissArchiveConfirmation, modifier = Modifier.heightIn(min = 48.dp)) { Text("取消") } },
        )
    }
    state.restorePreview?.let { preview ->
        AlertDialog(
            onDismissRequest = viewModel::dismissRestoreConfirmation,
            title = { Text("覆盖现有数据？") },
            text = {
                Text("备份导出时间：${formatExportedAt(preview.exportedAt)}\n将恢复 ${preview.memberCount} 位成员、${preview.planCount} 个用药计划和 ${preview.eventCount} 条记录。此操作会覆盖当前所有本地数据，且无法撤销。\n\n$PRIVACY_WARNING")
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.confirmRestore()
                }, modifier = Modifier.heightIn(min = 48.dp)) { Text("确认覆盖恢复") }
            },
            dismissButton = { TextButton(onClick = viewModel::dismissRestoreConfirmation, modifier = Modifier.heightIn(min = 48.dp)) { Text("取消") } },
        )
    }
}

internal const val PRIVACY_WARNING = "备份包含家人姓名和用药历史等健康数据，请勿公开上传或分享给无关人员。"

internal fun formatExportedAt(exportedAt: java.time.Instant): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM).withZone(ZoneId.systemDefault()).format(exportedAt)
