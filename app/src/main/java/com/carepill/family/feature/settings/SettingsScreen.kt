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
import java.time.LocalDate

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onHelpClick: () -> Unit,
    onPermissionSettings: (HomePermissionReason) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsState()
    val restoreUri = remember { mutableStateOf<Uri?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let(viewModel::exportBackup)
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        restoreUri.value = uri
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
        Button(onClick = onHelpClick, modifier = Modifier.fillMaxWidth()) { Text("设备帮助") }
        Text("备份与恢复", style = MaterialTheme.typography.titleLarge)
        Button(
            enabled = !state.isBackingUp && !state.isRestoring,
            onClick = { exportLauncher.launch("CarePill-${LocalDate.now()}.carepill") },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (state.isBackingUp) "正在备份…" else "导出本地备份") }
        Button(
            enabled = !state.isBackingUp && !state.isRestoring && state.restorePreview == null,
            onClick = { restoreLauncher.launch(arrayOf("application/json")) },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (state.isRestoring) "正在读取…" else "从备份恢复") }
        Text("成员", style = MaterialTheme.typography.titleLarge)
        state.members.forEach { member ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(16.dp)) {
                    Text(member.name, modifier = Modifier.weight(1f))
                    TextButton(onClick = { viewModel.showArchiveConfirmation(member.id) }) { Text("归档") }
                }
            }
        }
        var showEditor = remember { androidx.compose.runtime.mutableStateOf(false) }
        Button(onClick = { showEditor.value = true }, modifier = Modifier.fillMaxWidth()) { Text("新增成员") }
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
                TextButton(onClick = { viewModel.archiveMember(memberId) }) { Text("确认归档") }
            },
            dismissButton = { TextButton(onClick = viewModel::dismissArchiveConfirmation) { Text("取消") } },
        )
    }
    state.restorePreview?.let { preview ->
        AlertDialog(
            onDismissRequest = { restoreUri.value = null; viewModel.dismissRestoreConfirmation() },
            title = { Text("覆盖现有数据？") },
            text = { Text("将恢复 ${preview.memberCount} 位成员、${preview.planCount} 个用药计划和 ${preview.eventCount} 条记录。此操作会覆盖当前所有本地数据，且无法撤销。") },
            confirmButton = {
                TextButton(onClick = {
                    restoreUri.value?.let(viewModel::confirmRestore)
                    restoreUri.value = null
                }) { Text("确认覆盖恢复") }
            },
            dismissButton = { TextButton(onClick = { restoreUri.value = null; viewModel.dismissRestoreConfirmation() }) { Text("取消") } },
        )
    }
}
