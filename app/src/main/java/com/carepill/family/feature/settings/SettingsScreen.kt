package com.carepill.family.feature.settings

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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.carepill.family.feature.home.HomePermissionReason

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onHelpClick: () -> Unit,
    onPermissionSettings: (HomePermissionReason) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsState()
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
}
