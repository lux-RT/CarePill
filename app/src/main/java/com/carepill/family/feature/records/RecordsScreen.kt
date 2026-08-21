package com.carepill.family.feature.records

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.carepill.family.core.model.DoseStatus
import com.carepill.family.core.model.UnableReason
import com.carepill.family.ui.components.CarePillEmptyState
import com.carepill.family.ui.components.PrimaryActionButton
import com.carepill.family.ui.components.StatusLabel
import java.time.format.DateTimeFormatter

@Composable
fun RecordsScreen(
    viewModel: RecordsViewModel,
    modifier: Modifier = Modifier,
    onRepair: (UnableReason) -> Unit = {},
) {
    val state by viewModel.state.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    val timeFormatter = remember { DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm") }
    var memberMenuExpanded by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("服药记录", style = MaterialTheme.typography.headlineMedium)
        FlowRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            PrimaryActionButton("上个月", viewModel::previousMonth)
            Text("${state.month.year}年${state.month.monthValue}月", modifier = Modifier.padding(top = 14.dp))
            PrimaryActionButton("下个月", viewModel::nextMonth)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("已服药 ${state.takenCount} 次", modifier = Modifier.weight(1f))
            Text("漏服 ${state.missedCount} 次", modifier = Modifier.weight(1f))
        }
        Column {
            Button(onClick = { memberMenuExpanded = true }) {
                Text(state.members.firstOrNull { it.id == state.selectedMemberId }?.name ?: "全部成员")
            }
            DropdownMenu(expanded = memberMenuExpanded, onDismissRequest = { memberMenuExpanded = false }) {
                DropdownMenuItem(
                    text = { Text("全部成员") },
                    onClick = { memberMenuExpanded = false; viewModel.selectMember(null) },
                )
                state.members.forEach { member ->
                    DropdownMenuItem(
                        text = { Text(member.name) },
                        onClick = { memberMenuExpanded = false; viewModel.selectMember(member.id) },
                    )
                }
            }
        }
        state.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (state.isLoading) {
            CircularProgressIndicator(modifier = Modifier.padding(24.dp))
            Text("正在加载记录…", style = MaterialTheme.typography.bodyLarge)
        } else if (state.records.isEmpty()) {
            CarePillEmptyState("本月暂无记录", modifier = Modifier.fillMaxWidth())
        }
        state.records.forEach { row ->
            RecordCard(
                row = row,
                zoneId = state.zoneId,
                formatter = timeFormatter,
                correctionEnabled = viewModel.canCorrect(row.event),
                correctionPending = row.event.id in state.pendingCorrectionIds,
                onCorrection = { viewModel.requestCorrection(row.event.id) },
                onRepair = onRepair,
            )
        }
    }

    state.correctionEventId?.let { eventId ->
        AlertDialog(
            onDismissRequest = viewModel::dismissCorrection,
            title = { Text("确认手动补记") },
            text = { Text("这条漏服记录将标记为已服药，并保留原定时间和漏服事实。") },
            confirmButton = {
                Button(onClick = { viewModel.confirmCorrection(eventId) }) { Text("确认补记") }
            },
            dismissButton = { TextButton(onClick = viewModel::dismissCorrection, modifier = Modifier.heightIn(min = 48.dp)) { Text("取消") } },
        )
    }
}

@Composable
private fun RecordCard(
    row: RecordRowUi,
    zoneId: java.time.ZoneId,
    formatter: DateTimeFormatter,
    correctionEnabled: Boolean,
    correctionPending: Boolean,
    onCorrection: () -> Unit,
    onRepair: (UnableReason) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(row.scheduledLocalTime.format(formatter), style = MaterialTheme.typography.titleMedium)
            Text(row.memberName, style = MaterialTheme.typography.titleLarge, maxLines = 2)
            Text("${row.medicineName} · ${row.dosage}", style = MaterialTheme.typography.bodyLarge, maxLines = 2)
            if (row.note.isNotBlank()) Text("备注：${row.note}", style = MaterialTheme.typography.bodyLarge, maxLines = 2)
            StatusLabel(doseStatusLabel(row.event.status), tone = doseStatusTone(row.event.status))
            when (row.event.status) {
                DoseStatus.TAKEN -> row.event.confirmedAt?.let { Text("确认时间：${it.atZone(zoneId).format(formatter)}") }
                DoseStatus.MANUALLY_RECORDED -> row.event.manuallyRecordedAt?.let { Text("补记时间：${it.atZone(zoneId).format(formatter)}") }
                DoseStatus.UNABLE_TO_NOTIFY -> row.event.unableReason?.let { reason ->
                    unableReasonLabel(reason)?.let { Text("原因：$it", style = MaterialTheme.typography.bodyLarge) }
                    PrimaryActionButton(repairActionLabel(reason), onClick = { onRepair(reason) })
                }
                else -> Unit
            }
            if (correctionEnabled) {
                PrimaryActionButton("手动补记", onCorrection, enabled = !correctionPending)
            }
        }
    }
}
