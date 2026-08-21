package com.carepill.family.reminder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carepill.family.core.model.DoseEvent
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun ReminderScreen(
    state: ReminderUiState,
    zoneId: ZoneId = ZoneId.systemDefault(),
    onTake: () -> Unit,
    onSnooze: (Int) -> Unit,
) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        if (state.isLoading) {
            Column(
                modifier = Modifier.fillMaxSize().padding(32.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                CircularProgressIndicator()
                Text("正在加载提醒…", style = MaterialTheme.typography.bodyLarge)
            }
            return@Surface
        }
        val event = state.event
        if (event == null) {
            Column(
                modifier = Modifier.fillMaxSize().padding(32.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(state.errorMessage ?: "提醒已不可用", style = MaterialTheme.typography.titleLarge)
            }
            return@Surface
        }
        ReminderContent(state, event, zoneId, onTake, onSnooze)
    }
}

@Composable
private fun ReminderContent(
    state: ReminderUiState,
    event: DoseEvent,
    zoneId: ZoneId,
    onTake: () -> Unit,
    onSnooze: (Int) -> Unit,
) {
    val enabled = !state.actionInProgress && !state.isFinished
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.Top,
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text(
                    text = "该提醒${event.memberNameSnapshot}吃药了！",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(20.dp))
                Text(event.medicineNameSnapshot, style = MaterialTheme.typography.headlineMedium)
                if (event.dosageSnapshot.isNotBlank()) {
                    Text("每次用量：${event.dosageSnapshot}", style = MaterialTheme.typography.titleLarge)
                }
                if (event.noteSnapshot.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text("备注：${event.noteSnapshot}", style = MaterialTheme.typography.bodyLarge)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "原定服药时间：${event.scheduledAt.atZone(zoneId).format(DateTimeFormatter.ofPattern("HH:mm"))}",
                    style = MaterialTheme.typography.bodyLarge,
                )
                Spacer(Modifier.height(28.dp))
                Button(
                    onClick = onTake,
                    enabled = enabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .sizeIn(minHeight = 56.dp)
                        .semantics { contentDescription = "我已吃药" },
                ) { Text("我已吃药", fontSize = 18.sp) }
                Spacer(Modifier.height(12.dp))
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(
                        onClick = { onSnooze(5) },
                        enabled = enabled,
                        modifier = Modifier.fillMaxWidth().sizeIn(minHeight = 52.dp),
                    ) { Text("稍后 5 分钟", style = MaterialTheme.typography.labelLarge) }
                    OutlinedButton(
                        onClick = { onSnooze(10) },
                        enabled = enabled,
                        modifier = Modifier.fillMaxWidth().sizeIn(minHeight = 52.dp),
                    ) { Text("稍后 10 分钟", style = MaterialTheme.typography.labelLarge) }
                }
                state.errorMessage?.let { message ->
                    Spacer(Modifier.height(12.dp))
                    Text(message, color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
