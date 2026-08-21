package com.carepill.family.feature.plan

import android.app.DatePickerDialog
import com.carepill.family.core.schedule.PlanValidator
import android.app.TimePickerDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.heightIn
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.carepill.family.core.model.FrequencyType
import com.carepill.family.core.model.Member
import com.carepill.family.feature.settings.MemberEditor
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@Composable
fun PlanEditorScreen(
    viewModel: PlanEditorViewModel,
    onClose: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            if (effect == PlanEditorEffect.Close) onClose()
        }
    }
    PlanEditorContent(state = state, onEvent = viewModel::onEvent)
}

@Composable
private fun PlanEditorContent(
    state: PlanEditorUiState,
    onEvent: (PlanEditorEvent) -> Unit,
) {
    val context = LocalContext.current
    var memberMenuExpanded by remember { mutableStateOf(false) }
    var memberEditorVisible by remember { mutableStateOf(false) }
    var timePickerVisible by remember { mutableStateOf(false) }
    var datePickerTarget by remember { mutableStateOf<String?>(null) }

    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(if (state.isEditing) "编辑用药计划" else "添加用药计划", style = androidx.compose.material3.MaterialTheme.typography.headlineSmall)
            if (state.isLoading) Text("正在加载…", style = androidx.compose.material3.MaterialTheme.typography.bodyLarge)

            Text("服药成员")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { memberMenuExpanded = true }, modifier = Modifier.sizeIn(minHeight = 48.dp)) {
                    Text(state.members.firstOrNull { it.id == state.selectedMemberId }?.name ?: "请选择成员")
                }
                DropdownMenu(expanded = memberMenuExpanded, onDismissRequest = { memberMenuExpanded = false }) {
                    state.members.forEach { member ->
                        DropdownMenuItem(
                            text = { Text(member.name) },
                            onClick = {
                                onEvent(PlanEditorEvent.MemberSelected(member.id))
                                memberMenuExpanded = false
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("新增成员") },
                        onClick = {
                            memberMenuExpanded = false
                            memberEditorVisible = true
                        },
                    )
                }
            }
            ErrorText(state.validation.errors["memberId"])

            OutlinedTextField(
                value = state.medicineName,
                onValueChange = { onEvent(PlanEditorEvent.MedicineChanged(it)) },
                label = { Text("药名") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                isError = state.validation.errors.containsKey("medicineName"),
            )
            state.recentMedicineNames.forEach { name ->
                AssistChip(
                    onClick = { onEvent(PlanEditorEvent.MedicineChanged(name)) },
                    label = { Text(name, maxLines = 2) },
                    modifier = Modifier.sizeIn(minHeight = 48.dp),
                )
            }
            ErrorText(state.validation.errors["medicineName"])

            OutlinedTextField(
                value = state.dosage,
                onValueChange = { onEvent(PlanEditorEvent.DosageChanged(it)) },
                label = { Text("剂量（选填）") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )

            Text("提醒时间")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                state.times.forEach { time ->
                    AssistChip(
                        onClick = { onEvent(PlanEditorEvent.TimeRemoved(time)) },
                        label = { Text(time.format(TIME_FORMATTER)) },
                        modifier = Modifier
                            .sizeIn(minHeight = 48.dp)
                            .semantics { contentDescription = "移除 ${time.format(TIME_FORMATTER)}" },
                    )
                }
            }
            OutlinedButton(onClick = { timePickerVisible = true }, modifier = Modifier.sizeIn(minHeight = 48.dp)) { Text("添加提醒时间") }
            ErrorText(state.validation.errors["times"])

            Text("频率")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = state.frequency == FrequencyType.DAILY,
                    onClick = { onEvent(PlanEditorEvent.FrequencyChanged(FrequencyType.DAILY)) },
                    label = { Text("每天") },
                    modifier = Modifier.sizeIn(minHeight = 48.dp),
                )
                FilterChip(
                    selected = state.frequency == FrequencyType.WEEKLY,
                    onClick = { onEvent(PlanEditorEvent.FrequencyChanged(FrequencyType.WEEKLY)) },
                    label = { Text("每周") },
                    modifier = Modifier.sizeIn(minHeight = 48.dp),
                )
            }
            if (state.showWeekDays) {
                Text("每周日期")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DAY_LABELS.forEach { (day, label) ->
                        FilterChip(
                            selected = day in state.weekDays,
                            onClick = { onEvent(PlanEditorEvent.WeekDayToggled(day)) },
                            label = { Text(label) },
                            modifier = Modifier.sizeIn(minHeight = 48.dp),
                        )
                    }
                }
                ErrorText(state.validation.errors["weekDays"])
            }

            DateField("开始日期", state.startDate, onClick = { datePickerTarget = "start" })
            state.endDate?.let { DateField("结束日期（选填）", it, onClick = { datePickerTarget = "end" }) }
                ?: OutlinedButton(onClick = { datePickerTarget = "end" }, modifier = Modifier.sizeIn(minHeight = 48.dp)) { Text("添加结束日期（选填）") }
            if (state.endDate != null) {
                TextButton(onClick = { onEvent(PlanEditorEvent.EndDateChanged(null)) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("移除结束日期") }
            }
            ErrorText(state.validation.errors["endDate"])

            OutlinedTextField(
                value = state.note,
                onValueChange = { onEvent(PlanEditorEvent.NoteChanged(it)) },
                label = { Text("备注（选填）") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
            )
            HorizontalDivider()
            state.errorMessage?.let { Text(it, color = androidx.compose.material3.MaterialTheme.colorScheme.error, style = androidx.compose.material3.MaterialTheme.typography.bodyLarge) }
            Button(
                onClick = { onEvent(PlanEditorEvent.Save) },
                enabled = !state.isSaving && !state.isLoading,
                modifier = Modifier.fillMaxWidth().sizeIn(minHeight = 52.dp),
            ) { Text("保存用药计划") }
            if (state.isEditing) {
                TextButton(onClick = { onEvent(PlanEditorEvent.ArchiveClicked) }, enabled = !state.isSaving && !state.isLoading, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("归档用药计划")
                }
            }
        }
    }

    if (memberEditorVisible) {
        MemberEditor(
            onDismiss = { memberEditorVisible = false },
            onCreated = {
                onEvent(PlanEditorEvent.MemberCreateSubmitted(it))
                memberEditorVisible = false
            },
        )
    }
    LaunchedEffect(timePickerVisible) {
        if (timePickerVisible) {
            TimePickerDialog(
                context,
                { _, hour, minute ->
                    onEvent(PlanEditorEvent.TimeAdded(LocalTime.of(hour, minute)))
                    timePickerVisible = false
                },
                8,
                0,
                true,
            ).apply { setOnDismissListener { timePickerVisible = false } }.show()
        }
    }
    LaunchedEffect(datePickerTarget) {
        val target = datePickerTarget ?: return@LaunchedEffect
        val initial = if (target == "start") state.startDate else state.endDate ?: state.startDate
        DatePickerDialog(
            context,
            { _, year, month, day ->
                val date = LocalDate.of(year, month + 1, day)
                if (target == "start") onEvent(PlanEditorEvent.StartDateChanged(date))
                else onEvent(PlanEditorEvent.EndDateChanged(date))
                datePickerTarget = null
            },
            initial.year,
            initial.monthValue - 1,
            initial.dayOfMonth,
        ).apply {
            datePicker.minDate = PlanValidator.minSupportedDate.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
            datePicker.maxDate = PlanValidator.maxSupportedDate.plusDays(1).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() - 1
            setOnDismissListener { datePickerTarget = null }
        }.show()
    }
    if (state.showArchiveConfirmation) {
        AlertDialog(
            onDismissRequest = { onEvent(PlanEditorEvent.ArchiveCancelled) },
            title = { Text("归档用药计划？") },
            text = { Text("归档后将停止未来提醒，但已有服药记录会保留。") },
            confirmButton = { TextButton(onClick = { onEvent(PlanEditorEvent.ArchiveConfirmed) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("确认归档") } },
            dismissButton = { TextButton(onClick = { onEvent(PlanEditorEvent.ArchiveCancelled) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("取消") } },
        )
    }
}

@Composable
private fun DateField(label: String, value: LocalDate, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().sizeIn(minHeight = 48.dp).semantics { contentDescription = label },
    ) {
        Text("$label：${value.format(DATE_FORMATTER)}")
    }
}

@Composable
private fun ErrorText(error: String?) {
    if (error != null) Text(error, color = androidx.compose.material3.MaterialTheme.colorScheme.error, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
}

private val TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm")
private val DATE_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE
private val DAY_LABELS = listOf(
    DayOfWeek.MONDAY to "周一",
    DayOfWeek.TUESDAY to "周二",
    DayOfWeek.WEDNESDAY to "周三",
    DayOfWeek.THURSDAY to "周四",
    DayOfWeek.FRIDAY to "周五",
    DayOfWeek.SATURDAY to "周六",
    DayOfWeek.SUNDAY to "周日",
)
